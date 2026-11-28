package fr.jardin.app.notif

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.*
import fr.jardin.app.AppContainer
import fr.jardin.core.Forecast
import fr.jardin.core.Garden
import fr.jardin.core.Weather
import fr.jardin.core.app.NotificationPlanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Planification des rappels d'arrosage : météo (Open-Meteo, cache disque) -> `NotificationPlanner` (noyau, `Watering.planWatering`)
 * -> alarmes exactes si permises (sinon alarmes inexactes tolérant le Doze). Ré-évaluée à l'ouverture de l'app,
 * toutes les 6 h (WorkManager) et au redémarrage de l'appareil ; les alarmes obsolètes sont annulées.
 */
object WateringScheduler {
    private const val PREFS = "watering-alarms"
    private const val WORK_PERIODIC = "watering-periodic"
    private const val WORK_NOW = "watering-now"

    /** À appeler au démarrage de l'app et après un changement de réglage. */
    fun enqueue(ctx: Context, immediate: Boolean = true) {
        val wm = WorkManager.getInstance(ctx.applicationContext)
        wm.enqueueUniquePeriodicWork(WORK_PERIODIC, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<WateringWorker>(6, TimeUnit.HOURS).setConstraints(Constraints.NONE).build())
        if (immediate) wm.enqueueUniqueWork(WORK_NOW, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<WateringWorker>().build())
    }

    suspend fun reschedule(ctx0: Context) = withContext(Dispatchers.IO) {
        val ctx = ctx0.applicationContext
        val am = ctx.getSystemService(AlarmManager::class.java)
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        for (key in prefs.getStringSet("ids", emptySet()).orEmpty()) am.cancel(pending(ctx, key.toInt(), "", 0, "", "", emptyList()))
        val settings = AppContainer.get(ctx).settings.get().notifications
        val ids = HashSet<String>()
        if (settings.enabled) {
            WateringNotifier.ensureChannel(ctx)
            val canExact = am.canScheduleExactAlarms()
            AppContainer.get(ctx).gardens.list().filter { it.zones.isNotEmpty() }.forEachIndexed { gi, g ->
                val plan = NotificationPlanner.plan(g, forecastFor(ctx, g), WateringStateStore.load(ctx, g.id), settings, Instant.now())
                for (r in plan) {
                    val id = NotificationPlanner.alarmId(gi, r.id)
                    val pi = pending(ctx, id, g.id, r.atMillis, r.title, r.body, r.zoneIds)
                    if (canExact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.atMillis, pi) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.atMillis, pi)
                    ids.add(id.toString())
                }
            }
        }
        prefs.edit().putStringSet("ids", ids).apply()
    }

    private fun pending(ctx: Context, id: Int, gardenId: String, at: Long, title: String, body: String, zones: List<String>): PendingIntent =
        PendingIntent.getBroadcast(ctx, id, Intent(ctx, WateringAlarmReceiver::class.java).setAction("fr.jardin.watering.ALARM.$id")
            .putExtra("gardenId", gardenId).putExtra("notifId", id).putExtra("title", title).putExtra("body", body).putExtra("zoneIds", zones.toTypedArray()).putExtra("at", at),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Météo des 7 prochains jours : réseau, sinon dernier cache (marqué périmé), sinon null (calendrier théorique). */
    private fun forecastFor(ctx: Context, g: Garden): Forecast? {
        val loc = g.context.location ?: return null
        val f = java.io.File(ctx.cacheDir, "forecast-${Weather.cacheKey(loc.lat, loc.lon).replace(Regex("[^0-9A-Za-z.,_-]"), "_")}.json")
        val text = try {
            (URL(Weather.weatherUrl(loc.lat, loc.lon, 7)).openConnection() as HttpURLConnection).run {
                connectTimeout = 8000; readTimeout = 10000
                try { if (responseCode == 200) inputStream.bufferedReader().readText() else null } finally { disconnect() }
            }?.also { f.writeText(it) }
        } catch (_: Exception) { null }
        return try {
            if (text != null) Forecast(Weather.parseOpenMeteo(text), Instant.now().toString(), false)
            else if (f.isFile) Forecast(Weather.parseOpenMeteo(f.readText()), Instant.ofEpochMilli(f.lastModified()).toString(), true) else null
        } catch (_: Exception) { null }
    }
}

class WateringWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result = try { WateringScheduler.reschedule(applicationContext); Result.success() } catch (_: Exception) { Result.retry() }
}

/** Alarme : affiche la notification d'arrosage. */
class WateringAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        WateringNotifier.show(ctx, i.getStringExtra("gardenId") ?: "", i.getIntExtra("notifId", 1), i.getStringExtra("title") ?: "Arrosage", i.getStringExtra("body") ?: "", i.getStringArrayExtra("zoneIds")?.toList() ?: emptyList())
    }
}

/** Reprogrammation après redémarrage ou changement d'heure / de fuseau. */
class WateringBootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) { WateringScheduler.enqueue(ctx, immediate = true) }
}

/** Boutons de la notification : Fait (zones arrosées aujourd'hui), Reporter / Il a plu (rien demain). */
class WateringActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val gid = i.getStringExtra("gardenId") ?: return
        val zones = i.getStringArrayExtra("zoneIds")?.toList() ?: emptyList()
        val today = java.time.LocalDate.now(); val tomorrow = today.plusDays(1).toString()
        val s = WateringStateStore.load(ctx, gid)
        val next = when (i.action) {
            WateringNotifier.ACTION_DONE -> s.copy(lastWatered = s.lastWatered + zones.associateWith { today.toString() })
            else -> s.copy(snoozeUntil = tomorrow)
        }
        WateringStateStore.save(ctx, gid, next)
        ctx.getSystemService(android.app.NotificationManager::class.java).cancel(i.getIntExtra("notifId", 0))
        WateringScheduler.enqueue(ctx, immediate = true)
    }
}

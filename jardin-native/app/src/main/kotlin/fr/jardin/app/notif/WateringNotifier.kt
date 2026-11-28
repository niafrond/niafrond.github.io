package fr.jardin.app.notif

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import fr.jardin.app.MainActivity

/** Canal « Arrosage » et affichage des rappels (actions Fait / Reporter / Il a plu). */
object WateringNotifier {
    const val CHANNEL = "watering"
    const val ACTION_DONE = "fr.jardin.watering.DONE"
    const val ACTION_SNOOZE = "fr.jardin.watering.SNOOZE"
    const val ACTION_RAIN = "fr.jardin.watering.RAIN"

    fun ensureChannel(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Arrosage", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Rappels d'arrosage, alertes de gel et de chaleur" })
    }

    fun show(ctx: Context, gardenId: String, notifId: Int, title: String, body: String, zoneIds: List<String>) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        ensureChannel(ctx)
        fun action(a: String, rc: Int) = PendingIntent.getBroadcast(ctx, notifId * 4 + rc, Intent(ctx, WateringActionReceiver::class.java).setAction(a)
            .putExtra("gardenId", gardenId).putExtra("notifId", notifId).putExtra("zoneIds", zoneIds.toTypedArray()), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(ctx, notifId, Intent(ctx, MainActivity::class.java).putExtra("gardenId", gardenId), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(android.R.drawable.ic_menu_compass).setContentTitle(title).setContentText(body.lineSequence().firstOrNull() ?: body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body)).setAutoCancel(true).setContentIntent(open)
            .addAction(0, "Fait", action(ACTION_DONE, 0)).addAction(0, "Reporter", action(ACTION_SNOOZE, 1)).addAction(0, "Il a plu", action(ACTION_RAIN, 2)).build()
        ctx.getSystemService(NotificationManager::class.java).notify(notifId, n)
    }
}

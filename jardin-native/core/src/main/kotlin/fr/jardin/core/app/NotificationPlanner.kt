package fr.jardin.core.app

import fr.jardin.core.*
import java.time.Instant
import java.time.ZoneId

/** Un rappel prêt à être programmé (alarme) : `atMillis` = instant de déclenchement. */
data class ScheduledReminder(val id: Int, val atMillis: Long, val title: String, val body: String, val zoneIds: List<String>)

/** Planification des notifications d'arrosage : pure, l'app programme les alarmes et affiche les notifications. */
object NotificationPlanner {
    const val HORIZON_DAYS = 7L
    const val WATERING_ID_BASE = 1000
    const val PDF_NOTIFICATION_ID = 4243

    fun toNotifSettings(s: NotificationSettings) = NotifSettings(hour = s.hour, minute = s.minute, enabled = s.enabled, vacationUntil = s.vacationUntil, frost = s.frost, heat = s.heat)

    /** Rappels des 7 prochains jours (futurs seulement), triés. Notifications désactivées : liste vide. */
    fun plan(garden: Garden?, forecast: Forecast?, state: WateringState, settings: NotificationSettings, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): List<ScheduledReminder> {
        if (!settings.enabled || garden == null || garden.zones.isEmpty()) return emptyList()
        val p = Watering.planWatering(garden, forecast, state, now, toNotifSettings(settings), zone = zone)
        val limit = now.plusSeconds(HORIZON_DAYS * 86400)
        return p.notifications.mapNotNull { n ->
            val at = try { Instant.parse(n.at) } catch (_: Exception) { return@mapNotNull null }
            if (at.isBefore(now) || at.isAfter(limit)) null else ScheduledReminder(n.id, at.toEpochMilli(), n.title, n.body, n.zoneIds)
        }.sortedBy { it.atMillis }
    }

    /** Identifiant d'alarme stable, unique entre jardins (index) et distinct de celui du PDF. */
    fun alarmId(gardenIndex: Int, reminderId: Int): Int = WATERING_ID_BASE + (gardenIndex % 50) * 100000 + (reminderId and 0xffff)
}

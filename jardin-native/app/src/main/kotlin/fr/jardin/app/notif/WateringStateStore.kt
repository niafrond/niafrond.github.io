package fr.jardin.app.notif

import android.content.Context
import fr.jardin.core.WateringState
import org.json.JSONObject

/** État d'arrosage par jardin (dernier arrosage par zone, report) : SharedPreferences, boutons « Fait » / « Reporter » / « Il a plu ». */
object WateringStateStore {
    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("watering-state", Context.MODE_PRIVATE)

    fun load(ctx: Context, gardenId: String): WateringState = try {
        val o = JSONObject(prefs(ctx).getString(gardenId, null) ?: "{}")
        val lw = o.optJSONObject("lastWatered")
        WateringState(lw?.keys()?.asSequence()?.associateWith { lw.getString(it) } ?: emptyMap(), o.optString("snoozeUntil").ifEmpty { null })
    } catch (_: Exception) { WateringState() }

    fun save(ctx: Context, gardenId: String, s: WateringState) {
        val o = JSONObject().put("lastWatered", JSONObject(s.lastWatered as Map<*, *>)).put("snoozeUntil", s.snoozeUntil ?: "")
        prefs(ctx).edit().putString(gardenId, o.toString()).apply()
    }
}

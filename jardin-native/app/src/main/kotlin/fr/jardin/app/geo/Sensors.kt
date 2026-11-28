package fr.jardin.app.geo

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import fr.jardin.core.geo.Compass
import fr.jardin.core.Geo
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.abs

/** Position GPS reçue (LocationManager seul : pas de Play Services). */
data class GpsReading(val lat: Double, val lon: Double, val accuracy: Double, val timeMillis: Long)

/** Cap de la boussole : `degrees` = cap vrai lissé (haut du téléphone), `status` = `SensorManager.SENSOR_STATUS_*`. */
data class HeadingReading(val degrees: Double, val status: Int)

object Sensors {
    /** Positions GPS en continu (≈ 1 s). L'appelant a vérifié la permission ACCESS_FINE_LOCATION. */
    @SuppressLint("MissingPermission")
    fun gps(ctx: Context): Flow<GpsReading> = callbackFlow {
        val lm = ctx.getSystemService(LocationManager::class.java)
        if (lm == null || !lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) { close(IllegalStateException("unavailable")); return@callbackFlow }
        val l = LocationListener { loc: Location -> trySend(GpsReading(loc.latitude, loc.longitude, if (loc.hasAccuracy()) loc.accuracy.toDouble() else 50.0, loc.time)) }
        try {
            lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { if (System.currentTimeMillis() - it.time < 10_000) trySend(GpsReading(it.latitude, it.longitude, if (it.hasAccuracy()) it.accuracy.toDouble() else 50.0, it.time)) }
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, l, Looper.getMainLooper())
        } catch (_: SecurityException) { close(IllegalStateException("denied")); return@callbackFlow } // permission retirée en cours de route
        awaitClose { lm.removeUpdates(l) }
    }

    /** Cap vrai : rotation vector + déclinaison locale (`Geo.magneticDeclination`) + lissage circulaire (`Geo.HeadingFilter`). */
    fun heading(ctx: Context, lat: Double?, lon: Double?): Flow<HeadingReading> = callbackFlow {
        val sm = ctx.getSystemService(SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sm == null || sensor == null) { close(IllegalStateException("unsupported")); return@callbackFlow }
        val filter = if (lat != null && lon != null) Compass.filterFor(lat, lon) else Geo.HeadingFilter(0.0)
        var status = SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM
        val l = object : SensorEventListener {
            val r = FloatArray(9); val r2 = FloatArray(9); val o = FloatArray(3)
            override fun onSensorChanged(e: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(r, e.values)
                SensorManager.getOrientation(r, o)
                var az = o[0]
                if (abs(o[1]) > 0.8f) { // téléphone tenu debout : le haut du plan est l'axe de l'arrière de l'appareil
                    SensorManager.remapCoordinateSystem(r, SensorManager.AXIS_X, SensorManager.AXIS_Z, r2); SensorManager.getOrientation(r2, o); az = o[0]
                }
                val magnetic = (Math.toDegrees(az.toDouble()) + 360) % 360
                trySend(HeadingReading(filter.update(magnetic), status))
            }
            override fun onAccuracyChanged(s: Sensor?, accuracy: Int) { status = accuracy }
        }
        sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose { sm.unregisterListener(l) }
    }
}

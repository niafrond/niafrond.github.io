package fr.jardin.core.geo

import fr.jardin.core.*
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

// Relevé GPS guidé du contour et boussole (logique pure, port de `gps-survey.js` et des parties pures de `geo.js`).
// Les capteurs (LocationManager, SensorManager) sont dans `app/` ; ici : qualité du signal, point issu d'une fenêtre
// d'échantillons (rejet des aberrants + moyenne pondérée `Geo.averageSamples`), conversion en plan local, fermeture,
// angles droits, surface et incertitude, application au jardin, cap de la boussole.

enum class Quality(val label: String) { GOOD("bonne"), MEDIUM("moyenne"), WEAK("faible"), NONE("aucun signal") }

@Serializable
data class SurveyPoint(val lat: Double, val lon: Double, val accuracy: Double)

/** Brouillon conservé à chaque point (reprise du relevé après interruption). */
@Serializable
data class SurveyDraft(val points: List<SurveyPoint> = emptyList())

data class SurveyContour(val points: List<Point>, val origin: LatLon, val closed: Boolean, val areaM2: Double, val perimeterM: Double, val gapM: Double, val warnings: List<String>)

object GpsSurvey {
    const val QUALITY_GOOD = 3.0
    const val QUALITY_MEDIUM = 6.0
    const val CAPTURE_MS = 5000L
    const val MIN_SEGMENT = 1.0
    const val CLOSE_RADIUS = 4.0
    const val STALE_MS = 15000L

    fun qualityOf(accuracy: Double?): Quality = when {
        accuracy == null || !accuracy.isFinite() || accuracy <= 0 -> Quality.NONE
        accuracy <= QUALITY_GOOD -> Quality.GOOD
        accuracy <= QUALITY_MEDIUM -> Quality.MEDIUM
        else -> Quality.WEAK
    }

    private fun median(v: List<Double>): Double { if (v.isEmpty()) return 0.0; val s = v.sorted(); val m = s.size / 2; return if (s.size % 2 == 1) s[m] else (s[m - 1] + s[m]) / 2 }
    private fun valid(s: GpsSample) = s.lat.isFinite() && s.lon.isFinite() && abs(s.lat) <= 90 && abs(s.lon) <= 180
    private fun acc(s: GpsSample) = s.accuracy?.takeIf { it.isFinite() && it > 0 }?.let { max(0.5, it) } ?: 50.0

    /** Point d'une fenêtre d'échantillons : rejet des valeurs aberrantes (écart à la médiane) puis moyenne pondérée. */
    fun combineFixes(fixes: List<GpsSample>): SurveyPoint? {
        val list = fixes.filter(::valid)
        if (list.isEmpty()) return null
        val ref = LatLon(median(list.map { it.lat }), median(list.map { it.lon }))
        val loc = gpsToLocal(list.map { LatLon(it.lat, it.lon) }, ref).points
        val dist = loc.map { hypot(it.x, it.y) }
        val md = median(dist)
        val mad = median(dist.map { abs(it - md) }) * 1.4826
        val limit = maxOf(3 * mad, 2 * median(list.map(::acc)), 3.0)
        var keep = list.indices.filter { dist[it] <= limit }
        if (keep.isEmpty()) keep = list.indices.toList()
        val fix = Geo.averageSamples(keep.map { list[it] })
        return SurveyPoint(fix.lat, fix.lon, fix.accuracy)
    }

    /** Distance (m) entre deux points relevés. */
    fun distance(a: SurveyPoint, b: SurveyPoint): Double = haversine(LatLon(a.lat, a.lon), LatLon(b.lat, b.lon))

    /** `true` si le point courant est assez loin du précédent pour être ajouté. */
    fun farEnough(points: List<SurveyPoint>, p: SurveyPoint): Boolean = points.isEmpty() || distance(points.last(), p) >= MIN_SEGMENT

    /** Proposition de fermeture : au moins 3 points et position courante proche du 1er. */
    fun canClose(points: List<SurveyPoint>, current: SurveyPoint?): Boolean =
        points.size >= 3 && current != null && distance(points.first(), current) <= CLOSE_RADIUS

    /** Redresse les angles proches de 90 deg (tolérance en degrés) en déplaçant les sommets (itératif, simple). */
    fun squareCorners(pts: List<Point>, toleranceDeg: Double = 8.0): List<Point> {
        if (pts.size < 4) return pts
        val out = pts.toMutableList()
        repeat(6) {
            for (i in out.indices) {
                val a = out[(i + out.size - 1) % out.size]; val b = out[i]; val c = out[(i + 1) % out.size]
                val v1x = a.x - b.x; val v1y = a.y - b.y; val v2x = c.x - b.x; val v2y = c.y - b.y
                val l1 = hypot(v1x, v1y); val l2 = hypot(v2x, v2y); if (l1 < 1e-6 || l2 < 1e-6) continue
                val ang = Math.toDegrees(Math.acos(((v1x * v2x + v1y * v2y) / (l1 * l2)).coerceIn(-1.0, 1.0)))
                if (abs(ang - 90) > toleranceDeg || abs(ang - 90) < 0.01) continue
                // rotation du côté suivant autour du sommet pour obtenir 90 deg
                val cross = v1x * v2y - v1y * v2x
                val target = Math.toRadians(if (cross >= 0) 90.0 else -90.0)
                val base = Math.atan2(v1y, v1x)
                val nx = b.x + l2 * Math.cos(base + target); val ny = b.y + l2 * Math.sin(base + target)
                out[(i + 1) % out.size] = Point(nx, ny)
            }
        }
        return out
    }

    /** Contour local (repère x = est, y = -nord, origine = 1er point) à partir des points relevés. */
    fun buildContour(points: List<SurveyPoint>, close: Boolean, distribute: Boolean = false, square: Boolean = false): SurveyContour? {
        if (points.size < 2) return null
        val proj = gpsToLocal(points.map { LatLon(it.lat, it.lon) })
        var pts = proj.points
        val warnings = ArrayList<String>()
        var gap = 0.0
        if (close && pts.size >= 3) {
            val r = closeGapReport(pts + pts.first())
            gap = r.gap
            if (distribute && gap > 0) pts = r.corrected.take(pts.size)
        }
        if (square && pts.size >= 4) pts = squareCorners(pts)
        val worst = points.maxOf { it.accuracy }
        if (worst > QUALITY_MEDIUM) warnings.add("Précision du GPS faible (≈ ${"%.0f".format(worst)} m) : le tracé sera approximatif. Un relevé à ciel dégagé est plus fiable ; vous pourrez corriger les côtés ensuite.")
        if (pts.size >= 3 && !isSimplePolygon(pts)) warnings.add("Le contour se croise : vérifiez l'ordre des points.")
        return SurveyContour(pts, proj.origin, close && pts.size >= 3, if (pts.size >= 3) polygonArea(pts) else 0.0, perimeter(pts, close && pts.size >= 3), gap, warnings)
    }

    /** Incertitude (m²) de la surface : périmètre x précision moyenne. */
    fun areaUncertainty(points: List<SurveyPoint>, contour: SurveyContour): Double =
        contour.perimeterM * (points.map { it.accuracy }.average().takeIf { it.isFinite() } ?: 3.0)

    /** Applique le relevé au jardin : contour remplacé, nord en haut (relevé GPS), position du jardin enregistrée. */
    fun applyToGarden(g: Garden, c: SurveyContour): Garden =
        g.copy(boundary = c.points, boundaryClosed = c.closed, context = g.context.copy(location = c.origin, northAngle = 0.0, orientation = g.context.orientation))
}

/** Boussole : cap du haut du plan (deg vrais) -> orientation du plan. */
object Compass {
    /** Le haut du plan fait face au cap `heading` : le nord est tourné de `360 - cap` (sens horaire). */
    fun northAngleForHeading(heading: Double): Double = ((360 - heading) % 360 + 360) % 360
    fun northAngleInt(heading: Double): Int = Math.round(northAngleForHeading(heading)).toInt() % 360

    /** Cap magnétique (azimut capteur, deg) -> cap vrai lissé, avec déclinaison locale. */
    fun filterFor(lat: Double, lon: Double): Geo.HeadingFilter = Geo.HeadingFilter(Geo.magneticDeclination(lat, lon))

    /** Précision du capteur (SensorManager.SENSOR_STATUS_*) -> message ou null si correct. */
    fun calibrationMessage(accuracyStatus: Int): String? = when (accuracyStatus) {
        0, 1 -> "Boussole mal calibrée : dessinez un « 8 » avec le téléphone, loin des objets métalliques ou aimantés."
        else -> null
    }
}

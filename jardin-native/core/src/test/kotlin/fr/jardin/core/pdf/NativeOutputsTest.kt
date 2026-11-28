package fr.jardin.core.pdf

import fr.jardin.core.*
import fr.jardin.core.app.*
import fr.jardin.core.geo.*
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.test.*

class NativeOutputsTest {
    private fun r(x: Double, y: Double, w: Double, h: Double) = PolygonShape(listOf(Point(x, y), Point(x + w, y), Point(x + w, y + h), Point(x, y + h)))
    private fun by(c: String) = allPlants().filter { it.category == c && it.priceEur != null }
    private fun jardin(): Garden {
        val m = createZone("midplants", r(0.0, 0.0, 6.0, 3.0)).copy(label = "Massif", plantings = listOf(Planting(by("perennial")[0].id, count = 5)))
        return createGarden("Test").copy(boundary = r(0.0, 0.0, 12.0, 8.0).points, boundaryClosed = true, zones = listOf(m))
    }

    @Test fun pdfAvecRenduDuNoyau() {
        val doc = PdfContent.build(jardin(), PdfOptions(), PdfEnv(plans = ScenePlanSource()))
        assertTrue(doc.pages.size > 6)
        val layers = doc.pages.flatMap { it.ops }.mapNotNull { it.layer }.toSet()
        assertTrue(PlanLayers.ZONES in layers)
        assertTrue(doc.pages.flatMap { it.ops }.any { it is PathOp })
    }

    @Test fun releveGps() {
        assertEquals(Quality.GOOD, GpsSurvey.qualityOf(2.0)); assertEquals(Quality.WEAK, GpsSurvey.qualityOf(9.0)); assertEquals(Quality.NONE, GpsSurvey.qualityOf(null))
        // fenêtre avec une valeur aberrante
        val base = listOf(GpsSample(48.0, 2.0, 3.0), GpsSample(48.000002, 2.000002, 3.0), GpsSample(47.999998, 1.999998, 3.0), GpsSample(48.01, 2.01, 3.0))
        val p = GpsSurvey.combineFixes(base)!!
        assertTrue(abs(p.lat - 48.0) < 1e-4)
        // rectangle ~ 20 x 10 m
        val o = LatLon(48.0, 2.0)
        val pts = listOf(Point(0.0, 0.0), Point(20.0, 0.0), Point(20.0, 10.0), Point(0.0, 10.0)).map { q -> val g = localToGps(q, o); SurveyPoint(g.lat, g.lon, 2.0) }
        val c = GpsSurvey.buildContour(pts, close = true)!!
        assertTrue(abs(c.areaM2 - 200) < 2, "aire ${c.areaM2}")
        assertTrue(c.closed && c.warnings.isEmpty())
        assertTrue(GpsSurvey.canClose(pts, pts[0]))
        val g = GpsSurvey.applyToGarden(createGarden("x"), c)
        assertEquals(4, g.boundary.size); assertEquals(0.0, g.context.northAngle)
    }

    @Test fun boussole() {
        assertEquals(0.0, Compass.northAngleForHeading(0.0)); assertEquals(270.0, Compass.northAngleForHeading(90.0)); assertEquals(180, Compass.northAngleInt(180.0))
        assertNotNull(Compass.calibrationMessage(0)); assertNull(Compass.calibrationMessage(3))
    }

    @Test fun rappelsArrosage() {
        val now = Instant.parse("2026-07-10T08:00:00Z"); val zone = ZoneId.of("Europe/Paris")
        val g = jardin().copy(zones = jardin().zones.map { it.copy(plantings = listOf(Planting(by("lawn")[0].id, count = 1))) })
        val off = NotificationPlanner.plan(g, null, WateringState(), NotificationSettings(enabled = false), now, zone)
        assertTrue(off.isEmpty())
        val on = NotificationPlanner.plan(g, null, WateringState(), NotificationSettings(enabled = true, hour = 19), now, zone)
        assertTrue(on.all { it.atMillis > now.toEpochMilli() && it.atMillis <= now.plusSeconds(7 * 86400).toEpochMilli() })
        assertEquals(on.sortedBy { it.atMillis }, on)
        assertNotEquals(NotificationPlanner.alarmId(0, 5), NotificationPlanner.alarmId(1, 5))
    }

    @Test fun lienProfond() {
        val g = jardin(); val code = Transfer.encodeGarden(g)
        assertEquals("#/import/$code", Transfer.routeFromIncomingUrl("jardin://import/$code"))
        assertEquals("#/import/$code", Transfer.routeFromIncomingUrl("https://niafrond.github.io/jardin/#/import/$code"))
        assertNull(Transfer.routeFromIncomingUrl("https://example.org/x"))
    }
}

package fr.jardin.core

import fr.jardin.core.app.NotificationPlanner
import fr.jardin.core.app.NotificationSettings
import fr.jardin.core.app.WizardSteps
import fr.jardin.core.app.WizardState
import fr.jardin.core.gl.SceneOptions
import fr.jardin.core.gl.buildSceneDescription
import fr.jardin.core.pdf.PdfContent
import fr.jardin.core.pdf.PdfOptions
import fr.jardin.core.render.PlanOpts
import fr.jardin.core.render.VIEWS
import fr.jardin.core.render.ViewOpts
import fr.jardin.core.render.renderPlan
import fr.jardin.core.render.renderView
import java.time.Instant
import java.time.ZoneId
import kotlin.test.*

/** Parcours complet du modèle (sans Android) : détecte les exceptions sur tout le flux accueil -> sorties. */
class JourneyTest {
    private fun r(x: Double, y: Double, w: Double, h: Double) = PolygonShape(listOf(Point(x, y), Point(x + w, y), Point(x + w, y + h), Point(x, y + h)))

    /** Tout ce que l'application calcule à partir d'un jardin, quel qu'il soit : ne doit jamais lever d'exception. */
    private fun exerceTout(g: Garden) {
        val lookup: (String) -> Plant? = { Catalog.getPlant(it) }
        validateGarden(g)
        WizardSteps.all.forEach { s -> WizardState(g, s.id).notes; WizardState(g, s.id).isComplete(s.id) }
        Advice.buildAdvice(g); Advice.calendar(g); Advice.frostProtection(g, -5.0)
        Shopping.shoppingList(g, lookup); Shopping.shoppingByPeriod(g, lookup); Shopping.suppliesList(g, lookup); Shopping.itemsToBuy(g)
        Pricing.gardenCost(g, lookup); Pricing.summarizeGarden(g, lookup)
        Watering.hydrozones(g); Watering.monthlySchedule(g)
        NotificationPlanner.plan(g, null, WateringState(), NotificationSettings(enabled = true), Instant.parse("2026-06-15T08:00:00Z"), ZoneId.of("Europe/Paris"))
        renderPlan(g); renderPlan(g, PlanOpts(view = "plan", age = "young", month = 5))
        VIEWS.forEach { renderView(g, ViewOpts(view = it.id)) }
        buildSceneDescription(g, SceneOptions())
        PdfContent.build(g, PdfOptions())
        PdfContent.build(g, PdfOptions().asSimplified().copy(format = "a3", month = 3))
        val code = Transfer.encodeGarden(g)
        val back = Transfer.decodeGarden(code)
        assertEquals(g.zones.size, back.zones.size)
        assertEquals(g.boundary.size, back.boundary.size)
        Transfer.describeGarden(back)
    }

    @Test fun parcoursComplet() {
        // 1. accueil -> créer
        var g = createGarden("Mon potager")
        exerceTout(g)
        // 2. contexte
        g = g.copy(context = g.context.copy(region = "Bretagne", departement = "35", location = LatLon(48.1, -1.7), northAngle = 20.0))
        exerceTout(g)
        // 3. contour (ouvert, puis fermé)
        val contour = r(0.0, 0.0, 14.0, 10.0).points
        g = g.copy(boundary = contour.take(3), boundaryClosed = false)
        exerceTout(g)
        g = g.copy(boundary = contour, boundaryClosed = true)
        assertTrue(validateGarden(g).ok)
        // 4. aménagements
        g = g.copy(items = listOf(createItem("bench", 3.0, 3.0), createItem("table", 11.0, 1.0)))
        exerceTout(g)
        // 5. zones (types variés, y compris sans plantes)
        g = g.copy(zones = listOf(
            createZone("midplants", r(1.0, 1.0, 5.0, 3.0)), createZone("lawn", r(1.0, 5.0, 6.0, 4.0)),
            createZone("vegetable", r(8.0, 1.0, 4.0, 3.0)), createZone("terrace", r(8.0, 6.0, 4.0, 3.0)),
            createZone("pond", CircleShape(Point(11.0, 5.0), 1.0)),
        ), wishedZoneTypes = listOf("midplants", "lawn", "vegetable", "terrace", "pond"))
        exerceTout(g)
        // 6. plantes recommandées
        val sels = Recommend.suggestForGarden(g, seed = 7)
        g = g.copy(zones = g.zones.map { z -> sels.firstOrNull { it.zoneId == z.id }?.let { z.copy(plantings = it.selection) } ?: z })
        assertTrue(g.zones.any { it.plantings.isNotEmpty() }, "au moins une zone plantée")
        exerceTout(g)
        // 7. validation puis sorties
        val v = validateGarden(g)
        assertTrue(v.ok, v.errors.joinToString())
        g = g.copy(status = "validated", plan = g.plan.copy(validatedAt = "2026-06-15T10:00:00Z"))
        exerceTout(g)
        assertTrue(Advice.buildAdvice(g).zones.isNotEmpty())
        assertTrue(Shopping.shoppingList(g) { Catalog.getPlant(it) }.lines.isNotEmpty())
        val pdf = PdfContent.build(g, PdfOptions())
        assertTrue(pdf.pages.size > 5)
        // 8. transfert : identité des zones, plantes et contour
        val back = Transfer.decodeGarden(Transfer.encodeGarden(g))
        assertEquals(g.zones.map { it.id to it.plantings.map { p -> p.plantId to p.count } }, back.zones.map { it.id to it.plantings.map { p -> p.plantId to p.count } })
        assertEquals(g.boundary, back.boundary)
        assertEquals("validated", back.status)
    }

    @Test fun massifsAutomatiques() {
        var g = createGarden("Auto").copy(boundary = r(0.0, 0.0, 14.0, 10.0).points, boundaryClosed = true)
        g = g.copy(context = g.context.copy(departement = "29", bedMode = "auto"))
        val beds = Massifs.proposeBeds(g)
        val zones = Massifs.bedsToZones(g, beds)
        g = g.copy(zones = zones)
        exerceTout(g)
        val sels = Recommend.suggestForGarden(g, seed = 3)
        g = g.copy(zones = g.zones.map { z -> sels.firstOrNull { it.zoneId == z.id }?.let { z.copy(plantings = it.selection) } ?: z })
        exerceTout(g)
    }

    @Test fun sceneEtAiresDeJardinsVides() {
        for (g in listOf(createGarden("v"), createGarden("c").copy(boundary = r(0.0, 0.0, 5.0, 5.0).points, boundaryClosed = true))) {
            assertEquals(if (g.boundary.isEmpty()) 0.0 else 25.0, polygonArea(g.boundary), 1e-9)
            val b = buildSceneDescription(g, SceneOptions()).bounds
            assertTrue(listOf(b.cx, b.cz, b.radius).all { it.isFinite() }, "bornes finies : $b")
            assertTrue(b.radius > 0.0, "rayon > 0 pour cadrer la caméra")
        }
    }

    @Test fun jardinsDegeneres() {
        val base = createGarden("Dégénéré")
        // zone sans forme, zone dégénérée, essence inconnue, ouverture orpheline
        val sansForme = base.copy(zones = listOf(createZone("lawn", null)))
        exerceTout(sansForme)
        val plat = base.copy(boundary = listOf(Point(0.0, 0.0), Point(5.0, 0.0), Point(10.0, 0.0)), boundaryClosed = true, zones = listOf(createZone("lawn", r(0.0, 0.0, 0.0, 0.0))))
        exerceTout(plat)
        assertFalse(validateGarden(plat).ok)
        val inconnue = base.copy(boundary = r(0.0, 0.0, 6.0, 6.0).points, boundaryClosed = true,
            zones = listOf(createZone("midplants", r(0.0, 0.0, 3.0, 3.0)).copy(plantings = listOf(Planting("n-existe-pas", count = 3)))))
        exerceTout(inconnue)
        val sansContourAvecZones = base.copy(zones = listOf(createZone("lawn", r(0.0, 0.0, 4.0, 4.0)), createZone("pool", CircleShape(Point(2.0, 2.0), 1.0))))
        exerceTout(sansContourAvecZones)
    }
}

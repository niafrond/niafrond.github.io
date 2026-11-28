package fr.jardin.core.render

import fr.jardin.core.*
import kotlin.test.*

/** Tests JS portés : render.test.js, render-layers, place-plants, render3d (primitives au lieu du SVG). */
class RenderTest {
    private fun pl(id: String, name: String, cat: String, h: Double, w: Double, sp: Double, fol: String, bloom: List<Int>, fc: String?, foc: String) =
        Plant(id, name, "", cat, h, w, spacing = sp, foliage = fol, bloom = bloom, flowerColor = fc, foliageColor = foc)
    private val plants = listOf(
        pl("cerisier", "Cerisier à fleurs", "tree", 6.0, 4.0, 4.0, "deciduous", listOf(4), "#ff66aa", "#2f8f3f"),
        pl("lavande", "Lavande vraie", "perennial", 0.6, 0.5, 0.4, "evergreen", listOf(6, 7), "#7744cc", "#6f8f6a"),
        pl("rosier", "Rosier arbustif", "shrub", 1.2, 1.0, 0.8, "deciduous", listOf(6, 7, 8, 9), "#dd1122", "#2e7d4a"),
        pl("buis", "Buis", "hedge", 1.5, 0.8, 0.5, "evergreen", emptyList(), null, "#1f6f3a"),
        pl("gazon", "Gazon rustique", "lawn", 0.1, 1.0, 1.0, "evergreen", emptyList(), null, "#88c057"),
    ).associateBy { it.id }
    private val lookup: PlantLookup = { plants[it] }
    private fun poly(x0: Double, y0: Double, x1: Double, y1: Double) = PolygonShape(listOf(Point(x0, y0), Point(x1, y0), Point(x1, y1), Point(x0, y1)))

    private fun jardin(): Garden {
        val pelouse = createZone("lawn", poly(0.3, 3.5, 11.7, 7.7)).copy(id = "z-pelouse", plantings = listOf(Planting("gazon", count = 1)))
        val massif = createZone("midplants", poly(0.5, 2.2, 6.0, 3.4)).copy(id = "z-massif", label = "Massif", plantings = listOf(Planting("lavande", count = 12), Planting("rosier", count = 3)))
        val arbre = createZone("trees", CircleShape(Point(9.0, 5.5), 1.6)).copy(id = "z-arbre", plantings = listOf(Planting("cerisier", count = 1)))
        val haie = createZone("hedge", LineShape(listOf(Point(0.5, 7.6), Point(11.5, 7.6)), 0.8)).copy(id = "z-haie", plantings = listOf(Planting("buis", count = 12)))
        return createGarden("Jardin <test>").copy(
            boundary = poly(0.0, 0.0, 12.0, 8.0).points, boundaryClosed = true, context = GardenContext(northAngle = 20.0, commune = "Lyon"),
            zones = listOf(pelouse, massif, arbre, haie),
            obstacles = listOf(Obstacle(id = "maison", kind = "house", points = poly(1.0, 0.2, 8.0, 1.8).points, height = 5.0)),
        )
    }
    private fun zone(g: Garden, id: String) = g.zones.first { it.id == id }

    @Test fun placePlantsDeterministeEtDansLaForme() {
        val g = jardin()
        val a = placePlants(g, zone(g, "z-massif"), lookup); val b = placePlants(g, zone(g, "z-massif"), lookup)
        assertEquals(a.map { Triple(it.plant.id, it.x, it.y) }, b.map { Triple(it.plant.id, it.x, it.y) })
        assertEquals(15, a.size)
        assertEquals(12, a.count { it.plant.id == "lavande" }); assertEquals(3, a.count { it.plant.id == "rosier" })
        for (id in listOf("z-massif", "z-arbre", "z-haie")) {
            val poly = shapePolygon(zone(g, id).shape, 48)
            val out = placePlants(g, zone(g, id), lookup)
            assertTrue(out.isNotEmpty())
            for (p in out) assertTrue(pointInPolygon(Point(p.x, p.y), poly), "$id hors forme")
        }
    }

    @Test fun rayonEtGazon() {
        val g = jardin()
        val a = placePlants(g, zone(g, "z-arbre"), lookup); val y = placePlants(g, zone(g, "z-arbre"), lookup, "young")
        assertEquals(2.0, a[0].r, 1e-6); assertTrue(y[0].r < a[0].r && y[0].r > 0)
        val lawn = placePlants(g, zone(g, "z-pelouse"), lookup)
        assertEquals(1, lawn.size); assertTrue(lawn[0].fill)
        val big = createZone("midplants", poly(0.0, 0.0, 10.0, 10.0)).copy(plantings = listOf(Planting("lavande", count = 500)))
        assertEquals(150, placePlants(g, big, lookup).size)
        assertEquals(40, placePlants(g, big, lookup, max = 40).size)
        assertTrue(placePlants(g, createZone("midplants", big.shape), lookup).isEmpty())
        for (p in a) assertTrue(p.rand in 0.0..1.0)
    }

    @Test fun etatDePlanteSaisonEtCouleurs() {
        val c = plants.getValue("cerisier")
        assertTrue(plantState(c, 4).flowering); assertFalse(plantState(c, 7).flowering)
        assertTrue(plantState(c, 1).bare); assertFalse(plantState(c, 7).bare)
        assertTrue(plantState(c, null).flowering)
        assertEquals("#ff66aa", plantState(c, null).flower); assertEquals("#2f8f3f", plantState(c, null).foliage)
        assertEquals(FOLIAGE_DEFAULT["tree"], plantState(SimplePlant("x", category = "tree"), null).foliage)
        assertEquals("Pleine floraison", monthLabel(null)); assertEquals("Mars", monthLabel(3))
        assertEquals("#000000", darken("#ffffff", 1.0)); assertEquals("#ffffff", lighten("#000000", 1.0))
    }

    @Test fun planComplet() {
        val g = jardin()
        val s = renderPlan(g, PlanOpts("plan", lookup = lookup, month = 6))
        assertEquals(1000.0, s.width); assertEquals(760.0, s.height)
        assertEquals(4, s.count("zone"))
        assertEquals(1, s.count("terrain"))
        // cotes du contour
        assertEquals(listOf("12,00 m", "8,00 m", "12,00 m", "8,00 m"), s.texts("dim").map { it.text })
        assertTrue(s.texts("zone-name").any { it.text == "Massif" })
        assertTrue(s.texts("cartouche").any { it.text == "Jardin <test>" })
        assertTrue(s.texts("cartouche").any { it.text.contains("96,0 m²") })
        assertEquals(placePlants(g, zone(g, "z-massif"), lookup).size + placePlants(g, zone(g, "z-arbre"), lookup).size + placePlants(g, zone(g, "z-haie"), lookup).size, s.count("plant-anchor"))
        // couleurs réelles : fleurs de lavande en juin, pas de fleurs de cerisier
        assertTrue(s.withTag("flower").any { (it as? PCircle)?.fill == "#7744cc" || (it as? PPoly)?.fill == "#7744cc" })
        assertFalse(s.withTag("flower").any { (it as? PCircle)?.fill == "#ff66aa" || (it as? PPoly)?.fill == "#ff66aa" })
        assertTrue(s.texts("legend").any { it.text == "Légende" } && s.texts("legend").any { it.text.startsWith("Lavande vraie") })
        // nord orienté
        assertTrue(s.texts("north").any { it.rotDeg == 20.0 })
        // aucune valeur invalide
        for (p in s.prims) if (p is PPoly) for (q in p.pts) assertTrue(q.x.isFinite() && q.y.isFinite())
    }

    @Test fun calques() {
        val g = jardin()
        val none = RenderLayers(dims = false, legend = false, names = false)
        val s = renderPlan(g, PlanOpts("plan", lookup = lookup, layers = none))
        assertEquals(0, s.count("dim")); assertEquals(0, s.count("legend-box")); assertEquals(0, s.count("plant-name"))
        val noPlants = renderPlan(g, PlanOpts("plan", lookup = lookup, layers = none.copy(plants = false)))
        assertEquals(0, noPlants.count("plant-anchor"))
        val sun = renderPlan(g.copy(sun = SunInfo("uniform", "full")), PlanOpts("plan", lookup = lookup, layers = none.copy(sun = true)))
        assertEquals(1, sun.count("sun"))
        val empty = renderPlan(createGarden("Vide"), PlanOpts())
        assertTrue(empty.prims.isNotEmpty())
        val portrait = renderPlan(g, PlanOpts(width = 600.0, height = 900.0, lookup = lookup))
        assertTrue(portrait.count("legend-box") == 1)
    }

    @Test fun vuesIsometriquesEtElevations() {
        val g = jardin()
        for (v in VIEWS) {
            val s = renderView(g, ViewOpts(v.id, 6, lookup = lookup))
            assertTrue(s.prims.isNotEmpty(), v.id)
            if (v.id != "top") { assertEquals(1, s.count("lot")); assertTrue(s.count("obstacle-house") > 0, v.id) }
            for (p in s.prims) if (p is PPoly) for (q in p.pts) assertTrue(q.x.isFinite() && q.y.isFinite(), v.id)
        }
        val a = renderView(g, ViewOpts("iso-se", lookup = lookup)); val b = renderView(g, ViewOpts("iso-nw", lookup = lookup))
        assertNotEquals(a.withTag("lot")[0], b.withTag("lot")[0])
        val flat = renderView(g, ViewOpts("front-s", lookup = lookup))
        assertTrue(flat.count("plant") > 0)
    }

    @Test fun legendeAmenagements() {
        val g = jardin().copy(items = listOf(createItem("bench", 3.0, 3.0), createItem("pergola", 8.0, 2.0)))
        val e = itemsLegendEntries(g)
        assertEquals(listOf("bench", "pergola"), e.map { it.id })
        val s = renderPlan(g, PlanOpts(lookup = lookup))
        assertTrue(s.texts("legend").any { it.text == "Aménagements" })
        assertEquals(2, s.count("item"))
    }
}

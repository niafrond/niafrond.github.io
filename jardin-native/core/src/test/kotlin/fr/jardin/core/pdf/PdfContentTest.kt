package fr.jardin.core.pdf

import fr.jardin.core.*
import kotlin.test.*

class PdfContentTest {
    private fun r(x: Double, y: Double, w: Double, h: Double) = PolygonShape(listOf(Point(x, y), Point(x + w, y), Point(x + w, y + h), Point(x, y + h)))
    private fun by(c: String) = allPlants().filter { it.category == c && it.priceEur != null }
    private fun jardin(): Garden {
        val m = createZone("midplants", r(0.0, 0.0, 6.0, 3.0)).copy(label = "Massif", plantings = listOf(Planting(by("perennial")[0].id, count = 5), Planting(by("shrub")[0].id, count = 2)))
        val l = createZone("lawn", r(0.0, 3.0, 6.0, 5.0)).copy(plantings = listOf(Planting(by("lawn")[0].id, count = 1)))
        return createGarden("Jardin d'été").copy(boundary = r(0.0, 0.0, 12.0, 8.0).points, boundaryClosed = true, zones = listOf(m, l), items = listOf(createItem("bench", 3.0, 3.0)),
            context = GardenContext(departement = "35", northAngle = 30.0))
    }

    @Test fun pdfComplet() {
        val steps = ArrayList<PdfProgress>()
        val doc = PdfContent.build(jardin(), PdfOptions(), PdfEnv(onProgress = { steps.add(it) }))
        val txt = doc.allText()
        for (s in listOf("Niveau 1 : terrain et mobilier", "Niveau 2 : zones", "Niveau 3 : plantations", "Listes de courses", "Calendrier annuel", "Arrosage", "Sommaire", "Fournitures estimées", "Liste globale"))
            assertTrue(txt.contains(s), s)
        assertTrue(doc.pages.size > 8)
        assertTrue(doc.pages.first().ops.any { it is LinkOp })
        assertEquals(PlanLayers.ALL.toSet(), doc.layers)
        val layered = doc.pages.flatMap { it.ops }.mapNotNull { it.layer }.toSet()
        assertTrue(PlanLayers.ZONES in layered && PlanLayers.PLANTS in layered)
        assertTrue(steps.last().percent == 100)
    }

    @Test fun optionsEtAnnulation() {
        val g = jardin()
        val min = PdfContent.build(g, PdfOptions(level1 = false, level2 = false, level3 = false, layers = false, zonePages = false, advice = false, shopping = false))
        assertTrue(min.pages.size <= 3)
        assertFalse(min.allText().contains("Niveau 1"))
        assertFailsWith<PdfCancelled> { PdfContent.build(g, PdfOptions(), PdfEnv(isCancelled = { true })) }
        val o = PdfOptions(format = "a3", month = 6, iso = true)
        assertEquals(o, PdfOptions.fromJson(o.toJson()))
        assertTrue(PdfOptions().asSimplified().simplified)
    }

    @Test fun texteWinAnsi() {
        assertEquals("Été -> ok", PdfText.safe("Été → ok 🌿").trim())
        assertTrue(PdfText.wrap("un deux trois quatre cinq six sept huit neuf dix", 60.0, 9.0).size > 1)
    }

    @Test fun jardinVide() {
        val doc = PdfContent.build(createGarden("Vide"), PdfOptions(), PdfEnv())
        assertTrue(doc.allText().contains("Aucune zone"))
    }
}

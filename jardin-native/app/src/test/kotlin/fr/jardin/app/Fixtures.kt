package fr.jardin.app

import fr.jardin.core.*

/** Jardins de test construits par le noyau (même enchaînement que `JourneyTest` du noyau). */
object Fixtures {
    private fun r(x: Double, y: Double, w: Double, h: Double) = PolygonShape(listOf(Point(x, y), Point(x + w, y), Point(x + w, y + h), Point(x, y + h)))

    fun planned(name: String = "Jardin test"): Garden {
        var g = createGarden(name)
        g = g.copy(context = g.context.copy(region = "Auvergne-Rhône-Alpes", departement = "69", northAngle = 0.0, orientation = "180"))
        g = g.copy(boundary = r(0.0, 0.0, 14.0, 10.0).points, boundaryClosed = true, items = listOf(createItem("bench", 3.0, 3.0)))
        g = g.copy(
            zones = listOf(createZone("midplants", r(1.0, 1.0, 5.0, 3.0)), createZone("lawn", r(1.0, 5.0, 6.0, 4.0)), createZone("vegetable", r(8.0, 1.0, 4.0, 3.0))),
            wishedZoneTypes = listOf("midplants", "lawn", "vegetable"),
        )
        val sels = Recommend.suggestForGarden(g, seed = 7)
        return g.copy(zones = g.zones.map { z -> sels.firstOrNull { it.zoneId == z.id }?.let { z.copy(plantings = it.selection) } ?: z })
    }

    fun validated(name: String = "Jardin validé"): Garden =
        planned(name).let { it.copy(status = "validated", plan = it.plan.copy(validatedAt = "2026-06-15T10:00:00Z")) }
}

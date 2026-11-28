package fr.jardin.core.render

import fr.jardin.core.*
import kotlinx.serialization.json.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.test.*

/** Parité avec le JS (`tools/golden-render.mjs`) : placement, emprise du plan, cotes, noms, comptages, projection isométrique. */
class RenderGoldenTest {
    private val g = loadGolden("render")
    private val gardens = goldenGardens(g)
    private val lookup: PlantLookup = goldenLookup(g)
    private val out = g["out"]!!.jsonArray

    @Test fun placementsIdentiques() {
        gardens.forEachIndexed { gi, ga ->
            val exp = out[gi].jsonObject["placements"]!!.jsonArray
            assertEquals(ga.zones.size, exp.size)
            ga.zones.forEachIndexed { zi, z ->
                val e = exp[zi].jsonObject["plants"]!!.jsonArray
                val a = placePlants(ga, z, lookup)
                assertEquals(e.size, a.size, "jardin $gi zone ${z.id}")
                e.forEachIndexed { i, ep ->
                    val o = ep.jsonObject; val p = a[i]; val w = "jardin $gi zone ${z.id} plant $i"
                    assertEquals(o["id"]!!.jsonPrimitive.content, p.plant.id, w)
                    assertEquals(o["fill"]!!.jsonPrimitive.boolean, p.fill, w)
                    assertEquals(o["x"]!!.jsonPrimitive.double, p.x, 1e-5, w); assertEquals(o["y"]!!.jsonPrimitive.double, p.y, 1e-5, w)
                    assertEquals(o["r"]!!.jsonPrimitive.double, p.r, 1e-5, w); assertEquals(o["rand"]!!.jsonPrimitive.double, p.rand, 1e-5, w)
                    if (!p.fill) assertEquals(o["family"]!!.jsonPrimitive.content, p.family, w)
                }
            }
        }
    }

    @Test fun planComparable() {
        gardens.forEachIndexed { gi, ga ->
            val e = out[gi].jsonObject["plan"]!!.jsonObject
            val s = renderPlan(ga, PlanOpts("plan", lookup = lookup, layers = RenderLayers(dims = true, legend = true, names = true)))
            assertEquals(e["zoneCount"]!!.jsonPrimitive.int, s.count("zone"), "jardin $gi zones")
            assertEquals(e["plantCount"]!!.jsonPrimitive.int, s.count("plant-anchor"), "jardin $gi plants")
            assertEquals(e["dims"]!!.jsonArray.map { it.jsonPrimitive.content }, s.texts("dim").map { it.text }, "jardin $gi cotes")
            assertEquals(e["zoneNames"]!!.jsonArray.map { it.jsonPrimitive.content }, s.texts("zone-name").map { it.text }, "jardin $gi noms")
            val t = e["terrain"]
            if (t is JsonArray) {
                val terrain = s.withTag("terrain").filterIsInstance<PPoly>().first()
                assertEquals(t.size, terrain.pts.size)
                t.forEachIndexed { i, p -> assertEquals(p.jsonArray[0].jsonPrimitive.double, terrain.pts[i].x, 0.011, "jardin $gi x$i"); assertEquals(p.jsonArray[1].jsonPrimitive.double, terrain.pts[i].y, 0.011, "jardin $gi y$i") }
            }
        }
    }

    @Test fun isometriqueTerrain() {
        gardens.forEachIndexed { gi, ga ->
            val e = out[gi].jsonObject["iso"]
            if (e !is JsonArray) return@forEachIndexed
            val s = renderView(ga, ViewOpts("iso-se", lookup = lookup, layers = RenderLayers(legend = false, cartouche = false)))
            val lot = s.withTag("lot").filterIsInstance<PPoly>().first().pts
            fun norm(l: List<Pair<Double, Double>>): List<Pair<Double, Double>> {
                val x0 = l.minOf { it.first }; val y0 = l.minOf { it.second }; val w = max(1e-9, l.maxOf { it.first } - x0)
                return l.map { (it.first - x0) / w to (it.second - y0) / w }
            }
            val a = norm(e.map { it.jsonArray[0].jsonPrimitive.double to it.jsonArray[1].jsonPrimitive.double })
            val b = norm(lot.map { it.x to it.y })
            assertEquals(a.size, b.size)
            a.forEachIndexed { i, p -> assertEquals(p.first, b[i].first, 0.01, "jardin $gi iso x$i"); assertEquals(p.second, b[i].second, 0.01, "jardin $gi iso y$i") }
        }
    }
}

package fr.jardin.core.gl

import fr.jardin.core.*
import kotlinx.serialization.json.*
import java.time.LocalDate
import kotlin.test.*

class GlSeasonGoldenTest {
    private val o = loadGolden("gl-season")
    private fun d(e: JsonElement) = e.jsonPrimitive.double
    private fun s(e: JsonElement?) = e!!.jsonPrimitive.content

    @Test fun etatsSaisonniers() {
        val doys = o["doys"]!!.jsonArray.map { d(it) }
        for (pe in o["plants"]!!.jsonArray) {
            val j = pe.jsonObject; val id = s(j["id"])
            val gp = GlPlant.slim(Catalog.getPlant(id)!!)
            assertEquals(s(j["hue"]), autumnHue(gp), "hue $id")
            doys.forEachIndexed { i, doy ->
                val e = j["states"]!!.jsonArray[i].jsonObject; val a = plantSeasonState(gp, doy)
                val tag = "$id@$doy"
                assertEquals(s(e["kind"]), a.kind, tag); assertEquals(e["bare"]!!.jsonPrimitive.boolean, a.bare, tag); assertEquals(s(e["hue"]), a.hue, tag)
                for ((k, v) in listOf("leafDensity" to a.leafDensity, "spring" to a.spring, "tint" to a.tint, "scaleY" to a.scaleY, "flower" to a.flower))
                    assertEquals(d(e[k]!!), v, 1e-9, "$tag.$k")
                assertEquals(d(j["fruit"]!!.jsonArray[i]), fruitAmount(gp, doy), 1e-9, "fruit $tag")
            }
        }
    }

    @Test fun fonctions() {
        for (e in o["flower"]!!.jsonArray) { val j = e.jsonObject; assertEquals(d(j["r"]!!), flowerAmount(j["b"]!!.jsonArray.map { it.jsonPrimitive.int }, d(j["d"]!!)), 1e-9) }
        val doys = o["doys"]!!.jsonArray.map { d(it) }
        doys.forEachIndexed { i, x ->
            assertEquals(d(o["dorm"]!!.jsonArray[i]), dormancy(x), 1e-9)
            assertEquals(d(o["warm"]!!.jsonArray[i].jsonArray[0]), seasonWarmth(x), 1e-9)
            assertEquals(d(o["warm"]!!.jsonArray[i].jsonArray[1]), leafFall(x), 1e-9)
        }
        for (e in o["ground"]!!.jsonArray) {
            val j = e.jsonObject; val r = j["r"]!!.jsonObject; val g = groundState(d(j["d"]!!), d(j["dry"]!!))
            assertEquals(s(r["lawnTint"]), g.lawnTint); assertEquals(s(r["groundTint"]), g.groundTint); assertEquals(d(r["dryness"]!!), g.dryness, 1e-9)
        }
        for (e in o["names"]!!.jsonArray) {
            val j = e.jsonObject; val lat = d(j["lat"]!!); val dd = d(j["d"]!!)
            assertEquals(s(j["n"]), seasonName(dd, lat)); assertEquals(d(j["sd"]!!), seasonDoy(dd, lat), 1e-9)
        }
        for (e in o["labels"]!!.jsonArray) {
            val j = e.jsonObject; val dt = LocalDate.of(j["y"]!!.jsonPrimitive.int, j["m"]!!.jsonPrimitive.int + 1, j["d"]!!.jsonPrimitive.int)
            assertEquals(s(j["label"]), seasonLabel(dt, d(j["lat"]!!))); assertEquals(j["doy"]!!.jsonPrimitive.int, dayOfYear(dt))
        }
        for (e in o["mix"]!!.jsonArray) { val j = e.jsonObject; assertEquals(s(j["r"]), mixHex(s(j["a"]), s(j["b"]), d(j["t"]!!))) }
    }

    @Test fun qualite() {
        for (e in o["auto"]!!.jsonArray) { val j = e.jsonObject; assertEquals(s(j["r"]), autoQuality((j["g"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content, j["mobile"]!!.jsonPrimitive.boolean), j.toString()) }
        for (e in o["resolve"]!!.jsonArray) {
            val j = e.jsonObject; val oo = j["o"]!!.jsonObject; val r = j["r"]!!.jsonObject
            val q = resolveQuality(s(j["id"]), oo["maxTextureSize"]?.jsonPrimitive?.int ?: 4096, oo["dpr"]?.jsonPrimitive?.double ?: 1.0, oo["mobile"]?.jsonPrimitive?.boolean ?: false, oo["strongGpu"]?.jsonPrimitive?.boolean ?: false)
            val tag = j.toString().take(120)
            assertEquals(r["shadow"]!!.jsonPrimitive.int, q.shadow, tag); assertEquals(d(r["pixelRatio"]!!), q.pixelRatio, 1e-9, tag)
            assertEquals(r["msaa"]!!.jsonPrimitive.boolean, q.msaa, tag); assertEquals(d(r["density"]!!), q.density, 1e-9, tag)
            assertEquals(r["photoWidth"]!!.jsonPrimitive.int, q.photoWidth, tag); assertEquals(r["photoPasses"]!!.jsonPrimitive.int, q.photoPasses, tag)
            assertEquals(r["particles"]!!.jsonPrimitive.int, q.particles, tag); assertEquals(r["detail"]!!.jsonPrimitive.int, q.detail, tag)
        }
        QUALITY_ORDER.forEachIndexed { i, id -> assertEquals((o["lower"]!!.jsonArray[i] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content, lowerQuality(id)) }
    }
}

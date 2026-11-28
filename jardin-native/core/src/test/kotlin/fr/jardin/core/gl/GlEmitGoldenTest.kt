package fr.jardin.core.gl

import fr.jardin.core.*
import kotlinx.serialization.json.*
import kotlin.math.abs
import kotlin.test.*

class GlEmitGoldenTest {
    private val o = loadGolden("gl-emit")
    private val gardens = o["gardens"]!!.jsonObject.mapValues { JardinJson.json.decodeFromJsonElement(Garden.serializer(), it.value) }

    private fun near(e: Double, a: Double, msg: String) = assertTrue(abs(e - a) <= 1e-4 * maxOf(1.0, abs(e)), "$msg : attendu=$e obtenu=$a")

    @Test fun golden() {
        var instances = 0
        for (ce in o["cases"]!!.jsonArray) {
            val c = ce.jsonObject
            val name = c["name"]!!.jsonPrimitive.content
            val age = c["age"]!!.jsonPrimitive.double; val density = c["density"]!!.jsonPrimitive.double
            val jobs = jobsForGarden(gardens.getValue(name), age = age, density = density)
            val exp = c["res"]!!.jsonArray
            assertEquals(exp.size, jobs.size, "$name/$age jobs")
            jobs.forEachIndexed { ji, job ->
                val r = runJob(job); val e = exp[ji].jsonObject
                val tag = "$name/$age/${job.zoneId}"
                assertEquals(e["zoneId"]!!.jsonPrimitive.content, r.zoneId)
                assertEquals(e["count"]!!.jsonPrimitive.int, r.count, "$tag count")
                val ids = r.placed.map { it.plantId }.distinct()
                assertEquals(e["ids"]!!.jsonArray.map { it.jsonPrimitive.content }, ids, "$tag ids")
                val rec = e["rec"]!!.jsonArray.map { it.jsonPrimitive.double }
                for (i in rec.indices) {
                    val p = r.placed[i / 6]
                    val v = when (i % 6) { 0 -> p.x; 1 -> p.y; 2 -> p.rot; 3 -> p.seed; 4 -> ids.indexOf(p.plantId).toDouble(); else -> p.aux }
                    assertTrue(abs(rec[i] - v) < 1e-4, "$tag rec[$i] ${rec[i]} vs $v")
                }
                val eg = e["groups"]!!.jsonArray
                assertEquals(eg.size, r.groups.size, "$tag groups")
                eg.forEachIndexed { gi, gj ->
                    val g = r.groups[gi]; val j = gj.jsonObject
                    assertEquals(j["plantId"]!!.jsonPrimitive.content, g.plantId, "$tag plantId"); assertEquals(j["part"]!!.jsonPrimitive.content, g.part, "$tag part")
                    assertEquals(j["n"]!!.jsonPrimitive.int, g.n, "$tag ${g.plantId}/${g.part} n")
                    near(j["mSum"]!!.jsonPrimitive.double, g.matrices.sumOf { it.toDouble() }, "$tag ${g.plantId}/${g.part} mSum")
                    near(j["tSum"]!!.jsonPrimitive.double, g.tints.sumOf { it.toDouble() }, "$tag ${g.plantId}/${g.part} tSum")
                    j["mFirst"]!!.jsonArray.forEachIndexed { k, v -> near(v.jsonPrimitive.double, g.matrices[k].toDouble(), "$tag ${g.plantId}/${g.part} m[$k]") }
                    instances += g.n
                }
            }
        }
        assertTrue(instances > 1000, "instances=$instances")
    }
}

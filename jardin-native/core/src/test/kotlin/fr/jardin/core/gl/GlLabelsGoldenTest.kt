package fr.jardin.core.gl

import fr.jardin.core.*
import kotlinx.serialization.json.*
import kotlin.test.*

internal fun jg(g: LabelGroup): JsonElement = buildJsonObject {
    put("key", g.key); put("plantId", jstr(g.plantId)); put("zoneId", jstr(g.zoneId)); put("name", g.name); put("latin", g.latin); put("count", g.count)
    put("heightM", jn(g.heightM)); put("widthM", jn(g.widthM))
    put("anchor", buildJsonObject { put("x", jn(g.anchor.x)); put("y", jn(g.anchor.y)); put("z", jn(g.anchor.z)) })
    put("radius", jn(g.radius)); put("priority", jn(g.priority))
    put("colors", buildJsonObject { put("flower", jstr(g.colors.flower)); put("foliage", g.colors.foliage) })
    put("habit", g.habit); put("source", g.source); put("essence", g.essence)
    put("renderIds", JsonArray(g.renderIds.map { JsonPrimitive(it) }))
    put("zones", JsonArray(g.zones.map { z -> buildJsonObject { put("id", z.id); put("label", z.label) } }))
    put("bloom", JsonArray(g.bloom.map { JsonPrimitive(it) }))
    g.priceEur?.let { put("priceEur", jn(it)) }; put("priceUnit", g.priceUnit)
    put("photo", buildJsonObject { put("id", g.photo.id); put("commonName", g.photo.commonName); put("latinName", g.photo.latinName); put("wiki", jstr(g.photo.wiki)) })
    put("individual", g.individual); put("tree", g.tree); put("ghost", g.ghost); put("hAdult", jn(g.hAdult)); put("fixedH", g.fixedH); put("seasonKind", g.seasonKind)
}

class GlLabelsGoldenTest {
    private val o = loadGolden("gl-labels")
    private val gardens = o["gardens"]!!.jsonObject.mapValues { JardinJson.json.decodeFromJsonElement(Garden.serializer(), it.value) }

    private fun projOf(groups: List<LabelGroup>): Map<String, Projected> {
        val m = HashMap<String, Projected>()
        groups.forEachIndexed { i, x -> m[x.key] = Projected((80 + (i * 137) % 1100).toDouble(), (60 + (i * 89) % 680).toDouble()) }
        if (groups.size > 1) m[groups[1].key] = Projected(5.0, 5.0)
        if (groups.size > 2) m[groups[2].key] = Projected(300.0, 300.0, behind = true)
        return m
    }
    private fun jp(p: Placement) = buildJsonObject {
        put("key", p.key); put("ax", jn(p.ax)); put("ay", jn(p.ay)); put("rect", buildJsonObject { put("x", jn(p.rect.x)); put("y", jn(p.rect.y)); put("w", jn(p.rect.w)); put("h", jn(p.rect.h)) })
        put("lines", p.lines); put("latin", p.latin); put("slot", p.slot)
    }

    @Test fun golden() {
        var nGroups = 0
        for (ce in o["cases"]!!.jsonArray) {
            val c = ce.jsonObject
            val name = c["name"]!!.jsonPrimitive.content
            val age = c["age"]!!.jsonPrimitive.double
            val month = c["month"]!!.jsonPrimitive.intOrNull
            val groups = buildLabelGroups(gardens.getValue(name), age = age, month = month)
            val tag = "$name/$age/$month"
            assertJsonClose(c["groups"], JsonArray(groups.map { jg(it) }), tag)
            nGroups += groups.size
            c["fiche"]!!.jsonArray.forEachIndexed { i, f ->
                assertJsonClose(f, JsonArray(ficheRows(groups[i]).map { buildJsonObject { put("label", it.label); put("value", it.value) } }), "$tag.fiche[$i]")
            }
            for ((e, ids) in c["ess"]!!.jsonObject) assertEquals(ids.jsonArray.map { it.jsonPrimitive.content }, renderIdsOfEssence(groups, e).toList(), "$tag.ess.$e")
            val proj = projOf(groups)
            val opts = listOf(
                DeclutterOptions(), DeclutterOptions(latin = true, maxLabels = 30), DeclutterOptions(mobile = true), DeclutterOptions(distance = 4.0),
                DeclutterOptions(dense = true, safe = listOf(Rect(0.0, 0.0, 1280.0, 50.0))),
            )
            val dj = c["declutter"]!!.jsonArray
            opts.forEachIndexed { i, op -> assertJsonClose(dj[i], JsonArray(declutter(groups, proj, op).map { jp(it) }), "$tag.declutter[$i]") }
            val prev = dj[1].jsonArray.associate { it.jsonObject["key"]!!.jsonPrimitive.content to (it.jsonObject["slot"]!!.jsonPrimitive.int + 1) % 4 }
            val h = declutter(groups, proj, DeclutterOptions(latin = true, maxLabels = 30, previous = prev))
            assertJsonClose(c["hyst"], JsonArray(h.map { buildJsonObject { put("key", it.key); put("rect", buildJsonObject { put("x", jn(it.rect.x)); put("y", jn(it.rect.y)); put("w", jn(it.rect.w)); put("h", jn(it.rect.h)) }); put("slot", it.slot) } }), "$tag.hyst")
            for (cm in c["cams"]!!.jsonArray) {
                val cj = cm.jsonObject["cam"]!!.jsonObject
                val cam = V3(cj["x"]!!.jsonPrimitive.double, cj["y"]!!.jsonPrimitive.double, cj["z"]!!.jsonPrimitive.double)
                assertEquals(cm.jsonObject["occ"]!!.jsonArray.map { it.jsonPrimitive.content }, occludedKeys(groups, cam).toList(), "$tag.occ")
                if (groups.isNotEmpty()) assertEquals(cm.jsonObject["keep"]!!.jsonArray.map { it.jsonPrimitive.content }, occludedKeys(groups, cam, groups[0].key).toList(), "$tag.keep")
            }
        }
        assertTrue(nGroups > 20)
    }

    @Test fun estimate() {
        for (e in o["est"]!!.jsonArray) {
            val j = e.jsonObject
            assertEquals(j["r"]!!.jsonPrimitive.double, estimateWidth(j["t"]!!.jsonPrimitive.content, j["size"]!!.jsonPrimitive.double, j["italic"]!!.jsonPrimitive.boolean), 1e-9)
        }
    }
}

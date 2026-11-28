package fr.jardin.core.webedit

import fr.jardin.core.*
import kotlinx.serialization.json.*
import kotlin.test.*

class WebEditorTest {
    private fun sample(): Garden = createGarden("Test").copy(
        id = "g_1", createdAt = "2026-01-01T00:00:00.000Z", updatedAt = "2026-01-02T00:00:00.000Z", status = "validated",
        boundary = listOf(Point(0.0, 0.0), Point(10.0, 0.0), Point(10.0, 8.0), Point(0.0, 8.0)), boundaryClosed = true,
        obstacles = listOf(Obstacle(id = "o1", kind = "tree", center = Point(2.0, 2.0), radius = 1.0, height = 4.0)),
        items = listOf(Item(id = "i1", kind = "table", x = 3.0, y = 3.0)),
        zones = listOf(Zone(id = "z1", type = "lawn", label = "Pelouse", shape = PolygonShape(listOf(Point(1.0, 1.0), Point(5.0, 1.0), Point(5.0, 4.0))), ambiance = "zen")),
        sun = SunInfo("map", null, listOf(SunRegion("full", listOf(Point(0.0, 0.0), Point(2.0, 0.0), Point(2.0, 2.0))))),
        plan = Plan(svg = "<svg/>", validatedAt = "2026-01-02T00:00:00.000Z"),
    )

    private fun initGarden(g: Garden, step: String = "boundary"): JsonObject =
        Json.parseToJsonElement(WebEditor.initJson(g, step)).jsonObject["garden"]!!.jsonObject

    @Test fun etapes() {
        assertEquals(listOf("boundary", "sun", "items", "zones", "beds"), WebEditor.STEPS)
        assertTrue(WebEditor.handles("zones")); assertFalse(WebEditor.handles("render")); assertFalse(WebEditor.handles(null))
        assertEquals("https://appassets.androidplatform.net/assets/editor-host.html", WebEditor.hostPageUrl())
        assertEquals("https://appassets.androidplatform.net/assets/qr-host.html", WebEditor.pageUrl(WebEditor.QR_PAGE))
    }

    @Test fun documentInitial() {
        val o = Json.parseToJsonElement(WebEditor.initJson(sample(), "sun")).jsonObject
        assertEquals("sun", o["step"]!!.jsonPrimitive.content)
        assertEquals(WebEditor.STEPS, o["steps"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals("g_1", o["garden"]!!.jsonObject["id"]!!.jsonPrimitive.content)
        // plan allégé pour le web
        assertTrue(o["garden"]!!.jsonObject["plan"]!!.jsonObject["svg"] is JsonNull)
        // étape non gérée : repli sur la première
        assertEquals("boundary", Json.parseToJsonElement(WebEditor.initJson(sample(), "render")).jsonObject["step"]!!.jsonPrimitive.content)
    }

    @Test fun allerRetourSansModification() {
        val g = sample()
        val back = EditorMerge.merge(g, initGarden(g).toString())
        val m = assertIs<MergeResult.Merged>(back)
        assertFalse(m.changed)
        assertEquals(g, m.garden)
    }

    @Test fun modificationsDuWebFusionnees() {
        val g = sample()
        // le web ajoute une ouverture, une arête de côté avec matériau, un obstacle, une région de soleil, renomme une zone
        val o = initGarden(g).toMutableMap()
        o["name"] = JsonPrimitive("Mon jardin 2")
        o["obstacles"] = JsonArray(o["obstacles"]!!.jsonArray + Json.parseToJsonElement("""{"id":"o2","kind":"house","points":[{"x":0,"y":0},{"x":3,"y":0},{"x":3,"y":2}],"height":6,"material":"brick"}"""))
        o["boundaryEdges"] = Json.parseToJsonElement("""[{"kind":"wall","height":1.8,"material":"stone"},{"kind":"open"}]""")
        o["openings"] = Json.parseToJsonElement("""[{"id":"op1","kind":"gate","ref":{"type":"edge","side":1},"t":0.4,"width":1.2,"swing":"out"}]""")
        o["sun"] = Json.parseToJsonElement("""{"mode":"map","uniform":null,"regions":[{"level":"shade","points":[{"x":1,"y":1},{"x":2,"y":1},{"x":2,"y":2}]}]}""")
        val z = o["zones"]!!.jsonArray[0].jsonObject.toMutableMap(); z["ambiance"] = JsonPrimitive("romantique"); z["label"] = JsonPrimitive("Pelouse romantique")
        o["zones"] = JsonArray(listOf(JsonObject(z)))
        val m = assertIs<MergeResult.Merged>(EditorMerge.merge(g, JsonObject(o).toString()))
        assertTrue(m.changed)
        val r = m.garden
        assertEquals("Mon jardin 2", r.name)
        assertEquals(2, r.obstacles.size); assertEquals("brick", r.obstacles[1].material)
        assertEquals("stone", r.boundaryEdges[0].material); assertEquals(1.8, r.boundaryEdges[0].height)
        assertEquals("out", r.openings.single().swing); assertEquals(1, r.openings.single().ref.side)
        assertEquals("shade", r.sun.regions.single().level)
        assertEquals("romantique", r.zones.single().ambiance)
        // identité, statut et plan natifs conservés
        assertEquals("validated", r.status); assertEquals("<svg/>", r.plan.svg); assertEquals(g.createdAt, r.createdAt); assertEquals(g.updatedAt, r.updatedAt)
        // les champs non touchés restent intacts
        assertEquals(g.items, r.items); assertEquals(g.boundary, r.boundary)
    }

    @Test fun refus() {
        val g = sample()
        assertIs<MergeResult.Rejected>(EditorMerge.merge(g, "pas du json"))
        assertIs<MergeResult.Rejected>(EditorMerge.merge(g, """{"id":"autre","name":"x"}"""))
        assertEquals(g, EditorMerge.apply(g, "pas du json"))
        assertEquals(g, EditorMerge.apply(g, """{"id":"autre"}"""))
        assertIs<MergeResult.Rejected>(EditorMerge.merge(g, "x".repeat(EditorMessage.MAX_GARDEN_CHARS + 1)))
    }

    @Test fun messagesDuPont() {
        assertEquals(EditorMessage.Ready, EditorMessage.parse("""{"t":"ready"}"""))
        assertEquals(EditorMessage.Close, EditorMessage.parse("""{"t":"close"}"""))
        assertEquals(EditorMessage.Step("sun"), EditorMessage.parse("""{"t":"step","id":"sun"}"""))
        assertNull(EditorMessage.parse("""{"t":"step","id":"nimporte"}"""))
        assertEquals(EditorMessage.Leave("plants"), EditorMessage.parse("""{"t":"leave","to":"plants"}"""))
        assertEquals(EditorMessage.Leave("advice"), EditorMessage.parse("""{"t":"leave","to":"advice"}"""))
        assertEquals(EditorMessage.Leave("home"), EditorMessage.parse("""{"t":"leave","to":"home"}"""))
        assertNull(EditorMessage.parse("""{"t":"leave","to":"../x"}"""))
        assertEquals(EditorMessage.Error("init", "boum"), EditorMessage.parse("""{"t":"error","code":"init","message":"boum"}"""))
        assertNull(EditorMessage.parse("n'importe quoi")); assertNull(EditorMessage.parse("""{"t":"?"}""")); assertNull(EditorMessage.parse("""{"t":"change"}"""))
        assertNull(EditorMessage.parse("""{"t":"change","garden":"texte"}"""))
        val c = assertIs<EditorMessage.Change>(EditorMessage.parse("""{"t":"change","garden":{"id":"g_1","name":"A"}}"""))
        assertEquals("g_1", Json.parseToJsonElement(c.garden).jsonObject["id"]!!.jsonPrimitive.content)
    }

    @Test fun qrPetitJardin() {
        val r = QrShare.prepare(sample().copy(plan = Plan()))
        assertTrue(r.link.startsWith("https://niafrond.github.io/jardin/#/import/v2"))
        assertEquals("jardin://import/${r.code}", r.appLink)
        assertTrue(r.qrFits, "un petit jardin tient dans un QR")
        assertTrue(r.link.length <= Transfer.QR_MAX_BYTES)
        assertNull(r.qrMessage); assertNull(r.longLinkNotice)
        // le code se relit
        assertEquals("Test", Transfer.decodeGarden(r.code).name)
    }

    @Test fun qrTropGros() {
        val rnd = java.util.Random(7)
        val zones = (0 until 120).map { i ->
            Zone(id = "z$i", type = "lawn", shape = PolygonShape((0 until 12).map { Point(rnd.nextDouble() * 100, rnd.nextDouble() * 100) }))
        }
        val r = QrShare.prepare(sample().copy(zones = zones, plan = Plan()))
        assertFalse(r.qrFits)
        assertEquals(QrShare.TOO_BIG_MESSAGE, r.qrMessage)
        assertNotNull(r.longLinkNotice)
        // limite exacte : lien <= 2000 et code + 80 <= 2000
        assertTrue(QrShare.fromCode("v2." + "a".repeat(1900)).qrFits)
        assertFalse(QrShare.fromCode("v2." + "a".repeat(1930)).qrFits)
    }

    @Test fun messageQr() {
        assertEquals(QrMessage(true, null), QrMessage.parse("""{"t":"qr","ok":true}"""))
        assertEquals(QrMessage(false, "too-big"), QrMessage.parse("""{"t":"qr","ok":false,"reason":"too-big"}"""))
        assertNull(QrMessage.parse("""{"t":"ready"}""")); assertNull(QrMessage.parse("nimporte quoi"))
    }
}

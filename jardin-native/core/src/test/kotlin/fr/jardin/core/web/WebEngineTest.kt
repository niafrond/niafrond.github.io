package fr.jardin.core.web

import fr.jardin.core.pdf.PdfOptions
import fr.jardin.core.web3d.BridgeMessage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import kotlin.test.*

class WebEngineTest {
    private val enc = Base64.getEncoder()

    @Test fun parseHostMessages() {
        assertEquals(HostMessage.Progress(42, "Plan"), HostMessage.parse("""{"t":"progress","pct":42,"label":"Plan"}"""))
        assertEquals(HostMessage.Progress(100, ""), HostMessage.parse("""{"t":"progress","pct":900}"""))
        assertEquals(HostMessage.PdfDone("a.pdf", 12), HostMessage.parse("""{"t":"pdf-done","filename":"a.pdf","pages":12}"""))
        assertEquals(HostMessage.PdfError("x", "Plan", true, "d"), HostMessage.parse("""{"t":"pdf-error","message":"x","step":"Plan","cancelled":true,"diag":"d"}"""))
        assertEquals(HostMessage.Validated("2026-01-02T00:00:00Z"), HostMessage.parse("""{"t":"validated","validatedAt":"2026-01-02T00:00:00Z"}"""))
        assertEquals(HostMessage.Validated(null), HostMessage.parse("""{"t":"validated"}"""))
        assertEquals(HostMessage.Back, HostMessage.parse("""{"t":"back"}"""))
        assertEquals(HostMessage.OpenPdf, HostMessage.parse("""{"t":"pdf"}"""))
        assertEquals(HostMessage.Open3d, HostMessage.parse("""{"t":"view3d"}"""))
        assertEquals(HostMessage.OpenAdvice, HostMessage.parse("""{"t":"advice"}"""))
        // messages de la vue 3D relayés tels quels
        assertEquals(HostMessage.Bridge(BridgeMessage.Ready), HostMessage.parse("""{"t":"ready"}"""))
        assertIs<HostMessage.Bridge>(HostMessage.parse("""{"t":"file-end","id":"f"}"""))
        assertNull(HostMessage.parse("n'importe quoi")); assertNull(HostMessage.parse("""{"t":"?"}"""))
    }

    @Test fun streamingAssembly() {
        val data = ByteArray(300_000) { (it * 31).toByte() }
        val step = 96 * 1024
        val parts = (0 until data.size step step).map { data.copyOfRange(it, minOf(it + step, data.size)) }
        val msgs = mutableListOf<BridgeMessage>(BridgeMessage.FileBegin("p", "jardin.pdf", "application/pdf", parts.size))
        parts.forEachIndexed { i, p -> msgs += BridgeMessage.FileChunk("p", i, enc.encodeToString(p)) }
        msgs += BridgeMessage.FileEnd("p")
        assertContentEquals(data, StreamingAssembler.toBytes(msgs))

        val bos = ByteArrayOutputStream(); val a = StreamingAssembler(bos)
        assertEquals(0.0, a.fraction())
        a.accept(msgs[0]); a.accept(msgs[1])
        assertEquals(1.0 / parts.size, a.fraction(), 1e-9)
        msgs.drop(2).dropLast(1).forEach { a.accept(it) }
        val done = a.accept(msgs.last())!!
        assertEquals(data.size.toLong(), done.bytes); assertEquals("application/pdf", done.mime)
    }

    @Test fun streamingErrors() {
        val a = StreamingAssembler(ByteArrayOutputStream())
        assertFailsWith<IllegalStateException> { a.accept(BridgeMessage.FileChunk("p", 0, "AA==")) }
        a.accept(BridgeMessage.FileBegin("p", "a.pdf", "application/pdf", 2))
        assertFailsWith<IllegalStateException> { a.accept(BridgeMessage.FileChunk("p", 1, "AA==")) }   // hors ordre
        a.accept(BridgeMessage.FileChunk("p", 0, "AA=="))
        assertFailsWith<IllegalStateException> { a.accept(BridgeMessage.FileEnd("p")) }                 // tronçon manquant
        assertFailsWith<IllegalStateException> { a.accept(BridgeMessage.FileBegin("q", "b.pdf", "application/pdf", 1)) } // déjà en cours
    }

    @Test fun optionsToJson() {
        val o = PdfOptions(format = "a3", level2 = false, iso = true, month = 5, photos = false)
        val j = Json.parseToJsonElement(o.toJson()).jsonObject
        assertEquals("a3", j["format"]!!.jsonPrimitive.content)
        assertFalse(j["l2"]!!.jsonPrimitive.boolean); assertTrue(j["l1"]!!.jsonPrimitive.boolean)
        assertTrue(j["iso"]!!.jsonPrimitive.boolean); assertFalse(j["photos"]!!.jsonPrimitive.boolean)
        assertEquals(5, j["month"]!!.jsonPrimitive.int)
        // clés attendues par `toPdfOptions` de ui/pdf-dialog.js
        for (k in listOf("simplified", "format", "l1", "l2", "l3", "zonePages", "advice", "shopping", "photos", "iso", "layers", "month")) assertTrue(k in j, k)
        assertTrue((Json.parseToJsonElement(PdfOptions().toJson()) as JsonObject)["month"]!!.toString() == "null")
        assertEquals(o, PdfOptions.fromJson(o.toJson()))
        val s = Json.parseToJsonElement(PdfOptions().asSimplified().toJson()).jsonObject
        assertTrue(s["simplified"]!!.jsonPrimitive.boolean); assertFalse(s["layers"]!!.jsonPrimitive.boolean); assertFalse(s["iso"]!!.jsonPrimitive.boolean)
    }

    @Test fun pdfStates() {
        var s: WebPdfState = WebPdfState.Starting
        s = WebPdf.reduce(s, HostMessage.Bridge(BridgeMessage.Ready)); assertIs<WebPdfState.Running>(s)
        s = WebPdf.reduce(s, HostMessage.Progress(50, "Fiches")); assertEquals(WebPdfState.Running(44, "Fiches"), s)
        s = WebPdf.reduce(s, HostMessage.PdfDone("jardin.pdf", 9)); assertEquals(WebPdfState.Done("jardin.pdf", 9), s)
        // un état terminal ne bouge plus
        assertEquals(s, WebPdf.reduce(s, HostMessage.PdfError("x", "", false, "")))
        assertFalse(WebPdf.shouldFallback(s))

        val failed = WebPdf.reduce(WebPdfState.Running(10, ""), HostMessage.PdfError("canvas", "Plan", false, ""))
        assertEquals(WebPdfState.Failed("canvas (étape : Plan)"), failed); assertTrue(WebPdf.shouldFallback(failed))
        val js = WebPdf.reduce(WebPdfState.Starting, HostMessage.Bridge(BridgeMessage.Error("js", "boum")))
        assertIs<WebPdfState.Failed>(js); assertTrue(WebPdf.shouldFallback(js))
        val c = WebPdf.reduce(WebPdfState.Running(10, ""), HostMessage.PdfError("annulé", "", true, ""))
        assertEquals(WebPdfState.Cancelled, c); assertFalse(WebPdf.shouldFallback(c))   // l'annulation ne déclenche pas le repli
    }

    @Test fun pdfTimeoutsAndPercents() {
        assertIs<WebPdfState.Failed>(WebPdf.onTick(WebPdfState.Starting, WebPdf.START_TIMEOUT_MS + 1, 0))
        assertEquals(WebPdfState.Starting, WebPdf.onTick(WebPdfState.Starting, 1000, 1000))
        assertIs<WebPdfState.Failed>(WebPdf.onTick(WebPdfState.Running(5, ""), 10_000, WebPdf.STALL_TIMEOUT_MS + 1))
        val r = WebPdfState.Running(5, "")
        assertEquals(r, WebPdf.onTick(r, 10_000, 10_000))
        assertIs<WebPdfState.Failed>(WebPdf.onTick(r, WebPdf.TOTAL_TIMEOUT_MS + 1, 0))
        assertEquals(0, WebPdf.mapBuildPercent(0)); assertEquals(WebPdf.BUILD_SHARE, WebPdf.mapBuildPercent(100)); assertEquals(WebPdf.BUILD_SHARE, WebPdf.mapBuildPercent(500))
        assertEquals(WebPdf.BUILD_SHARE, WebPdf.mapTransferPercent(0.0)); assertEquals(99, WebPdf.mapTransferPercent(1.0))
    }

    @Test fun fileNames() {
        assertEquals("jardin-Mon_jardin.pdf", WebPdf.pdfFileName("jardin-Mon_jardin.pdf"))
        assertEquals("jardin.pdf", WebPdf.pdfFileName(null)); assertEquals("jardin.pdf", WebPdf.pdfFileName("../../.."))
        assertEquals("evil.pdf", WebPdf.pdfFileName("../../evil"))
    }

    @Test fun renderStates() {
        val l = RenderWebState.Loading
        assertEquals(RenderWebState.Ready, RenderWebState.reduce(l, HostMessage.Bridge(BridgeMessage.Ready)))
        assertIs<RenderWebState.Fallback>(RenderWebState.reduce(l, HostMessage.Bridge(BridgeMessage.Error("js", "boom"))))
        assertEquals(RenderWebState.Ready, RenderWebState.reduce(RenderWebState.Ready, HostMessage.Bridge(BridgeMessage.Error("js", "tolérée"))))
        assertIs<RenderWebState.Fallback>(RenderWebState.reduce(RenderWebState.Ready, HostMessage.Bridge(BridgeMessage.Error("init", "x"))))
        assertIs<RenderWebState.Fallback>(RenderWebState.timeout(l)); assertEquals(RenderWebState.Ready, RenderWebState.timeout(RenderWebState.Ready))
        assertIs<RenderWebState.Fallback>(RenderWebState.renderGone(RenderWebState.Ready))
    }

    @Test fun pagesAndUrls() {
        assertEquals("https://appassets.androidplatform.net/assets/pdf-host.html", WebPages.url(WebPages.PDF_HOST))
        assertEquals("https://appassets.androidplatform.net/assets/render-host.html", WebPages.url(WebPages.RENDER_HOST))
    }

    /** Les modules importés par les pages hôtes existent dans `jardin/`, et les pages hôtes dans les assets (ignoré hors dépôt complet). */
    @Test fun requiredFilesExist() {
        val jardin = listOf(File("../../jardin"), File("../jardin"), File("jardin")).firstOrNull { File(it, "pdf-content.js").isFile } ?: return
        for (f in WebPages.PDF_REQUIRED_ASSETS + WebPages.RENDER_REQUIRED_ASSETS) assertTrue(File(jardin, f).isFile, "jardin/$f absent")
        val assets = File("../app/src/main/assets").takeIf { it.isDirectory } ?: return
        assertTrue(File(assets, WebPages.PDF_HOST).isFile); assertTrue(File(assets, WebPages.RENDER_HOST).isFile)
        // la page PDF importe bien le générateur et les options du dialogue
        val pdfHost = File(assets, WebPages.PDF_HOST).readText()
        for (needle in listOf("pdf-content.js", "pdf-raster.js", "toPdfOptions", "buildGardenPdf", "file-chunk", "pdf-done", "pdf-error")) assertTrue(needle in pdfHost, needle)
        val renderHost = File(assets, WebPages.RENDER_HOST).readText()
        for (needle in listOf("mountPlanStep", "validated", "view3d", "export-pdf")) assertTrue(needle in renderHost, needle)
    }
}

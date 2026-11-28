package fr.jardin.core.web3d

import java.util.Base64
import kotlin.test.*

class View3DBridgeTest {
    @Test fun assetPaths() {
        assertEquals("https://appassets.androidplatform.net/assets/view3d-host.html", View3DAssets.hostPageUrl())
        assertEquals("ui/view3d.js", View3DAssets.assetPathFor("https://appassets.androidplatform.net/assets/ui/view3d.js?v=1#x"))
        assertNull(View3DAssets.assetPathFor("https://appassets.androidplatform.net/assets/../secret"))
        assertNull(View3DAssets.assetPathFor("https://appassets.androidplatform.net/other/a.js"))
        assertNull(View3DAssets.assetPathFor("https://appassets.androidplatform.net/assets/"))
    }
    @Test fun allowlist() {
        assertTrue(View3DAssets.isAllowed("https://appassets.androidplatform.net/assets/ui/view3d.js"))
        assertTrue(View3DAssets.isAllowed("https://fr.wikipedia.org/api/rest_v1/page/summary/Rose"))
        assertTrue(View3DAssets.isAllowed("https://upload.wikimedia.org/a.jpg"))
        assertTrue(View3DAssets.isAllowed("https://api.open-meteo.com/v1/forecast?x=1"))
        assertFalse(View3DAssets.isAllowed("http://appassets.androidplatform.net/assets/a.js"))
        assertFalse(View3DAssets.isAllowed("http://fr.wikipedia.org/x"))
        assertFalse(View3DAssets.isAllowed("https://evil.example.com/x"))
        assertFalse(View3DAssets.isAllowed("https://fr.wikipedia.org.evil.com/x"))
        assertFalse(View3DAssets.isAllowed("file:///sdcard/x"))
    }
    @Test fun parse() {
        assertEquals(BridgeMessage.Ready, BridgeMessage.parse("""{"t":"ready"}"""))
        assertEquals(BridgeMessage.Close, BridgeMessage.parse("""{"t":"close"}"""))
        assertEquals(BridgeMessage.Error("webgl2", "x"), BridgeMessage.parse("""{"t":"error","code":"webgl2","message":"x"}"""))
        assertNull(BridgeMessage.parse("n'importe quoi")); assertNull(BridgeMessage.parse("""{"t":"?"}""")); assertNull(BridgeMessage.parse("""{"t":"file-begin","id":"a"}"""))
        assertNull(BridgeMessage.parse("""{"t":"file-begin","id":"a","chunks":999999}"""))
        assertEquals("rendu.png", (BridgeMessage.parse("""{"t":"file-begin","id":"a","name":"../../etc/rendu.png","mime":"image/png","chunks":1}""") as BridgeMessage.FileBegin).name)
        assertEquals("jardin-3d.png", BridgeMessage.sanitizeName("..."))
    }
    @Test fun fileAssembly() {
        val data = ByteArray(1000) { (it * 7).toByte() }
        val enc = Base64.getEncoder()
        val a = FileAssembler()
        assertNull(a.accept(BridgeMessage.FileBegin("f", "a.png", "image/png", 2)))
        assertNull(a.accept(BridgeMessage.FileChunk("f", 1, enc.encodeToString(data.copyOfRange(600, 1000)))))
        assertNull(a.accept(BridgeMessage.FileChunk("f", 0, enc.encodeToString(data.copyOfRange(0, 600)))))
        val d = a.accept(BridgeMessage.FileEnd("f"))!!
        assertContentEquals(data, d.bytes); assertEquals("a.png", d.name)
    }
    @Test fun fileAssemblyErrors() {
        val a = FileAssembler()
        assertFailsWith<IllegalStateException> { a.accept(BridgeMessage.FileChunk("f", 0, "AA==")) }
        a.accept(BridgeMessage.FileBegin("f", "a.png", "image/png", 2))
        assertFailsWith<IllegalStateException> { a.accept(BridgeMessage.FileChunk("f", 5, "AA==")) }
        a.accept(BridgeMessage.FileChunk("f", 0, "AA=="))
        assertFailsWith<IllegalStateException> { a.accept(BridgeMessage.FileEnd("f")) }
    }
    @Test fun states() {
        val l = View3DState.Loading
        assertEquals(View3DState.Ready, View3DState.reduce(l, BridgeMessage.Ready))
        assertIs<View3DState.Fallback>(View3DState.reduce(l, BridgeMessage.Error("webgl2", "")))
        assertIs<View3DState.Fallback>(View3DState.reduce(l, BridgeMessage.Error("init", "boom")))
        assertIs<View3DState.Fallback>(View3DState.reduce(l, BridgeMessage.Error("js", "boom")))
        assertEquals(View3DState.Ready, View3DState.reduce(View3DState.Ready, BridgeMessage.Error("js", "boom")))
        assertEquals(View3DState.Closed, View3DState.reduce(View3DState.Ready, BridgeMessage.Close))
        assertIs<View3DState.Fallback>(View3DState.timeout(l))
        assertEquals(View3DState.Ready, View3DState.timeout(View3DState.Ready))
    }
}

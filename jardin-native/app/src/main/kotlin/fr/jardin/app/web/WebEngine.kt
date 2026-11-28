package fr.jardin.app.web

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Color as AColor
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.FileProvider
import androidx.webkit.WebViewAssetLoader
import fr.jardin.core.Garden
import fr.jardin.core.JardinJson
import fr.jardin.core.web.HostMessage
import fr.jardin.core.web3d.View3DAssets
import java.io.ByteArrayInputStream
import java.io.File

/**
 * Pont JS <-> Kotlin (`window.JardinHost`) commun à l'étape Rendu et au PDF web. Les appels JS arrivent sur un thread de la WebView :
 * les messages sont republiés sur le thread principal. Le jardin est fourni en JSON (même format que le web).
 */
class WebHostBridge(
    private val gardenJson: String,
    private val optionsJson: String = "{}",
    private val appVersion: String = "",
    private val onMessage: (HostMessage) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    @JavascriptInterface fun getGardenJson(): String = gardenJson
    @JavascriptInterface fun getOptionsJson(): String = optionsJson
    @JavascriptInterface fun getAppVersion(): String = appVersion
    @JavascriptInterface fun post(json: String) { val m = HostMessage.parse(json) ?: return; main.post { onMessage(m) } }
}

/** Infrastructure WebView partagée (étape Rendu visible, PDF hors écran). */
object WebEngine {
    /** Jardin au format JSON du web, sans les vues enregistrées (le moteur web les recalcule). */
    fun gardenJson(garden: Garden): String =
        JardinJson.json.encodeToString(Garden.serializer(), garden.copy(plan = garden.plan.copy(views = null)))

    private fun blocked() = WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))

    private fun client(ctx: Context, onGone: (didCrash: Boolean) -> Unit): WebViewClient {
        val loader = WebViewAssetLoader.Builder().setDomain(View3DAssets.HOST)
            .addPathHandler(View3DAssets.ASSETS_PATH, WebViewAssetLoader.AssetsPathHandler(ctx)).build()
        return object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val url = request.url.toString()
                if (request.url.host == View3DAssets.HOST) return loader.shouldInterceptRequest(request.url) ?: blocked()
                return if (View3DAssets.isAllowed(url)) null else blocked() // réseau : Wikipédia / Open-Meteo seulement
            }
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true // jamais de navigation hors de la page hôte
            // processus de rendu tué (mémoire) : on le signale sans planter l'app
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean { onGone(detail.didCrash()); return true }
        }
    }

    /**
     * Crée une WebView durcie (JS + DOM storage, pas d'accès fichiers, navigation figée) servant les assets de l'APK par
     * `WebViewAssetLoader`. À appeler sur le thread principal ; [ctx] doit être un contexte application pour une WebView hors écran.
     */
    @SuppressLint("SetJavaScriptEnabled")
    fun createWebView(ctx: Context, bridge: WebHostBridge, background: String = "#f6f5ef", onGone: (Boolean) -> Unit = {}): WebView = WebView(ctx).apply {
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        setBackgroundColor(AColor.parseColor(background))
        overScrollMode = android.view.View.OVER_SCROLL_NEVER
        isVerticalScrollBarEnabled = false; isHorizontalScrollBarEnabled = false
        settings.apply {
            javaScriptEnabled = true; domStorageEnabled = true
            allowFileAccess = false; allowContentAccess = false
            @Suppress("DEPRECATION") run { allowFileAccessFromFileURLs = false; allowUniversalAccessFromFileURLs = false }
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportZoom(false); builtInZoomControls = false; displayZoomControls = false
            mediaPlaybackRequiresUserGesture = true
            cacheMode = WebSettings.LOAD_DEFAULT
        }
        webViewClient = client(ctx, onGone)
        setDownloadListener { _, _, _, _, _ -> } // les exports passent par le pont, jamais par un téléchargement
        addJavascriptInterface(bridge, "JardinHost")
    }

    /** Détruit proprement une WebView (thread principal). */
    fun destroy(w: WebView?) {
        if (w == null) return
        try { w.removeJavascriptInterface("JardinHost"); w.stopLoading(); w.loadUrl("about:blank"); (w.parent as? ViewGroup)?.removeView(w); w.destroy() } catch (_: Exception) { /* déjà détruite */ }
    }
}

/** Fichier exporté par le moteur web (SVG, PNG…) : partage (FileProvider) ou enregistrement (MediaStore, sans permission). */
object WebFileOut {
    class Item(val name: String, val mime: String, val bytes: ByteArray)

    fun share(ctx: Context, f: Item, subject: String) {
        val dir = File(ctx.cacheDir, "webexport").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val file = File(dir, f.name).also { it.writeBytes(f.bytes) }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).setType(f.mime).putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, subject).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Partager").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun save(ctx: Context, f: Item): Boolean = try {
        val image = f.mime.startsWith("image/") && f.mime != "image/svg+xml"
        val v = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, f.name); put(MediaStore.MediaColumns.MIME_TYPE, f.mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, if (image) "Pictures/Jardin" else "Download/Jardin")
        }
        val collection = if (image) MediaStore.Images.Media.EXTERNAL_CONTENT_URI else MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val uri = ctx.contentResolver.insert(collection, v)!!
        ctx.contentResolver.openOutputStream(uri)!!.use { it.write(f.bytes) }; true
    } catch (_: Exception) { false }
}

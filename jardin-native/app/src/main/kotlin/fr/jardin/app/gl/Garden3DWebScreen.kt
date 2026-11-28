package fr.jardin.app.gl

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
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.webkit.WebViewAssetLoader
import fr.jardin.core.Garden
import fr.jardin.core.JardinJson
import fr.jardin.core.web3d.*
import kotlinx.coroutines.delay
import java.io.ByteArrayInputStream
import java.io.File

/**
 * Pont JS <-> Kotlin (`window.JardinHost`). Les appels JS arrivent sur un thread de la WebView : on republie sur le thread principal.
 * Le jardin est fourni en JSON (même format que le web) ; l'app n'a pas besoin de récupérer les modifications (la 3D n'édite rien).
 */
class JardinHostBridge(private val gardenJson: String, private val onMessage: (BridgeMessage) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    @JavascriptInterface fun getGardenJson(): String = gardenJson
    @JavascriptInterface fun post(json: String) { val m = BridgeMessage.parse(json) ?: return; main.post { onMessage(m) } }
}

private fun webViewClient(ctx: Context): WebViewClient {
    val loader = WebViewAssetLoader.Builder().setDomain(View3DAssets.HOST)
        .addPathHandler(View3DAssets.ASSETS_PATH, WebViewAssetLoader.AssetsPathHandler(ctx)).build()
    return object : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            val url = request.url.toString()
            if (request.url.host == View3DAssets.HOST) return loader.shouldInterceptRequest(request.url) ?: blocked()
            return if (View3DAssets.isAllowed(url)) null else blocked() // réseau : Wikipédia / Open-Meteo seulement
        }
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true // jamais de navigation hors de la page hôte
    }
}
private fun blocked() = WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))

@SuppressLint("SetJavaScriptEnabled")
private fun createWebView(ctx: Context, bridge: JardinHostBridge): WebView = WebView(ctx).apply {
    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    setBackgroundColor(AColor.parseColor("#10151a"))
    setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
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
    webViewClient = webViewClient(ctx)
    setDownloadListener { _, _, _, _, _ -> } // les exports passent par le pont, jamais par un téléchargement
    addJavascriptInterface(bridge, "JardinHost")
}

/** Enregistre le PNG reçu dans le cache (FileProvider) pour le partage, ou dans Images/Jardin (MediaStore, sans permission). */
private object PhotoOut {
    fun cacheFile(ctx: Context, f: FileAssembler.Done): File {
        val dir = File(ctx.cacheDir, "view3d").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        return File(dir, f.name).also { it.writeBytes(f.bytes) }
    }
    fun share(ctx: Context, f: FileAssembler.Done) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", cacheFile(ctx, f))
        val send = Intent(Intent.ACTION_SEND).setType(f.mime).putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "Rendu 3D du jardin").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Partager le rendu photo").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    fun save(ctx: Context, f: FileAssembler.Done): Boolean = try {
        val v = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, f.name); put(MediaStore.Images.Media.MIME_TYPE, f.mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Jardin")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)!!
        ctx.contentResolver.openOutputStream(uri)!!.use { it.write(f.bytes) }; true
    } catch (_: Exception) { false }
}

/**
 * Vue 3D du jardin par un moteur de navigateur : une WebView embarque la vue 3D web (`jardin/ui/view3d.js`, three.js) servie depuis
 * les assets de l'APK par `WebViewAssetLoader`. Repli automatique sur le renderer OpenGL natif [Garden3DScreen] si WebGL2 est
 * indisponible, si l'initialisation échoue ou si le démarrage dépasse [View3DState.LOAD_TIMEOUT_MS].
 */
@Composable
fun Garden3DWebScreen(garden: Garden, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var state by remember(garden.id) { mutableStateOf<View3DState>(View3DState.Loading) }
    var photo by remember { mutableStateOf<FileAssembler.Done?>(null) }
    val assembler = remember { FileAssembler() }
    val webView = remember { arrayOfNulls<WebView>(1) }
    val onCloseNow by rememberUpdatedState(onClose)

    val bridge = remember(garden.id) {
        val json = JardinJson.json.encodeToString(Garden.serializer(), garden.copy(plan = garden.plan.copy(views = null)))
        JardinHostBridge(json) { m ->
            when (m) {
                is BridgeMessage.FileBegin, is BridgeMessage.FileChunk, is BridgeMessage.FileEnd ->
                    try { assembler.accept(m)?.let { photo = it } } catch (_: Exception) { Toast.makeText(ctx, "Export du rendu photo interrompu.", Toast.LENGTH_SHORT).show() }
                else -> state = View3DState.reduce(state, m)
            }
        }
    }
    LaunchedEffect(garden.id) { delay(View3DState.LOAD_TIMEOUT_MS); state = View3DState.timeout(state) }
    LaunchedEffect(state) { if (state is View3DState.Closed) onCloseNow() }

    val st = state
    if (st is View3DState.Fallback) {
        Box(Modifier.fillMaxSize()) {
            Garden3DScreen(garden, onClose)
            var shown by remember { mutableStateOf(true) }
            if (shown) Snackbar(Modifier.align(Alignment.BottomCenter).padding(12.dp), action = { TextButton({ shown = false }) { Text("OK") } }) { Text(st.reason) }
        }
        return
    }

    BackHandler { webView[0]?.evaluateJavascript("window.__jardinBack&&window.__jardinBack()", null) ?: onClose() }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) { Lifecycle.Event.ON_PAUSE -> webView[0]?.onPause(); Lifecycle.Event.ON_RESUME -> webView[0]?.onResume(); else -> {} }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF10151A))) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c -> createWebView(c, bridge).also { webView[0] = it; it.loadUrl(View3DAssets.hostPageUrl()) } },
            onRelease = { w -> webView[0] = null; w.removeJavascriptInterface("JardinHost"); w.stopLoading(); w.loadUrl("about:blank"); (w.parent as? ViewGroup)?.removeView(w); w.destroy() },
        )
        if (st is View3DState.Loading) Column(Modifier.fillMaxSize().background(Color(0xFF10151A)), Arrangement.Center, Alignment.CenterHorizontally) {
            CircularProgressIndicator(); Spacer(Modifier.height(12.dp)); Text("Chargement du moteur 3D…", color = Color.White)
        }
    }
    photo?.let { f ->
        AlertDialog(onDismissRequest = { photo = null }, title = { Text("📷 Rendu photo prêt") },
            text = { Text("${f.name} (${f.bytes.size / 1024} Ko)") },
            confirmButton = { TextButton({ PhotoOut.share(ctx, f); photo = null }) { Text("Partager") } },
            dismissButton = {
                Row {
                    TextButton({ Toast.makeText(ctx, if (PhotoOut.save(ctx, f)) "Enregistré dans Images/Jardin." else "Enregistrement impossible.", Toast.LENGTH_SHORT).show(); photo = null }) { Text("Enregistrer") }
                    TextButton({ photo = null }) { Text("Fermer") }
                }
            })
    }
}

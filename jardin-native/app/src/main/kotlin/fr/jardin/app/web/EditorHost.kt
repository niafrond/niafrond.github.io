package fr.jardin.app.web

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.webkit.WebViewAssetLoader
import fr.jardin.core.Garden
import fr.jardin.core.web3d.View3DAssets
import fr.jardin.core.webedit.EditorMerge
import fr.jardin.core.webedit.EditorMessage
import fr.jardin.core.webedit.QrMessage
import fr.jardin.core.webedit.WebEditor
import kotlinx.coroutines.delay
import java.io.ByteArrayInputStream

/**
 * Infrastructure WebView commune aux pages hôtes `editor-host.html` (éditeur web) et `qr-host.html` (QR code) : pont JS `JardinHost`,
 * chargement des assets par `WebViewAssetLoader` (https, jamais `file://`), réseau limité aux hôtes déjà utilisés par le web.
 * (La vue 3D garde sa propre copie dans `Garden3DWebScreen`, laissée intacte.)
 */
class HostBridge<T : Any>(
    private val textProvider: () -> String,
    private val parse: (String) -> T?,
    private val onMessage: (T) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    /** Document d'initialisation (éditeur : `{step, steps, garden}`) ou texte à encoder (QR). */
    @JavascriptInterface fun getInit(): String = textProvider()
    @JavascriptInterface fun getText(): String = textProvider()
    /** Appelé depuis un thread de la WebView : l'analyse se fait là, la réaction sur le thread principal (l'ordre est conservé). */
    @JavascriptInterface fun post(json: String) { val m = parse(json) ?: return; main.post { onMessage(m) } }
}

private fun blocked() = WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))

private fun hostClient(ctx: Context): WebViewClient {
    val loader = WebViewAssetLoader.Builder().setDomain(View3DAssets.HOST)
        .addPathHandler(View3DAssets.ASSETS_PATH, WebViewAssetLoader.AssetsPathHandler(ctx)).build()
    return object : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            if (request.url.host == View3DAssets.HOST) return loader.shouldInterceptRequest(request.url) ?: blocked()
            return if (View3DAssets.isAllowed(request.url.toString())) null else blocked()
        }
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true // jamais de navigation hors de la page hôte
    }
}

@SuppressLint("JavascriptInterface", "SetJavaScriptEnabled") // le pont reçu est toujours un HostBridge (méthodes @JavascriptInterface)
fun createHostWebView(ctx: Context, bridge: Any, background: Int): WebView = WebView(ctx).apply {
    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    setBackgroundColor(background)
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
    webViewClient = hostClient(ctx)
    setDownloadListener { _, _, _, _, _ -> }
    addJavascriptInterface(bridge, "JardinHost")
}

private fun releaseWebView(w: WebView) {
    w.removeJavascriptInterface("JardinHost"); w.stopLoading(); w.loadUrl("about:blank")
    (w.parent as? ViewGroup)?.removeView(w); w.destroy()
}

private sealed interface EditorUi {
    data object Loading : EditorUi
    data object Ready : EditorUi
    data class Failed(val reason: String) : EditorUi
}

private const val LOAD_TIMEOUT_MS = 20_000L

/**
 * Éditeur web embarqué à deux sens : monte l'assistant du web (`jardin/ui/wizard.js`, étape [step]) dans une WebView sur une copie
 * du jardin. Chaque modification revient (debounce 400 ms côté JS) en JSON `JardinJson` et est fusionnée par [EditorMerge] dans le
 * jardin courant via [onChange] (même mécanisme que les écrans natifs : `WizardViewModel.update`, donc sauvegarde automatique).
 *
 * - [onStep] : l'utilisateur a changé d'étape dans l'éditeur (barre d'étapes, Précédent / Suivant du web).
 * - [onClose] : sortie ; `leaveTo` = étape native demandée (« Essences »…), `"advice"`, `"home"`, ou null (simple retour).
 * Le retour système ferme d'abord le plein écran / la fenêtre ouverte dans la page, puis enregistre et sort.
 * La WebView est créée une fois (rotation : l'activité n'est pas recréée, `configChanges`) ; le jardin initial est lu à la création.
 */
@Composable
fun WebEditorScreen(garden: Garden, step: String, onChange: ((Garden) -> Garden) -> Unit, onClose: (leaveTo: String?) -> Unit, onStep: (String) -> Unit = {}) {
    val gardenNow by rememberUpdatedState(garden)
    val onChangeNow by rememberUpdatedState(onChange)
    val onCloseNow by rememberUpdatedState(onClose)
    val onStepNow by rememberUpdatedState(onStep)
    val initialStep = remember(garden.id) { step }
    var ui by remember(garden.id) { mutableStateOf<EditorUi>(EditorUi.Loading) }
    val webView = remember { arrayOfNulls<WebView>(1) }
    val bg = MaterialTheme.colorScheme.background

    val bridge = remember(garden.id) {
        HostBridge<EditorMessage>({ WebEditor.initJson(gardenNow, initialStep) }, EditorMessage::parse) { m ->
            when (m) {
                is EditorMessage.Ready -> ui = EditorUi.Ready
                is EditorMessage.Change -> onChangeNow { cur -> EditorMerge.apply(cur, m.garden) }
                is EditorMessage.Step -> onStepNow(m.id)
                is EditorMessage.Leave -> onCloseNow(m.to)
                is EditorMessage.Close -> onCloseNow(null)
                is EditorMessage.Error -> if (ui is EditorUi.Loading) ui = EditorUi.Failed(m.message.ifBlank { "erreur ${m.code}" })
            }
        }
    }
    LaunchedEffect(garden.id) { delay(LOAD_TIMEOUT_MS); if (ui is EditorUi.Loading) ui = EditorUi.Failed("démarrage trop long") }

    // retour système : la page ferme son plein écran / sa fenêtre, sinon enregistre puis demande la fermeture ; page absente → on sort
    BackHandler {
        val w = webView[0]
        if (w != null && ui is EditorUi.Ready) w.evaluateJavascript("window.__jardinBack&&window.__jardinBack()", null) else onCloseNow(null)
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_PAUSE -> { webView[0]?.evaluateJavascript("window.__jardinFlush&&window.__jardinFlush()", null); webView[0]?.onPause() }
                Lifecycle.Event.ON_RESUME -> webView[0]?.onResume()
                else -> {}
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    Box(Modifier.fillMaxSize().background(bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c -> createHostWebView(c, bridge, bg.toArgb()).also { webView[0] = it; it.loadUrl(WebEditor.hostPageUrl()) } },
            onRelease = { w -> webView[0] = null; releaseWebView(w) },
        )
        when (val u = ui) {
            is EditorUi.Loading -> Column(Modifier.fillMaxSize().background(bg), Arrangement.Center, Alignment.CenterHorizontally) {
                CircularProgressIndicator(); Text("Chargement de l’éditeur avancé…", Modifier.padding(top = 12.dp))
            }
            is EditorUi.Failed -> Column(Modifier.fillMaxSize().background(bg).padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Text("L’éditeur avancé n’a pas pu démarrer (${u.reason}).", style = MaterialTheme.typography.titleMedium)
                Text("Votre jardin est intact : utilisez l’éditeur de l’étape.", Modifier.padding(vertical = 8.dp))
                Button(onClick = { onCloseNow(null) }) { Text("← Retour") }
            }
            else -> {}
        }
    }
}

/** État du QR code affiché par [QrCodeView]. */
enum class QrState { Loading, Ready, TooBig, Error }

/**
 * QR code de [text] dessiné par `jardin/qr.js` (+ `vendor/qrcode.js`) dans une WebView minuscule : même générateur que le web
 * (niveau de correction L, `QR_MAX_BYTES`). Pourquoi pas ZXing : le générateur du web existe déjà, est testé et évite une
 * dépendance de plus à l'APK ; la WebView n'est créée que pour le temps d'affichage de l'écran de partage.
 */
@Composable
fun QrCodeView(text: String, modifier: Modifier = Modifier, size: Dp = 240.dp, onState: (QrState) -> Unit = {}) {
    val onStateNow by rememberUpdatedState(onState)
    var state by remember(text) { mutableStateOf(QrState.Loading) }
    LaunchedEffect(text) { delay(10_000); if (state == QrState.Loading) { state = QrState.Error; onStateNow(state) } }
    val bridge = remember(text) {
        HostBridge<QrMessage>({ text }, QrMessage::parse) { m ->
            state = if (m.ok) QrState.Ready else if (m.reason == "too-big") QrState.TooBig else QrState.Error
            onStateNow(state)
        }
    }
    Box(modifier.size(size).background(Color.White), contentAlignment = Alignment.Center) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c -> createHostWebView(c, bridge, android.graphics.Color.WHITE).also { it.loadUrl(WebEditor.pageUrl(WebEditor.QR_PAGE)) } },
            onRelease = { w -> releaseWebView(w) },
        )
        when (state) {
            QrState.Loading -> CircularProgressIndicator(Modifier.size(28.dp))
            QrState.TooBig, QrState.Error -> Text(
                if (state == QrState.TooBig) "QR code trop gros" else "QR code indisponible", Modifier.background(Color.White).padding(8.dp), color = Color.Black,
            )
            else -> {}
        }
    }
}

package fr.jardin.app.web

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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.webkit.WebView
import fr.jardin.core.Garden
import fr.jardin.core.web.HostMessage
import fr.jardin.core.web.RenderWebState
import fr.jardin.core.web.StreamingAssembler
import fr.jardin.core.web.WebPages
import fr.jardin.core.web3d.BridgeMessage
import kotlinx.coroutines.delay
import java.io.ByteArrayOutputStream

/**
 * Étape « Rendu » par le moteur web : une WebView monte `ui/plan-step.js` (plan, illustré, isométriques, élévations, calques,
 * vraies couleurs, motifs, dégradés, feuille de vues, validation). Les boutons PDF / 3D / Conseils / Modifier sont relayés par le pont.
 * En cas d'échec (démarrage, délai, processus tué) : [onFallback] affiche le rendu Compose.
 */
@Composable
fun RenderWebScreen(
    garden: Garden,
    onValidated: (validatedAt: String?) -> Unit,
    onBack: () -> Unit,
    onPdf: () -> Unit,
    on3d: () -> Unit,
    onAdvice: () -> Unit,
    onFallback: (String) -> Unit,
) {
    val ctx = LocalContext.current
    var state by remember(garden.id) { mutableStateOf<RenderWebState>(RenderWebState.Loading) }
    var export by remember { mutableStateOf<WebFileOut.Item?>(null) }
    val webView = remember { arrayOfNulls<WebView>(1) }
    val sink = remember { ByteArrayOutputStream() }
    val assembler = remember { StreamingAssembler(sink) }
    val onValidatedNow by rememberUpdatedState(onValidated)
    val onBackNow by rememberUpdatedState(onBack); val onPdfNow by rememberUpdatedState(onPdf)
    val on3dNow by rememberUpdatedState(on3d); val onAdviceNow by rememberUpdatedState(onAdvice)
    val onFallbackNow by rememberUpdatedState(onFallback)

    val bridge = remember(garden.id) {
        WebHostBridge(WebEngine.gardenJson(garden)) { m ->
            when {
                m is HostMessage.Bridge && (m.m is BridgeMessage.FileBegin || m.m is BridgeMessage.FileChunk || m.m is BridgeMessage.FileEnd) ->
                    try {
                        if (m.m is BridgeMessage.FileBegin) sink.reset()
                        assembler.accept(m.m)?.let { d -> export = WebFileOut.Item(d.name, d.mime, sink.toByteArray()); sink.reset() }
                    } catch (_: Exception) { Toast.makeText(ctx, "Export interrompu.", Toast.LENGTH_SHORT).show() }
                m is HostMessage.Validated -> onValidatedNow(m.validatedAt)
                m is HostMessage.Back -> onBackNow()
                m is HostMessage.OpenPdf -> onPdfNow()
                m is HostMessage.Open3d -> on3dNow()
                m is HostMessage.OpenAdvice -> onAdviceNow()
                else -> state = RenderWebState.reduce(state, m)
            }
        }
    }
    LaunchedEffect(garden.id) { delay(RenderWebState.LOAD_TIMEOUT_MS); state = RenderWebState.timeout(state) }
    LaunchedEffect(state) { (state as? RenderWebState.Fallback)?.let { Toast.makeText(ctx, it.reason, Toast.LENGTH_LONG).show(); onFallbackNow(it.reason) } }

    BackHandler { onBackNow() }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) { Lifecycle.Event.ON_PAUSE -> webView[0]?.onPause(); Lifecycle.Event.ON_RESUME -> webView[0]?.onResume(); else -> {} }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    Box(Modifier.fillMaxSize().background(Color(0xFFF6F5EF)).statusBarsPadding().navigationBarsPadding()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c ->
                WebEngine.createWebView(c, bridge, onGone = { state = RenderWebState.renderGone(state) }).also {
                    webView[0] = it; it.loadUrl(WebPages.url(WebPages.RENDER_HOST))
                }
            },
            onRelease = { w -> webView[0] = null; WebEngine.destroy(w) },
        )
        if (state is RenderWebState.Loading) Column(Modifier.fillMaxSize().background(Color(0xFFF6F5EF)), Arrangement.Center, Alignment.CenterHorizontally) {
            CircularProgressIndicator(); Spacer(Modifier.height(12.dp)); Text("Chargement du rendu…")
        }
    }
    export?.let { f ->
        AlertDialog(onDismissRequest = { export = null }, title = { Text("Export prêt") },
            text = { Text("${f.name} (${maxOf(1, f.bytes.size / 1024)} Ko)") },
            confirmButton = { TextButton({ WebFileOut.share(ctx, f, "Plan du jardin"); export = null }) { Text("Partager") } },
            dismissButton = {
                Row {
                    TextButton({ Toast.makeText(ctx, if (WebFileOut.save(ctx, f)) "Enregistré (Images ou Téléchargements, dossier Jardin)." else "Enregistrement impossible.", Toast.LENGTH_SHORT).show(); export = null }) { Text("Enregistrer") }
                    TextButton({ export = null }) { Text("Fermer") }
                }
            })
    }
}

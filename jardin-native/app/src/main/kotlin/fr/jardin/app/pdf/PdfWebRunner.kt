package fr.jardin.app.pdf

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.webkit.WebView
import fr.jardin.app.web.WebEngine
import fr.jardin.app.web.WebHostBridge
import fr.jardin.core.Garden
import fr.jardin.core.pdf.PdfOptions
import fr.jardin.core.web.HostMessage
import fr.jardin.core.web.StreamingAssembler
import fr.jardin.core.web.WebPages
import fr.jardin.core.web.WebPdf
import fr.jardin.core.web.WebPdfState
import fr.jardin.core.web3d.BridgeMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.coroutines.resume

/** Résultat de la fabrication du PDF par le moteur web. */
sealed interface WebPdfOutcome {
    data class Success(val file: File, val pages: Int, val webName: String) : WebPdfOutcome
    data object Cancelled : WebPdfOutcome
    /** Le moteur web a échoué : l'appelant retombe sur le générateur Kotlin. */
    data class Failed(val reason: String) : WebPdfOutcome
}

/**
 * Fabrique le PDF avec le VRAI générateur web (`jardin/pdf-content.js` : calques OCG, signets, liens, vues isométriques, listes de
 * courses, repli « plan simplifié ») dans une WebView HORS ÉCRAN, créée sur le thread principal avec le contexte application
 * (appelé depuis le service de premier plan). Le PDF revient par tronçons base64 et est écrit au fil de l'eau dans [out].
 */
object PdfWebRunner {
    private const val W = 1280; private const val H = 960

    suspend fun run(
        ctx: Context, garden: Garden, opts: PdfOptions, out: File,
        isCancelled: () -> Boolean, onProgress: (percent: Int, label: String) -> Unit,
    ): WebPdfOutcome = withContext(Dispatchers.Main) {
        val app = ctx.applicationContext
        suspendCancellableCoroutine { cont ->
            val handler = Handler(Looper.getMainLooper())
            val started = SystemClock.elapsedRealtime()
            var lastProgress = started
            var state: WebPdfState = WebPdfState.Starting
            var web: WebView? = null
            var done = false
            val part = File(out.path + ".part")
            var stream: OutputStream? = null
            var assembler: StreamingAssembler? = null
            var transferred: StreamingAssembler.Done? = null

            fun cleanup() {
                handler.removeCallbacksAndMessages(null)
                WebEngine.destroy(web); web = null
                try { stream?.close() } catch (_: Exception) { }
                stream = null
            }
            fun finish(o: WebPdfOutcome) {
                if (done) return
                done = true; cleanup()
                if (o is WebPdfOutcome.Success) { out.delete(); if (!part.renameTo(out)) { part.delete(); if (cont.isActive) cont.resume(WebPdfOutcome.Failed("écriture du PDF impossible")); return } } else part.delete()
                if (cont.isActive) cont.resume(o)
            }
            fun apply(next: WebPdfState) {
                state = next
                when (next) {
                    is WebPdfState.Running -> { lastProgress = SystemClock.elapsedRealtime(); onProgress(next.percent, next.label) }
                    is WebPdfState.Done -> {
                        val t = transferred
                        if (t == null || t.bytes <= 0) finish(WebPdfOutcome.Failed("PDF non reçu"))
                        else finish(WebPdfOutcome.Success(out, next.pages, next.filename))
                    }
                    is WebPdfState.Failed -> finish(WebPdfOutcome.Failed(next.reason))
                    WebPdfState.Cancelled -> finish(WebPdfOutcome.Cancelled)
                    WebPdfState.Starting -> {}
                }
            }
            fun onFile(m: BridgeMessage) {
                try {
                    if (m is BridgeMessage.FileBegin) {
                        part.parentFile?.mkdirs()
                        stream = BufferedOutputStream(FileOutputStream(part), 256 * 1024)
                        assembler = StreamingAssembler(stream!!)
                    }
                    val a = assembler ?: error("fichier sans début")
                    val d = a.accept(m)
                    if (d != null) { transferred = d; stream?.close(); stream = null }
                    else if (m is BridgeMessage.FileChunk) { lastProgress = SystemClock.elapsedRealtime(); onProgress(WebPdf.mapTransferPercent(a.fraction()), "Réception du PDF…") }
                } catch (e: Exception) { finish(WebPdfOutcome.Failed("transfert du PDF interrompu (${e.message})")) }
            }

            val bridge = WebHostBridge(WebEngine.gardenJson(garden), opts.toJson(), fr.jardin.core.CORE_VERSION) { m ->
                if (done) return@WebHostBridge
                if (m is HostMessage.Bridge && (m.m is BridgeMessage.FileBegin || m.m is BridgeMessage.FileChunk || m.m is BridgeMessage.FileEnd)) onFile(m.m)
                else apply(WebPdf.reduce(state, m))
            }
            val tick = object : Runnable {
                override fun run() {
                    if (done) return
                    if (isCancelled()) { try { web?.evaluateJavascript("window.__pdfCancel&&window.__pdfCancel()", null) } catch (_: Exception) { }; finish(WebPdfOutcome.Cancelled); return }
                    val now = SystemClock.elapsedRealtime()
                    val next = WebPdf.onTick(state, now - started, now - lastProgress)
                    if (next !== state) apply(next)
                    if (!done) handler.postDelayed(this, 1000)
                }
            }
            cont.invokeOnCancellation { handler.post { finish(WebPdfOutcome.Cancelled) } }
            try {
                val w = WebEngine.createWebView(app, bridge, onGone = { finish(WebPdfOutcome.Failed("moteur web arrêté (mémoire)")) })
                web = w
                // WebView non attachée à une fenêtre : on lui donne une taille pour que la mise en page et les canvas aient des dimensions
                w.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY))
                w.layout(0, 0, W, H)
                w.onResume(); w.resumeTimers()
                w.loadUrl(WebPages.url(WebPages.PDF_HOST))
                handler.postDelayed(tick, 1000)
            } catch (e: Throwable) { finish(WebPdfOutcome.Failed("WebView indisponible (${e.message ?: e.javaClass.simpleName})")) }
        }
    }
}

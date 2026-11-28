package fr.jardin.core.web

import fr.jardin.core.web3d.BridgeMessage
import fr.jardin.core.web3d.View3DAssets
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.Base64

/**
 * Moteur web réutilisé dans des WebView (étape Rendu, PDF) : pages hôtes, protocole de messages JS -> Kotlin, assemblage
 * des fichiers par tronçons, états et politique de repli. Logique pure (sans Android), testée en JUnit.
 * La 3D garde son propre pont (`fr.jardin.core.web3d`), dont on réutilise l'origine, la liste d'hôtes et les messages de fichier.
 */
object WebPages {
    const val RENDER_HOST = "render-host.html"
    const val PDF_HOST = "pdf-host.html"
    fun url(page: String): String = "https://${View3DAssets.HOST}${View3DAssets.ASSETS_PATH}$page"

    /** Fichiers que les pages hôtes importent (relatifs à `jardin/`) : doivent se retrouver dans les assets de l'APK. */
    val PDF_REQUIRED_ASSETS = listOf(
        "pdf-content.js", "pdf-writer.js", "pdf-raster.js", "pdf-layout.js", "shopping.js", "photos.js",
        "render.js", "render3d.js", "render-common.js", "render-items.js", "catalog.js", "ui/pdf-dialog.js", "ui/draw-util.js",
    )
    val RENDER_REQUIRED_ASSETS = listOf("ui/plan-step.js", "ui/draw.css", "ui/draw-util.js", "ui/workshop.js", "render.js", "render3d.js", "model.js")
}

/** Message de la page hôte vers Kotlin (étend [BridgeMessage] sans le modifier). */
sealed interface HostMessage {
    /** `ready`, `close`, `error`, `file-begin`, `file-chunk`, `file-end` : protocole de la vue 3D. */
    data class Bridge(val m: BridgeMessage) : HostMessage
    /** Progression du générateur PDF : [pct] de 0 à 100 (côté web), [label] en français. */
    data class Progress(val pct: Int, val label: String) : HostMessage
    /** Le PDF a été entièrement transmis (les tronçons précèdent ce message). */
    data class PdfDone(val filename: String, val pages: Int) : HostMessage
    data class PdfError(val message: String, val step: String, val cancelled: Boolean, val diag: String) : HostMessage
    /** Plan validé dans l'étape Rendu web. */
    data class Validated(val validatedAt: String?) : HostMessage
    data object Back : HostMessage
    data object OpenPdf : HostMessage
    data object Open3d : HostMessage
    data object OpenAdvice : HostMessage

    companion object {
        /** Décode un message ; null si illisible (le pont reçoit du JS : jamais d'exception). */
        fun parse(text: String): HostMessage? {
            val o = try { Json.parseToJsonElement(text) as? JsonObject } catch (_: Exception) { null } ?: return null
            fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull
            fun i(k: String) = (o[k] as? JsonPrimitive)?.intOrNull
            return when (s("t")) {
                "progress" -> Progress((i("pct") ?: 0).coerceIn(0, 100), (s("label") ?: "").take(120))
                "pdf-done" -> PdfDone(s("filename") ?: "", i("pages") ?: 0)
                "pdf-error" -> PdfError(
                    (s("message") ?: "erreur").take(300), (s("step") ?: "").take(120),
                    (o["cancelled"] as? JsonPrimitive)?.booleanOrNull == true, (s("diag") ?: "").take(1500),
                )
                "validated" -> Validated(s("validatedAt")?.takeIf { it.isNotBlank() })
                "back" -> Back
                "pdf" -> OpenPdf
                "view3d" -> Open3d
                "advice" -> OpenAdvice
                else -> BridgeMessage.parse(text)?.let { Bridge(it) }
            }
        }
    }
}

/**
 * Écrit au fil de l'eau un fichier transmis par tronçons base64 (le PDF peut faire plusieurs dizaines de Mo : pas de copie en mémoire).
 * Les tronçons doivent arriver dans l'ordre (le pont les relaie dans l'ordre d'envoi).
 */
class StreamingAssembler(private val out: OutputStream) {
    private var begin: BridgeMessage.FileBegin? = null
    private var next = 0
    var bytesWritten = 0L; private set
    class Done(val name: String, val mime: String, val bytes: Long)

    /** Retourne le résumé à la réception de `file-end`, sinon null. Lève [IllegalStateException] si le flux est incohérent. */
    fun accept(m: BridgeMessage): Done? {
        when (m) {
            is BridgeMessage.FileBegin -> { check(begin == null) { "fichier déjà en cours" }; begin = m; next = 0; bytesWritten = 0 }
            is BridgeMessage.FileChunk -> {
                val b = begin?.takeIf { it.id == m.id } ?: error("tronçon sans début")
                check(m.index == next && m.index < b.chunks) { "tronçon hors ordre (${m.index}, attendu $next)" }
                val bytes = Base64.getDecoder().decode(m.b64)
                out.write(bytes); bytesWritten += bytes.size; next++
            }
            is BridgeMessage.FileEnd -> {
                val b = begin?.takeIf { it.id == m.id } ?: error("fin sans début")
                check(next == b.chunks) { "tronçon ${next} manquant" }
                out.flush(); begin = null
                return Done(b.name, b.mime, bytesWritten)
            }
            else -> {}
        }
        return null
    }

    /** Avancement du transfert (0 à 1) ; 0 avant le début. */
    fun fraction(): Double = begin?.let { if (it.chunks == 0) 1.0 else next.toDouble() / it.chunks } ?: 0.0

    companion object {
        /** Utilitaire de test et de repli : assemble en mémoire. */
        fun toBytes(messages: List<BridgeMessage>): ByteArray {
            val bos = ByteArrayOutputStream(); val a = StreamingAssembler(bos)
            messages.forEach { a.accept(it) }
            return bos.toByteArray()
        }
    }
}

/** État du PDF fabriqué par le moteur web, relayé par le pont. */
sealed interface WebPdfState {
    data object Starting : WebPdfState
    data class Running(val percent: Int, val label: String) : WebPdfState
    data class Done(val filename: String, val pages: Int) : WebPdfState
    /** Échec du moteur web : [reason] en français ; l'app retombe sur le générateur Kotlin. */
    data class Failed(val reason: String) : WebPdfState
    data object Cancelled : WebPdfState
    val terminal: Boolean get() = this is Done || this is Failed || this is Cancelled
}

object WebPdf {
    /** La page hôte doit répondre `ready` dans ce délai (chargement des modules). */
    const val START_TIMEOUT_MS = 60_000L
    /** Plus aucune progression pendant ce délai : on abandonne le moteur web (un gros plan rastérisé peut prendre du temps). */
    const val STALL_TIMEOUT_MS = 240_000L
    /** Durée maximale totale. */
    const val TOTAL_TIMEOUT_MS = 30 * 60_000L
    /** Part de la barre de progression réservée à la fabrication (le reste : transfert du fichier, puis écriture). */
    const val BUILD_SHARE = 88

    /** Progression web (0..100) -> progression affichée (0..[BUILD_SHARE]). */
    fun mapBuildPercent(webPct: Int): Int = (webPct.coerceIn(0, 100) * BUILD_SHARE) / 100
    /** Transfert du fichier : de [BUILD_SHARE] à 99. */
    fun mapTransferPercent(fraction: Double): Int = BUILD_SHARE + (fraction.coerceIn(0.0, 1.0) * (99 - BUILD_SHARE)).toInt()

    fun reduce(s: WebPdfState, m: HostMessage): WebPdfState = when {
        s.terminal -> s
        m is HostMessage.Bridge && m.m is BridgeMessage.Ready -> if (s is WebPdfState.Starting) WebPdfState.Running(0, "Moteur web prêt…") else s
        m is HostMessage.Bridge && m.m is BridgeMessage.Error -> WebPdfState.Failed("erreur du moteur web (${m.m.message.ifBlank { m.m.code }})")
        m is HostMessage.Progress -> WebPdfState.Running(mapBuildPercent(m.pct), m.label)
        m is HostMessage.PdfDone -> WebPdfState.Done(m.filename, m.pages)
        m is HostMessage.PdfError -> if (m.cancelled) WebPdfState.Cancelled else WebPdfState.Failed(m.message + if (m.step.isNotBlank()) " (étape : ${m.step})" else "")
        else -> s
    }

    /** Repli sur le générateur Kotlin : tout échec du moteur web (sauf annulation par l'utilisateur). */
    fun shouldFallback(s: WebPdfState): Boolean = s is WebPdfState.Failed

    /** Chronomètre : l'état [s] après [sinceStartMs] depuis le lancement et [sinceProgressMs] sans progression. */
    fun onTick(s: WebPdfState, sinceStartMs: Long, sinceProgressMs: Long): WebPdfState = when {
        s.terminal -> s
        sinceStartMs > TOTAL_TIMEOUT_MS -> WebPdfState.Failed("le moteur web a dépassé la durée maximale")
        s is WebPdfState.Starting && sinceStartMs > START_TIMEOUT_MS -> WebPdfState.Failed("le moteur web ne démarre pas")
        s is WebPdfState.Running && sinceProgressMs > STALL_TIMEOUT_MS -> WebPdfState.Failed("le moteur web ne progresse plus")
        else -> s
    }

    /** Nom de fichier PDF sûr à partir de celui du moteur web (repli : `jardin.pdf`). */
    fun pdfFileName(webName: String?): String {
        val base = BridgeMessage.sanitizeName(webName).let { if (it == "jardin-3d.png") "jardin" else it }
        val stem = base.removeSuffix(".pdf").removeSuffix(".PDF").trim('.', '_').ifEmpty { "jardin" }
        return "$stem.pdf"
    }

    /** Message affiché quand le générateur Kotlin prend le relais. */
    fun fallbackLabel(reason: String): String = "Moteur web indisponible (${reason.take(80)}) : PDF simplifié par l'app…"
}

/** État de l'étape Rendu en WebView : chargement, prête, ou repli sur le rendu Compose. */
sealed interface RenderWebState {
    data object Loading : RenderWebState
    data object Ready : RenderWebState
    data class Fallback(val reason: String) : RenderWebState

    companion object {
        const val LOAD_TIMEOUT_MS = 30_000L
        fun reduce(s: RenderWebState, m: HostMessage): RenderWebState = when {
            s is Fallback -> s
            m is HostMessage.Bridge && m.m is BridgeMessage.Ready -> Ready
            m is HostMessage.Bridge && m.m is BridgeMessage.Error && (s is Loading || m.m.code == "init") ->
                Fallback("Le rendu web n'a pas pu démarrer (${m.m.message.ifBlank { "erreur inconnue" }}) : rendu simplifié à la place.")
            else -> s
        }
        fun timeout(s: RenderWebState): RenderWebState = if (s is Loading) Fallback("Le rendu web met trop de temps à démarrer : rendu simplifié à la place.") else s
        fun renderGone(s: RenderWebState): RenderWebState = if (s is Fallback) s else Fallback("Le moteur web s'est arrêté (mémoire) : rendu simplifié à la place.")
    }
}

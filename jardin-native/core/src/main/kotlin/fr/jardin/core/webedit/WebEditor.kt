package fr.jardin.core.webedit

import fr.jardin.core.Garden
import fr.jardin.core.JardinJson
import fr.jardin.core.Transfer
import fr.jardin.core.app.WizardSteps
import fr.jardin.core.web3d.View3DAssets
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * Éditeur web embarqué (WebView) : logique pure, testée en JUnit.
 *
 * La page hôte `editor-host.html` monte l'assistant du web (`jardin/ui/wizard.js`) sur une copie du jardin ; chaque modification
 * revient en JSON (même format `JardinJson` que le web) et est fusionnée dans le jardin natif par [EditorMerge].
 */
object WebEditor {
    const val HOST_PAGE = "editor-host.html"
    const val QR_PAGE = "qr-host.html"

    /** Étapes qu'on peut éditer avec le moteur web (celles où le natif a des écarts). Le Rendu (PDF, 3D) est traité à part. */
    val STEPS: List<String> = listOf("boundary", "sun", "items", "zones", "beds")
    fun handles(step: String?): Boolean = step != null && step in STEPS

    /** Fichiers que les pages hôtes doivent trouver dans l'APK une fois assemblé. */
    val REQUIRED_ASSETS: List<String> = listOf(
        HOST_PAGE, QR_PAGE, "ui/wizard.js", "ui/workshop.js", "ui/workshop.css", "ui/draw.js", "ui/draw-contour.js", "ui/draw-zones.js",
        "ui/step-sun.js", "ui/step-items.js", "ui/step-beds.js", "style.css", "desktop.css", "qr.js", "transfer.js", "vendor/qrcode.js",
    )

    fun pageUrl(page: String): String = "https://${View3DAssets.HOST}${View3DAssets.ASSETS_PATH}$page"
    fun hostPageUrl(): String = pageUrl(HOST_PAGE)

    /** Le jardin tel que le voit le web : sans le plan SVG ni les vues (lourds, régénérés au rendu). */
    fun gardenForWeb(g: Garden): Garden = g.copy(plan = g.plan.copy(svg = null, views = null))

    /** Document d'initialisation lu par la page hôte : `{step, steps, garden}`. */
    fun initJson(g: Garden, step: String): String {
        val garden: JsonElement = JardinJson.json.parseToJsonElement(JardinJson.encodeGarden(gardenForWeb(g)))
        val o = buildJsonObject {
            put("step", if (handles(step)) step else STEPS.first())
            put("steps", JsonArray(STEPS.map { JsonPrimitive(it) }))
            put("garden", garden)
        }
        return o.toString()
    }
}

/** Message de la page hôte (JS) vers Kotlin, via `JardinHost.post(json)`. */
sealed interface EditorMessage {
    data object Ready : EditorMessage
    /** Fermeture demandée par l'éditeur (retour de la barre du haut, retour système traité). */
    data object Close : EditorMessage
    /** Le jardin a changé : [garden] est le JSON complet. */
    data class Change(val garden: String) : EditorMessage
    /** L'utilisateur a changé d'étape à l'intérieur de l'éditeur. */
    data class Step(val id: String) : EditorMessage
    /** Sortie vers un écran natif : une étape de l'assistant, `advice`, `home`. */
    data class Leave(val to: String) : EditorMessage
    data class Error(val code: String, val message: String) : EditorMessage

    companion object {
        const val MAX_GARDEN_CHARS = 8_000_000
        val LEAVE_TARGETS: Set<String> = setOf("advice", "home")

        /** Décode un message ; null si illisible ou inconnu (jamais d'exception : le pont reçoit du JS). */
        fun parse(text: String): EditorMessage? {
            val o = try { Json.parseToJsonElement(text) as? JsonObject } catch (_: Exception) { null } ?: return null
            fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull
            return when (s("t")) {
                "ready" -> Ready
                "close" -> Close
                "change" -> {
                    val g = o["garden"] as? JsonObject ?: return null
                    val txt = g.toString()
                    if (txt.length > MAX_GARDEN_CHARS) null else Change(txt)
                }
                "step" -> s("id")?.takeIf { it in WizardSteps.ids }?.let { Step(it) }
                "leave" -> s("to")?.takeIf { it in WizardSteps.ids || it in LEAVE_TARGETS }?.let { Leave(it) }
                "error" -> Error(s("code") ?: "js", (s("message") ?: "").take(300))
                else -> null
            }
        }
    }
}

/** Résultat de la fusion d'un jardin renvoyé par l'éditeur web. */
sealed interface MergeResult {
    data class Merged(val garden: Garden, val changed: Boolean) : MergeResult
    data class Rejected(val reason: String) : MergeResult
}

/** Fusion du jardin édité par le web dans le jardin natif courant. */
object EditorMerge {
    /**
     * Le web renvoie le jardin entier. Règles : identité (`id`, `createdAt`), `status`, `updatedAt` (rafraîchi à l'enregistrement) et
     * `plan` (le web a reçu un plan vidé de son SVG) restent ceux du jardin natif ; tout le reste (nom, contexte, contour, obstacles,
     * aménagements, ouvertures, soleil, zones, tâches…) vient de l'éditeur. Refus si le JSON est illisible ou si l'`id` diffère.
     */
    fun merge(current: Garden, incomingJson: String): MergeResult {
        if (incomingJson.length > EditorMessage.MAX_GARDEN_CHARS) return MergeResult.Rejected("jardin trop volumineux")
        val incoming = try { JardinJson.decodeGarden(incomingJson) } catch (e: Exception) { return MergeResult.Rejected("jardin illisible") }
        if (incoming.id != current.id) return MergeResult.Rejected("autre jardin")
        val merged = incoming.copy(
            createdAt = current.createdAt, updatedAt = current.updatedAt, status = current.status, plan = current.plan,
        )
        return MergeResult.Merged(merged, merged != current)
    }

    /** Variante pour `WizardViewModel.update` : en cas de refus, le jardin reste inchangé. */
    fun apply(current: Garden, incomingJson: String): Garden = (merge(current, incomingJson) as? MergeResult.Merged)?.garden ?: current
}

/** Partage par lien / QR code (écran de partage). */
object QrShare {
    /** Adresse publique de l'application web (celle du lien « Continuer sur mon téléphone »). */
    const val PUBLIC_URL = "https://niafrond.github.io/jardin/"
    const val TOO_BIG_MESSAGE = "Ce jardin est trop détaillé pour tenir dans un QR code : utilisez le lien ou le fichier."
    const val LONG_LINK_CHARS = 6000

    data class Result(val code: String, val link: String, val appLink: String, val qrFits: Boolean) {
        val length: Int get() = code.length
        /** Message à afficher à la place du QR (null si le QR peut être dessiné). */
        val qrMessage: String? get() = if (qrFits) null else TOO_BIG_MESSAGE
        val longLinkNotice: String? get() = if (length > LONG_LINK_CHARS)
            "Ce lien est long (${Math.round(length / 1024.0)} Ko) : certaines messageries le coupent. Copiez-le puis collez-le dans une note ou un courriel, ou utilisez le fichier." else null
    }

    /** Prépare code, lien https, lien profond et possibilité de QR (`QR_MAX_BYTES` : même règle que `share-screen.js` + `qr.js`). */
    fun prepare(g: Garden): Result = fromCode(Transfer.encodeGarden(g))

    fun fromCode(code: String): Result {
        val link = Transfer.buildShareLink(code, PUBLIC_URL)
        val fits = Transfer.sizeInfo(code).fitsQr && link.length <= Transfer.QR_MAX_BYTES
        return Result(code, link, Transfer.buildAppLink(code), fits)
    }
}

/** Message de `qr-host.html` : `{t:'qr', ok, reason?}` (`reason` : `too-big` si le texte dépasse `QR_MAX_BYTES`, `error` sinon). */
data class QrMessage(val ok: Boolean, val reason: String?) {
    companion object {
        fun parse(text: String): QrMessage? {
            val o = try { Json.parseToJsonElement(text) as? JsonObject } catch (_: Exception) { null } ?: return null
            if ((o["t"] as? JsonPrimitive)?.contentOrNull != "qr") return null
            return QrMessage((o["ok"] as? JsonPrimitive)?.contentOrNull == "true", (o["reason"] as? JsonPrimitive)?.contentOrNull)
        }
    }
}

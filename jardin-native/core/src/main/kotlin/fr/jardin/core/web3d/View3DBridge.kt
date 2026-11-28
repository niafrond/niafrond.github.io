package fr.jardin.core.web3d

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.io.ByteArrayOutputStream
import java.util.Base64

/** Chemins et origine de la vue 3D web embarquée (WebView + `WebViewAssetLoader`). Logique pure, testée en JUnit. */
object View3DAssets {
    const val HOST = "appassets.androidplatform.net"
    /** Préfixe virtuel de [HOST] qui sert le dossier `assets/` de l'APK. */
    const val ASSETS_PATH = "/assets/"
    const val HOST_PAGE = "view3d-host.html"
    /** Hôtes externes déjà utilisés par la version web (photos Wikipédia, météo / altitude Open-Meteo) : rien d'autre n'est autorisé. */
    val ALLOWED_EXTERNAL_HOSTS: Set<String> = setOf("fr.wikipedia.org", "upload.wikimedia.org", "api.open-meteo.com")

    /** URL https de la page hôte. */
    fun hostPageUrl(): String = "https://$HOST$ASSETS_PATH$HOST_PAGE"

    /** Chemin d'un fichier dans les assets de l'APK pour une URL de [HOST] (null si hors du préfixe ou tentative de remontée `..`). */
    fun assetPathFor(url: String): String? {
        val prefix = "https://$HOST$ASSETS_PATH"
        if (!url.startsWith(prefix)) return null
        val p = url.substring(prefix.length).substringBefore('?').substringBefore('#')
        if (p.isEmpty() || p.split('/').any { it == ".." }) return null
        return p
    }

    /** Une requête de la WebView est-elle autorisée ? Origine des assets, ou l'un des hôtes externes connus (https uniquement). */
    fun isAllowed(url: String): Boolean {
        val m = Regex("^(https?)://([^/:?#]+)").find(url.lowercase()) ?: return url.startsWith("data:") || url.startsWith("blob:")
        val (scheme, host) = m.destructured
        if (host == HOST) return scheme == "https"
        return scheme == "https" && host in ALLOWED_EXTERNAL_HOSTS
    }

    /** Fichiers/dossiers copiés depuis `jardin/` (relatif aux racines du dépôt) : documentation pour la tâche Gradle et les tests. */
    val COPIED_DIRS = listOf("ui", "data", "vendor/three")
    val EXCLUDED = listOf("tests/**", "**/*.md", "sw.js")
    /** Fichiers que la page hôte doit trouver une fois l'APK assemblé. */
    val REQUIRED_ASSETS = listOf(HOST_PAGE, "ui/view3d.js", "ui/view3d.css", "vendor/three/three.module.min.js", "vendor/three/OrbitControls.js", "gl-worker.js", "render-gl.js")
}

/** Message envoyé par la page hôte JS vers Kotlin (via `JardinHost.post(json)`). */
sealed interface BridgeMessage {
    data object Ready : BridgeMessage
    data object Close : BridgeMessage
    /** [code] : `webgl2` (WebGL2 indisponible / vue non viable), `init` (échec de démarrage), `js` (erreur JavaScript). */
    data class Error(val code: String, val message: String) : BridgeMessage
    data class FileBegin(val id: String, val name: String, val mime: String, val chunks: Int) : BridgeMessage
    data class FileChunk(val id: String, val index: Int, val b64: String) : BridgeMessage
    data class FileEnd(val id: String) : BridgeMessage

    companion object {
        /** Décode un message ; null si illisible ou inconnu (jamais d'exception : le pont reçoit du JS). */
        fun parse(text: String): BridgeMessage? {
            val o = try { Json.parseToJsonElement(text) as? JsonObject } catch (_: Exception) { null } ?: return null
            fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull
            fun i(k: String) = (o[k] as? JsonPrimitive)?.intOrNull
            return when (s("t")) {
                "ready" -> Ready
                "close" -> Close
                "error" -> Error(s("code") ?: "js", s("message") ?: "")
                "file-begin" -> { val id = s("id") ?: return null; val n = i("chunks") ?: return null
                    if (n < 0 || n > MAX_CHUNKS) null else FileBegin(id, sanitizeName(s("name")), s("mime") ?: "application/octet-stream", n) }
                "file-chunk" -> FileChunk(s("id") ?: return null, i("i") ?: return null, s("b64") ?: return null)
                "file-end" -> FileEnd(s("id") ?: return null)
                else -> null
            }
        }
        const val MAX_CHUNKS = 2000          // ~190 Mo au plus avec des tronçons de 96 Ko
        /** Nom de fichier sûr (pas de chemin, pas de caractères spéciaux). */
        fun sanitizeName(n: String?): String {
            val base = (n ?: "").substringAfterLast('/').substringAfterLast('\\').replace(Regex("[^A-Za-z0-9._-]"), "_").trim('.', '_')
            return base.ifEmpty { "jardin-3d.png" }.take(80)
        }
    }
}

/** Remonte un fichier transmis par tronçons base64 (l'export « Rendu photo » PNG). */
class FileAssembler {
    private var begin: BridgeMessage.FileBegin? = null
    private val parts = HashMap<Int, ByteArray>()
    class Done(val name: String, val mime: String, val bytes: ByteArray)

    /** Retourne le fichier complet à la réception de `file-end`, sinon null. Lève [IllegalStateException] si le flux est incohérent. */
    fun accept(m: BridgeMessage): Done? {
        when (m) {
            is BridgeMessage.FileBegin -> { begin = m; parts.clear() }
            is BridgeMessage.FileChunk -> {
                val b = begin?.takeIf { it.id == m.id } ?: error("tronçon sans début")
                if (m.index !in 0 until b.chunks) error("tronçon hors bornes")
                parts[m.index] = Base64.getDecoder().decode(m.b64)
            }
            is BridgeMessage.FileEnd -> {
                val b = begin?.takeIf { it.id == m.id } ?: error("fin sans début")
                val out = ByteArrayOutputStream()
                for (k in 0 until b.chunks) out.write(parts[k] ?: error("tronçon $k manquant"))
                begin = null; parts.clear()
                return Done(b.name, b.mime, out.toByteArray())
            }
            else -> {}
        }
        return null
    }
}

/** État de chargement de l'écran 3D web ; pilote spinner, erreur et bascule vers le renderer natif. */
sealed interface View3DState {
    data object Loading : View3DState
    data object Ready : View3DState
    /** Repli sur le renderer OpenGL natif ; [reason] est un message clair en français. */
    data class Fallback(val reason: String) : View3DState
    data object Closed : View3DState

    companion object {
        const val LOAD_TIMEOUT_MS = 30_000L
        fun reduce(s: View3DState, m: BridgeMessage): View3DState = when {
            s is Fallback || s is Closed -> s
            m is BridgeMessage.Close -> Closed
            m is BridgeMessage.Ready -> Ready
            m is BridgeMessage.Error && m.code == "webgl2" -> Fallback("WebGL2 n'est pas disponible dans la WebView de cet appareil : vue 3D simplifiée à la place.")
            m is BridgeMessage.Error && m.code == "init" -> Fallback("La vue 3D web n'a pas pu démarrer (${m.message.ifBlank { "erreur inconnue" }}) : vue 3D simplifiée à la place.")
            // une erreur JS pendant le chargement est fatale ; une fois prête, on la tolère
            m is BridgeMessage.Error && s is Loading -> Fallback("Erreur au chargement de la vue 3D web (${m.message.ifBlank { "inconnue" }}) : vue 3D simplifiée à la place.")
            else -> s
        }
        fun timeout(s: View3DState): View3DState = if (s is Loading) Fallback("La vue 3D web met trop de temps à démarrer : vue 3D simplifiée à la place.") else s
    }
}

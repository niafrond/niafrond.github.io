package fr.jardin.app.pdf

import android.content.Context
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.File

/** État de la génération du PDF (partagé entre le service, le bandeau et l'écran de téléchargement). */
sealed interface PdfJobState {
    object Idle : PdfJobState
    data class Running(val gardenName: String, val percent: Int, val label: String) : PdfJobState
    data class Ready(val gardenName: String, val filename: String, val sizeBytes: Long) : PdfJobState
    data class Failed(val message: String) : PdfJobState
}

/** Fichier du PDF prêt dans le stockage de l'app (`filesDir/pdf/`) + mémoire de l'état (survit au redémarrage). */
object PdfJob {
    private val _state = MutableStateFlow<PdfJobState>(PdfJobState.Idle)
    val state: StateFlow<PdfJobState> = _state

    fun dir(ctx: Context) = File(ctx.applicationContext.filesDir, "pdf").apply { mkdirs() }
    private fun meta(ctx: Context) = File(dir(ctx), "ready.json")
    fun file(ctx: Context, filename: String) = File(dir(ctx), filename)

    /** Dernière demande (pour « Réessayer en mode simplifié »). */
    @Volatile var lastGardenId: String? = null
    @Volatile var lastOptions: String? = null

    fun set(s: PdfJobState) { _state.value = s }

    /** Relit l'état persistant (au démarrage de l'app) : « PDF prêt » tant qu'il n'est pas supprimé. */
    fun restore(ctx: Context) {
        if (_state.value is PdfJobState.Running) return
        val m = meta(ctx)
        if (!m.isFile) { if (_state.value is PdfJobState.Ready) _state.value = PdfJobState.Idle; return }
        try {
            val o = JSONObject(m.readText()); val f = file(ctx, o.getString("filename"))
            _state.value = if (f.isFile) PdfJobState.Ready(o.optString("name"), f.name, f.length()) else PdfJobState.Idle
        } catch (_: Exception) { _state.value = PdfJobState.Idle }
    }

    fun markReady(ctx: Context, gardenName: String, f: File) {
        meta(ctx).writeText(JSONObject().put("filename", f.name).put("name", gardenName).toString())
        _state.value = PdfJobState.Ready(gardenName, f.name, f.length())
    }

    /** Supprime le PDF et l'état. */
    fun delete(ctx: Context) {
        dir(ctx).listFiles()?.forEach { it.delete() }
        _state.value = PdfJobState.Idle
    }

    fun uri(ctx: Context, f: File) = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
}

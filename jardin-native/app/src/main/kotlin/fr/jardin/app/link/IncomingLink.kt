package fr.jardin.app.link

import android.content.Intent
import fr.jardin.core.Transfer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Lien profond reçu (`jardin://import/<code>` ou lien https du site) : conservé jusqu'à ce que l'app propose l'import. */
object IncomingLink {
    private val _code = MutableStateFlow<String?>(null)
    val code: StateFlow<String?> = _code

    /** Extrait le code d'un `Intent` VIEW ; ignore les autres liens. */
    fun handle(intent: Intent?) {
        val url = intent?.dataString ?: return
        val route = Transfer.routeFromIncomingUrl(url) ?: return
        _code.value = route.removePrefix("#/import/")
    }
    fun consume() { _code.value = null }

    private val _openPdf = MutableStateFlow(false)
    /** Vrai quand l'app est ouverte depuis la notification « le PDF est prêt ». */
    val openPdf: StateFlow<Boolean> = _openPdf
    fun openPdfHandled() { _openPdf.value = false }
    fun handleOpenPdf(intent: Intent?) { if (intent?.getBooleanExtra(fr.jardin.app.pdf.PdfNotifications.EXTRA_OPEN_PDF, false) == true) _openPdf.value = true }
}

package fr.jardin.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.jardin.app.AppContainer
import fr.jardin.app.LocalHostScreens
import fr.jardin.app.web.QrState
import fr.jardin.core.Garden
import fr.jardin.core.webedit.QrShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Écran de partage (équivalent de « Continuer sur mon téléphone » du web) : lien, QR code, fichier.
 * Le QR du lien est dessiné par `jardin/qr.js` dans une WebView ([QrCodeView]) ; s'il dépasse `QR_MAX_BYTES`, un message
 * propose le lien ou le fichier à la place.
 */
@Composable
fun ShareDialog(garden: Garden, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val exchange = remember { AppContainer.get(ctx.applicationContext).exchange }
    val prepared by produceState<Result<QrShare.Result>?>(null, garden.id, garden.updatedAt) {
        value = withContext(Dispatchers.Default) { runCatching { QrShare.prepare(garden) } }
    }
    var msg by remember { mutableStateOf("") }
    fun send(text: String, subject: String) = runCatching {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_SUBJECT, subject)
        ctx.startActivity(Intent.createChooser(i, "Partager").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { msg = "Partage impossible : ${it.message}" }
    fun copy(text: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Lien du jardin", text)); msg = "Lien copié."
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Continuer sur un autre appareil") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Tout reste entre vos appareils, rien n’est stocké en ligne. ⚠️ Le lien contient votre jardin : ne le partagez qu’avec vous-même.", style = MaterialTheme.typography.bodySmall)
                val p = prepared
                when {
                    p == null -> Text("Préparation du lien…")
                    p.isFailure -> Text("Impossible de préparer le transfert : ${p.exceptionOrNull()?.message ?: "erreur inconnue"}", color = MaterialTheme.colorScheme.error)
                    else -> {
                        val r = p.getOrThrow()
                        Text("1. Le lien", fontWeight = FontWeight.Bold)
                        SelectionContainer { Text(if (r.link.length > 160) r.link.take(157) + "…" else r.link, style = MaterialTheme.typography.bodySmall) }
                        OutlinedButton({ copy(r.link) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("📋 Copier le lien") }
                        OutlinedButton({ send(r.link, "Jardin « ${garden.name} »") }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("🔗 Partager le lien") }
                        OutlinedButton({ send(r.code, "Jardin « ${garden.name} » (code)") }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("Partager le code seul") }
                        r.longLinkNotice?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        Text("2. Le QR code", fontWeight = FontWeight.Bold)
                        if (r.qrFits) {
                            Text("Scannez-le avec l’appareil photo du téléphone.", style = MaterialTheme.typography.bodySmall)
                            LocalHostScreens.current.qr(r.link, Modifier.align(Alignment.CenterHorizontally), 260.dp)
                        } else Text(r.qrMessage ?: "", color = MaterialTheme.colorScheme.error)
                        Text("3. Le fichier", fontWeight = FontWeight.Bold)
                        OutlinedButton({ runCatching { send(exchange.exportJson(garden), "Jardin « ${garden.name} » (jardin-v1)") }.onFailure { msg = "Export impossible : ${it.message}" } },
                            Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("⬇ Exporter le jardin (JSON)") }
                    }
                }
                if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
    )
}

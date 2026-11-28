package fr.jardin.app.pdf

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import fr.jardin.core.pdf.PdfOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Actions sur le PDF prêt : enregistrer (sélecteur de fichier), partager (FileProvider + ACTION_SEND), supprimer. */
object PdfActions {
    fun share(ctx: Context, filename: String) {
        val f = PdfJob.file(ctx, filename); if (!f.isFile) return
        val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, PdfJob.uri(ctx, f))
            .putExtra(Intent.EXTRA_SUBJECT, "Plan du jardin").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Partager le PDF").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    fun copyTo(ctx: Context, filename: String, dest: Uri): Boolean = try {
        ctx.contentResolver.openOutputStream(dest)?.use { out -> PdfJob.file(ctx, filename).inputStream().use { it.copyTo(out) } }; true
    } catch (_: Exception) { false }
}

/** Fenêtre d'options du PDF (équivalent de `ui/pdf-dialog.js`) : demande la permission de notification puis lance le service. */
@Composable
fun PdfExportDialog(gardenId: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var o by remember { mutableStateOf(PdfOptions()) }
    fun launch() { PdfGenerationService.start(ctx, gardenId, o); Toast.makeText(ctx, "Création du PDF lancée. Vous pouvez quitter l'app : une notification vous préviendra.", Toast.LENGTH_LONG).show(); onDismiss() }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { launch() } // lancé même si refusé : le bandeau reste visible
    @Composable fun chk(label: String, hint: String? = null, v: Boolean, set: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(v, set)
            Column { Text(label); if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("📄 Exporter en PDF") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Un PDF complet, utilisable seul sur le terrain. Il se crée en arrière-plan : vous pouvez quitter l'app.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Format du plan  ")
                    FilterChip(o.format == "a4", { o = o.copy(format = "a4") }, { Text("A4 paysage") }); Spacer(Modifier.width(8.dp))
                    FilterChip(o.format == "a3", { o = o.copy(format = "a3") }, { Text("A3 paysage") })
                }
                Text("Niveaux du plan (cumulatifs)", style = MaterialTheme.typography.titleSmall)
                chk("Niveau 1 : terrain et mobilier", null, o.level1) { o = o.copy(level1 = it) }
                chk("Niveau 2 : + zones", null, o.level2) { o = o.copy(level2 = it) }
                chk("Niveau 3 : + plantations", null, o.level3) { o = o.copy(level3 = it) }
                chk("Une fiche par zone", null, o.zonePages) { o = o.copy(zonePages = it) }
                chk("Conseils, calendrier, entretien, arrosage", null, o.advice) { o = o.copy(advice = it) }
                chk("Listes de courses", null, o.shopping) { o = o.copy(shopping = it) }
                chk("Plan complet à calques PDF", "Calques activables dans Acrobat, Foxit… (ignorés par beaucoup de lecteurs mobiles)", o.layers) { o = o.copy(layers = it) }
                chk("Photos des essences", "Photos Wikipédia ; sinon pastilles de couleur (nécessite le réseau, sinon pastilles)", o.photos) { o = o.copy(photos = it) }
                chk("Vues isométriques", null, o.iso) { o = o.copy(iso = it) }
                chk("Mode simplifié", "Sans photos ni calques : plus léger, pour un appareil limité", o.simplified) { o = if (it) o.asSimplified() else o.copy(simplified = false, photos = true, layers = true) }
                Text("Floraison représentée", style = MaterialTheme.typography.titleSmall)
                val months = listOf("Pleine floraison") + listOf("Janvier", "Février", "Mars", "Avril", "Mai", "Juin", "Juillet", "Août", "Septembre", "Octobre", "Novembre", "Décembre")
                var open by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(onClick = { open = true }) { Text(months[o.month ?: 0]) }
                    DropdownMenu(open, { open = false }) { months.forEachIndexed { i, m -> DropdownMenuItem(text = { Text(m) }, onClick = { o = o.copy(month = if (i == 0) null else i); open = false }) } }
                }
            }
        },
        confirmButton = { Button(onClick = { if (PdfNotifications.canNotify(ctx)) launch() else perm.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Générer le PDF") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } })
}

/** Carte « PDF prêt / en cours / échec » avec Télécharger, Partager, Supprimer, Annuler. */
@Composable
fun PdfStatusCard(modifier: Modifier = Modifier, compact: Boolean = false) {
    val ctx = LocalContext.current
    val state by PdfJob.state.collectAsState()
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<String?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val name = pending; pending = null
        if (uri != null && name != null) scope.launch { val ok = withContext(Dispatchers.IO) { PdfActions.copyTo(ctx, name, uri) }; Toast.makeText(ctx, if (ok) "PDF enregistré." else "Enregistrement impossible.", Toast.LENGTH_SHORT).show() }
    }
    when (val s = state) {
        PdfJobState.Idle -> Unit
        is PdfJobState.Running -> ElevatedCard(modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text("PDF de « ${s.gardenName} » en cours…", style = MaterialTheme.typography.titleSmall)
                Text(s.label, style = MaterialTheme.typography.bodySmall)
                LinearProgressIndicator(progress = { s.percent / 100f }, Modifier.fillMaxWidth().padding(vertical = 8.dp))
                if (!compact) Text("Vous pouvez quitter l'app : une notification vous préviendra.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { PdfGenerationService.cancel(ctx) }) { Text("Annuler") }
            }
        }
        is PdfJobState.Ready -> ElevatedCard(modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text("Le PDF est prêt", style = MaterialTheme.typography.titleSmall)
                Text("« ${s.gardenName} » · ${s.filename} · ${(s.sizeBytes / 1024)} Ko", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { pending = s.filename; save.launch(s.filename) }) { Text("⬇ Télécharger") }
                    OutlinedButton(onClick = { PdfActions.share(ctx, s.filename) }) { Text("Partager") }
                    TextButton(onClick = { PdfJob.delete(ctx); PdfNotifications.clearReady(ctx) }) { Text("Supprimer") }
                }
            }
        }
        is PdfJobState.Failed -> ElevatedCard(modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text("PDF impossible", style = MaterialTheme.typography.titleSmall)
                Text(s.message, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val gid = PdfJob.lastGardenId
                    if (gid != null) Button(onClick = { PdfGenerationService.start(ctx, gid, PdfOptions.fromJson(PdfJob.lastOptions).asSimplified()) }) { Text("Réessayer en mode simplifié") }
                    TextButton(onClick = { PdfJob.set(PdfJobState.Idle) }) { Text("Fermer") }
                }
            }
        }
    }
}

/** Écran de téléchargement (cible de la notification « le PDF est prêt »). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PdfDownloadScreen(onBack: () -> Unit) {
    val state by PdfJob.state.collectAsState()
    Scaffold(topBar = { TopAppBar(title = { Text("PDF du jardin") }, navigationIcon = { TextButton(onClick = onBack) { Text("← Retour") } }) }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state is PdfJobState.Idle) Text("Aucun PDF en attente. Lancez « Exporter en PDF » depuis un jardin.")
            PdfStatusCard()
        }
    }
}

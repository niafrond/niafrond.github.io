package fr.jardin.app.link

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import fr.jardin.app.AppContainer
import fr.jardin.core.Transfer

/** Aperçu du jardin reçu par lien, puis import (`GardenExchange.importCode`). */
@Composable
fun ImportLinkHost(onImported: (String) -> Unit) {
    val code by IncomingLink.code.collectAsState()
    val ctx = LocalContext.current
    val c = code ?: return
    val preview = remember(c) { try { Result.success(Transfer.describeGarden(Transfer.decodeGarden(c))) } catch (e: Exception) { Result.failure<fr.jardin.core.GardenDescription>(e) } }
    var error by remember(c) { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = { IncomingLink.consume() },
        title = { Text("Importer un jardin ?") },
        text = {
            Column {
                val d = preview.getOrNull()
                if (d == null) Text(preview.exceptionOrNull()?.message ?: "Lien illisible.")
                else Text("« ${d.name} » : ${"%.0f".format(d.areaM2)} m², ${d.zones} zone(s), ${d.plants} plant(s). Une copie sera ajoutée à vos jardins.")
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            if (preview.isSuccess) TextButton(onClick = {
                try { val g = AppContainer.get(ctx).exchange.importCode(c); IncomingLink.consume(); onImported(g.id) } catch (e: Exception) { error = e.message ?: "Import impossible." }
            }) { Text("Importer") }
        },
        dismissButton = { TextButton(onClick = { IncomingLink.consume() }) { Text(if (preview.isSuccess) "Annuler" else "Fermer") } })
}

package fr.jardin.app.geo

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import fr.jardin.core.geo.Compass
import kotlinx.coroutines.flow.catch

/**
 * « 🧭 Utiliser la boussole du téléphone » : le haut du plan est orienté face à soi ; `onApply(northAngle)` reçoit l'angle du nord
 * (0 = nord en haut, sens horaire) = 360 - cap. À brancher sur « Orienter le plan » (étape Terrain / pastille du nord).
 * `lat`/`lon` (position du jardin) servent à la déclinaison magnétique.
 */
@Composable
fun CompassOrientDialog(lat: Double?, lon: Double?, onApply: (Int) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var reading by remember { mutableStateOf<HeadingReading?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        Sensors.heading(ctx, lat, lon).catch { error = if (it.message == "unsupported") "Ce téléphone n'a pas de boussole." else "Boussole indisponible." }.collect { reading = it }
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("🧭 Boussole du téléphone") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Placez-vous dos à la maison, face au jardin, et pointez le haut du téléphone devant vous : le haut du plan sera orienté dans cette direction.")
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                reading?.let { r ->
                    Text("Cap : ${"%.0f".format(r.degrees)} °  ·  nord à ${Compass.northAngleInt(r.degrees)} ° sur le plan", style = MaterialTheme.typography.titleMedium)
                    Compass.calibrationMessage(r.status)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                } ?: if (error == null) Text("Recherche du cap…") else Unit
            }
        },
        confirmButton = { TextButton(enabled = reading != null, onClick = { reading?.let { onApply(Compass.northAngleInt(it.degrees)) } }) { Text("Valider") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } })
}

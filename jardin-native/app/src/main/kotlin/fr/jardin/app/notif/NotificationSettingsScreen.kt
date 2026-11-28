package fr.jardin.app.notif

import android.Manifest
import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import fr.jardin.app.AppContainer
import fr.jardin.core.app.NotificationSettings
import java.time.LocalDate

/** Réglages des notifications d'arrosage (SettingsStore) ; reprogramme les alarmes à chaque changement. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { AppContainer.get(ctx).settings }
    var s by remember { mutableStateOf(store.get().notifications) }
    fun update(n: NotificationSettings) { s = n; val cur = store.get(); store.save(cur.copy(notifications = n)); WateringScheduler.enqueue(ctx) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) update(s.copy(enabled = true)) }
    val hasPerm = fr.jardin.app.pdf.PdfNotifications.canNotify(ctx)
    val exactOk = remember(s) { ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms() }

    @Composable fun sw(label: String, v: Boolean, enabled: Boolean = true, set: (Boolean) -> Unit) =
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) { Text(label, Modifier.weight(1f)); Switch(v, set, enabled = enabled) }

    Scaffold(topBar = { TopAppBar(title = { Text("Notifications d'arrosage") }, navigationIcon = { TextButton(onClick = onBack) { Text("← Retour") } }) }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Les rappels sont calculés sur votre appareil à partir de la météo (Open-Meteo) ; hors connexion, l'app se rabat sur le calendrier théorique.", style = MaterialTheme.typography.bodySmall)
            sw("Activer les rappels d'arrosage", s.enabled) { on -> if (on && !hasPerm) perm.launch(Manifest.permission.POST_NOTIFICATIONS) else update(s.copy(enabled = on)) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Heure du rappel")
                OutlinedButton(onClick = { TimePickerDialog(ctx, { _, h, m -> update(s.copy(hour = h, minute = m)) }, s.hour, s.minute, true).show() }) { Text("%02d:%02d".format(s.hour, s.minute)) }
            }
            sw("Alerte de gel", s.frost) { update(s.copy(frost = it)) }
            sw("Alerte de forte chaleur", s.heat) { update(s.copy(heat = it)) }
            sw("Tâches du mois (taille, plantation)", s.monthlyTasks) { update(s.copy(monthlyTasks = it)) }
            val vac = s.vacationUntil
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Vacances jusqu'au")
                OutlinedButton(onClick = {
                    val d = vac?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now().plusDays(7)
                    android.app.DatePickerDialog(ctx, { _, y, m, day -> update(s.copy(vacationUntil = LocalDate.of(y, m + 1, day).toString())) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                }) { Text(vac ?: "aucune") }
                if (vac != null) TextButton(onClick = { update(s.copy(vacationUntil = null)) }) { Text("Effacer") }
            }
            if (s.enabled && !exactOk) {
                Text("Pour un rappel à l'heure près, autorisez les « alarmes et rappels » ; sinon Android peut décaler la notification de quelques minutes.", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))) }) { Text("Autoriser les alarmes exactes") }
            }
            if (s.enabled) Text("Si les rappels n'arrivent pas, vérifiez que l'économie de batterie n'est pas restreinte pour Jardin.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

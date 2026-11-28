package fr.jardin.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.jardin.core.Garden
import fr.jardin.core.app.WizardGuards
import fr.jardin.core.render.*
import fr.jardin.core.validateGarden
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant

/** État de l'étape « Rendu » (vue, âge, saison, calques, plein écran, message de validation). */
class RenderController {
    var tab by mutableStateOf("zones")          // zones | iso | elev
    var vue by mutableStateOf("top")            // id de VIEWS
    var plan by mutableStateOf(true)            // true = plan, false = illustré
    var young by mutableStateOf(false)
    var month by mutableStateOf<Int?>(null)
    var dims by mutableStateOf(true)
    var legend by mutableStateOf(true)
    var sun by mutableStateOf(false)
    var names by mutableStateOf(true)
    var fullscreen by mutableStateOf(false)
    var errors by mutableStateOf<List<String>>(emptyList())
    var warnings by mutableStateOf<List<String>>(emptyList())
    var message by mutableStateOf("")
    val camera = SceneCamera()

    fun layers() = RenderLayers(dims = dims, legend = legend, sun = sun, names = names, zoneNames = true)

    fun selectTab(t: String) {
        tab = t
        vue = when (t) { "iso" -> "iso-se"; "elev" -> "front-s"; else -> "top" }
        camera.reset()
    }

    /** Valide le jardin : erreurs bloquantes affichées, sinon statut « validated ». Retourne le jardin mis à jour ou null. */
    fun validate(g: Garden): Garden? {
        val v = validateGarden(g)
        if (!v.ok) { errors = v.errors; warnings = emptyList(); message = "Validation impossible."; return null }
        errors = emptyList(); warnings = v.warnings; message = "Plan validé : les conseils sont débloqués."
        return g.copy(status = "validated", plan = g.plan.copy(svg = null, views = null, validatedAt = Instant.now().toString()))
    }
}

private val MONTHS_SHORT_C = listOf("Janv.", "Févr.", "Mars", "Avr.", "Mai", "Juin", "Juil.", "Août", "Sept.", "Oct.", "Nov.", "Déc.")

/** Calcule la scène hors du fil principal (le placement des plants peut être coûteux). */
@Composable
private fun rememberScene(g: Garden, c: RenderController, w: Double, h: Double): Scene? {
    val state = produceState<Scene?>(null, g, c.vue, c.plan, c.young, c.month, c.dims, c.legend, c.sun, c.names, w, h) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                val age = if (c.young) "young" else "adult"
                if (c.vue == "top") renderPlan(g, PlanOpts(if (c.plan) "plan" else "illustrated", age, c.month, c.layers(), w, h))
                else renderView(g, ViewOpts(c.vue, c.month, age, c.layers(), w, h))
            }.getOrNull()
        }
    }
    return state.value
}

@Composable
private fun rememberSceneSize(): Pair<Double, Double> = Pair(1000.0, 760.0)

@Composable
private fun ViewControls(c: RenderController) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(c.tab == "zones", { c.selectTab("zones") }, label = { Text("Zones") })
            FilterChip(c.tab == "iso", { c.selectTab("iso") }, label = { Text("Isométrique") })
            FilterChip(c.tab == "elev", { c.selectTab("elev") }, label = { Text("Élévations") })
        }
        val subs = when (c.tab) { "iso" -> VIEWS.filter { it.id.startsWith("iso") }; "elev" -> VIEWS.filter { it.id.startsWith("front") }; else -> emptyList() }
        if (subs.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            subs.forEach { v -> FilterChip(c.vue == v.id, { c.vue = v.id; c.camera.reset() }, label = { Text(v.label) }) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (c.tab == "zones") {
                FilterChip(c.plan, { c.plan = true }, label = { Text("📐 Plan") })
                FilterChip(!c.plan, { c.plan = false }, label = { Text("🎨 Illustré") })
            }
            FilterChip(c.young, { c.young = !c.young }, label = { Text("🌱 Jeunes plants") })
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("🌸 Saison", style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = (c.month ?: 0).toFloat(), onValueChange = { c.month = it.toInt().takeIf { m -> m >= 1 } },
                valueRange = 0f..12f, steps = 11, modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            Text(c.month?.let { MONTHS_SHORT_C[it - 1] } ?: monthLabel(null), Modifier.padding(end = 4.dp), style = MaterialTheme.typography.bodyMedium)
        }
        Text("🗂 Calques", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(c.dims, { c.dims = !c.dims }, label = { Text("Cotes") })
            FilterChip(c.legend, { c.legend = !c.legend }, label = { Text("Légende") })
            FilterChip(c.sun, { c.sun = !c.sun }, label = { Text("Ensoleillement") })
            FilterChip(c.names, { c.names = !c.names }, label = { Text("Noms des essences") })
        }
    }
}

@Composable
private fun ZoomButtons(c: RenderController, modifier: Modifier = Modifier) {
    Row(modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("＋" to { c.camera.zoomBy(1.4f) }, "－" to { c.camera.zoomBy(1 / 1.4f) }, "⤢" to { c.camera.reset() }).forEach { (t, f) ->
            Surface(Modifier.clip(RoundedCornerShape(10.dp)), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f), tonalElevation = 2.dp, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                Text(t, Modifier.androidxClickable(f).padding(horizontal = 14.dp, vertical = 8.dp), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

private fun Modifier.androidxClickable(f: () -> Unit): Modifier = this.then(Modifier.clickable { f() })

@Composable
private fun SceneBox(g: Garden, c: RenderController, modifier: Modifier) {
    var px by remember { mutableStateOf(Pair(1000, 760)) }
    // hauteur logique de la scène d'après le rapport d'aspect de la zone (comme le web : 640 à 1500)
    val h = (1000.0 * px.second / px.first.coerceAtLeast(1)).coerceIn(640.0, 1500.0)
    val scene = rememberScene(g, c, 1000.0, h)
    Box(modifier.onSizeChanged { if (it.width > 50 && it.height > 50) px = Pair(it.width, it.height) }) {
        SceneView(scene, c.camera, Modifier.fillMaxSize())
        if (scene == null) Text("Calcul du rendu…", Modifier.align(Alignment.Center), style = MaterialTheme.typography.bodyMedium)
        ZoomButtons(c, Modifier.align(Alignment.BottomEnd))
    }
}

@Composable
private fun ValidationMessages(c: RenderController) {
    if (c.errors.isNotEmpty()) {
        Notice("Le plan ne peut pas être validé\n" + c.errors.joinToString("\n") { "• $it" } + "\nCorrigez ces points avec « Modifier », puis revalidez.", warn = true)
    } else if (c.warnings.isNotEmpty()) Notice("Points d’attention\n" + c.warnings.joinToString("\n") { "• $it" })
    if (c.message.isNotEmpty() && c.errors.isEmpty()) Text(c.message, style = MaterialTheme.typography.bodyMedium)
}

/** Étape « Rendu » dans la page de l'assistant : plan final aux vraies couleurs, vues, calques, validation. */
@Composable
fun RenderStep(g: Garden, c: RenderController, onValidated: (Garden) -> Unit, onModify: () -> Unit, onSoon: (String) -> Unit, onAdvice: () -> Unit) {
    val validated = g.status == "validated"
    LaunchedEffect(Unit) { if (validated && c.message.isEmpty()) g.plan.validatedAt?.take(10)?.split("-")?.takeIf { it.size == 3 }?.let { c.message = "Plan validé le ${it[2]}/${it[1]}/${it[0]}." } }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ViewControls(c)
        SceneBox(g, c, Modifier.fillMaxWidth().height(380.dp).clip(RoundedCornerShape(12.dp)))
        OutlinedButton(onClick = { c.fullscreen = true }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("⤢ Plan en plein écran") }
        ValidationMessages(c)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onSoon("3d") }, Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("🧊 Vue 3D") }
            OutlinedButton(onClick = { onSoon("pdf") }, Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("📄 PDF du jardin") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onModify, Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("← Modifier") }
            Button(onClick = { c.validate(g)?.let(onValidated) }, Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                Text(if (validated) "✅ Revalider le plan" else "✅ Valider le plan")
            }
        }
        if (validated) Button(onClick = onAdvice, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("Conseils →") }
    }
}

/** Atelier plein écran du rendu : scène sur tout l'espace, vues en haut, barre du bas fixe. */
@Composable
fun RenderWorkshop(g: Garden, c: RenderController, onValidated: (Garden) -> Unit, onModify: () -> Unit, onSoon: (String) -> Unit, onAdvice: () -> Unit) {
    BackHandler { c.fullscreen = false }
    val validated = g.status == "validated"
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 4.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(c.tab == "zones", { c.selectTab("zones") }, label = { Text("Zones") })
            FilterChip(c.tab == "iso", { c.selectTab("iso") }, label = { Text("Isométrique") })
            FilterChip(c.tab == "elev", { c.selectTab("elev") }, label = { Text("Élévations") })
            val subs = when (c.tab) { "iso" -> VIEWS.filter { it.id.startsWith("iso") }; "elev" -> VIEWS.filter { it.id.startsWith("front") }; else -> emptyList() }
            subs.forEach { v -> FilterChip(c.vue == v.id, { c.vue = v.id; c.camera.reset() }, label = { Text(v.label) }) }
            FilterChip(c.young, { c.young = !c.young }, label = { Text("🌱 Jeunes") })
            FilterChip(c.dims, { c.dims = !c.dims }, label = { Text("Cotes") })
            FilterChip(c.legend, { c.legend = !c.legend }, label = { Text("Légende") })
            FilterChip(c.sun, { c.sun = !c.sun }, label = { Text("Ensoleillement") })
            FilterChip(c.names, { c.names = !c.names }, label = { Text("Noms") })
        }
        SceneBox(g, c, Modifier.weight(1f).fillMaxWidth())
        if (c.errors.isNotEmpty() || c.warnings.isNotEmpty()) Column(Modifier.padding(horizontal = 8.dp)) { ValidationMessages(c) }
        Surface(color = MaterialTheme.colorScheme.background, tonalElevation = 2.dp) {
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { c.fullscreen = false }, Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("OK") }
                OutlinedButton(onClick = { c.fullscreen = false; onModify() }, Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("← Modifier") }
                if (validated) Button(onClick = { c.fullscreen = false; onAdvice() }, Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("Conseils →") }
                else Button(onClick = { c.validate(g)?.let(onValidated) }, Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("✅ Valider le plan", maxLines = 1) }
            }
        }
    }
}

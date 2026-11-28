package fr.jardin.app.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.jardin.app.WizardViewModel
import fr.jardin.app.plan.BoundaryController
import fr.jardin.app.plan.ItemsController
import fr.jardin.app.plan.ZonesController
import fr.jardin.core.app.WizardState
import fr.jardin.core.plan.ContourState
import fr.jardin.core.app.WizardSteps
import fr.jardin.core.webedit.WebEditor
import fr.jardin.app.web.WebEditorScreen

@Composable
fun WizardScreen(gardenId: String, onBack: () -> Unit, onPdf: (String) -> Unit = {}) {
    val app = LocalContext.current.applicationContext as Application
    val vm: WizardViewModel = viewModel(key = "wizard-$gardenId", factory = WizardViewModel.Factory(app, gardenId))
    val state by vm.state.collectAsState()
    val notFound by vm.notFound.collectAsState()
    val saveStatus by vm.saveStatus.collectAsState()
    val s = state

    if (notFound) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Jardin introuvable.", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = onBack) { Text("← Retour à l’accueil") }
        }
        return
    }
    if (s == null) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp)) { Text("Chargement…") }
        return
    }

    // sous-écrans (conseils, courses, coût, 3D, rendu) et relevé GPS : conservés à la rotation et au retour du PDF
    var sub by rememberSaveable(gardenId) { mutableStateOf<String?>(null) }
    var gpsOpen by rememberSaveable(gardenId) { mutableStateOf(false) }
    val openSub: (String) -> Unit = { if (it == "pdf") onPdf(gardenId) else sub = it }

    // éditeur web embarqué (« Éditeur avancé ») : plein écran, conservé à la rotation ; au retour, les éditeurs natifs repartent du jardin édité
    var webEditor by rememberSaveable(gardenId) { mutableStateOf(false) }
    if (webEditor && WebEditor.handles(s.stepId)) {
        WebEditorScreen(
            s.garden, s.stepId, onChange = vm::update,
            onStep = { id -> if (WebEditor.handles(id)) vm.goTo(id) },
            onClose = { to ->
                webEditor = false; vm.resetEditors()
                when { to == "advice" -> sub = "advice"; to != null && to in WizardSteps.ids -> vm.goTo(to) }
            },
        )
        return
    }
    val editors = vm.editors ?: return
    val boundary = editors.boundary
    // relevé GPS guidé (plein écran) : applique le contour, le nord en haut et la position du jardin
    if (s.stepId == "boundary" && gpsOpen) {
        fr.jardin.app.geo.GpsSurveyScreen(
            gardenId = gardenId,
            onResult = { c ->
                vm.update { g -> fr.jardin.core.geo.GpsSurvey.applyToGarden(g, c) }
                boundary.load(ContourState(c.points, c.closed))
                gpsOpen = false
            },
            onCancel = { gpsOpen = false },
            onManual = { gpsOpen = false },
        )
        return
    }
    // atelier plein écran de l'étape Terrain : le plan prend tout l'écran, barre du bas fixe
    if (s.stepId == "boundary" && boundary.fullscreen) {
        BoundaryWorkshop(s.garden, boundary, onChange = vm::update, onGps = { gpsOpen = true })
        return
    }
    // étapes Aménagements et Zones : même principe (atelier plein écran, barre du bas fixe)
    val items = editors.items
    val zonesEd = editors.zones
    if (s.stepId == "items" && items.fullscreen) {
        ItemsWorkshop(items, s.garden)
        return
    }
    if (s.stepId == "zones" && zonesEd.fullscreen) {
        ZonesWorkshop(zonesEd, s.garden)
        return
    }

    // étape Rendu : atelier plein écran, écrans après validation (conseils, courses, coût) et écrans « bientôt »
    val render = remember(gardenId) { RenderController() }
    if (s.stepId == "render" && render.fullscreen) {
        RenderWorkshop(s.garden, render, onValidated = { g -> vm.update { g }; sub = null }, onModify = { vm.goTo("plants") }, onSoon = openSub, onAdvice = { sub = "advice" })
        return
    }
    // étape Rendu par le moteur web (plan-step.js dans une WebView) ; repli sur le rendu Compose si le moteur web échoue
    var renderWebFailed by rememberSaveable(gardenId) { mutableStateOf(false) }
    if (s.stepId == "render" && !render.fullscreen && !renderWebFailed && (sub == null || sub == "review") && (s.garden.status != "validated" || sub == "review")) {
        fr.jardin.app.web.RenderWebScreen(
            s.garden,
            onValidated = { at -> vm.update { g -> g.copy(status = "validated", plan = g.plan.copy(svg = null, views = null, validatedAt = at ?: java.time.Instant.now().toString())) }; sub = null },
            onBack = { if (sub == "review") sub = null else vm.goTo("plants") },
            onPdf = { onPdf(gardenId) }, on3d = { sub = "3d" }, onAdvice = { sub = "advice" },
            onFallback = { renderWebFailed = true },
        )
        return
    }
    when (sub) {
        "advice" -> { AdviceScreen(s.garden, onChange = vm::update, onBack = { sub = null }, onPdf = { onPdf(gardenId) }); return }
        "shopping" -> { ShoppingScreen(s.garden, onBack = { sub = null }); return }
        "cost" -> { CostScreen(s.garden, onBack = { sub = null }); return }
        "3d" -> { BackHandler { sub = null }; fr.jardin.app.gl.Garden3DWebScreen(s.garden, onClose = { sub = null }); return }
    }

    // « Précédent » du système : étape précédente, puis accueil depuis la première étape.
    BackHandler(enabled = s.previous != null) { vm.goPrevious() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { WizardHeader(s, saveStatus, onBack = onBack, onSelect = vm::goTo) },
        bottomBar = { WizardNav(s, onPrevious = vm::goPrevious, onNext = vm::goNext) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(s.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            s.notes.forEach { Notice(it.message, warn = true) }
            when (s.stepId) {
                "context" -> ContextStep(s.garden, onChange = vm::update)
                "boundary" -> BoundaryStep(s.garden, boundary, onChange = vm::update, onGps = { gpsOpen = true })
                "items" -> ItemsStep(items, s.garden)
                "zones" -> { ZonesStep(zonesEd, s.garden); Review3dButton { sub = "3d" } }
                "wished" -> WishedStepScreen(s.garden, onChange = vm::update)
                "sun" -> SunStepScreen(s.garden, onChange = vm::update)
                "beds" -> BedsStepScreen(s.garden, onChange = vm::update, goTo = vm::goTo)
                "plants" -> { PlantsStepScreen(s.garden, onChange = vm::update, goTo = vm::goTo); Review3dButton { sub = "3d" } }
                "render" -> if (s.garden.status == "validated" && sub != "review") GardenHomeScreen(
                    s.garden, onReview = { sub = "review" }, onAdvice = { sub = "advice" }, onShopping = { sub = "shopping" }, onCost = { sub = "cost" },
                    onPdf = { onPdf(gardenId) }, on3d = { sub = "3d" }, onEdit = { vm.goTo("plants") },
                ) else RenderStep(s.garden, render, onValidated = { g -> vm.update { g }; sub = null }, onModify = { vm.goTo("plants") }, onSoon = openSub, onAdvice = { sub = "advice" })
                else -> ComingSoonStep(s.step.label)
            }
            if (WebEditor.handles(s.stepId)) AdvancedEditorButton(s.stepId) { webEditor = true }
        }
    }
}

@Composable
private fun WizardHeader(s: WizardState, saveStatus: String, onBack: () -> Unit, onSelect: (String) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onBack) { Text("←") }
                Text(
                    s.garden.name.ifBlank { "Jardin sans nom" }, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                )
                Text(saveStatus, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SegmentedProgress(s, onSelect)
            StepPicker(s, onSelect)
        }
    }
}

/** Barre de progression : un segment par étape, cliquable (étape courante pleine, étapes passées teintées). */
@Composable
private fun SegmentedProgress(s: WizardState, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        WizardSteps.all.forEachIndexed { i, step ->
            val color = when {
                i == s.index -> MaterialTheme.colorScheme.primary
                i < s.index -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outline
            }
            Box(
                Modifier.weight(1f).height(28.dp).clickable { onSelect(step.id) },
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) {
                Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(color))
            }
        }
    }
}

/** Sélecteur d'étape : liste des 9 étapes avec leur numéro et leur icône. */
@Composable
private fun StepPicker(s: WizardState, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
            Text("${s.step.icon}  ${s.title}  ▾")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            WizardSteps.all.forEachIndexed { i, step ->
                DropdownMenuItem(
                    text = { Text("${step.icon}  ${i + 1}/${WizardSteps.all.size} · ${step.label}", fontWeight = if (i == s.index) FontWeight.Bold else FontWeight.Normal) },
                    onClick = { open = false; onSelect(step.id) },
                )
            }
        }
    }
}

/** Boutons Précédent / Suivant fixes en bas (libellés = nom de l'étape voisine, comme le web). */
@Composable
private fun WizardNav(s: WizardState, onPrevious: () -> Unit, onNext: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background, tonalElevation = 2.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val prev = s.previous
            val next = s.next
            if (prev != null) {
                OutlinedButton(onClick = onPrevious, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Text("← " + prev.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else Box(Modifier.weight(1f))
            if (next != null) {
                Button(onClick = onNext, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Text(next.label + " →", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else Box(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Review3dButton(onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("🧊 Revoir le rendu 3D et les zones") }
}

@Composable
private fun ComingSoonStep(label: String) {
    Notice("Cette étape n’est pas encore disponible.\n« $label » arrive dans une prochaine version de l’application.")
}

/** Ouvre l'éditeur du web (moteur de `jardin/`) pour les fonctions que l'éditeur natif n'a pas encore (voir SPECS.md, « Éditeur web embarqué »). */
@Composable
private fun AdvancedEditorButton(stepId: String, onClick: () -> Unit) {
    val what = when (stepId) {
        "boundary" -> "obstacles, ouvertures, tableau des côtés"
        "sun" -> "pinceau libre de la carte du soleil"
        "items" -> "aménagements, existant, ouvertures"
        "zones" -> "motifs de matériaux, suggestions d’ambiance pour nommer une zone"
        else -> "brouillon des massifs, ambiances, graine"
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedButton(onClick = onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("🧰 Éditeur avancé") }
        Text("Éditeur complet du web, dans l’app : $what.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

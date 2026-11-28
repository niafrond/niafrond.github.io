package fr.jardin.app.gl

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import fr.jardin.app.photos.PhotoRepo
import fr.jardin.core.Catalog
import fr.jardin.core.Garden
import fr.jardin.core.gl.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.roundToInt

private fun colorOf(hex: String?): Color = try { val c = hexRgb(hex ?: "#5a9a45"); Color(c[0], c[1], c[2]) } catch (_: Exception) { Color(0xFF5A9A45) }

/**
 * Vue 3D temps réel du jardin (OpenGL ES 3.0) : caméra orbitale, curseur de saison et d'heure, noms des plantes projetés
 * (regroupés, désencombrés, masqués si occultés), toucher une plante = fiche détail + mise en surbrillance de l'essence.
 */
@Composable
fun Garden3DScreen(garden: Garden, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val camera = remember { OrbitCamera() }
    var scene by remember(garden.id) { mutableStateOf<SceneDescription?>(null) }
    var doy by remember { mutableStateOf(LocalDate.now().dayOfYear.coerceIn(1, 365).toFloat()) }
    var hour by remember { mutableStateOf(14f) }
    var age by remember { mutableStateOf(1f) }
    var tick by remember { mutableStateOf(0) }
    var showNames by remember { mutableStateOf(true) }
    var showLatin by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<String?>(null) }
    var viewW by remember { mutableStateOf(1f) }; var viewH by remember { mutableStateOf(1f) } // en dp
    var gesture by remember { mutableStateOf(false) }
    var panelOpen by remember { mutableStateOf(true) }
    val previous = remember { HashMap<String, Int>() }
    val measurer = rememberTextMeasurer()

    // construction de la scène (lourde) hors du fil principal ; refaite si la pousse change
    LaunchedEffect(garden, age) {
        val s = withContext(Dispatchers.Default) { buildSceneDescription(garden, SceneOptions(age = age.toDouble(), doy = doy.toDouble(), hour = hour.toDouble())) }
        camera.frame(s.bounds.cx, s.bounds.cz, s.bounds.radius)
        scene = s; tick++
    }
    val month = LocalDate.ofYearDay(2025, doy.toInt().coerceIn(1, 365)).monthValue
    val groups = remember(scene, age, month) { scene?.let { applyGrowth(it.labels, age.toDouble(), month) } ?: emptyList() }
    val sel = groups.firstOrNull { it.key == selected }
    val highlight = remember(sel, groups) { sel?.let { renderIdsOfEssence(groups, it.essence) } }
    val season = remember(scene, doy, hour) { scene?.let { seasonView(it, garden, doy.toDouble(), hour.toDouble()) } }

    val glView = remember {
        GardenGLView(ctx, camera) { }.also { v ->
            v.onCameraChanged = { }
        }
    }
    DisposableEffect(glView) { glView.onResume(); onDispose { glView.onPause() } }
    glView.onCameraChanged = { tick++ }
    glView.onGesture = { gesture = it }
    LaunchedEffect(scene) { scene?.let { s -> val all = s.ground + s.zones + s.structures; val p = GlScenePayload(s, bakeStatic(all, false), bakeStatic(all, true)); glView.gardenRenderer.payload = p; glView.requestRender() } }
    LaunchedEffect(season) { glView.gardenRenderer.season = season; glView.requestRender() }
    LaunchedEffect(highlight) { glView.gardenRenderer.highlight = highlight; glView.requestRender() }
    LaunchedEffect(Unit) { glView.gardenRenderer.shadowSize = 2048 }
    glView.onTap = { x, y ->
        val w = glView.width.toDouble(); val h = glView.height.toDouble()
        val (o, d) = camera.ray(x.toDouble(), y.toDouble(), w, h)
        selected = pickGroup(groups, o, d)?.key
    }

    val topBarH = 56f; val bottomH = if (panelOpen) 190f else 48f
    // noms projetés : regroupés (buildLabelGroups), désencombrés, masqués si occultés
    val placements = remember(tick, groups, showNames, showLatin, viewW, viewH, selected, panelOpen, gesture) {
        if (!showNames || scene == null || gesture) emptyList() else {
            val occ = occludedKeys(groups, camera.eye, selected)
            val vis = groups.filter { it.key !in occ }
            val proj = vis.associate { it.key to camera.project(it.anchor, viewW.toDouble(), viewH.toDouble()) }
            val safe = listOf(Rect(0.0, 0.0, viewW.toDouble(), topBarH.toDouble()), Rect(0.0, viewH - bottomH - (if (sel != null) 170 else 0).toDouble(), viewW.toDouble(), bottomH + (if (sel != null) 170 else 0).toDouble()))
            val dist = scene?.let { camera.distance / it.bounds.radius }
            val out = declutter(vis, proj, DeclutterOptions(
                viewportW = viewW.toDouble(), viewportH = viewH.toDouble(), mobile = true, safe = safe, latin = showLatin, distance = dist, previous = previous.toMap(),
                measure = { t, size, italic -> with(density) { measurer.measure(t, TextStyle(fontSize = size.sp, fontWeight = if (italic) FontWeight.Normal else FontWeight.SemiBold, fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal)).size.width.toDp().value.toDouble() } },
            ))
            previous.clear(); out.forEach { previous[it.key] = it.slot }
            // le groupe sélectionné reste lisible même s'il a été écarté
            out
        }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF9CC4E8)).onSizeChanged { with(density) { viewW = it.width.toDp().value; viewH = it.height.toDp().value } }) {
        AndroidView(factory = { glView }, modifier = Modifier.fillMaxSize())

        // calque des noms (transparent aux gestes)
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize()) {
                for (p in placements) {
                    val r = p.rect; val ax = p.ax.dp.toPx(); val ay = p.ay.dp.toPx()
                    val fromY = if (p.slot < 2) (r.y + r.h).dp.toPx() else r.y.dp.toPx()
                    drawLine(Color(0xAA333333), Offset(ax, ay), Offset((r.x + r.w / 2).dp.toPx().coerceIn(r.x.dp.toPx(), (r.x + r.w).dp.toPx()), fromY), 1.5f)
                    drawCircle(Color.White, 3.5.dp.toPx(), Offset(ax, ay)); drawCircle(Color(0xFF2E6B3A), 2.2.dp.toPx(), Offset(ax, ay))
                }
            }
            for (p in placements) {
                val g = p.group
                val on = g.essence == sel?.essence
                Surface(
                    shape = RoundedCornerShape(14.dp), tonalElevation = 3.dp, shadowElevation = 2.dp,
                    color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    modifier = Modifier.offset { IntOffset(p.rect.x.dp.roundToPx(), p.rect.y.dp.roundToPx()) }.width(p.rect.w.dp).height(p.rect.h.dp),
                    onClick = { selected = g.key },
                ) {
                    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(colorOf(g.colors.flower ?: g.colors.foliage)))
                        Spacer(Modifier.width(6.dp))
                        Column(verticalArrangement = Arrangement.Center) {
                            Text(g.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (p.latin) Text(g.latin, fontSize = 10.5.sp, fontStyle = FontStyle.Italic, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        // barre du haut
        Surface(Modifier.fillMaxWidth().height(topBarH.dp).align(Alignment.TopCenter), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)) {
            Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { if (selected != null) selected = null else onClose() }) { Text(if (selected != null) "Retirer la sélection" else "✕ Fermer") }
                Spacer(Modifier.weight(1f))
                Text(seasonLabel(LocalDate.ofYearDay(2025, doy.toInt().coerceIn(1, 365)), scene?.lat ?: 46.5) + " · ${hour.toInt()} h", style = MaterialTheme.typography.titleSmall)
            }
        }
        if (scene == null) CircularProgressIndicator(Modifier.align(Alignment.Center))

        // fiche détail
        if (sel != null) FicheCard(sel, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomH.dp + 6.dp, start = 8.dp, end = 8.dp)) { selected = null }

        // panneau du bas : saison, heure, pousse, noms
        Surface(Modifier.fillMaxWidth().align(Alignment.BottomCenter), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), tonalElevation = 3.dp) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Affichage", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = { panelOpen = !panelOpen }) { Text(if (panelOpen) "Replier" else "Déplier") }
                }
                if (panelOpen) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        for ((nom, d) in SEASON_DOY) AssistChip(onClick = { doy = d.toFloat() }, label = { Text(nom.replaceFirstChar { it.uppercase() }, fontSize = 12.sp) }, modifier = Modifier.padding(end = 6.dp))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) { Text("Saison", Modifier.width(60.dp), fontSize = 13.sp); Slider(doy, { doy = it }, valueRange = 1f..365f, modifier = Modifier.weight(1f)) }
                    Row(verticalAlignment = Alignment.CenterVertically) { Text("Heure", Modifier.width(60.dp), fontSize = 13.sp); Slider(hour, { hour = it }, valueRange = 5f..21f, modifier = Modifier.weight(1f)) }
                    Row(verticalAlignment = Alignment.CenterVertically) { Text("Pousse", Modifier.width(60.dp), fontSize = 13.sp); Slider(age, { age = it }, valueRange = 0f..1f, modifier = Modifier.weight(1f)) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(showNames, { showNames = it }); Text("Noms des plantes", fontSize = 13.sp)
                        Spacer(Modifier.width(10.dp))
                        Checkbox(showLatin, { showLatin = it }); Text("+ noms latins", fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun FicheCard(g: LabelGroup, modifier: Modifier, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var photo by remember(g.photo.id) { mutableStateOf<ImageBitmap?>(null) }
    var credit by remember(g.photo.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(g.photo.id) {
        val plant = g.plantId?.let { Catalog.getPlant(it) } ?: return@LaunchedEffect
        val p = PhotoRepo.get(ctx).photo(plant) ?: return@LaunchedEffect
        photo = PhotoRepo.get(ctx).image(p.medium); credit = p.credit
    }
    Card(modifier.fillMaxWidth().heightIn(max = 300.dp)) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            val img = photo
            if (img != null) {
                Box { Image(img, g.name, Modifier.fillMaxWidth().height(130.dp), contentScale = ContentScale.Crop)
                    credit?.let { Text(it, fontSize = 10.sp, color = Color.White, modifier = Modifier.align(Alignment.BottomEnd).background(Color(0x88000000)).padding(horizontal = 6.dp, vertical = 2.dp)) } }
            } else Box(Modifier.fillMaxWidth().height(130.dp).background(Brush2(g)))
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(g.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (g.latin.isNotEmpty()) Text(g.latin, fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = onClose) { Text("✕") }
                }
                for (r in ficheRows(g)) Row(Modifier.padding(top = 3.dp)) { Text(r.label, Modifier.width(90.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp); Text(r.value, fontSize = 13.sp) }
            }
        }
    }
}

/** Dégradé feuillage -> fleur quand la photo est absente. */
@Composable
private fun Brush2(g: LabelGroup) = androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(colorOf(g.colors.foliage), colorOf(g.colors.flower ?: g.colors.foliage)))

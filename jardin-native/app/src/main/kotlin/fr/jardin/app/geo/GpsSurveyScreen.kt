package fr.jardin.app.geo

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import fr.jardin.core.*
import fr.jardin.core.geo.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.serialization.json.Json
import java.io.File

/** Brouillon du relevé conservé sur disque à chaque point (reprise après interruption). */
class SurveyDraftStore(ctx: Context, gardenId: String) {
    private val f = File(ctx.applicationContext.filesDir, "gps-draft-${gardenId.replace(Regex("[^A-Za-z0-9_-]"), "_")}.json")
    fun load(): List<SurveyPoint> = try { if (f.isFile) Json.decodeFromString(SurveyDraft.serializer(), f.readText()).points else emptyList() } catch (_: Exception) { emptyList() }
    fun save(p: List<SurveyPoint>) { try { f.writeText(Json.encodeToString(SurveyDraft.serializer(), SurveyDraft(p))) } catch (_: Exception) { } }
    fun clear() { f.delete() }
}

/**
 * Relevé GPS guidé du contour, plein écran : marcher le long de la limite et poser un point à chaque angle.
 * Utilisable par l'étape Terrain : `GpsSurveyScreen(gardenId, onResult = { contour -> garden = GpsSurvey.applyToGarden(garden, contour) }, onCancel = …)`.
 * « Saisir les côtés à la main » : `onManual`.
 */
@Composable
fun GpsSurveyScreen(gardenId: String, onResult: (SurveyContour) -> Unit, onCancel: () -> Unit, onManual: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val draftStore = remember(gardenId) { SurveyDraftStore(ctx, gardenId) }
    var points by remember { mutableStateOf(draftStore.load()) }
    var current by remember { mutableStateOf<GpsReading?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var capture by remember { mutableStateOf<Float?>(null) } // progression de la fenêtre de capture
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) }
    var denied by remember { mutableStateOf(false) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; denied = !it }
    val window = remember { ArrayList<GpsSample>() }
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    BackHandler { onCancel() }
    LaunchedEffect(Unit) { if (!granted) perm.launch(Manifest.permission.ACCESS_FINE_LOCATION) }
    LaunchedEffect(granted) {
        if (!granted) return@LaunchedEffect
        Sensors.gps(ctx).catch { error = Geo.geoErrorMessage(it.message ?: "unavailable") }.collect { r ->
            current = r; error = null
            if (capture != null) window.add(GpsSample(r.lat, r.lon, r.accuracy))
        }
    }
    // « live » : un échantillon trop vieux n'est plus en direct
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    val live = current?.takeIf { now - it.timeMillis < GpsSurvey.STALE_MS }
    val quality = GpsSurvey.qualityOf(live?.accuracy)
    val cur = live?.let { SurveyPoint(it.lat, it.lon, it.accuracy) }

    LaunchedEffect(capture != null) {
        if (capture == null) return@LaunchedEffect
        val steps = 25
        for (i in 1..steps) { delay(GpsSurvey.CAPTURE_MS / steps); capture = i / steps.toFloat() }
        val p = GpsSurvey.combineFixes(window.toList()); window.clear(); capture = null
        when {
            p == null -> error = "Aucun signal GPS pendant la capture : réessayez."
            !GpsSurvey.farEnough(points, p) -> error = "Ce point est trop proche du précédent (moins de ${GpsSurvey.MIN_SEGMENT.toInt()} m)."
            else -> { points = points + p; draftStore.save(points); error = null }
        }
    }

    val preview = remember(points) { GpsSurvey.buildContour(points, close = false) }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("📍 Relevé GPS du contour", style = MaterialTheme.typography.titleLarge)
            Text("Placez-vous à un angle de votre terrain, attendez un signal correct, puis posez le point. Faites le tour dans l'ordre.", style = MaterialTheme.typography.bodySmall)
            if (!granted) {
                Text(if (denied) Geo.geoErrorMessage("denied") else "Autorisation de position requise.")
                Button(onClick = { perm.launch(Manifest.permission.ACCESS_FINE_LOCATION) }) { Text("Autoriser la position") }
            } else {
                val q = when (quality) { Quality.GOOD -> Color(0xFF2E7D32); Quality.MEDIUM -> Color(0xFFEF6C00); else -> Color(0xFFC62828) }
                Text("Signal : ${quality.label}" + (live?.let { " (± ${"%.1f".format(it.accuracy).replace('.', ',')} m)" } ?: ""), color = q, style = MaterialTheme.typography.titleMedium)
                if (quality == Quality.WEAK) Text("Au-delà de ~6 m de précision, le GPS d'un téléphone est peu fiable (sous couvert, près d'un mur haut). Vous pourrez corriger les côtés ensuite.", style = MaterialTheme.typography.bodySmall)
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Canvas(Modifier.weight(1f).fillMaxWidth()) {
                val pts = preview?.points.orEmpty() + (cur?.let { c -> if (points.isNotEmpty()) gpsToLocal(points.map { LatLon(it.lat, it.lon) } + LatLon(c.lat, c.lon)).points.last() else Point(0.0, 0.0) }?.let { listOf(it) } ?: emptyList())
                if (pts.isEmpty()) return@Canvas
                val b = bounds(pts); val w = maxOf(b.width, 5.0); val h = maxOf(b.height, 5.0)
                val s = minOf(size.width / w, size.height / h) * 0.85f
                val ox = (size.width - w * s) / 2; val oy = (size.height - h * s) / 2
                fun o(p: Point) = Offset((ox + (p.x - b.minX) * s).toFloat(), (oy + (p.y - b.minY) * s).toFloat())
                val line = preview?.points.orEmpty()
                if (line.size >= 2) drawPath(Path().apply { moveTo(o(line[0]).x, o(line[0]).y); line.drop(1).forEach { lineTo(o(it).x, o(it).y) } }, Color(0xFF2F6B3A), style = Stroke(3f))
                line.forEach { drawCircle(Color(0xFF2F6B3A), 9f, o(it)) }
                if (pts.size > line.size) drawCircle(Color(0xFF1565C0), 12f, o(pts.last()), style = Stroke(4f))
            }
            preview?.let { Text("${points.size} point(s) · périmètre ≈ ${"%.1f".format(it.perimeterM).replace('.', ',')} m" + if (points.size >= 3) " · surface ≈ ${"%.0f".format(it.areaM2)} m²" else "") }
            capture?.let { LinearProgressIndicator(progress = { it }, Modifier.fillMaxWidth()); Text("Ne bougez pas : mesure en cours…", style = MaterialTheme.typography.bodySmall) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(enabled = granted && live != null && capture == null, onClick = { window.clear(); window.add(GpsSample(live!!.lat, live.lon, live.accuracy)); capture = 0f }) { Text("Poser un point ici") }
                OutlinedButton(enabled = points.isNotEmpty() && capture == null, onClick = { points = points.dropLast(1); draftStore.save(points) }) { Text("Annuler le dernier") }
            }
            val closable = GpsSurvey.canClose(points, cur)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = points.size >= 3, onClick = {
                    GpsSurvey.buildContour(points, close = true, distribute = closable)?.let { draftStore.clear(); onResult(it) }
                }) { Text(if (closable) "Fermer le tour et terminer" else "Terminer (fermer la forme)") }
                TextButton(onClick = { onCancel() }) { Text("Quitter") }
            }
            onManual?.let { TextButton(onClick = { onManual() }) { Text("Saisir les côtés à la main") } }
        }
    }
}

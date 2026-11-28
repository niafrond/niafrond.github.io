package fr.jardin.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import fr.jardin.core.render.*

/** Contrôleur de cadrage (pan / zoom) d'une scène. */
class SceneCamera {
    var zoom by mutableFloatStateOf(1f)
    var pan by mutableStateOf(Offset.Zero)
    fun reset() { zoom = 1f; pan = Offset.Zero }
    fun zoomBy(k: Float) { zoom = (zoom * k).coerceIn(0.5f, 12f) }
}

private val colorCache = HashMap<String, Color>()
private fun col(hex: String?, alpha: Double = 1.0): Color {
    if (hex == null) return Color.Transparent
    val c = colorCache.getOrPut(hex) {
        val h = hex.removePrefix("#")
        val v = if (h.length == 3) h.map { "$it$it" }.joinToString("") else h
        runCatching { Color(android.graphics.Color.parseColor("#$v")) }.getOrDefault(Color.Gray)
    }
    return if (alpha >= 1.0) c else c.copy(alpha = (c.alpha * alpha).toFloat().coerceIn(0f, 1f))
}

private fun dashOf(d: List<Double>, k: Float) = if (d.isEmpty()) null else PathEffect.dashPathEffect(FloatArray(d.size) { (d[it] * k).toFloat().coerceAtLeast(0.5f) })

/** Dessine les primitives du noyau ; `k` = pixels écran par unité de scène. */
fun DrawScope.drawScene(scene: Scene, k: Float) {
    val nc = drawContext.canvas.nativeCanvas
    val tp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    for (p in scene.prims) when (p) {
        is PPoly -> {
            if (p.pts.size < 2) continue
            val path = Path()
            p.pts.forEachIndexed { i, q -> if (i == 0) path.moveTo(q.x.toFloat() * k, q.y.toFloat() * k) else path.lineTo(q.x.toFloat() * k, q.y.toFloat() * k) }
            if (p.closed) path.close()
            if (p.closed && p.fill != null) drawPath(path, col(p.fill, p.fillOpacity), style = Fill)
            if (p.stroke != null) drawPath(
                path, col(p.stroke, p.strokeOpacity),
                style = Stroke(
                    (p.strokeWidth * k).toFloat().coerceAtLeast(0.5f),
                    cap = if (p.round) StrokeCap.Round else StrokeCap.Butt, join = if (p.round) StrokeJoin.Round else StrokeJoin.Miter,
                    pathEffect = dashOf(p.dash, k),
                ),
            )
        }
        is PCircle -> {
            val c = Offset(p.cx.toFloat() * k, p.cy.toFloat() * k); val r = (p.r * k).toFloat()
            if (p.fill != null) drawCircle(col(p.fill, p.fillOpacity), r, c)
            if (p.stroke != null) drawCircle(col(p.stroke, p.strokeOpacity), r, c, style = Stroke((p.strokeWidth * k).toFloat().coerceAtLeast(0.5f), pathEffect = dashOf(p.dash, k)))
        }
        is PEllipse -> {
            val c = Offset(p.cx.toFloat() * k, p.cy.toFloat() * k)
            rotate(p.rotDeg.toFloat(), c) {
                val tl = Offset(c.x - (p.rx * k).toFloat(), c.y - (p.ry * k).toFloat()); val sz = Size((2 * p.rx * k).toFloat(), (2 * p.ry * k).toFloat())
                if (p.fill != null) drawOval(col(p.fill, p.fillOpacity), tl, sz)
                if (p.stroke != null) drawOval(col(p.stroke), tl, sz, style = Stroke((p.strokeWidth * k).toFloat().coerceAtLeast(0.5f)))
            }
        }
        is PText -> {
            tp.reset(); tp.isAntiAlias = true
            tp.textSize = (p.size * k).toFloat().coerceAtLeast(1f)
            tp.typeface = if (p.bold) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
            tp.textAlign = when (p.anchor) { "middle" -> android.graphics.Paint.Align.CENTER; "end" -> android.graphics.Paint.Align.RIGHT; else -> android.graphics.Paint.Align.LEFT }
            val x = p.x.toFloat() * k; val y = p.y.toFloat() * k
            nc.save()
            if (p.rotDeg != 0.0) nc.rotate(p.rotDeg.toFloat(), x, y)
            if (p.halo != null) {
                tp.style = android.graphics.Paint.Style.STROKE; tp.strokeWidth = (p.haloWidth * k).toFloat(); tp.strokeJoin = android.graphics.Paint.Join.ROUND
                tp.color = col(p.halo).toArgbCompat(); tp.alpha = (255 * p.opacity).toInt()
                nc.drawText(p.text, x, y, tp)
            }
            tp.style = android.graphics.Paint.Style.FILL
            tp.color = col(p.fill).toArgbCompat(); tp.alpha = (255 * p.opacity).toInt()
            nc.drawText(p.text, x, y, tp)
            nc.restore()
        }
    }
}

private fun Color.toArgbCompat(): Int = android.graphics.Color.argb((alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt())

/** Affiche une scène avec pan (un doigt) et zoom (pincer). La scène est cadrée à l'écran (zoom 1). */
@Composable
fun SceneView(scene: Scene?, camera: SceneCamera, modifier: Modifier = Modifier) {
    Box(
        modifier.background(Color(0xFFF1F4EA)).pointerInput(Unit) {
            detectTransformGestures { centroid, pan, zoom, _ ->
                val old = camera.zoom
                val nz = (old * zoom).coerceIn(0.5f, 12f)
                // zoom autour du point pincé
                camera.pan = (camera.pan - centroid) * (nz / old) + centroid + pan
                camera.zoom = nz
            }
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val sc = scene ?: return@Canvas
            val fit = minOf(size.width / sc.width.toFloat(), size.height / sc.height.toFloat())
            val ox = (size.width - sc.width.toFloat() * fit) / 2f; val oy = (size.height - sc.height.toFloat() * fit) / 2f
            withTransform({
                translate(camera.pan.x, camera.pan.y)
                scale(camera.zoom, camera.zoom, Offset.Zero)
                translate(ox, oy)
            }) {
                drawRect(col(sc.background), size = Size(sc.width.toFloat() * fit, sc.height.toFloat() * fit))
                drawScene(sc, fit)
            }
        }
    }
}

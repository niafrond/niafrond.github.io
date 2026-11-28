package fr.jardin.app.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import fr.jardin.core.pdf.*
import java.io.File

/**
 * Écrit une `PdfDocSpec` avec `android.graphics.pdf.PdfDocument` (texte réel sélectionnable, vecteurs, images).
 * Limites de PdfDocument : pas de calques PDF (OCG), de liens ni de signets : toutes les couches sont dessinées
 * (les pages « niveaux » cumulatives sont la solution portable) ; le sommaire indique les numéros de page.
 */
object AndroidPdfWriter {
    private val fonts = mapOf(
        PdfFont.REGULAR to Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL),
        PdfFont.BOLD to Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD),
        PdfFont.ITALIC to Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC),
    )

    private fun color(hex: String?, opacity: Double = 1.0): Int {
        val h = (hex ?: "#000000").removePrefix("#")
        val full = if (h.length == 3) h.map { "$it$it" }.joinToString("") else h
        val rgb = full.takeIf { it.length == 6 }?.toLongOrNull(16)?.toInt() ?: 0
        val a = (opacity.coerceIn(0.0, 1.0) * 255).toInt()
        return (a shl 24) or (rgb and 0xffffff)
    }

    fun write(spec: PdfDocSpec, out: File, shouldCancel: () -> Boolean = { false }, onPage: (Int, Int) -> Unit = { _, _ -> }) {
        val pdf = PdfDocument()
        val bitmaps = HashMap<String, Bitmap?>()
        try {
            spec.pages.forEachIndexed { i, p ->
                if (shouldCancel()) throw PdfCancelled()
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(Math.round(p.w).toInt(), Math.round(p.h).toInt(), i + 1).create())
                drawPage(page.canvas, p, spec, bitmaps)
                pdf.finishPage(page)
                onPage(i + 1, spec.pages.size)
            }
            out.parentFile?.mkdirs()
            val tmp = File(out.parentFile, out.name + ".part")
            tmp.outputStream().use { pdf.writeTo(it) }
            if (!tmp.renameTo(out)) { tmp.copyTo(out, overwrite = true); tmp.delete() }
        } finally { pdf.close(); bitmaps.values.forEach { it?.recycle() } }
    }

    private fun drawPage(c: Canvas, p: PdfPage, spec: PdfDocSpec, bitmaps: MutableMap<String, Bitmap?>) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
        val text = Paint(Paint.ANTI_ALIAS_FLAG)
        for (op in p.ops) when (op) {
            is RectOp -> {
                val r = RectF(op.x.toFloat(), op.y.toFloat(), (op.x + op.w).toFloat(), (op.y + op.h).toFloat())
                if (op.fill != null) { fill.color = color(op.fill, op.opacity); if (op.radius > 0) c.drawRoundRect(r, op.radius.toFloat(), op.radius.toFloat(), fill) else c.drawRect(r, fill) }
                if (op.stroke != null) { stroke.color = color(op.stroke, op.opacity); stroke.strokeWidth = op.lineWidth.toFloat(); stroke.pathEffect = null; if (op.radius > 0) c.drawRoundRect(r, op.radius.toFloat(), op.radius.toFloat(), stroke) else c.drawRect(r, stroke) }
            }
            is CircleOp -> {
                if (op.fill != null) { fill.color = color(op.fill, op.opacity); c.drawCircle(op.cx.toFloat(), op.cy.toFloat(), op.r.toFloat(), fill) }
                if (op.stroke != null) { stroke.color = color(op.stroke, op.opacity); stroke.strokeWidth = op.lineWidth.toFloat(); stroke.pathEffect = null; c.drawCircle(op.cx.toFloat(), op.cy.toFloat(), op.r.toFloat(), stroke) }
            }
            is LineOp -> { stroke.color = color(op.color, op.opacity); stroke.strokeWidth = op.width.toFloat(); stroke.pathEffect = op.dash?.let { d -> DashPathEffect(d.map { it.toFloat() }.toFloatArray().let { if (it.size % 2 == 1) it + it else it }, 0f) }; c.drawLine(op.x1.toFloat(), op.y1.toFloat(), op.x2.toFloat(), op.y2.toFloat(), stroke) }
            is PathOp -> {
                if (op.points.size < 2) continue
                val path = Path(); path.moveTo(op.points[0].x.toFloat(), op.points[0].y.toFloat())
                for (k in 1 until op.points.size) path.lineTo(op.points[k].x.toFloat(), op.points[k].y.toFloat())
                if (op.close) path.close()
                if (op.fill != null) { fill.color = color(op.fill, op.opacity); c.drawPath(path, fill) }
                if (op.stroke != null) { stroke.color = color(op.stroke, op.opacity); stroke.strokeWidth = op.lineWidth.toFloat(); stroke.pathEffect = op.dash?.let { d -> DashPathEffect(d.map { it.toFloat() }.toFloatArray().let { if (it.size % 2 == 1) it + it else it }, 0f) }; c.drawPath(path, stroke) }
            }
            is TextOp -> {
                val s = PdfText.safe(op.text); if (s.isEmpty()) continue
                text.typeface = fonts.getValue(op.font); text.textSize = op.size.toFloat(); text.color = color(op.color, op.opacity); text.textScaleX = 1f
                // met le texte à la largeur Helvetica pour que la mise en page calculée dans le noyau reste exacte
                val want = PdfText.width(s, op.size, op.font).toFloat(); val have = text.measureText(s)
                if (have > 0 && want > 0) text.textScaleX = (want / have).coerceIn(0.7f, 1.3f)
                val w = text.measureText(s)
                val x = when (op.align) { PdfAlign.CENTER -> op.x.toFloat() - w / 2; PdfAlign.RIGHT -> op.x.toFloat() - w; else -> op.x.toFloat() }
                c.drawText(s, x, op.y.toFloat(), text)
            }
            is ImageOp -> {
                val bmp = bitmaps.getOrPut(op.imageId) { spec.images[op.imageId]?.let { BitmapFactory.decodeByteArray(it.bytes, 0, it.bytes.size) } }
                if (bmp != null) c.drawBitmap(bmp, null, RectF(op.x.toFloat(), op.y.toFloat(), (op.x + op.w).toFloat(), (op.y + op.h).toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
            }
            is LinkOp -> Unit
        }
    }
}

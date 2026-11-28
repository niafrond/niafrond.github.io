package fr.jardin.core.pdf

// Mise en page des pages de texte (port de `pdf-layout.js`) : flux vertical, titres, paragraphes, listes à cases, tableaux.

object PdfColors {
    const val INK = "#1b1b1b"; const val MUTED = "#5b665b"; const val LINE = "#c5cec1"; const val HEAD = "#e4ece1"; const val ZEBRA = "#f5f8f3"
    const val ACCENT = "#2f6b3a"; const val DARK = "#1f3d27"; const val WARN = "#8a4b00"
}

fun PdfPage.badge(text: String, cx: Double, cy: Double, kind: String = "sp"): Double {
    val w = maxOf(15.0, 7 + text.length * 5.6)
    rect(cx - w / 2, cy - 6.5, w, 13.0, fill = if (kind == "el") "#111111" else "#ffffff", stroke = "#111111", lineWidth = 0.8, radius = 6.5)
    text(text, cx, cy + 3, 8.0, PdfFont.BOLD, if (kind == "el") "#ffffff" else "#111111", PdfAlign.CENTER)
    return w
}
fun PdfPage.checkbox(x: Double, y: Double, s: Double = 8.0) = rect(x, y, s, s, stroke = "#222222", lineWidth = 0.8)
fun PdfPage.swatch(cx: Double, cy: Double, r: Double, fo: String?, fl: String?) {
    circle(cx, cy, r, fill = fo ?: "#6aa04a", stroke = "#33442d", lineWidth = 0.5)
    if (fl != null) { circle(cx + r * 0.38, cy - r * 0.34, r * 0.5, fill = fl, stroke = "#33442d", lineWidth = 0.4); circle(cx - r * 0.4, cy + r * 0.38, r * 0.3, fill = fl, stroke = "#33442d", lineWidth = 0.35) }
}

/** Cellule de tableau. */
sealed interface Cell {
    data class T(val text: String, val bold: Boolean? = null, val italic: Boolean = false, val color: String? = null, val align: PdfAlign = PdfAlign.LEFT) : Cell
    data class Name(val name: String, val sub: String = "") : Cell
    data class Chip(val chip: String, val text: String) : Cell
    data class Cal(val months: List<Int>, val color: String, val ref: Int? = null) : Cell
    data class Thumb(val imageId: String?, val fo: String?, val fl: String?) : Cell
    data class Badge(val text: String, val kind: String = "sp") : Cell
    object Check : Cell
}
fun t(s: String, align: PdfAlign = PdfAlign.LEFT, bold: Boolean? = null) = Cell.T(s, bold = bold, align = align)
fun tr(s: String) = Cell.T(s, align = PdfAlign.RIGHT)

sealed interface Row {
    data class Cells(val cells: List<Cell>) : Row
    data class Group(val title: String) : Row
    data class Total(val cells: List<Cell>) : Row
}
fun row(vararg c: Any) = Row.Cells(c.map(::toCell))
fun totalRow(vararg c: Any) = Row.Total(c.map(::toCell))
private fun toCell(a: Any): Cell = when (a) { is Cell -> a; else -> Cell.T(a.toString()) }

/** Colonne : `w` = largeur fixe ou null (flexible). */
data class Col(val label: String, val w: Double? = null, val align: PdfAlign = PdfAlign.LEFT, val sub: List<String>? = null)

class Flow(val doc: PdfDocSpec, val size: PdfSize = PdfSize.A4, var headerLeft: String = "", var headerRight: String = "") {
    val ml = 40.0; val mr = 40.0; val mt = 60.0; val mb = 52.0
    lateinit var page: PdfPage
    var y = 0.0
    private var started = false
    val width get() = size.w - ml - mr
    val bottom get() = size.h - mb
    val x0 get() = ml
    private val LH = 1.32

    fun newPage(right: String? = null): PdfPage {
        if (right != null) headerRight = right
        page = doc.addPage(size); started = true
        page.text(headerLeft, ml, 30.0, 8.0, color = PdfColors.MUTED)
        page.text(headerRight, size.w - mr, 30.0, 8.0, color = PdfColors.MUTED, align = PdfAlign.RIGHT)
        page.line(ml, 37.0, size.w - mr, 37.0, PdfColors.LINE, 0.6)
        y = mt
        return page
    }
    fun ensure(h: Double) { if (!started || y + h > bottom) newPage() }
    fun spacer(n: Double = 6.0) { y += n }
    private fun line(s: String, x: Double, size: Double, font: PdfFont, color: String, align: PdfAlign = PdfAlign.LEFT, w: Double = width) {
        val ax = when (align) { PdfAlign.CENTER -> x + w / 2; PdfAlign.RIGHT -> x + w; else -> x }
        page.text(s, ax, y + size * 0.88, size, font, color, align)
    }

    fun h1(text: String) { ensure(46.0); line(text, x0, 17.0, PdfFont.BOLD, PdfColors.DARK); y += 22; page.line(x0, y, x0 + width, y, PdfColors.ACCENT, 1.2); y += 9 }
    fun h2(text: String, color: String = PdfColors.ACCENT) { ensure(84.0); line(text, x0, 11.5, PdfFont.BOLD, color); y += 17 }
    fun h3(text: String) { ensure(58.0); line(text, x0, 9.5, PdfFont.BOLD, PdfColors.INK); y += 14 }

    fun p(text: String, size: Double = 9.0, font: PdfFont = PdfFont.REGULAR, color: String = PdfColors.INK, indent: Double = 0.0, gap: Double = 4.0) {
        val lh = size * LH
        for (ln in PdfText.wrap(text, width - indent, size, font)) { ensure(lh); line(ln, x0 + indent, size, font, color); y += lh }
        y += gap
    }
    fun bullets(items: List<String>, size: Double = 9.0, indent: Double = 10.0, gap: Double = 2.0) {
        for (it in items) {
            val lines = PdfText.wrap(it, width - indent - 4, size); val lh = size * LH
            ensure(lh * minOf(lines.size, 2))
            line("•", x0 + 2, size, PdfFont.REGULAR, PdfColors.ACCENT)
            for (ln in lines) { ensure(lh); line(ln, x0 + indent + 4, size, PdfFont.REGULAR, PdfColors.INK); y += lh }
            y += gap
        }
    }
    fun check(text: String, size: Double = 9.0, indent: Double = 0.0, detail: String = "", bold: Boolean = false) {
        val font = if (bold) PdfFont.BOLD else PdfFont.REGULAR
        val lines = PdfText.wrap(text, width - indent - 16, size, font)
        val dl = if (detail.isNotEmpty()) PdfText.wrap(detail, width - indent - 16, size - 1) else emptyList()
        val lh = size * LH
        ensure(lh * (1 + minOf(1, dl.size)) + 2)
        page.checkbox(x0 + indent, y + 0.5, size - 1)
        for (ln in lines) { ensure(lh); line(ln, x0 + indent + 14, size, font, PdfColors.INK); y += lh }
        for (ln in dl) { ensure(lh); line(ln, x0 + indent + 14, size - 1, PdfFont.REGULAR, PdfColors.MUTED); y += (size - 1) * LH }
        y += 2.5
    }
    fun note(text: String, size: Double = 8.5, color: String = PdfColors.MUTED) {
        val lines = PdfText.wrap(text, width - 16, size, PdfFont.ITALIC)
        val h = lines.size * size * LH + 10
        ensure(h + 4)
        page.rect(x0, y, width, h, fill = "#f3f6f0", stroke = PdfColors.LINE, lineWidth = 0.5, radius = 3.0)
        var yy = y + 5
        for (ln in lines) { page.text(ln, x0 + 8, yy + size * 0.88, size, PdfFont.ITALIC, color); yy += size * LH }
        y += h + 6
    }

    fun table(cols: List<Col>, rows: List<Row>, size: Double = 8.0, padX: Double = 3.0, padY: Double = 3.0, minRowH: Double = 0.0, zebra: Boolean = true) {
        val flexN = cols.count { it.w == null }
        val fixed = cols.sumOf { it.w ?: 0.0 }
        val flexW = if (flexN > 0) (width - fixed) / flexN else 0.0
        val W = cols.map { it.w ?: flexW }
        val X = ArrayList<Double>(); var ax = x0; for (w in W) { X.add(ax); ax += w }
        val lh = size * LH
        fun fontOf(c: Cell.T) = if (c.bold == true) PdfFont.BOLD else if (c.italic) PdfFont.ITALIC else PdfFont.REGULAR

        fun measure(c: Cell, w: Double): Double {
            val inner = w - padX * 2
            return when (c) {
                is Cell.Cal -> 11.0
                is Cell.Thumb -> 24.0
                is Cell.Badge -> 13.0
                is Cell.Check -> 10.0
                is Cell.Name -> PdfText.wrap(c.name, inner, size, PdfFont.BOLD).size * lh + (if (c.sub.isNotEmpty()) PdfText.wrap(c.sub, inner, size - 1, PdfFont.ITALIC).size * (size - 1) * LH else 0.0)
                is Cell.Chip -> maxOf(9.0, PdfText.wrap(c.text, inner - 11, size).size * lh)
                is Cell.T -> PdfText.wrap(c.text, inner, size, fontOf(c)).size * lh
            }
        }
        fun drawCell(c: Cell, x: Double, yy0: Double, w: Double, h: Double) {
            val inner = w - padX * 2; val tx = x + padX; val pg = page
            when (c) {
                is Cell.Badge -> { val bw = PdfText.width(c.text, 8.0, PdfFont.BOLD) + 7; pg.badge(c.text, x + maxOf(bw / 2 + padX, w / 2), yy0 + h / 2, c.kind) }
                is Cell.Check -> pg.checkbox(x + w / 2 - 4, yy0 + (h - 8) / 2, 8.0)
                is Cell.Cal -> {
                    val cw = (inner - 11 * 0.8) / 12; val ch = 8.5; val cy = yy0 + (h - ch) / 2
                    for (m in 1..12) {
                        val on = m in c.months; val cx = tx + (m - 1) * (cw + 0.8)
                        if (on) pg.rect(cx, cy, cw, ch, fill = c.color, stroke = "#444444", lineWidth = 0.4) else pg.rect(cx, cy, cw, ch, fill = "#f3f3f0", stroke = "#d0d3cc", lineWidth = 0.3)
                        if (c.ref == m) pg.rect(cx - 0.4, cy - 1, cw + 0.8, ch + 2, stroke = "#111111", lineWidth = 0.9)
                    }
                }
                is Cell.Thumb -> { val s = 20.0; val sx = tx + (inner - s) / 2; val sy = yy0 + (h - s) / 2; if (c.imageId != null) pg.image(c.imageId, sx, sy, s, s) else pg.swatch(sx + s / 2, sy + s / 2, s / 2 - 1, c.fo, c.fl) }
                is Cell.Name -> {
                    var yy = yy0 + padY
                    for (ln in PdfText.wrap(c.name, inner, size, PdfFont.BOLD)) { pg.text(ln, tx, yy + size * 0.88, size, PdfFont.BOLD, PdfColors.INK); yy += lh }
                    if (c.sub.isNotEmpty()) for (ln in PdfText.wrap(c.sub, inner, size - 1, PdfFont.ITALIC)) { pg.text(ln, tx, yy + (size - 1) * 0.88, size - 1, PdfFont.ITALIC, PdfColors.MUTED); yy += (size - 1) * LH }
                }
                is Cell.Chip -> {
                    var yy = yy0 + padY
                    pg.rect(tx, yy + 0.5, 8.0, 8.0, fill = c.chip, stroke = "#444444", lineWidth = 0.4)
                    for (ln in PdfText.wrap(c.text, inner - 11, size)) { pg.text(ln, tx + 11, yy + size * 0.88, size, color = PdfColors.INK); yy += lh }
                }
                is Cell.T -> {
                    var yy = yy0 + padY
                    for (ln in PdfText.wrap(c.text, inner, size, fontOf(c))) {
                        val ax2 = when (c.align) { PdfAlign.RIGHT -> x + w - padX; PdfAlign.CENTER -> x + w / 2; else -> tx }
                        pg.text(ln, ax2, yy + size * 0.88, size, fontOf(c), c.color ?: PdfColors.INK, c.align); yy += lh
                    }
                }
            }
        }
        val hs = size - 0.5
        val headH = maxOf(cols.mapIndexed { i, c -> PdfText.wrap(c.label, W[i] - padX * 2, hs, PdfFont.BOLD).size * hs * LH }.maxOrNull() ?: 0.0, 10.0) + padY * 2 + (if (cols.any { it.sub != null }) 7 else 0)
        fun drawHeader() {
            page.rect(x0, y, width, headH, fill = PdfColors.HEAD, stroke = PdfColors.LINE, lineWidth = 0.5)
            cols.forEachIndexed { i, c ->
                var yy = y + padY
                for (ln in PdfText.wrap(c.label, W[i] - padX * 2, hs, PdfFont.BOLD)) {
                    val ax2 = when (c.align) { PdfAlign.RIGHT -> X[i] + W[i] - padX; PdfAlign.CENTER -> X[i] + W[i] / 2; else -> X[i] + padX }
                    page.text(ln, ax2, yy + hs * 0.88, hs, PdfFont.BOLD, PdfColors.DARK, c.align); yy += hs * LH
                }
                c.sub?.let { sub ->
                    val cw = (W[i] - padX * 2 - 11 * 0.8) / 12
                    for (m in 0 until 12) page.text(sub[m], X[i] + padX + m * (cw + 0.8) + cw / 2, y + headH - 3, 5.5, PdfFont.REGULAR, PdfColors.DARK, PdfAlign.CENTER)
                }
            }
            y += headH
        }
        ensure(headH + 28); drawHeader()
        var k = 0
        for (r in rows) {
            if (r is Row.Group) {
                val h = lh + padY * 2
                if (y + h + 22 > bottom) { newPage(); drawHeader() }
                page.rect(x0, y, width, h, fill = "#eef3ea", stroke = PdfColors.LINE, lineWidth = 0.4)
                page.text(r.title, x0 + padX + 1, y + padY + size * 0.88, size, PdfFont.BOLD, PdfColors.ACCENT)
                y += h; k = 0; continue
            }
            val total = r is Row.Total
            val cells = (if (r is Row.Cells) r.cells else (r as Row.Total).cells).map { c -> if (total && c is Cell.T && c.bold == null) c.copy(bold = true) else c }
            val h = maxOf(minRowH, cells.mapIndexed { i, c -> measure(c, W[i]) + padY * 2 }.maxOrNull() ?: 0.0)
            if (y + h > bottom) { newPage(); drawHeader() }
            if (zebra && k % 2 == 1 && !total) page.rect(x0, y, width, h, fill = PdfColors.ZEBRA)
            if (total) page.rect(x0, y, width, h, fill = "#eef3ea")
            cells.forEachIndexed { i, c -> if (i < W.size) drawCell(c, X[i], y, W[i], h) }
            page.line(x0, y + h, x0 + width, y + h, if (total) "#889488" else PdfColors.LINE, if (total) 0.8 else 0.4)
            y += h; k++
        }
        y += 8
    }
}

package fr.jardin.core.pdf

import java.text.Normalizer

// Texte du PDF : réduction à WinAnsi (accents français conservés, emojis retirés) et métriques Helvetica
// (port de `pdf-writer.js`) pour mesurer et couper les lignes sans dépendre d'Android.

enum class PdfFont { REGULAR, BOLD, ITALIC }

object PdfText {
    private val CP1252 = mapOf(
        0x20AC to 0x80, 0x201A to 0x82, 0x0192 to 0x83, 0x201E to 0x84, 0x2026 to 0x85, 0x2020 to 0x86, 0x2021 to 0x87, 0x02C6 to 0x88, 0x2030 to 0x89,
        0x0160 to 0x8A, 0x2039 to 0x8B, 0x0152 to 0x8C, 0x017D to 0x8E, 0x2018 to 0x91, 0x2019 to 0x92, 0x201C to 0x93, 0x201D to 0x94, 0x2022 to 0x95,
        0x2013 to 0x96, 0x2014 to 0x97, 0x02DC to 0x98, 0x2122 to 0x99, 0x0161 to 0x9A, 0x203A to 0x9B, 0x0153 to 0x9C, 0x017E to 0x9E, 0x0178 to 0x9F,
    )
    private val SUBST = mapOf(
        "→" to "->", "←" to "<-", "↑" to "^", "↓" to "v", "✔" to "v", "✓" to "v", "✗" to "x", "✘" to "x", "☐" to "", "☑" to "", "−" to "-", "≈" to "~", "≥" to ">=", "≤" to "<=",
        " " to " ", " " to " ", " " to " ", "​" to "", "‍" to "", "️" to "", "\t" to " ", "‑" to "-", "★" to "*", "☆" to "*", "▪" to "-", "■" to "-",
        "№" to "No", "ŷ" to "y", "Ŷ" to "Y",
    )

    /** Texte -> codes WinAnsi (0..255). */
    fun winAnsi(str: String?): List<Int> {
        val out = ArrayList<Int>()
        var i = 0
        val s = str ?: ""
        while (i < s.length) {
            val cp = s.codePointAt(i); val ch = String(Character.toChars(cp)); i += Character.charCount(cp)
            when {
                cp == 10 || cp == 13 -> out.add(32)
                cp in 0x20 until 0x7f -> out.add(cp)
                cp in 0xa0..0xff -> out.add(cp)
                CP1252.containsKey(cp) -> out.add(CP1252.getValue(cp))
                SUBST.containsKey(ch) -> SUBST.getValue(ch).forEach { out.add(it.code) }
                cp > 0xffff -> Unit
                else -> {
                    val base = Normalizer.normalize(ch, Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
                    if (base.isNotEmpty() && base != ch && base[0].code < 0x7f) out.add(base[0].code)
                    else if (cp < 0x20 || cp in 0x7f until 0xa0 || cp in 0x2190..0x2bff || cp in 0x2600..0x27bf) Unit
                    else out.add(0x3f)
                }
            }
        }
        return out
    }

    /** Texte tel qu'il apparaîtra dans le PDF (accents conservés, emojis retirés). */
    fun safe(str: String?): String = String(winAnsi(str).map { it.toChar() }.toCharArray())

    private val W_REG = intArrayOf(278, 278, 355, 556, 556, 889, 667, 191, 333, 333, 389, 584, 278, 333, 278, 278, 556, 556, 556, 556, 556, 556, 556, 556, 556, 556, 278, 278, 584, 584, 584, 556,
        1015, 667, 667, 722, 722, 667, 611, 778, 722, 278, 500, 667, 556, 833, 722, 778, 667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 278, 278, 278, 469, 556,
        333, 556, 556, 500, 556, 556, 278, 556, 556, 222, 222, 500, 222, 833, 556, 556, 556, 556, 333, 500, 278, 556, 500, 722, 500, 500, 500, 334, 260, 334, 584)
    private val W_BOLD = intArrayOf(278, 333, 474, 556, 556, 889, 722, 238, 333, 333, 389, 584, 278, 333, 278, 278, 556, 556, 556, 556, 556, 556, 556, 556, 556, 556, 333, 333, 584, 584, 584, 611,
        975, 722, 722, 722, 722, 667, 611, 778, 722, 278, 556, 722, 611, 833, 722, 778, 667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 333, 278, 333, 584, 556,
        333, 556, 611, 556, 611, 556, 333, 611, 611, 278, 278, 556, 278, 889, 611, 611, 611, 611, 389, 556, 333, 611, 556, 778, 556, 556, 500, 389, 280, 389, 584)
    private val SPECIAL = mapOf(
        0x80 to (556 to 556), 0x85 to (1000 to 1000), 0x91 to (222 to 278), 0x92 to (222 to 278), 0x93 to (333 to 500), 0x94 to (333 to 500), 0x95 to (350 to 350),
        0x96 to (556 to 556), 0x97 to (1000 to 1000), 0x99 to (1000 to 1000), 0x8C to (1000 to 1000), 0x9C to (944 to 944), 0xA0 to (278 to 278), 0xA1 to (333 to 333),
        0xA9 to (737 to 737), 0xAB to (556 to 556), 0xBB to (556 to 556), 0xB0 to (400 to 400), 0xB1 to (584 to 584), 0xB2 to (333 to 333), 0xB3 to (333 to 333),
        0xB9 to (333 to 333), 0xB7 to (278 to 278), 0xBC to (834 to 834), 0xBD to (834 to 834), 0xBE to (834 to 834), 0xBF to (611 to 611), 0xC6 to (1000 to 1000),
        0xE6 to (889 to 889), 0xD7 to (584 to 584), 0xF7 to (584 to 584), 0xDF to (611 to 611), 0xB5 to (556 to 611), 0xA7 to (556 to 556), 0xA3 to (556 to 556),
        0xA2 to (556 to 556), 0xA5 to (556 to 556),
    )

    private fun glyph(code: Int, bold: Boolean): Int {
        val tab = if (bold) W_BOLD else W_REG
        if (code in 32..126) return tab[code - 32]
        SPECIAL[code]?.let { return if (bold) it.second else it.first }
        if (code >= 0xC0) {
            val base = Normalizer.normalize(code.toChar().toString(), Normalizer.Form.NFD)[0].code
            return if (base in 32..126) tab[base - 32] else 556
        }
        return 556
    }

    /** Largeur d'un texte en points. */
    fun width(str: String?, size: Double, font: PdfFont = PdfFont.REGULAR): Double =
        winAnsi(str).sumOf { glyph(it, font == PdfFont.BOLD) } * size / 1000.0

    /** Coupe en lignes de largeur <= maxWidth (mots entiers, mots trop longs coupés). */
    fun wrap(str: String?, maxWidth: Double, size: Double, font: PdfFont = PdfFont.REGULAR): List<String> {
        val lines = ArrayList<String>()
        for (para in (str ?: "").split(Regex("\r?\n"))) {
            val words = para.split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) { lines.add(""); continue }
            var cur = ""
            for (w0 in words) {
                var w = w0
                while (width(w, size, font) > maxWidth && w.length > 1) {
                    if (cur.isNotEmpty()) { lines.add(cur); cur = "" }
                    var k = w.length - 1
                    while (k > 1 && width(w.substring(0, k), size, font) > maxWidth) k--
                    lines.add(w.substring(0, k)); w = w.substring(k)
                }
                val t = if (cur.isNotEmpty()) "$cur $w" else w
                if (cur.isNotEmpty() && width(t, size, font) > maxWidth) { lines.add(cur); cur = w } else cur = t
            }
            if (cur.isNotEmpty()) lines.add(cur)
        }
        return lines
    }
}

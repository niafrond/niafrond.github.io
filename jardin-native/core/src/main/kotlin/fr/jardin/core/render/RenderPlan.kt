package fr.jardin.core.render

import fr.jardin.core.*
import kotlin.math.*

// Plan 2D complet (port de jardin/render.js) en primitives : contour, zones, plantations aux vraies couleurs, aménagements,
// cotes, légende, soleil, noms, nord, échelle, cartouche.

data class RenderLayers(
    val terrain: Boolean = true, val items: Boolean = true, val existing: Boolean = true, val zones: Boolean = true,
    val plants: Boolean = true, val zoneNames: Boolean = true, val names: Boolean = true, val dims: Boolean = true,
    val legend: Boolean = true, val sun: Boolean = false, val frame: Boolean = true, val cartouche: Boolean = true,
    val budget: Boolean = false,
)

data class PlanOpts(
    val view: String = "illustrated", val age: String = "adult", val month: Int? = null, val layers: RenderLayers = RenderLayers(),
    val width: Double = 1000.0, val height: Double = 760.0, val lookup: PlantLookup = defaultPlantLookup, val caption: String = "Vue du dessus",
)

/** Famille de dessin d'une essence. */
fun plantKind(plant: PlantLike): String {
    val c = plant.category
    val h = plant.heightAdult ?: 0.0
    if (c == "tree" || (c == "fruit" && h >= 3)) return "tree"
    if (c == "shrub" || c == "hedge" || c == "climber" || c == "fruit") return "shrub"
    if (c == "aquatic") return if (h >= 0.5) "grass" else "aquatic"
    return if (c in listOf("perennial", "groundcover", "grass", "bulb", "vegetable", "lawn")) c!! else "shrub"
}

private const val PI2 = 2 * PI
private fun clamp(v: Double, a: Double, b: Double) = max(a, min(b, v))

private fun quad(x0: Double, y0: Double, cx: Double, cy: Double, x1: Double, y1: Double, n: Int = 6) =
    (0..n).map { i -> val t = i.toDouble() / n; val m = 1 - t; Point(m * m * x0 + 2 * m * t * cx + t * t * x1, m * m * y0 + 2 * m * t * cy + t * t * y1) }

/** Feuille (pétale) en polygone fermé. */
fun leafPoly(cx: Double, cy: Double, a: Double, L: Double, wd: Double): List<Point> {
    val ex = cx + cos(a) * L; val ey = cy + sin(a) * L
    val nx = -sin(a) * wd; val ny = cos(a) * wd
    val mx = cx + cos(a) * L * 0.5; val my = cy + sin(a) * L * 0.5
    return quad(cx, cy, mx + nx, my + ny, ex, ey, 5) + quad(ex, ey, mx - nx, my - ny, cx, cy, 5).drop(1)
}

private class SymCtx(val illus: Boolean, val S: Double, val sv: Point, val culm: String)

private fun MutableList<Prim>.circ(cx: Double, cy: Double, r: Double, fill: String? = null, fo: Double = 1.0, stroke: String? = null, sw: Double = 1.0, dash: List<Double> = emptyList()) =
    add(PCircle(cx, cy, r, fill, fo, stroke, sw, dash = dash, tag = "plant"))
private fun MutableList<Prim>.poly(pts: List<Point>, closed: Boolean = true, fill: String? = null, fo: Double = 1.0, stroke: String? = null, sw: Double = 1.0, round: Boolean = false) =
    add(PPoly(pts, closed, fill, fo, stroke, sw, round = round, tag = "plant"))

private fun lobes(cx: Double, cy: Double, rp: Double, n: Int, R: () -> Double, spread: Double, size: Double): List<Triple<Double, Double, Double>> {
    val a0 = R() * PI2
    return (0 until n).map { k ->
        val a = a0 + k.toDouble() / n * PI2 + (R() - 0.5) * 0.6
        val d = rp * spread * (0.65 + 0.35 * R())
        Triple(cx + cos(a) * d, cy + sin(a) * d, rp * size * (0.82 + 0.36 * R()))
    }
}

private fun star(x: Double, y: Double, r: Double): List<Point> = (0 until 8).map { k -> val rr = if (k % 2 == 1) r * 0.45 else r; val a = k / 8.0 * PI2 - PI / 2; Point(x + cos(a) * rr, y + sin(a) * rr) }

private fun flowerDots(o: MutableList<Prim>, cx: Double, cy: Double, rp: Double, flc: String, R: () -> Double, n: Int, star: Boolean = false, fr0: Double = 0.0) {
    val clusters = max(1, jsRound(n / 4.0).toInt())
    val cc = (0 until clusters).map { val a = R() * PI2; val d = sqrt(R()) * rp * 0.62; Point(cx + cos(a) * d, cy + sin(a) * d) }
    val fr = if (fr0 != 0.0) fr0 else clamp(rp * 0.075, 0.9, 3.2)
    val st = darken(flc, 0.35)
    for (i in 0 until n) {
        val c = cc[i % clusters]; val a = R() * PI2; val d = R() * rp * 0.3
        val x = c.x + cos(a) * d; val y = c.y + sin(a) * d
        if (star) o.add(PPoly(star(x, y, fr * 1.5), fill = flc, stroke = st, strokeWidth = 0.45, tag = "flower"))
        else o.add(PCircle(x, y, fr, fill = flc, stroke = st, strokeWidth = 0.45, tag = "flower"))
    }
}

private fun bareBranches(o: MutableList<Prim>, cx: Double, cy: Double, rp: Double, R: () -> Double) {
    val a0 = R() * PI2
    val w = clamp(rp * 0.05, 0.7, 2.2)
    for (k in 0 until 6) {
        val a = a0 + k / 6.0 * PI2 + (R() - 0.5) * 0.5
        val L = rp * (0.8 + 0.2 * R())
        val bend = (R() - 0.5) * rp * 0.35
        o.add(PPoly(quad(cx, cy, cx + cos(a) * L * 0.5 - sin(a) * bend, cy + sin(a) * L * 0.5 + cos(a) * bend, cx + cos(a) * L, cy + sin(a) * L, 4), false, stroke = BARE_WOOD, strokeWidth = w, round = true, tag = "bare"))
        for (t in listOf(0.55, 0.8)) {
            val bx = cx + cos(a) * L * t; val by = cy + sin(a) * L * t
            for (side in listOf(-1, 1)) { val b2 = a + side * (0.55 + R() * 0.3); o.add(PPoly(listOf(Point(bx, by), Point(bx + cos(b2) * rp * 0.28, by + sin(b2) * rp * 0.28)), false, stroke = BARE_WOOD, strokeWidth = w, round = true, tag = "bare")) }
        }
    }
    o.circ(cx, cy, clamp(rp * 0.08, 1.2, 3.0), "#5d4a3a")
}

private fun lobedPoly(cx: Double, cy: Double, r: Double, n: Int, amp: Double, ph: Double) =
    (0 until 48).map { i -> val a = i / 48.0 * PI2; val rr = r * (1 + amp * cos(n * a + ph)); Point(cx + cos(a) * rr, cy + sin(a) * rr) }
private fun starPoly(cx: Double, cy: Double, r: Double, n: Int, inner: Double, ph: Double) =
    (0 until n * 2).map { i -> val a = i / (n * 2.0) * PI2 + ph; val rr = if (i % 2 == 1) r * inner else r; Point(cx + cos(a) * rr, cy + sin(a) * rr) }

private fun ray(cx: Double, cy: Double, a: Double, L: Double, curve: Double = 0.0) =
    quad(cx, cy, cx + cos(a + curve) * L * 0.6, cy + sin(a + curve) * L * 0.6, cx + cos(a) * L, cy + sin(a) * L, 4)

/** Symbole propre au port ; null = symbole générique de la catégorie. */
private fun portSymbol(o: MutableList<Prim>, pp: PlacedPlant, st: PlantState, fam: String, cx: Double, cy: Double, rp: Double, c: SymCtx): Boolean {
    val R = rngOfRand(pp.rand); val fo = st.foliage
    val fl = if (st.flowering) st.flower else null
    val dk = darken(fo, 0.35); val lt = lighten(fo, 0.3)
    when (fam) {
        "round", "fruit", "spreading", "umbrella", "vase", "weeping" -> {
            if (st.bare) { bareBranches(o, cx, cy, rp, R); return true }
            o.poly(lobedPoly(cx, cy, rp, if (fam == "spreading") 9 else 7, if (fam == "umbrella") 0.04 else 0.1, R() * 6), fill = fo, stroke = darken(fo, 0.45), sw = 0.8)
            for (l in lobes(cx, cy, rp, 4, R, 0.5, 0.45)) o.circ(l.first, l.second, l.third, if (R() > 0.5) dk else lt, 0.25)
            if (fam == "umbrella") { for (k in 0 until 8) o.poly(listOf(Point(cx, cy), Point(cx + cos(k / 8.0 * PI2) * rp * 0.92, cy + sin(k / 8.0 * PI2) * rp * 0.92)), false, stroke = dk, sw = 0.7); o.circ(cx, cy, max(1.0, rp * 0.08), "#5d4a3a") }
            if (fam == "weeping") for (k in 0 until 16) o.poly(ray(cx, cy, k / 16.0 * PI2 + R() * 0.2, rp * (0.85 + 0.15 * R()), 0.35), false, stroke = dk, sw = clamp(rp * 0.04, 0.5, 1.2), round = true)
            if (fam == "vase") o.circ(cx, cy, rp * 0.42, lt, 0.3, dk, 0.6)
            if (fam == "fruit" && (st.month == null || st.month in 7..10)) for (k in 0 until clamp(jsRound(rp / 2.5), 4.0, 12.0).toInt()) { val a = R() * PI2; val r2 = sqrt(R()) * rp * 0.75; o.add(PCircle(cx + cos(a) * r2, cy + sin(a) * r2, clamp(rp * 0.06, 0.9, 2.4), fill = "#d9482b", stroke = "#7a1f10", strokeWidth = 0.3, tag = "fruit")) }
            if (fl != null) flowerDots(o, cx, cy, rp, fl, R, clamp(jsRound(rp * 0.9), 6.0, 30.0).toInt())
        }
        "cone", "column" -> {
            val n = if (fam == "cone") 10 else 6
            o.poly(starPoly(cx, cy, rp, n, if (fam == "cone") 0.6 else 0.78, R() * 6), fill = darken(fo, 0.22), stroke = darken(fo, 0.55), sw = 0.8)
            o.poly(starPoly(cx, cy, rp * 0.58, n, 0.55, R() * 6), fill = fo, fo = 0.85)
            o.circ(cx, cy, max(1.0, rp * 0.1), darken(fo, 0.6))
        }
        "palm" -> {
            for (k in 0 until 9) o.poly(leafPoly(cx, cy, k / 9.0 * PI2 + R() * 0.2, rp * (0.9 + 0.15 * R()), rp * 0.17), fill = fo, stroke = darken(fo, 0.45), sw = 0.6)
            o.circ(cx, cy, max(1.2, rp * 0.12), "#6d5846")
        }
        "upright", "arching" -> {
            if (st.bare) { bareBranches(o, cx, cy, rp, R); return true }
            o.circ(cx, cy, rp * 0.45, fo, 1.0, darken(fo, 0.4), 0.6)
            for (k in 0 until 9) {
                val a = k / 9.0 * PI2 + R() * 0.3; val L = rp * (if (fam == "upright") 0.75 + 0.2 * R() else 0.85 + 0.15 * R())
                o.poly(ray(cx, cy, a, L, if (fam == "arching") 0.5 else 0.0), false, stroke = dk, sw = clamp(rp * 0.06, 0.6, 1.6), round = true)
                o.circ(cx + cos(a) * L, cy + sin(a) * L, rp * (if (fam == "upright") 0.2 else 0.24), fo, 0.85, dk, 0.4)
            }
            if (fl != null) flowerDots(o, cx, cy, rp, fl, R, clamp(jsRound(rp), 6.0, 24.0).toInt())
        }
        "bamboo" -> {
            o.circ(cx, cy, rp * 0.95, fo, 0.38, dk, 0.6, listOf(2.0, 2.0))
            for (k in 0 until 8) {
                val a = R() * PI2; val d = sqrt(R()) * rp * 0.58; val x = cx + cos(a) * d; val y = cy + sin(a) * d
                for (q in 0 until 5) { val b = a + q * 1.26 + R() * 0.4; o.poly(listOf(Point(x, y), Point(x + cos(b) * rp * 0.36, y + sin(b) * rp * 0.36)), false, stroke = fo, sw = clamp(rp * 0.05, 0.6, 1.4), round = true) }
                o.circ(x, y, max(0.9, rp * 0.13), c.culm, 1.0, darken(c.culm, 0.5), 0.5)
            }
        }
        "hedge" -> {
            val seg = (if (pp.seg > 0) pp.seg else pp.r * 1.6) * c.S * 1.12; val wd = max(3.0, pp.r * 2 * c.S)
            val ca = cos(pp.rot); val sa = sin(pp.rot)
            fun rt(x: Double, y: Double) = Point(cx + x * ca - y * sa, cy + x * sa + y * ca)
            o.poly(listOf(rt(-seg / 2, -wd / 2), rt(seg / 2, -wd / 2), rt(seg / 2, wd / 2), rt(-seg / 2, wd / 2)), fill = fo, stroke = darken(fo, 0.45), sw = 0.7)
            for (k in 0 until 5) { val p = rt((R() - 0.5) * seg * 0.8, (R() - 0.5) * wd * 0.6); o.circ(p.x, p.y, wd * 0.14, if (R() > 0.5) lt else dk, 0.35) }
            if (fl != null) flowerDots(o, cx, cy, wd * 0.5, fl, R, 4)
        }
        "climber" -> {
            val a = pp.rot; val L = max(8.0, pp.r * 2 * c.S * 1.3); val dx = cos(a); val dy = sin(a)
            val x0 = cx - dx * L / 2; val y0 = cy - dy * L / 2; val x1 = cx + dx * L / 2; val y1 = cy + dy * L / 2
            o.poly(listOf(Point(x0, y0), Point(x1, y1)), false, stroke = "#6d4c41", sw = if (pp.wall) 2.0 else 1.0)
            val n = 5
            for (k in 0..n) {
                val t = k.toDouble() / n; val bx = x0 + (x1 - x0) * t; val by = y0 + (y1 - y0) * t
                val nx = -dy * (if (st.bare) 0.7 else 1.0) * min(L * 0.32, 9.0); val ny = dx * min(L * 0.32, 9.0)
                o.poly(listOf(Point(bx, by), Point(bx + nx, by + ny)), false, stroke = if (st.bare) BARE_WOOD else darken(fo, 0.4), sw = 1.0, round = true)
                if (!st.bare) { o.circ(bx + nx, by + ny, clamp(L * 0.11, 1.4, 3.4), fo, 0.9, dk, 0.4); o.circ(bx + nx * 0.5, by + ny * 0.5, clamp(L * 0.09, 1.2, 3.0), fo, 0.9, dk, 0.4) }
            }
            if (fl != null) flowerDots(o, cx + dy * 3, cy - dx * 3, max(rp, 5.0), fl, R, 5, false, 1.4)
        }
        "creeping" -> {
            val col = if (st.bare) mixHex(fo, BARE_HERB, 0.7) else fo
            o.circ(cx, cy, rp * 0.55, col, 0.9)
            for (k in 0 until 6) { val a = R() * PI2; o.poly(ray(cx, cy, a, rp * (0.8 + 0.3 * R()), 0.3), false, stroke = darken(col, 0.3), sw = 0.8); o.circ(cx + cos(a) * rp * 0.9, cy + sin(a) * rp * 0.9, rp * 0.22, col, 0.9, darken(col, 0.4), 0.4) }
            if (fl != null) flowerDots(o, cx, cy, rp, fl, R, clamp(jsRound(rp), 5.0, 20.0).toInt(), false, 1.2)
        }
        "blades", "fine", "reed" -> {
            val col = if (st.bare) BARE_HERB else fo; val n = if (fam == "fine") 24 else 14
            for (k in 0 until n) o.poly(ray(cx, cy, k.toDouble() / n * PI2 + R() * 0.2, rp * (0.55 + 0.45 * R()), if (fam == "fine") 0.45 else 0.08), false, stroke = col, sw = if (fam == "fine") 0.7 else clamp(rp * 0.07, 0.9, 1.8), round = true)
            o.circ(cx, cy, max(1.0, rp * 0.1), darken(col, 0.3))
            if (fam == "reed") for (k in 0 until 3) o.add(PEllipse(cx + cos(k * 2.1) * rp * 0.3, cy + sin(k * 2.1) * rp * 0.3, max(0.8, rp * 0.07), max(1.4, rp * 0.17), fill = "#6d4c2f", tag = "plant"))
            if (fl != null && fam != "reed") flowerDots(o, cx, cy, rp, fl, R, 4, false, 1.0)
        }
        "fern" -> {
            val col = if (st.bare) BARE_HERB else fo
            for (k in 0 until 8) o.poly(leafPoly(cx, cy, k / 8.0 * PI2 + R() * 0.2, rp * (0.9 + 0.15 * R()), rp * 0.13), fill = col, fo = 0.85, stroke = darken(col, 0.4), sw = 0.5)
        }
        "rosette" -> {
            val col = if (st.bare) BARE_HERB else fo
            for (k in 0 until 9) o.poly(leafPoly(cx, cy, k / 9.0 * PI2 * 1.1 + R() * 0.2, rp * (0.8 + if (k % 3 == 0) 0.2 else 0.0), rp * 0.34), fill = if (k % 2 == 1) col else lighten(col, 0.15), fo = 0.93, stroke = darken(col, 0.45), sw = 0.6)
            o.circ(cx, cy, rp * 0.12, lighten(col, 0.4))
            if (fl != null) flowerDots(o, cx, cy, rp * 0.5, fl, R, 3, false, clamp(rp * 0.1, 1.0, 2.4))
        }
        "tipi" -> {
            for (k in 0 until 3) {
                val a = k / 3.0 * PI2 + 0.5; val x = cx + cos(a) * rp * 0.8; val y = cy + sin(a) * rp * 0.8
                o.poly(listOf(Point(x, y), Point(cx, cy)), false, stroke = "#6d4c41", sw = 1.0)
                for (u in listOf(0.3, 0.6)) o.circ(x + (cx - x) * u, y + (cy - y) * u, rp * 0.2, fo, if (st.bare) 0.35 else 0.9, dk, 0.4)
            }
            o.circ(cx, cy, rp * 0.12, "#6d4c41")
        }
        "herb" -> {
            o.circ(cx, cy, rp * 0.78, fo, 0.85, darken(fo, 0.4), 0.6)
            for (k in 0 until 14) o.poly(ray(cx, cy, k / 14.0 * PI2 + R() * 0.2, rp * (0.7 + 0.3 * R()), 0.2), false, stroke = dk, sw = 0.6, round = true)
            if (fl != null) flowerDots(o, cx, cy, rp, fl, R, clamp(jsRound(rp), 5.0, 16.0).toInt(), true, clamp(rp * 0.08, 0.9, 2.0))
        }
        else -> return false
    }
    return true
}

private fun rngOfRand(rand: Double): () -> Double = rng((rand * 4294967296.0).toLong().toInt())

private fun symbolBody(o: MutableList<Prim>, pp: PlacedPlant, st: PlantState, kind: String, cx: Double, cy: Double, rp: Double, c: SymCtx) {
    val R = rngOfRand(pp.rand); val fo = st.foliage
    val fl = if (st.flowering) st.flower else null
    if (rp < 3.4 && kind != "bulb" && kind != "grass") {
        val col = if (st.bare) BARE_WOOD else fo
        o.circ(cx, cy, rp, col, 0.9, darken(col, 0.4), 0.6)
        if (fl != null) flowerDots(o, cx, cy, rp, fl, R, 3, false, 0.9)
        return
    }
    when (kind) {
        "tree", "shrub" -> {
            if (st.bare) bareBranches(o, cx, cy, rp, R)
            else {
                if (c.illus) o.circ(cx, cy, rp, fo, 1.0, darken(fo, 0.45), 0.7) else o.circ(cx, cy, rp, fo, 0.88, darken(fo, 0.42), 1.0)
                for (l in lobes(cx, cy, rp, if (kind == "tree") (if (c.illus) 7 else 5) else (if (c.illus) 5 else 4), R, if (kind == "tree") 0.5 else 0.45, if (kind == "tree") 0.5 else 0.55))
                    o.circ(l.first, l.second, l.third, darken(fo, 0.3), if (c.illus) 0.38 else 0.22)
            }
            if (fl != null) flowerDots(o, cx, cy, rp, fl, R, clamp(jsRound(rp * (if (kind == "tree") 0.9 else 1.1)), 6.0, 30.0).toInt())
        }
        "perennial" -> {
            val col = if (st.bare) BARE_HERB else fo
            o.circ(cx, cy, rp * 0.5, col, if (st.bare) 0.5 else 0.85)
            val n = if (rp < 7) 5 else 7; val a0 = R() * PI2
            for (k in 0 until n) o.poly(leafPoly(cx, cy, a0 + k.toDouble() / n * PI2, rp * (if (st.bare) 0.75 else 0.95) * (0.85 + 0.2 * R()), rp * 0.28), fill = if (k % 2 == 1) col else lighten(col, 0.18), fo = if (st.bare) 0.55 else 0.92, stroke = darken(col, 0.4), sw = 0.6)
            if (fl != null) flowerDots(o, cx, cy, rp, fl, R, clamp(jsRound(rp / 2.8), 3.0, 9.0).toInt(), rp >= 7, clamp(rp * 0.1, 1.1, 3.2))
        }
        "groundcover" -> {
            val col = if (st.bare) mixHex(fo, BARE_HERB, 0.7) else fo
            o.circ(cx, cy, rp * 0.8, col, 0.9)
            for (l in lobes(cx, cy, rp, 5, R, 0.45, 0.5)) o.circ(l.first, l.second, l.third, if (R() > 0.5) col else darken(col, 0.12), 0.85)
            if (fl != null) flowerDots(o, cx, cy, rp, fl, R, clamp(jsRound(rp * 1.4), 6.0, 30.0).toInt(), false, clamp(rp * 0.07, 0.9, 2.0))
        }
        "grass" -> {
            val col = if (st.bare) BARE_HERB else fo; val n = 11; val a0 = R() * PI2
            for (k in 0 until n) {
                val a = a0 + k.toDouble() / n * PI2; val L = rp * (0.8 + 0.25 * R())
                o.poly(quad(cx, cy, cx + cos(a + 0.5) * L * 0.55, cy + sin(a + 0.5) * L * 0.55, cx + cos(a) * L, cy + sin(a) * L, 4), false, stroke = if (k % 2 == 1) col else darken(col, 0.18), sw = clamp(rp * 0.07, 0.8, 2.0), round = true)
                if (fl != null && k % 2 == 0) o.add(PEllipse(cx + cos(a) * L, cy + sin(a) * L, clamp(rp * 0.1, 1.0, 3.0), clamp(rp * 0.16, 1.4, 4.5), a * 180 / PI + 90, fill = fl, stroke = darken(fl, 0.35), strokeWidth = 0.4, tag = "flower"))
            }
            o.circ(cx, cy, max(1.0, rp * 0.1), darken(col, 0.3))
        }
        "bulb" -> {
            val col = if (st.bare) BARE_HERB else fo; val r2 = max(rp, 2.6)
            if (st.bare) { o.circ(cx, cy, r2 * 0.4, BARE_HERB, 0.6); return }
            for (k in 0 until 4) o.poly(leafPoly(cx, cy, R() * PI2, r2 * 1.05, r2 * 0.3), fill = col, stroke = darken(col, 0.4), sw = 0.5)
            if (fl != null) flowerDots(o, cx, cy, r2 * 1.2, fl, R, 3, false, clamp(r2 * 0.55, 1.5, 3.4))
        }
        "vegetable" -> {
            val col = if (st.bare) mixHex(fo, BARE_HERB, 0.7) else fo; val n = 6; val a0 = R() * PI2
            o.circ(cx, cy, rp * 0.9, darken(col, 0.18), 0.5)
            for (k in 0 until n) { val a = a0 + k.toDouble() / n * PI2; o.circ(cx + cos(a) * rp * 0.45, cy + sin(a) * rp * 0.45, rp * 0.42, if (k % 2 == 1) col else lighten(col, 0.15), 1.0, darken(col, 0.4), 0.5) }
            o.circ(cx, cy, rp * 0.22, lighten(col, 0.35))
            if (fl != null) flowerDots(o, cx, cy, rp, fl, R, 3, false, clamp(rp * 0.12, 1.0, 2.6))
        }
        "aquatic" -> {
            val col = if (st.bare) mixHex(fo, BARE_HERB, 0.6) else fo
            val a = R() * PI2
            val pts = listOf(Point(cx, cy)) + (0..14).map { i -> val t = a + (0.5 + (PI2 - 0.5) * i / 14.0); Point(cx + cos(t) * rp, cy + sin(t) * rp) }
            o.poly(pts, fill = col, fo = 0.92, stroke = darken(col, 0.4), sw = 0.8)
            if (fl != null) o.add(PPoly(star(cx, cy, clamp(rp * 0.55, 2.2, 9.0)), fill = fl, stroke = darken(fl, 0.35), strokeWidth = 0.5, tag = "flower"))
        }
        else -> o.circ(cx, cy, rp, fo)
    }
}

/**
 * Plan 2D complet en primitives. Les zones sont dessinées au sol puis en canopée, les plants du plus bas au plus haut,
 * avec les couleurs réelles (feuillage + fleurs selon `month`).
 */
fun renderPlan(garden: Garden, opts: PlanOpts = PlanOpts()): Scene {
    val L = opts.layers
    val illus = opts.view == "illustrated"
    val age = if (opts.age == "young") "young" else "adult"
    val month = normMonth(opts.month)
    val W = max(320.0, jsRound(opts.width)); val H = max(240.0, jsRound(opts.height))
    val lookup = opts.lookup
    val boundary = garden.boundary; val zones = garden.zones; val obstacles = garden.obstacles
    val northAngle = garden.context.northAngle
    val sv = shadowDir(northAngle)

    val all = ArrayList<Point>(boundary)
    for (z in zones) { val b = shapeBounds(z.shape); if (b.minX.isFinite()) { all.add(Point(b.minX, b.minY)); all.add(Point(b.maxX, b.maxY)) } }
    for (ob in obstacles) {
        if (ob.points != null) all.addAll(ob.points) else if (ob.center != null) { val r = ob.radius ?: 1.0; all.add(Point(ob.center.x - r, ob.center.y - r)); all.add(Point(ob.center.x + r, ob.center.y + r)) }
    }
    var wb = if (all.isNotEmpty()) bounds(all) else Bounds(0.0, 0.0, 10.0, 8.0, 10.0, 8.0)
    if (wb.width < 1) wb = wb.copy(maxX = wb.minX + 1, width = 1.0)
    if (wb.height < 1) wb = wb.copy(maxY = wb.minY + 1, height = 1.0)

    val entries = runCatching { itemsLegendEntries(garden) }.getOrDefault(emptyList())
    val itemsExtra: (MutableList<LegendItem>) -> Unit = { items ->
        if (entries.isNotEmpty()) {
            items.add(LegendItem(22.0) { ox, oy, out -> out.add(PText(ox, oy, "Aménagements", 12.0, true, tag = "legend")) })
            for (e in entries) items.add(LegendItem(19.0) { ox, oy, out ->
                out.add(PPoly(rect(ox, oy - 11, 22.0, 14.0), fill = e.color ?: "#9e9e9e", fillOpacity = 0.8, stroke = "#37474f", tag = "legend"))
                out.add(PText(ox + 30, oy, e.label + if (e.count > 1) " ×${e.count}" else "", 11.0, tag = "legend"))
            })
        }
    }
    val fr = makeFrame(W, H, L.legend, { compact -> buildLegendItems(garden, lookup, compact, L.sun, itemsExtra) })
    val pad = 26.0
    val s0 = min((fr.aw - pad * 2) / wb.width, (fr.ah - pad * 2) / wb.height)
    val S = if (s0.isFinite() && s0 > 0) s0 else 1.0
    val ox = fr.ax + (fr.aw - wb.width * S) / 2; val oy = fr.ay + (fr.ah - wb.height * S) / 2
    val xf = Xf(S, ox, oy, wb.minX, wb.minY)
    val out = ArrayList<Prim>()
    if (L.frame) out.add(PPoly(rect(fr.ax, fr.ay, fr.aw, fr.ah), stroke = "#c8c8c8", strokeWidth = 0.6, tag = "frame"))

    // terrain
    if (L.terrain && boundary.size >= 2) {
        val closed = garden.boundaryClosed && boundary.size >= 3
        if (closed) out.add(PPoly(boundary.map { xf.p(it) }, fill = if (illus) "#bcd990" else "#fafaf5", stroke = "#2b2b2b", strokeWidth = if (illus) 2.2 else 2.0, round = true, tag = "terrain"))
        else out.add(PPoly(boundary.map { xf.p(it) }, false, stroke = "#2b2b2b", strokeWidth = 2.0, dash = listOf(6.0, 4.0), tag = "terrain"))
    }
    val sun = garden.sun
    if (L.terrain && L.sun && sun.mode == "uniform" && sun.uniform != null && boundary.size >= 3)
        out.add(PPoly(boundary.map { xf.p(it) }, fill = SUN_COLORS[sun.uniform], fillOpacity = 0.30, tag = "sun"))
    else if (L.terrain && L.sun && sun.mode == "map") for (r in sun.regions) {
        if (r.points.size < 3) continue
        val c = SUN_COLORS[r.level] ?: "#999999"
        out.add(PPoly(r.points.map { xf.p(it) }, fill = c, fillOpacity = 0.34, stroke = c, strokeOpacity = 0.5, strokeWidth = 0.8, tag = "sun"))
    }

    fun obstaclePrims(ob: Obstacle) {
        val label = OBSTACLE_LABELS[ob.kind] ?: "Obstacle"
        val hTxt = if (ob.height != null && ob.height > 0) " h ${frNum(ob.height, 1)} m" else ""
        if (ob.kind == "tree" && ob.center != null) {
            val r = (ob.radius ?: 1.5) * S
            out.add(PCircle(xf.x(ob.center.x), xf.y(ob.center.y), r, fill = "#558b2f", fillOpacity = 0.22, stroke = "#33691e", strokeWidth = 1.2, dash = listOf(5.0, 3.0), tag = "obstacle"))
            out.add(PCircle(xf.x(ob.center.x), xf.y(ob.center.y), 3.0, fill = "#33691e", tag = "obstacle"))
            if (L.names) out.add(PText(xf.x(ob.center.x), xf.y(ob.center.y) + r + 12, label + hTxt, 10.0, anchor = "middle", fill = "#33691e", tag = "obstacle-name"))
            return
        }
        val pts = ob.points ?: return
        if (pts.size < 2) return
        val px = pts.map { xf.p(it) }
        if (ob.kind == "wall") { out.add(PPoly(px, false, stroke = "#424242", strokeWidth = max(4.0, 0.3 * S), tag = "obstacle")); return }
        if (ob.kind == "fence") { out.add(PPoly(px, false, stroke = "#6d4c41", strokeWidth = 2.2, dash = listOf(7.0, 3.0), tag = "obstacle")); return }
        val c = centroid(pts)
        out.add(PPoly(px, fill = if (illus) (if (ob.kind == "house") "#d7ccc8" else "#e0d8c8") else "#e3e3e3", stroke = "#424242", strokeWidth = 1.6, tag = "obstacle"))
        out.add(PText(xf.x(c.x), xf.y(c.y) + 4, label + hTxt, 11.0, anchor = "middle", fill = "#37474f", tag = "obstacle-name"))
    }
    if (L.existing) obstacles.filter { it.kind != "tree" }.forEach { obstaclePrims(it) }

    // zones : sol puis canopée
    val sorted = zones.sortedBy { if (getZoneType(it.type)?.layer == "canopy") 1 else 0 }
    class Lbl(val z: Zone, val t: ZoneType, val c: Point)
    val labels = ArrayList<Lbl>(); val placed = ArrayList<Pair<PlacedPlant, Zone>>()
    for (z in sorted) {
        val t = getZoneType(z.type) ?: continue
        val shape = z.shape ?: continue
        val poly = shapePolygon(shape, 48)
        if (poly.size < 3) continue
        val canopy = t.layer == "canopy"
        val above = isAbovePool(z)
        val pxPoly = if (shape is CircleShape) shapePolygon(shape, 64).map { xf.p(it) } else poly.map { xf.p(it) }
        if (L.zones) {
            out.add(PPoly(pxPoly, fill = t.color, fillOpacity = if (canopy) 0.45 else if (illus) 0.95 else 0.6, stroke = darken(t.color, 0.35), strokeWidth = 1.4, dash = if (canopy) listOf(6.0, 3.0) else emptyList(), round = true, tag = "zone"))
            if (above) {
                out.add(PPoly(pxPoly, stroke = "#455a64", strokeWidth = 7.0, round = true, tag = "pool-wall"))
                out.add(PPoly(pxPoly, stroke = "#e6e1d6", strokeWidth = 4.6, round = true, tag = "pool-wall"))
                out.add(PPoly(pxPoly, stroke = "#455a64", strokeWidth = 1.0, round = true, tag = "pool-wall"))
            }
        }
        if (L.plants) for (pp in placePlants(garden, z, lookup, age)) {
            if (pp.fill) {
                val st = plantState(pp.plant, month)
                out.add(PPoly(pxPoly, fill = st.foliage, fillOpacity = if (illus) 0.6 else 0.5, tag = "lawn"))
                if (st.flowering && st.flower != null) {
                    val R = rngOfRand(pp.rand); val bb = bounds(poly); var i = 0; var k = 0
                    while (i < 40 && k < 400) { k++; val p = Point(bb.minX + R() * bb.width, bb.minY + R() * bb.height); if (pointInPolygon(p, poly)) { out.add(PCircle(xf.x(p.x), xf.y(p.y), 1.5, fill = st.flower, stroke = darken(st.flower, 0.35), strokeWidth = 0.4, tag = "flower")); i++ } }
                }
            } else placed.add(pp to z)
        }
        labels.add(Lbl(z, t, centroid(poly)))
    }
    val ordered = placed.sortedBy { it.first.plant.heightAdult ?: 0.0 }
    val shadows = ArrayList<Prim>(); val bodies = ArrayList<Prim>(); val names = LinkedHashMap<String, Prim>()
    for ((pp, z) in ordered) {
        val plant = pp.plant
        val st = plantState(plant, month)
        val kind = plantKind(plant)
        val rp = max(2.2, pp.r * S)
        val cx = xf.x(pp.x); val cy = xf.y(pp.y)
        if (illus && (kind == "tree" || kind == "shrub") && !st.bare && pp.family !in listOf("bamboo", "hedge", "climber", "creeping", "mat")) {
            val d = rp * 0.25 + min(plantHeightM(plant, age), 12.0) * S * 0.07
            shadows.add(PEllipse(cx + sv.x * d, cy + sv.y * d, rp * 1.02, rp * 0.92, fill = "#000000", fillOpacity = 0.24, tag = "shadow"))
        }
        val ctx = SymCtx(illus, S, sv, culmColor(plant))
        val mark = bodies.size
        val tmp = ArrayList<Prim>()
        val done = rp >= 3.4 && portSymbol(tmp, pp, st, pp.family, cx, cy, rp, ctx)
        if (!done) { tmp.clear(); symbolBody(tmp, pp, st, kind, cx, cy, rp, ctx) }
        bodies.addAll(tmp)
        if (mark == bodies.size) bodies.add(PCircle(cx, cy, rp, fill = st.foliage, tag = "plant"))
        val key = "${z.id}|${plant.id}"
        if (L.names && key !in names) {
            val cnt = z.plantings.filter { it.plantId == plant.id }.sumOf { max(1, it.count ?: 1) }
            names[key] = PText(cx, cy + rp + 11, (plant.commonName ?: "") + if (cnt > 1) " ×$cnt" else "", 10.0, anchor = "middle", fill = "#1b2a1b", halo = "#ffffff", haloWidth = 2.6, tag = "plant-name")
        }
        // marqueur d'ensemble pour les tests : une primitive « plant-anchor » par plant
        bodies.add(PCircle(cx, cy, 0.01, tag = "plant-anchor"))
    }
    val opts2 = ItemsOpts(xf, L.names, if (illus) "#dfe9c8" else "#ffffff")
    runCatching {
        if (L.items && L.existing) renderItems(garden, opts2, out)
        else {
            if (L.existing) renderItems(garden, ItemsOpts(xf, L.names, opts2.bg, only = setOf(ItemsPart.EDGES, ItemsPart.EXISTING, ItemsPart.OPENINGS)), out)
            if (L.items) renderItems(garden, ItemsOpts(xf, L.names, opts2.bg, only = setOf(ItemsPart.ITEMS)), out)
        }
    }
    out.addAll(shadows); out.addAll(bodies); out.addAll(names.values)
    if (L.zoneNames) for (l in labels) out.add(PText(xf.x(l.c.x), xf.y(l.c.y) + 4, l.z.label.ifEmpty { l.t.label }, 12.0, true, "middle", "#14210f", halo = "#ffffff", haloWidth = 3.0, opacity = 0.92, tag = "zone-name"))
    if (L.existing) obstacles.filter { it.kind == "tree" }.forEach { obstaclePrims(it) }

    // cotes
    if (L.dims && boundary.size >= 2) {
        val closed = garden.boundaryClosed && boundary.size >= 3
        val sa = if (closed) signedArea(boundary) else 0.0
        val n = boundary.size; val edges = if (closed) n else n - 1
        for (i in 0 until edges) {
            val a = boundary[i]; val b = boundary[(i + 1) % n]
            val len = distance(a, b)
            if (len < 1e-6) continue
            val mx = (xf.x(a.x) + xf.x(b.x)) / 2; val my = (xf.y(a.y) + xf.y(b.y)) / 2
            val dx = xf.x(b.x) - xf.x(a.x); val dy = xf.y(b.y) - xf.y(a.y)
            val ll = hypot(dx, dy).let { if (it == 0.0) 1.0 else it }
            var nx = dy / ll; var ny = -dx / ll
            if (sa < 0) { nx = -nx; ny = -ny }
            var ang = atan2(dy, dx) * 180 / PI
            if (ang > 90) ang -= 180 else if (ang < -90) ang += 180
            out.add(PText(mx + nx * 13, my + ny * 13 + 4, frNum(len) + " m", 12.0, false, "middle", "#0d47a1", halo = "#ffffff", haloWidth = 3.0, rotDeg = ang, tag = "dim"))
            out.add(PPoly(listOf(Point(xf.x(a.x) + nx * 6, xf.y(a.y) + ny * 6), Point(xf.x(b.x) + nx * 6, xf.y(b.y) + ny * 6)), false, stroke = "#0d47a1", strokeWidth = 0.8, strokeOpacity = 0.6, tag = "dim-line"))
        }
    }
    if (L.frame) { northPrims(fr.ax + fr.aw - 34, fr.ay + 40, northAngle, out); scaleBarPrims(fr.ax + 14, fr.ay + fr.ah - 16, S, out) }
    out.addAll(fr.legend)
    var budgetTxt = ""
    if (L.budget) runCatching {
        val bc = Pricing.gardenCost(garden) { lookup(it) as? Plant }
        budgetTxt = "Budget estimé ≈ ${Pricing.formatEuro(bc.total, 0)}" + if (bc.unknownCount > 0) " (${bc.unknownCount} sans prix)" else ""
    }
    if (!L.cartouche) out.add(PText(W / 2, H - fr.margin - fr.cartH / 2 + 6, opts.caption, 22.0, true, "middle", "#222233", tag = "caption"))
    else cartouchePrims(garden, W, H, fr.margin, fr.cartH, "Vue ${if (illus) "illustrée" else "plan"} · ${if (age == "young") "jeunes plants" else "à maturité"} · ${monthLabel(month)}", budgetTxt, out)
    return Scene(W, H, if (illus) "#e9f0d7" else "#ffffff", out)
}

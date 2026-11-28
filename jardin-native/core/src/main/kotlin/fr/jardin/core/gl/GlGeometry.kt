package fr.jardin.core.gl

import fr.jardin.core.Point
import fr.jardin.core.signedArea
import kotlin.math.*

// Maillages triangulés (positions + normales à plat + teinte verticale) des primitives de structures et des parties de plantes.
// Pur JVM : le renderer OpenGL n'a qu'à téléverser ces tableaux.

/** Triangles non indexés : 3 sommets par triangle ; `shade` = facteur de teinte par sommet (dégradé vertical). */
class MeshData(val positions: FloatArray, val normals: FloatArray, val shade: FloatArray) {
    val vertexCount get() = positions.size / 3
}

class MeshBuilder {
    private val p = ArrayList<Float>(); private val n = ArrayList<Float>(); private val s = ArrayList<Float>()
    fun tri(ax: Double, ay: Double, az: Double, bx: Double, by: Double, bz: Double, cx: Double, cy: Double, cz: Double, sa: Double = 1.0, sb: Double = 1.0, sc: Double = 1.0, flip: Boolean = false) {
        val ux = bx - ax; val uy = by - ay; val uz = bz - az; val vx = cx - ax; val vy = cy - ay; val vz = cz - az
        var nx = uy * vz - uz * vy; var ny = uz * vx - ux * vz; var nz = ux * vy - uy * vx
        val l = sqrt(nx * nx + ny * ny + nz * nz).let { if (it < 1e-12) 1.0 else it }
        nx /= l; ny /= l; nz /= l
        if (flip) { nx = -nx; ny = -ny; nz = -nz }
        for ((x, y, z, sh) in listOf(listOf(ax, ay, az, sa), listOf(bx, by, bz, sb), listOf(cx, cy, cz, sc))) {
            p.add(x.toFloat()); p.add(y.toFloat()); p.add(z.toFloat()); n.add(nx.toFloat()); n.add(ny.toFloat()); n.add(nz.toFloat()); s.add(sh.toFloat())
        }
    }
    /** Quad a-b-c-d (sens trigonométrique vu de la normale). */
    fun quad(a: DoubleArray, b: DoubleArray, c: DoubleArray, d: DoubleArray, sa: Double = 1.0, sb: Double = 1.0, sc: Double = 1.0, sd: Double = 1.0) {
        tri(a[0], a[1], a[2], b[0], b[1], b[2], c[0], c[1], c[2], sa, sb, sc); tri(a[0], a[1], a[2], c[0], c[1], c[2], d[0], d[1], d[2], sa, sc, sd)
    }
    fun build() = MeshData(p.toFloatArray(), n.toFloatArray(), s.toFloatArray())
}

private fun v(x: Double, y: Double, z: Double) = doubleArrayOf(x, y, z)

private fun boxInto(b: MeshBuilder, w: Double, h: Double, d: Double, y0: Double, shLo: Double = 1.0, shHi: Double = 1.0) {
    val x = w / 2; val z = d / 2; val ya = y0 - h / 2 + h / 2; val yb = y0 + h
    val yl = ya; val yh = yb
    // y0 = bas
    val a = v(-x, yl, -z); val bq = v(x, yl, -z); val c = v(x, yl, z); val dd = v(-x, yl, z)
    val e = v(-x, yh, -z); val f = v(x, yh, -z); val g = v(x, yh, z); val hh = v(-x, yh, z)
    b.quad(dd, c, bq, a, shLo, shLo, shLo, shLo)
    b.quad(e, f, g, hh, shHi, shHi, shHi, shHi)
    b.quad(a, bq, f, e, shLo, shLo, shHi, shHi); b.quad(bq, c, g, f, shLo, shLo, shHi, shHi)
    b.quad(c, dd, hh, g, shLo, shLo, shHi, shHi); b.quad(dd, a, e, hh, shLo, shLo, shHi, shHi)
}

private fun cylInto(b: MeshBuilder, rt: Double, rb: Double, y0: Double, h: Double, seg: Int, shLo: Double = 1.0, shHi: Double = 1.0, caps: Boolean = true) {
    for (i in 0 until seg) {
        val a0 = i * 2 * PI / seg; val a1 = (i + 1) * 2 * PI / seg
        val b0 = v(cos(a0) * rb, y0, sin(a0) * rb); val b1 = v(cos(a1) * rb, y0, sin(a1) * rb)
        val t0 = v(cos(a0) * rt, y0 + h, sin(a0) * rt); val t1 = v(cos(a1) * rt, y0 + h, sin(a1) * rt)
        b.quad(b1, b0, t0, t1, shLo, shLo, shHi, shHi)
        if (caps) {
            if (rt > 1e-9) b.tri(0.0, y0 + h, 0.0, t1[0], t1[1], t1[2], t0[0], t0[1], t0[2], shHi, shHi, shHi)
            if (rb > 1e-9) b.tri(0.0, y0, 0.0, b0[0], b0[1], b0[2], b1[0], b1[1], b1[2], shLo, shLo, shLo)
        }
    }
}

private fun icoInto(b: MeshBuilder, detail: Int, lump: Boolean) {
    val t = (1 + sqrt(5.0)) / 2
    var vs = listOf(v(-1.0, t, 0.0), v(1.0, t, 0.0), v(-1.0, -t, 0.0), v(1.0, -t, 0.0), v(0.0, -1.0, t), v(0.0, 1.0, t), v(0.0, -1.0, -t), v(0.0, 1.0, -t), v(t, 0.0, -1.0), v(t, 0.0, 1.0), v(-t, 0.0, -1.0), v(-t, 0.0, 1.0))
        .map { val l = sqrt(it[0] * it[0] + it[1] * it[1] + it[2] * it[2]); v(it[0] / l, it[1] / l, it[2] / l) }
    var faces = listOf(intArrayOf(0, 11, 5), intArrayOf(0, 5, 1), intArrayOf(0, 1, 7), intArrayOf(0, 7, 10), intArrayOf(0, 10, 11), intArrayOf(1, 5, 9), intArrayOf(5, 11, 4), intArrayOf(11, 10, 2), intArrayOf(10, 7, 6), intArrayOf(7, 1, 8),
        intArrayOf(3, 9, 4), intArrayOf(3, 4, 2), intArrayOf(3, 2, 6), intArrayOf(3, 6, 8), intArrayOf(3, 8, 9), intArrayOf(4, 9, 5), intArrayOf(2, 4, 11), intArrayOf(6, 2, 10), intArrayOf(8, 6, 7), intArrayOf(9, 8, 1))
    val list = ArrayList(vs)
    repeat(detail) {
        val cache = HashMap<Long, Int>()
        fun mid(a: Int, c: Int): Int {
            val k = min(a, c).toLong() * 100000 + max(a, c)
            return cache.getOrPut(k) { val m = v((list[a][0] + list[c][0]) / 2, (list[a][1] + list[c][1]) / 2, (list[a][2] + list[c][2]) / 2); val l = sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]); list.add(v(m[0] / l, m[1] / l, m[2] / l)); list.size - 1 }
        }
        val nf = ArrayList<IntArray>()
        for (f in faces) { val a = mid(f[0], f[1]); val bb = mid(f[1], f[2]); val c = mid(f[2], f[0]); nf.add(intArrayOf(f[0], a, c)); nf.add(intArrayOf(f[1], bb, a)); nf.add(intArrayOf(f[2], c, bb)); nf.add(intArrayOf(a, bb, c)) }
        faces = nf
    }
    vs = list
    val pts = vs.map { q ->
        if (!lump) q else { val f = 1 + 0.11 * sin(q[0] * 5.1 + q[2] * 3.7) + 0.09 * sin(q[1] * 6.3 - q[0] * 2.9) + 0.07 * sin(q[2] * 8.1 + q[1] * 4.3); v(q[0] * f, q[1] * f, q[2] * f) }
    }
    for (f in faces) { val a = pts[f[0]]; val bb = pts[f[1]]; val c = pts[f[2]]; b.tri(a[0], a[1], a[2], bb[0], bb[1], bb[2], c[0], c[1], c[2], 0.66 + 0.21 * (a[1] + 1), 0.66 + 0.21 * (bb[1] + 1), 0.66 + 0.21 * (c[1] + 1)) }
}

/** Lame (ruban) suivant `path(t)` -> (reach, height) avec largeur `wid(t)`, selon l'azimut `phi` ; double face. */
private fun bladeInto(b: MeshBuilder, phi: Double, segs: Int, path: (Double) -> DoubleArray, wid: (Double) -> Double, ox: Double = 0.0, oz: Double = 0.0) {
    val dx = cos(phi); val dz = sin(phi); val nx = -dz; val nz = dx
    for (i in 0 until segs) {
        val t0 = i.toDouble() / segs; val t1 = (i + 1.0) / segs
        val p0 = path(t0); val p1 = path(t1); val w0 = wid(t0); val w1 = wid(t1)
        val a = v(ox + dx * p0[0] - nx * w0, p0[1], oz + dz * p0[0] - nz * w0); val c = v(ox + dx * p0[0] + nx * w0, p0[1], oz + dz * p0[0] + nz * w0)
        val d = v(ox + dx * p1[0] + nx * w1, p1[1], oz + dz * p1[0] + nz * w1); val e = v(ox + dx * p1[0] - nx * w1, p1[1], oz + dz * p1[0] - nz * w1)
        val s0 = 0.7 + 0.35 * p0[1]; val s1 = 0.7 + 0.35 * p1[1]
        b.quad(a, c, d, e, s0, s0, s1, s1); b.quad(e, d, c, a, s1, s1, s0, s0)
    }
}
private fun frac(k: Int, m: Int) = ((k * 7919 + 13) % m).toDouble() / m

/** Géométrie unité d'une partie de plante (même repère que `portGeometry` du web : base à l'origine, hauteur 1). */
fun partMesh(part: String, detail: Int = 1): MeshData {
    val b = MeshBuilder()
    val lo = detail < 2
    when (part) {
        "trunk" -> cylInto(b, 0.6, 1.0, 0.0, 1.0, 7)
        "branch" -> cylInto(b, 0.1, 1.0, 0.0, 1.0, 5, caps = false)
        "stem" -> cylInto(b, 0.55, 1.0, 0.0, 1.0, 4, 0.7, 1.05, false)
        "culm" -> cylInto(b, 0.62, 1.0, 0.0, 1.0, 6, 0.95, 0.8, false)
        "slat" -> boxInto(b, 1.0, 1.0, 1.0, 0.0)
        "fruit", "flower" -> icoInto(b, 0, false)
        "cone" -> cylInto(b, 0.0, 1.0, 0.0, 1.0, 9, 0.62, 1.08)
        "spike" -> {
            val rings = 5; val seg = 6
            for (j in 0 until rings) for (i in 0 until seg) {
                fun pt(jj: Int, ii: Int): DoubleArray { val y = jj.toDouble() / rings; val r = (0.12 + 0.43 * (1 - y)) * (0.55 + 0.9 * sin(PI * min(1.0, y * 1.15))); val a = ii * 2 * PI / seg; return v(cos(a) * r, y, sin(a) * r) }
                b.quad(pt(j, i + 1), pt(j, i), pt(j + 1, i), pt(j + 1, i + 1))
            }
        }
        "arc" -> {
            val N = if (lo) 8 else 12
            for (i in 0 until N) for (k in 0 until 5) {
                fun pt(ii: Int, kk: Int): DoubleArray { val t = ii.toDouble() / N; val ap = arcPt(t); val r = 0.02 * (1 - 0.7 * t) + 0.004; val a = kk * 2 * PI / 5; return v(ap[0], ap[1] + cos(a) * r, sin(a) * r) }
                b.quad(pt(i, k), pt(i, k + 1), pt(i + 1, k + 1), pt(i + 1, k))
            }
        }
        "plume" -> { val n = if (lo) 7 else 11; for (k in 0 until n) { val th = 0.45 + 0.8 * frac(k + 1, 31); val L = 0.8 + 0.4 * frac(k, 17); bladeInto(b, k * 2.399, 4, { t -> v(sin(th) * L * t, cos(th) * L * t - 0.45 * t * t * L * 0.5, 0.0) }, { t -> 0.07 * sin(PI * min(1.0, t * 1.05)).pow(0.8) + 0.004 }) } }
        "fountain", "upright", "fine" -> {
            val n = if (part == "fine") (if (lo) 22 else 36) else (if (lo) 14 else 22)
            for (k in 0 until n) {
                val az = k * 2.399; val f1 = frac(k + 3, 29); val f2 = frac(k + 7, 41)
                val reach: Double; val hgt: Double; val w0: Double
                if (part == "fountain") { reach = 0.45 + 0.55 * f1; hgt = 0.7 + 0.3 * f2; w0 = 0.05 } else if (part == "upright") { reach = 0.08 + 0.2 * f1; hgt = 0.82 + 0.18 * f2; w0 = 0.045 } else { reach = 0.2 + 0.7 * f1; hgt = 0.5 + 0.5 * f2; w0 = 0.02 }
                val bend = if (part == "upright") 0.3 else 1.0
                bladeInto(b, az, 5, { t -> v(reach * (t * 0.15 + 0.85 * t * t * bend), hgt * (1 - 0.55 * t * t * bend) * t, 0.0) }, { t -> w0 * (1 - t).pow(0.7) + 0.002 }, cos(az) * 0.04, sin(az) * 0.04)
            }
        }
        "frond" -> { val segs = if (lo) 8 else 14; bladeInto(b, 0.0, segs, { t -> arcPt(t).let { v(it[0], it[1], 0.0) } }, { t -> (0.2 * sin(PI * min(1.0, t * 1.05)).pow(0.7) + 0.01) * (if ((t * segs).roundToInt() % 2 != 0) 0.55 else 1.0) }) }
        "leaf" -> bladeInto(b, 0.0, 6, { t -> v(t, 0.4 * t * (1 - 0.95 * t), 0.0) }, { t -> 0.95 * sin(PI * min(1.0, t.pow(0.8))).pow(0.9) + 0.02 })
        "pad" -> { val n = 12; for (i in 0 until n) { val a0 = 0.35 + i * (2 * PI - 0.5) / n; val a1 = 0.35 + (i + 1) * (2 * PI - 0.5) / n; b.tri(0.0, 0.0, 0.0, cos(a1), 0.0, -sin(a1), cos(a0), 0.0, -sin(a0)); b.tri(0.0, 0.0, 0.0, cos(a0), 0.0, -sin(a0), cos(a1), 0.0, -sin(a1)) } }
        "curtain" -> {
            val A = 28; val RN = 5
            fun pt(j: Int, i: Int): DoubleArray { val y = j.toDouble() / RN; val a = i * 2 * PI / A; val rr = (0.5 + 0.5 * (1 - y).pow(0.8)) * (1 + 0.1 * sin(a * 9 + j) + 0.06 * sin(a * 17)); val yy = if (j == 0) y + 0.06 * (0.5 + 0.5 * sin(a * 11) + 0.4 * sin(a * 5 + 1)) else y; return v(cos(a) * rr, yy, sin(a) * rr) }
            for (j in 0 until RN) for (i in 0 until A) { val s0 = 0.7 + 0.4 * (j.toDouble() / RN); val s1 = 0.7 + 0.4 * ((j + 1.0) / RN); b.quad(pt(j, i), pt(j, i + 1), pt(j + 1, i + 1), pt(j + 1, i), s0, s0, s1, s1); b.quad(pt(j + 1, i), pt(j + 1, i + 1), pt(j, i + 1), pt(j, i), s1, s1, s0, s0) }
        }
        "hedgebox" -> boxInto(b, 1.0, 1.0, 1.0, 0.0, 0.7, 1.08)
        "tuft" -> { val n = 9; for (k in 0 until n) { val az = k * 2.399; bladeInto(b, az, 3, { t -> v(0.5 * t * (0.4 + 0.6 * frac(k, 11)), t, 0.0) }, { t -> 0.07 * (1 - t) + 0.004 }) } }
        else -> icoInto(b, detail, true) // crown, mound
    }
    return b.build()
}

// ───────── primitives de structures ─────────

private fun earClip(poly: List<Point>): List<IntArray> {
    val n = poly.size
    if (n < 3) return emptyList()
    val idx = (0 until n).toMutableList()
    if (signedArea(poly) < 0) idx.reverse()
    val out = ArrayList<IntArray>()
    fun cross(a: Point, b: Point, c: Point) = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)
    var guard = 0
    while (idx.size > 3 && guard++ < n * n) {
        var clipped = false
        for (k in idx.indices) {
            val i0 = idx[(k + idx.size - 1) % idx.size]; val i1 = idx[k]; val i2 = idx[(k + 1) % idx.size]
            val a = poly[i0]; val b = poly[i1]; val c = poly[i2]
            if (cross(a, b, c) <= 1e-12) continue
            var inside = false
            for (j in idx) { if (j == i0 || j == i1 || j == i2) continue; val p = poly[j]; if (cross(a, b, p) >= 0 && cross(b, c, p) >= 0 && cross(c, a, p) >= 0) { inside = true; break } }
            if (inside) continue
            out.add(intArrayOf(i0, i1, i2)); idx.removeAt(k); clipped = true; break
        }
        if (!clipped) { out.add(intArrayOf(idx[0], idx[1], idx[2])); idx.removeAt(1) }
    }
    if (idx.size == 3) out.add(intArrayOf(idx[0], idx[1], idx[2]))
    return out
}

/** Triangulation d'un polygone du plan (x, y) posé à la hauteur `y`, normale vers le haut. */
fun flatPolygon(b: MeshBuilder, poly: List<Point>, y: Double, up: Boolean = true) {
    for (t in earClip(poly)) {
        val a = poly[t[0]]; val c = poly[t[1]]; val d = poly[t[2]]
        // (x, y) du plan -> (x, y_haut, z = y) ; ordre choisi pour une normale +y
        if (up) b.tri(a.x, y, a.y, d.x, y, d.y, c.x, y, c.y) else b.tri(a.x, y, a.y, c.x, y, c.y, d.x, y, d.y)
    }
}

private fun extrude(b: MeshBuilder, p: ExtrudeP) {
    val pts = p.outer
    if (pts.size < 3) return
    val o = if (signedArea(pts) >= 0) 1 else -1
    val hole = p.hole?.takeIf { it.size == pts.size }
    if (p.depth > 0) {
        for (i in pts.indices) {
            val a = pts[i]; val c = pts[(i + 1) % pts.size]
            if (o > 0) b.quad(v(a.x, 0.0, a.y), v(c.x, 0.0, c.y), v(c.x, p.depth, c.y), v(a.x, p.depth, a.y)) else b.quad(v(c.x, 0.0, c.y), v(a.x, 0.0, a.y), v(a.x, p.depth, a.y), v(c.x, p.depth, c.y))
        }
        if (hole != null) for (i in hole.indices) {
            val a = hole[i]; val c = hole[(i + 1) % hole.size]
            if (o > 0) b.quad(v(c.x, 0.0, c.y), v(a.x, 0.0, a.y), v(a.x, p.depth, a.y), v(c.x, p.depth, c.y)) else b.quad(v(a.x, 0.0, a.y), v(c.x, 0.0, c.y), v(c.x, p.depth, c.y), v(a.x, p.depth, a.y))
        }
    }
    val top = p.depth
    if (hole != null) {
        for (i in pts.indices) { val j = (i + 1) % pts.size; val a = pts[i]; val c = pts[j]; val ha = hole[i]; val hc = hole[j]; b.quad(v(a.x, top, a.y), v(ha.x, top, ha.y), v(hc.x, top, hc.y), v(c.x, top, c.y)) }
        // le sens des quads est corrigé pour une normale vers le haut
    } else flatPolygon(b, pts, top)
}

private fun gableSlopes(b: MeshBuilder, w: Double, d: Double, h: Double) {
    val hw = w / 2; val hd = d / 2
    b.tri(-hw, 0.0, hd, hw, 0.0, hd, hw, h, 0.0, 0.8, 0.8, 1.0); b.tri(-hw, 0.0, hd, hw, h, 0.0, -hw, h, 0.0, 0.8, 1.0, 1.0)
    b.tri(hw, 0.0, -hd, -hw, 0.0, -hd, -hw, h, 0.0, 0.8, 0.8, 1.0); b.tri(hw, 0.0, -hd, -hw, h, 0.0, hw, h, 0.0, 0.8, 1.0, 1.0)
}
private fun gableEnds(b: MeshBuilder, w: Double, d: Double, h: Double) {
    val hw = w / 2; val hd = d / 2
    b.tri(hw, 0.0, hd, hw, 0.0, -hd, hw, h, 0.0); b.tri(-hw, 0.0, -hd, -hw, 0.0, hd, -hw, h, 0.0)
}

/** Maillage d'une primitive (centrée à l'origine local ; `ExtrudeP` : repère monde du plan). */
fun primMesh(p: Prim): MeshData {
    val b = MeshBuilder()
    when (p) {
        is BoxP -> { val m = MeshBuilder(); boxInto(m, p.w, p.h, p.d, -p.h / 2); return m.build() }
        is CylP -> cylInto(b, p.rt, p.rb, -p.h / 2, p.h, max(6, p.seg))
        is ConeP -> cylInto(b, 0.0, p.r, -p.h / 2, p.h, max(3, p.seg))
        is SphereP -> { icoInto(b, 1, false); val m = b.build(); return MeshData(FloatArray(m.positions.size) { (m.positions[it] * p.r).toFloat() }, m.normals, m.shade) }
        is ExtrudeP -> extrude(b, p)
        is GableSlopesP -> gableSlopes(b, p.w, p.d, p.h)
        is GableEndsP -> gableEnds(b, p.w, p.d, p.h)
    }
    return b.build()
}

package fr.jardin.core.gl

import fr.jardin.core.*
import kotlin.math.*

// Port de jardin/gl-worker-core.js : émission des instances (matrices 4x4 colonne-major + teinte) par port de plante.

/** Instances d'une partie (tronc, houppier, fleur...) d'une essence. */
class InstanceGroup(val plantId: String, val part: String, val n: Int, val matrices: FloatArray, val tints: FloatArray)

internal class Groupes {
    private class G(val plantId: String, val part: String) { val m = ArrayList<Double>(); val t = ArrayList<Double>() }
    private val map = LinkedHashMap<String, G>()
    fun push(plantId: String, part: String, tint: Double, tx: Double, ty: Double, tz: Double, ry: Double, rz: Double, sx: Double, sy: Double, sz: Double) {
        val g = map.getOrPut("$plantId|$part") { G(plantId, part) }
        val ca = cos(ry); val sa = sin(ry); val cb = cos(rz); val sb = sin(rz)
        val a = doubleArrayOf(ca * cb * sx, sb * sx, -sa * cb * sx, 0.0, -ca * sb * sy, cb * sy, sa * sb * sy, 0.0, sa * sz, 0.0, ca * sz, 0.0, tx, ty, tz, 1.0)
        for (v in a) g.m.add(v)
        g.t.add(tint)
    }
    fun finish(): List<InstanceGroup> = map.values.filter { it.t.isNotEmpty() }.map { g ->
        InstanceGroup(g.plantId, g.part, g.t.size, FloatArray(g.m.size) { g.m[it].toFloat() }, FloatArray(g.t.size) { g.t[it].toFloat() })
    }
}

private const val TAU = PI * 2
private val TREE_FAMILIES = setOf("round", "fruit", "spreading", "column", "cone", "weeping", "vase", "umbrella", "palm")
private fun f32(v: Double) = v.toFloat().toDouble()

/** Arc de tige : monte puis retombe. */
fun arcPt(t: Double): DoubleArray = doubleArrayOf(2 * (1 - t) * t * 0.1 + t * t, 3.2 * t - 2.7 * t * t)

private fun emitPlant(G: Groupes, rec: Placed, plant: GlPlant, age0: Double, density: Double) {
    val x = rec.x; val z = rec.y; val rot = rec.rot; val aux = rec.aux
    val age = if (plant.fixed) 1.0 else age0
    val rng0 = Mulberry32(floor(rec.seed * 4294967295.0).toLong() + 1)
    val rng = { rng0.next() }
    val kind = kindOf(plant)
    val hab = plant.habit ?: plant.habitId
    val fam = FAMILY[hab] ?: (if (kind == "tree") "round" else "dome")
    val hf = heightFactor(age); val wf = widthFactor(age)
    val regular = fam == "hedge"
    val H = max(0.05, plant.heightAdult * hf * (if (regular) 1.0 else 0.92 + rng() * 0.16))
    val W = max(0.1, plant.widthAdult * wf * (0.92 + rng() * 0.16))
    val R = W / 2
    val id = plant.id
    fun tint() = 0.82 + rng() * 0.3
    val hasBloom = plant.bloom.isNotEmpty() && plant.flowerColor != null
    fun nFlowers(base: Double) = if (hasBloom) max(1, jsRound(base * density).toInt()) else 0
    val dens = min(1.0, 0.45 + 0.55 * density)
    fun cnt(n: Double, lo: Int = 1) = max(lo, jsRound(n * dens).toInt())
    val fs = clampD(W * 0.028, 0.035, 0.1)
    fun push(part: String, t: Double, px: Double, py: Double, pz: Double, ry: Double, rz: Double, sx: Double, sy: Double, sz: Double) = G.push(id, part, t, px, py, pz, ry, rz, sx, sy, sz)
    fun blob(px: Double, py: Double, pz: Double, rx: Double, ry_: Double, rz_: Double, t: Double = tint()) = push("crown", t, px, py, pz, rng() * 6.28, 0.0, rx, ry_, rz_)
    fun br(px: Double, py: Double, pz: Double, phi: Double, tilt: Double, len: Double, th: Double, part: String = "branch") = push(part, 1.0, px, py, pz, PI - phi, tilt, th, len, th)
    fun tip(px: Double, py: Double, pz: Double, phi: Double, tilt: Double, len: Double) = doubleArrayOf(px + cos(phi) * sin(tilt) * len, py + cos(tilt) * len, pz + sin(phi) * sin(tilt) * len)
    fun pointOnCrown(rx: Double, ry: Double, rz: Double): DoubleArray {
        val th = rng() * TAU
        val ph = acos(clampD(1 - rng() * 1.45, -1.0, 1.0))
        return doubleArrayOf(sin(ph) * cos(th) * rx, cos(ph) * ry, sin(ph) * sin(th) * rz)
    }
    fun flowersOnCrown(cy: Double, rx: Double, ry_: Double, rz_: Double, n: Int, part: String = "flower", k: Double = 1.0) {
        for (i in 0 until n) { val p = pointOnCrown(rx, ry_, rz_); push(part, 1.0, x + p[0], cy + p[1], z + p[2], 0.0, 0.0, fs * k, fs * k, fs * k) }
    }

    if (fam in TREE_FAMILIES) {
        val tf = mapOf("round" to 0.38, "fruit" to 0.3, "spreading" to 0.3, "column" to 0.12, "cone" to 0.1, "weeping" to 0.38, "umbrella" to 0.55, "vase" to 0.22, "palm" to 0.72)[fam]!!
        val trunkH = H * tf
        val r = clampD(0.03 * H + 0.012 * W, 0.04, 0.55) * (0.85 + rng() * 0.3)
        if (fam == "cone") {
            val tiers = if (hab == "shrub-conical") 3 else 4
            if (hab != "shrub-conical") push("trunk", 1.0, x, 0.0, z, rot, 0.0, r, H * 0.16, r)
            for (k in 0 until tiers) {
                val s = 1 - 0.8 * (k.toDouble() / tiers) * (k.toDouble() / tiers) - 0.12 * k
                val sc = R * max(0.2, s) * (0.94 + rng() * 0.1)
                push("cone", tint() * 0.82, x, H * (0.04 + (0.8 / tiers) * k), z, rng() * 6.28, 0.0, sc, H * (0.9 / tiers + 0.18), sc)
            }
        } else if (fam == "column") {
            if (hab == "tree-columnar") push("trunk", 1.0, x, 0.0, z, rot, 0.0, r, trunkH * 1.2, r)
            val n = 6; val b0 = if (hab == "tree-columnar") trunkH * 0.5 else H * 0.02
            for (k in 0 until n) {
                val t = k.toDouble() / n; val sc = R * (0.95 - 0.45 * t * t) * (0.94 + rng() * 0.1)
                push("cone", tint() * 0.8, x + (rng() - 0.5) * R * 0.1, b0 + (H - b0) * t * 0.9, z + (rng() - 0.5) * R * 0.1, rng() * 6.28, 0.0, sc, (H - b0) * 0.32, sc)
            }
        } else if (fam == "palm") {
            val L = clampD(H * 0.32, 0.6, 2.8); val top = H - L * 0.42
            push("trunk", 1.0, x, 0.0, z, rot, 0.0, clampD(0.03 * H, 0.05, 0.22), top, clampD(0.03 * H, 0.05, 0.22))
            val nf = cnt(11.0, 6)
            for (k in 0 until nf) {
                val phi = (k.toDouble() / nf) * TAU + rng() * 0.4; val lo = k % 3 == 0
                push("frond", tint(), x, top - (if (lo) L * 0.1 else 0.0), z, -phi, if (lo) -0.35 else 0.0, L * (0.85 + rng() * 0.3), L * (if (lo) 0.8 else 1.0), L * (0.9 + rng() * 0.2))
            }
        } else {
            push("trunk", 1.0, x, 0.0, z, rot, 0.0, r, trunkH * 1.08, r)
            val base = trunkH * 0.78; val ch = H - base
            var cy = base + ch * 0.55; var crx = R; var cry = ch * 0.5
            if (fam == "round" || fam == "fruit") {
                blob(x, base + ch * 0.52, z, R * 0.82, ch * 0.5, R * 0.82); blob(x, base + ch * 0.8, z, R * 0.52, ch * 0.28, R * 0.52)
                for (k in 0 until 5) { val a = (k / 5.0) * TAU + rng() * 0.8; val d = R * (0.42 + rng() * 0.12); blob(x + cos(a) * d, base + ch * (0.3 + rng() * 0.25), z + sin(a) * d, R * (0.5 + rng() * 0.14), ch * (0.3 + rng() * 0.1), R * (0.5 + rng() * 0.14)) }
            } else if (fam == "spreading") {
                blob(x, base + ch * 0.5, z, R * 0.95, ch * 0.34, R * 0.95); blob(x, base + ch * 0.74, z, R * 0.6, ch * 0.22, R * 0.6)
                for (k in 0 until 6) { val a = (k / 6.0) * TAU + rng() * 0.6; val d = R * (0.58 + rng() * 0.15); blob(x + cos(a) * d, base + ch * (0.36 + rng() * 0.2), z + sin(a) * d, R * (0.42 + rng() * 0.12), ch * (0.2 + rng() * 0.08), R * (0.42 + rng() * 0.12)) }
                cry = ch * 0.34
            } else if (fam == "umbrella") {
                for (k in 0 until 3) { val a = (k / 3.0) * TAU + rng(); val d = R * 0.35; blob(x + cos(a) * d, H * (0.86 + 0.03 * k) - ch * 0.08, z + sin(a) * d, R * (0.62 + rng() * 0.1), ch * 0.17, R * (0.62 + rng() * 0.1)) }
                blob(x, H * 0.9, z, R * 0.7, ch * 0.16, R * 0.7); cy = H * 0.86; cry = ch * 0.2
                val sway = (rng() - 0.5) * 0.5
                push("trunk", 1.0, x, trunkH * 0.5, z, rot + 1.5, sway, r * 0.9, trunkH * 0.6, r * 0.9)
            } else if (fam == "vase") {
                val nb = 6
                for (k in 0 until nb) {
                    val a = (k.toDouble() / nb) * TAU + rng() * 0.4; val tl = 0.45 + rng() * 0.25
                    br(x, trunkH * 0.85, z, a, tl, ch * 0.95, r * 0.28)
                    val t0 = tip(x, trunkH * 0.85, z, a, tl, ch * 0.85)
                    blob(t0[0], t0[1], t0[2], R * (0.4 + rng() * 0.1), ch * 0.26, R * (0.4 + rng() * 0.1))
                }
                blob(x, base + ch * 0.72, z, R * 0.32, ch * 0.2, R * 0.32); cy = base + ch * 0.7; crx = R * 0.9
            } else if (fam == "weeping") {
                blob(x, base + ch * 0.74, z, R * 0.72, ch * 0.24, R * 0.72); blob(x, base + ch * 0.9, z, R * 0.4, ch * 0.12, R * 0.4)
                push("curtain", tint(), x, 0.04, z, rng() * 6.28, 0.0, R * 1.0, (base + ch * 0.8) * 0.97, R * 1.0)
                push("curtain", tint(), x, 0.1, z, rng() * 6.28, 0.0, R * 0.82, (base + ch * 0.62) * 0.95, R * 0.82)
                for (k in 0 until 14) { val a = (k / 14.0) * TAU + rng() * 0.3; push("branch", 1.0, x + cos(a) * R * 0.5, base + ch * 0.78, z + sin(a) * R * 0.5, PI - a, PI - 0.12 - rng() * 0.2, r * 0.12, (base + ch * 0.7) * (0.7 + rng() * 0.3), r * 0.12) }
                cy = base + ch * 0.74; cry = ch * 0.24
            }
            if (fam != "weeping" && fam != "umbrella" && fam != "vase") {
                for (k in 0 until 11) { val a = (k / 11.0) * TAU + rng(); br(x, trunkH * (0.78 + rng() * 0.22), z, a, (if (fam == "spreading") 1.0 else 0.5) + rng() * 0.5, ch * (0.5 + rng() * 0.35), r * 0.3) }
            } else if (fam == "umbrella") {
                for (k in 0 until 7) { val a = (k / 7.0) * TAU + rng(); br(x, trunkH * 0.95, z, a, 1.05 + rng() * 0.2, R * (0.8 + rng() * 0.3), r * 0.26) }
            }
            if (fam != "vase" && fam != "weeping") for (k in 0 until 12) { val a = rng() * TAU; br(x + cos(a) * R * 0.25, base + ch * (0.25 + rng() * 0.3), z + sin(a) * R * 0.25, a, 0.7 + rng() * 0.6, ch * (0.22 + rng() * 0.2), r * 0.11) }
            val nf = nFlowers(if (fam == "fruit") 22.0 else 16.0)
            flowersOnCrown(cy, crx * 0.88, cry, crx * 0.88, nf, "flower", 1.1)
            if (plant.category == "fruit") flowersOnCrown(cy, crx * 0.85, cry * 0.9, crx * 0.85, max(4, jsRound(14 * density).toInt()), "fruit", 1.35)
        }
        return
    }

    when (fam) {
        "bamboo" -> {
            val n = clampD(jsRound((if (plant.stems != 0) plant.stems else 30) * 0.4 * dens), 6.0, 34.0).toInt()
            val rC = clampD(0.011 + 0.0045 * H, 0.008, 0.04)
            push("crown", tint() * 1.05, x, H * 0.07, z, rng() * 6.28, 0.0, R * 0.7, H * 0.08, R * 0.7)
            val ps = clampD(0.26 + 0.045 * H, 0.22, 0.6)
            for (k in 0 until n) {
                val phi = rng() * TAU; val d = sqrt(rng()) * R * 0.5
                val px = x + cos(phi) * d; val pz = z + sin(phi) * d
                val Hc = H * (0.72 + 0.28 * rng()); val t1 = 0.04 + rng() * 0.08; val t2 = t1 + 0.1 + rng() * 0.18; val rr = rC * (0.8 + rng() * 0.4)
                val L1 = Hc * 0.6; val L2 = Hc * 0.42
                br(px, 0.0, pz, phi, t1, L1, rr, "culm")
                val m = tip(px, 0.0, pz, phi, t1, L1)
                br(m[0], m[1], m[2], phi, t2, L2, rr * 0.75, "culm")
                for (q in 0 until 3) {
                    val tt = 0.55 + 0.22 * q; val qq = tip(m[0], m[1], m[2], phi, t2, L2 * tt)
                    push("plume", tint(), qq[0], qq[1], qq[2], rng() * 6.28, 0.0, ps * (1.15 - 0.2 * q), ps * 0.9, ps * (1.15 - 0.2 * q))
                }
            }
        }
        "hedge" -> {
            val seg = if (aux > 0) aux else hedgeSeg(plant); val Wd = max(0.3, plant.widthAdult * wf)
            push("hedgebox", tint(), x, 0.0, z, -rot, 0.0, seg * 1.7, H, Wd)
            for (k in 0 until 5) br(x + (rng() - 0.5) * seg * 0.6, 0.0, z + (rng() - 0.5) * Wd * 0.4, rng() * TAU, 0.08 + rng() * 0.18, H * 0.9, 0.012 + 0.008 * H)
            val n = nFlowers(8.0)
            for (k in 0 until n) push("flower", 1.0, x + cos(rot) * (rng() - 0.5) * seg, H * (0.55 + rng() * 0.45), z + sin(rot) * (rng() - 0.5) * seg, 0.0, 0.0, fs, fs, fs)
        }
        "climber" -> {
            val onWall = aux > 0; val sup = plant.support ?: "trellis"
            val a = rot; val dx = cos(a); val dz = sin(a)
            val Wp = clampD(W * 0.8, 0.8, 3.0); val Hs = if (onWall) min(H, aux * 1.02) else min(H, if (sup == "pergola") 2.3 else 2.4)
            val cover = ArrayList<DoubleArray>()
            if (!onWall) {
                if (sup == "pergola") {
                    val dn = 1.2; val nx = -dz; val nz = dx
                    for (sx in intArrayOf(-1, 1)) for (sn in intArrayOf(-1, 1)) push("trunk", 1.0, x + dx * sx * Wp / 2 + nx * sn * dn / 2, 0.0, z + dz * sx * Wp / 2 + nz * sn * dn / 2, 0.0, 0.0, 0.05, 2.3, 0.05)
                    for (sn in intArrayOf(-1, 1)) push("slat", 1.0, x - dx * Wp / 2 + nx * sn * dn / 2, 2.3, z - dz * Wp / 2 + nz * sn * dn / 2, -a, -PI / 2, 0.06, Wp, 0.1)
                    for (k in 0 until 5) { val u = -Wp / 2 + (Wp * (k + 0.5)) / 5; push("slat", 1.0, x + dx * u - nx * dn / 2, 2.36, z + dz * u - nz * dn / 2, -(a + PI / 2), -PI / 2, 0.04, dn, 0.06) }
                    for (k in 0 until cnt(14.0, 8)) cover.add(doubleArrayOf(x + dx * (rng() - 0.5) * Wp + nx * (rng() - 0.5) * dn, 2.3 + 0.12 + rng() * 0.1, z + dz * (rng() - 0.5) * Wp + nz * (rng() - 0.5) * dn))
                    for (k in 0 until cnt(6.0, 3)) { val sx = if (k % 2 != 0) 1 else -1; cover.add(doubleArrayOf(x + dx * sx * Wp / 2, 0.5 + rng() * 1.6, z + dz * sx * Wp / 2)) }
                } else if (sup == "tripod") {
                    val Ht = min(H, 2.0); val tl = atan(0.35 / Ht)
                    for (k in 0 until 3) {
                        val phi = rot + (k / 3.0) * TAU; val bx = x + cos(phi) * 0.35; val bz = z + sin(phi) * 0.35
                        br(bx, 0.0, bz, phi + PI, tl, Ht / cos(tl), 0.014, "trunk")
                        for (q in 0 until cnt(6.0, 3)) { val t = 0.15 + rng() * 0.8; cover.add(doubleArrayOf(bx + (x - bx) * t, Ht * t, bz + (z - bz) * t)) }
                    }
                } else {
                    for (s in intArrayOf(-1, 1)) push("trunk", 1.0, x + dx * s * Wp / 2, 0.0, z + dz * s * Wp / 2, 0.0, 0.0, 0.03, Hs + 0.1, 0.03)
                    for (k in 0 until 5) push("slat", 1.0, x + dx * (-Wp / 2 + (Wp * (k + 0.5)) / 5), 0.0, z + dz * (-Wp / 2 + (Wp * (k + 0.5)) / 5), -a, 0.0, 0.02, Hs, 0.012)
                    for (k in 1..4) push("slat", 1.0, x - dx * Wp / 2, (Hs * k) / 5, z - dz * Wp / 2, -a, -PI / 2, 0.02, Wp, 0.012)
                }
            }
            if (cover.isEmpty()) {
                val nb = cnt(clampD(jsRound(Wp * Hs * 12), 14.0, 80.0), 8)
                for (k in 0 until nb) { val u = (rng() - 0.5) * Wp; val v = Hs * (0.1 + 0.9 * sqrt(rng())); cover.add(doubleArrayOf(x + dx * u, v, z + dz * u)) }
            }
            val ns = clampD((if (plant.stems != 0) plant.stems else 3).toDouble(), 2.0, 6.0).toInt()
            for (k in 0 until ns) {
                var px = x + dx * (rng() - 0.5) * Wp * 0.6; var pz = z + dz * (rng() - 0.5) * Wp * 0.6; var py = 0.0
                val segN = 3; val sl = min(Hs, 2.6) / segN
                for (q in 0 until segN) { val lean = (rng() - 0.5) * 0.5; push("branch", 1.0, px, py, pz, -a, lean, 0.013, sl * 1.05, 0.013); px += dx * sin(lean) * -sl; pz += dz * sin(lean) * -sl; py += cos(lean) * sl }
            }
            val flat = if (onWall || sup == "trellis" || sup == "wall") 0.12 else 0.22
            for (c in cover) blob(c[0], c[1], c[2], 0.16 + rng() * 0.1, 0.13 + rng() * 0.08, flat * (0.8 + rng() * 0.5))
            val nf = nFlowers(12.0)
            for (k in 0 until nf) { val c = cover[floor(rng() * cover.size).toInt()]; push("flower", 1.0, c[0], c[1] + 0.06, c[2], 0.0, 0.0, fs * 1.2, fs * 1.2, fs * 1.2) }
        }
        "tipi" -> {
            val Ht = min(max(H, 1.0), 2.0); val tl = atan(0.3 / Ht); val cover = ArrayList<DoubleArray>()
            for (k in 0 until 3) {
                val phi = rot + (k / 3.0) * TAU; val bx = x + cos(phi) * 0.3; val bz = z + sin(phi) * 0.3
                br(bx, 0.0, bz, phi + PI, tl, Ht / cos(tl), 0.013, "trunk")
                for (q in 0 until cnt(5.0, 3)) { val t = 0.12 + rng() * 0.85; cover.add(doubleArrayOf(bx + (x - bx) * t, Ht * t, bz + (z - bz) * t)) }
            }
            for (c in cover) blob(c[0], c[1], c[2], 0.13 + rng() * 0.08, 0.11 + rng() * 0.07, 0.11 + rng() * 0.07)
            val n = nFlowers(6.0)
            for (k in 0 until n) { val c = cover[floor(rng() * cover.size).toInt()]; push("fruit", 1.0, c[0], c[1] - 0.05, c[2], 0.0, 0.0, 0.045, 0.045, 0.045) }
        }
        "arching" -> {
            val n = clampD(jsRound((if (plant.stems != 0) plant.stems else 10) * 0.5 * dens), 5.0, 12.0).toInt(); val s = max(0.3, (H + R) * 0.6)
            for (k in 0 until n) {
                val phi = (k.toDouble() / n) * TAU + rng() * 0.5; val sc = s * (0.8 + rng() * 0.3)
                push("arc", 1.0, x, 0.0, z, -phi, 0.0, sc, sc, sc)
                for (t in doubleArrayOf(0.45, 0.7, 0.95)) { val ap = arcPt(t); blob(x + cos(phi) * ap[0] * sc, ap[1] * sc, z + sin(phi) * ap[0] * sc, 0.26 * sc, 0.2 * sc, 0.26 * sc) }
            }
            blob(x, H * 0.18, z, R * 0.4, H * 0.18, R * 0.4)
            flowersOnCrown(H * 0.55, R * 0.8, H * 0.35, R * 0.8, nFlowers(12.0))
        }
        "upright" -> {
            val n = clampD(jsRound((if (plant.stems != 0) plant.stems else 8) * 0.8 * dens), 4.0, 12.0).toInt()
            for (k in 0 until n) {
                val phi = rng() * TAU; val tl = 0.08 + rng() * 0.25; val len = H * (0.8 + rng() * 0.2)
                br(x, 0.0, z, phi, tl, len, 0.012 + 0.006 * H)
                if (k % 2 == 0) { val q = tip(x, 0.0, z, phi, tl, len * 0.7); blob(q[0], q[1], q[2], R * 0.34, H * 0.2, R * 0.34) }
            }
            blob(x, H * 0.78, z, R * 0.55, H * 0.2, R * 0.55); blob(x, H * 0.5, z, R * 0.4, H * 0.28, R * 0.4)
            flowersOnCrown(H * 0.7, R * 0.7, H * 0.28, R * 0.7, nFlowers(12.0))
        }
        "dome", "mound", "herb" -> {
            val low = fam != "dome"; val hc = 0.5
            blob(x, H * 0.5, z, R * (if (low) 0.95 else 0.85), H * hc, R * (if (low) 0.95 else 0.85))
            val nb = if (fam == "herb") 4 else 3
            for (k in 0 until nb) { val a = rng() * TAU; val d = R * 0.4; blob(x + cos(a) * d, H * (0.34 + rng() * 0.2), z + sin(a) * d, R * (0.55 + rng() * 0.12), H * (0.32 + rng() * 0.1), R * (0.55 + rng() * 0.12)) }
            if (fam != "mound" || hab == "shrub-mound") for (k in 0 until 6) { val a = (k / 6.0) * TAU + rng(); br(x, 0.0, z, a, 0.18 + rng() * 0.5, H * (0.7 + rng() * 0.3), 0.012 * H + 0.008) }
            if (fam == "herb") { val n = nFlowers(10.0); for (k in 0 until n) { val p = pointOnCrown(R * 0.8, H * 0.46, R * 0.8); push("spike", 1.0, x + p[0], H * 0.52 + p[1], z + p[2], 0.0, 0.0, fs * 0.8, H * 0.28 + 0.05, fs * 0.8) } }
            else flowersOnCrown(H * 0.52, R * 0.9, H * 0.46, R * 0.85, nFlowers(if (low) 10.0 else 12.0))
        }
        "spikes" -> {
            push("tuft", tint(), x, 0.0, z, rot, 0.0, R * 0.9, H * 0.38, R * 0.9)
            val n = clampD(jsRound((if (plant.stems != 0) plant.stems else 5) * dens), 3.0, 12.0).toInt()
            for (k in 0 until n) {
                val phi = rng() * TAU; val d = sqrt(rng()) * R * 0.5; val hh = H * (0.72 + rng() * 0.28); val tl = rng() * 0.08
                br(x + cos(phi) * d, 0.0, z + sin(phi) * d, phi, tl, hh, 0.011, "stem")
                if (hasBloom) { val q = tip(x + cos(phi) * d, 0.0, z + sin(phi) * d, phi, tl, hh); push("spike", 1.0, q[0], q[1] - H * 0.2, q[2], 0.0, 0.0, fs * 1.1, H * 0.22, fs * 1.1) }
            }
        }
        "mat", "creeping" -> {
            val nb = if (fam == "creeping") 3 else 1
            for (k in 0 until nb) { val a = rng() * TAU; val d = if (fam == "creeping") R * 0.45 else 0.0; push("crown", tint(), x + cos(a) * d, H * 0.35, z + sin(a) * d, rng() * 6.28, 0.0, R * (if (fam == "creeping") 0.65 + rng() * 0.2 else 1.0), max(H * 0.5, 0.03), R * (if (fam == "creeping") 0.5 + rng() * 0.2 else 1.0)) }
            val n = nFlowers(if (fam == "creeping") 6.0 else 8.0)
            for (k in 0 until n) { val a = rng() * TAU; val d = sqrt(rng()) * R * 0.8; push("flower", 1.0, x + cos(a) * d, H * 0.7 + 0.01, z + sin(a) * d, 0.0, 0.0, min(fs, 0.06), min(fs, 0.06), min(fs, 0.06)) }
        }
        "clump", "row" -> {
            push("tuft", tint(), x, 0.0, z, rot, 0.0, R, H, R)
            push("tuft", tint(), x + cos(rot) * R * 0.3, 0.0, z + sin(rot) * R * 0.3, rot + 1.1, 0.0, R * 0.72, H * (0.82 + rng() * 0.12), R * 0.72)
            if (fam == "clump") blob(x, H * 0.3, z, R * 0.7, H * 0.28, R * 0.7)
            val n = nFlowers(6.0)
            for (k in 0 until n) { val a = rng() * TAU; val d = sqrt(rng()) * R * 0.55; val s = min(fs * 1.2, 0.09); push("flower", 1.0, x + cos(a) * d, H * (0.78 + rng() * 0.22), z + sin(a) * d, 0.0, 0.0, s, s, s) }
        }
        "fountain", "blades", "fine" -> {
            val part = if (fam == "fountain") "fountain" else if (fam == "blades") "upright" else "fine"
            push(part, tint(), x, 0.0, z, rot, 0.0, R * 1.05, H, R * 1.05)
            push(part, tint(), x + cos(rot) * R * 0.15, 0.0, z + sin(rot) * R * 0.15, rot + 1.9, 0.0, R * 0.8, H * (0.84 + rng() * 0.1), R * 0.8)
            val n = nFlowers(if (fam == "fine") 3.0 else 7.0)
            for (k in 0 until n) {
                val phi = rng() * TAU; val d = if (fam == "blades") R * 0.25 * sqrt(rng()) else R * (0.35 + rng() * 0.4)
                val hh = if (fam == "blades") H * (0.95 + rng() * 0.15) else H * (0.75 + rng() * 0.2)
                push("spike", 1.0, x + cos(phi) * d, hh * (if (fam == "blades") 0.82 else 0.9), z + sin(phi) * d, PI - phi, if (fam == "fountain") 0.5 else 0.1, 0.03, max(0.12, H * 0.22), 0.03)
            }
        }
        "fern" -> {
            val n = cnt(clampD((if (plant.stems != 0) plant.stems else 10).toDouble(), 7.0, 20.0), 6); val L = max(0.3, H * 1.1)
            for (k in 0 until n) { val phi = (k.toDouble() / n) * TAU + rng() * 0.3; val s = L * (0.7 + rng() * 0.4); push("frond", tint(), x, 0.0, z, -phi, -0.15 * (k % 3), s, s * (0.8 + rng() * 0.3), s) }
        }
        "rosette" -> {
            val n = cnt(clampD((if (plant.stems != 0) plant.stems else 12).toDouble(), 7.0, 20.0), 6); val L = max(0.2, min(R * 1.05, H * 1.9))
            for (k in 0 until n) { val phi = (k.toDouble() / n) * TAU * 1.6 + rng() * 0.4; val s = L * (0.6 + 0.4 * (if (k % 3 == 0) 1.0 else rng())); push("leaf", tint(), x, 0.02 * k / n, z, -phi, -(0.25 + 0.5 * (1 - k.toDouble() / n)), s, s, s) }
            if (hasBloom) for (k in 0 until 3) { val phi = rng() * TAU; br(x, 0.0, z, phi, 0.05, H * 1.7, 0.01, "stem"); val q = tip(x, 0.0, z, phi, 0.05, H * 1.7); push("spike", 1.0, q[0], q[1] - 0.1, q[2], 0.0, 0.0, fs, 0.2, fs) }
        }
        "bulbspike", "bulbclump" -> {
            push("tuft", tint(), x, 0.0, z, rot, 0.0, max(R, 0.07), H * (if (fam == "bulbspike") 0.4 else 0.55), max(R, 0.07))
            val n = clampD(jsRound((if (plant.stems != 0) plant.stems else 4) * (if (fam == "bulbclump") 0.5 else 1.0) * dens), 1.0, 10.0).toInt()
            for (k in 0 until n) {
                val phi = rng() * TAU; val d = sqrt(rng()) * R * 0.6; val hh = H * (0.75 + rng() * 0.25)
                br(x + cos(phi) * d, 0.0, z + sin(phi) * d, phi, rng() * 0.06, hh, 0.01, "stem")
                if (hasBloom) { if (fam == "bulbspike") push("spike", 1.0, x + cos(phi) * d, hh * 0.78, z + sin(phi) * d, 0.0, 0.0, fs * 1.3, hh * 0.24, fs * 1.3) else push("flower", 1.0, x + cos(phi) * d, hh, z + sin(phi) * d, 0.0, 0.0, fs * 1.4, fs * 1.4, fs * 1.4) }
            }
        }
        "floating" -> {
            val n = cnt(clampD(jsRound(W / 0.28), 3.0, 10.0), 3)
            for (k in 0 until n) { val a = rng() * TAU; val d = sqrt(rng()) * R * 0.85; val s = 0.13 + rng() * 0.12; push("pad", tint(), x + cos(a) * d, 0.075 + k * 0.0006, z + sin(a) * d, rng() * 6.28, 0.0, s, s, s) }
            val n2 = nFlowers(2.0)
            for (k in 0 until n2) { val a = rng() * TAU; val d = rng() * R * 0.5; push("flower", 1.0, x + cos(a) * d, 0.1, z + sin(a) * d, 0.0, 0.0, 0.07, 0.04, 0.07) }
        }
        "reed" -> {
            push("upright", tint(), x, 0.0, z, rot, 0.0, R, H * 0.8, R)
            val n = clampD(jsRound((if (plant.stems != 0) plant.stems else 20) * 0.5 * dens), 4.0, 24.0).toInt()
            for (k in 0 until n) {
                val phi = rng() * TAU; val d = sqrt(rng()) * R * 0.6; val hh = H * (0.8 + rng() * 0.3)
                br(x + cos(phi) * d, 0.0, z + sin(phi) * d, phi, rng() * 0.12, hh, 0.008, "stem")
                if (hasBloom && k % 2 == 0) push("spike", 1.0, x + cos(phi) * d, hh * 0.88, z + sin(phi) * d, 0.0, 0.0, fs, max(0.12, H * 0.14), fs)
            }
        }
        "lawn" -> { val s = 0.7 + rng() * 0.7; push("tuft", tint(), x, 0.0, z, rot, 0.0, 0.1 * s, 0.16 * s, 0.1 * s) }
        else -> blob(x, H * 0.5, z, R * 0.85, H * 0.5, R * 0.85)
    }
}

/** Résultat d'une tâche : enregistrements de placement et instances groupées. */
class JobResult(val zoneId: String, val placed: List<Placed>, val groups: List<InstanceGroup>, val count: Int)

/** Tâche : zone (ou arbres existants / obstacles) -> placements + instances. `extra` : plants posés d'avance. */
class Job(
    val zoneId: String, val zone: Zone?, val plants: Map<String, GlPlant>, val age: Double, val density: Double,
    val extra: List<Placed> = emptyList(), val walls: List<WallSegment> = emptyList(),
)

fun runJob(job: Job): JobResult {
    val plants = job.plants + ("_lawn" to LAWN_PLANT)
    var list: List<Placed> = emptyList()
    val z = job.zone
    if (z != null) {
        list = placePlants(null, z, { plants[it] }, job.density, job.walls)
        if (z.type == "lawn") list = list + lawnSpots(z, job.density)
    }
    list = list + job.extra
    // les enregistrements passent par un Float32Array côté JS
    val G = Groupes()
    for (r in list) {
        val plant = plants[r.plantId] ?: continue
        val rec = Placed(r.plantId, plant, f32(r.x), f32(r.y), f32(r.rot), f32(r.seed), f32(r.aux))
        emitPlant(G, rec, plant, job.age, job.density)
    }
    return JobResult(job.zoneId, list, G.finish(), list.size)
}

/** Fusionne les groupes de plusieurs tâches (même essence + même partie). */
fun mergeGroups(all: List<List<InstanceGroup>>): List<InstanceGroup> {
    val map = LinkedHashMap<String, MutableList<InstanceGroup>>()
    for (gs in all) for (g in gs) map.getOrPut("${g.plantId}|${g.part}") { ArrayList() }.add(g)
    return map.values.map { l ->
        val n = l.sumOf { it.n }
        val m = FloatArray(n * 16); val t = FloatArray(n)
        var om = 0; var ot = 0
        for (g in l) { g.matrices.copyInto(m, om); om += g.matrices.size; g.tints.copyInto(t, ot); ot += g.tints.size }
        InstanceGroup(l[0].plantId, l[0].part, n, m, t)
    }
}

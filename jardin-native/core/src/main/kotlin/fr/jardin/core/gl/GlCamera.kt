package fr.jardin.core.gl

import kotlin.math.*

// Caméra orbitale (pure) : matrices, projection monde -> écran, rayon de sélection, gestes (tourner, zoom, déplacer).

/** Caméra orbitale autour de `target` (m). Repère : x, y = haut, z. `yaw` 0 = regard vers -z. */
class OrbitCamera(
    var yaw: Double = 0.7, var pitch: Double = 0.62, var distance: Double = 20.0, var tx: Double = 0.0, var ty: Double = 0.5, var tz: Double = 0.0,
    var fovY: Double = 45.0, var aspect: Double = 1.6, var near: Double = 0.2, var far: Double = 800.0,
    var minDistance: Double = 1.5, var maxDistance: Double = 400.0,
) {
    val eye: V3 get() {
        val cp = cos(pitch)
        return V3(tx + sin(yaw) * cp * distance, ty + sin(pitch) * distance, tz + cos(yaw) * cp * distance)
    }

    /** Cadre une scène de rayon `radius` centrée en (cx, cz). */
    fun frame(cx: Double, cz: Double, radius: Double) {
        tx = cx; tz = cz; ty = 0.5; distance = radius * 2.6; minDistance = max(1.5, radius * 0.15); maxDistance = radius * 14
        far = max(800.0, radius * 40); near = max(0.1, radius * 0.01)
    }

    fun orbit(dxPx: Double, dyPx: Double) {
        yaw -= dxPx * 0.0065
        pitch = (pitch + dyPx * 0.0055).coerceIn(0.05, 1.5)
    }
    fun zoom(factor: Double) { distance = (distance / factor).coerceIn(minDistance, maxDistance) }
    /** Déplacement de la cible dans le plan du sol selon l'orientation de la vue. */
    fun pan(dxPx: Double, dyPx: Double, heightPx: Double) {
        val k = 2 * distance * tan(Math.toRadians(fovY) / 2) / max(1.0, heightPx)
        val rx = cos(yaw); val rz = -sin(yaw)       // droite écran
        val fx = -sin(yaw); val fz = -cos(yaw)      // avant (sol)
        tx += (-dxPx * rx + dyPx * fx) * k; tz += (-dxPx * rz + dyPx * fz) * k
    }

    fun view(): DoubleArray {
        val e = eye
        return lookAt(e.x, e.y, e.z, tx, ty, tz)
    }
    fun proj(): DoubleArray = perspective(Math.toRadians(fovY), aspect, near, far)
    fun viewProj(): DoubleArray = M4.mul(proj(), view())

    /** Projection monde -> pixels (origine en haut à gauche). */
    fun project(p: V3, w: Double, h: Double): Projected {
        val m = viewProj()
        val x = m[0] * p.x + m[4] * p.y + m[8] * p.z + m[12]; val y = m[1] * p.x + m[5] * p.y + m[9] * p.z + m[13]
        val wv = m[3] * p.x + m[7] * p.y + m[11] * p.z + m[15]
        if (wv <= 1e-6) return Projected(0.0, 0.0, behind = true, visible = false)
        return Projected((x / wv * 0.5 + 0.5) * w, (1 - (y / wv * 0.5 + 0.5)) * h)
    }

    /** Rayon (origine, direction unitaire) passant par un pixel. */
    fun ray(px: Double, py: Double, w: Double, h: Double): Pair<V3, V3> {
        val ndcX = px / w * 2 - 1; val ndcY = 1 - py / h * 2
        val e = eye
        val fx = tx - e.x; val fy = ty - e.y; val fz = tz - e.z
        val fl = sqrt(fx * fx + fy * fy + fz * fz); val f = V3(fx / fl, fy / fl, fz / fl)
        var rx = f.y * 0 - f.z * 1; var ry = f.z * 0 - f.x * 0; var rz = f.x * 1 - f.y * 0   // f x up(0,1,0)
        rx = -f.z; ry = 0.0; rz = f.x
        val rl = hypot(rx, rz).let { if (it < 1e-9) 1.0 else it }; rx /= rl; rz /= rl
        val ux = ry * f.z - rz * f.y; val uy = rz * f.x - rx * f.z; val uz = rx * f.y - ry * f.x
        val th = tan(Math.toRadians(fovY) / 2)
        var dx = f.x + rx * ndcX * th * aspect + ux * ndcY * th; var dy = f.y + ry * ndcX * th * aspect + uy * ndcY * th; var dz = f.z + rz * ndcX * th * aspect + uz * ndcY * th
        val dl = sqrt(dx * dx + dy * dy + dz * dz); dx /= dl; dy /= dl; dz /= dl
        return e to V3(dx, dy, dz)
    }

    companion object {
        fun lookAt(ex: Double, ey: Double, ez: Double, cx: Double, cy: Double, cz: Double): DoubleArray {
            var fx = cx - ex; var fy = cy - ey; var fz = cz - ez
            val fl = sqrt(fx * fx + fy * fy + fz * fz); fx /= fl; fy /= fl; fz /= fl
            var sx = fy * 0 - fz * 1; var sy = 0.0; var sz = fx * 1 - fy * 0
            sx = -fz; sy = 0.0; sz = fx
            val sl = hypot(sx, sz).let { if (it < 1e-9) 1.0 else it }; sx /= sl; sz /= sl
            val ux = sy * fz - sz * fy; val uy = sz * fx - sx * fz; val uz = sx * fy - sy * fx
            val m = M4.identity()
            m[0] = sx; m[4] = sy; m[8] = sz; m[1] = ux; m[5] = uy; m[9] = uz; m[2] = -fx; m[6] = -fy; m[10] = -fz
            m[12] = -(sx * ex + sy * ey + sz * ez); m[13] = -(ux * ex + uy * ey + uz * ez); m[14] = fx * ex + fy * ey + fz * ez
            return m
        }
        fun perspective(fovY: Double, aspect: Double, near: Double, far: Double): DoubleArray {
            val f = 1 / tan(fovY / 2); val m = DoubleArray(16)
            m[0] = f / aspect; m[5] = f; m[10] = (far + near) / (near - far); m[11] = -1.0; m[14] = 2 * far * near / (near - far)
            return m
        }
        fun ortho(l: Double, r: Double, b: Double, t: Double, n: Double, f: Double): DoubleArray {
            val m = M4.identity(); m[0] = 2 / (r - l); m[5] = 2 / (t - b); m[10] = -2 / (f - n); m[12] = -(r + l) / (r - l); m[13] = -(t + b) / (t - b); m[14] = -(f + n) / (f - n); return m
        }
    }
}

/**
 * Groupe touché par un rayon : chaque groupe est approché par un cylindre vertical (rayon * 0,8, de 0 à sa hauteur) ;
 * retourne le plus proche de l'origine du rayon.
 */
fun pickGroup(groups: List<LabelGroup>, origin: V3, dir: V3): LabelGroup? {
    var best: LabelGroup? = null; var bestT = Double.POSITIVE_INFINITY
    for (g in groups) {
        val r = max(0.15, g.radius * OCCLUDE_RADIUS_RATIO)
        val fx = origin.x - g.anchor.x; val fz = origin.z - g.anchor.z
        val a = dir.x * dir.x + dir.z * dir.z
        var t0: Double; var t1: Double
        if (a < 1e-12) { if (fx * fx + fz * fz > r * r) continue; t0 = 0.0; t1 = 1e9 } else {
            val b = 2 * (fx * dir.x + fz * dir.z); val c = fx * fx + fz * fz - r * r
            val disc = b * b - 4 * a * c
            if (disc < 0) continue
            val s = sqrt(disc); t0 = (-b - s) / (2 * a); t1 = (-b + s) / (2 * a)
        }
        t0 = max(0.0, t0)
        if (t0 > t1) continue
        // intersection avec la tranche 0 <= y <= hauteur
        val h = max(g.heightM, 0.3)
        var lo = t0; var hi = t1
        if (abs(dir.y) < 1e-12) { if (origin.y < 0 || origin.y > h) continue } else {
            val ta = (0 - origin.y) / dir.y; val tb = (h - origin.y) / dir.y
            lo = max(lo, min(ta, tb)); hi = min(hi, max(ta, tb))
        }
        if (lo <= hi && lo < bestT) { bestT = lo; best = g }
    }
    return best
}

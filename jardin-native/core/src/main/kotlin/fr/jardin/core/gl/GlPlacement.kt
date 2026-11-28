package fr.jardin.core.gl

import fr.jardin.core.*
import kotlin.math.*

// Port de jardin/gl-worker-core.js : répartition déterministe des plants et contraintes de port.

/** Plant posé (x, y en m, repère du plan). `aux` : longueur de tronçon de haie / hauteur de mur. */
class Placed(val plantId: String, val plant: GlPlant, var x: Double, var y: Double, var rot: Double, var seed: Double, var aux: Double = 0.0) {
    var clump = false
    var wall: NearWall? = null
}
class NearWall(val x: Double, val y: Double, val nx: Double, val ny: Double, val ang: Double, val h: Double, val dist: Double)

typealias GlLookup = (String) -> GlPlant?

fun spotsInPolygon(poly: List<Point>, n: Int, rows: Boolean = false): List<Point> {
    if (n <= 0 || poly.size < 3) return emptyList()
    val area = polygonArea(poly)
    val c = centroid(poly)
    val inside = if (pointInPolygon(c, poly)) c else null
    if (n == 1) return listOf(inside ?: poly[0])
    val b = bounds(poly)
    var d = sqrt(area / n) * 1.15
    var cand = ArrayList<Point>()
    var it = 0
    while (it < 16 && d > 0.04) {
        cand = ArrayList()
        var row = 0
        var y = b.minY + d / 2
        while (y <= b.maxY) {
            var x = b.minX + d / 2 + (if (!rows && row % 2 != 0) d / 2 else 0.0)
            while (x <= b.maxX) {
                if (pointInPolygon(Point(x, y), poly)) cand.add(Point(x, y))
                x += d
            }
            y += if (rows) d else d * 0.866; row++
        }
        if (cand.size >= n) break
        d *= 0.88; it++
    }
    if (cand.isEmpty()) return if (inside != null) listOf(inside) else emptyList()
    val m = min(n, cand.size)
    return List(m) { i -> cand[jsRound(i.toDouble() * (cand.size - 1) / max(1, m - 1)).toInt()] }
}

fun spotsAlong(points: List<Point>?, n: Int): List<Point> {
    if (points == null || points.size < 2 || n <= 0) return emptyList()
    val seg = ArrayList<Double>(); var total = 0.0
    for (i in 0 until points.size - 1) { val l = hypot(points[i + 1].x - points[i].x, points[i + 1].y - points[i].y); seg.add(l); total += l }
    if (total < 1e-9) return listOf(Point(points[0].x, points[0].y))
    val out = ArrayList<Point>()
    for (k in 0 until n) {
        var t = if (n == 1) total / 2 else total * k / (n - 1)
        var i = 0
        while (i < seg.size - 1 && t > seg[i]) { t -= seg[i]; i++ }
        val f = if (seg[i] > 1e-9) min(1.0, t / seg[i]) else 0.0
        out.add(Point(points[i].x + (points[i + 1].x - points[i].x) * f, points[i].y + (points[i + 1].y - points[i].y) * f))
    }
    return out
}

private fun lineLength(pts: List<Point>): Double { var l = 0.0; for (i in 0 until pts.size - 1) l += hypot(pts[i + 1].x - pts[i].x, pts[i + 1].y - pts[i].y); return l }
private const val MAX_PAR_ESSENCE = 400

fun hedgeSeg(p: GlPlant): Double = max(0.45, (if (p.widthAdult != 0.0) p.widthAdult else 1.0) * 0.78)

fun nearestWall(p: Point, walls: List<WallSegment>, maxD: Double = 3.0): NearWall? {
    var best: NearWall? = null
    for (w in walls) {
        val dx = w.b.x - w.a.x; val dy = w.b.y - w.a.y; val l2 = (dx * dx + dy * dy).let { if (it == 0.0) 1.0 else it }
        val t = clampD(((p.x - w.a.x) * dx + (p.y - w.a.y) * dy) / l2, 0.02, 0.98)
        val qx = w.a.x + dx * t; val qy = w.a.y + dy * t; val d = hypot(p.x - qx, p.y - qy)
        if (d <= maxD && (best == null || d < best.dist)) {
            var nx = p.x - qx; var ny = p.y - qy; val nl = hypot(nx, ny)
            if (nl < 1e-6) { val l = sqrt(l2); nx = -dy / l; ny = dx / l } else { nx /= nl; ny /= nl }
            best = NearWall(qx, qy, nx, ny, atan2(dy, dx), w.h, d)
        }
    }
    return best
}

fun applyPortLayout(list: List<Placed>, poly: List<Point>, walls: List<WallSegment>, line: List<Point>?) {
    val hedges = list.filter { it.plant.habitId == "hedge-clipped" }
    if (hedges.isNotEmpty() && poly.size >= 3) {
        val ax = polyAxis(poly)
        if (line != null && line.size >= 2) {
            val along = spotsAlong(line, hedges.size)
            hedges.forEachIndexed { k, q -> along.getOrNull(k)?.let { q.x = it.x; q.y = it.y } }
            for (q in hedges) {
                var bd = Double.POSITIVE_INFINITY; var ang = ax.ang
                for (i in 0 until line.size - 1) {
                    val dx = line[i + 1].x - line[i].x; val dy = line[i + 1].y - line[i].y; val l2 = (dx * dx + dy * dy).let { if (it == 0.0) 1.0 else it }
                    val t = clampD(((q.x - line[i].x) * dx + (q.y - line[i].y) * dy) / l2, 0.0, 1.0)
                    val d = hypot(q.x - (line[i].x + dx * t), q.y - (line[i].y + dy * t))
                    if (d < bd) { bd = d; ang = atan2(dy, dx) }
                }
                q.rot = ang; q.aux = hedgeSeg(q.plant)
            }
        } else {
            val d = hedges.sumOf { hedgeSeg(it.plant) } / hedges.size * 0.92
            val m = hedges.size; val step = min(d, ax.len / m)
            val pts = hedges.indices.map { k -> Point(ax.cx + ax.ux * (k - (m - 1) / 2.0) * step, ax.cy + ax.uy * (k - (m - 1) / 2.0) * step) }
            if (pts.all { pointInPolygon(it, poly) }) hedges.forEachIndexed { k, q -> q.x = pts[k].x; q.y = pts[k].y; q.rot = ax.ang; q.aux = hedgeSeg(q.plant) }
            else hedges.forEach { q -> q.rot = ax.ang; q.aux = hedgeSeg(q.plant) }
        }
    }
    val bam = list.filter { it.plant.habitId == "bamboo" }
    if (bam.size > 1) {
        val cx = bam.sumOf { it.x } / bam.size; val cy = bam.sumOf { it.y } / bam.size
        for (q in bam) {
            val nx = cx + (q.x - cx) * 0.55; val ny = cy + (q.y - cy) * 0.55
            if (poly.size < 3 || pointInPolygon(Point(nx, ny), poly)) { q.x = nx; q.y = ny }
            q.clump = true
        }
    }
    for (q in list) {
        if (FAMILY[q.plant.habitId] != "climber") continue
        val w = nearestWall(Point(q.x, q.y), walls, 3.0)
        if (w != null) { q.x = w.x + w.nx * 0.22; q.y = w.y + w.ny * 0.22; q.rot = w.ang; q.aux = if (w.h > 0) w.h else 2.0; q.wall = w } else q.aux = 0.0
    }
}

/** `placePlants` : répartition déterministe des plants d'une zone. */
fun placePlants(garden: Garden?, zone: Zone, lookup: GlLookup, density: Double = 1.0, walls: List<WallSegment>? = null): List<Placed> {
    val shape = zone.shape ?: return emptyList()
    val poly = shapePolygon(shape, 32)
    val line = (shape as? LineShape)?.takeIf { it.points.size >= 2 }
    val isLine = line != null
    val area = if (poly.size >= 3) abs(polygonArea(poly)) else 0.0
    val len = if (line != null) lineLength(line.points) else 0.0
    val rng = Mulberry32(hashStr(if (zone.id.isEmpty()) "z" else zone.id))
    class G(val plant: GlPlant, var left: Int)
    val groups = ArrayList<G>()
    for (pl in zone.plantings) {
        var plant = lookup(pl.plantId) ?: continue
        val oh = pl.height?.takeIf { it.isFinite() && it > 0 }; val ow = pl.width?.takeIf { it.isFinite() && it > 0 }
        if (oh != null || ow != null) plant = plant.copy(heightAdult = oh ?: plant.heightAdult, widthAdult = ow ?: plant.widthAdult)
        val kind = kindOf(plant)
        val c = max(1, jsRound((pl.count ?: pl.quantity)?.toDouble()?.takeIf { it != 0.0 } ?: 1.0).toInt())
        var n = min(c, 250)
        if (kind == "lawn") n = 0
        else if (kind == "mound" && plant.heightAdult < 0.4 && plant.category == "groundcover") {
            val w = max(0.3, plant.widthAdult * 0.8)
            val lw = (shape as? LineShape)?.width?.takeIf { it != 0.0 } ?: 1.0
            n = clampD(jsRound((if (isLine) len * lw else area) / (w * w) * density), c.toDouble(), MAX_PAR_ESSENCE.toDouble()).toInt()
        } else if (isLine && plant.category == "hedge") {
            val sp = max(0.4, plant.widthAdult * 0.7)
            n = clampD(ceil(len / sp), c.toDouble(), 250.0).toInt()
        }
        if (n > 0) groups.add(G(plant, n))
    }
    val total = groups.sumOf { it.left }
    if (total == 0) return emptyList()
    val spots = if (isLine) spotsAlong(line!!.points, total) else spotsInPolygon(poly, total, rows = zone.type == "vegetable")
    val seq = ArrayList<Int>()
    val left = groups.map { it.left }.toIntArray()
    while (seq.size < spots.size && left.any { it > 0 }) {
        groups.forEachIndexed { gi, _ -> if (left[gi] > 0 && seq.size < spots.size) { seq.add(gi); left[gi]-- } }
    }
    val jit = if (isLine) 0.08 else 0.18
    val out = ArrayList<Placed>()
    seq.forEachIndexed { i, gi ->
        val plant = groups[gi].plant
        var x = spots[i].x; var y = spots[i].y
        val sp = max(0.3, min(plant.widthAdult, if (plant.spacing != 0.0) plant.spacing else plant.widthAdult))
        val jx = (rng.next() - 0.5) * 2 * jit * sp; val jy = (rng.next() - 0.5) * 2 * jit * sp
        if (zone.type != "vegetable" && (poly.size < 3 || pointInPolygon(Point(x + jx, y + jy), poly) || isLine)) { x += jx; y += jy }
        out.add(Placed(plant.id, plant, x, y, rng.next() * PI * 2, rng.next()))
    }
    applyPortLayout(out, poly, walls ?: wallSegments(garden), line?.points)
    return out
}

/** Touffes de gazon d'une zone pelouse. */
fun lawnSpots(zone: Zone, density: Double): List<Placed> {
    val shape = zone.shape ?: return emptyList()
    val poly = shapePolygon(shape, 32)
    if (poly.size < 3) return emptyList()
    val area = abs(polygonArea(poly))
    val n = clampD(jsRound(area * 2.2 * density), 0.0, 2600.0).toInt()
    if (n == 0) return emptyList()
    val b = bounds(poly)
    val rng = Mulberry32(hashStr("lawn${zone.id}"))
    val out = ArrayList<Placed>()
    var tries = 0
    while (out.size < n && tries < n * 4) {
        val p = Point(b.minX + rng.next() * b.width, b.minY + rng.next() * b.height)
        if (pointInPolygon(p, poly)) out.add(Placed("_lawn", LAWN_PLANT, p.x, p.y, rng.next() * PI * 2, rng.next()))
        tries++
    }
    return out
}

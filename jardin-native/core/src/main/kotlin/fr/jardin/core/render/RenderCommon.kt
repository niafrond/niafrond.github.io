package fr.jardin.core.render

import fr.jardin.core.*
import kotlin.math.*

// Briques communes aux rendus 2D et isométrique (port de jardin/render-common.js), sous forme de primitives.

const val CAT_FONT = "sans"
val FOLIAGE_DEFAULT = mapOf(
    "tree" to "#4f8f3a", "shrub" to "#5b8f3a", "hedge" to "#3f7d34", "fruit" to "#5b9a3f", "climber" to "#6aa84f", "perennial" to "#6aa04a",
    "groundcover" to "#7ab35a", "grass" to "#9bb05a", "bulb" to "#6a9a5a", "aquatic" to "#4f9a6a", "vegetable" to "#6aa84f", "lawn" to "#7cc95a",
)
val SUN_COLORS = mapOf("full" to "#ffd54f", "partial" to "#ffa726", "shade" to "#5c6bc0")
val OBSTACLE_LABELS = mapOf("house" to "Maison", "wall" to "Mur", "shed" to "Abri", "tree" to "Arbre existant", "fence" to "Clôture")
val MONTHS = listOf("Janvier", "Février", "Mars", "Avril", "Mai", "Juin", "Juillet", "Août", "Septembre", "Octobre", "Novembre", "Décembre")
val WINTER_MONTHS = setOf(11, 12, 1, 2, 3)
val WOODY_CATS = setOf("tree", "shrub", "hedge", "fruit", "climber")
const val BARE_WOOD = "#7b6c5d"
const val BARE_HERB = "#b8a483"
const val YOUNG_W = 0.4
const val YOUNG_H = 0.35

fun frNum(n: Double, d: Int = 2): String = if (n.isFinite()) String.format(java.util.Locale.ROOT, "%.${d}f", n).replace('.', ',') else "0"

fun safeHex(c: String?): String? {
    val t = c?.trim() ?: return null
    if (Regex("^#[0-9a-fA-F]{6}$").matches(t)) return t
    if (Regex("^#[0-9a-fA-F]{3}$").matches(t)) return ("#" + t[1] + t[1] + t[2] + t[2] + t[3] + t[3]).lowercase()
    return null
}
private fun toRGB(hex: String?): IntArray? {
    val m = Regex("^#?([0-9a-fA-F]{6})$").find(hex ?: "") ?: return null
    val v = m.groupValues[1].toInt(16)
    return intArrayOf((v shr 16) and 255, (v shr 8) and 255, v and 255)
}
private fun toHex(r: DoubleArray) = "#" + r.joinToString("") { jsRound(it).coerceIn(0.0, 255.0).toInt().toString(16).padStart(2, '0') }
fun darken(hex: String?, k: Double = 0.35): String { val c = toRGB(hex) ?: return "#333333"; return toHex(DoubleArray(3) { c[it] * (1 - k) }) }
fun lighten(hex: String?, k: Double = 0.45): String { val c = toRGB(hex) ?: return "#dddddd"; return toHex(DoubleArray(3) { c[it] + (255 - c[it]) * k }) }
fun mixHex(a: String, b: String, t: Double): String {
    val A = toRGB(a); val B = toRGB(b)
    return if (A != null && B != null) toHex(DoubleArray(3) { A[it] + (B[it] - A[it]) * t }) else a
}

/** FNV-1a non signé (comme `hash32` du JS). */
fun hash32u(s: String): Int = fr.jardin.core.hash32(s)
/** Générateur déterministe (mulberry32). */
fun rng(seed: Int): () -> Double { val m = Mulberry32(seed); return { m.next() } }

fun normMonth(m: Int?): Int? = if (m != null && m in 1..12) m else null
fun monthLabel(m: Int?): String { val n = normMonth(m); return if (n != null) MONTHS[n - 1] else "Pleine floraison" }

/** Plant avec ses couleurs réelles (le catalogue `Plant`, éventuellement surchargé en taille). */
fun catalogPlant(p: PlantLike?): Plant? = when (p) { is Plant -> p; is OverriddenPlant -> catalogPlant(p.base); else -> null }

data class PlantState(val month: Int?, val foliage: String, val flower: String?, val flowering: Boolean, val bare: Boolean, val woody: Boolean)

fun plantState(plant: PlantLike, month: Int?): PlantState {
    val m = normMonth(month)
    val cp = catalogPlant(plant)
    val flower = safeHex(cp?.flowerColor)
    val foliage = safeHex(cp?.foliageColor) ?: FOLIAGE_DEFAULT[plant.category] ?: "#5b8f3a"
    val bloom = cp?.bloom ?: emptyList()
    return PlantState(
        m, foliage, flower, flower != null && (m == null || m in bloom),
        m != null && plant.foliage == "deciduous" && m in WINTER_MONTHS, plant.category in WOODY_CATS,
    )
}

/** Vecteur unitaire (écran) de l'ombre portée (soleil au sud-ouest). */
fun shadowDir(northAngle: Double = 0.0): Point {
    val a = northAngle * PI / 180
    val e = sqrt(0.5); val n = sqrt(0.5)
    return Point(e * cos(a) + n * sin(a), e * sin(a) - n * cos(a))
}

fun plantRadiusM(plant: PlantLike, age: String) =
    if (age == "young") max(0.08, (plant.widthAdult.orOne()) * 0.5 * YOUNG_W) else max(0.05, plant.widthAdult.orOne() / 2)
fun plantHeightM(plant: PlantLike, age: String) = max(0.05, ((plant.heightAdult?.takeIf { it > 0 } ?: 0.5)) * (if (age == "young") YOUNG_H else 1.0))
private fun Double?.orOne() = if (this != null && this > 0) this else 1.0

fun culmColor(p: PlantLike?): String {
    val cp = catalogPlant(p)
    val txt = "${p?.latinName ?: ""} ${p?.commonName ?: ""} ${cp?.habitTag?.note ?: ""}"
    if (Regex("nigra|noir|black", RegexOption.IGNORE_CASE).containsMatchIn(txt)) return "#2b2723"
    if (Regex("aurea|jaune|sulphur|holochrys|vivax|yellow", RegexOption.IGNORE_CASE).containsMatchIn(txt)) return "#cdb44a"
    return "#7aa04c"
}

val FAMILY = mapOf(
    "tree-round" to "round", "tree-fruit" to "fruit", "tree-spreading" to "spreading", "tree-columnar" to "column", "tree-conical" to "cone",
    "tree-weeping" to "weeping", "tree-vase" to "vase", "tree-umbrella" to "umbrella", "palm" to "palm",
    "shrub-round" to "dome", "shrub-mound" to "mound", "shrub-upright" to "upright", "shrub-arching" to "arching", "shrub-conical" to "cone", "shrub-columnar" to "column",
    "bamboo" to "bamboo", "hedge-clipped" to "hedge", "climber" to "climber", "vine" to "climber",
    "perennial-clump" to "clump", "perennial-upright" to "spikes", "perennial-mound" to "mound",
    "groundcover-mat" to "mat", "groundcover-creeping" to "creeping",
    "grass-arching" to "fountain", "grass-upright" to "blades", "grass-fine" to "fine", "fern" to "fern", "rosette" to "rosette",
    "bulb-spike" to "bulbspike", "bulb-clump" to "bulbclump", "aquatic-floating" to "floating", "aquatic-reed" to "reed", "aquatic-marginal" to "clump",
    "vegetable-row" to "row", "vegetable-climbing" to "tipi", "herb-bush" to "herb", "lawn" to "lawn",
)

/** Plant posé (monde, en m). */
class PlacedPlant(
    val plant: PlantLike, var x: Double, var y: Double, var r: Double, val rand: Double, val zoneId: String,
    val fill: Boolean = false, var group: Int = 0,
) {
    var rot = 0.0
    var aux = 0.0
    var habit: String = ""
    var family: String = "dome"
    var seg = 0.0
    var wall: Boolean = false
}

fun hedgeSeg(plant: PlantLike) = max(0.45, (plant.widthAdult?.takeIf { it > 0 } ?: 1.0) * 0.78)

private fun nearestWall(p: Point, walls: List<WallSegment>, maxD: Double = 3.0): DoubleArray? {
    var best: DoubleArray? = null // x, y, nx, ny, ang, h, dist
    for (w in walls) {
        val dx = w.b.x - w.a.x; val dy = w.b.y - w.a.y; val l2 = (dx * dx + dy * dy).let { if (it == 0.0) 1.0 else it }
        val t = (((p.x - w.a.x) * dx + (p.y - w.a.y) * dy) / l2).coerceIn(0.02, 0.98)
        val qx = w.a.x + dx * t; val qy = w.a.y + dy * t; val d = hypot(p.x - qx, p.y - qy)
        if (d <= maxD && (best == null || d < best[6])) {
            var nx = p.x - qx; var ny = p.y - qy; val nl = hypot(nx, ny)
            if (nl < 1e-6) { val l = sqrt(l2); nx = -dy / l; ny = dx / l } else { nx /= nl; ny /= nl }
            best = doubleArrayOf(qx, qy, nx, ny, atan2(dy, dx), w.h, d)
        }
    }
    return best
}

private fun spotsAlong(points: List<Point>, n: Int): List<Point> {
    if (n <= 0 || points.size < 2) return emptyList()
    var total = 0.0
    for (i in 0 until points.size - 1) total += hypot(points[i + 1].x - points[i].x, points[i + 1].y - points[i].y)
    if (total <= 0) return emptyList()
    return (0 until n).map { k ->
        var d = (k + 0.5) / n * total
        var res = points.last()
        for (i in 0 until points.size - 1) {
            val l = hypot(points[i + 1].x - points[i].x, points[i + 1].y - points[i].y)
            if (d <= l || i == points.size - 2) { val t = if (l > 0) min(1.0, d / l) else 0.0; res = Point(points[i].x + (points[i + 1].x - points[i].x) * t, points[i].y + (points[i + 1].y - points[i].y) * t); break }
            d -= l
        }
        res
    }
}

private fun applyPortLayout(list: List<PlacedPlant>, poly: List<Point>, walls: List<WallSegment>, line: List<Point>?) {
    fun hid(q: PlacedPlant) = q.plant.habit ?: habitOf(q.plant).id
    val hedges = list.filter { hid(it) == "hedge-clipped" }
    if (hedges.isNotEmpty() && poly.size >= 3) {
        val ax = polyAxis(poly)
        if (line != null && line.size >= 2) {
            val along = spotsAlong(line, hedges.size)
            hedges.forEachIndexed { k, q -> along.getOrNull(k)?.let { q.x = it.x; q.y = it.y } }
            for (q in hedges) {
                var bd = Double.POSITIVE_INFINITY; var ang = ax.ang
                for (i in 0 until line.size - 1) {
                    val dx = line[i + 1].x - line[i].x; val dy = line[i + 1].y - line[i].y; val l2 = (dx * dx + dy * dy).let { if (it == 0.0) 1.0 else it }
                    val t = (((q.x - line[i].x) * dx + (q.y - line[i].y) * dy) / l2).coerceIn(0.0, 1.0)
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
    val bam = list.filter { hid(it) == "bamboo" }
    if (bam.size > 1) {
        val cx = bam.sumOf { it.x } / bam.size; val cy = bam.sumOf { it.y } / bam.size
        for (q in bam) {
            val nx = cx + (q.x - cx) * 0.55; val ny = cy + (q.y - cy) * 0.55
            if (poly.size < 3 || pointInPolygon(Point(nx, ny), poly)) { q.x = nx; q.y = ny }
        }
    }
    for (q in list) {
        if (FAMILY[hid(q)] != "climber") continue
        val w = nearestWall(Point(q.x, q.y), walls, 3.0)
        if (w != null) { q.x = w[0] + w[2] * 0.22; q.y = w[1] + w[3] * 0.22; q.rot = w[4]; q.aux = if (w[5] > 0) w[5] else 2.0; q.wall = true } else q.aux = 0.0
    }
}

/**
 * Répartition déterministe des plants d'une zone (identique entre vues 2D et isométrique) : port de `placePlants`.
 * Le gazon est un remplissage unique (`fill`).
 */
fun placePlants(garden: Garden?, zone: Zone, lookup: PlantLookup = defaultPlantLookup, age: String = "adult", max: Int = 150): List<PlacedPlant> {
    val shape = zone.shape ?: return emptyList()
    val poly = shapePolygon(shape, 48)
    if (poly.size < 3) return emptyList()
    val zid = zone.id
    class G(val pl: Planting, val plant: PlantLike, var n: Int)
    val groups = zone.plantings.mapNotNull { pl -> effectivePlant(lookup(pl.plantId), pl)?.let { G(pl, it, max(1, jsRound((pl.count ?: 1).toDouble()).toInt())) } }
    if (groups.isEmpty()) return emptyList()
    val hedges = groups.filter { habitOf(it.plant).id == "hedge-clipped" }
    if (hedges.isNotEmpty()) {
        val pts0 = (shape as? LineShape)?.points
        var len = 0.0
        if (pts0 != null) for (i in 0 until pts0.size - 1) len += hypot(pts0[i + 1].x - pts0[i].x, pts0[i + 1].y - pts0[i].y) else len = polyAxis(poly).len
        val avg = hedges.sumOf { spacingOf(it.plant) } / hedges.size
        val cover = max(1.0, floor((len - (if (pts0 != null) 0.1 else 0.6)) / avg + 1e-9) + 1).toInt()
        for (g in hedges) g.n = max(g.n, min(60, cover / hedges.size))
    }
    val area = polygonArea(poly)
    val c = centroid(poly)
    val inner = if (pointInPolygon(c, poly)) c else poly[0]
    fun rand0(plant: PlantLike, i: Int) = rng(hash32("$zid|${plant.id}|$i"))()
    val out = ArrayList<PlacedPlant>()
    for (g in groups.filter { it.plant.category == "lawn" }) out.add(PlacedPlant(g.plant, inner.x, inner.y, sqrt(area / PI), rand0(g.plant, 0), zid, fill = true))
    val pts = groups.filter { it.plant.category != "lawn" }
    if (pts.isEmpty()) return out
    val total = pts.sumOf { it.n }
    val nDraw = min(total, max)
    val counts = pts.map { if (nDraw == total) it.n else max(1, jsRound(it.n.toDouble() * nDraw / total).toInt()) }
    val plantings = pts.mapIndexed { i, g -> Planting(g.pl.plantId, count = counts[i], height = g.pl.height, width = g.pl.width) }
    val packed = packZone(zone, plantings, lookup, PackOptions(garden = garden, force = true))
    val idx = IntArray(pts.size)
    for (q in packed.positions) {
        val plant = pts[q.gi].plant
        val p = PlacedPlant(plant, q.x, q.y, plantRadiusM(plant, age), rand0(plant, idx[q.gi]++), zid, group = q.gi)
        out.add(p)
    }
    val mine = out.filter { !it.fill }
    val pos0 = mine.map { Point(it.x, it.y) }
    val climbs = mine.any { FAMILY[habitOf(it.plant).id] == "climber" }
    applyPortLayout(mine, poly, if (climbs) wallSegments(garden) else emptyList(), (shape as? LineShape)?.points?.takeIf { it.size >= 2 })
    mine.forEachIndexed { i, q -> if (FAMILY[habitOf(q.plant).id] != "climber") { q.x = pos0[i].x; q.y = pos0[i].y } }
    for (q in mine) {
        val hid = habitOf(q.plant).id; q.habit = hid; q.family = FAMILY[hid] ?: "dome"
        if (q.family == "mat" || q.family == "creeping") q.r *= 1.35
        if (q.aux > 0 && q.family == "hedge") q.seg = q.aux
    }
    return out
}

/** Essences du jardin groupées par zone. */
data class EssenceItem(val plant: PlantLike, var count: Int)
data class EssenceGroup(val zoneId: String, val label: String, val items: List<EssenceItem>)

fun essenceGroups(garden: Garden, lookup: PlantLookup): List<EssenceGroup> {
    val out = ArrayList<EssenceGroup>()
    for (z in garden.zones) {
        val t = getZoneType(z.type)
        val items = ArrayList<EssenceItem>()
        for (pl in z.plantings) {
            val plant = lookup(pl.plantId) ?: continue
            val count = max(1, pl.count ?: 1)
            val ex = items.firstOrNull { it.plant.id == plant.id }
            if (ex != null) ex.count += count else items.add(EssenceItem(plant, count))
        }
        if (items.isNotEmpty()) out.add(EssenceGroup(z.id, z.label.ifEmpty { t?.label ?: z.type }, items))
    }
    return out
}

fun describePlan(garden: Garden, lookup: PlantLookup = defaultPlantLookup): String = garden.zones.joinToString(" ; ") { z ->
    val t = getZoneType(z.type)
    val pl = z.plantings.map { p -> "${p.count ?: 1} × ${lookup(p.plantId)?.commonName ?: p.plantId}" }
    (z.label.ifEmpty { t?.label ?: z.type }) + if (pl.isNotEmpty()) " : ${pl.joinToString(", ")}" else ""
}

// ------------------------------------------------------------------ cadre : légende, nord, échelle, cartouche

class LegendItem(val h: Double, val draw: (ox: Double, oy: Double, out: MutableList<Prim>) -> Unit)

private fun trunc(s: String, n: Int) = if (s.length > n) s.take(n - 1) + "…" else s

fun swatchPrims(plant: PlantLike, ox: Double, oy: Double, out: MutableList<Prim>) {
    val st = plantState(plant, null)
    val fo = st.foliage; val fl = st.flower
    out.add(PCircle(ox + 11, oy - 4, 9.0, fill = fo, stroke = darken(fo, 0.4), strokeWidth = 1.0, tag = "legend"))
    if (fl != null) {
        out.add(PCircle(ox + 14.6, oy - 7.2, 4.6, fill = fl, stroke = darken(fl, 0.35), strokeWidth = 0.7, tag = "legend"))
        out.add(PCircle(ox + 7.2, oy - 0.6, 2.8, fill = fl, stroke = darken(fl, 0.35), strokeWidth = 0.6, tag = "legend"))
    }
}

private fun rowText(x: Double, y: Double, s: String, size: Double = 11.0, bold: Boolean = false, fill: String = "#222222") =
    PText(x, y, s, size, bold, "start", fill, tag = "legend")

private fun colorRow(h: Double, color: String, stroke: String, op: Double, label: String) = LegendItem(h) { ox, oy, out ->
    out.add(PPoly(rect(ox, oy - 11, 22.0, 14.0), fill = color, fillOpacity = op, stroke = stroke, tag = "legend"))
    out.add(rowText(ox + 30, oy, label))
}

fun rect(x: Double, y: Double, w: Double, h: Double) = listOf(Point(x, y), Point(x + w, y), Point(x + w, y + h), Point(x, y + h))

data class LegendLayers(val sun: Boolean = false)

fun buildLegendItems(
    garden: Garden, lookup: PlantLookup, compact: Boolean = false, sun: Boolean = false, extra: ((MutableList<LegendItem>) -> Unit)? = null,
): List<LegendItem> {
    val items = ArrayList<LegendItem>()
    val zones = garden.zones
    val used = zones.map { it.type }.toSet()
    items.add(LegendItem(24.0) { ox, oy, out -> out.add(rowText(ox, oy, "Légende", 13.0, true)) })
    val above = zones.any { isAbovePool(it) }
    val inground = zones.any { it.type == "pool" && !isAbovePool(it) }
    for (t in ZONE_TYPES.filter { it.id in used }) {
        data class V(val label: String, val wall: Boolean)
        val variants = if (t.id != "pool") listOf(V(t.label, false)) else buildList {
            if (inground || !above) add(V(t.label, false))
            if (above) add(V(POOL_ABOVE_LABEL, true))
        }
        for (v in variants) items.add(LegendItem(20.0) { ox, oy, out ->
            out.add(PPoly(rect(ox, oy - 11, 22.0, 14.0), fill = t.color, fillOpacity = 0.7, stroke = darken(t.color, 0.35), tag = "legend"))
            if (v.wall) out.add(PPoly(rect(ox, oy - 11, 22.0, 14.0), stroke = "#546e7a", strokeWidth = 0.8, tag = "legend"))
            out.add(rowText(ox + 30, oy, trunc(v.label, 24)))
        })
    }
    val groups = essenceGroups(garden, lookup)
    if (groups.isNotEmpty()) {
        items.add(LegendItem(22.0) { ox, oy, out -> out.add(rowText(ox, oy, "Essences", 12.0, true)) })
        fun row(plant: PlantLike, count: Int) = items.add(LegendItem(if (compact) 24.0 else 28.0) { ox, oy, out ->
            swatchPrims(plant, ox, oy, out)
            out.add(rowText(ox + 30, oy, trunc(plant.commonName ?: "", 22) + if (count > 1) " ×$count" else ""))
            out.add(PText(ox + 30, oy + 11, habitOf(plant).label.take(34), 8.5, false, "start", "#666677", tag = "legend"))
        })
        if (compact) {
            val m = LinkedHashMap<String, EssenceItem>()
            for (g in groups) for (it in g.items) { val e = m.getOrPut(it.plant.id) { EssenceItem(it.plant, 0) }; e.count += it.count }
            for (e in m.values) row(e.plant, e.count)
        } else for (g in groups) {
            items.add(LegendItem(17.0) { ox, oy, out -> out.add(rowText(ox + 2, oy, trunc(g.label, 28), 10.0, true, "#555566")) })
            for (it in g.items) row(it.plant, it.count)
        }
    }
    if (sun && (garden.sun.mode == "map" || garden.sun.mode == "uniform")) {
        items.add(LegendItem(22.0) { ox, oy, out -> out.add(rowText(ox, oy, "Ensoleillement", 12.0, true)) })
        for (k in listOf("full", "partial", "shade")) items.add(colorRow(20.0, SUN_COLORS.getValue(k), SUN_COLORS.getValue(k), 0.5, SUN_LABELS.getValue(k)))
    }
    if (garden.obstacles.isNotEmpty() && !compact) {
        items.add(LegendItem(22.0) { ox, oy, out -> out.add(rowText(ox, oy, "Existant", 12.0, true)) })
        for (k in garden.obstacles.map { it.kind }.distinct()) items.add(colorRow(20.0, "#e3e3e3", "#424242", 1.0, OBSTACLE_LABELS[k] ?: k))
    }
    extra?.invoke(items)
    return items
}

private fun sumH(items: List<LegendItem>) = items.sumOf { it.h }
private fun truncateItems(items: List<LegendItem>, maxH: Double): List<LegendItem> {
    if (sumH(items) <= maxH) return items
    val out = ArrayList<LegendItem>(); var acc = 0.0
    for (it in items) { if (acc + it.h > maxH - 20) break; out.add(it); acc += it.h }
    val hidden = items.size - out.size
    out.add(LegendItem(18.0) { ox, oy, o -> o.add(PText(ox + 2, oy, "… +$hidden lignes", 10.0, false, "start", "#666666", tag = "legend")) })
    return out
}

data class Frame(val ax: Double, val ay: Double, val aw: Double, val ah: Double, val margin: Double, val cartH: Double, val legend: List<Prim>)

/** Cadre commun : zone de dessin + légende (à droite en paysage, en colonnes sous le plan en portrait). */
fun makeFrame(W: Double, H: Double, legendOn: Boolean, buildItems: (Boolean) -> List<LegendItem>, margin: Double = 34.0, cartH: Double = 58.0): Frame {
    val colW = 200.0
    val bottom = legendOn && H > W * 1.05
    var items = if (legendOn) buildItems(false) else emptyList()
    var legH = 0.0; var legW = 0.0
    var legCols = ArrayList<List<LegendItem>>()
    if (legendOn && bottom) {
        val ncols = max(1, floor((W - margin * 2) / colW).toInt())
        val limit = max(120.0, jsRound(H * 0.3))
        if (sumH(items) / ncols > limit * 0.92) items = buildItems(true)
        items = truncateItems(items, ncols * (limit - 16) * 0.95)
        var colMax = max(ceil(sumH(items) / ncols), 44.0)
        for (guard in 0 until 60) {
            legCols = ArrayList(); var cur = ArrayList<LegendItem>(); var acc = 0.0
            for (it in items) {
                if (acc + it.h > colMax && cur.isNotEmpty()) { legCols.add(cur); cur = ArrayList(); acc = 0.0 }
                cur.add(it); acc += it.h
            }
            if (cur.isNotEmpty()) legCols.add(cur)
            if (legCols.size <= ncols) break
            colMax += 10
        }
        legH = (legCols.maxOfOrNull { sumH(it) } ?: 0.0) + 14
    } else if (legendOn) legW = 210.0
    val ax = margin; val ay = margin
    val aw = W - margin * 2 - (if (legW > 0) legW + 14 else 0.0)
    val ah = H - margin * 2 - cartH - 8 - (if (legH > 0) legH + 8 else 0.0)
    if (legendOn && !bottom) {
        val maxH = ah - 28
        if (sumH(items) > maxH) items = buildItems(true)
        items = truncateItems(items, maxH)
    }
    val prims = ArrayList<Prim>()
    if (legendOn && items.isNotEmpty()) {
        if (bottom) {
            val ly = ay + ah + 8
            prims.add(PPoly(rect(margin, ly, W - margin * 2, legH), fill = "#ffffff", fillOpacity = 0.92, stroke = "#bdbdbd", tag = "legend-box"))
            var cx = margin
            for (col in legCols) { var y = 20.0; for (it in col) { it.draw(cx + 8, ly - 8 + y, prims); y += it.h }; cx += colW }
        } else {
            val lx = W - margin - legW; var y = 20.0
            val boxStart = prims.size
            for (it in items) { it.draw(lx + 10, ay + y, prims); y += it.h }
            prims.add(boxStart, PPoly(rect(lx, ay, legW, min(ah, y + 8)), fill = "#ffffff", fillOpacity = 0.92, stroke = "#bdbdbd", tag = "legend-box"))
        }
    }
    return Frame(ax, ay, aw, ah, margin, cartH, prims)
}

fun northPrims(x: Double, y: Double, angleDeg: Double, out: MutableList<Prim>) {
    val a = angleDeg * PI / 180
    fun rot(px: Double, py: Double) = Point(x + px * cos(a) - py * sin(a), y + px * sin(a) + py * cos(a))
    out.add(PCircle(x, y, 24.0, fill = "#ffffff", fillOpacity = 0.8, stroke = "#555555", strokeWidth = 0.8, tag = "north"))
    out.add(PPoly(listOf(rot(0.0, -20.0), rot(7.0, 8.0), rot(0.0, 3.0), rot(-7.0, 8.0)), fill = "#c62828", stroke = "#333333", strokeWidth = 0.8, tag = "north"))
    val t = rot(0.0, -26.0)
    out.add(PText(t.x, t.y, "N", 13.0, true, "middle", "#222222", rotDeg = angleDeg, tag = "north"))
}

fun scaleBarPrims(x0: Double, y0: Double, pxPerM: Double, out: MutableList<Prim>) {
    val nice = listOf(0.5, 1.0, 2.0, 5.0, 10.0, 20.0, 50.0, 100.0)
    val len = nice.minByOrNull { abs(it * pxPerM - 110) }!!
    val w = len * pxPerM; val half = w / 2
    out.add(PPoly(rect(x0 - 6, y0 - 24, w + 12, 32.0), fill = "#ffffff", fillOpacity = 0.75, tag = "scale"))
    out.add(PPoly(rect(x0, y0 - 4, half, 6.0), fill = "#222222", tag = "scale"))
    out.add(PPoly(rect(x0 + half, y0 - 4, half, 6.0), fill = "#ffffff", stroke = "#222222", tag = "scale"))
    out.add(PPoly(rect(x0, y0 - 4, w, 6.0), stroke = "#222222", tag = "scale"))
    out.add(PText(x0, y0 - 10, "0", 11.0, tag = "scale"))
    out.add(PText(x0 + w, y0 - 10, frNum(len, if (len < 1) 1 else 0) + " m", 11.0, anchor = "end", tag = "scale"))
}

fun cartouchePrims(garden: Garden, W: Double, H: Double, margin: Double, cartH: Double, line2: String, budgetTxt: String, out: MutableList<Prim>) {
    val cx0 = margin; val cy0 = H - margin - cartH; val cw = W - margin * 2
    val b = garden.boundary
    val surface = if (b.size >= 3) polygonArea(b) else 0.0
    val per = if (b.size >= 2) perimeter(b, garden.boundaryClosed && b.size >= 3) else 0.0
    val region = listOfNotNull(garden.context.commune, garden.context.region).filter { it.isNotEmpty() }.joinToString(", ")
    val date = (garden.plan.validatedAt ?: garden.updatedAt).take(10).split('-').let { if (it.size == 3) "${it[2]}/${it[1]}/${it[0]}" else "" }
    out.add(PPoly(rect(cx0, cy0, cw, cartH), fill = "#ffffff", stroke = "#333333", strokeWidth = 1.2, tag = "cartouche"))
    out.add(PPoly(listOf(Point(cx0 + cw / 2, cy0), Point(cx0 + cw / 2, cy0 + cartH)), closed = false, stroke = "#333333", strokeWidth = 0.8, tag = "cartouche"))
    out.add(PText(cx0 + 12, cy0 + 24, garden.name.ifEmpty { "Mon jardin" }, 19.0, true, fill = "#1b1b1b", tag = "cartouche"))
    out.add(PText(cx0 + 12, cy0 + 44, region.ifEmpty { "Région non renseignée" }, 12.0, fill = "#444444", tag = "cartouche"))
    if (budgetTxt.isNotEmpty()) out.add(PText(cx0 + 12, cy0 + 54, budgetTxt, 10.0, fill = "#444444", tag = "cartouche"))
    out.add(PText(cx0 + cw / 2 + 12, cy0 + 20, "Surface : ${frNum(surface, 1)} m² · Périmètre : ${frNum(per, 1)} m", 12.0, fill = "#1b1b1b", tag = "cartouche"))
    out.add(PText(cx0 + cw / 2 + 12, cy0 + 38, line2, 12.0, fill = "#1b1b1b", tag = "cartouche"))
    out.add(PText(cx0 + cw / 2 + 12, cy0 + 53, date + if (garden.status == "validated") " · validé" else " · brouillon", 11.0, fill = "#555555", tag = "cartouche"))
}

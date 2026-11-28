package fr.jardin.core.render

import fr.jardin.core.*
import kotlin.math.*

// Pictogrammes des aménagements (port de jardin/render-items.js) en primitives : côtés du contour, existants, mobilier, ouvertures.

class Xf(val scale: Double, val ox: Double, val oy: Double, val minX: Double, val minY: Double) {
    fun x(wx: Double) = ox + (wx - minX) * scale
    fun y(wy: Double) = oy + (wy - minY) * scale
    fun p(p: Point) = Point(x(p.x), y(p.y))
}

private fun darkenK(hex: String, k: Double = 0.7): String = darken(hex, 1 - k)
private fun fr2(n: Double) = frNum(n, 2)

/** Clôture / mur selon le matériau, sur une polyligne en pixels. */
fun fencePrims(pts: List<Point>, material: String?, u: Double, thick: Double, scale: Double, out: MutableList<Prim>, tag: String = "edge") {
    val col = (MATERIALS[material] ?: MATERIALS.getValue("wood")).color
    val th = max(2 * u, thick * scale)
    fun line(sw: Double, c: String, dash: List<Double> = emptyList(), op: Double = 1.0) =
        out.add(PPoly(pts, closed = false, stroke = c, strokeWidth = sw, strokeOpacity = op, dash = dash, tag = tag))
    when (material) {
        "metal" -> { line(1.2 * u, col); line(4.5 * u, col, listOf(0.9 * u, 3.2 * u)); pts.forEach { out.add(PCircle(it.x, it.y, 2.4 * u, fill = col, tag = tag)) } }
        "concrete" -> { line(max(4.5 * u, th), col); line(max(u, th * 0.25), "#e0e0e0") }
        "stone" -> { line(max(4.5 * u, th), col); line(max(u, th * 0.3), "#efebe9", listOf(5 * u, 3 * u)) }
        "brick" -> { line(max(4.5 * u, th), col); line(max(u, th * 0.3), "#f3d9cf", listOf(3 * u, 2 * u)) }
        "mesh" -> { line(3.4 * u, col, listOf(1.1 * u, 2.2 * u), 0.85); line(u, col) }
        else -> { line(1.2 * u, col); line(max(5 * u, th), col, listOf(2 * u, 3 * u)) }
    }
}

private fun nearestWallSide(garden: Garden, p: Point, max: Double = 1.5): Pair<Point, Double>? {
    val sides = boundarySides(garden).map { it.a to it.b }.toMutableList()
    for (o in garden.obstacles) if (o.kind in setOf("house", "shed", "wall", "fence")) for (s in obstacleSides(o)) sides.add(s.a to s.b)
    var best: Triple<Double, Point, Double>? = null
    for ((a, b) in sides) {
        val dx = b.x - a.x; val dy = b.y - a.y; val l2 = dx * dx + dy * dy
        if (l2 < 1e-9) continue
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / l2).coerceIn(0.0, 1.0)
        val q = Point(a.x + dx * t, a.y + dy * t)
        val d = hypot(p.x - q.x, p.y - q.y)
        if (d <= max && (best == null || d < best.first)) best = Triple(d, q, atan2(dy, dx))
    }
    return best?.let { it.second to it.third }
}

enum class ItemsPart { EDGES, EXISTING, ITEMS, OPENINGS }

class ItemsOpts(
    val xf: Xf, val names: Boolean = true, val bg: String = "#ffffff", val u: Double = 1.0, val emoji: Boolean = true,
    val only: Set<ItemsPart>? = null, val lookup: PlantLookup = defaultPlantLookup,
)

private fun existingPrims(garden: Garden, e: Existing, o: ItemsOpts, out: MutableList<Prim>) {
    val xf = o.xf; val u = o.u; val scale = xf.scale
    val k = getExistingKind(e.kind) ?: getExistingKind("other")!!
    val plant = existingPlant(e, o.lookup)
    val col = safeHex(catalogPlant(plant)?.foliageColor) ?: k.color
    val dark = darkenK(col, 0.6)
    val keep = e.keep
    val sw = 1.3 * u
    val dash = if (keep) emptyList() else listOf(4 * u, 3 * u)
    val op = if (keep) 1.0 else 0.55
    val cx = xf.x(e.x); val cy = xf.y(e.y)
    val R = max(2.5 * u, e.width / 2 * scale)
    var tag = Point(cx, cy + R); var badge = Point(cx + R * 0.7, cy - R * 0.7)
    val t = "existing"
    val pts = e.points
    if (e.kind == "hedge" && pts != null && pts.size >= 2) {
        val line = pts.map { xf.p(it) }
        val wpx = max(6 * u, e.width * scale)
        out.add(PPoly(line, false, stroke = dark, strokeWidth = wpx + 2 * u, strokeOpacity = 0.9 * op, round = true, tag = t))
        out.add(PPoly(line, false, stroke = col, strokeWidth = wpx, strokeOpacity = op, round = true, tag = t))
        val mid = pts[pts.size / 2]
        tag = Point(xf.x(mid.x), xf.y(mid.y) + wpx / 2 + 2 * u)
        badge = Point(xf.x(pts[0].x), xf.y(pts[0].y) - wpx / 2 - 4 * u)
    } else if (e.kind == "fence" && pts != null && pts.size >= 2) {
        val mat = getFenceMaterial(e.material)
        val line = pts.map { xf.p(it) }
        fencePrims(line, mat.id, u, e.width, scale, out, t)
        val mid = line[line.size / 2]; tag = Point(mid.x, mid.y + 6 * u); badge = Point(line[0].x, line[0].y - 9 * u)
    } else if (e.kind == "climber") {
        val wall = nearestWallSide(garden, Point(e.x, e.y))
        val ang = wall?.second ?: 0.0
        val len = max(10 * u, e.width * scale)
        val c0 = if (wall != null) Point(xf.x(wall.first.x), xf.y(wall.first.y)) else Point(cx, cy)
        val dx = cos(ang); val dy = sin(ang)
        val a = Point(c0.x - dx * len / 2, c0.y - dy * len / 2); val b = Point(c0.x + dx * len / 2, c0.y + dy * len / 2)
        out.add(PPoly(listOf(a, b), false, stroke = "#6d4c41", strokeWidth = 1.6 * u, round = true, tag = t))
        val n = max(3, jsRound(len / (7 * u)).toInt())
        for (i in 0..n) {
            val tt = i.toDouble() / n; val side = if (i % 2 == 1) 1 else -1
            out.add(PCircle(a.x + (b.x - a.x) * tt - dy * side * 3.5 * u, a.y + (b.y - a.y) * tt + dx * side * 3.5 * u, 3 * u, fill = col, stroke = dark, strokeWidth = 0.6 * u, tag = t))
        }
        tag = Point(c0.x, c0.y + 9 * u); badge = Point(b.x, b.y - 8 * u)
    } else if (e.kind == "tree") {
        val sd = R * 0.12
        out.add(PCircle(cx + sd, cy + sd, R, fill = "#000000", fillOpacity = 0.14 * op, tag = t))
        out.add(PCircle(cx, cy, R, fill = col, fillOpacity = 0.72 * op, stroke = dark, strokeWidth = sw, strokeOpacity = op, dash = dash, tag = t))
        out.add(PCircle(cx - R * 0.25, cy - R * 0.25, R * 0.5, fill = "#ffffff", fillOpacity = 0.14, tag = t))
        out.add(PCircle(cx, cy, max(2 * u, min(R * 0.12, 4 * u)), fill = "#5d4037", stroke = "#3e2723", strokeWidth = 0.6 * u, tag = t))
    } else if (e.kind == "perennial") {
        out.add(PCircle(cx, cy, R, fill = col, fillOpacity = 0.28 * op, stroke = dark, strokeWidth = sw, dash = dash.ifEmpty { listOf(2 * u, 2 * u) }, tag = t))
        for (i in 0 until 7) { val a = 2 * PI * i / 7; out.add(PCircle(cx + cos(a) * R * 0.55, cy + sin(a) * R * 0.55, R * 0.32, fill = col, fillOpacity = 0.9 * op, stroke = dark, strokeWidth = 0.6 * u, tag = t)) }
    } else if (e.kind == "shrub") {
        out.add(PCircle(cx + R * 0.08, cy + R * 0.1, R, fill = "#000000", fillOpacity = 0.12 * op, tag = t))
        out.add(PCircle(cx, cy, R, fill = col, fillOpacity = 0.85 * op, stroke = dark, strokeWidth = sw, dash = dash, tag = t))
        for ((ox, oy, rr) in listOf(Triple(-0.35, -0.2, 0.45), Triple(0.3, -0.3, 0.38), Triple(0.05, 0.35, 0.42)))
            out.add(PCircle(cx + ox * R, cy + oy * R, rr * R, fill = darkenK(col, 0.85), fillOpacity = 0.55 * op, tag = t))
    } else out.add(PCircle(cx, cy, R, fill = col, fillOpacity = 0.5 * op, stroke = dark, strokeWidth = sw, dash = listOf(4 * u, 3 * u), tag = t))
    if (!keep) {
        val br = 7 * u
        out.add(PCircle(badge.x, badge.y, br, fill = "#ffffff", stroke = "#c62828", strokeWidth = 1.6 * u, tag = "remove-badge"))
        out.add(PPoly(listOf(Point(badge.x - br * 0.75, badge.y + br * 0.75), Point(badge.x + br * 0.75, badge.y - br * 0.75)), false, stroke = "#c62828", strokeWidth = 1.8 * u, round = true, tag = "remove-badge"))
    }
    if (o.names) {
        val lab = if (e.kind == "fence" && !(e.label?.isNotBlank() == true && e.label != "Clôture existante")) "Clôture ${getFenceMaterial(e.material).label.lowercase()}" else existingLabel(e, o.lookup)
        out.add(PText(tag.x, tag.y + 10 * u, lab + if (keep) "" else " (à retirer)", 10 * u, false, "middle", "#1b2a1b", halo = o.bg, haloWidth = 2.6 * u, tag = "existing-name"))
    }
}

fun renderItems(garden: Garden, o: ItemsOpts, out: MutableList<Prim>) {
    val xf = o.xf; val u = o.u; val scale = xf.scale
    fun want(p: ItemsPart) = o.only == null || p in o.only
    val existants = garden.existing.filter { getExistingKind(it.kind) != null }
    if (want(ItemsPart.EDGES)) for (s in boundarySides(garden)) {
        val kind = edgeKindOf(garden, s.i)
        if (kind == "open") continue
        val k = getEdgeKind(kind) ?: continue
        val a = xf.p(s.a); val b = xf.p(s.b)
        if (kind == "wall" || kind == "fence") {
            val mat = materialOf(kind, garden.boundaryEdges.getOrNull(s.i)?.material)
            fencePrims(listOf(a, b), mat, u, k.thickness ?: 0.05, scale, out, "edge")
        } else {
            out.add(PPoly(listOf(a, b), false, stroke = k.color, strokeOpacity = 0.85, strokeWidth = max(6 * u, (k.thickness ?: 0.6) * scale), round = true, tag = "edge"))
            out.add(PPoly(listOf(a, b), false, stroke = "#1b5e20", strokeWidth = max(2.4 * u, (k.thickness ?: 0.6) * scale * 0.3), dash = listOf(u, 6 * u), round = true, tag = "edge"))
        }
    }
    if (want(ItemsPart.EXISTING)) for (e in existants.filter { it.kind != "tree" }) existingPrims(garden, e, o, out)
    if (want(ItemsPart.ITEMS)) for (it in garden.items) {
        val k = getItemKind(it.kind) ?: continue
        val r = itemRadius(it)
        val stroke = "#37474f"
        if (r != null) out.add(PCircle(xf.x(it.x), xf.y(it.y), r * scale, fill = k.color, fillOpacity = 0.8, stroke = stroke, strokeWidth = 1.4 * u, tag = "item"))
        else out.add(PPoly(itemPolygon(it).map { xf.p(it) }, fill = k.color, fillOpacity = 0.8, stroke = stroke, strokeWidth = 1.4 * u, tag = "item"))
        val hs = itemHalfSize(it)
        val minDim = min(hs.hw, hs.hd) * 2 * scale
        val label = it.label ?: k.short
        if (o.names && minDim >= 24 * u) {
            val fs = min(11 * u, minDim / 3.2)
            if (o.emoji) out.add(PText(xf.x(it.x), xf.y(it.y) + fs * 0.35, k.emoji, fs * 1.5, anchor = "middle", tag = "item-emoji"))
            if (max(hs.hw, hs.hd) * 2 * scale >= 40 * u) out.add(PText(xf.x(it.x), xf.y(it.y) + (if (o.emoji) fs * 1.9 else fs * 0.35), label, fs, anchor = "middle", fill = "#263238", tag = "item-name"))
        } else if (o.names && o.emoji) out.add(PText(xf.x(it.x), xf.y(it.y) + 4 * u, k.emoji, 12 * u, anchor = "middle", tag = "item-emoji"))
    }
    if (want(ItemsPart.EXISTING)) for (e in existants.filter { it.kind == "tree" }) existingPrims(garden, e, o, out)
    if (want(ItemsPart.OPENINGS)) for (op in garden.openings) {
        val k = getOpeningKind(op.kind) ?: continue
        val g = openingGeometry(garden, op) ?: continue
        val col = k.color
        val thick = max(8 * u, 0.3 * scale)
        val A = xf.p(g.a); val B = xf.p(g.b)
        val W = hypot(B.x - A.x, B.y - A.y)
        val nx = g.normal.x; val ny = g.normal.y
        out.add(PPoly(listOf(A, B), false, stroke = o.bg, strokeWidth = thick, tag = "opening"))
        for (E in listOf(A, B)) out.add(PPoly(listOf(Point(E.x - nx * thick / 2, E.y - ny * thick / 2), Point(E.x + nx * thick / 2, E.y + ny * thick / 2)), false, stroke = col, strokeWidth = 2.6 * u, round = true, tag = "opening"))
        val sw = op.swing.ifEmpty { k.swing }
        if (sw == "sliding") {
            val off = thick / 2 + 3 * u
            out.add(PPoly(listOf(Point(A.x + nx * off, A.y + ny * off), Point(B.x + nx * off, B.y + ny * off)), false, stroke = col, strokeWidth = 2 * u, tag = "opening"))
            out.add(PPoly(listOf(A, B), false, stroke = col, strokeWidth = 2 * u, dash = listOf(6 * u, 4 * u), tag = "opening"))
        } else {
            val dirSign = if (sw == "out") 1.0 else -1.0
            val dx = nx * dirSign; val dy = ny * dirSign
            val leaves = if (op.kind == "double_gate") listOf(A to B, B to A) else listOf(A to B)
            for ((hinge, other) in leaves) {
                val len = if (op.kind == "double_gate") W / 2 else W
                val end = Point(hinge.x + dx * len, hinge.y + dy * len)
                out.add(PPoly(listOf(hinge, end), false, stroke = col, strokeWidth = 2.8 * u, round = true, tag = "opening"))
                // arc de débattement (échantillonné)
                val close = if (op.kind == "double_gate") Point(hinge.x + (other.x - hinge.x) / 2, hinge.y + (other.y - hinge.y) / 2) else other
                val a0 = atan2(end.y - hinge.y, end.x - hinge.x); var a1 = atan2(close.y - hinge.y, close.x - hinge.x)
                var da = a1 - a0; while (da > PI) da -= 2 * PI; while (da < -PI) da += 2 * PI
                val arc = (0..10).map { i -> val a = a0 + da * i / 10; Point(hinge.x + cos(a) * len, hinge.y + sin(a) * len) }
                out.add(PPoly(arc, false, stroke = col, strokeWidth = 1.2 * u, dash = listOf(3 * u, 3 * u), tag = "opening"))
            }
        }
        if (o.names) {
            val dir = if (sw == "in") -1.0 else 1.0
            val off = thick / 2 + (if (sw == "sliding") 14 * u else W + 10 * u)
            out.add(PText(xf.x(g.center.x) + nx * off * dir, xf.y(g.center.y) + ny * off * dir, "${k.label} ${fr2(g.width)} m", 10 * u, false, "middle", col, halo = o.bg, haloWidth = 2.5 * u, tag = "opening-name"))
        }
    }
}

data class LegendEntry(val id: String, val type: String, val label: String, val emoji: String, val color: String?, val count: Int)

/** Entrées de légende des aménagements utilisés. */
fun itemsLegendEntries(garden: Garden): List<LegendEntry> {
    val entries = ArrayList<LegendEntry>()
    val ci = garden.items.filter { getItemKind(it.kind) != null }.groupingBy { it.kind }.eachCount()
    for (k in ITEM_KINDS) ci[k.id]?.let { entries.add(LegendEntry(k.id, "item", k.label, k.emoji, k.color, it)) }
    val ce = boundarySides(garden).map { edgeKindOf(garden, it.i) }.filter { it != "open" }.groupingBy { it }.eachCount()
    for (k in EDGE_KINDS) ce[k.id]?.let { entries.add(LegendEntry(k.id, "edge", k.label, "", k.color, it)) }
    val co = garden.openings.filter { openingGeometry(garden, it) != null && getOpeningKind(it.kind) != null }.groupingBy { it.kind }.eachCount()
    for ((id, n) in co) { val k = getOpeningKind(id)!!; entries.add(LegendEntry(id, "opening", k.label, k.emoji, k.color, n)) }
    val cx = garden.existing.filter { getExistingKind(it.kind) != null }.groupingBy { it.kind }.eachCount()
    for (k in EXISTING_KINDS) {
        if (k.id == "fence" && cx.containsKey("fence")) {
            for (m in listOf("wood", "metal", "concrete")) {
                val n = garden.existing.count { it.kind == "fence" && getFenceMaterial(it.material).id == m }
                if (n > 0) entries.add(LegendEntry("existing-fence-$m", "existing", "Clôture existante (${getFenceMaterial(m).label.lowercase()})", k.emoji, getFenceMaterial(m).color, n))
            }
        } else cx[k.id]?.let { entries.add(LegendEntry("existing-${k.id}", "existing", k.defaultLabel, k.emoji, k.color, it)) }
    }
    return entries
}

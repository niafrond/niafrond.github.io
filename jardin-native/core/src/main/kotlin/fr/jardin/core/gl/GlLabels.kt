package fr.jardin.core.gl

import fr.jardin.core.*
import kotlin.math.*

// Port de jardin/gl-labels.js : groupes d'étiquettes des plantes (regroupement, pousse, fiche) et désencombrement en espace écran.

const val MERGE_DISTANCE = 2.0
const val MAX_INDIVIDUAL_TREES = 3
const val MIN_ANCHOR_H = 0.3
const val ANCHOR_MARGIN = 0.15
const val OCCLUDE_RADIUS_RATIO = 0.8

private val FOLIAGE_DEFAULT = mapOf("tree" to "#4f8f3a", "fruit" to "#5c9a3e", "shrub" to "#5a9a45", "hedge" to "#3f8f4a", "climber" to "#4f9a4a", "perennial" to "#6aa84a", "groundcover" to "#7ab356", "grass" to "#9ab45a", "bulb" to "#6aa84a", "aquatic" to "#4f9a6a", "vegetable" to "#6fae48", "lawn" to "#6aa84a")

data class V3(val x: Double, val y: Double, val z: Double)
data class LabelZone(val id: String, val label: String)
data class LabelColors(val flower: String?, val foliage: String)
data class PhotoRef(val id: String, val commonName: String, val latinName: String, val wiki: String?)

data class LabelGroup(
    val key: String, val plantId: String?, val zoneId: String?, val name: String, val latin: String, val count: Int,
    val heightM: Double, val widthM: Double, val anchor: V3, val radius: Double, val priority: Double, val colors: LabelColors,
    val habit: String, val source: String, val essence: String, val renderIds: List<String>, val zones: List<LabelZone>,
    val bloom: List<Int>, val priceEur: Double?, val priceUnit: String, val photo: PhotoRef,
    val individual: Boolean, val tree: Boolean, val ghost: Boolean, val hAdult: Double, val fixedH: Boolean, val seasonKind: String,
)

private fun dormancyM(m: Int) = if (m == 12 || m == 1 || m == 2) 0.22 else if (m == 3 || m == 11) 0.6 else 1.0
private fun isTreeHabit(id: String) = id.startsWith("tree-") || id == "palm"

private fun seasonKindOf(plant: GlPlant?, habit: String): String {
    if (plant == null) return "none"
    val c = plant.category
    if (c in setOf("tree", "fruit", "shrub", "hedge", "climber") || habit == "bamboo" || Regex("^(tree|shrub|hedge)").containsMatchIn(habit)) return "woody"
    if (c == "lawn") return "none"
    if (plant.foliage == "deciduous") return "herb"
    if (plant.foliage == "semi") return "semi"
    return "none"
}

private fun polyMid(points: List<Point>): Triple<Double, Double, Double> {
    var l = 0.0
    for (i in 0 until points.size - 1) l += hypot(points[i + 1].x - points[i].x, points[i + 1].y - points[i].y)
    var half = l / 2
    for (i in 0 until points.size - 1) {
        val d = hypot(points[i + 1].x - points[i].x, points[i + 1].y - points[i].y)
        if (half <= d && d > 0) { val t = half / d; return Triple(points[i].x + (points[i + 1].x - points[i].x) * t, points[i].y + (points[i + 1].y - points[i].y) * t, l) }
        half -= d
    }
    return Triple(points[0].x, points[0].y, l)
}

private fun existingEntries(garden: Garden?, override: List<RenderExisting>?): List<RenderExisting> {
    val list = override ?: try { existingForRender(garden) } catch (e: Exception) { emptyList() }
    return list.filter { it.kind != "fence" && it.kind != "wall" && (it.plant != null || it.habit != null || it.kind in setOf("tree", "shrub", "hedge")) && (it.x.isFinite() || (it.points != null && it.points.size >= 2)) }
}

/** Hauteur affichée d'un groupe à un âge et un mois donnés + ancre au-dessus du sommet. */
fun applyGrowth(groups: List<LabelGroup>, age: Double = 1.0, month: Int? = null): List<LabelGroup> {
    val hf = heightFactor(age)
    val d = if (month != null) dormancyM(month) else 1.0
    return groups.map { g ->
        val season = when (g.seasonKind) { "herb" -> d; "semi" -> 0.6 + 0.4 * d; else -> 1.0 }
        val h = max(0.05, g.hAdult * (if (g.fixedH) 1.0 else hf) * season)
        g.copy(heightM = h, anchor = V3(g.anchor.x, max(h, MIN_ANCHOR_H) + ANCHOR_MARGIN, g.anchor.z))
    }
}

private class Raw(
    val source: String, val zoneId: String?, val zoneLabel: String, val plant: GlPlant?, val catalog: GlPlant?, val habit: String, val tree: Boolean,
    val essence: String, val plantId: String?, val name: String, val latin: String, var pts: List<Point>, var count: Int, val hAdult: Double,
    val fixedH: Boolean, val width: Double, val line: Boolean, val renderId: String, val ghost: Boolean, val entryId: String? = null,
)
private class Unit(val r: Raw, val pts: List<Point>, val count: Int, val individual: Boolean, val key: String)

/**
 * Groupes d'étiquettes d'un jardin : un par couple (zone, essence) ; les plantes existantes ont les leurs.
 * `lookup` : catalogue (fiches brutes).
 */
fun buildLabelGroups(garden: Garden?, lookup: PlantLookup = defaultPlantLookup, age: Double = 1.0, month: Int? = null, existing: List<RenderExisting>? = null): List<LabelGroup> {
    val g = garden ?: return emptyList()
    val rawGl: (String) -> GlPlant? = { id -> lookup(id)?.let { GlPlant.raw(it) } }
    val raw = ArrayList<Raw>()
    val treeCount = HashMap<String, Int>()
    fun addTrees(e: String, n: Int) { treeCount[e] = (treeCount[e] ?: 0) + n }

    for (zone in g.zones) {
        if (zone.shape == null || zone.plantings.isEmpty()) continue
        val placed = try { placePlants(g, zone, rawGl) } catch (e: Exception) { emptyList() }
        val byPlant = LinkedHashMap<String, Pair<GlPlant, ArrayList<Point>>>()
        for (p in placed) {
            if (p.plant.category == "lawn") continue
            byPlant.getOrPut(p.plantId) { p.plant to ArrayList() }.second.add(Point(p.x, p.y))
        }
        val declared = HashMap<String, Int>()
        for (pl in zone.plantings) declared[pl.plantId] = (declared[pl.plantId] ?: 0) + max(1, jsRound((pl.count ?: pl.quantity)?.toDouble()?.takeIf { it != 0.0 } ?: 1.0).toInt())
        val isLine = zone.shape is LineShape
        for ((pid, e) in byPlant) {
            val catalog = rawGl(pid) ?: e.first
            val habit = e.first.habitId
            val tree = isTreeHabit(habit)
            val count = declared[pid] ?: e.second.size
            if (tree) addTrees(pid, count)
            raw.add(Raw("zone", zone.id, zone.label, e.first, catalog, habit, tree, pid, pid, e.first.commonName.ifEmpty { pid }, e.first.latinName, e.second,
                count, e.first.heightAdult.let { if (it.isFinite() && it != 0.0) it else 1.0 }.let { if (e.first.heightAdult == 0.0) 0.0 else it }, false,
                e.first.widthAdult.let { if (it.isFinite() && it != 0.0) it else 1.0 }.let { if (e.first.widthAdult == 0.0) 0.0 else it }, isLine, pid, false))
        }
    }

    existingEntries(g, existing).forEachIndexed { i, e ->
        val plant = e.plant?.let { GlPlant.raw(it) }
        val hid = e.habit?.id
        val habit = if (hid != null && getHabit(hid)?.id == hid) hid else plant?.habitId ?: (if (e.kind == "tree") "tree-round" else if (e.kind == "hedge") "hedge-clipped" else "shrub-round")
        val tree = isTreeHabit(habit)
        val kd = getExistingKind(e.kind)
        val lab = e.label.trim()
        val typed = if (lab.isNotEmpty() && !(plant != null && kd != null && lab == kd.defaultLabel)) lab else ""
        val label = typed.ifEmpty { plant?.commonName?.ifEmpty { null } ?: kd?.defaultLabel?.ifEmpty { null } ?: "Plante existante" }
        val essence = plant?.id ?: "x:$label"
        if (tree) addTrees(essence, 1)
        val pts: List<Point>; var line = false
        if (e.points != null && e.points.size >= 2) {
            val mid = polyMid(e.points)
            pts = listOf(Point(mid.first, mid.second)) + spotsAlong(e.points, clampD(ceil(mid.third), 2.0, 40.0).toInt())
            line = true
        } else pts = listOf(Point(e.x, e.y))
        raw.add(Raw("existant", null, "", plant, plant, habit, tree, essence, plant?.id, label, plant?.latinName ?: "", pts, 1,
            if (e.height > 0) e.height else (plant?.heightAdult?.takeIf { it != 0.0 } ?: 3.0), true,
            if (e.width > 0) e.width else (plant?.widthAdult?.takeIf { it != 0.0 } ?: 2.0), line, "_ex_${e.id}", !e.keep, e.id))
    }

    val units = ArrayList<Unit>()
    for (r in raw) {
        if (r.tree && (treeCount[r.essence] ?: 0) <= MAX_INDIVIDUAL_TREES) {
            if (r.source == "zone") r.pts.forEachIndexed { i, p -> units.add(Unit(r, listOf(p), 1, true, "z:${r.zoneId}:${r.plantId}:$i")) }
            else units.add(Unit(r, r.pts, r.count, true, "x:${r.entryId}"))
        } else units.add(Unit(r, r.pts, r.count, false, if (r.source == "zone") "z:${r.zoneId}:${r.plantId}" else "x:${r.entryId}"))
    }

    val parent = IntArray(units.size) { it }
    fun find(i0: Int): Int { var i = i0; while (parent[i] != i) { parent[i] = parent[parent[i]]; i = parent[i] }; return i }
    fun near(a: Unit, b: Unit): Boolean {
        val A = a.pts; val B = b.pts
        val ax0 = A.minOf { it.x }; val ax1 = A.maxOf { it.x }; val ay0 = A.minOf { it.y }; val ay1 = A.maxOf { it.y }
        val bx0 = B.minOf { it.x }; val bx1 = B.maxOf { it.x }; val by0 = B.minOf { it.y }; val by1 = B.maxOf { it.y }
        if (ax0 - bx1 > MERGE_DISTANCE || bx0 - ax1 > MERGE_DISTANCE || ay0 - by1 > MERGE_DISTANCE || by0 - ay1 > MERGE_DISTANCE) return false
        for (p in A) for (q in B) if (hypot(p.x - q.x, p.y - q.y) < MERGE_DISTANCE) return true
        return false
    }
    for (i in units.indices) {
        if (units[i].individual) continue
        for (j in i + 1 until units.size) {
            if (units[j].individual || units[i].r.essence != units[j].r.essence || units[i].r.source != units[j].r.source) continue
            if (find(i) != find(j) && near(units[i], units[j])) parent[find(j)] = find(i)
        }
    }
    val clusters = LinkedHashMap<Int, ArrayList<Unit>>()
    units.forEachIndexed { i, u -> clusters.getOrPut(find(i)) { ArrayList() }.add(u) }

    val out = ArrayList<LabelGroup>()
    for (members0 in clusters.values) {
        val members = members0.sortedWith { a, b -> a.key.compareTo(b.key) }
        val first = members[0]
        val pts = members.flatMap { it.pts }
        val cx = pts.sumOf { it.x } / pts.size; val cy = pts.sumOf { it.y } / pts.size
        var ax = cx; var ay = cy
        if (members.all { it.r.line }) {
            var best = Double.POSITIVE_INFINITY
            for (p in pts) { val d = hypot(p.x - cx, p.y - cy); if (d < best) { best = d; ax = p.x; ay = p.y } }
        }
        val width = members.maxOf { it.r.width }
        val radius = max(0.3, pts.maxOf { hypot(it.x - ax, it.y - ay) } + width / 2)
        val hAdult = members.maxOf { it.r.hAdult }
        val count = members.sumOf { it.count }
        val zoneIds = members.mapNotNull { it.r.zoneId }.distinct()
        val plant = first.r.catalog ?: first.r.plant
        val colors = LabelColors(
            plant?.flowerColor?.ifEmpty { null },
            plant?.foliageColor?.ifEmpty { null } ?: plant?.let { FOLIAGE_DEFAULT[it.category] } ?: "#5a9a45",
        )
        val isLineGroup = members.all { it.r.line }
        val footprint = if (isLineGroup) 2 * radius * max(width, 1.0) else PI * radius * radius
        val priority = hAdult * footprint + (if (first.r.tree) 12 else 0) + (if (first.r.source == "existant") 6 else 0) + min(count, 40) * 0.1
        val key = if (members.size > 1) "m:${first.r.essence}:${first.key}" else first.key
        out.add(LabelGroup(
            key, first.r.plantId, if (zoneIds.size == 1) zoneIds[0] else null, first.r.name, first.r.latin, count, hAdult, width,
            V3(ax, hAdult + ANCHOR_MARGIN, ay), radius, priority, colors, first.r.habit, first.r.source, first.r.essence,
            members.map { it.r.renderId }.distinct(), zoneIds.map { id -> LabelZone(id, members.firstOrNull { it.r.zoneId == id }?.r?.zoneLabel ?: "") },
            plant?.bloom ?: emptyList(), plant?.priceEur?.takeIf { it.isFinite() }, plant?.priceUnit?.ifEmpty { null } ?: "plant",
            PhotoRef((first.r.plantId ?: first.r.essence), first.r.name, first.r.latin, plant?.wiki?.ifEmpty { null }),
            first.individual, first.r.tree, members.all { it.r.ghost }, hAdult, members.all { it.r.fixedH }, seasonKindOf(plant, first.r.habit),
        ))
    }
    out.sortWith { a, b -> val c = b.priority.compareTo(a.priority); if (c != 0) c else if (a.key < b.key) -1 else 1 }
    return applyGrowth(out, age, month)
}

/** Ids des maillages à mettre en évidence pour une essence. */
fun renderIdsOfEssence(groups: List<LabelGroup>, essence: String): Set<String> {
    val ids = LinkedHashSet<String>()
    for (g in groups) if (g.essence == essence) ids.addAll(g.renderIds)
    return ids
}

data class FicheRow(val label: String, val value: String)

fun ficheRows(g: LabelGroup): List<FicheRow> {
    val rows = ArrayList<FicheRow>()
    if (g.source == "existant") rows.add(FicheRow("Origine", if (g.ghost) "Plante existante (à retirer)" else "Plante existante"))
    else rows.add(FicheRow("Quantité", "${g.count} plant${if (g.count > 1) "s" else ""}"))
    rows.add(FicheRow("Hauteur", "${formatHeight(g.hAdult)} à maturité"))
    val bl = Pricing.bloomRangeText(g.bloom)
    if (bl.isNotEmpty()) rows.add(FicheRow("Floraison", bl.replace(Regex("^floraison "), "")))
    if (g.priceEur != null && g.source != "existant") {
        val unit = if (g.priceUnit == "m2") "le m²" else if (g.priceUnit == "bulb") "le bulbe" else "le plant"
        rows.add(FicheRow("Prix", "${Pricing.formatEuro(g.priceEur)} $unit${if (g.priceUnit != "m2" && g.count > 1) " (≈ ${Pricing.formatEuro(g.priceEur * g.count, 0)})" else ""}"))
    }
    val zl = g.zones.map { it.label }.filter { it.isNotEmpty() }
    if (zl.isNotEmpty()) rows.add(FicheRow(if (zl.size > 1) "Zones" else "Zone", zl.joinToString(", ")))
    return rows
}

// ───────────── désencombrement ─────────────
object LABEL { const val h1 = 24.0; const val h2 = 38.0; const val padX = 9.0; const val dot = 24.0; const val maxW = 200.0; const val gap = 10.0; const val fontPx = 12.0; const val latinPx = 10.5 }
object MAX_LABELS { const val desktop = 14; const val mobile = 8; const val dense = 5 }
private const val HYST = 2.5
private const val DENSE_AREA_PER_CANDIDATE = 12000.0
private const val FAR_RATIO = 3.0

fun estimateWidth(text: String?, size: Double = 12.0, italic: Boolean = false): Double = (text ?: "").length * size * (if (italic) 0.54 else 0.6) + 2

data class Rect(val x: Double, val y: Double, val w: Double, val h: Double)
data class Projected(val x: Double, val y: Double, val behind: Boolean = false, val visible: Boolean = true)
data class Placement(val key: String, val group: LabelGroup, val ax: Double, val ay: Double, val rect: Rect, val lines: Int, val latin: Boolean, val slot: Int)

private fun overlaps(a: Rect, b: Rect, pad: Double) = a.x < b.x + b.w + pad && b.x < a.x + a.w + pad && a.y < b.y + b.h + pad && b.y < a.y + a.h + pad

class DeclutterOptions(
    val viewportX: Double = 0.0, val viewportY: Double = 0.0, val viewportW: Double = 1280.0, val viewportH: Double = 800.0,
    val maxLabels: Int? = null, val mobile: Boolean = false, val dense: Boolean? = null, val pad: Double? = null, val edge: Double = 6.0,
    val measure: (String, Double, Boolean) -> Double = { t, size, italic -> estimateWidth(t, size, italic) },
    val previous: Map<String, Int> = emptyMap(), val safe: List<Rect> = emptyList(), val latin: Boolean = false, val distance: Double? = null,
)

fun declutter(groups: List<LabelGroup>, projected: Map<String, Projected>, o: DeclutterOptions = DeclutterOptions()): List<Placement> {
    val pad = max(4.0, o.pad ?: 4.0)
    val edge = o.edge
    val x0 = o.viewportX + edge; val x1 = o.viewportX + o.viewportW - edge; val y0 = o.viewportY + edge; val y1 = o.viewportY + o.viewportH - edge
    class C(val g: LabelGroup, val p: Projected, val score: Double)
    val cands = ArrayList<Pair<LabelGroup, Projected>>()
    for (g in groups) {
        val p = projected[g.key] ?: continue
        if (p.behind || !p.visible || !p.x.isFinite() || !p.y.isFinite()) continue
        if (p.x < x0 || p.x > x1 || p.y < y0 || p.y > y1) continue
        cands.add(g to p)
    }
    val far = o.distance != null && o.distance.isFinite() && o.distance > FAR_RATIO
    val dense = o.dense ?: (cands.size * DENSE_AREA_PER_CANDIDATE > o.viewportW * o.viewportH)
    var cap = o.maxLabels ?: (if (o.mobile) MAX_LABELS.mobile else MAX_LABELS.desktop)
    if (dense && o.maxLabels == null) cap = min(cap, MAX_LABELS.dense)
    if (far) cap = max(3, ceil(cap * 0.5).toInt())
    val pool = cands.map { (g, p) -> C(g, p, g.priority * (if (o.previous.containsKey(g.key)) HYST else 1.0)) }
        .sortedWith { a, b -> val c = b.score.compareTo(a.score); if (c != 0) c else if (a.g.key < b.g.key) -1 else 1 }
    val accepted = ArrayList<Rect>(); val out = ArrayList<Placement>()
    val wantLatin = o.latin && !far
    for (c in pool) {
        val g = c.g; val p = c.p
        if (out.size >= cap) break
        val tryLines = if (wantLatin && g.latin.isNotEmpty()) listOf(2, 1) else listOf(1)
        var placed: Placement? = null
        for (lines in tryLines) {
            val h = if (lines == 2) LABEL.h2 else LABEL.h1
            val tw = max(o.measure(g.name, LABEL.fontPx, false), if (lines == 2) o.measure(g.latin, LABEL.latinPx, true) else 0.0)
            val w = min(LABEL.maxW, ceil(tw + LABEL.padX * 2 + LABEL.dot))
            val slotsY = doubleArrayOf(p.y - LABEL.gap - h, p.y - LABEL.gap - 2 * h - pad, p.y + LABEL.gap, p.y + LABEL.gap + h + pad)
            val order = mutableListOf(0, 1, 2, 3)
            o.previous[g.key]?.let { s -> order.remove(s); order.add(0, s) }
            for (s in order) {
                val rect = Rect(clampD(p.x - w / 2, x0, max(x0, x1 - w)), slotsY[s], w, h)
                if (rect.y < y0 || rect.y + h > y1) continue
                if (o.safe.any { overlaps(rect, it, pad) }) continue
                if (accepted.any { overlaps(rect, it, pad) }) continue
                placed = Placement(g.key, g, p.x, p.y, rect, lines, lines == 2, s)
                break
            }
            if (placed != null) break
        }
        if (placed != null) { accepted.add(placed.rect); out.add(placed) }
    }
    return out
}

/** Clés des groupes dont l'ancre est cachée, depuis la caméra, par un autre groupe de plantes. */
fun occludedKeys(groups: List<LabelGroup>, cam: V3?, keep: String? = null): Set<String> {
    val out = LinkedHashSet<String>()
    if (cam == null || !listOf(cam.x, cam.y, cam.z).all { it.isFinite() }) return out
    val gs = groups.filter { it.radius.isFinite() && it.heightM.isFinite() }
    for (a in gs) {
        if (keep != null && a.key == keep) continue
        val dx = a.anchor.x - cam.x; val dz = a.anchor.z - cam.z; val dy = a.anchor.y - cam.y
        val A = dx * dx + dz * dz
        for (b in gs) {
            if (b === a) continue
            val r = max(0.05, b.radius * OCCLUDE_RADIUS_RATIO)
            val fx = cam.x - b.anchor.x; val fz = cam.z - b.anchor.z
            var t0: Double; var t1: Double
            if (A < 1e-9) { if (fx * fx + fz * fz > r * r) continue; t0 = 0.0; t1 = 1.0 } else {
                val B = 2 * (fx * dx + fz * dz); val C = fx * fx + fz * fz - r * r
                val disc = B * B - 4 * A * C
                if (disc <= 0) continue
                val s = sqrt(disc); t0 = (-B - s) / (2 * A); t1 = (-B + s) / (2 * A)
            }
            t0 = max(0.0, t0); t1 = min(0.98, t1)
            if (t0 >= t1) continue
            val y0 = cam.y + dy * t0; val y1 = cam.y + dy * t1
            if (min(y0, y1) < b.heightM) { out.add(a.key); break }
        }
    }
    return out
}

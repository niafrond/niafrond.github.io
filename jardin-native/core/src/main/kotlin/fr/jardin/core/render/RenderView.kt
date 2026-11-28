package fr.jardin.core.render

import fr.jardin.core.*
import kotlin.math.*

// Vues isométriques (axonométrie depuis chaque coin) et élévations de face (port simplifié de jardin/render3d.js),
// algorithme du peintre, produites sous forme de primitives 2D.

data class ViewDef(val id: String, val label: String)
val VIEWS = listOf(
    ViewDef("top", "Dessus"), ViewDef("iso-ne", "Iso NE"), ViewDef("iso-se", "Iso SE"), ViewDef("iso-sw", "Iso SO"), ViewDef("iso-nw", "Iso NO"),
    ViewDef("front-s", "Face S"), ViewDef("front-w", "Face O"), ViewDef("front-n", "Face N"), ViewDef("front-e", "Face E"),
)
private val CAMS = mapOf("iso-ne" to (1.0 to 1.0), "iso-se" to (1.0 to -1.0), "iso-sw" to (-1.0 to -1.0), "iso-nw" to (-1.0 to 1.0),
    "front-s" to (0.0 to -1.0), "front-w" to (-1.0 to 0.0), "front-n" to (0.0 to 1.0), "front-e" to (1.0 to 0.0))
val VIEW_TEXT = mapOf(
    "top" to "vue de dessus", "iso-ne" to "isométrique depuis le nord-est", "iso-se" to "isométrique depuis le sud-est",
    "iso-sw" to "isométrique depuis le sud-ouest", "iso-nw" to "isométrique depuis le nord-ouest",
    "front-s" to "élévation vue du sud", "front-w" to "élévation vue de l’ouest", "front-n" to "élévation vue du nord", "front-e" to "élévation vue de l’est",
)

/** Caméra orthographique : repère écran en mètres (sy vers le bas), profondeur croissante vers le fond. */
class Camera(view: String, northAngle: Double, elevDeg: Double) {
    private val ex: Double; private val ey: Double; private val nx: Double; private val ny: Double
    val ce: Double; val cn: Double; private val de: Double; private val dn: Double; private val re: Double; private val rn: Double
    val cs: Double; val sn: Double
    init {
        val a = northAngle * PI / 180
        ex = cos(a); ey = sin(a); nx = sin(a); ny = -cos(a)
        val (e0, n0) = CAMS.getValue(view)
        val l = hypot(e0, n0); ce = e0 / l; cn = n0 / l; de = -ce; dn = -cn; re = dn; rn = -de
        val th = elevDeg * PI / 180; cs = cos(th); sn = sin(th)
    }
    private fun compE(x: Double, y: Double) = x * ex + y * ey
    private fun compN(x: Double, y: Double) = x * nx + y * ny
    fun depth(x: Double, y: Double) = compE(x, y) * de + compN(x, y) * dn
    /** (sx, sy, profondeur). */
    fun proj(x: Double, y: Double, z: Double): DoubleArray {
        val dp = depth(x, y)
        return doubleArrayOf(compE(x, y) * re + compN(x, y) * rn, -(z * cs + dp * sn), dp)
    }
    fun facing(px: Double, py: Double) = compE(px, py) * ce + compN(px, py) * cn
}

private val LIGHT = run { val v = doubleArrayOf(-0.5, -0.5, 0.72); val n = sqrt(v.sumOf { it * it }); v.map { it / n } }
private fun shade(hex: String, e: Double, n: Double, z: Double): String {
    val d = e * LIGHT[0] + n * LIGHT[1] + z * LIGHT[2]
    val k = (0.55 + 0.5 * max(0.0, d)).coerceIn(0.5, 1.03)
    return if (k < 1) darken(hex, 1 - k) else lighten(hex, (k - 1) * 4)
}

private val ITEM_H = mapOf(
    "bench" to 0.45, "table" to 0.75, "table_round" to 0.75, "chair" to 0.9, "lounge" to 0.6, "sunbed" to 0.35, "hammock" to 1.6, "bbq" to 0.9, "firepit" to 0.35,
    "composter" to 0.9, "rain_tank" to 1.5, "planter" to 0.5, "raised_bed" to 0.4, "woodpile" to 1.3, "clothesline" to 1.8, "mailbox" to 1.1, "light" to 2.2,
    "fountain" to 1.0, "swing" to 2.3, "trampoline" to 0.9, "sandbox" to 0.25, "playhouse" to 1.8, "shed_item" to 2.3, "greenhouse" to 2.0, "pergola" to 2.4, "gazebo" to 2.5, "parasol" to 2.5,
)

data class ViewOpts(
    val view: String = "iso-se", val month: Int? = null, val age: String = "adult", val layers: RenderLayers = RenderLayers(dims = false, sun = false, budget = false),
    val width: Double = 1000.0, val height: Double = 760.0, val elevation: Double? = null, val lookup: PlantLookup = defaultPlantLookup,
)

private class Draw(val depth: Double, val fn: (T) -> List<Prim>)
private class T(val ox: Double, val oy: Double, val s: Double) {
    fun p(a: DoubleArray) = Point(ox + a[0] * s, oy + a[1] * s)
    fun x(m: Double) = ox + m * s
    fun y(m: Double) = oy + m * s
}

private fun segBox(a: Point, b: Point, thick: Double): List<Point> {
    val dx = b.x - a.x; val dy = b.y - a.y; val L = hypot(dx, dy).let { if (it == 0.0) 1.0 else it }
    val ux = dx / L; val uy = dy / L; val nx = -uy * thick / 2; val ny = ux * thick / 2; val ex = ux * thick / 2; val ey = uy * thick / 2
    return listOf(Point(a.x - ex + nx, a.y - ey + ny), Point(b.x + ex + nx, b.y + ey + ny), Point(b.x + ex - nx, b.y + ey - ny), Point(a.x - ex - nx, a.y - ey - ny))
}

/** Vue isométrique / élévation (la vue « top » renvoie le plan illustré). */
fun renderView(garden: Garden, opts: ViewOpts = ViewOpts()): Scene {
    val view = if (opts.view == "top" || CAMS.containsKey(opts.view)) opts.view else "top"
    val lookup = opts.lookup
    if (view == "top") return renderPlan(garden, PlanOpts("illustrated", opts.age, opts.month, opts.layers, opts.width, opts.height, lookup, "Vue du dessus"))
    val age = if (opts.age == "young") "young" else "adult"
    val month = normMonth(opts.month)
    val L = opts.layers
    val W = max(320.0, jsRound(opts.width)); val H = max(240.0, jsRound(opts.height))
    val northAngle = garden.context.northAngle
    val front = view.startsWith("front")
    val elev = (opts.elevation ?: if (front) 0.0 else 35.0).coerceIn(0.0, 85.0)
    val cam = Camera(view, northAngle, elev)
    val flat = elev < 6
    val sv = shadowDir(northAngle)
    val slab = if (front) 0.5 else 0.35
    val zones = garden.zones
    val draws = ArrayList<Draw>(); val ground = ArrayList<(T) -> List<Prim>>(); val shadows = ArrayList<List<DoubleArray>>(); val labels = ArrayList<Pair<DoubleArray, String>>()
    var x0 = Double.POSITIVE_INFINITY; var y0 = Double.POSITIVE_INFINITY; var x1 = Double.NEGATIVE_INFINITY; var y1 = Double.NEGATIVE_INFINITY
    fun grow(p: DoubleArray) { x0 = min(x0, p[0]); x1 = max(x1, p[0]); y0 = min(y0, p[1]); y1 = max(y1, p[1]) }
    fun pr(x: Double, y: Double, z: Double = 0.0) = cam.proj(x, y, z)
    fun add(d: Double, pts: List<DoubleArray>, fn: (T) -> List<Prim>) { pts.forEach(::grow); draws.add(Draw(d, fn)) }
    fun poly(t: T, pts: List<DoubleArray>) = pts.map { t.p(it) }

    // terrain
    val closed = garden.boundaryClosed && garden.boundary.size >= 3
    var lot: List<Point>? = if (closed) garden.boundary else null
    if (lot == null) {
        val pts = ArrayList<Point>(garden.boundary)
        for (z in zones) z.shape?.let { pts.addAll(shapePolygon(it, 16)) }
        for (o in garden.obstacles) o.points?.let { pts.addAll(it) }
        val b = if (pts.isNotEmpty()) bounds(pts) else Bounds(0.0, 0.0, 10.0, 8.0, 10.0, 8.0)
        lot = listOf(Point(b.minX - 0.5, b.minY - 0.5), Point(b.maxX + 0.5, b.minY - 0.5), Point(b.maxX + 0.5, b.maxY + 0.5), Point(b.minX - 0.5, b.maxY + 0.5))
    }
    val lotC = centroid(lot)
    val lotTop = lot.map { pr(it.x, it.y, 0.0) }
    (lotTop + lot.map { pr(it.x, it.y, -slab) }).forEach(::grow)
    run {
        class F(val d: Double, val a: Point, val b: Point, val e: Double, val n: Double)
        val faces = ArrayList<F>()
        for (i in lot.indices) {
            val a = lot[i]; val b = lot[(i + 1) % lot.size]
            val dx = b.x - a.x; val dy = b.y - a.y; val l = hypot(dx, dy).let { if (it == 0.0) 1.0 else it }
            var nx = dy / l; var ny = -dx / l
            if (nx * ((a.x + b.x) / 2 - lotC.x) + ny * ((a.y + b.y) / 2 - lotC.y) < 0) { nx = -nx; ny = -ny }
            if (cam.facing(nx, ny) <= 0.001) continue
            faces.add(F(cam.depth((a.x + b.x) / 2, (a.y + b.y) / 2), a, b, nx, ny))
        }
        faces.sortByDescending { it.d }
        for (fc in faces) {
            val pts = listOf(pr(fc.a.x, fc.a.y, 0.0), pr(fc.b.x, fc.b.y, 0.0), pr(fc.b.x, fc.b.y, -slab), pr(fc.a.x, fc.a.y, -slab))
            val strip = listOf(pr(fc.a.x, fc.a.y, 0.0), pr(fc.b.x, fc.b.y, 0.0), pr(fc.b.x, fc.b.y, -0.07), pr(fc.a.x, fc.a.y, -0.07))
            ground.add { t -> listOf(PPoly(poly(t, pts), fill = shade("#8a6a48", fc.e, fc.n, 0.0), stroke = "#4e3b28", strokeWidth = 0.7, round = true, tag = "slab"), PPoly(poly(t, strip), fill = shade("#5f8f3f", fc.e, fc.n, 0.0), tag = "slab")) }
        }
    }
    ground.add { t -> listOf(PPoly(poly(t, lotTop), fill = if (flat) "#8fbf62" else "#a9cf7c", stroke = "#3d5a2a", strokeWidth = 1.2, round = true, tag = "lot")) }

    fun addBox(fp: List<Point>, z0: Double, z1: Double, wall: String, roof: String, alpha: Double = 1.0, tag: String = "box", noShadow: Boolean = false, noRoof: Boolean = false) {
        if (fp.size < 3 || z1 <= z0) return
        val c = centroid(fp)
        for (i in fp.indices) {
            val a = fp[i]; val b = fp[(i + 1) % fp.size]
            val dx = b.x - a.x; val dy = b.y - a.y; val l = hypot(dx, dy)
            if (l < 1e-6) continue
            var nx = dy / l; var ny = -dx / l
            if (nx * ((a.x + b.x) / 2 - c.x) + ny * ((a.y + b.y) / 2 - c.y) < 0) { nx = -nx; ny = -ny }
            val fac = cam.facing(nx, ny)
            val vis = fac > 0.001
            if (!(vis || (alpha < 1 && fac < -0.001))) continue
            val pts = listOf(pr(a.x, a.y, z0), pr(b.x, b.y, z0), pr(b.x, b.y, z1), pr(a.x, a.y, z1))
            val col = if (vis) shade(wall, nx * cam_e(cam, nx, ny), 0.0, 0.0) else darken(wall, 0.3)
            val d = cam.depth((a.x + b.x) / 2, (a.y + b.y) / 2) + if (vis) 0.0 else 0.5
            add(d, pts) { t -> listOf(PPoly(poly(t, pts), fill = col, fillOpacity = alpha, stroke = darken(wall, 0.45), strokeWidth = 0.6, round = true, tag = tag)) }
        }
        if (!noRoof) {
            val top = fp.map { pr(it.x, it.y, z1) }
            val col = shade(roof, 0.0, 0.0, 1.0)
            add(top.minOf { it[2] } - 0.03, top) { t -> listOf(PPoly(poly(t, top), fill = col, fillOpacity = alpha, stroke = darken(roof, 0.4), strokeWidth = 0.6, round = true, tag = tag)) }
        }
        if (!noShadow && z1 > 0.3) {
            val len = (z1 - z0) * 0.8
            shadows.add((fp + fp.map { Point(it.x + sv.x * len, it.y + sv.y * len) }).let { hullOf(it) }.map { pr(it.x, it.y, 0.0) })
        }
    }

    // zones à plat
    val FLAT_H = mapOf("terrace" to 0.12, "path" to 0.04, "pool" to 0.02, "pond" to 0.02)
    val sortedZones = zones.sortedBy { if (getZoneType(it.type)?.layer == "canopy") 1 else 0 }
    val placements = sortedZones.associateWith { z -> if (z.shape != null) placePlants(garden, z, lookup, age, 90) else emptyList() }
    for (z in sortedZones) {
        val t = getZoneType(z.type) ?: continue
        val shape = z.shape ?: continue
        val zp = shapePolygon(shape, 32)
        if (zp.size < 3) continue
        val water = z.type == "pond" || z.type == "pool"
        val canopy = t.layer == "canopy"
        if (isAbovePool(z)) {
            val h = zoneHeight(z).takeIf { it > 0 } ?: 1.2
            addBox(zp, 0.0, h, "#c9d3d8", "#4aa3d8", tag = "pool", noRoof = false)
        } else if (flat) {
            if (!canopy && z.type in FLAT_H) addBox(zp, 0.0, if (z.type == "terrace") max(0.12, zoneHeight(z)) else FLAT_H.getValue(z.type), if (water) "#3a8fc4" else t.color, if (water) "#4aa3d8" else t.color, tag = "zone", noShadow = true)
        } else {
            val top = zp.map { pr(it.x, it.y, if (water) -0.02 else 0.01) }; top.forEach(::grow)
            ground.add { tt -> listOf(PPoly(poly(tt, top), fill = if (water) "#4aa3d8" else t.color, fillOpacity = if (canopy) 0.32 else 0.96, stroke = darken(t.color, 0.4), strokeWidth = 0.9, round = true, tag = "zone")) }
        }
        for (pp in placements.getValue(z)) {
            if (!pp.fill || flat) continue
            val st = plantState(pp.plant, month)
            val top = zp.map { pr(it.x, it.y, 0.012) }; top.forEach(::grow)
            ground.add { tt -> listOf(PPoly(poly(tt, top), fill = st.foliage, fillOpacity = 0.7, tag = "lawn")) }
        }
        if (L.zoneNames && !flat && polygonArea(zp) > 1.2) { val c = centroid(zp); labels.add(pr(c.x, c.y, 0.05) to z.label.ifEmpty { t.label }) }
    }

    // linéaires : murs, clôtures, haies, contour, existants
    class Lin(val kind: String, val a: Point, val b: Point, val height: Double?, val material: String?, val ghost: Boolean = false)
    val linear = ArrayList<Lin>()
    for (o in garden.obstacles) if ((o.kind == "wall" || o.kind == "fence") && (o.points?.size ?: 0) >= 2) for (i in 0 until o.points!!.size - 1) linear.add(Lin(o.kind, o.points[i], o.points[i + 1], o.height, o.material))
    for (e in edgeObstacles(garden)) { val ep = e.points ?: continue; if (ep.size >= 2) linear.add(Lin(e.kind, ep[0], ep[1], e.height, garden.boundaryEdges.getOrNull(e.edge ?: -1)?.material)) }
    for (e in garden.existing) if ((e.kind == "fence" || e.kind == "wall") && (e.points?.size ?: 0) >= 2) for (i in 0 until e.points!!.size - 1) linear.add(Lin(e.kind, e.points[i], e.points[i + 1], e.height, e.material, !e.keep))
    val LIN = mapOf("wall" to Triple(0.25, 2.0, "#bdb4a8"), "fence" to Triple(0.07, 1.2, "#a77c5a"), "hedge" to Triple(0.6, 1.8, "#3f8f4a"))
    val MATCOL = mapOf("wood" to "#a0724a", "metal" to "#4a5459", "concrete" to "#c8c8c3", "mesh" to "#9aa6ab", "stone" to "#a89f91", "brick" to "#b5593c")
    for (l in linear) {
        val spec = LIN[l.kind] ?: continue
        val h = if (l.height != null && l.height > 0) l.height else spec.second
        var wall = spec.third; var alpha = if (l.kind == "fence") 0.92 else 1.0
        if (l.kind == "wall" || l.kind == "fence") {
            val m = materialOf(l.kind, l.material) ?: "wood"
            wall = MATCOL[m] ?: wall
            if (m == "metal") alpha = 0.5 else if (m == "mesh") alpha = 0.28
            if (l.ghost) alpha *= 0.5
        }
        addBox(segBox(l.a, l.b, spec.first), 0.0, h, wall, lighten(wall, 0.12), alpha, "linear-${l.kind}")
    }
    for (o in garden.obstacles) {
        val pts = o.points
        if ((o.kind == "house" || o.kind == "shed") && pts != null && pts.size >= 3) {
            val house = o.kind == "house"
            addBox(pts, 0.0, obstacleHeight(o), if (house) "#ece3d4" else "#a1887f", if (house) "#b5654a" else "#6d4c41", tag = "obstacle-${o.kind}")
        } else if (o.kind == "tree" && o.center != null) {
            val H0 = obstacleHeight(o); val a = o.radius?.takeIf { it > 0 } ?: 1.5
            addTree(draws, ::grow, cam, o.center.x, o.center.y, H0, a, PlantState(month, "#4f8f3a", null, false, false, true), "#4f8f3a", shadows, sv, "existing-tree")
        }
    }
    for (it in garden.items) {
        val k = getItemKind(it.kind) ?: continue
        val fp = itemPolygon(it)
        val base = ITEM_H[it.kind] ?: k.height ?: 0.5
        val h = if (it.height != null && it.height > 0) base * (it.height / defaultItemHeight(it.kind).let { d -> if (d > 0) d else base }) else base
        val col = k.color
        when (it.kind) {
            "parasol" -> {
                val r = it.radius?.takeIf { x -> x > 0 } ?: 1.5
                val top = (0 until 18).map { i -> pr(it.x + cos(i / 18.0 * 2 * PI) * r, it.y + sin(i / 18.0 * 2 * PI) * r, h) }
                val base0 = pr(it.x, it.y, 0.0)
                add(cam.depth(it.x, it.y), top + listOf(base0)) { t -> listOf(PPoly(listOf(t.p(base0), t.p(pr(it.x, it.y, h + 0.25))), false, stroke = "#5d4037", strokeWidth = 2.0, tag = "item"), PPoly(poly(t, top), fill = col, stroke = darken(col, 0.4), strokeWidth = 0.7, tag = "item")) }
            }
            "pergola", "gazebo" -> {
                for (p in fp) addBox(segBox(p, Point(p.x + 0.001, p.y), 0.12), 0.0, h, "#8d6e63", "#a1887f", noShadow = true, tag = "item")
                addBox(fp, h - 0.12, h, col, col, 0.6, "item", true)
            }
            "greenhouse" -> addBox(fp, 0.0, h, "#b2dfdb", "#cfeeea", 0.55, "item")
            "planter", "raised_bed" -> addBox(fp, 0.0, h, "#a1887f", "#6b8f3a", tag = "item")
            "light" -> { val b0 = pr(it.x, it.y, 0.0); val t0 = pr(it.x, it.y, h); add(cam.depth(it.x, it.y), listOf(b0, t0)) { t -> listOf(PPoly(listOf(t.p(b0), t.p(t0)), false, stroke = "#455a64", strokeWidth = 2.0, tag = "item"), PCircle(t.p(t0).x, t.p(t0).y, 3.0, fill = "#fff176", stroke = "#8d6e00", strokeWidth = 0.6, tag = "item")) } }
            else -> addBox(fp, 0.0, h, col, lighten(col, 0.2), tag = "item")
        }
    }
    for (op in garden.openings) {
        val g = openingGeometry(garden, op) ?: continue
        val k = getOpeningKind(op.kind) ?: continue
        val h = when (op.kind) { "garage" -> 2.2; "door" -> 2.1; "wicket" -> 1.3; else -> 1.6 }
        for (sgn in listOf(1.0, -1.0)) {
            if (cam.facing(g.normal.x * sgn, g.normal.y * sgn) <= 0.001) continue
            val off = 0.13 * sgn
            val a = Point(g.a.x + g.normal.x * off, g.a.y + g.normal.y * off); val b = Point(g.b.x + g.normal.x * off, g.b.y + g.normal.y * off)
            val pts = listOf(pr(a.x, a.y, 0.0), pr(b.x, b.y, 0.0), pr(b.x, b.y, h), pr(a.x, a.y, h))
            add(cam.depth(g.center.x, g.center.y) - 2, pts) { t -> listOf(PPoly(poly(t, pts), fill = k.color, stroke = darken(k.color, 0.5), strokeWidth = 0.8, tag = "opening")) }
        }
    }
    // végétation
    for (z in sortedZones) for (pp in placements.getValue(z)) {
        if (pp.fill) continue
        val st = plantState(pp.plant, month)
        val kind = plantKind(pp.plant)
        val Hm = plantHeightM(pp.plant, age); val a = max(0.1, pp.r)
        if (kind == "tree") addTree(draws, ::grow, cam, pp.x, pp.y, Hm, a, st, st.foliage, shadows, sv, "plant", pp)
        else addDome(draws, ::grow, cam, pp.x, pp.y, Hm, a, st, st.foliage, shadows, sv, kind, pp)
    }

    // cadrage
    val legendOn = L.legend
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
    val fr = makeFrame(W, H, legendOn, { c -> buildLegendItems(garden, lookup, c, false, itemsExtra) })
    val bw = max(0.1, x1 - x0); val bh = max(0.1, y1 - y0)
    val pad = 22.0
    val s = min((fr.aw - pad * 2) / bw, (fr.ah - pad * 2) / bh).let { if (it.isFinite() && it > 0) it else 1.0 }
    val t = T(fr.ax + (fr.aw - bw * s) / 2 - x0 * s, fr.ay + (fr.ah - bh * s) / 2 - y0 * s, s)

    val out = ArrayList<Prim>()
    if (L.frame) out.add(PPoly(rect(fr.ax, fr.ay, fr.aw, fr.ah), stroke = "#c8c8c8", strokeWidth = 0.6, tag = "frame"))
    for (g in ground) out.addAll(g(t))
    for (sh in shadows) out.add(PPoly(sh.map { t.p(it) }, fill = "#000000", fillOpacity = 0.16, tag = "shadow"))
    for (d in draws.sortedByDescending { it.depth }) out.addAll(d.fn(t))
    if (L.zoneNames) for ((p, txt) in labels) out.add(PText(t.x(p[0]), t.y(p[1]), txt, 12.0, true, "middle", "#14210f", halo = "#ffffff", tag = "zone-name"))
    if (L.frame) northPrims(fr.ax + fr.aw - 34, fr.ay + 40, northAngle, out)
    out.addAll(fr.legend)
    val line2 = "Vue ${VIEW_TEXT[view]} · ${if (age == "young") "jeunes plants" else "à maturité"} · ${monthLabel(month)}"
    if (!L.cartouche) out.add(PText(W / 2, H - fr.margin - fr.cartH / 2 + 6, VIEWS.first { it.id == view }.label, 22.0, true, "middle", "#222233", tag = "caption"))
    else cartouchePrims(garden, W, H, fr.margin, fr.cartH, line2, "", out)
    return Scene(W, H, "#e9f0d7", out)
}

/** Projection de la dalle du terrain en mètres-écran, normalisée (pour les tests golden). */
fun projectLot(garden: Garden, view: String, elev: Double? = null): List<Point> {
    val cam = Camera(view, garden.context.northAngle, elev ?: if (view.startsWith("front")) 0.0 else 35.0)
    return garden.boundary.map { val p = cam.proj(it.x, it.y, 0.0); Point(p[0], p[1]) }
}

private fun cam_e(cam: Camera, nx: Double, ny: Double): Double = 1.0.also { cam.facing(nx, ny) }

private fun hullOf(points: List<Point>): List<Point> {
    val p = points.sortedWith(compareBy({ it.x }, { it.y }))
    if (p.size < 3) return p
    fun cross(o: Point, a: Point, b: Point) = (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
    val lo = ArrayList<Point>(); for (q in p) { while (lo.size >= 2 && cross(lo[lo.size - 2], lo[lo.size - 1], q) <= 0) lo.removeAt(lo.size - 1); lo.add(q) }
    val up = ArrayList<Point>(); for (q in p.reversed()) { while (up.size >= 2 && cross(up[up.size - 2], up[up.size - 1], q) <= 0) up.removeAt(up.size - 1); up.add(q) }
    return lo.dropLast(1) + up.dropLast(1)
}

private fun ellipseMeters(cx: Double, cy: Double, r: Double, cam: Camera, n: Int = 14) =
    (0 until n).map { i -> cam.proj(cx + cos(i.toDouble() / n * 2 * PI) * r, cy + sin(i.toDouble() / n * 2 * PI) * r, 0.0) }

private fun addTree(
    draws: MutableList<Draw>, grow: (DoubleArray) -> Unit, cam: Camera, x: Double, y: Double, Hm: Double, a: Double, st: PlantState, fo: String,
    shadows: MutableList<List<DoubleArray>>, sv: Point, tag: String, pp: PlacedPlant? = null,
) {
    val zc = 0.66 * Hm; val b = max(0.2, 0.34 * Hm)
    val base = cam.proj(x, y, 0.0); val c = cam.proj(x, y, zc)
    val rx = a; val ry = sqrt((a * cam.sn).pow(2) + (b * cam.cs).pow(2))
    listOf(doubleArrayOf(base[0], base[1]), doubleArrayOf(c[0] - rx, c[1] - ry), doubleArrayOf(c[0] + rx, c[1] + ry)).forEach(grow)
    val R = rngOfRandPublic(pp?.rand ?: 0.5)
    draws.add(Draw(base[2]) { t ->
        val o = ArrayList<Prim>()
        o.add(PPoly(listOf(t.p(base), Point(t.x(c[0]), t.y(c[1] + ry * 0.2))), false, stroke = "#5d4037", strokeWidth = max(1.6, clampD(a * 0.1, 0.12, 0.35) * t.s), round = true, tag = tag))
        val px = t.x(c[0]); val py = t.y(c[1])
        if (st.bare) for (k in 0 until 8) { val ph = R() * 2 * PI; o.add(PPoly(listOf(Point(px, py + ry * t.s * 0.35), Point(px + cos(ph) * rx * t.s * 0.95, py + sin(ph) * ry * t.s * 0.95)), false, stroke = BARE_WOOD, strokeWidth = 1.2, round = true, tag = "bare")) }
        else {
            o.add(PEllipse(px, py, rx * t.s, ry * t.s, fill = fo, stroke = darken(fo, 0.45), strokeWidth = 0.7, tag = tag))
            for (k in 0 until 6) { val ph = R() * 2 * PI; val d = sqrt(R()) * 0.62; o.add(PEllipse(px + cos(ph) * d * rx * t.s, py + sin(ph) * d * ry * t.s, rx * t.s * (0.2 + R() * 0.2), ry * t.s * (0.2 + R() * 0.2), fill = if (k % 2 == 1) darken(fo, 0.25) else lighten(fo, 0.25), fillOpacity = 0.5, tag = tag)) }
        }
        if (st.flowering && st.flower != null) for (k in 0 until clampD(jsRound(rx * t.s / 3), 6.0, 30.0).toInt()) { val ph = R() * 2 * PI; val d = sqrt(R()) * 0.85; o.add(PCircle(px + cos(ph) * d * rx * t.s, py + sin(ph) * d * ry * t.s, clampD(rx * t.s * 0.04, 1.1, 3.0), fill = st.flower, stroke = darken(st.flower, 0.35), strokeWidth = 0.45, tag = "flower")) }
        o
    })
    if (!st.bare) shadows.add(ellipseMeters(x + sv.x * Hm * 0.5, y + sv.y * Hm * 0.5, a * 0.95, cam))
}

private fun addDome(
    draws: MutableList<Draw>, grow: (DoubleArray) -> Unit, cam: Camera, x: Double, y: Double, Hm: Double, a: Double, st: PlantState, fo: String,
    shadows: MutableList<List<DoubleArray>>, sv: Point, kind: String, pp: PlacedPlant,
) {
    val b = Hm / 2
    val base = cam.proj(x, y, 0.0); val c = cam.proj(x, y, b)
    val rx = a; val ry = sqrt((a * cam.sn).pow(2) + (b * cam.cs).pow(2))
    listOf(doubleArrayOf(c[0] - rx, c[1] - ry), doubleArrayOf(c[0] + rx, c[1] + ry), doubleArrayOf(base[0], base[1])).forEach(grow)
    val R = rngOfRandPublic(pp.rand)
    val herb = kind in listOf("perennial", "grass", "bulb", "groundcover")
    draws.add(Draw(base[2]) { t ->
        val o = ArrayList<Prim>()
        val px = t.x(c[0]); val py = t.y(c[1])
        if (st.bare && !herb) for (k in 0 until 7) { val ph = PI + R() * PI; o.add(PPoly(listOf(Point(t.x(base[0]), t.y(base[1])), Point(px - cos(ph) * rx * t.s * 0.9, py - abs(sin(ph)) * ry * t.s * 0.95)), false, stroke = BARE_WOOD, strokeWidth = 1.0, round = true, tag = "bare")) }
        else if (herb) {
            val col = if (st.bare) BARE_HERB else fo; val hh = if (st.bare) Hm * 0.35 else Hm
            for (k in 0 until clampD(jsRound(a * 16), 5.0, 12.0).toInt()) {
                val sp = k / 11.0 - 0.5
                o.add(PPoly(listOf(Point(t.x(base[0]), t.y(base[1])), Point(t.x(base[0] + sp * 2 * a * 0.9), t.y(base[1] - hh * cam.cs * (0.7 + 0.3 * R())))), false, stroke = if (k % 2 == 1) col else darken(col, 0.2), strokeWidth = clampD(a * t.s * 0.1, 0.9, 2.4), round = true, tag = "plant"))
            }
        } else {
            o.add(PEllipse(px, py, rx * t.s, ry * t.s, fill = fo, stroke = darken(fo, 0.45), strokeWidth = 0.6, tag = "plant"))
            for (k in 0 until 4) { val ph = R() * 2 * PI; val d = sqrt(R()) * 0.55; o.add(PEllipse(px + cos(ph) * d * rx * t.s, py + sin(ph) * d * ry * t.s, rx * t.s * (0.22 + R() * 0.2), ry * t.s * (0.22 + R() * 0.2), fill = if (k % 2 == 1) darken(fo, 0.22) else lighten(fo, 0.25), fillOpacity = 0.5, tag = "plant")) }
        }
        if (st.flowering && st.flower != null && !st.bare) for (k in 0 until clampD(jsRound(rx * t.s / 2.6), 5.0, 24.0).toInt()) { val ph = R() * 2 * PI; val d = sqrt(R()) * 0.8; o.add(PCircle(px + cos(ph) * d * rx * t.s, py + sin(ph) * d * ry * t.s, clampD(rx * t.s * 0.06, 1.0, 2.6), fill = st.flower, stroke = darken(st.flower, 0.35), strokeWidth = 0.45, tag = "flower")) }
        o
    })
    if (!st.bare && !herb) shadows.add(ellipseMeters(x + sv.x * Hm * 0.4, y + sv.y * Hm * 0.4, a * 0.9, cam, 12))
}

private fun clampD(v: Double, a: Double, b: Double) = max(a, min(b, v))
private fun rngOfRandPublic(rand: Double): () -> Double = rng((rand * 4294967296.0).toLong().toInt())

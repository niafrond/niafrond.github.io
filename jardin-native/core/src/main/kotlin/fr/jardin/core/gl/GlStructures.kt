package fr.jardin.core.gl

import fr.jardin.core.*
import kotlin.math.*

// Port de jardin/gl-structures.js : maison, abri, murs, clôtures, haies, portails, mobilier, échelle de piscine,
// sous forme de listes de primitives (sans three.js). Repère : x = plan x, y = haut, z = plan y.

private val HAUTEUR_ITEM = mapOf(
    "bench" to 0.85, "table" to 0.76, "table_round" to 0.76, "chair" to 0.85, "lounge" to 0.8, "sunbed" to 0.5, "parasol" to 2.5, "hammock" to 1.6, "bbq" to 1.0, "firepit" to 0.35,
    "composter" to 0.9, "rain_tank" to 1.5, "planter" to 0.55, "raised_bed" to 0.45, "woodpile" to 1.0, "clothesline" to 1.8, "mailbox" to 1.3, "light" to 2.2, "fountain" to 1.0,
    "swing" to 2.2, "trampoline" to 0.9, "sandbox" to 0.3, "playhouse" to 1.8, "shed_item" to 2.3, "greenhouse" to 2.0, "pergola" to 2.4, "gazebo" to 2.5,
)
private val HAUTEUR_OUVERTURE = mapOf("gate" to 1.6, "wicket" to 1.3, "door" to 2.1, "garage" to 2.1, "double_gate" to 1.7)

private fun mat(c: String, roughness: Double = 0.9, metalness: Double = 0.0, emissive: String? = null, opacity: Double = 1.0, ds: Boolean = false, tex: String? = null) =
    GlMat(c, roughness, metalness, emissive, opacity, ds, tex)

/** Tronçons [t0, t1] (0..1) d'un côté de longueur L, privés des passages (t, largeur en m). */
fun segmentsWithGaps(L: Double, gaps: List<Pair<Double, Double>>): List<Pair<Double, Double>> {
    if (gaps.isEmpty()) return listOf(0.0 to 1.0)
    val cuts = gaps.map { (t, w) -> max(0.0, t - w / 2 / L) to min(1.0, t + w / 2 / L) }.sortedBy { it.first }
    val out = ArrayList<Pair<Double, Double>>(); var cur = 0.0
    for ((a, b) in cuts) { if (a > cur + 1e-4) out.add(cur to a); cur = max(cur, b) }
    if (cur < 1 - 1e-4) out.add(cur to 1.0)
    return out
}

fun linearMaterial(kind: String, material: String?): String? = when (kind) {
    "wall" -> if (material in listOf("stone", "concrete", "brick")) material else "concrete"
    "fence" -> if (material in listOf("wood", "metal", "concrete", "mesh")) material else "wood"
    else -> null
}

/** Bâtiment (maison ou abri) d'un obstacle polygonal. */
fun buildBuilding(ob: Obstacle): List<SceneMesh> {
    val pts = ob.points ?: return emptyList()
    val g = Grp(0.0, 0.0, 0.0, 0.0); g.name = "batiment-${ob.id}"
    val isHouse = ob.kind == "house"
    val H = obstacleHeight(ob)
    val roofH = if (isHouse) min(2.4, H * 0.3) else 0.0
    val wallH = H - roofH - (if (isHouse) 0.0 else 0.12)
    g.add(ExtrudeP(pts, wallH), mat(if (isHouse) "#ece4d4" else "#9a7b5a", 0.92), 0.0, 0.0, 0.0)
    val orient = sign(signedArea(pts)).let { if (it == 0.0) 1.0 else it }
    val n = pts.size
    for (i in 0 until n) {
        val a = pts[i]; val b = pts[(i + 1) % n]
        val L = hypot(b.x - a.x, b.y - a.y)
        if (L < 2.2) continue
        val ux = (b.x - a.x) / L; val uy = (b.y - a.y) / L
        var nx = uy * orient; var ny = -ux * orient
        val mid = Point((a.x + b.x) / 2, (a.y + b.y) / 2)
        if (pointInPolygon(Point(mid.x + nx * 0.05, mid.y + ny * 0.05), pts)) { nx = -nx; ny = -ny }
        val count = max(1, floor((L - 1) / 2.4).toInt())
        val floors = if (isHouse) (if (wallH > 4) listOf(1.0, 3.3) else listOf(1.0)) else listOf(1.1)
        for (k in 0 until count) {
            val t = (k + 0.5) / count
            for (fy in floors) {
                g.box(1.0, 1.1, 0.06, a.x + ux * L * t + nx * 0.03, fy, a.y + uy * L * t + ny * 0.03, "#34495e", mat("#34495e", 0.25, 0.3), ry = -atan2(uy, ux))
                g.box(1.12, 0.06, 0.09, a.x + ux * L * t + nx * 0.03, fy + 1.1, a.y + uy * L * t + ny * 0.03, "#f3efe6", mat("#f3efe6"), ry = -atan2(uy, ux))
            }
        }
    }
    val cx = pts.sumOf { it.x / n }; val cy = pts.sumOf { it.y / n }
    var bestL = 0.0; var ux = 1.0; var uy = 0.0
    for (i in 0 until n) {
        val a = pts[i]; val b = pts[(i + 1) % n]; val L = hypot(b.x - a.x, b.y - a.y)
        if (L > bestL) { bestL = L; ux = (b.x - a.x) / L; uy = (b.y - a.y) / L }
    }
    val vx = -uy; val vy = ux
    var u0 = Double.POSITIVE_INFINITY; var u1 = Double.NEGATIVE_INFINITY; var v0 = Double.POSITIVE_INFINITY; var v1 = Double.NEGATIVE_INFINITY
    for (p in pts) {
        val pu = (p.x - cx) * ux + (p.y - cy) * uy; val pv = (p.x - cx) * vx + (p.y - cy) * vy
        u0 = min(u0, pu); u1 = max(u1, pu); v0 = min(v0, pv); v1 = max(v1, pv)
    }
    val fill = abs(signedArea(pts)) / max(1e-6, (u1 - u0) * (v1 - v0))
    if (isHouse && fill > 0.72) {
        val over = 0.4
        val w = u1 - u0 + over * 2; val d = v1 - v0 + over * 2
        val alongU = w >= d
        val rw = if (alongU) w else d; val rd = if (alongU) d else w
        val cu = (u0 + u1) / 2; val cv = (v0 + v1) / 2
        val rg = Grp(cx + ux * cu + vx * cv, wallH, cy + uy * cu + vy * cv, -atan2(if (alongU) uy else vy, if (alongU) ux else vx))
        rg.name = "toit"; rg.tags = setOf("snow")
        rg.add(GableSlopesP(rw, rd, roofH + 0.1), mat("#b5523b", 0.85, ds = true, tex = "roof"), 0.0, 0.0, 0.0)
        rg.add(GableEndsP(rw, rd, roofH + 0.1), mat("#ece4d4", 0.92, ds = true), 0.0, 0.0, 0.0)
        g.meshes.addAll(rg.meshes)
        g.box(0.5, 1.3, 0.5, cx + ux * cu * 0.6, wallH + roofH * 0.6, cy + uy * cu * 0.6, "#9b6a55")
    } else {
        val slab = Grp(0.0, wallH, 0.0, 0.0); slab.tags = setOf("snow")
        slab.add(ExtrudeP(pts, 0.14), mat("#5b5b5b", 0.8), 0.0, 0.0, 0.0)
        g.meshes.addAll(slab.meshes)
    }
    return g.meshes
}

/** Mur / clôture / haie entre a et b (plan), hauteur h, épaisseur th ; `ghost` = estompé. */
fun buildLinear(kind: String, a: Point, b: Point, h: Double, th: Double, t0: Double = 0.0, t1: Double = 1.0, material0: String? = null, ghost: Boolean = false): List<SceneMesh> {
    val L = hypot(b.x - a.x, b.y - a.y) * (t1 - t0)
    if (L < 0.02) return emptyList()
    val mx = a.x + (b.x - a.x) * (t0 + t1) / 2; val my = a.y + (b.y - a.y) * (t0 + t1) / 2
    val material = linearMaterial(kind, material0)
    val op = if (ghost) 0.38 else 1.0
    val g = Grp(mx, 0.0, my, -atan2(b.y - a.y, b.x - a.x)); g.name = "linear-$kind${if (material != null) "-$material" else ""}"
    if (ghost) g.tags = setOf("ghost")
    fun M(c: String, r: Double = 0.9, m: Double = 0.0, tex: String? = null) = mat(c, r, m, opacity = op, tex = tex)
    fun box(w: Double, hh: Double, d: Double, x: Double, y: Double, z: Double, c: String, r: Double = 0.9, tex: String? = null) = g.box(w, hh, d, x, y, z, c, M(c, r, tex = tex))
    fun posts(w: Double, c: String, cap: Boolean, capColor: String? = null) {
        val n = max(2, ceil(L / 2.2).toInt() + 1)
        for (i in 0 until n) { val x = -L / 2 + L * i / (n - 1); box(w, h + 0.05, w, x, 0.0, 0.0, c, 0.8); if (cap) box(w + 0.05, 0.04, w + 0.05, x, h + 0.05, 0.0, capColor ?: c, 0.8) }
    }
    fun bars(count: Int, bw: Double, bh: Double, c: String, horizontal: Boolean) {
        for (i in 0 until count) {
            if (horizontal) g.add(BoxP(L, bw, bw), M(c, 0.5, 0.4), 0.0, 0.08 + (h - 0.12) * i / max(1, count - 1), 0.0)
            else g.add(BoxP(bw, bh, bw), M(c, 0.5, 0.4), -L / 2 + 0.05 + (L - 0.1) * i / max(1, count - 1), 0.04 + bh / 2, 0.0)
        }
    }
    when (kind) {
        "hedge" -> box(L, h, th, 0.0, 0.0, 0.0, "#3f8f4a", 1.0, "leaf")
        "fence" -> when (material) {
            "wood" -> { box(L, h * 0.94, th, 0.0, h * 0.02, 0.0, "#9c7a52", 0.85, "fence"); posts(0.09, "#6d4c36", true, "#55392a") }
            "metal" -> { bars(max(2, floor(L / 0.11).toInt()), 0.018, h * 0.9, "#2f3a40", false); bars(2, 0.04, 0.0, "#2b343a", true); posts(0.06, "#2b343a", true) }
            "concrete" -> {
                box(L, h, th * 1.4, 0.0, 0.0, 0.0, "#c4c4bf", 0.95)
                var x = -L / 2 + 2; while (x < L / 2 - 0.1) { box(0.025, h, th * 1.4 + 0.012, x, 0.0, 0.0, "#85857f", 1.0); x += 2 }
                box(L, 0.05, th * 1.4 + 0.06, 0.0, h, 0.0, "#b0b0aa"); posts(0.12, "#b5b5b0", false)
            }
            else -> {
                bars(max(2, floor(L / 0.12).toInt()), 0.006, h * 0.92, "#9aa6ab", false); bars(max(2, floor(h / 0.12).toInt()), 0.006, 0.0, "#9aa6ab", true)
                g.box(L, 0.03, 0.03, 0.0, h, 0.0, "#7b868b", M("#7b868b", 0.6, 0.4)); posts(0.05, "#7b868b", false)
            }
        }
        "wall" -> {
            when (material) {
                "brick" -> box(L, h, th, 0.0, 0.0, 0.0, "#a8553f", 0.9, "brick")
                "stone" -> box(L, h, th, 0.0, 0.0, 0.0, "#b3aa98", 1.0, "stonewall")
                else -> { box(L, h, th, 0.0, 0.0, 0.0, "#cfcfca", 0.95); var x = -L / 2 + 2.5; while (x < L / 2 - 0.1) { box(0.02, h, th + 0.012, x, 0.0, 0.0, "#8d8d88", 1.0); x += 2.5 } }
            }
            box(L + 0.04, 0.08, th + 0.08, 0.0, h, 0.0, "#b9b2a4")
        }
        else -> box(L, h, th, 0.0, 0.0, 0.0, "#d8d1c3", 0.95)
    }
    return g.meshes
}

/** Portail / porte posés sur un passage. */
fun buildOpening(opening: Opening, kind: OpeningKind?, geo: OpeningGeometry): List<SceneMesh> {
    val h = HAUTEUR_OUVERTURE[opening.kind] ?: 1.6
    val g = Grp(geo.center.x + geo.normal.x * 0.03, 0.0, geo.center.y + geo.normal.y * 0.03, -atan2(geo.u.y, geo.u.x)); g.name = "ouverture-${opening.kind}"
    val color = kind?.color ?: "#6d4c41"
    g.add(BoxP(geo.width, h, 0.07), mat(color, 0.8, tex = "fence"), 0.0, h / 2, 0.0)
    if (opening.kind == "gate" || opening.kind == "double_gate" || opening.kind == "wicket") for (s in intArrayOf(-1, 1)) g.box(0.14, h + 0.25, 0.14, s * (geo.width / 2), 0.0, 0.0, "#5d5750")
    return g.meshes
}

/** Élément d'aménagement, centré en (item.x, item.y) et orienté selon `rotation`. */
fun buildItem(item: Item, kind: ItemKind?): List<SceneMesh> {
    val g = Grp(item.x, 0.0, item.y, -(item.rotation * PI / 180)); g.name = "item-${item.kind}"
    val id = item.kind
    val radius = itemRadius(item)
    val w = if (radius != null) radius * 2 else (item.width.takeIf { it != 0.0 } ?: kind?.w ?: 0.6)
    val d = if (radius != null) radius * 2 else (item.depth.takeIf { it != 0.0 } ?: kind?.d ?: 0.6)
    val H = itemHeight(item).takeIf { it != 0.0 } ?: (kind?.height ?: HAUTEUR_ITEM[id] ?: 0.5)
    val col = kind?.color ?: "#a1887f"
    val wood = "#8d6e63"; val metal = "#4a4f55"
    fun box(bw: Double, bh: Double, bd: Double, x: Double, y: Double, z: Double, c: String, m: GlMat? = null) = g.box(bw, bh, bd, x, y, z, c, m ?: mat(c))
    fun cyl(rt: Double, rb: Double, h: Double, x: Double, y: Double, z: Double, c: String, m: GlMat? = null, seg: Int = 20) = g.cyl(rt, rb, h, x, y, z, c, m ?: mat(c), seg)
    fun legs(top: Double, th: Double = 0.05, inset: Double = 0.06, c: String = wood) { for (sx in intArrayOf(-1, 1)) for (sz in intArrayOf(-1, 1)) box(th, top, th, sx * (w / 2 - inset), 0.0, sz * (d / 2 - inset), c) }
    fun gable(gw: Double, gd: Double, gh: Double, y: Double, slopeC: String, endC: String, ds: Boolean = true, alpha: Double = 1.0, rough: Double = 0.85) {
        g.add(GableSlopesP(gw, gd, gh), mat(slopeC, rough, opacity = alpha, ds = ds), 0.0, y, 0.0)
        g.add(GableEndsP(gw, gd, gh), mat(endC, 0.9, opacity = alpha, ds = ds), 0.0, y, 0.0)
    }
    when (id) {
        "bench" -> { box(w, 0.06, d, 0.0, 0.42, 0.0, col); box(w, 0.4, 0.05, 0.0, 0.5, -d / 2 + 0.03, col); legs(0.42, 0.06, 0.08) }
        "table" -> { box(w, 0.06, d, 0.0, H - 0.06, 0.0, col); legs(H - 0.06, 0.07, 0.08) }
        "table_round" -> { cyl(w / 2, w / 2, 0.05, 0.0, H - 0.05, 0.0, col); cyl(0.05, 0.08, H - 0.05, 0.0, 0.0, 0.0, metal) }
        "chair" -> { box(w, 0.05, d, 0.0, 0.45, 0.0, col); box(w, 0.4, 0.04, 0.0, 0.45, -d / 2 + 0.03, col); legs(0.45, 0.04, 0.04) }
        "lounge" -> {
            box(w, 0.4, d * 0.3, 0.0, 0.0, -d / 2 + d * 0.15, col); box(w, 0.38, 0.12, 0.0, 0.4, -d / 2 + 0.06, col)
            box(w * 0.3, 0.4, d * 0.5, -w / 2 + w * 0.15, 0.0, d * 0.2, col); box(w * 0.45, 0.4, d * 0.3, w * 0.15, 0.0, d * 0.18, "#cfd8dc")
        }
        "sunbed" -> { box(w, 0.16, d * 0.62, 0.0, 0.18, d * 0.19, col); g.add(BoxP(w, 0.1, d * 0.38), mat(col), 0.0, 0.42, -d * 0.31, rx = 0.5) }
        "parasol" -> { cyl(0.03, 0.03, H, 0.0, 0.0, 0.0, "#e0e0e0"); cyl(0.04, w / 2, 0.55, 0.0, H - 0.5, 0.0, col, mat(col, ds = true), 16) }
        "hammock" -> { for (s in intArrayOf(-1, 1)) box(0.08, H, 0.08, s * (w / 2 - 0.1), 0.0, 0.0, wood); box(w - 0.4, 0.06, 0.55, 0.0, 0.7, 0.0, col) }
        "bbq" -> { box(w, 0.6, d, 0.0, 0.3, 0.0, "#3a3a3a"); box(w, 0.2, d, 0.0, 0.9, 0.0, "#222222"); legs(0.3, 0.04, 0.05, metal) }
        "firepit" -> { cyl(w / 2, w / 2 * 0.8, H, 0.0, 0.0, 0.0, "#5a4a40", null, 16); cyl(w / 2 - 0.06, w / 2 - 0.06, 0.02, 0.0, H - 0.02, 0.0, "#ff7a1a", mat("#ff7a1a", emissive = "#ff5a00"), 16) }
        "composter" -> { box(w, H, d, 0.0, 0.0, 0.0, "#4e342e"); box(w + 0.06, 0.06, d + 0.06, 0.0, H, 0.0, "#2e2a27") }
        "rain_tank" -> { cyl(w / 2, w / 2, H, 0.0, 0.0, 0.0, col, mat(col, 0.4)); cyl(w / 2 + 0.02, w / 2 + 0.02, 0.05, 0.0, H, 0.0, "#37474f") }
        "planter" -> {
            box(w, H, d, 0.0, 0.0, 0.0, "#8a6b52"); box(w - 0.08, 0.05, d - 0.08, 0.0, H, 0.0, "#4b3426")
            g.add(SphereP(min(w, d) * 0.4), mat("#5fa046"), 0.0, H + 0.12, 0.0, sx = w / (2 * min(w, d) * 0.4) * 0.9, sy = 0.7, sz = 1.0)
        }
        "raised_bed" -> { box(w, H, d, 0.0, 0.0, 0.0, "#a78660"); box(w - 0.1, 0.04, d - 0.1, 0.0, H - 0.02, 0.0, "#4b3426") }
        "woodpile" -> { box(w, H * 0.85, d, 0.0, 0.0, 0.0, "#9a7a56"); box(w + 0.1, 0.06, d + 0.15, 0.0, H * 0.85, 0.0, "#4a4036") }
        "clothesline" -> { for (s in intArrayOf(-1, 1)) cyl(0.03, 0.03, H, s * (w / 2), 0.0, 0.0, "#9e9e9e", null, 8); box(w, 0.015, 0.015, 0.0, H - 0.1, 0.0, "#cfcfcf") }
        "mailbox" -> { box(0.07, H - 0.3, 0.07, 0.0, 0.0, 0.0, "#6d6d6d"); box(w, 0.3, d, 0.0, H - 0.3, 0.0, col) }
        "light" -> { cyl(0.025, 0.04, H, 0.0, 0.0, 0.0, "#37474f", null, 8); g.add(SphereP(0.13), mat("#fff4b0", emissive = "#ffe58a"), 0.0, H + 0.05, 0.0, cast = false) }
        "fountain" -> { cyl(w / 2, w / 2, 0.45, 0.0, 0.0, 0.0, "#b0aaa0"); cyl(w / 2 - 0.07, w / 2 - 0.07, 0.02, 0.0, 0.42, 0.0, "#58a6d1", mat("#58a6d1", 0.1)); cyl(0.07, 0.1, H, 0.0, 0.0, 0.0, "#b0aaa0", null, 10) }
        "swing" -> {
            for (s in intArrayOf(-1, 1)) {
                g.add(BoxP(0.08, H + 0.1, 0.08), mat("#8d6e63"), s * (w / 2 - 0.1), (H + 0.1) / 2, -d * 0.3, rx = 0.25)
                g.add(BoxP(0.08, H + 0.1, 0.08), mat("#8d6e63"), s * (w / 2 - 0.1), (H + 0.1) / 2, d * 0.3, rx = -0.25)
            }
            box(w, 0.1, 0.1, 0.0, H, 0.0, "#6d4c41"); box(0.5, 0.05, 0.2, 0.0, 0.45, 0.0, col)
            for (s in intArrayOf(-1, 1)) box(0.015, H - 0.5, 0.015, s * 0.22, 0.5, 0.0, "#222222")
        }
        "trampoline" -> {
            cyl(w / 2, w / 2, 0.04, 0.0, H - 0.04, 0.0, "#1c1f2a", null, 28); cyl(w / 2 + 0.03, w / 2 + 0.03, 0.08, 0.0, H - 0.06, 0.0, col, null, 28)
            for (k in 0 until 6) { val a = (k / 6.0) * PI * 2; box(0.05, H - 0.05, 0.05, cos(a) * w / 2 * 0.95, 0.0, sin(a) * w / 2 * 0.95, "#555555") }
        }
        "sandbox" -> { box(w, H, d, 0.0, 0.0, 0.0, "#a1887f"); box(w - 0.12, 0.03, d - 0.12, 0.0, H - 0.02, 0.0, "#f0d58c") }
        "playhouse", "shed_item" -> {
            val roofH = if (id == "playhouse") 0.5 else 0.25
            box(w, H - roofH, d, 0.0, 0.0, 0.0, if (id == "playhouse") "#c9a57a" else col)
            gable(w + 0.2, d + 0.2, roofH, H - roofH, if (id == "playhouse") "#b5523b" else "#4e4e4e", col)
            box(0.55, min(1.7, H * 0.7), 0.05, 0.0, 0.0, d / 2 + 0.02, "#5d4037")
        }
        "greenhouse" -> {
            val glass = mat("#cfeee8", 0.1, 0.1, opacity = 0.28)
            g.box(w, H * 0.65, d, 0.0, 0.0, 0.0, "#cfeee8", glass)
            gable(w, d, H * 0.35, H * 0.65, "#cfeee8", "#cfeee8", true, 0.28, 0.1)
            for (sx in intArrayOf(-1, 1)) for (sz in intArrayOf(-1, 1)) box(0.05, H * 0.65, 0.05, sx * w / 2, 0.0, sz * d / 2, "#e6e6e6")
            box(w, 0.04, d, 0.0, 0.0, 0.0, "#6a5646")
        }
        "pergola" -> {
            for (sx in intArrayOf(-1, 1)) for (sz in intArrayOf(-1, 1)) box(0.14, H, 0.14, sx * (w / 2 - 0.1), 0.0, sz * (d / 2 - 0.1), "#7d6652")
            for (sz in intArrayOf(-1, 1)) box(w, 0.15, 0.12, 0.0, H, sz * (d / 2 - 0.1), "#7d6652")
            for (k in 0..7) box(0.07, 0.08, d + 0.3, -w / 2 + w * k / 7, H + 0.15, 0.0, "#8d7660")
        }
        "gazebo" -> {
            for (sx in intArrayOf(-1, 1)) for (sz in intArrayOf(-1, 1)) box(0.1, H - 0.4, 0.1, sx * (w / 2 - 0.1), 0.0, sz * (d / 2 - 0.1), "#c9c9c9")
            g.add(ConeP(hypot(w, d) / 2 * 0.98, 0.7, 4), mat("#e8e2d4", 0.8), 0.0, H - 0.4 + 0.35, 0.0, ry = PI / 4)
        }
        else -> if (radius != null) cyl(radius, radius, H, 0.0, 0.0, 0.0, col) else box(w, H, d, 0.0, 0.0, 0.0, col)
    }
    return g.meshes
}

/** Échelle d'accès d'une piscine hors sol, posée au point (x, z) du bord (`ux, uz` : du centre vers l'extérieur). */
fun buildPoolLadder(x: Double, z: Double, ux: Double, uz: Double, h: Double): List<SceneMesh> {
    val g = Grp(x, 0.0, z, -atan2(uz, ux)); g.name = "echelle-piscine"
    val metal = mat("#b0bec5", 0.35, 0.7)
    val top = h + 0.35
    fun rail(x0: Double, y0: Double, x1: Double, y1: Double, zc: Double) {
        val L = hypot(x1 - x0, y1 - y0)
        g.add(CylP(0.025, 0.025, L, 8), metal, (x0 + x1) / 2, (y0 + y1) / 2, zc, rz = -atan2(x1 - x0, y1 - y0))
    }
    for (zc in doubleArrayOf(-0.22, 0.22)) { rail(0.55, 0.0, 0.12, top, zc); rail(0.12, top, -0.4, h - 0.55, zc) }
    for (t in doubleArrayOf(0.25, 0.5, 0.75)) g.add(CylP(0.02, 0.02, 0.44, 8), metal, 0.55 - 0.43 * t, top * t, 0.0, rx = PI / 2)
    return g.meshes
}

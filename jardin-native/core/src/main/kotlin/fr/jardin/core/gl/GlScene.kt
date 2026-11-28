package fr.jardin.core.gl

import fr.jardin.core.*
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.*

// Construction de la DESCRIPTION neutre de la scène 3D (port de buildScene / sunDirection / skyState de render-gl.js) :
// sol, zones, structures, instances de plantes par port, soleil et ciel. Aucune dépendance à three.js ni au GPU.

const val ABOVE_POOL_H = 1.2
const val ABOVE_POOL_WATER_H = 1.05
private const val DEFAULT_LAT = 46.5
private const val DEFAULT_LON = 2.5

data class SunState(val azimuth: Double, val elevation: Double, val lat: Double, val lon: Double, val dir: V3)

/** Direction du soleil (vers le soleil) dans le repère de la scène. `hour` = heure solaire (0-24). */
fun sunDirection(garden: Garden?, date: LocalDate = LocalDate.now(), hour: Double = 14.0): SunState {
    val ctx = garden?.context
    val loc = ctx?.location
    val lat = loc?.lat?.takeIf { it.isFinite() } ?: DEFAULT_LAT
    val lon = loc?.lon?.takeIf { it.isFinite() } ?: DEFAULT_LON
    val utc = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() + ((hour - lon / 15) * 3600000).toLong()
    val pos = sunPosition(lat, lon, utc)
    val a = Math.toRadians(pos.azimuth + (ctx?.northAngle ?: 0.0))
    val el = Math.toRadians(pos.elevation)
    return SunState(pos.azimuth, pos.elevation, lat, lon, V3(sin(a) * cos(el), sin(el), -cos(a) * cos(el)))
}

data class SkyState(val top: String, val horizon: String, val hemi: Double, val sun: Double)

private class SkyKey(val e: Double, val top: String, val hor: String, val hemi: Double, val sun: Double)
private val SKY_KEYS = listOf(
    SkyKey(-12.0, "#050a1c", "#101a33", 0.18, 0.0), SkyKey(-3.0, "#14214a", "#3b3f6b", 0.25, 0.0), SkyKey(3.0, "#3b5a8e", "#f0a56e", 0.42, 0.45),
    SkyKey(12.0, "#4d86c8", "#f3d3a7", 0.7, 1.7), SkyKey(30.0, "#4a90d9", "#cfe6f5", 0.95, 2.7), SkyKey(70.0, "#3d86d6", "#c4e0f4", 1.05, 3.1),
)

/** Couleurs du ciel (zénith, horizon) et intensités selon l'élévation du soleil (degrés). */
fun skyState(elev: Double): SkyState {
    if (elev <= SKY_KEYS[0].e) return SKY_KEYS[0].let { SkyState(it.top, it.hor, it.hemi, it.sun) }
    for (i in 1 until SKY_KEYS.size) if (elev <= SKY_KEYS[i].e) {
        val a = SKY_KEYS[i - 1]; val b = SKY_KEYS[i]; val t = (elev - a.e) / (b.e - a.e)
        return SkyState(mixHex(a.top, b.top, t), mixHex(a.hor, b.hor, t), a.hemi + (b.hemi - a.hemi) * t, a.sun + (b.sun - a.sun) * t)
    }
    return SKY_KEYS.last().let { SkyState(it.top, it.hor, it.hemi, it.sun) }
}

/** Contour parallèle décalé de `d` (même nombre de sommets). */
fun offsetPoly(poly: List<Point>, d: Double): List<Point> {
    val n = poly.size; val s = sign(signedArea(poly)).let { if (it == 0.0) 1.0 else it }
    return poly.mapIndexed { i, p ->
        val a = poly[(i + n - 1) % n]; val b = poly[(i + 1) % n]
        val e1 = hypot(p.x - a.x, p.y - a.y).let { if (it == 0.0) 1.0 else it }; val e2 = hypot(b.x - p.x, b.y - p.y).let { if (it == 0.0) 1.0 else it }
        val n1x = ((p.y - a.y) / e1) * s; val n1y = (-(p.x - a.x) / e1) * s
        val n2x = ((b.y - p.y) / e2) * s; val n2y = (-(b.x - p.x) / e2) * s
        var nx = n1x + n2x; var ny = n1y + n2y; val l = hypot(nx, ny).let { if (it == 0.0) 1.0 else it }; nx /= l; ny /= l
        val k = d / max(0.5, nx * n1x + ny * n1y)
        Point(p.x + nx * k, p.y + ny * k)
    }
}

/** Instances d'une partie d'essence, avec son rendu (couleur de base, ombres...). */
class PlantBatch(
    val plantId: String, val part: String, val n: Int, val matrices: FloatArray, val tints: FloatArray,
    val color: String, val flat: Boolean, val doubleSided: Boolean, val ghost: Boolean, val castShadow: Boolean, val receiveShadow: Boolean,
    /** Essence (pour la mise en évidence) : `_ex_<id>` pour les existants. */
    val essenceId: String,
    val plant: GlPlant?,
)

class SceneBounds(val minX: Double, val maxX: Double, val minZ: Double, val maxZ: Double, val cx: Double, val cz: Double, val width: Double, val depth: Double, val radius: Double)

class SceneDescription(
    val bounds: SceneBounds, val boundary: List<Point>, val doy: Double, val lat: Double,
    val groundTint: String, val lawnTint: String,
    val ground: List<SceneMesh>, val zones: List<SceneMesh>, val structures: List<SceneMesh>, val plants: List<PlantBatch>,
    val sun: SunState, val sky: SkyState, val labels: List<LabelGroup>,
    val plantStates: Map<String, PlantSeasonState>,
)

class SceneOptions(
    val lookup: PlantLookup = defaultPlantLookup, val age: Double = 1.0, val doy: Double = 172.0, val hour: Double = 14.0,
    val quality: Quality = QUALITIES.getValue("medium"), val existing: List<RenderExisting>? = null,
)

private val FOLIAGE_DEFAULT_SCENE = mapOf("tree" to "#4f8f3a", "fruit" to "#5c9a3e", "shrub" to "#5a9a45", "hedge" to "#3f8f4a", "climber" to "#4f9a4a", "perennial" to "#6aa84a", "groundcover" to "#7ab356", "grass" to "#9ab45a", "bulb" to "#6aa84a", "aquatic" to "#4f9a6a", "vegetable" to "#6fae48", "lawn" to "#6aa84a")
private val DOUBLE_SIDED_PARTS = setOf("tuft", "plume", "fountain", "upright", "fine", "frond", "leaf", "pad", "curtain", "stem")
private val FLAT_PARTS = setOf("crown", "cone", "mound", "hedgebox")

/** Couleur de base d'une partie d'essence (équivalent de `partMaterial`). */
fun partColor(plant: GlPlant, part: String): String = when (part) {
    "trunk" -> if (plant.ghost) "#8c8a86" else "#6b5242"
    "branch", "arc" -> if (plant.ghost) "#8c8a86" else "#5b4636"
    "slat" -> "#a88b63"
    "culm" -> if (plant.ghost) "#9a9c94" else plant.culm
    "fruit" -> listOf("#d63a2a", "#e0932b", "#c9402a", "#8e2f5a")[(hashStr(plant.id) % 4).toInt()]
    "flower", "spike" -> plant.flowerColor ?: "#f4c2d7"
    else -> plant.foliageColor ?: FOLIAGE_DEFAULT_SCENE[plant.category] ?: "#5a9a45"
}

/** Couleur saisonnière d'un feuillage : virage d'automne, vert tendre au printemps ; le feuillage disparaît (`leafDensity`). */
fun seasonalFoliageColor(base: String, s: PlantSeasonState): String {
    var c = base
    if (s.spring > 0) c = mixHex(c, "#b9e08a", 0.45 * s.spring)
    if (s.tint > 0) c = mixHex(c, if (s.kind == "herb") "#b59c62" else s.hue, 0.85 * s.tint)
    return c
}

private val LEAF_PARTS = setOf("crown", "cone", "tuft", "mound", "plume", "fountain", "upright", "fine", "frond", "leaf", "curtain", "hedgebox", "pad")

/** Échelle d'affichage d'un lot d'instances à l'instant `doy` (feuillage des caducs, repos des herbacées, fleurs). */
fun partVisibility(part: String, s: PlantSeasonState): Double = when {
    part in LEAF_PARTS && s.kind == "woody" -> s.leafDensity
    part in LEAF_PARTS && s.kind == "herb" -> max(0.35, s.scaleY)
    part == "flower" || part == "spike" -> s.flower
    part == "fruit" -> s.flower.coerceAtLeast(0.0)
    else -> 1.0
}

/** Construit la description complète de la scène. */
fun buildSceneDescription(garden: Garden, o: SceneOptions = SceneOptions()): SceneDescription {
    val g = garden
    val glat = g.context.location?.lat?.takeIf { it.isFinite() } ?: DEFAULT_LAT
    val sdoy = seasonDoy(o.doy, glat)
    val dry = 0.2 + 0.7 * ((hashStr(g.id.ifEmpty { g.name.ifEmpty { "jardin" } }) % 1000) / 1000.0)
    val gs = groundState(sdoy, dry)

    // ── contour et emprise ──
    var boundary: List<Point>? = g.boundary.takeIf { it.size >= 3 }
    val all = ArrayList<Point>()
    for (z in g.zones) try { all.addAll(shapePolygon(z.shape, 12)) } catch (e: Exception) { }
    for (ob in g.obstacles) ob.points?.let { all.addAll(it) }
    if (boundary == null) {
        boundary = if (all.size >= 3) { val x0 = all.minOf { it.x }; val x1 = all.maxOf { it.x }; val y0 = all.minOf { it.y }; val y1 = all.maxOf { it.y }; listOf(Point(x0, y0), Point(x1, y0), Point(x1, y1), Point(x0, y1)) }
        else listOf(Point(0.0, 0.0), Point(10.0, 0.0), Point(10.0, 8.0), Point(0.0, 8.0))
    }
    val bb = bounds(boundary)
    val cx = (bb.minX + bb.maxX) / 2; val cz = (bb.minY + bb.maxY) / 2
    val radius = max(6.0, hypot(bb.width, bb.height) / 2)
    val bounds = SceneBounds(bb.minX, bb.maxX, bb.minY, bb.maxY, cx, cz, bb.width, bb.height, radius)

    // ── sol ──
    val ground = ArrayList<SceneMesh>()
    val outerSize = radius * 24
    val outer = Grp(0.0, 0.0, 0.0, 0.0); outer.name = "terrain-exterieur"
    outer.add(ExtrudeP(List(48) { i -> Point(cx + cos(i * 2 * PI / 48) * outerSize / 2, cz + sin(i * 2 * PI / 48) * outerSize / 2) }, 0.0), GlMat("#cfdcc0"), 0.0, -0.02, 0.0, cast = false)
    ground.addAll(outer.meshes)
    val gg = Grp(0.0, 0.0, 0.0, 0.0); gg.name = "sol"
    gg.add(ExtrudeP(boundary, 0.0), GlMat(gs.groundTint), 0.0, 0.0, 0.0, cast = false)
    ground.addAll(gg.meshes)

    // ── zones ──
    val zones = ArrayList<SceneMesh>()
    for (z in g.zones) {
        val poly = try { shapePolygon(z.shape, 40) } catch (e: Exception) { emptyList() }
        if (poly.size < 3) continue
        val zg = Grp(0.0, 0.0, 0.0, 0.0)
        if (isAbovePool(z)) {
            val pp = if (z.shape is CircleShape) shapePolygon(z.shape, 64) else poly
            val H = zoneHeight(z).takeIf { it != 0.0 } ?: ABOVE_POOL_H; val waterH = max(0.05, H - (ABOVE_POOL_H - ABOVE_POOL_WATER_H))
            zg.name = "paroi-${z.id}"; zg.add(ExtrudeP(offsetPoly(pp, 0.07), H, pp), GlMat("#dfe6ea", 0.6, 0.1), 0.0, 0.0, 0.0)
            zg.name = "margelle-${z.id}"; zg.add(ExtrudeP(offsetPoly(pp, 0.15), 0.05, pp), GlMat("#eceff1", 0.5), 0.0, H, 0.0)
            zg.name = "eau-${z.id}"; zg.add(ExtrudeP(pp, 0.0), GlMat("#27b9d2", 0.04, 0.25), 0.0, waterH, 0.0, cast = false)
            zg.name = "fond-${z.id}"; zg.add(ExtrudeP(pp, 0.0), GlMat("#78909c"), 0.0, 0.02, 0.0, cast = false)
            var pick = pp[0]; for (p in pp) if (p.y > pick.y) pick = p
            val pcx = pp.sumOf { it.x } / pp.size; val pcy = pp.sumOf { it.y } / pp.size
            val ux = pick.x - pcx; val uy = pick.y - pcy; val ul = hypot(ux, uy).let { if (it == 0.0) 1.0 else it }
            zones.addAll(zg.meshes); zones.addAll(buildPoolLadder(pick.x + ux / ul * 0.07, pick.y + uy / ul * 0.07, ux / ul, uy / ul, H))
            continue
        }
        if (z.type == "pond" || z.type == "pool") {
            val pool = z.type == "pool"
            zg.name = "berge-${z.id}"; zg.add(ExtrudeP(offsetPoly(poly, if (pool) 0.22 else 0.32), 0.1, poly), GlMat(if (pool) "#e6e1d6" else "#a39d90", 0.95), 0.0, 0.0, 0.0)
            zg.name = "eau-${z.id}"; zg.add(ExtrudeP(poly, 0.0), GlMat(if (pool) "#27b9d2" else "#3b7f8f", 0.04, 0.25), 0.0, 0.065, 0.0, cast = false)
            zones.addAll(zg.meshes); continue
        }
        val h = hashStr(z.id)
        val spec: Triple<String, Double, Double>? = when (z.type) {
            "lawn" -> Triple(gs.lawnTint.let { mixHex("#6aa84a", it, 0.35) }, 0.012, 0.0)
            "terrace" -> if (h % 2 != 0L) Triple("#b9b4a8", 0.0, 0.07) else Triple("#a9815a", 0.0, 0.07)
            "path" -> Triple("#b8ae9a", 0.02, 0.0)
            "vegetable" -> Triple("#5a3f2c", 0.016, 0.0)
            "lowplants", "midplants", "tallplants" -> Triple("#6b4a33", 0.016, 0.0)
            "other" -> Triple(getZoneType("other")?.color ?: "#9e9e9e", 0.016, 0.0)
            else -> null
        }
        if (spec == null) continue
        val zdepth = if (z.type == "terrace") max(spec.third, zoneHeight(z)) else spec.third
        zg.name = "zone-${z.type}-${z.id}"
        zg.add(ExtrudeP(poly, zdepth), GlMat(spec.first, 0.9), 0.0, spec.second, 0.0, cast = zdepth > 0)
        zones.addAll(zg.meshes)
    }

    // ── structures ──
    val structures = ArrayList<SceneMesh>()
    fun gapsOf(match: (OpeningRef) -> Boolean): List<Pair<Double, Double>> = g.openings.mapNotNull { op ->
        val ref = op.ref
        if (!match(ref)) return@mapNotNull null
        val geo = openingGeometry(g, op) ?: return@mapNotNull null
        geo.t to geo.width
    }
    for (ob in g.obstacles) {
        val pts = ob.points ?: emptyList()
        if ((ob.kind == "house" || ob.kind == "shed") && pts.size >= 3) structures.addAll(buildBuilding(ob))
        else if ((ob.kind == "wall" || ob.kind == "fence") && pts.size >= 2) {
            val h = ob.height?.takeIf { it > 0 } ?: (if (ob.kind == "wall") 2.0 else 1.2)
            for (i in 0 until pts.size - 1) {
                val gaps = gapsOf { it.type == "obstacle" && it.obstacleId == ob.id && it.side == i }
                val L = hypot(pts[i + 1].x - pts[i].x, pts[i + 1].y - pts[i].y)
                for ((t0, t1) in segmentsWithGaps(L, gaps)) structures.addAll(buildLinear(ob.kind, pts[i], pts[i + 1], h, if (ob.kind == "wall") 0.2 else 0.06, t0, t1, ob.material))
            }
        }
    }
    if (boundary === g.boundary || g.boundary.size >= 3) {
        for (s in boundarySides(g)) {
            val kind = edgeKindOf(g, s.i)
            if (kind == "open") continue
            val ek = getEdgeKind(kind)
            val h = edgeHeightOf(g, s.i)
            val L = hypot(s.b.x - s.a.x, s.b.y - s.a.y)
            val gaps = gapsOf { it.type == "boundary" && it.side == s.i }
            for ((t0, t1) in segmentsWithGaps(L, gaps)) structures.addAll(buildLinear(kind, s.a, s.b, h, ek?.thickness ?: (if (kind == "hedge") 0.6 else 0.15), t0, t1, g.boundaryEdges.getOrNull(s.i)?.material))
        }
    }
    val ex = try { o.existing ?: existingForRender(g, o.lookup) } catch (e: Exception) { emptyList() }
    for (e in ex) {
        if (e.kind != "fence" && e.kind != "wall") continue
        val pts = e.points ?: continue
        val h = if (e.height > 0) e.height else (if (e.kind == "wall") 2.0 else 1.2)
        for (i in 0 until pts.size - 1) structures.addAll(buildLinear(e.kind, pts[i], pts[i + 1], h, if (e.kind == "wall") 0.2 else 0.06, 0.0, 1.0, e.material, ghost = !e.keep))
    }
    for (op in g.openings) { val geo = try { openingGeometry(g, op) } catch (e: Exception) { null } ?: continue; structures.addAll(buildOpening(op, getOpeningKind(op.kind), geo)) }
    for (it in g.items) structures.addAll(buildItem(it, getItemKind(it.kind)))

    // ── plantes ──
    val jobs = jobsForGarden(g, o.lookup, o.age, o.quality.density, ex)
    val results = jobs.map { runJob(it) }
    val slims = LinkedHashMap<String, GlPlant>(); slims["_lawn"] = LAWN_PLANT
    for (j in jobs) slims.putAll(j.plants)
    val merged = mergeGroups(results.map { it.groups })
    val smallShadows = o.quality.density >= 1
    val plants = merged.map { gr ->
        val plant = slims[gr.plantId] ?: LAWN_PLANT
        val cast = (gr.part in setOf("trunk", "branch", "crown", "cone", "hedgebox", "curtain") || (smallShadows && (gr.part == "mound" || gr.part == "culm"))) && !plant.ghost
        PlantBatch(gr.plantId, gr.part, gr.n, gr.matrices, gr.tints, partColor(plant, gr.part), gr.part in FLAT_PARTS, gr.part in DOUBLE_SIDED_PARTS, plant.ghost, cast,
            gr.part !in setOf("flower", "spike", "fruit"), gr.plantId, plant)
    }
    val states = slims.mapValues { plantSeasonState(it.value, sdoy) }
    val labels = buildLabelGroups(g, o.lookup, o.age, month = LocalDate.ofYearDay(2025, o.doy.toInt().coerceIn(1, 365)).monthValue, existing = ex)

    val sun = sunDirection(g, LocalDate.ofYearDay(2025, o.doy.toInt().coerceIn(1, 365)), o.hour)
    return SceneDescription(bounds, boundary, o.doy, glat, gs.groundTint, gs.lawnTint, ground, zones, structures, plants, sun, skyState(sun.elevation), labels, states)
}

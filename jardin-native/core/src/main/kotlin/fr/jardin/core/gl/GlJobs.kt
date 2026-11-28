package fr.jardin.core.gl

import fr.jardin.core.*
import kotlin.math.*

// Port de `jobsForGarden` (render-gl.js) : tâches d'instanciation (une par zone + existants + arbres d'obstacles).

private const val GHOST_GREY = "#a3a69e"
private val FOLIAGE_DEFAULT_JOB = mapOf("tree" to "#4f8f3a", "fruit" to "#5c9a3e", "shrub" to "#5a9a45", "hedge" to "#3f8f4a", "climber" to "#4f9a4a", "perennial" to "#6aa84a", "groundcover" to "#7ab356", "grass" to "#9ab45a", "bulb" to "#6aa84a", "aquatic" to "#4f9a6a", "vegetable" to "#6fae48", "lawn" to "#6aa84a")

private fun existingEntriesJob(garden: Garden?, override: List<RenderExisting>?): List<RenderExisting> {
    val list = override ?: try { existingForRender(garden) } catch (e: Exception) { emptyList() }
    return list.filter { it.kind != "fence" && it.kind != "wall" && (it.plant != null || it.habit != null || it.kind in setOf("tree", "shrub", "hedge")) && (it.x.isFinite() || (it.points != null && it.points.size >= 2)) }
}

fun jobsForGarden(garden: Garden?, lookup: PlantLookup = defaultPlantLookup, age: Double = 1.0, density: Double = 1.0, existing: List<RenderExisting>? = null): List<Job> {
    val jobs = ArrayList<Job>()
    val g = garden
    for (z in g?.zones ?: emptyList()) {
        val plants = LinkedHashMap<String, GlPlant>()
        for (pl in z.plantings) {
            val p = effectivePlant(lookup(pl.plantId), pl) ?: continue
            plants[p.id] = GlPlant.slim(p)
        }
        if (plants.isEmpty() && z.type != "lawn") continue
        val climbs = plants.values.any { familyOf(it) == "climber" }
        jobs.add(Job(z.id, z, plants, age, density, walls = if (climbs) wallSegments(g) else emptyList()))
    }
    val ex = existingEntriesJob(g, existing)
    if (ex.isNotEmpty()) {
        val plants = LinkedHashMap<String, GlPlant>(); val extra = ArrayList<Placed>()
        ex.forEachIndexed { i, e ->
            val pid = "_ex_${e.id}"; val ghost = !e.keep
            val base = e.plant?.let { GlPlant.slim(it) } ?: GlPlant(
                pid, if (e.kind == "tree") "tree" else if (e.kind == "hedge") "hedge" else "shrub", 3.0, 2.0, "deciduous", emptyList(), null, "#4f8a3c", 0.0, "", null,
                "shrub-round", culm = "#7aa04c",
            )
            val hid = e.habit?.id
            val habit = if (hid != null && getHabit(hid)?.id == hid) hid else if (e.plant != null) base.habit!! else (if (e.kind == "tree") "tree-round" else if (e.kind == "hedge") "hedge-clipped" else "shrub-round")
            val h = if (e.height > 0) e.height else base.heightAdult; val w = if (e.width > 0) e.width else base.widthAdult
            val fo = base.foliageColor ?: FOLIAGE_DEFAULT_JOB[base.category]
            val gp = base.copy(
                id = pid, habit = habit, habitId = habit, heightAdult = h, widthAdult = w, fixed = true, ghost = ghost,
                foliageColor = if (ghost && fo != null) mixHex(fo, GHOST_GREY, 0.55) else fo,
                flowerColor = if (base.flowerColor != null && ghost) mixHex(base.flowerColor!!, GHOST_GREY, 0.55) else base.flowerColor,
            )
            plants[pid] = gp
            val r = (hashStr(e.id) % 1000).toDouble() / 1000
            if (e.points != null && e.points.size >= 2) {
                var len = 0.0
                for (k in 0 until e.points.size - 1) len += hypot(e.points[k + 1].x - e.points[k].x, e.points[k + 1].y - e.points[k].y)
                val seg = if (habit == "hedge-clipped") hedgeSeg(gp) else max(0.5, w * 0.8)
                val n = max(1, min(250, ceil(len / seg).toInt()))
                spotsAlong(e.points, n).forEachIndexed { k, sp ->
                    var ang = 0.0; var bd = Double.POSITIVE_INFINITY
                    for (q in 0 until e.points.size - 1) {
                        val dx = e.points[q + 1].x - e.points[q].x; val dy = e.points[q + 1].y - e.points[q].y
                        val t = max(0.0, min(1.0, ((sp.x - e.points[q].x) * dx + (sp.y - e.points[q].y) * dy) / (dx * dx + dy * dy).let { if (it == 0.0) 1.0 else it }))
                        val d = hypot(sp.x - e.points[q].x - dx * t, sp.y - e.points[q].y - dy * t)
                        if (d < bd) { bd = d; ang = atan2(dy, dx) }
                    }
                    val seed = ((r + k * 0.137) % 1).let { if (it == 0.0) 0.5 else it }
                    extra.add(Placed(pid, gp, sp.x, sp.y, ang, seed, if (habit == "hedge-clipped") seg else 0.0))
                }
            } else extra.add(Placed(pid, gp, e.x, e.y, r * 6.28, if (r == 0.0) 0.5 else r))
        }
        jobs.add(Job("_existing", null, plants, 1.0, density, extra = extra))
    }
    val extra = ArrayList<Placed>(); val tplants = LinkedHashMap<String, GlPlant>()
    (g?.obstacles ?: emptyList()).forEachIndexed { i, ob ->
        if (ob.kind != "tree" || ob.center == null) return@forEachIndexed
        val id = "_otree$i"
        val rr = ob.radius?.takeIf { it != 0.0 && it.isFinite() } ?: 2.0
        val sp = SimplePlant(id, category = "tree", heightAdult = if ((ob.height ?: 0.0) > 0) ob.height else 8.0, widthAdult = max(1.0, rr * 2), foliage = "deciduous")
        val gp = GlPlant.slim(sp).copy(foliageColor = "#4f8a3c")
        tplants[id] = gp
        val r = (hashStr(ob.id.ifEmpty { "$i" }) % 1000).toDouble() / 1000
        extra.add(Placed(id, gp, ob.center.x, ob.center.y, r * 6.28, r))
    }
    if (extra.isNotEmpty()) jobs.add(Job("_obstacles", null, tplants, age, density, extra = extra))
    return jobs
}

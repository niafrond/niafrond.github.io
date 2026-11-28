package fr.jardin.core.gl

import kotlin.math.sqrt

// Fusion des maillages statiques (sol, zones, structures) en un seul tampon de sommets : position monde, normale, couleur RGBA, étiquette.

/** Étiquette de sommet : 0 normal, 1 sol (teinte saisonnière), 2 pelouse (teinte saisonnière). */
class StaticBatch(val positions: FloatArray, val normals: FloatArray, val colors: FloatArray, val tags: FloatArray, val snow: FloatArray) {
    val vertexCount get() = tags.size
}

/** Couleur hexadécimale `#rrggbb` -> (r, g, b) dans [0, 1]. */
fun hexRgb(h: String): FloatArray {
    val s = if (h.length >= 7) h else "#808080"
    return floatArrayOf(s.substring(1, 3).toInt(16) / 255f, s.substring(3, 5).toInt(16) / 255f, s.substring(5, 7).toInt(16) / 255f)
}

/** Cuit les maillages (matrice monde appliquée) ; `translucent` : sélectionne les maillages à transparence (opacité < 1) ou non. */
fun bakeStatic(meshes: List<SceneMesh>, translucent: Boolean): StaticBatch {
    val pos = ArrayList<Float>(); val nor = ArrayList<Float>(); val col = ArrayList<Float>(); val tag = ArrayList<Float>(); val snow = ArrayList<Float>()
    for (sm in meshes) {
        if ((sm.mat.opacity < 1.0) != translucent) continue
        val md = primMesh(sm.prim)
        val m = sm.model
        val c = hexRgb(sm.mat.color)
        val t = when { "sol" == sm.name || sm.name == "terrain-exterieur" -> 1f; sm.name.startsWith("zone-lawn") -> 2f; else -> 0f }
        val sn = if ("snow" in sm.tags) 1f else 0f
        val ghostAlpha = sm.mat.opacity.toFloat()
        for (i in 0 until md.vertexCount) {
            val x = md.positions[i * 3]; val y = md.positions[i * 3 + 1]; val z = md.positions[i * 3 + 2]
            pos.add(m[0] * x + m[4] * y + m[8] * z + m[12]); pos.add(m[1] * x + m[5] * y + m[9] * z + m[13]); pos.add(m[2] * x + m[6] * y + m[10] * z + m[14])
            val nx = md.normals[i * 3]; val ny = md.normals[i * 3 + 1]; val nz = md.normals[i * 3 + 2]
            var wx = m[0] * nx + m[4] * ny + m[8] * nz; var wy = m[1] * nx + m[5] * ny + m[9] * nz; var wz = m[2] * nx + m[6] * ny + m[10] * nz
            val l = sqrt(wx * wx + wy * wy + wz * wz).let { if (it < 1e-9f) 1f else it }
            nor.add(wx / l); nor.add(wy / l); nor.add(wz / l)
            val sh = md.shade[i]
            col.add(c[0] * sh); col.add(c[1] * sh); col.add(c[2] * sh); col.add(ghostAlpha)
            tag.add(t); snow.add(sn)
        }
    }
    return StaticBatch(pos.toFloatArray(), nor.toFloatArray(), col.toFloatArray(), tag.toFloatArray(), snow.toFloatArray())
}

/** Rendu d'un lot de plantes à un instant : couleur de base saisonnière et échelle (feuillage, fleurs). */
class PlantDraw(val batch: PlantBatch, val rgb: FloatArray, val scale: Float)

/** Éléments de la scène qui dépendent de la saison et de l'heure (le reste est figé). */
class SeasonView(val sun: SunState, val sky: SkyState, val groundTint: FloatArray, val lawnTint: FloatArray, val plants: List<PlantDraw>, val warmth: Double, val leafFall: Double)

fun seasonView(scene: SceneDescription, garden: fr.jardin.core.Garden, doy: Double, hour: Double, dryness: Double = 0.4): SeasonView {
    val sdoy = seasonDoy(doy, scene.lat)
    val gs = groundState(sdoy, dryness)
    val date = java.time.LocalDate.ofYearDay(2025, doy.toInt().coerceIn(1, 365))
    val sun = sunDirection(garden, date, hour)
    val draws = ArrayList<PlantDraw>()
    for (b in scene.plants) {
        val plant = b.plant
        val st = if (plant != null && !plant.ghost) plantSeasonState(plant, sdoy) else null
        var color = b.color
        var vis = 1.0
        if (st != null) {
            if (b.part in setOf("crown", "cone", "tuft", "mound", "plume", "fountain", "upright", "fine", "frond", "leaf", "curtain", "hedgebox", "pad")) color = seasonalFoliageColor(color, st)
            vis = partVisibility(b.part, st)
        }
        draws.add(PlantDraw(b, hexRgb(color), vis.toFloat()))
    }
    return SeasonView(sun, skyState(sun.elevation), hexRgb(gs.groundTint), hexRgb(gs.lawnTint), draws, seasonWarmth(sdoy), leafFall(sdoy))
}

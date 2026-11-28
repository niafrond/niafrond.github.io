package fr.jardin.core.gl

import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Port de jardin/gl-season.js : saisons, pousse, repos hivernal, floraison, couleurs d'automne.

fun smooth(a: Double, b: Double, x: Double): Double { val t = clampD((x - a) / (b - a), 0.0, 1.0); return t * t * (3 - 2 * t) }

val MOIS = listOf("janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre")
val SAISONS = listOf("hiver", "printemps", "été", "automne")
/** Jours de l'année représentatifs des 4 saisons. */
val SEASON_DOY = mapOf("hiver" to 15, "printemps" to 105, "été" to 172, "automne" to 288)

/** Jour de l'année (1-366) d'une date. */
fun dayOfYear(d: LocalDate): Int = d.dayOfYear
/** Jour « saisonnier » : décalé de 6 mois dans l'hémisphère sud. */
fun seasonDoy(doy: Double, lat: Double = 46.5): Double = if (lat < 0) ((floor(doy).toInt() + 181) % 365 + 1).toDouble() else doy

fun seasonName(doy: Double, lat: Double = 46.5): String {
    val d = seasonDoy(doy, lat)
    if (d >= 356 || d < 80) return "hiver"
    if (d < 172) return "printemps"
    if (d < 266) return "été"
    return "automne"
}
/** « Printemps · 15 avril » */
fun seasonLabel(date: LocalDate, lat: Double = 46.5): String {
    val s = seasonName(date.dayOfYear.toDouble(), lat)
    return "${s.replaceFirstChar { it.uppercase() }} · ${date.dayOfMonth} ${MOIS[date.monthValue - 1]}"
}

val AUTUMN_HUES = listOf("#e2c13a", "#d9822b", "#b5381f")
fun autumnHue(plant: GlPlant): String = AUTUMN_HUES[(hashStr(plant.id) % 3).toInt()]

private const val BUD0 = 88.0; private const val BUD1 = 135.0
private const val COL0 = 272.0; private const val COL1 = 318.0
private const val FALL0 = 300.0; private const val FALL1 = 345.0

private class Leaf(val density: Double, val spring: Double, val tint: Double)
private fun woodyLeaf(doy: Double) = Leaf(
    if (doy < 200) smooth(BUD0, BUD1, doy) else 1 - smooth(FALL0, FALL1, doy),
    if (doy < 200) 1 - smooth(BUD0 + 8, BUD1 + 28, doy) else 0.0,
    if (doy >= 200) smooth(COL0, COL1, doy) else 0.0,
)

/** Facteur de hauteur / vigueur des herbacées caduques (0,22 -> 1). */
fun dormancy(doy: Double): Double {
    if (doy <= 60) return 0.22
    if (doy < 110) return 0.22 + 0.78 * smooth(60.0, 110.0, doy)
    if (doy <= 300) return 1.0
    if (doy < 335) return 1 - 0.78 * smooth(300.0, 335.0, doy)
    return 0.22
}

/** Intensité de floraison (0-1) avec fondu de 0,3 mois aux extrémités. */
fun flowerAmount(bloom: List<Int>?, doy: Double): Double {
    if (bloom.isNullOrEmpty()) return 0.0
    val set = bloom.toSet()
    val p = ((doy - 0.5) / 365.25) * 12
    val idx = floor(p).toInt()
    val k = (idx % 12) + 1; val frac = p - idx
    if (k !in set) return 0.0
    val prev = ((k + 10) % 12) + 1; val next = (k % 12) + 1
    var v = 1.0
    if (prev !in set) v = min(v, smooth(0.0, 0.3, frac))
    if (next !in set) v = min(v, smooth(0.0, 0.3, 1 - frac))
    return v
}

data class PlantSeasonState(
    val kind: String, val leafDensity: Double, val spring: Double, val tint: Double, val hue: String,
    val scaleY: Double, val bare: Boolean, val flower: Double,
)

fun plantSeasonState(plant: GlPlant, doy: Double): PlantSeasonState {
    var kind = "evergreen"; var leaf = 1.0; var spring = 0.0; var tint = 0.0; var scaleY = 1.0
    if (isWoody(plant)) {
        if (isDeciduousWoody(plant)) { val w = woodyLeaf(doy); kind = "woody"; leaf = w.density; spring = w.spring; tint = w.tint }
        else if (plant.foliage == "semi" && plant.category != "hedge" && !Regex("conifer").containsMatchIn(plant.category)) {
            val w = woodyLeaf(doy); kind = "woody"; leaf = 0.55 + 0.45 * w.density; spring = w.spring * 0.5; tint = w.tint * 0.3
        }
    } else if (plant.foliage == "deciduous" && plant.category != "lawn") {
        val d = dormancy(doy); kind = "herb"; scaleY = d; tint = 1 - d
    } else if (plant.foliage == "semi" && plant.category != "lawn") {
        val d = dormancy(doy); kind = "herb"; scaleY = 0.6 + 0.4 * d; tint = (1 - d) * 0.5
    }
    return PlantSeasonState(kind, leaf, spring, tint, autumnHue(plant), scaleY, kind == "woody" && leaf < 0.04, flowerAmount(plant.bloom, doy))
}

private fun hex(h: String) = doubleArrayOf(h.substring(1, 3).toInt(16).toDouble(), h.substring(3, 5).toInt(16).toDouble(), h.substring(5, 7).toInt(16).toDouble())
private fun jsR(v: Double) = floor(v + 0.5).toInt()
private fun toHex(c: DoubleArray) = "#" + c.joinToString("") { jsR(clampD(it, 0.0, 255.0)).toString(16).padStart(2, '0') }
fun mixHex(a: String, b: String, t: Double): String { val x = hex(a); val y = hex(b); return toHex(DoubleArray(3) { x[it] + (y[it] - x[it]) * t }) }

private val LAWN_KEYS = listOf(0.0 to "#d2dbc8", 60.0 to "#dfe8cc", 105.0 to "#ffffff", 165.0 to "#f0f4dc", 215.0 to "#eceed2", 270.0 to "#efeac6", 320.0 to "#dcdfc3", 365.0 to "#d2dbc8")

data class GroundState(val lawnTint: String, val groundTint: String, val dryness: Double)

fun groundState(doy: Double, dry: Double = 0.4): GroundState {
    var a = LAWN_KEYS[0]; var b = LAWN_KEYS[1]
    for (i in 1 until LAWN_KEYS.size) if (doy <= LAWN_KEYS[i].first) { a = LAWN_KEYS[i - 1]; b = LAWN_KEYS[i]; break }
    var c = mixHex(a.second, b.second, (doy - a.first) / (b.first - a.first).let { if (it == 0.0) 1.0 else it })
    val summer = smooth(180.0, 215.0, doy) * (1 - smooth(250.0, 285.0, doy))
    c = mixHex(c, "#e8d48c", clampD(dry, 0.0, 1.0) * summer * 0.75)
    return GroundState(c, mixHex(c, "#ffffff", 0.15), clampD(dry, 0.0, 1.0) * summer)
}

/** Chaleur de la lumière : +1 au solstice d'été, -1 au solstice d'hiver. */
fun seasonWarmth(doy: Double) = cos(((doy - 172) / 365) * PI * 2)
/** Intensité de la chute de feuilles (0-1). */
fun leafFall(doy: Double) = smooth(285.0, 312.0, doy) * (1 - smooth(338.0, 355.0, doy))
/** Fructification (0-1) des fruitiers. */
fun fruitAmount(plant: GlPlant?, doy: Double): Double {
    if (plant == null || (plant.category != "fruit" && plant.habit != "vegetable-climbing")) return 0.0
    return smooth(180.0, 220.0, doy) * (1 - smooth(300.0, 335.0, doy))
}

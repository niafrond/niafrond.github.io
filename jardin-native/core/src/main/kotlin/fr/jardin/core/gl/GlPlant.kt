package fr.jardin.core.gl

import fr.jardin.core.*
import kotlin.math.max
import kotlin.math.min

// Port de jardin/gl-worker-core.js (partie « fiche de plante », PRNG, familles de ports) : sans dépendance au GPU.

internal fun clampD(v: Double, a: Double, b: Double) = min(b, max(a, v))

/** Facteur de hauteur selon l'âge (0 = jeune -> 0,35 ; 1 = adulte -> 1). */
fun heightFactor(age: Double): Double = 0.35 + 0.65 * clampD(if (age.isFinite()) age else 1.0, 0.0, 1.0)
/** Facteur d'emprise selon l'âge (0,3 -> 1). */
fun widthFactor(age: Double): Double = 0.3 + 0.7 * clampD(if (age.isFinite()) age else 1.0, 0.0, 1.0)

/** Générateur pseudo-aléatoire déterministe (mulberry32, identique au JS). */
class Mulberry32(seed: Long) {
    private var s: Int = seed.toInt()
    fun next(): Double {
        s += 0x6D2B79F5
        var t = s
        t = (t xor (t ushr 15)) * (t or 1)
        t = t xor (t + (t xor (t ushr 7)) * (t or 61))
        return ((t xor (t ushr 14)).toLong() and 0xFFFFFFFFL).toDouble() / 4294967296.0
    }
}

/** Hash FNV-1a 32 bits non signé (identique au JS). */
fun hashStr(s: String): Long {
    var h = 2166136261L.toInt()
    for (c in s) { h = h xor c.code; h *= 16777619 }
    return h.toLong() and 0xFFFFFFFFL
}

private val CONIFERES = setOf("Pinus", "Picea", "Abies", "Cupressus", "Thuja", "Taxus", "Juniperus", "Cedrus", "Chamaecyparis", "Sequoia", "Cryptomeria", "Larix")

/** Fiche allégée d'une essence pour le rendu 3D (équivalent de `slimPlant`, ou de la fiche brute du catalogue si `genus` vide). */
data class GlPlant(
    val id: String,
    val category: String,
    val heightAdult: Double,
    val widthAdult: Double,
    val foliage: String,
    val bloom: List<Int>,
    val flowerColor: String?,
    val foliageColor: String?,
    val spacing: Double,
    val genus: String,
    /** Propriété `habit` du JS (absente sur une fiche brute). */
    val habit: String?,
    /** Port résolu (`habit || habitOf(p).id`). */
    val habitId: String,
    val stems: Int = 0,
    val support: String? = null,
    val culm: String = "#7aa04c",
    val commonName: String = "",
    val latinName: String = "",
    val priceEur: Double? = null,
    val priceUnit: String? = null,
    val wiki: String? = null,
    val fixed: Boolean = false,
    val ghost: Boolean = false,
) {
    companion object {
        private fun base(p: PlantLike): PlantLike = if (p is OverriddenPlant) base(p.base) else p

        private fun build(p: PlantLike, slim: Boolean): GlPlant {
            val b = base(p)
            val cat = b as? Plant
            val hp = habitParams(p)
            val hid = habitOf(p).id
            return GlPlant(
                id = p.id, category = p.category ?: "",
                heightAdult = if (slim) (p.heightAdult?.takeIf { it != 0.0 && it.isFinite() } ?: 1.0) else (p.heightAdult ?: 0.0),
                widthAdult = if (slim) (p.widthAdult?.takeIf { it != 0.0 && it.isFinite() } ?: 1.0) else (p.widthAdult ?: 0.0),
                foliage = if (slim) (p.foliage?.takeIf { it.isNotEmpty() } ?: "deciduous") else (p.foliage ?: ""),
                bloom = cat?.bloom ?: emptyList(), flowerColor = cat?.flowerColor?.takeIf { it.isNotEmpty() },
                foliageColor = cat?.foliageColor?.takeIf { it.isNotEmpty() },
                spacing = p.spacing ?: 0.0,
                genus = if (slim) (p.latinName ?: "").trim().split(Regex("\\s+")).firstOrNull() ?: "" else "",
                habit = if (slim) hp.habit else null, habitId = hid, stems = if (slim) hp.stems else 0,
                support = if (slim) hp.support else null, culm = culmColor(p),
                commonName = p.commonName ?: "", latinName = p.latinName ?: "",
                priceEur = cat?.priceEur, priceUnit = cat?.priceUnit, wiki = cat?.wiki,
            )
        }
        /** `slimPlant` du JS. */
        fun slim(p: PlantLike): GlPlant = build(p, true)
        /** Fiche brute du catalogue (sans `genus` ni `habit` propres), comme vue par `buildLabelGroups`. */
        fun raw(p: PlantLike): GlPlant = build(p, false)
    }
}

/** Couleur des chaumes d'un bambou selon l'espèce. */
fun culmColor(p: PlantLike?): String {
    val t = if (p == null) null else TAGS_BY_PLANT[p.id]
    val txt = "${p?.latinName ?: ""} ${p?.commonName ?: ""} ${t?.note ?: ""}"
    if (Regex("nigra|noir|black", RegexOption.IGNORE_CASE).containsMatchIn(txt)) return "#2b2723"
    if (Regex("aurea|jaune|sulphur|holochrys|vivax|yellow", RegexOption.IGNORE_CASE).containsMatchIn(txt)) return "#cdb44a"
    return "#7aa04c"
}

val LAWN_PLANT = GlPlant("_lawn", "lawn", 0.14, 0.3, "evergreen", emptyList(), null, "#6aa84a", 0.0, "", null, "lawn")

/** Forme de rendu d'une essence : tree | conifer | shrub | hedge | tuft | grass | mound | lawn. */
fun kindOf(p: GlPlant): String {
    val c = p.category
    if (c == "lawn") return "lawn"
    if (p.habit == "bamboo") return "shrub"
    if (c == "tree" || c == "fruit") return if (p.genus in CONIFERES) "conifer" else "tree"
    if (c == "hedge") return if (p.genus in CONIFERES) "conifer" else "hedge"
    if (c == "shrub") return if (p.genus in CONIFERES && p.heightAdult > 2.5) "conifer" else "shrub"
    if (c == "climber") return "shrub"
    if (c == "groundcover") return "mound"
    if (c == "grass") return "grass"
    if (p.heightAdult < 0.15) return "mound"
    return "tuft"
}
fun isWoody(p: GlPlant) = kindOf(p) in setOf("tree", "conifer", "shrub", "hedge")
fun isDeciduousWoody(p: GlPlant) = isWoody(p) && kindOf(p) != "conifer" && p.foliage == "deciduous"

/** Port -> famille de dessin. */
val FAMILY: Map<String, String> = mapOf(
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
fun familyOf(p: GlPlant): String = FAMILY[p.habit ?: p.habitId] ?: "dome"

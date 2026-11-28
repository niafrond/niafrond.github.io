package fr.jardin.core.render

import fr.jardin.core.Point

/**
 * Primitives 2D neutres produites par le noyau (équivalent du SVG du web) : l'application les dessine
 * (Compose Canvas), le PDF ou les tests les lisent. Coordonnées en pixels de la scène (origine en haut à gauche).
 */
sealed interface Prim {
    /** Étiquette sémantique (« zone », « plant », « dim », « legend »…), utile aux tests et aux filtres. */
    val tag: String?
}

/** Polygone (fermé) ou polyligne (ouverte) ; `round` = jointures/extrémités arrondies. */
data class PPoly(
    val pts: List<Point>,
    val closed: Boolean = true,
    val fill: String? = null,
    val fillOpacity: Double = 1.0,
    val stroke: String? = null,
    val strokeWidth: Double = 1.0,
    val strokeOpacity: Double = 1.0,
    val dash: List<Double> = emptyList(),
    val round: Boolean = false,
    override val tag: String? = null,
) : Prim

data class PCircle(
    val cx: Double, val cy: Double, val r: Double,
    val fill: String? = null, val fillOpacity: Double = 1.0,
    val stroke: String? = null, val strokeWidth: Double = 1.0, val strokeOpacity: Double = 1.0,
    val dash: List<Double> = emptyList(),
    override val tag: String? = null,
) : Prim

data class PEllipse(
    val cx: Double, val cy: Double, val rx: Double, val ry: Double, val rotDeg: Double = 0.0,
    val fill: String? = null, val fillOpacity: Double = 1.0,
    val stroke: String? = null, val strokeWidth: Double = 1.0,
    override val tag: String? = null,
) : Prim

/** Texte ; `anchor` = start | middle | end ; `halo` = contour clair (paint-order stroke du web). */
data class PText(
    val x: Double, val y: Double, val text: String, val size: Double = 11.0, val bold: Boolean = false,
    val anchor: String = "start", val fill: String = "#222222",
    val halo: String? = null, val haloWidth: Double = 3.0, val rotDeg: Double = 0.0, val opacity: Double = 1.0,
    override val tag: String? = null,
) : Prim

/** Scène : taille, fond et primitives dans l'ordre de dessin. */
data class Scene(val width: Double, val height: Double, val background: String?, val prims: List<Prim>) {
    fun withTag(tag: String) = prims.filter { it.tag == tag }
    fun count(tag: String) = prims.count { it.tag == tag }
    fun texts(tag: String? = null) = prims.filterIsInstance<PText>().filter { tag == null || it.tag == tag }
}

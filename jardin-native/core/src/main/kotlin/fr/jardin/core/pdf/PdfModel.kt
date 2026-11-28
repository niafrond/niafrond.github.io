package fr.jardin.core.pdf

import fr.jardin.core.Garden

// Description d'un document PDF sous forme de pages de primitives (texte, ligne, rectangle, cercle, chemin, image, lien)
// avec des calques nommés. Repère : origine en haut à gauche, y vers le bas, unité = point (1/72 pouce).
// Le noyau ne dessine rien : `app` écrit cette description avec `android.graphics.pdf.PdfDocument`.

enum class PdfAlign { LEFT, CENTER, RIGHT }

data class PdfSize(val w: Double, val h: Double) {
    companion object {
        val A4 = PdfSize(595.28, 841.89)
        val A4_LANDSCAPE = PdfSize(841.89, 595.28)
        val A3_LANDSCAPE = PdfSize(1190.55, 841.89)
    }
}

data class PdfPt(val x: Double, val y: Double)

sealed interface PdfOp { val layer: String?; fun moved(dx: Double, dy: Double, layerOverride: String? = null, extraOpacity: Double = 1.0): PdfOp }

data class TextOp(
    val text: String, val x: Double, val y: Double, val size: Double = 9.0, val font: PdfFont = PdfFont.REGULAR,
    val color: String = "#1b1b1b", val align: PdfAlign = PdfAlign.LEFT, val opacity: Double = 1.0, override val layer: String? = null,
) : PdfOp {
    override fun moved(dx: Double, dy: Double, layerOverride: String?, extraOpacity: Double) = copy(x = x + dx, y = y + dy, opacity = opacity * extraOpacity, layer = layerOverride ?: layer)
}

data class LineOp(
    val x1: Double, val y1: Double, val x2: Double, val y2: Double, val color: String = "#1b1b1b", val width: Double = 0.5,
    val dash: List<Double>? = null, val opacity: Double = 1.0, override val layer: String? = null,
) : PdfOp {
    override fun moved(dx: Double, dy: Double, layerOverride: String?, extraOpacity: Double) = copy(x1 = x1 + dx, y1 = y1 + dy, x2 = x2 + dx, y2 = y2 + dy, opacity = opacity * extraOpacity, layer = layerOverride ?: layer)
}

data class RectOp(
    val x: Double, val y: Double, val w: Double, val h: Double, val fill: String? = null, val stroke: String? = null,
    val lineWidth: Double = 0.5, val radius: Double = 0.0, val opacity: Double = 1.0, override val layer: String? = null,
) : PdfOp {
    override fun moved(dx: Double, dy: Double, layerOverride: String?, extraOpacity: Double) = copy(x = x + dx, y = y + dy, opacity = opacity * extraOpacity, layer = layerOverride ?: layer)
}

data class CircleOp(
    val cx: Double, val cy: Double, val r: Double, val fill: String? = null, val stroke: String? = null,
    val lineWidth: Double = 0.5, val opacity: Double = 1.0, override val layer: String? = null,
) : PdfOp {
    override fun moved(dx: Double, dy: Double, layerOverride: String?, extraOpacity: Double) = copy(cx = cx + dx, cy = cy + dy, opacity = opacity * extraOpacity, layer = layerOverride ?: layer)
}

data class PathOp(
    val points: List<PdfPt>, val close: Boolean = true, val fill: String? = null, val stroke: String? = null,
    val lineWidth: Double = 0.5, val dash: List<Double>? = null, val opacity: Double = 1.0, override val layer: String? = null,
) : PdfOp {
    override fun moved(dx: Double, dy: Double, layerOverride: String?, extraOpacity: Double) = copy(points = points.map { PdfPt(it.x + dx, it.y + dy) }, opacity = opacity * extraOpacity, layer = layerOverride ?: layer)
}

/** Image JPEG/PNG déjà enregistrée dans `PdfDocSpec.images` sous `imageId`. */
data class ImageOp(val imageId: String, val x: Double, val y: Double, val w: Double, val h: Double, override val layer: String? = null) : PdfOp {
    override fun moved(dx: Double, dy: Double, layerOverride: String?, extraOpacity: Double) = copy(x = x + dx, y = y + dy, layer = layerOverride ?: layer)
}

/** Zone cliquable vers une autre page (index 0-based dans `PdfDocSpec.pages`). */
data class LinkOp(val x: Double, val y: Double, val w: Double, val h: Double, val targetPage: Int, override val layer: String? = null) : PdfOp {
    override fun moved(dx: Double, dy: Double, layerOverride: String?, extraOpacity: Double) = copy(x = x + dx, y = y + dy)
}

class PdfPage(val size: PdfSize) {
    val w get() = size.w
    val h get() = size.h
    val ops = ArrayList<PdfOp>()
    var currentLayer: String? = null
    var index: Int = -1

    fun text(t: String, x: Double, y: Double, size: Double = 9.0, font: PdfFont = PdfFont.REGULAR, color: String = "#1b1b1b", align: PdfAlign = PdfAlign.LEFT) {
        if (t.isNotEmpty()) ops.add(TextOp(t, x, y, size, font, color, align, layer = currentLayer))
    }
    fun line(x1: Double, y1: Double, x2: Double, y2: Double, color: String = "#1b1b1b", width: Double = 0.5, dash: List<Double>? = null) { ops.add(LineOp(x1, y1, x2, y2, color, width, dash, layer = currentLayer)) }
    fun rect(x: Double, y: Double, w: Double, h: Double, fill: String? = null, stroke: String? = null, lineWidth: Double = 0.5, radius: Double = 0.0) { ops.add(RectOp(x, y, w, h, fill, stroke, lineWidth, radius, layer = currentLayer)) }
    fun circle(cx: Double, cy: Double, r: Double, fill: String? = null, stroke: String? = null, lineWidth: Double = 0.5) { ops.add(CircleOp(cx, cy, r, fill, stroke, lineWidth, layer = currentLayer)) }
    fun path(points: List<PdfPt>, close: Boolean = true, fill: String? = null, stroke: String? = null, lineWidth: Double = 0.5) { ops.add(PathOp(points, close, fill, stroke, lineWidth, layer = currentLayer)) }
    fun image(id: String, x: Double, y: Double, w: Double, h: Double) { ops.add(ImageOp(id, x, y, w, h, layer = currentLayer)) }
    fun link(x: Double, y: Double, w: Double, h: Double, target: PdfPage) { ops.add(LinkOp(x, y, w, h, target.index)) }
    /** Ajoute des primitives (ex. un plan) décalées de (dx, dy), dans un calque éventuel. */
    fun addAll(list: List<PdfOp>, dx: Double = 0.0, dy: Double = 0.0, layer: String? = null) { list.forEach { ops.add(it.moved(dx, dy, layer ?: currentLayer)) } }
    inline fun inLayer(name: String, block: () -> Unit) { val old = currentLayer; currentLayer = name; try { block() } finally { currentLayer = old } }
}

class PdfImage(val id: String, val bytes: ByteArray, val mime: String, val width: Int, val height: Int)

data class PdfOutline(val title: String, val pageIndex: Int, val level: Int)

class PdfDocSpec(val title: String, val author: String, val subject: String, val filename: String) {
    val pages = ArrayList<PdfPage>()
    val images = LinkedHashMap<String, PdfImage>()
    val outline = ArrayList<PdfOutline>()
    /** Calques nommés, dans l'ordre. */
    val layers = LinkedHashSet<String>()

    fun addPage(size: PdfSize): PdfPage = PdfPage(size).also { it.index = pages.size; pages.add(it) }
    fun addImage(img: PdfImage): String { images[img.id] = img; return img.id }
    fun addOutline(title: String, page: PdfPage, level: Int = 0) { outline.add(PdfOutline(title, page.index, level)) }
    fun allText(): String = pages.joinToString("\n") { p -> p.ops.filterIsInstance<TextOp>().joinToString(" ") { it.text } }
}

/** Calques du plan complet. */
object PlanLayers {
    const val TERRAIN = "Terrain et existant"; const val ITEMS = "Mobilier"; const val ZONES = "Zones"
    const val PLANTS = "Plantations"; const val DIMS = "Cotes"; const val LEGEND = "Légende"
    val ALL = listOf(TERRAIN, ITEMS, ZONES, PLANTS, DIMS, LEGEND)
}

/** Couches élémentaires du plan : sert à `PlanRequest.layers` et `PlanRequest.ghost`. */
object PlanPart {
    const val TERRAIN = "terrain"; const val EXISTING = "existing"; const val ITEMS = "items"; const val ZONES = "zones"
    const val PLANTS = "plants"; const val ZONE_NAMES = "zoneNames"; const val NUMBERS = "numbers"; const val DIMS = "dims"; const val NAMES = "names"
    val ALL = setOf(TERRAIN, EXISTING, ITEMS, ZONES, PLANTS, ZONE_NAMES, NUMBERS, DIMS)
}

/**
 * Demande de plan : le noyau PDF ne sait pas dessiner un plan, il le demande à une `PlanPrimitiveSource`
 * (le rendu 2D vectoriel de `fr.jardin.core.render` quand il existe ; `SimplePlanSource` en attendant).
 * Les primitives rendues sont dans le repère de la boîte (0,0 = coin haut-gauche, largeur `widthPt`, hauteur `heightPt`).
 */
data class PlanRequest(
    val garden: Garden,
    val widthPt: Double,
    val heightPt: Double,
    /** Couches dessinées normalement (`PlanPart`). */
    val layers: Set<String> = PlanPart.ALL,
    /** Couches dessinées adoucies (opacité 0,35, niveaux de gris). */
    val ghost: Set<String> = emptySet(),
    /** Numérotation : essences (plantId -> n), zones (zoneId -> n), éléments (clé -> n). */
    val speciesNumbers: Map<String, Int> = emptyMap(),
    val zoneNumbers: Map<String, Int> = emptyMap(),
    val elementNumbers: Map<String, Int> = emptyMap(),
    val cropZoneId: String? = null,
    val cropMargin: Double = 1.2,
    val month: Int? = null,
    /** Plan allégé (sans plantations ni motifs). */
    val simple: Boolean = false,
    /** Fond transparent (calques). */
    val transparentBackground: Boolean = false,
)

fun interface PlanPrimitiveSource { fun render(request: PlanRequest): List<PdfOp> }

/** Photo d'essence (JPEG) injectée par l'app ; `null` = repli sur une pastille de couleur. */
class PlantPhotoData(val bytes: ByteArray, val width: Int, val height: Int, val pageUrl: String = "")
fun interface PlantPhotoSource { fun photoFor(plantId: String): PlantPhotoData? }

/** Options du PDF (équivalent de `toPdfOptions` de `ui/pdf-dialog.js`). */
data class PdfOptions(
    val simplified: Boolean = false,
    val format: String = "a4",
    val level1: Boolean = true, val level2: Boolean = true, val level3: Boolean = true,
    val zonePages: Boolean = true,
    val advice: Boolean = true,
    val shopping: Boolean = true,
    val photos: Boolean = true,
    val iso: Boolean = false,
    val layers: Boolean = true,
    /** Mois de floraison représenté (1-12) ; null = pleine floraison. */
    val month: Int? = null,
) {
    val planSize: PdfSize get() = if (format == "a3") PdfSize.A3_LANDSCAPE else PdfSize.A4_LANDSCAPE
    /** Mode simplifié du web : sans photos, vues isométriques ni calques. */
    fun asSimplified() = copy(simplified = true, photos = false, iso = false, layers = false)
    fun toJson(): String = "{\"simplified\":$simplified,\"format\":\"$format\",\"l1\":$level1,\"l2\":$level2,\"l3\":$level3,\"zonePages\":$zonePages,\"advice\":$advice,\"shopping\":$shopping,\"photos\":$photos,\"iso\":$iso,\"layers\":$layers,\"month\":${month ?: "null"}}"
    companion object {
        fun fromJson(s: String?): PdfOptions {
            if (s.isNullOrBlank()) return PdfOptions()
            fun b(k: String, d: Boolean) = Regex("\"$k\":(true|false)").find(s)?.groupValues?.get(1)?.toBoolean() ?: d
            return PdfOptions(
                simplified = b("simplified", false), format = Regex("\"format\":\"(a3|a4)\"").find(s)?.groupValues?.get(1) ?: "a4",
                level1 = b("l1", true), level2 = b("l2", true), level3 = b("l3", true), zonePages = b("zonePages", true), advice = b("advice", true),
                shopping = b("shopping", true), photos = b("photos", true), iso = b("iso", false), layers = b("layers", true),
                month = Regex("\"month\":(\\d+)").find(s)?.groupValues?.get(1)?.toInt()?.takeIf { it in 1..12 },
            )
        }
    }
}

/** Progression : `step`/`total` ; `label` en français. */
data class PdfProgress(val label: String, val step: Int, val total: Int) { val percent: Int get() = (step * 100) / maxOf(1, total) }

class PdfCancelled : RuntimeException("Génération annulée")

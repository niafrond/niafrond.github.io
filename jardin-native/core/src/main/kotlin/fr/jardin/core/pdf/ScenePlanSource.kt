package fr.jardin.core.pdf

import fr.jardin.core.*
import fr.jardin.core.render.*
import kotlin.math.min

/**
 * Branche le rendu 2D du noyau (`fr.jardin.core.render.renderPlan`) sur le PDF : chaque couche demandée est rendue en
 * primitives de scène puis convertie en primitives PDF (mise à l'échelle dans la boîte, couches « adoucies » en gris).
 * Gros plan d'une zone (`cropZoneId`) : repli sur `SimplePlanSource` (le rendu 2D ne sait pas recadrer).
 * Limite : pas de pastilles numérotées sur le plan (la légende numérotée reste à droite et dans les tableaux).
 */
class ScenePlanSource(private val plantLookup: PlantLookup = defaultPlantLookup, private val fallback: PlanPrimitiveSource = SimplePlanSource()) : PlanPrimitiveSource {

    override fun render(request: PlanRequest): List<PdfOp> {
        if (request.cropZoneId != null) return fallback.render(request)
        val out = ArrayList<PdfOp>()
        val rest = request.layers
        val layerNames = mapOf(PlanPart.TERRAIN to PlanLayers.TERRAIN, PlanPart.EXISTING to PlanLayers.TERRAIN, PlanPart.ITEMS to PlanLayers.ITEMS, PlanPart.ZONES to PlanLayers.ZONES,
            PlanPart.ZONE_NAMES to PlanLayers.ZONES, PlanPart.PLANTS to PlanLayers.PLANTS, PlanPart.NUMBERS to PlanLayers.PLANTS, PlanPart.DIMS to PlanLayers.DIMS)
        if (!request.transparentBackground) out.add(RectOp(0.0, 0.0, request.widthPt, request.heightPt, fill = "#ffffff"))
        if (request.transparentBackground) {
            // un rendu par calque nommé, fond transparent
            val groups = listOf(
                PlanLayers.TERRAIN to setOf(PlanPart.TERRAIN, PlanPart.EXISTING), PlanLayers.ITEMS to setOf(PlanPart.ITEMS), PlanLayers.ZONES to setOf(PlanPart.ZONES, PlanPart.ZONE_NAMES),
                PlanLayers.PLANTS to setOf(PlanPart.PLANTS), PlanLayers.DIMS to setOf(PlanPart.DIMS),
            )
            for ((name, parts) in groups) { val on = parts.intersect(rest); if (on.isNotEmpty()) out.addAll(sceneOps(request, on, false, name, transparent = true)) }
            if (PlanPart.TERRAIN in rest) out.addAll(sceneOps(request, emptySet(), false, PlanLayers.LEGEND, transparent = true, frameOnly = true))
            return out
        }
        if (request.ghost.isNotEmpty()) out.addAll(sceneOps(request, request.ghost - rest, true, null))
        out.addAll(sceneOps(request, rest, false, null, frameOnly = rest.isEmpty()))
        @Suppress("UNUSED_VARIABLE") val unused = layerNames
        return out
    }

    private fun sceneOps(req: PlanRequest, parts: Set<String>, ghost: Boolean, layer: String?, transparent: Boolean = false, frameOnly: Boolean = false): List<PdfOp> {
        if (parts.isEmpty() && !frameOnly) return emptyList()
        val layers = RenderLayers(
            terrain = PlanPart.TERRAIN in parts, items = PlanPart.ITEMS in parts, existing = PlanPart.EXISTING in parts, zones = PlanPart.ZONES in parts,
            plants = PlanPart.PLANTS in parts && !req.simple, zoneNames = PlanPart.ZONE_NAMES in parts, names = false, dims = PlanPart.DIMS in parts,
            legend = false, sun = false, frame = frameOnly || (!ghost && PlanPart.TERRAIN in parts), cartouche = false,
        )
        val scene = renderPlan(req.garden, PlanOpts(view = "plan", age = "adult", month = req.month, layers = layers, width = req.widthPt / 0.72, height = req.heightPt / 0.72, lookup = plantLookup))
        val s = min(req.widthPt / scene.width, req.heightPt / scene.height)
        val dx = (req.widthPt - scene.width * s) / 2; val dy = (req.heightPt - scene.height * s) / 2
        val op = if (ghost) 0.35 else 1.0
        val ops = scene.prims.mapNotNull { toOp(it, s, dx, dy, ghost, op, layer) }
        return if (transparent || scene.background == null) ops else listOf<PdfOp>(RectOp(dx, dy, scene.width * s, scene.height * s, fill = if (ghost) null else scene.background)) + ops
    }

    private fun col(c: String?, ghost: Boolean): String? {
        if (c == null) return null
        if (!ghost) return c
        val h = c.removePrefix("#"); if (h.length != 6) return "#bbbbbb"
        val v = (h.substring(0, 2).toInt(16) * 0.3 + h.substring(2, 4).toInt(16) * 0.59 + h.substring(4, 6).toInt(16) * 0.11).toInt().coerceIn(0, 255)
        return "#" + "%02x".format(v).repeat(3)
    }

    private fun toOp(p: Prim, s: Double, dx: Double, dy: Double, ghost: Boolean, op: Double, layer: String?): PdfOp? = when (p) {
        is PPoly -> if (p.pts.size < 2) null else PathOp(p.pts.map { PdfPt(dx + it.x * s, dy + it.y * s) }, p.closed, col(p.fill, ghost), col(p.stroke, ghost), (p.strokeWidth * s).coerceAtLeast(0.2),
            p.dash.takeIf { it.isNotEmpty() }?.map { it * s }, op * (if (p.fill != null) p.fillOpacity else p.strokeOpacity), layer)
        is PCircle -> CircleOp(dx + p.cx * s, dy + p.cy * s, p.r * s, col(p.fill, ghost), col(p.stroke, ghost), (p.strokeWidth * s).coerceAtLeast(0.2), op * (if (p.fill != null) p.fillOpacity else p.strokeOpacity), layer)
        is PEllipse -> {
            val a = Math.toRadians(p.rotDeg)
            val pts = (0 until 20).map { i -> val t = Math.PI * 2 * i / 20; val ex = p.rx * Math.cos(t); val ey = p.ry * Math.sin(t)
                PdfPt(dx + (p.cx + ex * Math.cos(a) - ey * Math.sin(a)) * s, dy + (p.cy + ex * Math.sin(a) + ey * Math.cos(a)) * s) }
            PathOp(pts, true, col(p.fill, ghost), col(p.stroke, ghost), (p.strokeWidth * s).coerceAtLeast(0.2), null, op * p.fillOpacity, layer)
        }
        is PText -> TextOp(p.text, dx + p.x * s, dy + p.y * s, (p.size * s).coerceAtLeast(4.0), if (p.bold) PdfFont.BOLD else PdfFont.REGULAR, col(p.fill, ghost) ?: "#222222",
            when (p.anchor) { "middle" -> PdfAlign.CENTER; "end" -> PdfAlign.RIGHT; else -> PdfAlign.LEFT }, op * p.opacity, layer)
    }
}

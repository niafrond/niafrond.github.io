package fr.jardin.core.pdf

import fr.jardin.core.*
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Rendu vectoriel de secours du plan (contour, zones, mobilier, existant, plantes simplifiées, cotes).
 * À remplacer par la source de `fr.jardin.core.render` dès qu'elle existe (même interface `PlanPrimitiveSource`).
 */
class SimplePlanSource(private val plantLookup: PlantById = { Catalog.getPlant(it) }) : PlanPrimitiveSource {
    private fun grey(hex: String): String {
        val h = hex.removePrefix("#"); if (h.length != 6) return "#bbbbbb"
        val r = h.substring(0, 2).toInt(16); val g = h.substring(2, 4).toInt(16); val b = h.substring(4, 6).toInt(16)
        val l = ((r * 0.3 + g * 0.59 + b * 0.11)).toInt().coerceIn(0, 255)
        return "#" + "%02x".format(l).repeat(3)
    }

    override fun render(request: PlanRequest): List<PdfOp> {
        val g = request.garden
        val pts = ArrayList<Point>()
        val crop = request.cropZoneId?.let { id -> g.zones.firstOrNull { it.id == id } }
        if (crop != null) { pts.addAll(shapePolygon(crop.shape)) } else {
            pts.addAll(g.boundary)
            g.zones.forEach { pts.addAll(shapePolygon(it.shape)) }
            g.obstacles.forEach { o -> o.points?.let(pts::addAll) }
            g.items.forEach { pts.add(Point(it.x, it.y)) }
        }
        val out = ArrayList<PdfOp>()
        if (!request.transparentBackground) out.add(RectOp(0.0, 0.0, request.widthPt, request.heightPt, fill = "#ffffff"))
        if (pts.isEmpty()) {
            out.add(TextOp("Plan vide", request.widthPt / 2, request.heightPt / 2, 10.0, PdfFont.ITALIC, PdfColors.MUTED, PdfAlign.CENTER))
            return out
        }
        val b = bounds(pts)
        val margin = if (crop != null) request.cropMargin else 0.8
        val bw = max(b.width + 2 * margin, 1.0); val bh = max(b.height + 2 * margin, 1.0)
        val pad = 10.0
        val s = min((request.widthPt - 2 * pad) / bw, (request.heightPt - 2 * pad) / bh)
        val ox = (request.widthPt - bw * s) / 2 + margin * s - b.minX * s
        val oy = (request.heightPt - bh * s) / 2 + margin * s - b.minY * s
        fun px(p: Point) = PdfPt(ox + p.x * s, oy + p.y * s)
        fun mode(part: String): Double? = when { part in request.layers -> 1.0; part in request.ghost -> 0.35; else -> null }
        fun col(c: String, op: Double) = if (op < 1.0) grey(c) else c
        fun add(part: String, layerName: String, f: (Double) -> List<PdfOp>) { mode(part)?.let { op -> f(op).forEach { out.add(it.moved(0.0, 0.0, layerName)) } } }

        add(PlanPart.TERRAIN, PlanLayers.TERRAIN) { op ->
            val l = ArrayList<PdfOp>()
            if (g.boundary.size >= 2) l.add(PathOp(g.boundary.map(::px), close = g.boundaryClosed || g.boundary.size >= 3, fill = "#f7f4ea", stroke = col("#444444", op), lineWidth = 1.4, opacity = op))
            for (o in g.obstacles) {
                val p = o.points ?: continue
                if (p.size < 2) continue
                val closed = o.kind == "house" || o.kind == "shed"
                l.add(PathOp(p.map(::px), close = closed, fill = if (closed) col("#e3e3e3", op) else null, stroke = col("#424242", op), lineWidth = if (closed) 1.0 else 2.0, opacity = op))
            }
            l
        }
        add(PlanPart.EXISTING, PlanLayers.TERRAIN) { op ->
            g.existing.map { e ->
                val ps = e.points
                if (ps != null && ps.size >= 2) PathOp(ps.map(::px), close = false, stroke = col("#6d4c41", op), lineWidth = 2.0, opacity = op)
                else CircleOp(px(Point(e.x, e.y)).x, px(Point(e.x, e.y)).y, max(2.0, e.width * s / 2), fill = col("#9ccc65", op), stroke = col("#33442d", op), lineWidth = 0.6, opacity = op)
            }
        }
        add(PlanPart.ZONES, PlanLayers.ZONES) { op ->
            g.zones.mapNotNull { z ->
                val poly = shapePolygon(z.shape); if (poly.size < 2) return@mapNotNull null
                val c = getZoneType(z.type)?.color ?: "#9e9e9e"
                PathOp(poly.map(::px), fill = col(c, op), stroke = col("#2f5233", op), lineWidth = 0.8, opacity = if (op < 1.0) op else 0.55)
            }
        }
        add(PlanPart.ITEMS, PlanLayers.ITEMS) { op ->
            g.items.mapNotNull { it ->
                val k = getItemKind(it.kind) ?: return@mapNotNull null
                PathOp(itemPolygon(it).map(::px), fill = col(k.color, op), stroke = col("#333333", op), lineWidth = 0.7, opacity = op)
            }
        }
        if (!request.simple) add(PlanPart.PLANTS, PlanLayers.PLANTS) { op ->
            val l = ArrayList<PdfOp>()
            for (z in g.zones) {
                val poly = shapePolygon(z.shape); if (poly.size < 3) continue
                val bb = bounds(poly)
                for (pl in z.plantings) {
                    val plant = plantLookup(pl.plantId) ?: continue
                    if (plant.category == "lawn") continue
                    val n = max(1, pl.count ?: 1)
                    val radius = max(1.5, min(plant.widthAdult.takeIf { it > 0 } ?: 0.6, 4.0) * s / 2 * 0.7)
                    val side = max(1, Math.ceil(sqrt(n.toDouble())).toInt())
                    var placed = 0; var attempt = 0
                    val seed = (pl.plantId.hashCode() and 0xff) / 255.0
                    while (placed < n && attempt < n * 12 + 30) {
                        val i = attempt % (side * side)
                        val fx = ((i % side) + 0.5 + (if ((i / side) % 2 == 0) 0.0 else 0.25) + seed * 0.2) / (side + 0.5)
                        val fy = ((i / side) + 0.5) / side
                        val q = Point(bb.minX + bb.width * fx.coerceIn(0.02, 0.98) + (attempt / (side * side)) * 0.07, bb.minY + bb.height * fy)
                        attempt++
                        if (!pointInPolygon(q, poly)) continue
                        val p = px(q)
                        l.add(CircleOp(p.x, p.y, radius, fill = col(plant.foliageColor?.takeIf { it.length == 7 } ?: "#6aa04a", op), stroke = col("#33442d", op), lineWidth = 0.4, opacity = if (op < 1.0) op else 0.9))
                        val fc = plant.flowerColor?.takeIf { it.length == 7 && (request.month == null || request.month in plant.bloom) }
                        if (fc != null) l.add(CircleOp(p.x, p.y, radius * 0.4, fill = col(fc, op), opacity = op))
                        placed++
                    }
                }
            }
            l
        }
        if (PlanPart.NUMBERS in request.layers || request.zoneNumbers.isNotEmpty() || request.speciesNumbers.isNotEmpty()) {
            val l = ArrayList<PdfOp>()
            for (z in g.zones) {
                val c = px(centroid(shapePolygon(z.shape)))
                request.zoneNumbers[z.id]?.let { n ->
                    if (PlanPart.ZONE_NAMES in request.layers || PlanPart.ZONES in request.layers) {
                        l.add(RectOp(c.x - 9, c.y - 6.5, 18.0, 13.0, fill = "#ffffff", stroke = "#111111", lineWidth = 0.8, radius = 6.5))
                        l.add(TextOp("Z$n", c.x, c.y + 3, 8.0, PdfFont.BOLD, "#111111", PdfAlign.CENTER))
                    }
                }
                if (PlanPart.PLANTS in request.layers) {
                    var k = 0
                    for (pl in z.plantings.distinctBy { it.plantId }) {
                        val n = request.speciesNumbers[pl.plantId] ?: continue
                        val dx = (k++ - 1) * 14.0
                        l.add(CircleOp(c.x + dx, c.y + 16, 6.0, fill = "#ffffff", stroke = "#111111", lineWidth = 0.7))
                        l.add(TextOp(n.toString(), c.x + dx, c.y + 18.8, 6.5, PdfFont.BOLD, "#111111", PdfAlign.CENTER))
                    }
                }
            }
            for (it in g.items) request.elementNumbers["item:${it.id}"]?.let { n ->
                val p = px(Point(it.x, it.y)); l.add(CircleOp(p.x, p.y, 6.0, fill = "#111111")); l.add(TextOp(n.toString(), p.x, p.y + 2.8, 6.5, PdfFont.BOLD, "#ffffff", PdfAlign.CENTER))
            }
            l.forEach { out.add(it.moved(0.0, 0.0, PlanLayers.PLANTS)) }
        }
        if (PlanPart.DIMS in request.layers && g.boundary.size >= 2) {
            val n = g.boundary.size
            for (i in 0 until (if (g.boundaryClosed || n >= 3) n else n - 1)) {
                val a = g.boundary[i]; val c = g.boundary[(i + 1) % n]
                val d = distance(a, c); if (d < 0.3) continue
                val m = px(Point((a.x + c.x) / 2, (a.y + c.y) / 2))
                out.add(TextOp("%.2f m".format(d).replace('.', ','), m.x, m.y - 2, 7.0, PdfFont.REGULAR, "#222222", PdfAlign.CENTER, layer = PlanLayers.DIMS))
            }
        }
        // nord et échelle
        val ang = Math.toRadians(g.context.northAngle); val cx = request.widthPt - 26; val cy = 26.0; val R = 14.0
        out.add(CircleOp(cx, cy, R, stroke = "#888888", lineWidth = 0.6, layer = PlanLayers.LEGEND))
        val tip = PdfPt(cx + Math.sin(ang) * R * 0.85, cy - Math.cos(ang) * R * 0.85)
        out.add(PathOp(listOf(tip, PdfPt(cx + Math.sin(ang + 2.5) * R * 0.45, cy - Math.cos(ang + 2.5) * R * 0.45), PdfPt(cx, cy), PdfPt(cx + Math.sin(ang - 2.5) * R * 0.45, cy - Math.cos(ang - 2.5) * R * 0.45)), fill = "#222222", layer = PlanLayers.LEGEND))
        out.add(TextOp("N", tip.x + Math.sin(ang) * 7 - 2, tip.y - Math.cos(ang) * 7 + 3, 8.0, PdfFont.BOLD, layer = PlanLayers.LEGEND))
        val meters = listOf(0.5, 1.0, 2.0, 5.0, 10.0, 20.0).lastOrNull { it * s < request.widthPt / 3 } ?: 0.5
        out.add(LineOp(12.0, request.heightPt - 12, 12 + meters * s, request.heightPt - 12, "#222222", 1.5, layer = PlanLayers.LEGEND))
        out.add(TextOp("${if (meters == meters.toInt().toDouble()) meters.toInt().toString() else meters.toString().replace('.', ',')} m", 12.0, request.heightPt - 16, 7.0, layer = PlanLayers.LEGEND))
        return out
    }
}

package fr.jardin.core.pdf

import fr.jardin.core.*
import java.text.Normalizer
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.roundToInt

// Contenu du PDF du jardin (port de `pdf-content.js`) : couverture, plans en niveaux cumulatifs, plan complet à calques,
// fiches par zone, conseils, calendrier, entretien, arrosage, protection hivernale, listes de courses, hypothèses.

/** Dépendances injectées (testables) : plan, photos, annulation, progression, date. */
class PdfEnv(
    val plans: PlanPrimitiveSource = SimplePlanSource(),
    val photos: PlantPhotoSource? = null,
    val plantLookup: PlantById = { Catalog.getPlant(it) },
    val isCancelled: () -> Boolean = { false },
    val onProgress: (PdfProgress) -> Unit = {},
    val today: LocalDate = LocalDate.now(),
    val appVersion: String = "",
)

object PdfContent {
    private val MONTHS = listOf("Janvier", "Février", "Mars", "Avril", "Mai", "Juin", "Juillet", "Août", "Septembre", "Octobre", "Novembre", "Décembre")
    private val MONTHS_SHORT = listOf("Janv.", "Févr.", "Mars", "Avr.", "Mai", "Juin", "Juil.", "Août", "Sept.", "Oct.", "Nov.", "Déc.")
    private val OBSTACLE_LABELS = mapOf("house" to "Maison", "wall" to "Mur", "shed" to "Abri", "tree" to "Arbre existant", "fence" to "Clôture")
    private val CAT_ORDER = listOf("tree", "fruit", "hedge", "shrub", "climber", "perennial", "grass", "bulb", "groundcover", "vegetable", "aquatic", "lawn")
    private val STAGE = mapOf("tree" to 1, "fruit" to 1, "shrub" to 2, "hedge" to 2, "climber" to 2, "perennial" to 3, "bulb" to 3, "aquatic" to 3, "vegetable" to 3, "groundcover" to 4, "grass" to 5, "lawn" to 5)
    private val STAGE_LABEL = mapOf(0 to "Gros œuvre (terrasse, allées, mare, clôtures, mobilier)", 1 to "Arbres et fruitiers", 2 to "Arbustes, haies et grimpantes", 3 to "Vivaces, bulbes, aquatiques et potager", 4 to "Couvre-sols", 5 to "Gazon et graminées")
    private val DEPTH = mapOf("tree" to "trou de 60 × 60 × 60 cm", "fruit" to "trou de 50 × 50 × 50 cm", "shrub" to "trou 2 fois plus large que la motte", "hedge" to "tranchée de 40 cm de large", "climber" to "trou de 40 cm, à 30 cm du support", "perennial" to "trou de la taille du pot, collet au sol", "groundcover" to "trou de la taille du godet", "grass" to "trou de la taille du pot", "bulb" to "profondeur = 2 à 3 fois la hauteur du bulbe", "aquatic" to "panier posé à la profondeur indiquée", "vegetable" to "selon la culture (semis 1 à 2 cm)", "lawn" to "semis en surface (1 cm), roulé")
    private val MULCH = mapOf("tree" to "Pailler sur 5 à 8 cm, sans toucher le tronc", "fruit" to "Pailler sur 5 à 8 cm, sans toucher le tronc", "shrub" to "Pailler sur 5 à 8 cm", "hedge" to "Pailler tout le long du rang", "climber" to "Pailler le pied", "perennial" to "Pailler léger (3 à 5 cm)", "groundcover" to "Pailler entre les plants jusqu’à la couverture", "grass" to "Pailler léger", "bulb" to "Paillage léger après plantation", "aquatic" to "Aucun paillage", "vegetable" to "Pailler entre les rangs", "lawn" to "Aucun paillage")
    private val RESUME = mapOf("tree" to "Arroser 30 L par semaine en été la 1re année", "fruit" to "Arroser 30 L par semaine en été la 1re année", "shrub" to "Arroser 15 à 20 L par semaine en été la 1re année", "hedge" to "Arroser 10 à 15 L par plant et par semaine la 1re année", "climber" to "Arroser 10 à 15 L par semaine la 1re année", "perennial" to "Arroser 5 à 10 L par semaine jusqu’à la reprise", "groundcover" to "Arroser 2 à 3 fois par semaine les 3 premières semaines", "grass" to "Arroser 5 L par semaine jusqu’à la reprise", "bulb" to "Un arrosage à la plantation, puis selon la pluie", "aquatic" to "Maintenir le niveau d’eau", "vegetable" to "Arroser régulièrement au pied", "lawn" to "Arroser chaque jour en fin de journée 3 semaines")
    private val STAKE = mapOf("tree" to "Tuteur + lien souple à retirer après 2 ou 3 ans", "fruit" to "Tuteur + lien souple à retirer après 2 ou 3 ans", "climber" to "Treillage, fils tendus ou pergola ; palisser les jeunes tiges", "hedge" to "Cordeau pour aligner ; tuteurs si le vent est fort", "shrub" to "Tuteur seulement si l’arbuste dépasse 2 m")
    private val SOIL_PREP = mapOf("clay" to "Sol argileux : ameublir à la fourche-bêche, ajouter du sable grossier et du compost pour drainer.", "limestone" to "Sol calcaire : ajouter du compost, éviter la terre de bruyère.", "sandy" to "Sol sableux : enrichir de compost et de fumier décomposé pour retenir l’eau.", "loam" to "Sol limoneux : ameublir sur 30 cm et ajouter du compost mûr.", "humus" to "Sol humifère : ameublir simplement, peu d’apports nécessaires.")
    private val KIND_LABEL = linkedMapOf("plant" to "Planter", "prune" to "Tailler / entretenir", "fertilize" to "Fertiliser", "water" to "Surveiller l’arrosage", "harvest" to "Récolter", "protect" to "Protéger du gel")

    fun fr(n: Double, d: Int = 1): String = if (n.isFinite()) "%.${d}f".format(java.util.Locale.ROOT, n).replace('.', ',') else "—"
    fun area(n: Double) = "${fr(n, if (n >= 100) 0 else 1)} m²"
    fun euro(n: Double) = Pricing.formatEuro(n, if (n >= 100) 0 else 2)
    private fun nom(p: Plant) = p.commonName.ifEmpty { p.id }
    private fun safeColor(c: String?, fb: String?): String? = if (c != null && Regex("^#([0-9a-fA-F]{6}|[0-9a-fA-F]{3})$").matches(c.trim())) c.trim() else fb
    private fun shapeAreaSafe(z: Zone) = try { shapeArea(z.shape) } catch (_: Exception) { 0.0 }

    class Species(val plant: Plant, var qty: Int, val zoneIds: MutableList<String>, var n: Int = 0)

    fun speciesNumbering(garden: Garden, lookup: PlantById = { Catalog.getPlant(it) }): List<Species> {
        val by = LinkedHashMap<String, Species>()
        for (z in garden.zones) for (pl in z.plantings) {
            val plant = lookup(pl.plantId) ?: continue
            val s = by.getOrPut(plant.id) { Species(plant, 0, mutableListOf()) }
            s.qty += max(1, pl.count ?: 1)
            if (z.id !in s.zoneIds) s.zoneIds.add(z.id)
        }
        val list = by.values.sortedWith(compareBy<Species> { CAT_ORDER.indexOf(it.plant.category) }.thenComparator { a, b -> Shopping.fr(nom(a.plant), nom(b.plant)) })
        list.forEachIndexed { i, s -> s.n = i + 1 }
        return list
    }

    class Element(val n: Int, val group: String, val key: String, val label: String, val dims: String, val height: String, val material: String, val price: Double?)

    fun buildElements(garden: Garden, lookup: PlantById = { Catalog.getPlant(it) }): List<Element> {
        val els = ArrayList<Element>()
        fun add(group: String, key: String, label: String, dims: String, height: String = "—", material: String = "", price: Double? = null) { els.add(Element(els.size + 1, group, key, label, dims, height, material, price)) }
        fun pathLen(p: List<Point>) = (0 until p.size - 1).sumOf { distance(p[it], p[it + 1]) }
        val g1 = "Bâti, murs et clôtures"; val g2 = "Portes et portails"; val g3 = "Plantes et clôtures existantes"; val g4 = "Mobilier, équipements et structures"
        for (o in garden.obstacles) {
            val pts = o.points; if (o.kind == "tree" || pts == null || pts.size < 2) continue
            val closed = o.kind == "house" || o.kind == "shed"
            val dims = if (closed && pts.size >= 3) { val b = bounds(pts); "${fr(b.width)} × ${fr(b.height)} m (${area(polygonArea(pts))})" } else "${fr(pathLen(pts))} m de long"
            add(g1, "obstacle:${o.id}", OBSTACLE_LABELS[o.kind] ?: "Obstacle", dims, formatHeight(obstacleHeight(o)))
        }
        for (s in boundarySides(garden)) {
            val kind = edgeKindOf(garden, s.i); if (kind == "open") continue
            val mat = materialOf(kind, garden.boundaryEdges.getOrNull(s.i)?.material)
            add(g1, "edge:${s.i}", "${getEdgeKind(kind)?.label ?: kind} du terrain, côté ${s.i + 1}", "${fr(distance(s.a, s.b))} m de long", formatHeight(edgeHeightOf(garden, s.i)), mat?.let { MATERIALS[it]?.label } ?: "")
        }
        for (op in garden.openings) {
            val k = getOpeningKind(op.kind); val g = openingGeometry(garden, op)
            if (k != null && g != null) add(g2, "opening:${op.id}", k.label, "${fr(g.width, 2)} m de large")
        }
        for (e in garden.existing) {
            if (getExistingKind(e.kind) == null) continue
            val linear = e.points != null && e.points.size >= 2
            val label = (if (e.kind == "fence" && (e.label.isNullOrEmpty() || e.label == "Clôture existante")) "Clôture ${getFenceMaterial(e.material).label.lowercase()}" else existingLabel(e, lookup)) + (if (!e.keep) " (à retirer)" else "")
            add(g3, "existing:${e.id}", label, if (linear) "${fr(pathLen(e.points!!))} m de long" else "Ø ${fr(e.width)} m", formatHeight(e.height), if (e.kind == "fence") getFenceMaterial(e.material).label else "")
        }
        for (it in garden.items) {
            val k = getItemKind(it.kind) ?: continue
            val r = itemRadius(it)
            add(g4, "item:${it.id}", it.label?.takeIf { l -> l.isNotEmpty() } ?: k.label, if (r != null) "Ø ${fr(r * 2, 2)} m" else "${fr(if (it.width != 0.0) it.width else k.w, 2)} × ${fr(if (it.depth != 0.0) it.depth else k.d, 2)} m", formatHeight(itemHeight(it)), "", k.priceEur)
        }
        return els
    }

    private fun sunText(g: Garden, z: Zone): String = try { zoneSunLevel(g, z).level?.let { SUN_LABELS[it]?.replace(Regex(" \\(.*\\)"), "") } ?: "—" } catch (_: Exception) { "—" }

    class Facts(val name: String, val region: String, val departement: String, val commune: String, val altitude: Double?, val tmin: Int?, val usda: String?, val northAngle: Double,
                val orientation: String, val area: Double, val perimeter: Double, val zones: Int, val species: Int, val plants: Int, val cost: Pricing.GardenCost, val maintenance: String, val ambiances: List<String>)

    fun gardenFacts(garden: Garden, lookup: PlantById = { Catalog.getPlant(it) }): Facts {
        val c = garden.context
        val clim = c.departement?.let { Climate.climateForDepartement(it) }
        val tmin = clim?.let { Climate.adjustTminForAltitude(it.tminC, c.altitude ?: 0.0).roundToInt() }
        val sp = speciesNumbering(garden, lookup)
        val b = garden.boundary
        return Facts(
            garden.name.ifEmpty { "Mon jardin" }, c.region ?: clim?.region ?: "", c.departement ?: "", c.commune ?: "", c.altitude, tmin, tmin?.let { Climate.hardinessZone(it.toDouble()) }, c.northAngle,
            ORIENTATIONS.firstOrNull { it.id == c.orientation }?.label ?: "", if (b.size >= 3) polygonArea(b) else 0.0, if (b.size >= 2) perimeter(b, garden.boundaryClosed && b.size >= 3) else 0.0,
            garden.zones.size, sp.size, sp.filter { it.plant.category != "lawn" }.sumOf { it.qty }, Pricing.gardenCost(garden, lookup),
            Maintenance.getMaintenanceLevel(c.maintenance)?.label ?: "", garden.zones.mapNotNull { it.ambiance }.distinct().mapNotNull { Ambiances.getAmbiance(it)?.label },
        )
    }

    private class ZInfo(val z: Zone, val n: Int, val type: ZoneType?, val label: String, val area: Double, val sun: String, val maint: String, val amb: String, val zh: Double)

    /** Génère la description du PDF. Lève `PdfCancelled` si `env.isCancelled()`. */
    fun build(garden: Garden, opt: PdfOptions = PdfOptions(), env: PdfEnv = PdfEnv()): PdfDocSpec {
        val lookup = env.plantLookup
        val facts = gardenFacts(garden, lookup)
        val zones = garden.zones
        val zoneNums = zones.mapIndexed { i, z -> z.id to i + 1 }.toMap()
        val zoneLabel = { z: Zone -> z.label.ifEmpty { getZoneType(z.type)?.label ?: "Zone" } }
        val zLabelById = zones.associate { it.id to zoneLabel(it) }
        val sp = speciesNumbering(garden, lookup)
        val spMap = sp.associate { it.plant.id to it.n }
        val elements = buildElements(garden, lookup)
        val elNums = elements.associate { it.key to it.n }
        val advice = Advice.buildAdvice(garden, lookup)
        val cal = Advice.calendar(garden, lookup)
        val cost = facts.cost
        val today = env.today
        val dateText = "${today.dayOfMonth} ${MONTHS[today.monthValue - 1].lowercase()} ${today.year}"
        val planSize = opt.planSize
        val baseName = Normalizer.normalize(facts.name, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").replace(Regex("[^\\w-]+"), "_").trim('_').ifEmpty { "jardin" }
        val doc = PdfDocSpec("Jardin « ${facts.name} » : plan et guide de plantation", "Jardin", "Plan du jardin, plantations, conseils et listes de courses", "jardin-$baseName-plan.pdf")
        val cover = doc.addPage(PdfSize.A4)
        class Toc(val title: String, val page: PdfPage, val level: Int)
        val toc = ArrayList<Toc>()
        fun section(title: String, page: PdfPage, level: Int = 0) { doc.addOutline(title, page, level); toc.add(Toc(title, page, level)) }
        val newFlow = { right: String -> Flow(doc, PdfSize.A4, facts.name, right).also { it.newPage() } }
        val stepsTotal = 3 + listOf(opt.level1, opt.level2, opt.level3).count { it } + (if (opt.layers) 1 else 0) + (if (opt.zonePages) zones.size else 0) + (if (opt.advice) 5 else 0) + (if (opt.shopping) 3 else 0)
        var step = 0
        fun prog(label: String) { if (env.isCancelled()) throw PdfCancelled(); env.onProgress(PdfProgress(label, ++step, stepsTotal)) }
        fun check() { if (env.isCancelled()) throw PdfCancelled() }

        // photos
        val photoIds = HashMap<String, String>(); val credits = ArrayList<Pair<Plant, String>>()
        if (opt.photos && env.photos != null) {
            prog("Photos des essences…")
            for (s in sp) {
                check()
                val ph = try { env.photos.photoFor(s.plant.id) } catch (_: Exception) { null } ?: continue
                val id = "photo:${s.plant.id}"
                doc.addImage(PdfImage(id, ph.bytes, "image/jpeg", ph.width, ph.height)); photoIds[s.plant.id] = id; credits.add(s.plant to ph.pageUrl)
            }
        }

        // plans
        val keyW = if (opt.format == "a3") 250.0 else 180.0
        val bx = 22.0; val by = 46.0; val bw = planSize.w - 44 - keyW - 12; val bh = planSize.h - by - 34; val keyX = planSize.w - 22 - keyW
        fun planOps(parts: Set<String>, ghost: Set<String>, nums: Boolean, transparent: Boolean, crop: String? = null, w: Double = bw, h: Double = bh): List<PdfOp> =
            env.plans.render(PlanRequest(garden, w, h, parts, ghost, if (nums) spMap else emptyMap(), if (nums) zoneNums else emptyMap(), elNums, crop, 1.2, opt.month, opt.simplified, transparent))
        fun planHeader(page: PdfPage, title: String, sub: String) {
            page.text(title, 22.0, 26.0, 15.0, PdfFont.BOLD, PdfColors.DARK); page.text(sub, 22.0, 39.0, 8.5, color = PdfColors.MUTED)
            page.text(facts.name, planSize.w - 22, 26.0, 8.0, color = PdfColors.MUTED, align = PdfAlign.RIGHT); page.line(22.0, 43.0, planSize.w - 22, 43.0, PdfColors.ACCENT, 1.0)
        }
        fun keyColumn(page: PdfPage, title: String, rows: (PdfPage, Double, Double, Double, Double) -> Unit) {
            page.rect(keyX, by, keyW, bh, fill = "#fafcf8", stroke = PdfColors.LINE, lineWidth = 0.6, radius = 4.0)
            page.text(title, keyX + 8, by + 14, 9.5, PdfFont.BOLD, PdfColors.DARK)
            rows(page, keyX + 8, by + 28, keyW - 16, by + bh - 8)
        }
        fun planNote(page: PdfPage, text: String) {
            val lines = PdfText.wrap(text, keyW - 16, 7.5, PdfFont.ITALIC); var y = by + bh - 6 - lines.size * 9.5
            for (ln in lines) { page.text(ln, keyX + 8, y + 7, 7.5, PdfFont.ITALIC, PdfColors.MUTED); y += 9.5 }
        }
        val levelPages = HashMap<Int, PdfPage>()
        fun speciesKey(page: PdfPage, x: Double, y: Double, w: Double, yMax: Double) {
            var yy = y
            for (s in sp) {
                if (yy + 14 > yMax - 30) { page.text("… suite dans le tableau", x, yy + 8, 7.5, PdfFont.ITALIC, PdfColors.MUTED); break }
                page.badge(s.n.toString(), x + 8, yy + 5, "sp")
                page.swatch(x + 28, yy + 5, 4.5, safeColor(s.plant.foliageColor, "#6aa04a"), safeColor(s.plant.flowerColor, null))
                page.text(PdfText.wrap("${nom(s.plant)} ×${s.qty}", w - 40, 7.5).firstOrNull() ?: "", x + 37, yy + 8, 7.5)
                yy += 14
            }
            if (sp.isEmpty()) page.text("Aucune essence choisie.", x, yy + 8, 8.0, PdfFont.ITALIC, PdfColors.MUTED)
        }
        fun levelPlan(level: Int, title: String, sub: String, parts: Set<String>, ghost: Set<String>, nums: Boolean, keyTitle: String, keyRows: (PdfPage, Double, Double, Double, Double) -> Unit, note: String): PdfPage {
            prog("Plan niveau $level/3…")
            val page = doc.addPage(planSize); planHeader(page, title, sub)
            page.inLayer(PlanLayers.TERRAIN) {}
            page.addAll(planOps(parts, ghost, nums, false), bx, by)
            page.rect(bx, by, bw, bh, stroke = PdfColors.LINE, lineWidth = 0.6)
            keyColumn(page, keyTitle, keyRows); planNote(page, note)
            levelPages[level] = page; section(title, page)
            return page
        }
        val allNoDims = PlanPart.ALL - PlanPart.DIMS

        if (opt.level1) {
            levelPlan(1, "Niveau 1 : terrain et mobilier", "Ce qui est déjà là et ce que vous aménagez : contour coté, bâti, murs, portes, plantes existantes, mobilier.",
                setOf(PlanPart.TERRAIN, PlanPart.EXISTING, PlanPart.ITEMS, PlanPart.DIMS, PlanPart.NUMBERS), emptySet(), false, "Repères numérotés", { page, x, y, w, yMax ->
                    var yy = y; var shown = 0
                    for (e in elements) { if (yy + 13 > yMax - 30) break; page.badge(e.n.toString(), x + 8, yy + 5, "el"); page.text(PdfText.wrap(e.label, w - 24, 7.5).firstOrNull() ?: "", x + 22, yy + 8, 7.5); yy += 13; shown++ }
                    if (shown < elements.size) page.text("… et ${elements.size - shown} autre(s) : voir le tableau", x, yy + 8, 7.5, PdfFont.ITALIC, PdfColors.MUTED)
                    if (elements.isEmpty()) page.text("Aucun élément placé.", x, yy + 8, 8.0, PdfFont.ITALIC, PdfColors.MUTED)
                }, "Cotes en mètres. Le nord est indiqué en haut à droite du plan, l’échelle en bas à gauche.")
            val f = newFlow("Niveau 1 : terrain et mobilier")
            f.h1("Niveau 1 : terrain et mobilier")
            f.p("Terrain de ${area(facts.area)}, ${fr(facts.perimeter)} m de périmètre. Les numéros noirs du plan renvoient à ce tableau (dimensions, hauteur, matériau, prix indicatif du mobilier).", gap = 6.0)
            if (elements.isEmpty()) f.note("Aucun bâti, mur, clôture, porte, plante existante ni mobilier n’a été renseigné pour ce jardin.")
            else {
                val rows = ArrayList<Row>(); var grp: String? = null
                for (e in elements) {
                    if (e.group != grp) { rows.add(Row.Group(e.group)); grp = e.group }
                    rows.add(row(Cell.Badge(e.n.toString(), "el"), e.label, e.dims, e.height, e.material.ifEmpty { "—" }, tr(e.price?.let { Pricing.formatPrice(it) } ?: "—")))
                }
                val total = elements.sumOf { it.price ?: 0.0 }
                if (total > 0) rows.add(totalRow("", "Total mobilier et structures", "", "", "", tr(euro(total))))
                f.table(listOf(Col("N°", 30.0, PdfAlign.CENTER), Col("Élément"), Col("Dimensions", 104.0), Col("Hauteur", 48.0), Col("Matériau", 58.0), Col("Prix indicatif", 58.0, PdfAlign.RIGHT)), rows)
            }
            check()
        }

        val zInfos = zones.mapIndexed { i, z ->
            ZInfo(z, i + 1, getZoneType(z.type), zoneLabel(z), shapeAreaSafe(z), sunText(garden, z), Maintenance.getMaintenanceLevel(Maintenance.levelForZone(garden, z))?.label ?: "—",
                Ambiances.getAmbiance(z.ambiance)?.label ?: "—", zoneHeight(z))
        }
        if (opt.level2) {
            levelPlan(2, "Niveau 2 : zones", "Niveau 1 adouci + zones colorées avec leur nom et leur surface.", setOf(PlanPart.ZONES, PlanPart.ZONE_NAMES, PlanPart.NUMBERS),
                setOf(PlanPart.TERRAIN, PlanPart.EXISTING, PlanPart.ITEMS), true, "Zones", { page, x, y, w, yMax ->
                    var yy = y
                    for (r in zInfos) {
                        if (yy + 22 > yMax - 30) { page.text("… suite dans le tableau", x, yy + 8, 7.5, PdfFont.ITALIC, PdfColors.MUTED); break }
                        page.rect(x, yy, 10.0, 10.0, fill = r.type?.color ?: "#999999", stroke = "#333333", lineWidth = 0.5)
                        page.text("Z${r.n}", x + 15, yy + 8, 7.5, PdfFont.BOLD)
                        page.text(PdfText.wrap(r.label, w - 40, 7.5).firstOrNull() ?: "", x + 32, yy + 8, 7.5)
                        page.text(area(r.area) + (if (r.amb != "—") " · ${r.amb}" else ""), x + 32, yy + 17, 6.5, color = PdfColors.MUTED)
                        yy += 22
                    }
                }, "Le mobilier et les éléments existants du niveau 1 restent visibles, adoucis.")
            val f = newFlow("Niveau 2 : zones")
            f.h1("Niveau 2 : zones")
            f.p("Chaque zone du plan est repérée par « Z » et son numéro. Ensoleillement, entretien et ambiance guident le choix des essences.", gap = 6.0)
            if (zones.isEmpty()) f.note("Aucune zone n’a été dessinée pour ce jardin.")
            else {
                val rows = ArrayList<Row>()
                zInfos.forEachIndexed { i, r ->
                    val extra = if (r.zh > 0) (if (r.z.type == "terrace") "surélévation ${formatHeight(r.zh)}" else "paroi ${formatHeight(r.zh)}") else "—"
                    rows.add(row(Cell.Badge("Z${r.n}"), Cell.Name(r.label), r.type?.label ?: r.z.type, tr(area(r.area)), r.sun, r.maint, r.amb, extra, tr(euro(cost.byZone.getOrNull(i)?.total ?: 0.0))))
                }
                rows.add(totalRow("", "Total", "", tr(area(zInfos.sumOf { it.area })), "", "", "", "", tr(euro(cost.total))))
                f.table(listOf(Col("N°", 28.0, PdfAlign.CENTER), Col("Zone"), Col("Type", 60.0), Col("Surface", 40.0, PdfAlign.RIGHT), Col("Soleil", 44.0), Col("Entretien", 46.0), Col("Ambiance", 48.0), Col("Paroi", 44.0), Col("Budget", 44.0, PdfAlign.RIGHT)), rows, size = 7.5)
            }
            check()
        }
        if (opt.level3) {
            levelPlan(3, "Niveau 3 : plantations", "Niveaux 1 et 2 adoucis + plantes (couleurs et ports réels, à l’âge adulte), numérotées par essence.", setOf(PlanPart.PLANTS, PlanPart.NUMBERS),
                setOf(PlanPart.EXISTING, PlanPart.ITEMS, PlanPart.ZONES), true, "Essences", ::speciesKey,
                opt.month?.let { "Floraison représentée : ${MONTHS[it - 1].lowercase()}." } ?: "Floraison représentée : pleine floraison (toutes les couleurs).")
            val f = newFlow("Niveau 3 : plantations")
            f.h1("Niveau 3 : plantations")
            f.p("Légende des essences du plan : le numéro blanc d’une pastille est celui de l’essence dans les tableaux de zone, de conseils et de courses.", gap = 6.0)
            if (sp.isEmpty()) f.note("Aucune essence n’a encore été choisie : ajoutez des plantes aux zones pour obtenir cette légende.")
            else f.table(listOf(Col("N°", 28.0, PdfAlign.CENTER), Col("Essence"), Col("Fleurs", 84.0), Col("Feuillage", 70.0), Col("Qté", 30.0, PdfAlign.RIGHT), Col("Zones", 62.0)),
                sp.map { s -> row(Cell.Badge(s.n.toString()), Cell.Name(nom(s.plant), s.plant.latinName), Cell.Chip(safeColor(s.plant.flowerColor, "#f3f3f0")!!, if (s.plant.flowerColor != null) Shopping.monthsText(s.plant.bloom).ifEmpty { "fleurs" } else "—"),
                    Cell.Chip(safeColor(s.plant.foliageColor, "#6aa04a")!!, s.plant.foliage.ifEmpty { "—" }), tr(s.qty.toString()), s.zoneIds.joinToString(", ") { "Z${zoneNums[it]}" }) }, size = 8.0)
            check()
        }
        var layersPage: PdfPage? = null
        if (opt.layers) {
            prog("Plan complet à calques…")
            val page = doc.addPage(planSize)
            planHeader(page, "Plan complet à calques", "Calques nommés : Terrain et existant, Mobilier, Zones, Plantations, Cotes, Légende.")
            page.rect(bx, by, bw, bh, fill = "#ffffff", stroke = PdfColors.LINE, lineWidth = 0.6)
            doc.layers.addAll(PlanLayers.ALL)
            page.addAll(planOps(PlanPart.ALL, emptySet(), true, true), bx, by)   // les primitives portent leur calque
            page.inLayer(PlanLayers.LEGEND) { keyColumn(page, "Légende des essences", ::speciesKey) }
            planNote(page, "Beaucoup de lecteurs mobiles ignorent les calques : utilisez alors les pages « niveaux » cumulatives.")
            layersPage = page; section("Plan complet à calques", page)
            check()
        }

        // fiches par zone
        val zoneFirst = HashMap<String, PdfPage>()
        if (opt.zonePages) {
            if (zones.isEmpty()) { val f = newFlow("Fiches par zone"); section("Fiches par zone", f.page); f.h1("Fiches par zone"); f.note("Aucune zone dessinée : pas de fiche à afficher.") }
            zInfos.forEachIndexed { zi, info ->
                val z = info.z
                prog("Fiche de zone ${zi + 1}/${zones.size}…")
                val f = newFlow("Zone Z${info.n}")
                zoneFirst[z.id] = f.page
                if (zi == 0) section("Fiches par zone", f.page)
                section("Z${info.n} · ${info.label}", f.page, 1)
                f.page.badge("Z${info.n}", f.x0 + 14, f.y + 9, "sp")
                f.page.text(info.label, f.x0 + 34, f.y + 14, 16.0, PdfFont.BOLD, PdfColors.DARK); f.y += 28
                val bits = listOfNotNull(info.type?.label, area(info.area), "soleil : ${info.sun}", "entretien : ${info.maint}", if (info.amb != "—") "ambiance : ${info.amb}" else null,
                    if (info.zh > 0) (if (z.type == "terrace") "surélévation ${formatHeight(info.zh)}" else "paroi ${formatHeight(info.zh)}") else null)
                f.p(bits.joinToString(" · "), 8.5, color = PdfColors.MUTED, gap = 6.0)
                val ph = 292.0
                f.ensure(ph + 6)
                f.page.addAll(planOps(setOf(PlanPart.ZONES, PlanPart.ZONE_NAMES, PlanPart.PLANTS, PlanPart.NUMBERS, PlanPart.TERRAIN), setOf(PlanPart.EXISTING, PlanPart.ITEMS), true, false, z.id, f.width, ph), f.x0, f.y)
                f.page.rect(f.x0, f.y, f.width, ph, stroke = PdfColors.LINE, lineWidth = 0.6); f.y += ph + 8
                val zc = cost.byZone.getOrNull(zi)
                val groups = LinkedHashMap<String, Triple<Plant, Planting, Int>>()
                for (pl in z.plantings) { val plant = lookup(pl.plantId) ?: continue; val old = groups[plant.id]; groups[plant.id] = Triple(plant, old?.second ?: pl, (old?.third ?: 0) + max(1, pl.count ?: 1)) }
                if (groups.isEmpty()) f.note("Aucune plantation dans cette zone (${info.type?.label?.lowercase() ?: "zone"}).")
                else {
                    val rows = ArrayList<Row>()
                    for ((plant, pl, qty) in groups.values.sortedBy { spMap[it.first.id] ?: 0 }) {
                        val hgt = plantingHeight(plant, pl); val custom = (pl.height ?: 0.0) > 0
                        val lines = zc?.lines?.filter { it.plantId == plant.id }.orEmpty(); val unit = lines.firstOrNull()
                        val lt = if (lines.isNotEmpty()) lines.sumOf { it.total } else null
                        rows.add(row(Cell.Badge((spMap[plant.id] ?: 0).toString()), Cell.Thumb(photoIds[plant.id], safeColor(plant.foliageColor, "#6aa04a"), safeColor(plant.flowerColor, null)), Cell.Name(nom(plant), plant.latinName),
                            tr(if (unit?.unit == "m2") area(unit.qty) else qty.toString()), tr(formatHeight(hgt) + if (custom) "*" else ""), Cell.Cal(plant.bloom, safeColor(plant.flowerColor, "#aaaaaa")!!, opt.month),
                            tr(unit?.unitPrice?.let { Pricing.formatPrice(it) } ?: "—"), tr(lt?.let { euro(it) } ?: "—")))
                    }
                    rows.add(totalRow("", "", "Total de la zone Z${info.n}", "", "", "", "", tr(euro(zc?.total ?: 0.0))))
                    f.table(listOf(Col("N°", 26.0, PdfAlign.CENTER), Col("", 28.0, PdfAlign.CENTER), Col("Essence"), Col("Qté", 42.0, PdfAlign.RIGHT), Col("Hauteur", 38.0, PdfAlign.RIGHT), Col("Floraison", 92.0, sub = listOf("J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D")), Col("Prix unit.", 40.0, PdfAlign.RIGHT), Col("Total", 42.0, PdfAlign.RIGHT)), rows, size = 7.5)
                    if (groups.values.any { (it.second.height ?: 0.0) > 0 }) f.p("* hauteur adulte personnalisée pour ce jardin.", 7.5, color = PdfColors.MUTED)
                }
                if (z.notes.isNotBlank()) { f.h3("Notes"); f.p(z.notes, 8.5) }
                val az = advice.zones.getOrNull(zi)
                if (az != null && az.tips.isNotEmpty()) { f.h3("Conseils pour cette zone"); f.bullets(az.tips, 8.5) }
                check()
            }
        }

        // conseils
        class PF(val z: Zone, val zi: Int, val plant: Plant, var qty: Int)
        val plantsFlat = ArrayList<PF>()
        zones.forEachIndexed { zi, z -> val seen = LinkedHashMap<String, PF>(); for (pl in z.plantings) { val plant = lookup(pl.plantId) ?: continue; val e = seen[plant.id]; if (e != null) e.qty += max(1, pl.count ?: 1) else seen[plant.id] = PF(z, zi, plant, max(1, pl.count ?: 1)) }; plantsFlat.addAll(seen.values) }
        fun monthsFor(zoneId: String, plantId: String, kind: String) = cal.filter { c -> c.tasks.any { it.zoneId == zoneId && it.plantId == plantId && it.kind == kind } }.map { it.month }
        val soilText = SOIL_PREP[garden.context.soil] ?: "Ameublir le sol sur 30 cm et enrichir de compost mûr."
        if (opt.advice) {
            prog("Conseils de plantation…")
            var f = newFlow("Conseils de plantation")
            section("Conseils de plantation", f.page); f.h1("Conseils de plantation")
            f.note("Conseils généraux, à adapter à votre terrain, à votre région et à la météo. Les périodes sont des ordres de grandeur.")
            f.h2("Ordre du chantier")
            class St(val text: String, val detail: String)
            val stages = sortedMapOf<Int, MutableList<St>>()
            val stage0 = ArrayList<String>()
            for (r in zInfos) if (r.z.type in listOf("terrace", "path", "pond", "pool")) stage0.add("Z${r.n} ${r.label} (${r.type?.label})")
            for (e in elements) if (e.group == "Mobilier, équipements et structures" || Regex("Clôture|Mur").containsMatchIn(e.label)) stage0.add(e.label)
            if (stage0.isNotEmpty()) stages[0] = stage0.map { St(it, "") }.toMutableList()
            for (r in plantsFlat) {
                val st = STAGE[r.plant.category] ?: 2
                val `when` = Shopping.monthsText(monthsFor(r.z.id, r.plant.id, "plant"))
                stages.getOrPut(st) { mutableListOf() }.add(St((if (r.plant.category == "lawn") "Semer ${area(shapeAreaSafe(r.z))} de" else "Planter ${r.qty} ×") + " ${nom(r.plant)}", "Z${zoneNums[r.z.id]} ${zLabelById[r.z.id]}" + if (`when`.isNotEmpty()) " · $`when`" else ""))
            }
            if (stages.isEmpty()) f.p("Aucune étape à planifier pour le moment : ajoutez des zones et des essences.", color = PdfColors.MUTED)
            var k = 1
            for ((st, items) in stages) { f.h3("${k++}. ${STAGE_LABEL[st]}"); items.forEach { f.check(it.text, indent = 8.0, detail = it.detail) }; f.spacer(3.0) }
            f.h2("Fiches de plantation, zone par zone")
            f.p("$soilText Paillage : ${advice.general.mulch}", 8.5, gap = 6.0)
            for (zi in zones.indices) {
                val rows = plantsFlat.filter { it.zi == zi }; if (rows.isEmpty()) continue
                f.h3("Z${zi + 1} · ${zLabelById[zones[zi].id]}")
                for (r in rows) {
                    val c = advice.zones[zi].plants.firstOrNull { it.plant.id == r.plant.id }
                    val sp2 = if (r.plant.spacing > 0) (if (r.plant.spacing < 1) "${(r.plant.spacing * 100).roundToInt()} cm" else "${fr(r.plant.spacing)} m") else null
                    val lines = listOfNotNull(
                        "Quand : ${Shopping.monthsText(monthsFor(r.z.id, r.plant.id, "plant")).ifEmpty { "selon la saison" }}${sp2?.let { " · Écartement : $it" } ?: ""} · Profondeur : ${DEPTH[r.plant.category] ?: DEPTH.getValue("shrub")}",
                        c?.planting?.takeIf { it.isNotEmpty() }?.let { "Plantation : $it" }, "Reprise : ${RESUME[r.plant.category] ?: RESUME.getValue("shrub")}", "Paillage : ${MULCH[r.plant.category] ?: MULCH.getValue("shrub")}", STAKE[r.plant.category]?.let { "Tuteurage : $it" })
                    val h = 13 + lines.sumOf { PdfText.wrap(it, f.width - 24, 8.0).size * 10.6 } + 5
                    f.ensure(h)
                    f.page.checkbox(f.x0, f.y + 1); f.page.badge((spMap[r.plant.id] ?: 0).toString(), f.x0 + 24, f.y + 5.5)
                    val head = nom(r.plant) + if (r.plant.category == "lawn") "" else " ×${r.qty}"
                    f.page.text(head, f.x0 + 38, f.y + 9, 9.0, PdfFont.BOLD)
                    f.page.text(r.plant.latinName, f.x0 + 42 + PdfText.width(head, 9.0, PdfFont.BOLD), f.y + 9, 8.0, PdfFont.ITALIC, PdfColors.MUTED)
                    f.y += 13
                    lines.forEach { f.p(it, 8.0, indent = 14.0, gap = 0.0) }
                    f.y += 5
                }
            }
            check()

            prog("Calendrier annuel…")
            f = newFlow("Calendrier annuel"); section("Calendrier annuel des tâches", f.page); f.h1("Calendrier annuel des tâches")
            f.p("Nombre de tâches par type et par mois : plus la case est foncée, plus il y a à faire.", 8.5, color = PdfColors.MUTED)
            run {
                val lw = 92.0; val cw = (f.width - lw) / 12; val rh = 17.0; f.ensure(rh * 7 + 10)
                val pg = f.page; val y0 = f.y
                MONTHS_SHORT.forEachIndexed { i, m -> pg.text(m, f.x0 + lw + i * cw + cw / 2, y0 + 10, 7.0, PdfFont.BOLD, PdfColors.DARK, PdfAlign.CENTER) }
                KIND_LABEL.keys.forEachIndexed { r, kd ->
                    val y = y0 + 14 + r * rh
                    pg.text(KIND_LABEL.getValue(kd), f.x0, y + 11, 8.0)
                    for (m in 1..12) {
                        val n = cal[m - 1].tasks.filter { it.kind == kd }.map { it.plantId ?: it.zoneId }.toSet().size
                        val shade = when { n == 0 -> "#f3f3f0"; n <= 2 -> "#cfe3c8"; n <= 5 -> "#8fbf86"; else -> "#4d8f4f" }
                        pg.rect(f.x0 + lw + (m - 1) * cw + 0.8, y, cw - 1.6, rh - 2, fill = shade, stroke = "#b9c3b4", lineWidth = 0.4)
                        if (n > 0) pg.text(n.toString(), f.x0 + lw + (m - 1) * cw + cw / 2, y + 10.5, 7.5, PdfFont.BOLD, if (n > 5) "#ffffff" else "#111111", PdfAlign.CENTER)
                    }
                }
                f.y = y0 + 14 + 6 * rh + 8
            }
            for (m in 1..12) {
                val tasks = cal[m - 1].tasks
                f.h3(MONTHS[m - 1])
                if (tasks.isEmpty()) { f.p("Rien de particulier.", 8.5, color = PdfColors.MUTED, gap = 2.0); continue }
                for ((kd, lab) in KIND_LABEL) {
                    val names = tasks.filter { it.kind == kd }.map { t -> t.plantId?.let(lookup)?.let(::nom) ?: t.text.replace(Regex("^[^:]+: "), "").substringBefore(" (") }.distinct()
                    if (names.isNotEmpty()) f.p("$lab : ${names.joinToString(", ")}", 8.5, indent = 4.0, gap = 1.0)
                }
                f.spacer(3.0)
            }
            check()

            prog("Entretien…")
            f = newFlow("Entretien"); section("Entretien : taille et engrais", f.page); f.h1("Entretien : taille et engrais")
            val seen = HashSet<String>(); val care = ArrayList<Row>()
            for (r in plantsFlat) {
                if (!seen.add(r.plant.id)) continue
                val c = advice.zones[r.zi].plants.firstOrNull { it.plant.id == r.plant.id }
                care.add(row(Cell.Badge((spMap[r.plant.id] ?: 0).toString()), Cell.Name(nom(r.plant), r.plant.latinName), Shopping.monthsText(monthsFor(r.z.id, r.plant.id, "prune")).ifEmpty { "—" }, Shopping.monthsText(monthsFor(r.z.id, r.plant.id, "fertilize")).ifEmpty { "—" }, "${c?.pruning ?: ""} ${c?.fertilizer ?: ""}".trim()))
            }
            if (care.isNotEmpty()) f.table(listOf(Col("N°", 26.0, PdfAlign.CENTER), Col("Essence", 110.0), Col("Taille", 54.0), Col("Engrais", 44.0), Col("Conseils")), care, size = 7.5) else f.note("Aucune essence : pas de conseil d’entretien.")
            val ex = advice.existing
            if (ex.entries.isNotEmpty() || ex.toRemove.isNotEmpty()) {
                f.h2("Plantes existantes")
                for (e in ex.entries) { f.h3(e.label + (e.plant?.let { " (${it.latinName})" } ?: "")); f.p("${e.pruning} ${e.notes}".trim(), 8.5, gap = 1.0); f.p("Taille : ${Shopping.monthsText(e.pruneMonths).ifEmpty { "—" }} · Engrais : ${Shopping.monthsText(e.fertMonths).ifEmpty { "—" }}", 8.0, color = PdfColors.MUTED) }
                if (ex.toRemove.isNotEmpty()) { f.h3("À retirer ou remplacer"); ex.toRemove.forEach { f.check("${it.label} : ${it.tip}", 8.5) } }
            }
            check()

            prog("Arrosage…")
            f = newFlow("Arrosage"); section("Arrosage", f.page); f.h1("Arrosage")
            f.note("Ordres de grandeur : adaptez à votre sol, à la météo et à l’âge des plantations (arrosage de reprise la première année).")
            val hz = Watering.hydrozones(garden, lookup); val sched = Watering.monthlySchedule(garden, lookup, today.year)
            if (hz.isEmpty()) f.p("Aucune zone arrosable pour le moment : ajoutez des essences ou une pelouse.", color = PdfColors.MUTED)
            else {
                f.h2("Hydrozones")
                f.table(listOf(Col("Besoin en eau", 80.0), Col("Surface", 56.0, PdfAlign.RIGHT), Col("Zones")), hz.map { h -> row(Cell.T(WATER_LABELS[h.level] ?: h.level, bold = true), tr(area(h.areaM2)), h.zoneIds.joinToString(", ") { "Z${zoneNums[it]} ${zLabelById[it]}" }) })
                if (hz.size > 1) f.p("Les zones de besoins différents s’arrosent à part : ne les regroupez pas sur le même circuit.", 8.5)
                val colsM = listOf(Col("Zone")) + MONTHS_SHORT.map { Col(it.replace(".", ""), 30.0, PdfAlign.RIGHT) }
                f.h2("Litres par semaine, mois par mois")
                f.table(colsM, sched[0].zones.mapIndexed { zi, zz -> row(Cell.T("Z${zoneNums[zz.zoneId]} ${zz.label}"), *sched.map { s -> tr(s.zones[zi].litersPerWeek.takeIf { it > 0 }?.toString() ?: "—") }.toTypedArray()) }, size = 7.0)
                f.h2("Fréquence d’arrosage, mois par mois")
                f.table(colsM, sched[0].zones.mapIndexed { zi, zz -> row(Cell.T("Z${zoneNums[zz.zoneId]} ${zz.label}"), *sched.map { s -> tr(s.zones[zi].intervalDays.takeIf { it > 0 }?.let { "$it j" } ?: "—") }.toTypedArray()) }, size = 7.0)
                f.p("« 3 j » = un arrosage tous les 3 jours ; « — » = la pluie suffit en général.", 8.0, color = PdfColors.MUTED)
                f.h2("Matériel suggéré")
                val mat = ArrayList<String>()
                if (hz.any { it.level == "high" }) mat.add("Zones à fort besoin (potager, massifs) : tuyau poreux ou goutte-à-goutte avec programmateur.")
                if (zones.any { it.type == "lawn" }) mat.add("Pelouse : arroseur oscillant ou turbine rétractable, tôt le matin.")
                if (hz.any { it.level == "low" }) mat.add("Zones à faible besoin : arrosoir ou tuyau, seulement la première année puis en cas de sécheresse.")
                mat.add(advice.general.rainwater); mat.add("Un programmateur et un tuyau avec lance douchette suffisent pour la plupart des jardins.")
                f.bullets(mat, 8.5)
            }
            check()

            prog("Protection hivernale…")
            f.h2("Protection hivernale")
            if (facts.tmin == null) f.p("Renseignez le département du jardin pour obtenir les protections selon votre zone de rusticité.", color = PdfColors.MUTED)
            else {
                f.p("Zone de rusticité ${facts.usda} (minimum de référence ≈ ${facts.tmin} °C${if ((garden.context.altitude ?: 0.0) != 0.0) ", altitude corrigée" else ""}).", 8.5)
                val prot = Advice.frostProtection(garden, facts.tmin.toDouble(), lookup)
                if (prot.isNotEmpty()) prot.forEach { f.check(it.text, 8.5) } else f.p("Aucune essence du jardin ne demande de protection particulière dans votre zone.", 8.5)
            }
            check()
        }

        // listes de courses
        val sup = Shopping.suppliesList(garden, lookup); val itb = Shopping.itemsToBuy(garden)
        if (opt.shopping) {
            val sl = Shopping.shoppingList(garden, lookup); val periods = Shopping.shoppingByPeriod(garden, lookup)
            fun zn(l: Shopping.Line) = l.zoneIds.joinToString(", ") { "Z${zoneNums[it]}" }
            fun qtyText(l: Shopping.Line) = when (l.unit) { "m2" -> area(l.qty); "bulb" -> "${l.qty.roundToInt()} bulbes"; else -> l.qty.roundToInt().toString() }
            fun puText(l: Shopping.Line) = l.unitPrice?.let { Pricing.formatPrice(it) + if (l.unit == "m2") "/m²" else "" } ?: "—"
            fun totText(l: Shopping.Line) = if (l.unitPrice == null) "—" else euro(l.total)
            val empty = "Aucune plante à acheter : ajoutez des essences aux zones pour obtenir cette liste."
            prog("Listes de courses…")
            var f = newFlow("Listes de courses"); section("Listes de courses", f.page); f.h1("Listes de courses")
            f.p("Plantes ≈ ${euro(sl.total)} · fournitures ≈ ${euro(sup.total)} · mobilier et structures ≈ ${euro(itb.total)} · total estimé ≈ ${euro(sl.total + sup.total + itb.total)}" + (if (sl.unknownCount > 0) " (${sl.unknownCount} essence(s) sans prix)" else "") + ".", 9.0, PdfFont.BOLD, gap = 4.0)
            f.note(Shopping.SHOPPING_NOTE)
            f.h2("1. Liste globale (par catégorie et format d’achat)")
            if (sl.groups.isEmpty()) f.p(empty, color = PdfColors.MUTED) else {
                val rows = ArrayList<Row>()
                for (g in sl.groups) {
                    rows.add(Row.Group(g.label))
                    for (l in g.lines) rows.add(row(Cell.Check, Cell.Name(nom(l.plant), l.plant.latinName), l.format, tr(qtyText(l)), tr(puText(l)), tr(totText(l)), zn(l)))
                    rows.add(totalRow("", "Sous-total : ${g.label}", "", "", "", tr(euro(g.subtotal)), ""))
                }
                rows.add(totalRow("", "TOTAL GÉNÉRAL DES PLANTES", "", "", "", tr(euro(sl.total)), ""))
                f.table(listOf(Col("", 16.0, PdfAlign.CENTER), Col("Essence"), Col("Format", 82.0), Col("Qté", 40.0, PdfAlign.RIGHT), Col("Prix unit.", 44.0, PdfAlign.RIGHT), Col("Total", 44.0, PdfAlign.RIGHT), Col("Zones", 50.0)), rows, size = 7.5, minRowH = 17.0)
            }
            prog("Listes par zone…")
            f.h2("2. Une liste par zone")
            if (sl.byZone.isEmpty()) f.p(empty, color = PdfColors.MUTED)
            for (zl in sl.byZone) {
                f.h3("Z${zl.n} · ${zl.label}")
                val rows = zl.lines.map { l -> row(Cell.Check, Cell.Name(nom(l.plant), l.plant.latinName), l.format, tr(qtyText(l)), tr(puText(l)), tr(totText(l))) }.toMutableList<Row>()
                rows.add(totalRow("", "Total zone Z${zl.n}", "", "", "", tr(euro(zl.total))))
                f.table(listOf(Col("", 16.0, PdfAlign.CENTER), Col("Essence"), Col("Format", 96.0), Col("Qté", 46.0, PdfAlign.RIGHT), Col("Prix unit.", 48.0, PdfAlign.RIGHT), Col("Total", 48.0, PdfAlign.RIGHT)), rows, size = 7.5, minRowH = 17.0)
            }
            f.h2("3. Étaler les achats selon la période de plantation")
            if (periods.isEmpty()) f.p(empty, color = PdfColors.MUTED)
            for (p in periods) {
                f.h3(p.label)
                val rows = p.lines.map { pl -> val l = pl.line; row(Cell.Check, Cell.Name(nom(l.plant), l.plant.latinName), l.format, tr(qtyText(l)), pl.best.ifEmpty { "—" }, tr(totText(l)), zn(l)) }.toMutableList<Row>()
                rows.add(totalRow("", "Sous-total de la période", "", "", "", tr(euro(p.subtotal)), ""))
                f.table(listOf(Col("", 16.0, PdfAlign.CENTER), Col("Essence"), Col("Format", 84.0), Col("Qté", 40.0, PdfAlign.RIGHT), Col("Meilleure date", 66.0), Col("Total", 44.0, PdfAlign.RIGHT), Col("Zones", 44.0)), rows, size = 7.5, minRowH = 17.0)
            }
            check()
            prog("Fournitures…")
            f.h2("4. Fournitures estimées")
            if (sup.lines.isEmpty()) f.p("Aucune plantation : pas de fourniture de plantation à prévoir.", color = PdfColors.MUTED) else {
                val rows = sup.lines.map { l ->
                    val qty = if (l.qty >= 100) l.qty.roundToInt().toString() else l.qty.toString().replace('.', ',').removeSuffix(",0")
                    row(Cell.Check, Cell.Name(l.label, l.basis), tr("$qty ${l.unit}"), if (l.pack != null) "${l.packs} × ${l.pack.toString().removeSuffix(".0")} ${if (l.unit == "L" || l.unit == "kg") l.unit else ""}".trim() else if (l.packs > 0) "${l.packs} lot" else "—", tr(l.unitPrice?.let { Pricing.formatPrice(it) } ?: "—"), tr(if (l.unitPrice == null) "—" else euro(l.total)))
                }.toMutableList<Row>()
                rows.add(totalRow("", "Total des fournitures", "", "", "", tr(euro(sup.total))))
                f.table(listOf(Col("", 16.0, PdfAlign.CENTER), Col("Fourniture (calcul)"), Col("Besoin", 58.0, PdfAlign.RIGHT), Col("À acheter", 62.0), Col("Prix unit.", 44.0, PdfAlign.RIGHT), Col("Total", 44.0, PdfAlign.RIGHT)), rows, size = 7.5, minRowH = 17.0)
            }
            prog("Aménagements…")
            f = newFlow("Aménagements"); section("Aménagements à acheter ou à faire", f.page); f.h1("Aménagements à acheter ou à faire")
            f.p("Mobilier, équipements et structures du plan (niveau 1), avec le prix moyen du catalogue d’éléments.", 8.5, gap = 6.0)
            if (itb.lines.isEmpty()) f.note("Aucun mobilier ni structure n’a été placé sur le plan.") else {
                val rows = itb.lines.map { l -> row(Cell.Check, elNums["item:${l.id}"]?.let { Cell.Badge(it.toString(), "el") } ?: "", l.label, l.dims, formatHeight(l.height), tr(Pricing.formatPrice(l.price))) }.toMutableList<Row>()
                rows.add(totalRow("", "", "Total mobilier et structures", "", "", tr(euro(itb.total))))
                f.table(listOf(Col("", 16.0, PdfAlign.CENTER), Col("N°", 28.0, PdfAlign.CENTER), Col("Élément"), Col("Dimensions", 80.0), Col("Hauteur", 48.0), Col("Prix", 56.0, PdfAlign.RIGHT)), rows, size = 8.0, minRowH = 17.0)
            }
            f.h2("À retenir")
            f.bullets(listOf(Shopping.SHOPPING_NOTE, "Prévoyez environ ${(Shopping.LOSS_MARGIN * 100).roundToInt()} % de plants en plus pour les pertes à la reprise.", "Comparez les formats (pot, godet, racines nues) : à même taille adulte, un plus petit plant coûte moins cher et reprend souvent mieux."), 8.5)
            check()
        }

        prog("Hypothèses et crédits…")
        run {
            val f = newFlow("Hypothèses et limites"); section("Hypothèses et limites", f.page); f.h1("Hypothèses et limites")
            f.bullets(listOf("Prix moyens indicatifs en jardinerie (France, € TTC) : vérifiez les tarifs, les stocks et les tailles de pots auprès de votre fournisseur.",
                "Conseils généraux, à adapter à votre terrain, à votre région, à l’exposition réelle et à la météo de l’année.",
                "Le plan est à l’échelle d’après les mesures saisies dans l’application ; les plantes sont dessinées à l’âge adulte, leur disposition est indicative.",
                "Périodes de plantation, de taille et d’arrosage : ordres de grandeur. Les quantités de fournitures sont arrondies au sac ou au lot.",
                "Zone de rusticité et températures minimales : valeurs moyennes du département, corrigées de l’altitude quand elle est renseignée.",
                "Avant d’abattre un arbre ou de planter près d’une limite de propriété, renseignez-vous sur la réglementation locale."), 9.0)
            if (opt.simplified) f.bullets(listOf("Document généré en mode simplifié : plans sans plantations ni motifs."), 9.0)
            f.h2("Crédits photos")
            if (credits.isNotEmpty()) { f.p("Photos : Wikipédia (miniatures, licences libres de leurs auteurs). Pages d’origine :", 8.5); f.p(credits.joinToString(" ; ") { (p, u) -> nom(p) + if (u.isNotEmpty()) " (${u.replace(Regex("^https?://"), "")})" else "" }, 7.5, color = PdfColors.MUTED) }
            else f.p("Aucune photo n’est incluse dans ce document : les essences sont représentées par des pastilles de couleur.", 8.5, color = PdfColors.MUTED)
            f.h2("Informations du document")
            f.p("Généré le $dateText par l’application Jardin${if (env.appVersion.isNotEmpty()) ", version ${env.appVersion}" else ""}. Document créé hors ligne, sur votre appareil.", 8.5)
        }

        prog("Couverture…")
        drawCover(doc, cover, facts, toc.filter { it.level == 0 }.map { it.title to it.page }, levelPages, layersPage, dateText, itb.total, sup.total)
        val n = doc.pages.size
        doc.pages.forEachIndexed { i, p ->
            p.text("${facts.name} · $dateText", 22.0, p.h - 14, 7.5, color = PdfColors.MUTED)
            p.text("Page ${i + 1} / $n", p.w - 22, p.h - 14, 7.5, color = PdfColors.MUTED, align = PdfAlign.RIGHT)
        }
        env.onProgress(PdfProgress("Écriture du fichier PDF…", stepsTotal, stepsTotal))
        return doc
    }

    private fun drawCover(doc: PdfDocSpec, page: PdfPage, facts: Facts, toc: List<Pair<String, PdfPage>>, levelPages: Map<Int, PdfPage>, layersPage: PdfPage?, dateText: String, itbTotal: Double, supTotal: Double) {
        val L = 40.0; val W = page.w - 80
        fun pn(p: PdfPage) = p.index + 1
        page.rect(0.0, 0.0, page.w, 120.0, fill = "#2f6b3a")
        page.text("Plan et guide de plantation", L, 44.0, 11.0, color = "#d8ecd4")
        page.text(PdfText.wrap(facts.name, W, 28.0, PdfFont.BOLD).firstOrNull() ?: "", L, 80.0, 28.0, PdfFont.BOLD, "#ffffff")
        page.text("Jardin de ${area(facts.area)} · ${facts.region.ifEmpty { "France" }} · $dateText", L, 102.0, 10.0, color = "#e8f3e5")
        var y = 142.0
        val info = listOf(
            "Localisation" to (listOf(facts.commune, if (facts.departement.isNotEmpty()) "département ${facts.departement}" else "", facts.region).filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { "non renseignée" }),
            "Altitude" to (facts.altitude?.takeIf { it != 0.0 }?.let { "${it.roundToInt()} m" } ?: "non renseignée"),
            "Rusticité" to (facts.usda?.let { "zone $it (minimum ≈ ${facts.tmin} °C)" } ?: "département non renseigné"),
            "Orientation" to ((if (facts.orientation.isNotEmpty()) "${facts.orientation} · " else "") + "nord à ${facts.northAngle.roundToInt()} ° du haut de la page"),
            "Surface / périmètre" to "${area(facts.area)} / ${fr(facts.perimeter)} m",
            "Entretien souhaité" to facts.maintenance.ifEmpty { "non précisé" },
            "Ambiances" to (if (facts.ambiances.isNotEmpty()) facts.ambiances.joinToString(", ") else "aucune ambiance particulière"),
        )
        for ((k, v) in info) { page.text(k, L, y, 9.0, PdfFont.BOLD, PdfColors.DARK); PdfText.wrap(v, W - 260, 9.0).take(2).forEachIndexed { i, ln -> page.text(ln, L + 105, y + i * 11, 9.0) }; y += 15 }
        val cx = page.w - 40 - 34; val cy = 168.0; val a = Math.toRadians(facts.northAngle); val R = 28.0
        page.circle(cx, cy, R, stroke = PdfColors.LINE, lineWidth = 0.8)
        val tip = PdfPt(cx + Math.sin(a) * R * 0.85, cy - Math.cos(a) * R * 0.85)
        page.path(listOf(tip, PdfPt(cx + Math.sin(a + 2.5) * R * 0.45, cy - Math.cos(a + 2.5) * R * 0.45), PdfPt(cx, cy), PdfPt(cx + Math.sin(a - 2.5) * R * 0.45, cy - Math.cos(a - 2.5) * R * 0.45)), fill = "#222222", stroke = "#222222")
        page.text("N", tip.x + Math.sin(a) * 8 - 3, tip.y - Math.cos(a) * 8 + 3, 9.0, PdfFont.BOLD)
        y += 8
        val tiles = listOf(facts.zones.toString() to "zones", facts.species.toString() to "essences", facts.plants.toString() to "plants", euro(facts.cost.total) to "budget plantes", euro(itbTotal) to "mobilier", euro(supTotal) to "fournitures")
        val tw = (W - 5 * 8) / 6
        tiles.forEachIndexed { i, (v, lab) ->
            val x = L + i * (tw + 8)
            page.rect(x, y, tw, 40.0, fill = "#f1f6ee", stroke = PdfColors.LINE, lineWidth = 0.6, radius = 4.0)
            page.text(v, x + tw / 2, y + 19, if (v.length > 7) 11.0 else 15.0, PdfFont.BOLD, PdfColors.DARK, PdfAlign.CENTER)
            page.text(lab, x + tw / 2, y + 32, 7.5, color = PdfColors.MUTED, align = PdfAlign.CENTER)
        }
        y += 54
        page.text("Sommaire", L, y + 12, 13.0, PdfFont.BOLD, PdfColors.DARK)
        var ty = y + 28
        for ((title, pg) in toc) {
            page.text(PdfText.wrap(title, W - 30, 9.0).firstOrNull() ?: "", L, ty, 9.0, color = "#0b4f8a")
            page.text(pn(pg).toString(), L + W, ty, 9.0, align = PdfAlign.RIGHT)
            page.line(L, ty + 2, L + W, ty + 2, "#dfe5dc", 0.4, listOf(1.0, 2.0))
            page.link(L, ty - 9, W, 13.0, pg)
            ty += 15
        }
        y = ty + 14
        page.text("Comment utiliser ce PDF", L, y, 13.0, PdfFont.BOLD, PdfColors.DARK); y += 14
        val tips = ArrayList<String>()
        levelPages[1]?.let { tips.add("Page ${pn(it)} : ce qui est déjà là (terrain, bâti, plantes existantes) et le mobilier.") }
        levelPages[2]?.let { tips.add("Page ${pn(it)} : + les zones, avec leur surface ; le niveau 1 reste visible, adouci.") }
        levelPages[3]?.let { tips.add("Page ${pn(it)} : + les plantations, numérotées par essence.") }
        layersPage?.let { tips.add("Page ${pn(it)} : plan complet à calques ; beaucoup de lecteurs mobiles les ignorent, utilisez alors les pages précédentes.") }
        tips.add("Ensuite : une page par zone, les conseils de plantation, le calendrier, l’entretien, l’arrosage, puis les listes de courses à cocher.")
        tips.add("Le texte est sélectionnable et imprimable en noir et blanc.")
        for (t in tips) { PdfText.wrap(t, W - 12, 9.0).forEachIndexed { i, ln -> if (i == 0) page.text("•", L + 2, y, 9.0, color = PdfColors.ACCENT); page.text(ln, L + 12, y, 9.0); y += 11.5 }; y += 2 }
    }
}

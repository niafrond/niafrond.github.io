package fr.jardin.app.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.jardin.app.AppContainer
import fr.jardin.core.Advice
import fr.jardin.core.Catalog
import fr.jardin.core.Climate
import fr.jardin.core.Garden
import fr.jardin.core.Plant
import fr.jardin.core.Pricing
import fr.jardin.core.Shopping
import fr.jardin.core.WATER_LABELS
import fr.jardin.core.Watering
import fr.jardin.core.getExistingKind
import fr.jardin.core.shapeArea
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

private val MONTHS = listOf("janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre")
private val MONTHS_SHORT = listOf("janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc.")
private val KIND = linkedMapOf("plant" to "🌱 Planter", "prune" to "✂️ Tailler", "fertilize" to "🧪 Fertiliser", "water" to "💧 Arroser", "harvest" to "🧺 Récolter", "protect" to "❄️ Protéger")
private val TABS = listOf("plant" to "Plantation", "care" to "Entretien", "water" to "Arrosage", "fert" to "Engrais")
private fun monthList(l: List<Int>) = if (l.isEmpty()) "—" else l.joinToString(", ") { MONTHS_SHORT[it - 1] }
private fun fr1(v: Double) = String.format(Locale.ROOT, "%.1f", v).replace('.', ',')

private val lookup: (String) -> Plant? = { Catalog.getPlant(it) }

@Composable
private fun SubScaffold(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    BackHandler(onBack = onBack)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("←") }
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2)
            }
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }
}

@Composable
private fun CardBlock(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

/** Écran « Conseils » : calendrier mensuel avec tâches cochables, plantation, entretien, arrosage, engrais. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdviceScreen(g: Garden, onChange: ((Garden) -> Garden) -> Unit, onBack: () -> Unit, onPdf: () -> Unit) {
    val now = remember { LocalDate.now() }
    var tab by remember { mutableStateOf("plant") }
    var month by remember { mutableStateOf(now.monthValue) }
    val advice = remember(g.zones, g.existing, g.context) { Advice.buildAdvice(g) }
    val cal = remember(g.zones) { Advice.calendar(g) }
    fun key(m: Int, t: Advice.CalendarTask) = "${now.year}-${m.toString().padStart(2, '0')}:${t.kind}:${t.zoneId}:${t.plantId ?: ""}"
    fun done(m: Int, t: Advice.CalendarTask) = (g.tasksDone[key(m, t)] as? JsonPrimitive)?.content == "true"
    fun monthsFor(zoneId: String, plantId: String, kind: String) = cal.filter { c -> c.tasks.any { it.zoneId == zoneId && it.plantId == plantId && it.kind == kind } }.map { it.month }

    SubScaffold("Conseils — ${g.name.ifEmpty { "Mon jardin" }}", onBack) {
        OutlinedButton(onClick = onPdf, shape = RoundedCornerShape(12.dp)) { Text("📄 PDF du jardin") }
        Text(advice.general.disclaimer, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // calendrier
        CardBlock("Calendrier — ${MONTHS[month - 1]}") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MONTHS_SHORT.forEachIndexed { i, lab ->
                    val m = i + 1; val total = cal[i].tasks.size; val d = cal[i].tasks.count { done(m, it) }
                    FilterChip(month == m, { month = m }, label = { Text("$lab ${if (total > 0) "$d/$total" else "—"}") })
                }
            }
            val tasks = cal[month - 1].tasks
            if (tasks.isEmpty()) Text("Aucune tâche ce mois-ci.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            for ((kind, label) in KIND) {
                val sub = tasks.filter { it.kind == kind }
                if (sub.isEmpty()) continue
                Text(label, Modifier.padding(top = 6.dp), fontWeight = FontWeight.SemiBold)
                sub.forEach { t ->
                    val k = key(month, t); val checked = done(month, t)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked, { v ->
                            onChange { gg ->
                                val m = gg.tasksDone.toMutableMap()
                                if (v) m[k] = JsonPrimitive(true) else m.remove(k)
                                gg.copy(tasksDone = JsonObject(m))
                            }
                        })
                        Text(t.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TABS.forEach { (id, label) -> FilterChip(tab == id, { tab = id }, label = { Text(label) }) }
        }
        @Composable fun zoneCards(kind: String, textOf: (Advice.PlantAdvice) -> String) {
            var any = false
            for (z in advice.zones) {
                if (z.plants.isEmpty() && !(kind == "care" && z.tips.isNotEmpty())) continue
                any = true
                CardBlock(z.zoneLabel) {
                    z.plants.forEach { p ->
                        Text("${p.plant.commonName}${if (p.count > 1) " ×${p.count}" else ""}", fontWeight = FontWeight.Bold)
                        if (p.plant.latinName.isNotEmpty()) Text(p.plant.latinName, fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodySmall)
                        Text(textOf(p))
                        val ms = monthsFor(z.zoneId, p.plant.id, mapOf("plant" to "plant", "care" to "prune", "fert" to "fertilize")[kind] ?: "")
                        if (ms.isNotEmpty()) Text("Quand : ${monthList(ms)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    if (kind == "care") z.tips.forEach { Text("• $it") }
                }
            }
            if (!any) Text(advice.general.emptyHint ?: "Aucune essence choisie pour le moment.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when (tab) {
            "plant" -> {
                if (advice.plantingOrder.isNotEmpty()) CardBlock("Ordre du chantier") { advice.plantingOrder.forEach { Text(it) } }
                CardBlock("Paillage") { Text(advice.general.mulch) }
                zoneCards("plant") { it.planting }
            }
            "care" -> {
                val ex = advice.existing
                if (ex.entries.isNotEmpty() || ex.toRemove.isNotEmpty()) CardBlock("Vos plantes existantes") {
                    ex.entries.forEach { e ->
                        Text("${getExistingKind(e.kind)?.emoji ?: "🌿"} ${e.label}", fontWeight = FontWeight.Bold)
                        Text(e.plant?.latinName ?: "espèce non précisée : conseils généraux", fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodySmall)
                        e.now.forEach { Text(it, color = MaterialTheme.colorScheme.primary) }
                        Text("${e.pruning}${if (e.notes.isNotEmpty()) " " + e.notes else ""}")
                        Text("Taille : ${monthList(e.pruneMonths)} · Engrais : ${monthList(e.fertMonths)}", style = MaterialTheme.typography.bodySmall)
                        e.tips.forEach { Text("• $it") }
                        e.userNotes?.let { Text("Vos notes : $it", fontStyle = FontStyle.Italic) }
                    }
                    if (ex.toRemove.isNotEmpty()) {
                        Text("🪓 À retirer ou remplacer", fontWeight = FontWeight.SemiBold)
                        ex.toRemove.forEach { Text("${it.label} : ${it.tip}") }
                    }
                }
                zoneCards("care") { "${it.pruning}${if (it.notes.isNotEmpty()) " " + it.notes else ""}" }
                val dep = g.context.departement?.let { Climate.climateForDepartement(it) }
                if (dep != null) {
                    val tmin = Climate.adjustTminForAltitude(dep.tminC, g.context.altitude ?: 0.0).roundToInt()
                    val prot = Advice.frostProtection(g, tmin.toDouble())
                    if (prot.isNotEmpty()) CardBlock("Protection hivernale (minimale de référence $tmin °C)") { prot.forEach { Text("• ${it.text}") } }
                }
            }
            "fert" -> zoneCards("fert") { it.fertilizer }
            "water" -> {
                Text("Les chiffres d’arrosage sont des ordres de grandeur : adaptez-les à votre sol, à la météo et à l’âge des plantations (arrosage de reprise la première année).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val hz = Watering.hydrozones(g)
                val zl = advice.zones.associate { it.zoneId to it.zoneLabel }
                if (hz.isEmpty()) Text("Aucune zone arrosable pour le moment : ajoutez des essences ou une pelouse.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                else {
                    CardBlock("Hydrozones") {
                        hz.forEach { z -> Text("Besoin ${(WATER_LABELS[z.level] ?: z.level).lowercase()} · ${fr1(z.areaM2)} m² : ${z.zoneIds.joinToString(", ") { zl[it] ?: it }}") }
                        if (hz.size > 1) Text("Les zones de besoins différents s’arrosent à part : ne les regroupez pas sur le même circuit.", style = MaterialTheme.typography.bodySmall)
                    }
                    val sched = Watering.monthlySchedule(g)
                    val sm = sched[month - 1]
                    CardBlock("Arrosage en ${MONTHS[month - 1]}") {
                        sm.zones.forEach { z ->
                            val txt = if (z.intervalDays > 0) "environ tous les ${z.intervalDays} jour${if (z.intervalDays > 1) "s" else ""}, ≈ ${z.litersPerWatering} L par arrosage (≈ ${z.litersPerWeek} L/semaine)"
                            else "pas d’arrosage nécessaire en général (la pluie suffit)"
                            Text("${z.label.ifEmpty { zl[z.zoneId] ?: z.zoneId }} : $txt")
                        }
                        Text("Arrosez tôt le matin ou le soir, au pied. Paillez et récupérez l’eau de pluie. ${advice.general.rainwater}", style = MaterialTheme.typography.bodySmall)
                    }
                    CardBlock("Litres par semaine, mois par mois") {
                        Column(Modifier.horizontalScroll(rememberScrollState())) {
                            Row { Text("L/sem.", Modifier.padding(end = 12.dp), fontWeight = FontWeight.Bold); MONTHS_SHORT.forEach { Text(it.take(1).uppercase(), Modifier.padding(end = 14.dp), fontWeight = FontWeight.Bold) } }
                            sm.zones.forEachIndexed { zi, zz ->
                                Row { Text(zz.label.ifEmpty { zl[zz.zoneId] ?: "" }.take(14), Modifier.padding(end = 12.dp)); sched.forEach { s -> Text((s.zones.getOrNull(zi)?.litersPerWeek ?: 0).toString(), Modifier.padding(end = 14.dp)) } }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Écran « Liste de courses » : par période de plantation, puis fournitures et aménagements à acheter. */
@Composable
fun ShoppingScreen(g: Garden, onBack: () -> Unit) {
    val list = remember(g) { Shopping.shoppingList(g, lookup) }
    val periods = remember(g) { Shopping.shoppingByPeriod(g, lookup) }
    val supplies = remember(g) { Shopping.suppliesList(g, lookup) }
    val items = remember(g) { Shopping.itemsToBuy(g) }
    var checked by remember { mutableStateOf(setOf<String>()) }
    SubScaffold("Liste de courses — ${g.name.ifEmpty { "Mon jardin" }}", onBack) {
        Text(Shopping.SHOPPING_NOTE, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (periods.isEmpty()) Text("Aucune essence choisie pour le moment.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        periods.forEach { p ->
            CardBlock("${p.label} — ${Pricing.formatEuro(p.subtotal)}") {
                p.lines.forEach { pl ->
                    val l = pl.line; val id = "${p.id}:${l.plantId}"
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(id in checked, { v -> checked = if (v) checked + id else checked - id })
                        Column(Modifier.weight(1f)) {
                            Text("${l.plant.commonName} ×${l.qty.let { if (it == it.toLong().toDouble()) it.toLong().toString() else fr1(it) }} (${l.format})")
                            val sub = listOfNotNull(pl.best.takeIf { it.isNotEmpty() }?.let { "à planter : $it" }, if (l.priced) Pricing.formatEuro(l.total) else "sans prix")
                            Text(sub.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        if (supplies.lines.isNotEmpty()) CardBlock("Fournitures — ${Pricing.formatEuro(supplies.total)}") {
            supplies.lines.forEach { s -> Text("• ${s.label} : ${if (s.packs > 0) "${s.packs} × " else ""}${s.basis}${s.unitPrice?.let { " · " + Pricing.formatEuro(s.total) } ?: ""}") }
        }
        if (items.lines.isNotEmpty()) CardBlock("Aménagements à acheter — ${Pricing.formatEuro(items.total)}") {
            items.lines.forEach { Text("• ${it.label} (${it.dims}) : ${Pricing.formatEuro(it.price)}") }
        }
        Text("Total des plantes : ${Pricing.formatEuro(list.total)}${if (list.unknownCount > 0) " (${list.unknownCount} sans prix)" else ""}", fontWeight = FontWeight.Bold)
    }
}

/** Écran « Coût » : coût estimé par zone et pour tout le jardin. */
@Composable
fun CostScreen(g: Garden, onBack: () -> Unit) {
    val cost = remember(g) { Pricing.gardenCost(g, lookup) }
    val items = remember(g) { Shopping.itemsToBuy(g) }
    SubScaffold("Coût — ${g.name.ifEmpty { "Mon jardin" }}", onBack) {
        Text("Estimation à partir de prix moyens en jardinerie : à titre indicatif.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        CardBlock("Budget estimé ≈ ${Pricing.formatEuro(cost.total, 0)}${if (cost.unknownCount > 0) " (${cost.unknownCount} sans prix)" else ""}") {
            Text(Pricing.summarizeGarden(g, lookup).text)
        }
        cost.byZone.forEach { z ->
            CardBlock("${z.label.ifEmpty { "Zone" }} — ${Pricing.formatEuro(z.total)}") {
                z.lines.forEach { l -> Text("${l.plant?.commonName ?: l.plantId} : ${fr1(l.qty).removeSuffix(",0")} ${Pricing.UNIT_LABEL[l.unit] ?: l.unit} × ${Pricing.formatPrice(l.unitPrice)} = ${Pricing.formatEuro(l.total)}") }
                if (z.unknownCount > 0) Text("${z.unknownCount} essence(s) sans prix", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (items.lines.isNotEmpty()) CardBlock("Aménagements — ${Pricing.formatEuro(items.total)}") { items.lines.forEach { Text("• ${it.label} : ${Pricing.formatEuro(it.price)}") } }
    }
}

/** Écran « bientôt » : emplacement des fonctions branchées par ailleurs (vue 3D temps réel, PDF). */
@Composable
fun SoonScreen(what: String, onBack: () -> Unit) {
    val title = if (what == "3d") "Vue 3D" else "PDF du jardin"
    SubScaffold(title, onBack) {
        Notice("Cet écran arrive bientôt.\n« $title » sera disponible dans une prochaine version de l’application.")
    }
}

/** Accueil du jardin validé : revoir le rendu, conseils, courses, coût, PDF, vue 3D, partager / exporter. */
@Composable
fun GardenHomeScreen(
    g: Garden, onReview: () -> Unit, onAdvice: () -> Unit, onShopping: () -> Unit, onCost: () -> Unit, onPdf: () -> Unit, on3d: () -> Unit, onEdit: () -> Unit,
) {
    val ctx = LocalContext.current
    val exchange = remember { AppContainer.get(ctx.applicationContext).exchange }
    var shareMsg by remember { mutableStateOf("") }
    fun send(text: String, subject: String) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_SUBJECT, subject)
        ctx.startActivity(Intent.createChooser(i, "Partager").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    val date = g.plan.validatedAt?.take(10)?.split("-")?.takeIf { it.size == 3 }?.let { "${it[2]}/${it[1]}/${it[0]}" }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Notice("✅ Plan validé${date?.let { " le $it" } ?: ""} : les conseils, la liste de courses et le coût sont débloqués.")
        Text("Surface : ${fr1(fr.jardin.core.polygonArea(g.boundary))} m² · ${g.zones.size} zone${if (g.zones.size > 1) "s" else ""} · ${Pricing.summarizeGarden(g, lookup).text}", style = MaterialTheme.typography.bodyMedium)
        Button(onClick = onReview, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("🖼️ Revoir le rendu 3D et les zones") }
        Button(onClick = onAdvice, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("🌿 Conseils") }
        Button(onClick = onShopping, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("🛒 Liste de courses") }
        Button(onClick = onCost, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("💶 Coût") }
        OutlinedButton(onClick = on3d, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("🧊 Vue 3D") }
        OutlinedButton(onClick = onPdf, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("📄 PDF du jardin") }
        OutlinedButton(onClick = { runCatching { send(exchange.exportCode(g), "Jardin « ${g.name} »") }.onFailure { shareMsg = "Partage impossible : ${it.message}" } }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("🔗 Partager le jardin (code)") }
        OutlinedButton(onClick = { runCatching { send(exchange.exportJson(g), "Jardin « ${g.name} » (jardin-v1)") }.onFailure { shareMsg = "Export impossible : ${it.message}" } }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("⬇ Exporter le jardin (JSON)") }
        OutlinedButton(onClick = onEdit, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("← Modifier le jardin") }
        if (shareMsg.isNotEmpty()) Text(shareMsg, color = MaterialTheme.colorScheme.error)
    }
}

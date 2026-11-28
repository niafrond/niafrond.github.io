package fr.jardin.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

/**
 * Test « singe » déterministe (graine fixe) : à chaque itération, une action au hasard parmi toucher un élément cliquable, saisir
 * du texte bizarre, gestes sur le plan (toucher, appui long, glisser, pincer) ou « Précédent » système. Rien ne doit lever d'exception.
 * Seules les erreurs d'injection du banc de test (nœud disparu entre deux lectures) sont ignorées : toute autre exception échoue.
 */
@RunWith(AndroidJUnit4::class)
class MonkeyTest : ActivityUiTest() {
    private val weird = listOf("", " ", "0", "-5", "1e9", "999999999999", "abc", "3,5", "1 000", "😀🌱", "a".repeat(300), "<b>x</b>", "75", "69 · Rhône", "350", "NaN", "0,0001", "\n")
    private val log = ArrayList<String>()

    private fun text(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString("") ?: ""

    private fun step(rnd: Random, i: Int, tag: String) {
        val clickables = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        val fields = rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes()
        val plans = rule.onAllNodes(hasContentDescription("Plan", substring = true)).fetchSemanticsNodes()
        val roll = rnd.nextInt(100)
        val what: String
        try {
            when {
                roll < 62 && clickables.isNotEmpty() -> {
                    val k = rnd.nextInt(clickables.size)
                    what = "clic #$k « ${text(clickables[k]).take(40)} »"
                    val node = rule.onAllNodes(hasClickAction())[k]
                    try { node.performScrollTo() } catch (_: AssertionError) { }
                    node.performClick()
                }
                roll < 78 && fields.isNotEmpty() -> {
                    val k = rnd.nextInt(fields.size); val t = weird[rnd.nextInt(weird.size)]
                    what = "saisie #$k « ${t.take(20)} »"
                    rule.onAllNodes(hasSetTextAction())[k].performTextReplacement(t)
                }
                roll < 93 && plans.isNotEmpty() -> {
                    val k = rnd.nextInt(plans.size); val g = rnd.nextInt(5)
                    val x = rnd.nextFloat(); val y = rnd.nextFloat(); val x2 = rnd.nextFloat(); val y2 = rnd.nextFloat()
                    what = "geste plan #$k type $g ($x,$y)"
                    val n = rule.onAllNodes(hasContentDescription("Plan", substring = true))[k]
                    try { n.performScrollTo() } catch (_: AssertionError) { }
                    n.performTouchInput {
                        val a = Offset(width * x, height * y); val b = Offset(width * x2, height * y2)
                        when (g) {
                            0 -> click(a)
                            1 -> longClick(a)
                            2 -> swipe(a, b, 200)
                            3 -> pinch(a, Offset(a.x + 40, a.y), b, Offset(b.x + 120, b.y), 200)
                            else -> { click(a); click(b) }
                        }
                    }
                }
                else -> { what = "retour système"; scenario!!.onActivity { it.onBackPressedDispatcher.onBackPressed() } }
            }
        } catch (e: AssertionError) {
            // injection impossible (nœud disparu, hors fenêtre) : défaut du banc, pas de l'application
            log += "[$tag #$i] (ignoré) ${e.message?.lineSequence()?.first()?.take(80)}"; settle(60); return
        } catch (e: Throwable) {
            throw AssertionError("[$tag] Exception à l'itération $i : ${e.javaClass.simpleName}: ${e.message}\nDernières actions :\n" + log.takeLast(12).joinToString("\n"), e)
        }
        log += "[$tag #$i] $what"
        if (i % 10 == 0) println("SINGE [$tag #$i] écran: " + screenText().take(110))
        try { settle(110) } catch (e: AssertionError) { throw e } catch (e: Throwable) {
            throw AssertionError("[$tag] Exception après l'action « $what » (itération $i) : ${e.javaClass.simpleName}: ${e.message}\nDernières actions :\n" + log.takeLast(12).joinToString("\n"), e)
        }
    }

    /** Revient (si le singe est parti ailleurs) sur le jardin et l'étape visés. */
    private fun recover(gardenName: String, stepLabel: String?) {
        repeat(4) { scenario!!.onActivity { it.onBackPressedDispatcher.onBackPressed() }; settle(80) }
        if (scenario!!.state == androidx.lifecycle.Lifecycle.State.DESTROYED) launchActivity()
        if (has("Mon jardin") && has(gardenName)) { click(gardenName) }
        if (stepLabel != null && has("/9 · ")) try { gotoStep(stepLabel) } catch (_: AssertionError) { }
    }

    private fun monkey(seed: Int, n: Int, tag: String, gardenName: String, stepLabel: String?) {
        val rnd = Random(seed)
        launchActivity(); await("Mon jardin")
        click(gardenName); await("/9 · ")
        if (stepLabel != null) gotoStep(stepLabel)
        for (i in 1..n) {
            if (i % 12 == 0) try { recover(gardenName, stepLabel) } catch (_: AssertionError) { }
            step(rnd, i, tag)
        }
    }

    @org.junit.After fun bilan() { println("SINGE bilan : ${log.size} actions, ${log.count { it.contains("(ignoré)") }} ignorées") }
    private fun seedGardens() { container.gardens.save(Fixtures.planned("Planifié")); container.gardens.save(Fixtures.validated("Validé")) }
    private val N = 70

    @Test fun singe_accueil() {
        seedGardens(); launchActivity(); await("Mon jardin")
        val rnd = Random(1); for (i in 1..N) step(rnd, i, "accueil")
    }
    @Test fun singe_contexte() { seedGardens(); monkey(11, N, "contexte", "Planifié", "Contexte") }
    @Test fun singe_terrain() { seedGardens(); monkey(12, N, "terrain", "Planifié", "Terrain") }
    @Test fun singe_terrain_vide() { container.gardens.save(fr.jardin.core.createGarden("Vide")); monkey(13, N, "terrain-vide", "Vide", "Terrain") }
    @Test fun singe_zones_souhaitees() { seedGardens(); monkey(14, N, "souhaitees", "Planifié", "Zones souhaitées") }
    @Test fun singe_soleil() { seedGardens(); monkey(15, N, "soleil", "Planifié", "Soleil") }
    @Test fun singe_amenagements() { seedGardens(); monkey(16, N, "amenagements", "Planifié", "Aménagements") }
    @Test fun singe_zones() { seedGardens(); monkey(17, N, "zones", "Planifié", "Dessin des zones") }
    @Test fun singe_massifs() { seedGardens(); monkey(18, N, "massifs", "Planifié", "Massifs") }
    @Test fun singe_essences() { seedGardens(); monkey(19, N, "essences", "Planifié", "Essences") }
    @Test fun singe_rendu() { seedGardens(); monkey(20, N, "rendu", "Planifié", "Rendu") }
    @Test fun singe_valide() { seedGardens(); monkey(21, N, "valide", "Validé", "Rendu") }
}

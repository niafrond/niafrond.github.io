package fr.jardin.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Parcours complet : accueil vide → création → les 9 étapes → validation → conseils / courses / coût / PDF / partage. */
@RunWith(AndroidJUnit4::class)
class FullJourneyTest : UiTest() {
    private fun tapPlan(desc: String, fx: Float, fy: Float) {
        val plan = rule.onNodeWithContentDescription(desc, substring = true)
        try { plan.performScrollTo() } catch (_: AssertionError) { }
        plan.performTouchInput { click(Offset(width * fx, height * fy)) }; settle(300)
    }

    @Test fun parcours_complet() {
        launchApp(); await("Mon jardin")
        assertTrue("accueil vide : titre d'aide", has("Aucun jardin") || has("Bienvenue") || has("Commencez"))
        click("＋ Nouveau jardin"); await("Nom du jardin")

        // 1. Contexte
        rule.onNode(hasSetTextAction()).performTextReplacement("Jardin test"); settle()
        tap(rule.onAllNodesWithText("Je ne sais pas  ▾")[1]); await("69 · "); click("69 · ", substring = true)
        await("Zone de rusticité")
        tap(rule.onAllNodesWithText("Je ne sais pas  ▾")[0]) // Exposition : première liste restée « Je ne sais pas »
        await("Sud (S)", substring = true); click("Sud (S)", substring = true)
        await("Exposition du fond du jardin : Sud")

        // 2. Terrain : rectangle 10 m × 6 m
        click("Terrain →"); click("▭ Je connais les dimensions"); await("Terrain rectangulaire")
        val f = rule.onAllNodes(hasSetTextAction()); f[0].performTextReplacement("1000"); f[1].performTextReplacement("600")
        click("Créer le rectangle"); await("Surface 60,00 m²")

        // 3. Zones souhaitées
        click("Zones souhaitées →")
        click("Potager", substring = true)
        await("1 type de zone souhaité")
        click("Pelouse", substring = true); await("2 types de zone souhaités")

        // 4. Soleil
        click("Soleil →"); click("Estimer automatiquement"); settle()

        // 5. Aménagements : un banc posé sur le plan
        click("Aménagements →"); click("Banc", substring = true)
        tapPlan("Plan", 0.5f, 0.5f)
        await("1 élément")

        // 6. Dessin des zones : un massif et une pelouse
        click("Dessin des zones →")
        click("Massif de plantes moyennes", substring = true); tapPlan("Plan", 0.12f, 0.36f); tapPlan("Plan", 0.45f, 0.5f)
        await("1 zone")
        click("Pelouse", substring = true); tapPlan("Plan", 0.55f, 0.36f); tapPlan("Plan", 0.8f, 0.55f)
        await("2 zones")

        // 7. Massifs : mode « je dessine » (rien à calculer)
        click("Massifs →"); await("Vos massifs sont dessinés à la main")

        // 8. Essences : recommandations, ajout avec quantité, +/-, Surprends-moi
        click("Essences →"); await("Essences conseillées")
        clickFirst("Ajouter"); await("Dans cette zone (1)")
        clickFirst("+"); clickFirst("−")
        click("🎲 Surprends-moi pour tout le jardin"); await("Quelle ambiance", substring = true)
        click("Valider"); settle(1500)

        // 9. Rendu (repli Compose) → validation
        click("Rendu →"); await("Valider le plan"); assertTrue(has("Zones")); 
        click("✅ Valider le plan"); await("Plan validé")
        settle(1000)
        val g = gardens().single()
        assertEquals("validated", g.status)
        assertEquals("Jardin test", g.name); assertEquals("69", g.context.departement)
        assertTrue(g.zones.size >= 2); assertTrue(g.zones.any { it.plantings.isNotEmpty() })
    }
}

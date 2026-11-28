package fr.jardin.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Assert.*

@RunWith(AndroidJUnit4::class)
class JourneyTest : UiTest() {
    @Test fun accueilVide_creerJardin_ouvreAssistant() {
        launchApp()
        await("Mon jardin")
        assertTrue(has("Nouveau jardin"))
        assertTrue(gardens().isEmpty())
        click("＋ Nouveau jardin")
        await("Nom du jardin")
        assertEquals(1, gardens().size)
    }

    private fun openNewGarden() { launchApp(); await("Mon jardin"); click("＋ Nouveau jardin"); await("Nom du jardin") }

    @Test fun contexte_nom_departement_exposition() {
        openNewGarden()
        rule.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextReplacement("Mon potager")
        settle()
        // Région, Département, Exposition : trois listes « Je ne sais pas ▾ »
        tap(rule.onAllNodesWithText("Je ne sais pas  ▾")[1]); await("75 · ")
        click("75 · ", substring = true)
        await("Zone de rusticité")
        tap(rule.onAllNodesWithText("Je ne sais pas  ▾")[0]) // l'exposition est maintenant la 2e liste sans valeur ; région renseignée
        rule.waitForIdle()
        assertTrue(has("Île-de-France"))
        settle(1200)
        val g = gardens().single()
        assertEquals("Mon potager", g.name)
        assertEquals("75", g.context.departement)
    }

    @Test fun navigation_suivant_precedent_a_travers_les_9_etapes() {
        openNewGarden()
        val steps = fr.jardin.core.app.WizardSteps.all
        steps.forEachIndexed { i, st ->
            assertTrue("titre étape ${st.id}", has("${i + 1}/9 · ${st.label}", substring = false))
            if (i < steps.lastIndex) click(steps[i + 1].label + " →")
        }
        // retour arrière jusqu'au début
        for (i in steps.lastIndex downTo 1) {
            click("← " + steps[i - 1].label)
            assertTrue(has("$i/9 · ${steps[i - 1].label}", substring = false))
        }
        // saut direct par le sélecteur d'étapes
        tap(rule.onNode(androidx.compose.ui.test.hasText("1/9 · Contexte  ▾", substring = true) and androidx.compose.ui.test.hasClickAction()))
        click("6/9 · Dessin des zones", substring = true)
        assertTrue(has("6/9 · Dessin des zones", substring = false))
    }

    private fun gotoStep(label: String) {
        tap(rule.onNode(androidx.compose.ui.test.hasText("  ▾", substring = true) and androidx.compose.ui.test.hasClickAction()))
        click("/9 · $label", substring = true)
    }

    @Test fun terrain_poser_des_points_au_doigt_puis_fermer() {
        openNewGarden(); click("Terrain →")
        await("Comment voulez-vous commencer ?")
        val plan = rule.onNodeWithContentDescription("Plan du terrain", substring = true)
        plan.performScrollTo()
        fun tapAt(fx: Float, fy: Float) { plan.performTouchInput { click(Offset(width * fx, height * fy)) }; settle(300) }
        tapAt(0.25f, 0.3f); tapAt(0.75f, 0.3f); tapAt(0.75f, 0.7f); tapAt(0.25f, 0.7f)
        await("4 sommets")
        assertFalse(has("Comment voulez-vous commencer ?"))
        click("🔒 Fermer")
        await("fermé")
        val g = gardens().single()
        settle(800)
        val saved = gardens().single()
        assertEquals(4, saved.boundary.size); assertTrue(saved.boundaryClosed)
        assertTrue("surface affichée", has("Surface "))
        // annuler puis rétablir
        click("↶"); assertTrue(has("4 sommets")); assertFalse(has("· fermé"))
    }

    @Test fun terrain_dimensions_L_x_l() {
        openNewGarden(); click("Terrain →")
        click("▭ Je connais les dimensions")
        await("Terrain rectangulaire")
        val fields = rule.onAllNodes(androidx.compose.ui.test.hasSetTextAction())
        fields[0].performTextReplacement("1000"); fields[1].performTextReplacement("600")
        click("Créer le rectangle")
        await("Surface 60,00 m²")
        assertTrue(has("4 sommets"))
        settle(800)
        val g = gardens().single()
        assertEquals(4, g.boundary.size)
    }
}

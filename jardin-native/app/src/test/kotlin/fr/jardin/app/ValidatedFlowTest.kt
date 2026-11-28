package fr.jardin.app

import androidx.compose.ui.test.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.jardin.core.Transfer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ValidatedFlowTest : UiTest() {
    private fun openValidated(): fr.jardin.core.Garden {
        val g = container.gardens.save(Fixtures.validated())
        launchApp(); await("Jardin validé")
        click("Jardin validé"); await("Contexte")
        // le jardin validé s'ouvre sur l'étape Rendu par le sélecteur
        tap(rule.onNode(hasText("  ▾", substring = true) and hasClickAction()))
        click("9/9 · Rendu", substring = true)
        await("Plan validé")
        return g
    }

    @Test fun conseils_calendrier_et_cases() {
        openValidated()
        click("🌿 Conseils"); await("Conseils — Jardin validé")
        assertTrue(has("Calendrier"))
        // un mois quelconque, puis chaque onglet
        click("Plantation"); click("Entretien"); click("Arrosage"); click("Engrais")
        click("Avr", substring = true)
        click("←"); await("Plan validé")
    }

    @Test fun courses_et_cout() {
        openValidated()
        click("🛒 Liste de courses"); await("Liste de courses — Jardin validé")
        assertTrue(has("Total des plantes"))
        click("←"); await("Plan validé")
        click("💶 Coût"); await("Coût — Jardin validé"); assertTrue(has("Budget estimé"))
        click("←"); await("Plan validé")
    }

    @Test fun vue3d_factice_et_retour() {
        openValidated()
        click("🧊 Vue 3D"); await("FAKE-3D")
        click("fake-fermer-3d"); await("Plan validé")
    }

    @Test fun pdf_dialogue_options_et_lancement() {
        openValidated()
        click("📄 PDF du jardin"); await("Exporter en PDF")
        click("A3 paysage"); click("Mode simplifié", substring = true); click("Niveau 3", substring = true)
        click("Générer le PDF")
        settle(500)
        assertFalse(has("Exporter en PDF"))
    }

    @Test fun partage_lien_qr_factice() {
        openValidated()
        click("🔗 Partager le jardin", substring = true); await("Continuer sur un autre appareil")
        await("FAKE-QR")
        click("📋 Copier le lien"); await("Lien copié")
        click("🔗 Partager le lien"); click("Partager le code seul"); click("⬇ Exporter le jardin (JSON)")
        click("Fermer"); await("Plan validé")
    }

    @Test fun editeur_avance_factice() {
        openValidated()
        click("← Modifier le jardin"); await("Essences conseillées")
        click("🧰 Éditeur avancé"); await("FAKE-EDITOR:plants")
        click("fake-modifier"); click("fake-fermer-editeur"); await("Essences")
    }
}

package fr.jardin.app

import androidx.compose.ui.test.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.jardin.core.Transfer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeFlowTest : UiTest() {
    @Test fun accueil_vide_texte_d_aide() {
        launchApp(); await("Mon jardin")
        assertTrue(has(fr.jardin.core.app.HomeModel.EMPTY_TITLE)); assertTrue(has(fr.jardin.core.app.HomeModel.EMPTY_HELP))
        assertTrue(has("Importer un lien ou un code")); assertTrue(has("🔔 Notifications"))
    }

    @Test fun suppression_avec_confirmation_puis_annulation() {
        container.gardens.save(Fixtures.planned("À supprimer")); container.gardens.save(Fixtures.planned("À garder"))
        launchApp(); await("À supprimer")
        // annuler : rien n'est supprimé
        rule.onAllNodesWithText("Supprimer")[0].let { tap(it) }
        await("Annuler"); click("Annuler"); settle()
        assertEquals(2, gardens().size)
        // confirmer
        rule.onAllNodesWithText("Supprimer")[0].let { tap(it) }
        await("Annuler")
        val dlg = rule.onAllNodes(hasText("Supprimer") and hasClickAction()).fetchSemanticsNodes().size
        // le bouton de confirmation du dialogue est le dernier « Supprimer »
        tap(rule.onAllNodesWithText("Supprimer").let { it[it.fetchSemanticsNodes().size - 1] })
        settle(800)
        assertEquals(1, gardens().size)
    }

    @Test fun duplication() {
        container.gardens.save(Fixtures.planned("Original"))
        launchApp(); await("Original")
        click("Dupliquer"); await("Jardin dupliqué")
        assertEquals(2, gardens().size)
    }

    @Test fun import_par_code_colle_et_erreurs() {
        val src = Fixtures.validated("Importé")
        val code = Transfer.encodeGarden(src)
        launchApp(); await("Mon jardin")
        click("📲 Importer un lien ou un code"); await("Collez un lien")
        // texte invalide → message d'erreur, le dialogue reste ouvert
        rule.onNode(hasSetTextAction()).performTextReplacement("n'importe quoi")
        click("Continuer"); settle(500)
        assertTrue("dialogue encore ouvert après erreur", has("Collez un lien"))
        assertTrue(gardens().isEmpty())
        // code valide
        rule.onNode(hasSetTextAction()).performTextReplacement(code)
        click("Continuer"); await("Jardin importé")
        assertFalse(has("Collez un lien"))
        assertEquals(1, gardens().size)
        assertEquals("Importé", gardens().single().name)
        // JSON collé
        val json = container.exchange.exportJson(gardens().single())
        click("📲 Importer un lien ou un code")
        rule.onNode(hasSetTextAction()).performTextReplacement(json)
        click("Continuer"); settle(800)
        assertEquals(2, gardens().size)
    }

    @Test fun lien_profond_apercu_et_import() {
        val code = Transfer.encodeGarden(Fixtures.validated("Par lien"))
        launchApp(); await("Mon jardin")
        fr.jardin.app.link.IncomingLink.handle(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("jardin://import/$code")))
        await("Importer un jardin ?")
        click("Importer"); settle(800)
        assertEquals("Par lien", gardens().single().name)
        await("Contexte") // l'import ouvre l'assistant du jardin importé
    }

    @Test fun reglages_notifications() {
        launchApp(); await("Mon jardin")
        click("🔔 Notifications"); await("Notifications d'arrosage")
        click("Activer les rappels d'arrosage"); settle()
        rule.onAllNodes(isToggleable())[0].performClick(); settle(800)
        rule.onAllNodes(isToggleable())[1].performClick(); settle(300)
        rule.onAllNodes(isToggleable())[2].performClick(); settle(300)
        rule.onAllNodes(isToggleable())[3].performClick(); settle(300)
        val saved = container.settings.get().notifications
        assertTrue("au moins un réglage persisté", saved.frost != fr.jardin.core.app.NotificationSettings().frost || saved.enabled != fr.jardin.core.app.NotificationSettings().enabled)
        click("← Retour"); await("Mon jardin")
    }
}

package fr.jardin.app

import androidx.compose.ui.test.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import android.content.res.Configuration

/** Persistance et recréation d'activité (rotation) sur la vraie `MainActivity`. */
@RunWith(AndroidJUnit4::class)
class ActivityTest : ActivityUiTest() {
    @Test fun persistance_recreer_le_container_retrouve_le_jardin() {
        launchActivity(); await("Mon jardin")
        click("＋ Nouveau jardin"); await("Nom du jardin")
        rule.onNode(hasSetTextAction()).performTextReplacement("Persistant"); settle(1200)
        click("Terrain →"); click("▭ Je connais les dimensions")
        val f = rule.onAllNodes(hasSetTextAction()); f[0].performTextReplacement("800"); f[1].performTextReplacement("500")
        click("Créer le rectangle"); await("Surface 40,00"); settle(1200)
        scenario!!.close(); scenario = null
        // « redémarrage » : nouveau container sur le même répertoire
        AppContainer.install(AppContainer(dir))
        val g = gardens().single()
        assertEquals("Persistant", g.name); assertEquals(4, g.boundary.size); assertTrue(g.boundaryClosed)
        launchActivity(); await("Persistant")
    }

    @Test fun rotation_conserve_etape_et_saisie() {
        launchActivity(); await("Mon jardin")
        click("＋ Nouveau jardin"); await("Nom du jardin")
        rule.onNode(hasSetTextAction()).performTextReplacement("Avant rotation"); settle(1000)
        click("Terrain →"); click("▭ Je connais les dimensions")
        val f = rule.onAllNodes(hasSetTextAction()); f[0].performTextReplacement("900"); f[1].performTextReplacement("400")
        click("Créer le rectangle"); await("Surface 36,00")
        // rotation = recréation de l'activité
        scenario!!.onActivity { RuntimeEnvironment.setQualifiers("w900dp-h400dp-land") }
        scenario!!.recreate(); settle(800)
        await("2/9 · Terrain"); assertTrue("contour conservé", has("Surface 36,00"))
        scenario!!.recreate(); settle(800)
        await("2/9 · Terrain"); assertTrue(has("4 sommets"))
        click("← Contexte"); await("Avant rotation")
    }

    @Test fun rotation_pendant_un_sous_ecran_conseils() {
        container.gardens.save(Fixtures.validated("Valide rot"))
        launchActivity(); await("Valide rot"); click("Valide rot"); await("Contexte")
        gotoStep("Rendu"); await("Plan validé")
        click("🌿 Conseils"); await("Conseils — Valide rot")
        click("sept.", substring = true)
        scenario!!.recreate(); settle(800)
        await("Conseils — Valide rot")
        scenario!!.recreate(); settle(800)
        click("←"); await("Plan validé")
    }

    @Test fun recreation_pendant_dialogue_import() {
        launchActivity(); await("Mon jardin")
        click("📲 Importer un lien ou un code"); await("Collez un lien")
        scenario!!.recreate(); settle(800)
        await("Mon jardin") // ne plante pas ; le dialogue peut se refermer
    }
}

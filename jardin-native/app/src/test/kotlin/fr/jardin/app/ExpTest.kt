package fr.jardin.app
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class) @Config(qualifiers = "w411dp-h700dp")
class ExpA : UiTest() {
    @Test fun rect() { launchApp(); await("Mon jardin"); click("＋ Nouveau jardin"); await("Nom du jardin"); click("Terrain →"); click("▭ Je connais les dimensions"); await("Terrain rectangulaire") }
}

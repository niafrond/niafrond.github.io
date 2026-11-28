package fr.jardin.app

import android.app.Application
import android.os.Looper
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import fr.jardin.app.ui.JardinTheme
import fr.jardin.core.Garden
import fr.jardin.core.app.WizardSteps
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.robolectric.Shadows
import java.io.File
import java.nio.file.Files
import java.time.Duration

/** Fausses implémentations des écrans WebView / OpenGL (indisponibles sur la JVM) : elles tracent leurs appels. */
object FakeHosts {
    /** `fallback` : le moteur web « échoue » aussitôt (rendu Compose) ; `web` : écran factice avec boutons de pont. */
    @Volatile var renderMode = "fallback"
    val log = java.util.Collections.synchronizedList(mutableListOf<String>())

    val screens = HostScreens(
        renderWeb = { _, onValidated, onBack, onPdf, on3d, onAdvice, onFallback ->
            if (renderMode == "fallback") LaunchedEffect(Unit) { log += "renderWeb:fallback"; onFallback("moteur web indisponible (test)") }
            else Column {
                Text("FAKE-RENDER-WEB")
                Button({ onValidated("2026-01-01T00:00:00Z") }) { Text("fake-valider") }
                Button({ onBack() }) { Text("fake-retour") }
                Button({ onPdf() }) { Text("fake-pdf") }
                Button({ on3d() }) { Text("fake-3d") }
                Button({ onAdvice() }) { Text("fake-conseils") }
            }
        },
        garden3d = { _, onClose -> Column { Text("FAKE-3D"); Button({ onClose() }) { Text("fake-fermer-3d") } } },
        webEditor = { g, step, onChange, onClose, onStep ->
            Column {
                Text("FAKE-EDITOR:$step")
                Button({ onChange { it.copy(name = it.name + "!") } }) { Text("fake-modifier") }
                Button({ onStep("zones") }) { Text("fake-etape-zones") }
                Button({ onClose(null) }) { Text("fake-fermer-editeur") }
                Button({ onClose("advice") }) { Text("fake-editeur-conseils") }
            }
        },
        qr = { text, _, _ -> Text("FAKE-QR:${text.length}") },
    )
}

/** Socle des tests d'interface : container en répertoire temporaire, WorkManager de test, écrans web factices. */
abstract class UiBase {
    abstract val rule: androidx.compose.ui.test.junit4.ComposeTestRule
    lateinit var dir: File
    lateinit var app: Application
    private var savedHosts: HostScreens = HostScreens.default

    @Before fun setUpBase() = prepare()
    @After fun tearDownBase() = cleanup()

    fun prepare() {
        app = ApplicationProvider.getApplicationContext()
        dir = Files.createTempDirectory("jardin-ui").toFile()
        AppContainer.install(AppContainer(dir))
        WorkManagerTestInitHelper.initializeTestWorkManager(app, Configuration.Builder().build())
        savedHosts = HostScreens.default
        HostScreens.default = FakeHosts.screens
        FakeHosts.renderMode = "fallback"; FakeHosts.log.clear()
        fr.jardin.app.link.IncomingLink.consume()
    }

    fun cleanup() {
        HostScreens.default = savedHosts
        AppContainer.install(null)
        dir.deleteRecursively()
    }

    val container get() = AppContainer.get(app)
    fun gardens(): List<Garden> = container.gardens.list()

    /** Laisse tourner composition, coroutines, I/O (threads réels) et délais d'enregistrement (400 ms). */
    fun settle(ms: Long = 600) {
        repeat(6) {
            rule.waitForIdle()
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms / 6))
            Thread.sleep(15)
        }
        rule.waitForIdle()
    }

    fun text(t: String, substring: Boolean = false): SemanticsNodeInteraction = rule.onNodeWithText(t, substring = substring)
    fun has(t: String, substring: Boolean = true) = rule.onAllNodesWithText(t, substring = substring).fetchSemanticsNodes().isNotEmpty()
    fun tap(n: SemanticsNodeInteraction) { try { n.performScrollTo() } catch (_: AssertionError) { }; n.performClick(); settle() }
    /** Premier nœud cliquable portant ce texte (les titres et libellés non cliquables homonymes sont ignorés). */
    fun clickable(t: String, substring: Boolean = false): SemanticsNodeInteraction {
        val all = rule.onAllNodes(hasText(t, substring = substring) and hasClickAction())
        return if (all.fetchSemanticsNodes().isNotEmpty()) all[0] else text(t, substring)
    }
    fun click(t: String, substring: Boolean = false) = tap(clickable(t, substring))
    fun clickFirst(t: String) = tap(rule.onAllNodesWithText(t)[0])
    /** Attend (en laissant tourner I/O et boucle principale) qu'un texte apparaisse. */
    fun await(t: String, substring: Boolean = true, tries: Int = 40) {
        repeat(tries) { if (has(t, substring)) return; settle(150) }
        throw AssertionError("Texte « $t » introuvable ; écran : ${screenText().take(1500)}")
    }
    fun screenText(): String = rule.onAllNodes(androidx.compose.ui.test.isRoot(), useUnmergedTree = true).fetchSemanticsNodes().joinToString { dump(it) }
    private fun dump(n: androidx.compose.ui.semantics.SemanticsNode): String {
        val t = n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString("") { it.text }
        return (if (t != null) "$t | " else "") + n.children.joinToString("") { dump(it) }
    }
    /** Saute à une étape par le sélecteur « n/9 · Étape ▾ » de l'en-tête. */
    fun gotoStep(label: String) {
        tap(rule.onNode(hasClickAction() and SemanticsMatcher("sélecteur d'étapes") { n ->
            n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString("") { it.text }?.let { it.contains("/9 · ") && it.endsWith("▾") } == true
        }))
        click("/9 · $label", substring = true)
    }
    fun stepLabels() = WizardSteps.all.map { it.label }
}

/** Tests sur un contenu Compose posé directement (sans MainActivity). */
abstract class UiTest : UiBase() {
    @get:Rule val contentRule: ComposeContentTestRule = createComposeRule()
    override val rule: androidx.compose.ui.test.junit4.ComposeTestRule get() = contentRule
    fun launchApp() { contentRule.setContent { CompositionLocalProvider(LocalHostScreens provides HostScreens.default) { JardinTheme { JardinApp() } } }; settle() }
}

/** Tests sur la vraie `MainActivity` (recréation, rotation) : écrans web factices injectés par [HostScreens.default]. */
abstract class ActivityUiTest : UiBase() {
    @get:Rule override val rule = androidx.compose.ui.test.junit4.createEmptyComposeRule()
    var scenario: androidx.test.core.app.ActivityScenario<MainActivity>? = null
    fun launchActivity() { scenario = androidx.test.core.app.ActivityScenario.launch(MainActivity::class.java); settle() }
    @After fun closeScenario() { scenario?.close() }
}

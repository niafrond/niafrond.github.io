package fr.jardin.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.jardin.core.Garden

/**
 * Écrans adossés à une WebView, à OpenGL ou à des capteurs : point d'injection minimal. En production, [Real] (WebView) ;
 * les tests d'interface sur la JVM (Robolectric, sans WebView ni GL) y substituent de fausses implémentations via [default].
 */
class HostScreens(
    val renderWeb: @Composable (garden: Garden, onValidated: (String?) -> Unit, onBack: () -> Unit, onPdf: () -> Unit, on3d: () -> Unit, onAdvice: () -> Unit, onFallback: (String) -> Unit) -> Unit,
    val garden3d: @Composable (garden: Garden, onClose: () -> Unit) -> Unit,
    val webEditor: @Composable (garden: Garden, step: String, onChange: ((Garden) -> Garden) -> Unit, onClose: (String?) -> Unit, onStep: (String) -> Unit) -> Unit,
    val qr: @Composable (text: String, modifier: Modifier, size: Dp) -> Unit,
) {
    companion object {
        val Real = HostScreens(
            renderWeb = { g, v, b, p, d3, a, f -> fr.jardin.app.web.RenderWebScreen(g, v, b, p, d3, a, f) },
            garden3d = { g, c -> fr.jardin.app.gl.Garden3DWebScreen(g, c) },
            webEditor = { g, s, ch, c, st -> fr.jardin.app.web.WebEditorScreen(g, s, ch, c, st) },
            qr = { t, m, s -> fr.jardin.app.web.QrCodeView(t, m, s) },
        )
        /** Implémentation active (les tests la remplacent, puis la restaurent). */
        @Volatile var default: HostScreens = Real
    }
}

val LocalHostScreens = staticCompositionLocalOf { HostScreens.default }

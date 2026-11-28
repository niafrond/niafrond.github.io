package fr.jardin.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import fr.jardin.app.ui.HomeScreen
import fr.jardin.app.ui.WizardScreen

private const val ROUTE_HOME = "home"
private const val ROUTE_GARDEN = "garden/{id}"

/** Routes ajoutées par le lot « sorties natives » : les autres écrans y naviguent (`nav.navigate("pdf-export/$id")`, etc.). */
const val ROUTE_PDF = "pdf"
const val ROUTE_PDF_EXPORT = "pdf-export/{id}"
const val ROUTE_NOTIF_SETTINGS = "settings/notifications"
fun pdfExportRoute(gardenId: String) = "pdf-export/$gardenId"

/** Navigation : accueil → assistant (les étapes sont gérées dans l'assistant). */
@Composable
fun JardinApp() {
    val nav = rememberNavController()
    val openPdf by fr.jardin.app.link.IncomingLink.openPdf.collectAsState()
    androidx.compose.runtime.LaunchedEffect(openPdf) { if (openPdf) { nav.navigate(ROUTE_PDF) { launchSingleTop = true }; fr.jardin.app.link.IncomingLink.openPdfHandled() } }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
        // bandeau global « PDF en cours / prêt » (visible sur tous les écrans tant que le PDF n'est pas supprimé)
        val pdfState by fr.jardin.app.pdf.PdfJob.state.collectAsState()
        if (pdfState !is fr.jardin.app.pdf.PdfJobState.Idle && nav.currentBackStackEntryAsState().value?.destination?.route != ROUTE_PDF)
            fr.jardin.app.pdf.PdfStatusCard(Modifier.statusBarsPadding().padding(8.dp), compact = true)
        Box(Modifier.weight(1f)) {
        NavHost(navController = nav, startDestination = ROUTE_HOME) {
            composable(ROUTE_HOME) {
                Box {
                    HomeScreen(onOpen = { id -> nav.navigate("garden/$id") }, onPdf = { id -> nav.navigate(pdfExportRoute(id)) })
                    TextButton(onClick = { nav.navigate(ROUTE_NOTIF_SETTINGS) }, modifier = Modifier.align(Alignment.BottomStart).navigationBarsPadding()) { Text("🔔 Notifications") }
                }
            }
            composable(ROUTE_PDF) { fr.jardin.app.pdf.PdfDownloadScreen(onBack = { nav.popBackStack() }) }
            composable(ROUTE_NOTIF_SETTINGS) { fr.jardin.app.notif.NotificationSettingsScreen(onBack = { nav.popBackStack() }) }
            composable(ROUTE_PDF_EXPORT, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                Box(Modifier.fillMaxSize()) {
                    fr.jardin.app.pdf.PdfExportDialog(gardenId = entry.arguments?.getString("id") ?: "", onDismiss = { nav.popBackStack() })
                }
            }
            composable(ROUTE_GARDEN, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                val id = entry.arguments?.getString("id") ?: ""
                WizardScreen(gardenId = id, onBack = { nav.popBackStack() }, onPdf = { gid -> nav.navigate(pdfExportRoute(gid)) })
            }
        }
        // lien profond jardin://import/<code> ou lien du site : aperçu puis import
        fr.jardin.app.link.ImportLinkHost(onImported = { id -> nav.navigate("garden/$id") })
        }
        }
    }
}

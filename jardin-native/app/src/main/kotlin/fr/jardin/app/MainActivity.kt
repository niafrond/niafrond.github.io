package fr.jardin.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import fr.jardin.app.ui.JardinTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fr.jardin.app.link.IncomingLink.handle(intent); fr.jardin.app.link.IncomingLink.handleOpenPdf(intent)
        fr.jardin.app.pdf.PdfJob.restore(this)
        fr.jardin.app.notif.WateringScheduler.enqueue(this) // reprogramme les rappels d'arrosage au démarrage
        setContent { JardinTheme { JardinApp() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        fr.jardin.app.link.IncomingLink.handle(intent); fr.jardin.app.link.IncomingLink.handleOpenPdf(intent)
        fr.jardin.app.pdf.PdfJob.restore(this)
    }
}

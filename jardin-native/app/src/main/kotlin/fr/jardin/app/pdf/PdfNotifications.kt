package fr.jardin.app.pdf

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import fr.jardin.app.MainActivity
import fr.jardin.core.app.NotificationPlanner

object PdfNotifications {
    const val CHANNEL_PROGRESS = "pdf_progress"
    const val CHANNEL_DONE = "pdf_done"
    const val ID_PROGRESS = 4242
    const val ID_DONE = NotificationPlanner.PDF_NOTIFICATION_ID
    const val EXTRA_OPEN_PDF = "fr.jardin.OPEN_PDF"

    fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_PROGRESS, "Génération du PDF", NotificationManager.IMPORTANCE_LOW).apply { description = "Progression de la création du PDF du jardin" })
        nm.createNotificationChannel(NotificationChannel(CHANNEL_DONE, "PDF prêt", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Prévient quand le PDF du jardin est prêt" })
    }

    fun canNotify(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun openPdfIntent(ctx: Context): PendingIntent = PendingIntent.getActivity(ctx, 1,
        Intent(ctx, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP; putExtra(EXTRA_OPEN_PDF, true) },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun progress(ctx: Context, title: String, percent: Int, label: String, cancel: PendingIntent): Notification =
        NotificationCompat.Builder(ctx, CHANNEL_PROGRESS).setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle(title).setContentText(label)
            .setProgress(100, percent, false).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(openPdfIntent(ctx))
            .addAction(0, "Annuler", cancel).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE).build()

    fun ready(ctx: Context) {
        if (!canNotify(ctx)) return
        ensureChannels(ctx)
        val n = NotificationCompat.Builder(ctx, CHANNEL_DONE).setSmallIcon(android.R.drawable.stat_sys_download_done).setContentTitle("Jardin : le PDF est prêt")
            .setContentText("Touchez pour le télécharger ou le partager.").setAutoCancel(true).setContentIntent(openPdfIntent(ctx)).build()
        ctx.getSystemService(NotificationManager::class.java).notify(ID_DONE, n)
    }

    fun failed(ctx: Context, message: String) {
        if (!canNotify(ctx)) return
        ensureChannels(ctx)
        val n = NotificationCompat.Builder(ctx, CHANNEL_DONE).setSmallIcon(android.R.drawable.stat_notify_error).setContentTitle("Jardin : PDF impossible")
            .setContentText(message).setStyle(NotificationCompat.BigTextStyle().bigText(message)).setAutoCancel(true).setContentIntent(openPdfIntent(ctx)).build()
        ctx.getSystemService(NotificationManager::class.java).notify(ID_DONE, n)
    }

    fun clearReady(ctx: Context) { ctx.getSystemService(NotificationManager::class.java).cancel(ID_DONE) }
}

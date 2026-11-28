package fr.jardin.app.pdf

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.ServiceCompat
import fr.jardin.app.AppContainer
import fr.jardin.core.pdf.*
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Service de premier plan (type dataSync) : génère le PDF même app fermée, avec notification de progression annulable.
 * À la fin : fichier dans `filesDir/pdf/`, notification « Jardin : le PDF est prêt » (tap = écran de téléchargement).
 */
class PdfGenerationService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val cancelled = AtomicBoolean(false)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) { cancelled.set(true); return START_NOT_STICKY }
        if (job?.isActive == true) return START_NOT_STICKY
        val gardenId = intent?.getStringExtra(EXTRA_GARDEN_ID) ?: run { stopSelf(); return START_NOT_STICKY }
        val opts = PdfOptions.fromJson(intent.getStringExtra(EXTRA_OPTIONS))
        cancelled.set(false)
        PdfJob.lastGardenId = gardenId; PdfJob.lastOptions = opts.toJson()
        PdfNotifications.ensureChannels(this)
        val cancelPi = PendingIntent.getService(this, 2, Intent(this, PdfGenerationService::class.java).setAction(ACTION_CANCEL), PendingIntent.FLAG_IMMUTABLE)
        ServiceCompat.startForeground(this, PdfNotifications.ID_PROGRESS, PdfNotifications.progress(this, "Création du PDF du jardin", 0, "Préparation…", cancelPi), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        PdfNotifications.clearReady(this)
        job = scope.launch { run(gardenId, opts, cancelPi) }
        return START_NOT_STICKY
    }

    private suspend fun run(gardenId: String, opts: PdfOptions, cancelPi: PendingIntent) {
        val ctx = applicationContext
        val container = AppContainer.get(ctx)
        val nm = getSystemService(android.app.NotificationManager::class.java)
        var name = ""
        try {
            val garden = container.gardens.load(gardenId) ?: throw IllegalStateException("Jardin introuvable.")
            name = garden.name
            var lastPct = -1
            fun report(label: String, pct: Int) {
                PdfJob.set(PdfJobState.Running(name, pct, label))
                if (pct != lastPct) { lastPct = pct; nm.notify(PdfNotifications.ID_PROGRESS, PdfNotifications.progress(ctx, "PDF de « $name »", pct, label, cancelPi)) }
            }
            report("Préparation…", 0)
            // 1) moteur web (vrais calques, signets, liens, vues isométriques) dans une WebView hors écran ; 2) repli : générateur Kotlin
            PdfJob.dir(ctx).listFiles()?.forEach { it.delete() }
            val webOut = withContext(Dispatchers.IO) { PdfJob.file(ctx, "jardin-web.pdf") }
            when (val o = PdfWebRunner.run(ctx, garden, opts, webOut, { cancelled.get() }, { pct, label -> report(label, pct) })) {
                is WebPdfOutcome.Success -> {
                    val finalFile = PdfJob.file(ctx, fr.jardin.core.web.WebPdf.pdfFileName(o.webName))
                    if (finalFile != o.file) { finalFile.delete(); o.file.renameTo(finalFile) }
                    PdfJob.markReady(ctx, name, if (finalFile.isFile) finalFile else o.file)
                    PdfNotifications.ready(ctx)
                    return
                }
                WebPdfOutcome.Cancelled -> throw PdfCancelled()
                is WebPdfOutcome.Failed -> report(fr.jardin.core.web.WebPdf.fallbackLabel(o.reason), 0)
            }
            val photos = if (opts.photos) loadPhotos(garden) else null
            val env = PdfEnv(
                plans = ScenePlanSource(), photos = photos, isCancelled = { cancelled.get() },
                onProgress = { p -> report(p.label, (p.percent * 85) / 100) }, appVersion = fr.jardin.core.CORE_VERSION,
            )
            val spec = withContext(Dispatchers.Default) { PdfContent.build(garden, opts, env) }
            report("Écriture du fichier PDF…", 90)
            PdfJob.dir(ctx).listFiles()?.forEach { it.delete() }
            val out = PdfJob.file(ctx, spec.filename)
            withContext(Dispatchers.IO) { AndroidPdfWriter.write(spec, out, { cancelled.get() }) { i, n -> report("Page $i/$n…", 90 + (i * 10) / n) } }
            PdfJob.markReady(ctx, name, out)
            PdfNotifications.ready(ctx)
        } catch (e: PdfCancelled) {
            PdfJob.dir(ctx).listFiles()?.forEach { it.delete() }; PdfJob.set(PdfJobState.Idle)
        } catch (e: CancellationException) { throw e
        } catch (e: Throwable) {
            val msg = "La génération du PDF a échoué (${e.message ?: e.javaClass.simpleName}). Réessayez en mode simplifié."
            PdfJob.set(PdfJobState.Failed(msg)); PdfNotifications.failed(ctx, msg)
        } finally {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    /** Photos d'essences déjà en cache ou téléchargées (miniatures JPEG), repli sur pastille si indisponible. */
    private suspend fun loadPhotos(garden: fr.jardin.core.Garden): PlantPhotoSource {
        val repo = fr.jardin.app.photos.PhotoRepo.get(applicationContext)
        val map = HashMap<String, PlantPhotoData>()
        val ids = garden.zones.flatMap { z -> z.plantings.map { it.plantId } }.distinct()
        coroutineScope {
            ids.map { id ->
                async(Dispatchers.IO) {
                    val plant = fr.jardin.core.Catalog.getPlant(id) ?: return@async
                    if (cancelled.get()) return@async
                    val ph = withTimeoutOrNull(12000) { repo.photo(plant) } ?: return@async
                    val bytes = withTimeoutOrNull(15000) { repo.imageBytes(ph.medium) } ?: return@async
                    val b = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, b)
                    if (b.outWidth > 0) synchronized(map) { map[id] = PlantPhotoData(bytes, b.outWidth, b.outHeight, ph.page) }
                }
            }.awaitAll()
        }
        return PlantPhotoSource { map[it] }
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    companion object {
        const val ACTION_CANCEL = "fr.jardin.pdf.CANCEL"
        const val EXTRA_GARDEN_ID = "gardenId"
        const val EXTRA_OPTIONS = "options"

        fun start(ctx: Context, gardenId: String, opts: PdfOptions) {
            ctx.startForegroundService(Intent(ctx, PdfGenerationService::class.java).putExtra(EXTRA_GARDEN_ID, gardenId).putExtra(EXTRA_OPTIONS, opts.toJson()))
        }
        fun cancel(ctx: Context) { ctx.startService(Intent(ctx, PdfGenerationService::class.java).setAction(ACTION_CANCEL)) }
    }
}

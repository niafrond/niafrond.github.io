package io.github.niafrond.allegevideos;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.MediaStore;
import android.util.Log;

import androidx.annotation.OptIn;
import androidx.annotation.RequiresApi;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.effect.Presentation;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.DefaultEncoderFactory;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.ProgressHolder;
import androidx.media3.transformer.Transformer;
import androidx.media3.transformer.VideoEncoderSettings;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Compresse la file d'attente, une vidéo à la fois, au premier plan pour que
 * le travail continue écran éteint ou application quittée.
 * Tout l'état statique est lu et modifié sur le thread principal.
 */
@OptIn(markerClass = UnstableApi.class)
public class CompressService extends Service {
    interface Listener {
        void onJob(Job job);
        void onFinished();
    }

    static final String FOLDER = Environment.DIRECTORY_MOVIES + "/Allège vidéos";
    private static final String TAG = "AllegeVideos";
    private static final String CHANNEL = "compression";
    private static final int NOTIF_RUN = 1, NOTIF_DONE = 2;

    static final List<Job> jobs = new ArrayList<>();
    static Listener listener;
    static boolean running;
    static long startedAt;
    private static CompressService instance;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private PowerManager.WakeLock wakeLock;
    private Transformer transformer;
    private Job current;
    private File temp;

    static void start(Context context, List<Job> list) {
        ContextCompat.startForegroundService(context, new Intent(context, CompressService.class));
        jobs.clear();
        jobs.addAll(list);
        running = true;
        startedAt = System.currentTimeMillis();
    }

    static void cancel() {
        if (instance != null) instance.cancelAll(null);
    }

    /** Un encodeur HEVC matériel existe-t-il ? Le logiciel serait bien trop lent. */
    static boolean hasHevc() {
        for (MediaCodecInfo info : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
            if (!info.isEncoder() || !info.isHardwareAccelerated()) continue;
            for (String type : info.getSupportedTypes()) {
                if (type.equalsIgnoreCase(MimeTypes.VIDEO_H265)) return true;
            }
        }
        return false;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        NotificationChannel channel =
                new NotificationChannel(CHANNEL, "Compression", NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
        wakeLock = getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "allegevideos:compression");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        int type = Build.VERSION.SDK_INT >= 35
                ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
                : ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC;
        // Pas ServiceCompat : il efface le type mediaProcessing, ce qui fait planter Android 15.
        startForeground(NOTIF_RUN, progressNotification(), type);
        getSystemService(NotificationManager.class).cancel(NOTIF_DONE);
        if (!wakeLock.isHeld()) wakeLock.acquire(6 * 60 * 60 * 1000L);
        if (current == null) next();
        return START_NOT_STICKY;
    }

    /** Android 15 limite ce type de service à 6 h par jour. */
    @RequiresApi(35)
    @Override
    public void onTimeout(int startId, int fgsType) {
        cancelAll("Limite de temps d’Android atteinte. Relancez plus tard.");
    }

    @Override
    public void onDestroy() {
        if (transformer != null) transformer.cancel();
        main.removeCallbacksAndMessages(null);
        io.shutdown();
        if (wakeLock.isHeld()) wakeLock.release();
        instance = null;
        super.onDestroy();
    }

    // ── File d'attente ──

    private void next() {
        current = null;
        for (Job j : jobs) {
            if (j.status.equals(Job.WAITING)) {
                current = j;
                break;
            }
        }
        if (current == null) finish();
        else run(current);
    }

    private void finish() {
        running = false;
        if (listener != null) listener.onFinished();
        int done = 0;
        for (Job j : jobs) if (j.status.equals(Job.DONE)) done++;
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
        if (done > 0) {
            getSystemService(NotificationManager.class).notify(NOTIF_DONE, notification()
                    .setContentTitle("Compression terminée")
                    .setContentText(done + (done > 1 ? " vidéos enregistrées" : " vidéo enregistrée"))
                    .setAutoCancel(true).build());
        }
        stopSelf();
    }

    private void update(Job job, String status) {
        job.status = status;
        if (listener != null) listener.onJob(job);
        if (running) getSystemService(NotificationManager.class).notify(NOTIF_RUN, progressNotification());
    }

    private void fail(Job job, String message) {
        job.error = message;
        update(job, Job.ERROR);
        deleteTemp();
        next();
    }

    private void cancelAll(String reason) {
        for (Job j : jobs) {
            if (j.status.equals(Job.WAITING) || j.status.equals(Job.RUNNING)) {
                j.error = reason;
                update(j, reason == null ? Job.CANCELLED : Job.ERROR);
            }
        }
        // Un enregistrement en cours se termine : la vidéo est déjà compressée.
        if (current != null && current.status.equals(Job.SAVING)) return;
        if (transformer != null) {
            transformer.cancel();
            transformer = null;
        }
        main.removeCallbacksAndMessages(null);
        deleteTemp();
        next();
    }

    // ── Compression ──

    private void run(Job job) {
        temp = new File(getCacheDir(), "compression.mp4");
        deleteTemp();
        // Le fichier existe deux fois pendant l'enregistrement final.
        if (getCacheDir().getUsableSpace() < job.target * 2.3 + 50_000_000L) {
            fail(job, "Espace libre insuffisant sur le téléphone.");
            return;
        }
        update(job, Job.RUNNING);

        VideoEncoderSettings settings = new VideoEncoderSettings.Builder().setBitrate(job.bitrate).build();
        transformer = new Transformer.Builder(this)
                .setVideoMimeType(hasHevc() ? MimeTypes.VIDEO_H265 : MimeTypes.VIDEO_H264)
                .setEncoderFactory(new DefaultEncoderFactory.Builder(this)
                        .setRequestedVideoEncoderSettings(settings).build())
                .addListener(new Transformer.Listener() {
                    @Override
                    public void onCompleted(Composition composition, ExportResult result) {
                        transformer = null;
                        save(job, result.approximateDurationMs);
                    }

                    @Override
                    public void onError(Composition composition, ExportResult result, ExportException e) {
                        transformer = null;
                        Log.e(TAG, "Compression impossible : " + e.getErrorCodeName(), e);
                        fail(job, message(e));
                    }
                })
                .build();

        EditedMediaItem.Builder item = new EditedMediaItem.Builder(MediaItem.fromUri(job.uri));
        if (job.height > 0) {
            item.setEffects(new Effects(Collections.emptyList(),
                    Collections.singletonList(Presentation.createForHeight(job.height))));
        }
        try {
            transformer.start(item.build(), temp.getPath());
        } catch (RuntimeException e) {
            Log.e(TAG, "Démarrage impossible", e);
            transformer = null;
            fail(job, "Cette vidéo ne peut pas être compressée.");
            return;
        }
        main.postDelayed(this::poll, 500);
    }

    private void poll() {
        if (transformer == null || current == null) return;
        ProgressHolder holder = new ProgressHolder();
        if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE
                && holder.progress != current.progress) {
            current.progress = holder.progress;
            update(current, Job.RUNNING);
        }
        main.postDelayed(this::poll, 500);
    }

    private static String message(ExportException e) {
        switch (e.errorCode) {
            case ExportException.ERROR_CODE_IO_FILE_NOT_FOUND:
            case ExportException.ERROR_CODE_IO_NO_PERMISSION:
                return "Vidéo introuvable ou inaccessible.";
            case ExportException.ERROR_CODE_DECODER_INIT_FAILED:
            case ExportException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED:
                return "Format non pris en charge par ce téléphone.";
            default:
                return "Échec de la compression.";
        }
    }

    private void save(Job job, long outDurationMs) {
        File file = temp;
        long size = file.length();
        // Une copie tronquée ne doit jamais passer pour une réussite.
        if (size == 0 || outDurationMs < job.duration * 1000 * 0.97 - 1000) {
            fail(job, "Résultat incomplet, rien n’a été enregistré.");
            return;
        }
        if (size >= job.size) {
            deleteTemp();
            update(job, Job.USELESS);
            next();
            return;
        }
        update(job, Job.SAVING);
        io.execute(() -> {
            Uri saved = null;
            try {
                if (job.date > 0) Mp4Dates.set(file, job.date);
                saved = publish(file, job);
            } catch (IOException | RuntimeException e) {
                Log.e(TAG, "Enregistrement impossible", e);
            }
            Uri out = saved;
            main.post(() -> {
                if (out == null) {
                    fail(job, "Enregistrement impossible.");
                    return;
                }
                deleteTemp();
                job.out = out;
                job.outSize = size;
                job.progress = 100;
                History.add(this, job);
                update(job, Job.DONE);
                next();
            });
        });
    }

    private Uri publish(File file, Job job) throws IOException {
        ContentResolver resolver = getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.Video.Media.DISPLAY_NAME, job.name.replaceFirst("\\.[^.]{1,5}$", "") + History.SUFFIX + ".mp4");
        values.put(MediaStore.Video.Media.MIME_TYPE, MimeTypes.VIDEO_MP4);
        values.put(MediaStore.Video.Media.RELATIVE_PATH, FOLDER);
        if (job.date > 0) values.put(MediaStore.Video.Media.DATE_TAKEN, job.date);
        values.put(MediaStore.Video.Media.IS_PENDING, 1);
        Uri uri = resolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values);
        if (uri == null) throw new IOException("MediaStore a refusé la vidéo");
        try {
            try (InputStream in = new FileInputStream(file); OutputStream os = resolver.openOutputStream(uri)) {
                if (os == null) throw new IOException("Écriture refusée");
                byte[] buffer = new byte[1 << 18];
                for (int n; (n = in.read(buffer)) > 0; ) os.write(buffer, 0, n);
            }
            ContentValues ready = new ContentValues();
            ready.put(MediaStore.Video.Media.IS_PENDING, 0);
            resolver.update(uri, ready, null, null);
            return uri;
        } catch (IOException | RuntimeException e) {
            resolver.delete(uri, null, null);
            throw e;
        }
    }

    private void deleteTemp() {
        if (temp != null && temp.exists() && !temp.delete()) Log.w(TAG, "Fichier temporaire non supprimé");
    }

    // ── Notifications ──

    private NotificationCompat.Builder notification() {
        Intent open = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return new NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_video)
                .setColor(0xFF5B3DF5)
                .setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE));
    }

    private Notification progressNotification() {
        int index = current == null ? 1 : jobs.indexOf(current) + 1;
        int progress = current == null ? 0 : current.progress;
        return notification()
                .setContentTitle("Compression " + index + " sur " + Math.max(1, jobs.size()))
                .setContentText(current == null ? null : current.name)
                .setProgress(100, progress, progress == 0)
                .setOngoing(true).setOnlyAlertOnce(true).build();
    }
}

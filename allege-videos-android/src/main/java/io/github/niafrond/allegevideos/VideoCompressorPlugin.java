package io.github.niafrond.allegevideos;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.UriPermission;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.util.Base64;
import android.util.Log;
import android.util.Size;

import androidx.activity.result.ActivityResult;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import org.json.JSONException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Pont entre l'interface (allege-videos/native.js) et CompressService. */
@CapacitorPlugin(name = "VideoCompressor", permissions = {
        @Permission(strings = { Manifest.permission.POST_NOTIFICATIONS }, alias = "notifications")
})
public class VideoCompressorPlugin extends Plugin implements CompressService.Listener {
    private static final String TAG = "AllegeVideos";
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    @Override
    public void load() {
        getActivity().runOnUiThread(() -> {
            CompressService.listener = this;
            if (!CompressService.running) releaseOldPermissions();
        });
    }

    @Override
    protected void handleOnDestroy() {
        if (CompressService.listener == this) CompressService.listener = null;
        io.shutdown();
    }

    /** Android limite le nombre d'accès durables : on rend ceux des sessions passées. */
    private void releaseOldPermissions() {
        ContentResolver resolver = getContext().getContentResolver();
        for (UriPermission p : resolver.getPersistedUriPermissions()) {
            resolver.releasePersistableUriPermission(p.getUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
    }

    @Override
    public void onJob(Job job) {
        notifyListeners("job", job.toJson());
    }

    @Override
    public void onFinished() {
        notifyListeners("finished", new JSObject());
    }

    @PluginMethod
    public void info(PluginCall call) {
        call.resolve(new JSObject().put("hevc", CompressService.hasHevc()));
    }

    @PluginMethod
    public void state(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            JSArray list = new JSArray();
            for (Job j : CompressService.jobs) list.put(j.toJson());
            JSObject o = new JSObject();
            o.put("running", CompressService.running);
            o.put("startedAt", CompressService.startedAt);
            o.put("jobs", list);
            call.resolve(o);
        });
    }

    // ── Choix des vidéos ──

    @PluginMethod
    public void pick(PluginCall call) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("video/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(call, intent, "picked");
        } catch (ActivityNotFoundException e) {
            call.reject("Aucun sélecteur de fichiers sur ce téléphone.");
        }
    }

    @ActivityCallback
    private void picked(PluginCall call, ActivityResult result) {
        if (call == null) return;
        Intent data = result.getData();
        List<Uri> uris = new ArrayList<>();
        if (result.getResultCode() == Activity.RESULT_OK && data != null) {
            ClipData clip = data.getClipData();
            if (clip != null) {
                for (int i = 0; i < clip.getItemCount(); i++) uris.add(clip.getItemAt(i).getUri());
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }
        }
        io.execute(() -> {
            int failed = 0;
            for (Uri uri : uris) {
                try {
                    getContext().getContentResolver()
                            .takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (SecurityException e) {
                    Log.w(TAG, "Accès durable refusé, accès de session utilisé");
                }
                try {
                    notifyListeners("video", describe(getContext(), uri));
                } catch (IOException | RuntimeException e) {
                    Log.w(TAG, "Vidéo illisible", e);
                    failed++;
                }
            }
            JSObject o = new JSObject();
            o.put("count", uris.size() - failed);
            o.put("failed", failed);
            call.resolve(o);
        });
    }

    static JSObject describe(Context context, Uri uri) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        String name = "Vidéo.mp4";
        long size = 0, modified = 0;
        try (Cursor c = resolver.query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (i >= 0 && !c.isNull(i)) name = c.getString(i);
                i = c.getColumnIndex(OpenableColumns.SIZE);
                if (i >= 0) size = c.getLong(i);
                i = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED);
                if (i >= 0) modified = c.getLong(i);
            }
        }
        if (size <= 0) {
            try (android.content.res.AssetFileDescriptor fd = resolver.openAssetFileDescriptor(uri, "r")) {
                if (fd != null) size = fd.getLength();
            }
        }

        JSObject o = new JSObject();
        double duration, fps = 0;
        Bitmap thumb = null;
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(context, uri);
            duration = number(r, MediaMetadataRetriever.METADATA_KEY_DURATION) / 1000.0;
            long width = number(r, MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            long height = number(r, MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            boolean turned = number(r, MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0;
            if (duration <= 0 || width <= 0 || height <= 0 || size <= 0) throw new IOException("Vidéo sans image");
            o.put("width", turned ? height : width);
            o.put("height", turned ? width : height);
            fps = number(r, MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT) / duration;
            long date = parseDate(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE));
            o.put("date", date > 0 ? date : modified);
            try {
                thumb = resolver.loadThumbnail(uri, new Size(192, 192), null);
            } catch (IOException | RuntimeException e) {
                thumb = r.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 192, 192);
            }
        } finally {
            r.release();
        }

        long audioBps = 0;
        String codec = "";
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(context, uri, null);
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = String.valueOf(f.getString(MediaFormat.KEY_MIME));
                if (mime.startsWith("audio/") && audioBps == 0) {
                    audioBps = f.containsKey(MediaFormat.KEY_BIT_RATE) ? f.getInteger(MediaFormat.KEY_BIT_RATE) : 128_000;
                } else if (mime.startsWith("video/") && codec.isEmpty()) {
                    codec = mime;
                    if (fps <= 0 && f.containsKey(MediaFormat.KEY_FRAME_RATE)) fps = f.getInteger(MediaFormat.KEY_FRAME_RATE);
                }
            }
        } finally {
            ex.release();
        }

        o.put("id", UUID.randomUUID().toString());
        o.put("uri", uri.toString());
        o.put("name", name);
        o.put("size", size);
        o.put("duration", duration);
        o.put("fps", fps);
        o.put("codec", codec);
        o.put("audioBps", audioBps);
        o.put("already", History.contains(context, name, size, duration));
        if (thumb != null) {
            ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
            thumb.compress(Bitmap.CompressFormat.JPEG, 75, jpeg);
            o.put("thumb", "data:image/jpeg;base64," + Base64.encodeToString(jpeg.toByteArray(), Base64.NO_WRAP));
        }
        return o;
    }

    private static long number(MediaMetadataRetriever r, int key) {
        String s = r.extractMetadata(key);
        try {
            return s == null ? 0 : Long.parseLong(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** « 20240612T101530.000Z » ; les dates absentes valent 1904 ou 1970 et sont ignorées. */
    static long parseDate(String s) {
        if (s == null) return 0;
        SimpleDateFormat f = new SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.ROOT);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        try {
            long t = f.parse(s).getTime();
            return t > 315_532_800_000L ? t : 0;
        } catch (ParseException e) {
            return 0;
        }
    }

    // ── Compression ──

    @PluginMethod
    public void start(PluginCall call) {
        // La notification de suivi est facultative : un refus n'empêche rien.
        if (Build.VERSION.SDK_INT >= 33 && getPermissionState("notifications") == PermissionState.PROMPT) {
            requestPermissionForAlias("notifications", call, "launch");
        } else {
            launch(call);
        }
    }

    @PermissionCallback
    private void launch(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            if (CompressService.running) {
                call.reject("Une compression est déjà en cours.");
                return;
            }
            try {
                JSArray array = call.getArray("jobs");
                List<Job> list = new ArrayList<>();
                for (int i = 0; i < array.length(); i++) list.add(Job.from(array.getJSONObject(i)));
                CompressService.start(getContext(), list);
                call.resolve();
            } catch (JSONException | RuntimeException e) {
                Log.e(TAG, "Démarrage impossible", e);
                call.reject("La compression n’a pas pu démarrer.");
            }
        });
    }

    @PluginMethod
    public void cancel(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            CompressService.cancel();
            call.resolve();
        });
    }

    @PluginMethod
    public void clear(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            if (!CompressService.running) CompressService.jobs.clear();
            call.resolve();
        });
    }

    @PluginMethod
    public void open(PluginCall call) {
        try {
            getActivity().startActivity(new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(Uri.parse(call.getString("uri")), "video/mp4")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            call.resolve();
        } catch (ActivityNotFoundException e) {
            call.reject("Aucune application pour lire cette vidéo.");
        }
    }
}

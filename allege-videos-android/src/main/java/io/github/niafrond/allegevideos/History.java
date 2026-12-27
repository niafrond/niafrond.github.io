package io.github.niafrond.allegevideos;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;

import java.util.regex.Pattern;

/** Mémoire des vidéos déjà allégées, reconnues par leur taille exacte : elles peuvent être renommées ou déplacées. */
final class History {
    static final String SUFFIX = "_allegee";
    private static final Pattern COPY = Pattern.compile(".*" + SUFFIX + "( ?\\(\\d+\\))?\\.mp4", Pattern.CASE_INSENSITIVE);

    private History() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("deja-allegees", Context.MODE_PRIVATE);
    }

    private static String source(long size, double duration) {
        return "original:" + size + ":" + Math.round(duration);
    }

    static void add(Context context, Job job) {
        prefs(context).edit()
                .putString(source(job.size, job.duration), job.out.toString())
                .putBoolean("copie:" + job.outSize, true)
                .apply();
    }

    /** Copie faite par l'application, ou original dont la copie existe encore. */
    static boolean contains(Context context, String name, long size, double duration) {
        SharedPreferences prefs = prefs(context);
        if (COPY.matcher(name).matches() || prefs.contains("copie:" + size)) return true;
        String copy = prefs.getString(source(size, duration), null);
        return copy != null && exists(context, Uri.parse(copy));
    }

    private static boolean exists(Context context, Uri uri) {
        try (Cursor c = context.getContentResolver()
                .query(uri, new String[] { MediaStore.MediaColumns._ID }, null, null, null)) {
            return c != null && c.moveToFirst();
        } catch (RuntimeException e) {
            return false;
        }
    }
}

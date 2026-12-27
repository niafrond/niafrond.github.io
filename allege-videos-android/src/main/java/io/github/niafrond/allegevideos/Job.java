package io.github.niafrond.allegevideos;

import android.net.Uri;

import com.getcapacitor.JSObject;

import org.json.JSONException;
import org.json.JSONObject;

/** Une vidéo à compresser. Modifié uniquement sur le thread principal. */
final class Job {
    static final String WAITING = "waiting", RUNNING = "running", SAVING = "saving",
            DONE = "done", USELESS = "useless", CANCELLED = "cancelled", ERROR = "error";

    final String id, name;
    final Uri uri;
    final long size, date, target;
    final double duration;
    /** Hauteur affichée voulue, 0 pour garder la définition d'origine. */
    final int height;
    final int bitrate;

    String status = WAITING;
    int progress;
    long outSize;
    Uri out;
    String error;

    Job(String id, String name, Uri uri, long size, long date, double duration, int height, int bitrate, long target) {
        this.id = id;
        this.name = name;
        this.uri = uri;
        this.size = size;
        this.date = date;
        this.duration = duration;
        this.height = height;
        this.bitrate = bitrate;
        this.target = target;
    }

    static Job from(JSONObject o) throws JSONException {
        return new Job(o.getString("id"), o.getString("name"), Uri.parse(o.getString("uri")), o.getLong("size"),
                o.optLong("date"), o.getDouble("duration"), o.optInt("height"), o.getInt("bitrate"), o.getLong("target"));
    }

    boolean isPending() {
        return status.equals(WAITING) || status.equals(RUNNING) || status.equals(SAVING);
    }

    JSObject toJson() {
        JSObject o = new JSObject();
        o.put("id", id);
        o.put("name", name);
        o.put("size", size);
        o.put("duration", duration);
        o.put("status", status);
        o.put("progress", progress);
        o.put("outSize", outSize);
        if (out != null) o.put("out", out.toString());
        if (error != null) o.put("error", error);
        return o;
    }
}

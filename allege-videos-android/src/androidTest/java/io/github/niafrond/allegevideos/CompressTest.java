package io.github.niafrond.allegevideos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.SystemClock;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.getcapacitor.JSObject;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Collections;

/** Compresse une vraie vidéo (sample.mp4, créée par la CI) puis relit la copie enregistrée. */
@RunWith(AndroidJUnit4.class)
public class CompressTest {
    private static final long DATE = 1718187330000L; // 2024-06-12 10:15:30 UTC, posée par ffmpeg

    @Test
    public void compresseEtEnregistre() throws Exception {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File source = new File(app.getFilesDir(), "sample.mp4");
        try (InputStream in = InstrumentationRegistry.getInstrumentation().getContext().getAssets().open("sample.mp4")) {
            Files.copy(in, source.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        long size = source.length();

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            JSObject info = VideoCompressorPlugin.describe(app, Uri.fromFile(source));
            // Fichier paysage 1280x720 : dimensions, durée, audio et date lus
            assertEquals(1280, info.getInt("width"));
            assertEquals(6, info.getDouble("duration"), 0.3);
            assertTrue(info.getLong("audioBps") > 0);
            assertEquals(DATE, info.getLong("date"));
            assertFalse(info.getBoolean("already"));

            Job job = new Job("1", "sample.mp4", Uri.fromFile(source), size, DATE, info.getDouble("duration"),
                    480, 800_000, 700_000);
            scenario.onActivity(a -> CompressService.start(a, Collections.singletonList(job)));

            long limit = SystemClock.elapsedRealtime() + 180_000;
            while (job.isPending() && SystemClock.elapsedRealtime() < limit) SystemClock.sleep(500);

            assertEquals(job.error, Job.DONE, job.status);
            assertNotNull(job.out);
            assertTrue("taille " + job.outSize + " / " + size, job.outSize < size / 2);
            assertEquals("original intact", size, source.length());

            MediaMetadataRetriever r = new MediaMetadataRetriever();
            r.setDataSource(app, job.out);
            assertEquals("yes", r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO));
            int w = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int h = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            assertEquals(480, Math.min(w, h));
            assertEquals(6000, Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)), 300);
            assertEquals(DATE, VideoCompressorPlugin.parseDate(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)));
            r.release();

            // Déjà allégées : la copie et son original, jusqu'à ce que la copie soit supprimée
            assertTrue(VideoCompressorPlugin.describe(app, job.out).getBoolean("already"));
            assertTrue(VideoCompressorPlugin.describe(app, Uri.fromFile(source)).getBoolean("already"));
            app.getContentResolver().delete(job.out, null, null);
            assertFalse(VideoCompressorPlugin.describe(app, Uri.fromFile(source)).getBoolean("already"));
        }
    }
}

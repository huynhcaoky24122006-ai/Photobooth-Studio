package com.example.photoboothstudio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.photoboothstudio.features.camera.face.EngineStateMachine;
import com.example.photoboothstudio.features.camera.face.FaceEffect;
import com.example.photoboothstudio.features.camera.face.FaceGeometry;
import com.example.photoboothstudio.features.camera.face.FaceLandmarkerConfig;
import com.example.photoboothstudio.features.camera.face.FaceLandmarkerEngine;
import com.example.photoboothstudio.features.camera.face.FaceMesh;
import com.example.photoboothstudio.features.camera.face.PhotoFaceEffectProcessor;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.InputStream;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Task 1/7 acceptance on a real device: the bundled face_landmarker.task model is loaded by the
 * real MediaPipe runtime and produces landmarks for a real photo.
 *
 * <p>Fixture: {@code mediapipe_portrait.jpg} = MediaPipe's own test asset
 * (storage.googleapis.com/mediapipe-assets/portrait.jpg, an official U.S. government portrait in
 * the public domain). It lives only in androidTest assets, never in the app.</p>
 */
@RunWith(AndroidJUnit4.class)
public class FaceLandmarkerRealModelInstrumentedTest {

    private static final String TAG = "FaceLmRealModelTest";

    private Context target() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    private Bitmap portrait() throws Exception {
        Context testCtx = InstrumentationRegistry.getInstrumentation().getContext();
        try (InputStream in = testCtx.getAssets().open("mediapipe_portrait.jpg")) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap b = BitmapFactory.decodeStream(in, null, o);
            assertNotNull(b);
            return b;
        }
    }

    /**
     * MediaPipe passes the engine's direct model buffer to native code as a raw pointer
     * (FilePointerMeta) without copying it. Guards the buffer's lifetime: inference must stay
     * correct after forced garbage collection and reuse of freed large-object memory.
     */
    @Test
    public void modelBufferSurvivesGarbageCollection() throws Exception {
        FaceLandmarkerEngine engine = new FaceLandmarkerEngine(target(), FaceLandmarkerConfig.image(), null);
        try {
            assertTrue("init failed: " + engine.getError(), engine.initialize());
            Bitmap photo = portrait();
            for (int round = 0; round < 8; round++) {
                applyGcPressure();
                List<FaceMesh> faces = engine.detect(photo);
                assertEquals("round " + round, 1, faces.size());
                assertEquals("round " + round, 478, faces.get(0).size());
            }
        } finally {
            engine.close();
        }
    }

    /**
     * Regression for KNOWN_ISSUES K1: the camera screen creates the LIVE and the IMAGE engine at
     * the same time on two executors. With setModelAssetPath this crashed (SIGBUS) or failed
     * ("Unable to read the file in zip archive") on the OPPO CPH2521. Both engines must come up
     * and produce real results in every round.
     */
    @Test
    public void liveAndImageEnginesInitializeConcurrently() throws Exception {
        Bitmap photo = portrait();
        for (int round = 0; round < 10; round++) {
            FaceLandmarkerEngine live = new FaceLandmarkerEngine(target(), FaceLandmarkerConfig.live(),
                    new FaceLandmarkerEngine.LiveListener() {
                        @Override
                        public void onLiveResult(long timestampMs, List<FaceMesh> faces) {
                        }

                        @Override
                        public void onLiveError(String message) {
                        }
                    });
            FaceLandmarkerEngine image = new FaceLandmarkerEngine(target(), FaceLandmarkerConfig.image(), null);
            CountDownLatch go = new CountDownLatch(1);
            AtomicReference<Boolean> liveOk = new AtomicReference<>(false);
            Thread t = new Thread(() -> {
                try {
                    go.await();
                    liveOk.set(live.initialize());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            t.start();
            go.countDown();
            boolean imageOk = image.initialize();
            t.join(30_000);
            try {
                assertTrue("round " + round + " image: " + image.getError(), imageOk);
                assertTrue("round " + round + " live: " + live.getError(), liveOk.get());
                assertEquals("round " + round, 1, image.detect(photo).size());
            } finally {
                image.close();
                live.close();
            }
        }
    }

    /** Collects garbage, then fills the freed large-object space with non-zero data. */
    private static void applyGcPressure() {
        for (int i = 0; i < 3; i++) {
            Runtime.getRuntime().gc();
            System.runFinalization();
        }
        java.util.List<byte[]> fill = new java.util.ArrayList<>();
        for (int i = 0; i < 12; i++) {
            byte[] b = new byte[4 * 1024 * 1024];
            java.util.Arrays.fill(b, (byte) 0x5A);
            fill.add(b);
        }
        fill.clear();
        Runtime.getRuntime().gc();
    }

    @Test
    public void imageMode_detectsOneRealFaceWith478Landmarks() throws Exception {
        FaceLandmarkerEngine engine = new FaceLandmarkerEngine(target(), FaceLandmarkerConfig.image(), null);
        try {
            assertTrue("init failed: " + engine.getError(), engine.initialize());
            assertEquals(EngineStateMachine.State.READY, engine.getState());
            Bitmap photo = portrait();
            List<FaceMesh> faces = engine.detect(photo);
            assertEquals(1, faces.size());
            FaceMesh mesh = faces.get(0);
            assertEquals(478, mesh.size());
            FaceGeometry g = FaceGeometry.from(mesh.scaled(photo.getWidth(), photo.getHeight()));
            assertNotNull(g);
            Log.i(TAG, "eyes L=(" + g.leftEyeX + "," + g.leftEyeY + ") R=(" + g.rightEyeX + "," + g.rightEyeY
                    + ") mouth=(" + g.mouthCenterX + "," + g.mouthCenterY + ") roll=" + Math.toDegrees(g.rollRadians));
            // The face in the portrait is in the upper middle of the 820x1024 image, upright.
            assertTrue(g.leftEyeX < g.rightEyeX);
            assertTrue(g.leftEyeY > 100 && g.leftEyeY < 300);
            assertTrue(g.mouthCenterY > g.leftEyeY);
            assertTrue(Math.abs(Math.toDegrees(g.rollRadians)) < 15);
        } finally {
            engine.close();
        }
        assertEquals(EngineStateMachine.State.CLOSED, engine.getState());
    }

    @Test
    public void liveMode_returnsResultForSubmittedFrame() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<List<FaceMesh>> got = new AtomicReference<>();
        AtomicReference<Long> ts = new AtomicReference<>();
        FaceLandmarkerEngine engine = new FaceLandmarkerEngine(target(), FaceLandmarkerConfig.live(),
                new FaceLandmarkerEngine.LiveListener() {
                    @Override
                    public void onLiveResult(long timestampMs, List<FaceMesh> faces) {
                        ts.set(timestampMs);
                        got.set(faces);
                        latch.countDown();
                    }

                    @Override
                    public void onLiveError(String message) {
                        Log.e(TAG, "live error " + message);
                    }
                });
        try {
            assertTrue("init failed: " + engine.getError(), engine.initialize());
            assertTrue(engine.detectAsync(portrait(), 1000L));
            assertTrue("no live result", latch.await(5, TimeUnit.SECONDS));
            assertEquals(Long.valueOf(1000L), ts.get());
            assertEquals(1, got.get().size());
        } finally {
            engine.close();
        }
    }

    @Test
    public void bothModesCanCoexist() throws Exception {
        FaceLandmarkerEngine live = new FaceLandmarkerEngine(target(), FaceLandmarkerConfig.live(),
                new FaceLandmarkerEngine.LiveListener() {
                    @Override
                    public void onLiveResult(long timestampMs, List<FaceMesh> faces) {
                    }

                    @Override
                    public void onLiveError(String message) {
                    }
                });
        FaceLandmarkerEngine image = new FaceLandmarkerEngine(target(), FaceLandmarkerConfig.image(), null);
        try {
            assertTrue(live.initialize());
            assertTrue(image.initialize());
            assertEquals(1, image.detect(portrait()).size());
        } finally {
            live.close();
            image.close();
        }
    }

    @Test
    public void photoProcessor_appliesEveryEffectWithoutTouchingOriginal() throws Exception {
        PhotoFaceEffectProcessor processor = new PhotoFaceEffectProcessor(target());
        try {
            Bitmap photo = portrait();
            int before = photo.getPixel(400, 200);
            for (FaceEffect effect : FaceEffect.values()) {
                PhotoFaceEffectProcessor.Result r = processor.process(photo, effect, 1f);
                if (effect == FaceEffect.NONE) {
                    assertEquals(PhotoFaceEffectProcessor.Status.NO_EFFECT, r.status);
                    assertNull(r.bitmap);
                    continue;
                }
                assertEquals(effect + ": " + r.error, PhotoFaceEffectProcessor.Status.APPLIED, r.status);
                assertNotNull(r.bitmap);
                assertNotSame(photo, r.bitmap);
                assertEquals(photo.getWidth(), r.bitmap.getWidth());
                assertEquals(photo.getHeight(), r.bitmap.getHeight());
                assertTrue(effect + " changed nothing", countDiff(photo, r.bitmap) > 500);
                Log.i(TAG, effect + " applied in " + r.durationMs + " ms");
                saveForInspection(r.bitmap, effect.name());
                r.bitmap.recycle();
            }
            assertFalse(photo.isRecycled());
            assertEquals("original photo modified", before, photo.getPixel(400, 200));
        } finally {
            processor.release();
        }
    }

    /**
     * Best effort: writes the result to the app's cache ({@code cache/fx_test/<EFFECT>.jpg}) so the
     * real-landmark output can be pulled with {@code adb exec-out run-as … cat} and compared with
     * the reference images. Never fails the test.
     */
    private void saveForInspection(Bitmap b, String name) {
        java.io.File dir = new java.io.File(target().getCacheDir(), "fx_test");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            return;
        }
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(new java.io.File(dir, name + ".jpg"))) {
            b.compress(Bitmap.CompressFormat.JPEG, 90, out);
        } catch (java.io.IOException e) {
            Log.w(TAG, "could not save " + name, e);
        }
    }

    private static int countDiff(Bitmap a, Bitmap b) {
        int w = a.getWidth();
        int h = a.getHeight();
        int[] pa = new int[w * h];
        int[] pb = new int[w * h];
        a.getPixels(pa, 0, w, 0, 0, w, h);
        b.getPixels(pb, 0, w, 0, 0, w, h);
        int n = 0;
        for (int i = 0; i < pa.length; i++) {
            if (pa[i] != pb[i]) n++;
        }
        return n;
    }
}

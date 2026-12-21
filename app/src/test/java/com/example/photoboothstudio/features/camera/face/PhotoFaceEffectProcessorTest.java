package com.example.photoboothstudio.features.camera.face;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;

import androidx.annotation.NonNull;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Task 7: photo effect processing paths with a scripted detector (the real model runs only on the
 * device, see FaceLandmarkerRealModelInstrumentedTest). The fake detector returns synthetic
 * landmark fixtures; it tests the processing logic, not face detection.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PhotoFaceEffectProcessorTest {

    private static final class FakeDetector implements PhotoFaceEffectProcessor.Detector {
        boolean ready = true;
        RuntimeException failure;
        List<FaceMesh> faces = new ArrayList<>();
        int detectCalls;
        boolean closed;

        @Override
        public boolean ensureReady() {
            return ready;
        }

        @NonNull
        @Override
        public List<FaceMesh> detect(@NonNull Bitmap bitmap) {
            detectCalls++;
            if (failure != null) {
                throw failure;
            }
            return faces;
        }

        @Override
        public void close() {
            closed = true;
        }
    }

    private final Context ctx = RuntimeEnvironment.getApplication();

    private static Bitmap photo() {
        Bitmap b = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888);
        for (int y = 0; y < 300; y++) {
            for (int x = 0; x < 300; x++) {
                b.setPixel(x, y, Color.rgb(x % 256, y % 256, (x * y) % 256));
            }
        }
        return b;
    }

    /** One face normalized to a 300x300 photo: eyes at y=120, inter-ocular 60 px. */
    private static FaceMesh normalizedFace() {
        return FaceMeshFixtures.face(150, 120, 60).scaled(1f / 300f, 1f / 300f);
    }

    private static int[] pixels(Bitmap b) {
        int[] p = new int[b.getWidth() * b.getHeight()];
        b.getPixels(p, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
        return p;
    }

    private static int diff(int[] a, int[] b) {
        int n = 0;
        for (int i = 0; i < a.length; i++) {
            if (a[i] != b[i]) n++;
        }
        return n;
    }

    @Test
    public void effectNone_skipsDetection() {
        FakeDetector d = new FakeDetector();
        PhotoFaceEffectProcessor p = new PhotoFaceEffectProcessor(d, new AccessoryRenderer(ctx));
        PhotoFaceEffectProcessor.Result r = p.process(photo(), FaceEffect.NONE, 1f);
        assertEquals(PhotoFaceEffectProcessor.Status.NO_EFFECT, r.status);
        assertNull(r.bitmap);
        assertEquals(0, d.detectCalls);
    }

    @Test
    public void noFace_returnsNoBitmapSoOriginalIsUsed() {
        FakeDetector d = new FakeDetector();
        PhotoFaceEffectProcessor p = new PhotoFaceEffectProcessor(d, new AccessoryRenderer(ctx));
        Bitmap src = photo();
        PhotoFaceEffectProcessor.Result r = p.process(src, FaceEffect.BIG_EYES, 1f);
        assertEquals(PhotoFaceEffectProcessor.Status.NO_FACE, r.status);
        assertNull(r.bitmap);
        assertFalse(src.isRecycled());
    }

    @Test
    public void unavailableEngine_reportsUnavailable() {
        FakeDetector d = new FakeDetector();
        d.ready = false;
        PhotoFaceEffectProcessor p = new PhotoFaceEffectProcessor(d, new AccessoryRenderer(ctx));
        assertEquals(PhotoFaceEffectProcessor.Status.UNAVAILABLE, p.process(photo(), FaceEffect.GLASSES, 1f).status);
        assertFalse(p.warmUp());
    }

    @Test
    public void detectorFailure_isCaughtAndOriginalUntouched() {
        FakeDetector d = new FakeDetector();
        d.failure = new IllegalStateException("native error");
        PhotoFaceEffectProcessor p = new PhotoFaceEffectProcessor(d, new AccessoryRenderer(ctx));
        Bitmap src = photo();
        int[] before = pixels(src);
        PhotoFaceEffectProcessor.Result r = p.process(src, FaceEffect.BIG_MOUTH, 1f);
        assertEquals(PhotoFaceEffectProcessor.Status.FAILED, r.status);
        assertNull(r.bitmap);
        assertNotNull(r.error);
        assertEquals(0, diff(before, pixels(src)));
    }

    @Test
    public void warpEffects_produceNewBitmapAndKeepOriginal() {
        for (FaceEffect e : new FaceEffect[]{FaceEffect.BIG_EYES, FaceEffect.BIG_MOUTH, FaceEffect.BIG_EYES_MOUTH}) {
            FakeDetector d = new FakeDetector();
            d.faces = Collections.singletonList(normalizedFace());
            PhotoFaceEffectProcessor p = new PhotoFaceEffectProcessor(d, new AccessoryRenderer(ctx));
            Bitmap src = photo();
            int[] before = pixels(src);
            PhotoFaceEffectProcessor.Result r = p.process(src, e, 1f);
            assertEquals(e.name(), PhotoFaceEffectProcessor.Status.APPLIED, r.status);
            assertNotNull(r.bitmap);
            assertNotSame(src, r.bitmap);
            assertEquals(300, r.bitmap.getWidth());
            assertEquals(1, r.faces);
            assertEquals("original modified", 0, diff(before, pixels(src)));
            int changed = diff(before, pixels(r.bitmap));
            assertTrue(e + " changed " + changed, changed > 200);
            // Corners far from the face are untouched (bounded local warp).
            assertEquals(src.getPixel(2, 2), r.bitmap.getPixel(2, 2));
            assertEquals(src.getPixel(297, 297), r.bitmap.getPixel(297, 297));
        }
    }

    @Test
    public void accessoryEffects_drawArtworkOnCopy() {
        for (FaceEffect e : new FaceEffect[]{FaceEffect.GLASSES, FaceEffect.CAT_EARS, FaceEffect.FROG_HAT}) {
            FakeDetector d = new FakeDetector();
            d.faces = Collections.singletonList(normalizedFace());
            PhotoFaceEffectProcessor p = new PhotoFaceEffectProcessor(d, new AccessoryRenderer(ctx));
            Bitmap src = photo();
            int[] before = pixels(src);
            PhotoFaceEffectProcessor.Result r = p.process(src, e, 1f);
            assertEquals(e + ": " + r.error, PhotoFaceEffectProcessor.Status.APPLIED, r.status);
            assertEquals(0, diff(before, pixels(src)));
            assertTrue(e + " drew nothing", diff(before, pixels(r.bitmap)) > 300);
        }
    }

    @Test
    public void multiFace_eachFaceGetsItsOwnEffect() {
        FakeDetector d = new FakeDetector();
        d.faces = new ArrayList<>();
        d.faces.add(FaceMeshFixtures.face(80, 100, 40).scaled(1f / 300f, 1f / 300f));
        d.faces.add(FaceMeshFixtures.face(220, 100, 40).scaled(1f / 300f, 1f / 300f));
        PhotoFaceEffectProcessor p = new PhotoFaceEffectProcessor(d, new AccessoryRenderer(ctx));
        Bitmap src = photo();
        PhotoFaceEffectProcessor.Result r = p.process(src, FaceEffect.BIG_EYES, 1f);
        assertEquals(2, r.faces);
        // Both left-eye centres are magnified (pixel differs from source near each eye).
        assertTrue(src.getPixel(62, 100) != r.bitmap.getPixel(62, 100)
                || src.getPixel(58, 100) != r.bitmap.getPixel(58, 100));
        assertTrue(src.getPixel(202, 100) != r.bitmap.getPixel(202, 100)
                || src.getPixel(198, 100) != r.bitmap.getPixel(198, 100));
    }

    @Test
    public void nonArgbInput_isConvertedAndTemporaryRecycledOnlyIfOwned() {
        FakeDetector d = new FakeDetector();
        d.faces = Collections.singletonList(normalizedFace());
        PhotoFaceEffectProcessor p = new PhotoFaceEffectProcessor(d, new AccessoryRenderer(ctx));
        Bitmap rgb565 = photo().copy(Bitmap.Config.RGB_565, false);
        PhotoFaceEffectProcessor.Result r = p.process(rgb565, FaceEffect.BIG_EYES, 1f);
        assertEquals(PhotoFaceEffectProcessor.Status.APPLIED, r.status);
        assertFalse(rgb565.isRecycled());
    }

    @Test
    public void release_isIdempotentAndBlocksFurtherWork() {
        FakeDetector d = new FakeDetector();
        PhotoFaceEffectProcessor p = new PhotoFaceEffectProcessor(d, new AccessoryRenderer(ctx));
        p.release();
        p.release();
        assertTrue(d.closed);
        assertEquals(PhotoFaceEffectProcessor.Status.UNAVAILABLE, p.process(photo(), FaceEffect.GLASSES, 1f).status);
        assertEquals(PhotoFaceEffectProcessor.Status.NO_EFFECT, p.process(null, FaceEffect.GLASSES, 1f).status);
    }

    @Test
    public void realEngineWithoutNativeLibrary_failsCleanly() {
        // MediaPipe native code cannot load in the JVM: this exercises the real failure path.
        FaceLandmarkerEngine engine = new FaceLandmarkerEngine(ctx, FaceLandmarkerConfig.image(), null);
        assertFalse(engine.initialize());
        assertEquals(EngineStateMachine.State.FAILED, engine.getState());
        assertNotNull(engine.getError());
        engine.close();
        engine.close();
        assertEquals(EngineStateMachine.State.CLOSED, engine.getState());
        PhotoFaceEffectProcessor p = new PhotoFaceEffectProcessor(ctx);
        assertEquals(PhotoFaceEffectProcessor.Status.UNAVAILABLE, p.process(photo(), FaceEffect.BIG_EYES, 1f).status);
        p.release();
    }

    @Test(expected = IllegalArgumentException.class)
    public void liveEngineRequiresListener() {
        new FaceLandmarkerEngine(ctx, FaceLandmarkerConfig.live(), null);
    }
}

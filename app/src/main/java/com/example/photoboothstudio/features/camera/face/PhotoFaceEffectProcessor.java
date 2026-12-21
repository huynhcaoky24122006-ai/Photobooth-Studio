package com.example.photoboothstudio.features.camera.face;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Applies a face effect to a captured still photo (Task 7).
 *
 * <p>Landmarks are detected again on the photo itself (MediaPipe IMAGE mode) so they are in the
 * photo's own coordinate space, after crop/rotation/mirroring; preview coordinates are never
 * reused. The input bitmap is never modified or recycled. The result is either a <b>new</b>
 * bitmap owned by the caller, or {@code null} with a status explaining why the original should be
 * used (no effect, no face, engine unavailable, error/OOM).</p>
 *
 * <p>Threading: call {@link #process} and {@link #release} from one background thread (the photo
 * executor). Initialization is lazy, on first use.</p>
 */
public final class PhotoFaceEffectProcessor {

    private static final String TAG = "PhotoFaceEffect";

    public enum Status { APPLIED, NO_EFFECT, NO_FACE, UNAVAILABLE, FAILED }

    public static final class Result {
        @Nullable
        public final Bitmap bitmap;
        public final Status status;
        public final int faces;
        public final long durationMs;
        @Nullable
        public final String error;

        Result(@Nullable Bitmap bitmap, Status status, int faces, long durationMs, @Nullable String error) {
            this.bitmap = bitmap;
            this.status = status;
            this.faces = faces;
            this.durationMs = durationMs;
            this.error = error;
        }
    }

    /** Detector abstraction so the processing logic can be tested without native code. */
    public interface Detector {
        boolean ensureReady();

        /** Normalized meshes for the bitmap. */
        @NonNull
        List<FaceMesh> detect(@NonNull Bitmap bitmap);

        void close();
    }

    private final Detector detector;
    private final AccessoryRenderer renderer;
    private boolean released;

    public PhotoFaceEffectProcessor(@NonNull Context context) {
        this(new EngineDetector(new FaceLandmarkerEngine(context, FaceLandmarkerConfig.image(), null)),
                new AccessoryRenderer(context));
    }

    PhotoFaceEffectProcessor(@NonNull Detector detector, @NonNull AccessoryRenderer renderer) {
        this.detector = detector;
        this.renderer = renderer;
    }

    /** Pre-loads the model so the first capture is not delayed. */
    public boolean warmUp() {
        return !released && detector.ensureReady();
    }

    @NonNull
    public Result process(@Nullable Bitmap photo, @Nullable FaceEffect effect, float intensity) {
        long start = SystemClock.elapsedRealtime();
        if (photo == null || photo.isRecycled() || effect == null || effect == FaceEffect.NONE) {
            return new Result(null, Status.NO_EFFECT, 0, 0, null);
        }
        if (released || !detector.ensureReady()) {
            return new Result(null, Status.UNAVAILABLE, 0, elapsed(start), "face landmarker unavailable");
        }
        Bitmap argb = null;
        Bitmap output = null;
        try {
            argb = photo.getConfig() == Bitmap.Config.ARGB_8888 ? photo : photo.copy(Bitmap.Config.ARGB_8888, false);
            if (argb == null) {
                return new Result(null, Status.FAILED, 0, elapsed(start), "cannot convert photo to ARGB_8888");
            }
            List<FaceMesh> normalized = detector.detect(argb);
            int w = argb.getWidth();
            int h = argb.getHeight();
            List<FaceGeometry> faces = new ArrayList<>(normalized.size());
            for (FaceMesh m : normalized) {
                FaceGeometry g = FaceGeometry.from(m.scaled(w, h));
                if (g != null) {
                    faces.add(g);
                }
            }
            if (faces.isEmpty()) {
                return new Result(null, Status.NO_FACE, 0, elapsed(start), null);
            }
            if (effect.isWarp()) {
                output = applyWarp(argb, faces, effect, intensity);
            } else {
                output = argb.copy(Bitmap.Config.ARGB_8888, true);
                if (output == null) {
                    return new Result(null, Status.FAILED, faces.size(), elapsed(start), "copy failed");
                }
                Canvas canvas = new Canvas(output);
                int drawn = 0;
                for (FaceGeometry g : faces) {
                    if (renderer.draw(canvas, effect, g)) {
                        drawn++;
                    }
                }
                if (drawn == 0) {
                    output.recycle();
                    output = null;
                    return new Result(null, Status.FAILED, faces.size(), elapsed(start), "artwork unavailable");
                }
            }
            Bitmap result = output;
            output = null;
            return new Result(result, Status.APPLIED, faces.size(), elapsed(start), null);
        } catch (Exception | OutOfMemoryError e) {
            Log.e(TAG, "Photo effect " + effect + " failed; keeping original", e);
            if (output != null) {
                output.recycle();
            }
            return new Result(null, Status.FAILED, 0, elapsed(start), e.getClass().getSimpleName() + ": " + e.getMessage());
        } finally {
            if (argb != null && argb != photo) {
                argb.recycle();
            }
        }
    }

    static Bitmap applyWarp(Bitmap src, List<FaceGeometry> faces, FaceEffect effect, float intensity) {
        int w = src.getWidth();
        int h = src.getHeight();
        List<WarpRegion> regions = new ArrayList<>();
        for (FaceGeometry g : faces) {
            regions.addAll(WarpRegionFactory.regionsFor(effect, g, intensity));
        }
        int[] in = new int[w * h];
        int[] out = new int[w * h];
        src.getPixels(in, 0, w, 0, 0, w, h);
        FaceWarpCpu.apply(in, out, w, h, regions);
        Bitmap result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        result.setPixels(out, 0, w, 0, 0, w, h);
        return result;
    }

    private static long elapsed(long start) {
        return SystemClock.elapsedRealtime() - start;
    }

    /** Idempotent. Waits for a running detection (engine lock) before closing. */
    public void release() {
        if (released) {
            return;
        }
        released = true;
        detector.close();
        renderer.release();
    }

    /** Production detector backed by {@link FaceLandmarkerEngine} in IMAGE mode. */
    static final class EngineDetector implements Detector {
        private final FaceLandmarkerEngine engine;

        EngineDetector(FaceLandmarkerEngine engine) {
            this.engine = engine;
        }

        @Override
        public boolean ensureReady() {
            if (engine.getState() == EngineStateMachine.State.NEW) {
                engine.initialize();
            }
            return engine.isReady();
        }

        @NonNull
        @Override
        public List<FaceMesh> detect(@NonNull Bitmap bitmap) {
            return engine.detect(bitmap);
        }

        @Override
        public void close() {
            engine.close();
        }
    }
}

package com.example.photoboothstudio.features.camera.face;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/**
 * CameraX analyzer feeding live frames to MediaPipe (Task 2).
 *
 * <p><b>Input contract.</b> ImageAnalysis is configured with {@code OUTPUT_IMAGE_FORMAT_RGBA_8888}
 * and {@code setOutputImageRotationEnabled(true)}: one RGBA plane, upright, rotation 0. Frames in
 * any other format are rejected (never relabelled). The plane is packed (row stride handled by
 * {@link RgbaFramePacker}) into a reusable ARGB_8888 bitmap.</p>
 *
 * <p><b>Ownership.</b> {@link #analyze} closes every {@link ImageProxy} exactly once, in a
 * {@code finally} block, on every path; pixels are copied before close.</p>
 *
 * <p><b>Backpressure.</b> CameraX keeps only the latest frame and at most one frame is in flight
 * in MediaPipe; frames arriving meanwhile are dropped. A frame whose result never arrives is given
 * up after {@link #IN_FLIGHT_TIMEOUT_MS}.</p>
 *
 * <p><b>Stale results.</b> A result is accepted only if its timestamp matches the frame currently
 * in flight; results after {@link #dispose()} are dropped.</p>
 *
 * <p><b>Fallback.</b> If MediaPipe is unavailable the ML Kit detector provides face boxes for the
 * framing hint only (no landmarks, so landmark effects stay off).</p>
 */
public final class FaceFrameAnalyzer implements ImageAnalysis.Analyzer, FaceLandmarkerEngine.LiveListener {

    private static final String TAG = "FaceFrameAnalyzer";
    static final long IN_FLIGHT_TIMEOUT_MS = 500;
    private static final long STATS_INTERVAL_MS = 5000;

    public interface Listener {
        /** Called on a background thread (MediaPipe or ML Kit callback thread). */
        void onFaceFrame(@NonNull FaceFrame frame);
    }

    private static final class FrameMeta {
        final long timestampMs;
        final long sensorTimestampNs;
        final long submitUptimeMs;
        final int width, height;
        final Rect crop;
        final float[] sensorToBuffer;
        final boolean front;

        FrameMeta(long timestampMs, long sensorTimestampNs, long submitUptimeMs, int width, int height,
                  Rect crop, float[] sensorToBuffer, boolean front) {
            this.timestampMs = timestampMs;
            this.sensorTimestampNs = sensorTimestampNs;
            this.submitUptimeMs = submitUptimeMs;
            this.width = width;
            this.height = height;
            this.crop = crop;
            this.sensorToBuffer = sensorToBuffer;
            this.front = front;
        }
    }

    private final FaceLandmarkerEngine engine;
    private final Listener listener;
    private final TimestampSequencer sequencer = new TimestampSequencer();
    private final FaceTracker tracker = new FaceTracker(true);
    private final Object metaLock = new Object();

    private volatile boolean enabled = true;
    private volatile boolean disposed;
    private volatile boolean frontCamera;

    // Analyzer-thread state.
    private final Bitmap[] bitmaps = new Bitmap[2];
    private int nextBitmap;
    private ByteBuffer packed;

    // Guarded by metaLock.
    private FrameMeta inFlight;

    // ML Kit fallback (created lazily, only when MediaPipe is unavailable).
    private FaceDetector mlKitDetector;
    private volatile boolean mlKitBusy;

    // Stats (approximate, for logcat performance evidence).
    private int statFrames, statSubmitted, statResults, statDropped, statStale;
    private long statInferenceSum, statLastLog = SystemClock.uptimeMillis();
    private boolean loggedFormatError;

    public FaceFrameAnalyzer(@NonNull FaceLandmarkerEngine engine, @NonNull Listener listener) {
        this.engine = engine;
        this.listener = listener;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public void setFrontCamera(boolean front) {
        if (this.frontCamera != front) {
            this.frontCamera = front;
            synchronized (metaLock) {
                tracker.reset();
            }
        }
    }

    /** Stops delivering results. Call before the executor shuts down. */
    public void dispose() {
        disposed = true;
        synchronized (metaLock) {
            inFlight = null;
        }
    }

    /** Releases analyzer-thread resources; call on the analyzer executor after {@link #dispose()}. */
    public void releaseResources() {
        for (int i = 0; i < bitmaps.length; i++) {
            if (bitmaps[i] != null) {
                bitmaps[i].recycle();
                bitmaps[i] = null;
            }
        }
        packed = null;
        if (mlKitDetector != null) {
            mlKitDetector.close();
            mlKitDetector = null;
        }
    }

    @Override
    public void analyze(@NonNull ImageProxy image) {
        try {
            statFrames++;
            if (disposed || !enabled) {
                return;
            }
            boolean mediaPipe = engine.isReady();
            boolean fallback = !mediaPipe && engine.getState() == EngineStateMachine.State.FAILED;
            if (!mediaPipe && !fallback) {
                return; // still initializing
            }
            long now = SystemClock.uptimeMillis();
            if (mediaPipe) {
                synchronized (metaLock) {
                    if (inFlight != null) {
                        if (now - inFlight.submitUptimeMs < IN_FLIGHT_TIMEOUT_MS) {
                            statDropped++;
                            return;
                        }
                        Log.w(TAG, "No result for frame ts=" + inFlight.timestampMs + ", giving up");
                        inFlight = null;
                    }
                }
            } else if (mlKitBusy) {
                statDropped++;
                return;
            }
            if (image.getFormat() != PixelFormat.RGBA_8888 || image.getPlanes().length < 1) {
                if (!loggedFormatError) {
                    loggedFormatError = true;
                    Log.e(TAG, "Unsupported analysis format " + image.getFormat()
                            + " (expected RGBA_8888); face effects disabled");
                }
                return;
            }
            Bitmap bitmap = toBitmap(image);
            Rect crop = new Rect(image.getCropRect());
            float[] s2b = null;
            Matrix m = image.getImageInfo().getSensorToBufferTransformMatrix();
            if (m != null) {
                s2b = new float[9];
                m.getValues(s2b);
            }
            long sensorTs = image.getImageInfo().getTimestamp();
            long tsMs = sequencer.next(sensorTs);
            FrameMeta meta = new FrameMeta(tsMs, sensorTs, now, image.getWidth(), image.getHeight(),
                    crop, s2b, frontCamera);
            if (mediaPipe) {
                synchronized (metaLock) {
                    inFlight = meta;
                }
                statSubmitted++;
                if (!engine.detectAsync(bitmap, tsMs)) {
                    synchronized (metaLock) {
                        if (inFlight == meta) {
                            inFlight = null;
                        }
                    }
                }
            } else {
                runMlKit(bitmap, meta);
            }
        } catch (RuntimeException e) {
            Log.e(TAG, "Frame analysis failed", e);
        } finally {
            image.close();
            maybeLogStats();
        }
    }

    private Bitmap toBitmap(ImageProxy image) {
        int w = image.getWidth();
        int h = image.getHeight();
        ImageProxy.PlaneProxy plane = image.getPlanes()[0];
        int size = RgbaFramePacker.packedSize(w, h);
        if (packed == null || packed.capacity() < size) {
            packed = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder());
        }
        RgbaFramePacker.pack(plane.getBuffer(), w, h, plane.getRowStride(), plane.getPixelStride(), packed);
        int idx = nextBitmap;
        nextBitmap = (nextBitmap + 1) % bitmaps.length;
        Bitmap b = bitmaps[idx];
        if (b == null || b.getWidth() != w || b.getHeight() != h) {
            if (b != null) {
                b.recycle();
            }
            b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            bitmaps[idx] = b;
        }
        b.copyPixelsFromBuffer(packed);
        return b;
    }

    // ---------------- MediaPipe results (MediaPipe thread) ----------------

    @Override
    public void onLiveResult(long timestampMs, @NonNull List<FaceMesh> faces) {
        FrameMeta meta;
        List<FaceTracker.TrackedFace> tracked;
        synchronized (metaLock) {
            meta = inFlight;
            if (disposed || meta == null || meta.timestampMs != timestampMs) {
                statStale++;
                return;
            }
            inFlight = null;
            List<FaceMesh> pixelMeshes = new ArrayList<>(faces.size());
            for (FaceMesh f : faces) {
                pixelMeshes.add(f.scaled(meta.width, meta.height));
            }
            tracked = tracker.update(pixelMeshes, timestampMs);
        }
        long now = SystemClock.uptimeMillis();
        long inference = now - meta.submitUptimeMs;
        statResults++;
        statInferenceSum += inference;
        List<float[]> boxes = new ArrayList<>(tracked.size());
        for (FaceTracker.TrackedFace t : tracked) {
            boxes.add(t.mesh.bounds());
        }
        deliver(meta, tracked, boxes, true, inference, now);
    }

    @Override
    public void onLiveError(@NonNull String message) {
        synchronized (metaLock) {
            inFlight = null;
        }
        Log.e(TAG, "Live landmarker error: " + message);
    }

    // ---------------- ML Kit fallback ----------------

    private void runMlKit(Bitmap bitmap, FrameMeta meta) {
        if (mlKitDetector == null) {
            mlKitDetector = FaceDetection.getClient(new FaceDetectorOptions.Builder()
                    .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                    .setMinFaceSize(0.15f)
                    .build());
        }
        mlKitBusy = true;
        // fromBitmap copies nothing lazily: ML Kit reads the bitmap during process(); the bitmap
        // slot is not reused until mlKitBusy clears because frames are dropped while busy.
        mlKitDetector.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener(found -> {
                    if (disposed) {
                        return;
                    }
                    List<float[]> boxes = new ArrayList<>(found.size());
                    for (Face f : found) {
                        Rect r = f.getBoundingBox();
                        boxes.add(new float[]{r.left, r.top, r.right, r.bottom});
                    }
                    long now = SystemClock.uptimeMillis();
                    deliver(meta, null, boxes, false, now - meta.submitUptimeMs, now);
                })
                .addOnFailureListener(e -> Log.w(TAG, "ML Kit fallback failed", e))
                .addOnCompleteListener(t -> mlKitBusy = false);
    }

    private void deliver(FrameMeta meta, @Nullable List<FaceTracker.TrackedFace> faces,
                         List<float[]> boxes, boolean landmarks, long inferenceMs, long now) {
        if (disposed) {
            return;
        }
        FaceFrame frame = new FaceFrame(meta.timestampMs, meta.sensorTimestampNs, now,
                meta.width, meta.height,
                meta.crop.left, meta.crop.top, meta.crop.right, meta.crop.bottom,
                meta.sensorToBuffer, meta.front, faces, boxes, landmarks, inferenceMs);
        try {
            listener.onFaceFrame(frame);
        } catch (RuntimeException e) {
            Log.e(TAG, "Face frame listener failed", e);
        }
    }

    private void maybeLogStats() {
        long now = SystemClock.uptimeMillis();
        if (now - statLastLog < STATS_INTERVAL_MS) {
            return;
        }
        float secs = (now - statLastLog) / 1000f;
        int results = statResults;
        Log.i("FaceFx-Perf", String.format(java.util.Locale.US,
                "analysis: %.1f frames/s, %.1f submitted/s, %.1f results/s, dropped=%d, stale=%d, avgInference=%d ms, tracks=%d",
                statFrames / secs, statSubmitted / secs, results / secs, statDropped, statStale,
                results > 0 ? statInferenceSum / results : -1, tracker.activeTrackCount()));
        statFrames = statSubmitted = statResults = statDropped = statStale = 0;
        statInferenceSum = 0;
        statLastLog = now;
    }
}

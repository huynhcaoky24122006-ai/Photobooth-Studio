package com.example.photoboothstudio.features.camera.face;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.framework.image.MPImage;
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.core.Delegate;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker;
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Wrapper around MediaPipe {@link FaceLandmarker} with explicit states (Task 1).
 *
 * <ul>
 *   <li>{@link #initialize()} blocks (model load ~100–300 ms): call it off the main thread.</li>
 *   <li>LIVE_STREAM: {@link #detectAsync} + {@link LiveListener}; results arrive on a MediaPipe
 *       thread.</li>
 *   <li>IMAGE: {@link #detect} is synchronous; call it off the main thread.</li>
 *   <li>{@link #close()} is idempotent and waits for a running {@code detect()} to finish.</li>
 * </ul>
 * Only the application context is retained. Landmarks are returned exactly as produced by the
 * model (normalized to the input image); nothing is synthesized.
 */
public final class FaceLandmarkerEngine {

    private static final String TAG = "FaceLandmarkerEngine";

    public interface LiveListener {
        /** Faces are normalized [0..1] to the input image. Called on a MediaPipe thread. */
        void onLiveResult(long timestampMs, @NonNull List<FaceMesh> faces);

        void onLiveError(@NonNull String message);
    }

    private final Context appContext;
    private final FaceLandmarkerConfig config;
    @Nullable
    private final LiveListener liveListener;
    private final EngineStateMachine stateMachine = new EngineStateMachine();
    private final Object lock = new Object();
    private static final Object CREATE_LOCK = new Object();
    private FaceLandmarker landmarker;
    /**
     * Private copy of the model. MediaPipe passes a direct buffer to native code as a raw pointer
     * (ExternalFile.FilePointerMeta) without copying, so the memory must outlive the landmarker.
     * MediaPipe also retains it through the options; this field makes the lifetime explicit.
     */
    private ByteBuffer modelBuffer;

    public FaceLandmarkerEngine(@NonNull Context context, @NonNull FaceLandmarkerConfig config,
                                @Nullable LiveListener liveListener) {
        if (config.mode == FaceLandmarkerConfig.Mode.LIVE_STREAM && liveListener == null) {
            throw new IllegalArgumentException("LIVE_STREAM mode requires a listener");
        }
        this.appContext = context.getApplicationContext();
        this.config = config;
        this.liveListener = liveListener;
    }

    public EngineStateMachine.State getState() {
        return stateMachine.state();
    }

    @Nullable
    public String getError() {
        return stateMachine.error();
    }

    public boolean isReady() {
        return stateMachine.isReady();
    }

    public FaceLandmarkerConfig getConfig() {
        return config;
    }

    /**
     * Loads the model and creates the native landmarker. Safe to call once; later calls return
     * the current readiness. Never throws: failures move the engine to FAILED.
     */
    public boolean initialize() {
        if (!stateMachine.beginInit()) {
            return stateMachine.isReady();
        }
        long start = SystemClock.elapsedRealtime();
        FaceLandmarker created = null;
        ByteBuffer model;
        try {
            model = loadModel();
            if (model == null) {
                stateMachine.markFailed("Model asset missing or unreadable: " + config.modelAsset);
                return false;
            }
            BaseOptions base = BaseOptions.builder()
                    .setModelAssetBuffer(model)
                    .setDelegate(Delegate.CPU)
                    .build();
            FaceLandmarker.FaceLandmarkerOptions.Builder builder =
                    FaceLandmarker.FaceLandmarkerOptions.builder()
                            .setBaseOptions(base)
                            .setNumFaces(config.numFaces)
                            .setMinFaceDetectionConfidence(config.minDetectionConfidence)
                            .setMinFacePresenceConfidence(config.minPresenceConfidence)
                            .setMinTrackingConfidence(config.minTrackingConfidence)
                            .setOutputFaceBlendshapes(false)
                            .setOutputFacialTransformationMatrixes(false);
            if (config.mode == FaceLandmarkerConfig.Mode.LIVE_STREAM) {
                builder.setRunningMode(RunningMode.LIVE_STREAM)
                        .setResultListener(this::onNativeResult)
                        .setErrorListener(e -> {
                            Log.e(TAG, "MediaPipe live error", e);
                            LiveListener l = liveListener;
                            if (l != null) {
                                l.onLiveError(String.valueOf(e.getMessage()));
                            }
                        });
            } else {
                builder.setRunningMode(RunningMode.IMAGE);
            }
            // Root cause of KNOWN_ISSUES K1 was setModelAssetPath + concurrent creation (shared
            // read of the model straight from the APK; reproduced as SIGBUS on device). The fix is
            // the private buffer above. Serializing creation is cheap defense in depth only.
            synchronized (CREATE_LOCK) {
                created = FaceLandmarker.createFromOptions(appContext, builder.build());
            }
        } catch (Exception | LinkageError e) {
            // LinkageError: native library missing/incompatible (UnsatisfiedLinkError etc.).
            stateMachine.markFailed(e.getClass().getSimpleName() + ": " + e.getMessage());
            Log.e(TAG, "FaceLandmarker init failed (" + config.mode + ")", e);
            return false;
        }
        synchronized (lock) {
            if (!stateMachine.markReady()) {
                // Closed while initializing: release what we just created.
                closeQuietly(created);
                return false;
            }
            landmarker = created;
            modelBuffer = model;
        }
        Log.i(TAG, "FaceLandmarker ready (" + config.mode + ", numFaces=" + config.numFaces
                + ") in " + (SystemClock.elapsedRealtime() - start) + " ms");
        return true;
    }

    /**
     * Reads the model into a direct buffer owned by this engine. Do not switch back to
     * {@code setModelAssetPath}: two landmarkers created concurrently through the asset path read
     * the model from the APK through a shared mapping and crashed with SIGBUS on the OPPO
     * CPH2521 (K1).
     */
    private ByteBuffer loadModel() {
        try (InputStream in = appContext.getAssets().open(config.modelAsset)) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(4 * 1024 * 1024);
            byte[] chunk = new byte[64 * 1024];
            int n;
            while ((n = in.read(chunk)) != -1) {
                bytes.write(chunk, 0, n);
            }
            if (bytes.size() == 0) {
                Log.e(TAG, "Model asset is empty: " + config.modelAsset);
                return null;
            }
            ByteBuffer buffer = ByteBuffer.allocateDirect(bytes.size()).order(ByteOrder.nativeOrder());
            buffer.put(bytes.toByteArray());
            buffer.rewind();
            return buffer;
        } catch (IOException e) {
            Log.e(TAG, "Cannot read model asset " + config.modelAsset, e);
            return null;
        }
    }

    /**
     * Submits a live frame. The bitmap must be ARGB_8888; MediaPipe copies its pixels during this
     * call. Returns false when the engine is not ready or MediaPipe rejected the frame (in which
     * case no result callback will follow).
     */
    public boolean detectAsync(@NonNull Bitmap bitmap, long timestampMs) {
        if (config.mode != FaceLandmarkerConfig.Mode.LIVE_STREAM) {
            throw new IllegalStateException("detectAsync requires LIVE_STREAM mode");
        }
        synchronized (lock) {
            if (!stateMachine.isReady() || landmarker == null) {
                return false;
            }
            try {
                MPImage image = new BitmapImageBuilder(bitmap).build();
                landmarker.detectAsync(image, timestampMs);
                return true;
            } catch (RuntimeException e) {
                Log.w(TAG, "detectAsync rejected frame ts=" + timestampMs, e);
                return false;
            }
        }
    }

    /**
     * Synchronous detection on a still image (IMAGE mode).
     *
     * @return normalized meshes (possibly empty when no face is found)
     * @throws IllegalStateException when the engine is not ready
     * @throws RuntimeException when MediaPipe fails on this image
     */
    @NonNull
    public List<FaceMesh> detect(@NonNull Bitmap bitmap) {
        if (config.mode != FaceLandmarkerConfig.Mode.IMAGE) {
            throw new IllegalStateException("detect requires IMAGE mode");
        }
        if (bitmap.isRecycled() || bitmap.getConfig() != Bitmap.Config.ARGB_8888) {
            throw new IllegalArgumentException("bitmap must be a live ARGB_8888 bitmap");
        }
        synchronized (lock) {
            if (!stateMachine.isReady() || landmarker == null) {
                throw new IllegalStateException("FaceLandmarker not ready: " + stateMachine.state());
            }
            FaceLandmarkerResult result = landmarker.detect(new BitmapImageBuilder(bitmap).build());
            return toMeshes(result);
        }
    }

    private void onNativeResult(FaceLandmarkerResult result, MPImage input) {
        LiveListener l = liveListener;
        if (l == null || !stateMachine.isReady()) {
            return;
        }
        l.onLiveResult(result.timestampMs(), toMeshes(result));
    }

    @NonNull
    static List<FaceMesh> toMeshes(@Nullable FaceLandmarkerResult result) {
        if (result == null || result.faceLandmarks() == null || result.faceLandmarks().isEmpty()) {
            return Collections.emptyList();
        }
        List<FaceMesh> out = new ArrayList<>(result.faceLandmarks().size());
        for (List<NormalizedLandmark> face : result.faceLandmarks()) {
            int n = face.size();
            float[] xs = new float[n];
            float[] ys = new float[n];
            for (int i = 0; i < n; i++) {
                xs[i] = face.get(i).x();
                ys[i] = face.get(i).y();
            }
            FaceMesh mesh = FaceMesh.wrap(xs, ys);
            if (mesh.isValid()) {
                out.add(mesh);
            } else {
                Log.w(TAG, "Dropping incomplete face mesh with " + n + " points");
            }
        }
        return out;
    }

    /** Idempotent; blocks until a running {@link #detect} returns. */
    public void close() {
        if (!stateMachine.close()) {
            return;
        }
        synchronized (lock) {
            closeQuietly(landmarker);
            landmarker = null;
            // Only after the native graph is closed may the model memory be released.
            modelBuffer = null;
        }
    }

    private static void closeQuietly(@Nullable FaceLandmarker l) {
        if (l == null) {
            return;
        }
        try {
            l.close();
        } catch (Exception e) {
            Log.w(TAG, "FaceLandmarker close failed", e);
        }
    }
}

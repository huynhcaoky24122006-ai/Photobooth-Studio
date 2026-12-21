package com.example.photoboothstudio.features.camera.face;

/**
 * Validated Face Landmarker options (Task 1). Values are checked here so that a bad configuration
 * fails fast with a clear message instead of inside native code.
 */
public final class FaceLandmarkerConfig {

    public static final String MODEL_ASSET = "face_landmarker.task";
    /**
     * Upper bound for simultaneous faces. The model itself has no hard limit; 3 keeps live
     * inference cost bounded on mid-range phones (Task 8) while covering group selfies.
     */
    public static final int MAX_FACES = 3;

    public enum Mode { LIVE_STREAM, IMAGE }

    public final Mode mode;
    public final int numFaces;
    public final float minDetectionConfidence;
    public final float minPresenceConfidence;
    public final float minTrackingConfidence;
    public final String modelAsset;

    public FaceLandmarkerConfig(Mode mode, int numFaces, float minDetectionConfidence,
                                float minPresenceConfidence, float minTrackingConfidence,
                                String modelAsset) {
        if (mode == null) {
            throw new IllegalArgumentException("mode is required");
        }
        if (numFaces < 1 || numFaces > MAX_FACES) {
            throw new IllegalArgumentException("numFaces must be in 1.." + MAX_FACES + ", got " + numFaces);
        }
        checkConfidence("minDetectionConfidence", minDetectionConfidence);
        checkConfidence("minPresenceConfidence", minPresenceConfidence);
        checkConfidence("minTrackingConfidence", minTrackingConfidence);
        if (modelAsset == null || modelAsset.trim().isEmpty()) {
            throw new IllegalArgumentException("modelAsset is required");
        }
        this.mode = mode;
        this.numFaces = numFaces;
        this.minDetectionConfidence = minDetectionConfidence;
        this.minPresenceConfidence = minPresenceConfidence;
        this.minTrackingConfidence = minTrackingConfidence;
        this.modelAsset = modelAsset;
    }

    /** Live camera preview: async, multi-face. */
    public static FaceLandmarkerConfig live() {
        return new FaceLandmarkerConfig(Mode.LIVE_STREAM, MAX_FACES, 0.5f, 0.5f, 0.5f, MODEL_ASSET);
    }

    /** Captured photos: synchronous single-image detection. */
    public static FaceLandmarkerConfig image() {
        return new FaceLandmarkerConfig(Mode.IMAGE, MAX_FACES, 0.5f, 0.5f, 0.5f, MODEL_ASSET);
    }

    private static void checkConfidence(String name, float v) {
        if (!(v >= 0f && v <= 1f)) {
            throw new IllegalArgumentException(name + " must be in [0, 1], got " + v);
        }
    }
}

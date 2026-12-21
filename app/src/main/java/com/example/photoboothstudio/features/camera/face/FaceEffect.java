package com.example.photoboothstudio.features.camera.face;

/**
 * Face effects offered by the camera screen (Task 3–5 and the reference-image effects).
 * <ul>
 *   <li>Accessories are drawn on top of the image, placed from real landmarks.</li>
 *   <li>Warps locally deform the eye or mouth region of the image itself.</li>
 * </ul>
 */
public enum FaceEffect {
    NONE("Không"),
    GLASSES("Kính"),
    CAT_EARS("Tai mèo"),
    FROG_HAT("Mũ ếch"),
    /** Pig ears on the head and a pig snout on the nose (reference image 3). */
    PIG("Heo con"),
    /** Blue robot-cat hood, whitened face, eye rings, red ball nose, whiskers (reference image 2). */
    ROBOT_CAT("Mèo máy"),
    BIG_EYES("Mắt to"),
    BIG_MOUTH("Miệng to"),
    /** Both eyes and the mouth of every face, enlarged in one pass (non-overlapping regions). */
    BIG_EYES_MOUTH("Mắt & miệng to"),
    /**
     * Exaggerated caricature (reference image 1): both eyes and the lips strongly magnified and
     * stretched sideways at the same time.
     */
    FUNNY_FACE("Mặt hài");

    private final String label;

    FaceEffect(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public boolean isAccessory() {
        return this == GLASSES || this == CAT_EARS || this == FROG_HAT || this == PIG
                || this == ROBOT_CAT;
    }

    public boolean isWarp() {
        return this == BIG_EYES || this == BIG_MOUTH || this == BIG_EYES_MOUTH || this == FUNNY_FACE;
    }
}

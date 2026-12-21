package com.example.photoboothstudio.features.camera.face;

/**
 * Face effects offered by the camera screen (Task 3–5).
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
    BIG_EYES("Mắt to"),
    BIG_MOUTH("Miệng to");

    private final String label;

    FaceEffect(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public boolean isAccessory() {
        return this == GLASSES || this == CAT_EARS || this == FROG_HAT;
    }

    public boolean isWarp() {
        return this == BIG_EYES || this == BIG_MOUTH;
    }
}

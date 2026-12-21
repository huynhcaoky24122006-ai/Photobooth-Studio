package com.example.photoboothstudio.features.camera.face;

/**
 * Landmark-driven placement of accessory artwork (Task 3).
 *
 * <p>Each accessory has an anchor on the face (computed from landmarks, not from a bounding box),
 * a width proportional to a face measurement and the head-roll angle. The artwork has a matching
 * anchor point in its own normalized coordinates. {@link #assetToTarget} returns the affine
 * transform that draws the artwork (size {@code assetW × assetH}) into the target space.</p>
 */
public final class AccessoryPlacement {

    /** Artwork description: anchor in normalized artwork coordinates. */
    public static final class Spec {
        public final float anchorX;
        public final float anchorY;
        /** Artwork width relative to the reference face measurement. */
        public final float widthFactor;

        Spec(float anchorX, float anchorY, float widthFactor) {
            this.anchorX = anchorX;
            this.anchorY = anchorY;
            this.widthFactor = widthFactor;
        }
    }

    // Anchors match the vector artwork in res/drawable/fx_*.xml.
    // Glasses: anchor at the bridge, vertically through the lens centres.
    static final Spec GLASSES = new Spec(0.5f, 0.42f, 1.42f);
    // Cat ears: anchor at the bottom centre of the ear band, which sits on the hairline.
    static final Spec CAT_EARS = new Spec(0.5f, 0.96f, 1.30f);
    // Frog hat: anchor at the bottom centre of the hat brim.
    static final Spec FROG_HAT = new Spec(0.5f, 0.97f, 1.22f);

    /** Fraction of face height above landmark 10 (top of forehead) where head-wear sits. */
    static final float CAT_EARS_LIFT = 0.10f;
    static final float FROG_HAT_LIFT = 0.06f;

    private AccessoryPlacement() {
    }

    public static Spec specFor(FaceEffect effect) {
        switch (effect) {
            case GLASSES:
                return GLASSES;
            case CAT_EARS:
                return CAT_EARS;
            case FROG_HAT:
                return FROG_HAT;
            default:
                return null;
        }
    }

    /** Anchor point on the face in target space: {x, y}. */
    public static float[] faceAnchor(FaceEffect effect, FaceGeometry g) {
        switch (effect) {
            case GLASSES:
                return new float[]{(g.leftEyeX + g.rightEyeX) * 0.5f, (g.leftEyeY + g.rightEyeY) * 0.5f};
            case CAT_EARS:
                return new float[]{g.foreheadX + g.upX * g.faceHeight * CAT_EARS_LIFT,
                        g.foreheadY + g.upY * g.faceHeight * CAT_EARS_LIFT};
            case FROG_HAT:
                return new float[]{g.foreheadX + g.upX * g.faceHeight * FROG_HAT_LIFT,
                        g.foreheadY + g.upY * g.faceHeight * FROG_HAT_LIFT};
            default:
                throw new IllegalArgumentException("not an accessory: " + effect);
        }
    }

    /** Width of the artwork in target space. */
    public static float targetWidth(FaceEffect effect, FaceGeometry g) {
        Spec spec = specFor(effect);
        if (spec == null) {
            throw new IllegalArgumentException("not an accessory: " + effect);
        }
        if (effect == FaceEffect.GLASSES) {
            float outer = (float) Math.hypot(g.outerRightX - g.outerLeftX, g.outerRightY - g.outerLeftY);
            return outer * spec.widthFactor;
        }
        return g.faceWidth * spec.widthFactor;
    }

    /**
     * Transform from artwork pixels (0..assetW, 0..assetH) to target space, or {@code null} for a
     * non-accessory effect / invalid artwork size.
     */
    public static Mat3 assetToTarget(FaceEffect effect, FaceGeometry g, float assetW, float assetH) {
        Spec spec = specFor(effect);
        if (spec == null || g == null || assetW <= 0 || assetH <= 0) {
            return null;
        }
        float[] anchor = faceAnchor(effect, g);
        float scale = targetWidth(effect, g) / assetW;
        return Mat3.translate(-spec.anchorX * assetW, -spec.anchorY * assetH)
                .then(Mat3.scale(scale, scale))
                .then(Mat3.rotate((float) Math.toDegrees(g.rollRadians)))
                .then(Mat3.translate(anchor[0], anchor[1]));
    }
}

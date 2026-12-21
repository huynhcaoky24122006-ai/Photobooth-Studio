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
    // Pig ears (reference image 3): two ears whose bases sit on the top corners of the head.
    // The pair spans ~1.85 face widths, as the ears stick out beyond the head in the reference.
    static final Spec PIG_EARS = new Spec(0.5f, 0.95f, 1.85f);
    // Pig snout: anchor on the nose tip; ~half a face wide, covering nose and nostrils.
    static final Spec PIG_SNOUT = new Spec(0.5f, 0.42f, 0.50f);

    /**
     * One piece of artwork placed on the face. Single-artwork effects have one part with the same
     * name; the pig effect has two parts (ears and snout) placed from different landmarks.
     */
    public enum Part { GLASSES, CAT_EARS, FROG_HAT, PIG_EARS, PIG_SNOUT }

    private static final Part[] NO_PARTS = {};
    private static final Part[] GLASSES_PARTS = {Part.GLASSES};
    private static final Part[] CAT_EARS_PARTS = {Part.CAT_EARS};
    private static final Part[] FROG_HAT_PARTS = {Part.FROG_HAT};
    private static final Part[] PIG_PARTS = {Part.PIG_EARS, Part.PIG_SNOUT};

    /** Fraction of face height above landmark 10 (top of forehead) where head-wear sits. */
    static final float CAT_EARS_LIFT = 0.10f;
    static final float FROG_HAT_LIFT = 0.06f;
    /** Pig ears sit on the hair at the top corners of the head. */
    static final float PIG_EARS_LIFT = 0.04f;
    /** Pig snout centre: moved from the nose tip towards the upper lip by this fraction of the gap. */
    static final float PIG_SNOUT_DROP = 0.15f;

    private AccessoryPlacement() {
    }

    /**
     * Artwork parts drawn for an effect, in drawing order. Empty for non-accessory effects and for
     * {@link FaceEffect#ROBOT_CAT}, which is drawn procedurally from the face contours.
     */
    public static Part[] partsFor(FaceEffect effect) {
        if (effect == null) {
            return NO_PARTS;
        }
        switch (effect) {
            case GLASSES:
                return GLASSES_PARTS.clone();
            case CAT_EARS:
                return CAT_EARS_PARTS.clone();
            case FROG_HAT:
                return FROG_HAT_PARTS.clone();
            case PIG:
                return PIG_PARTS.clone();
            default:
                return NO_PARTS;
        }
    }

    /** The only part of a single-artwork effect, or null (non-accessory or multi-part effect). */
    static Part singlePart(FaceEffect effect) {
        Part[] parts = partsFor(effect);
        return parts.length == 1 ? parts[0] : null;
    }

    public static Spec specFor(FaceEffect effect) {
        Part part = singlePart(effect);
        return part == null ? null : specFor(part);
    }

    public static Spec specFor(Part part) {
        switch (part) {
            case GLASSES:
                return GLASSES;
            case CAT_EARS:
                return CAT_EARS;
            case FROG_HAT:
                return FROG_HAT;
            case PIG_EARS:
                return PIG_EARS;
            case PIG_SNOUT:
                return PIG_SNOUT;
            default:
                return null;
        }
    }

    /** Anchor point on the face in target space: {x, y}. */
    public static float[] faceAnchor(FaceEffect effect, FaceGeometry g) {
        Part part = singlePart(effect);
        if (part == null) {
            throw new IllegalArgumentException("not a single-artwork accessory: " + effect);
        }
        return faceAnchor(part, g);
    }

    public static float[] faceAnchor(Part part, FaceGeometry g) {
        switch (part) {
            case GLASSES:
                return new float[]{(g.leftEyeX + g.rightEyeX) * 0.5f, (g.leftEyeY + g.rightEyeY) * 0.5f};
            case CAT_EARS:
                return lifted(g, CAT_EARS_LIFT);
            case FROG_HAT:
                return lifted(g, FROG_HAT_LIFT);
            case PIG_EARS:
                return lifted(g, PIG_EARS_LIFT);
            case PIG_SNOUT:
                return new float[]{g.noseTipX + (g.upperLipX - g.noseTipX) * PIG_SNOUT_DROP,
                        g.noseTipY + (g.upperLipY - g.noseTipY) * PIG_SNOUT_DROP};
            default:
                throw new IllegalArgumentException("unknown part: " + part);
        }
    }

    private static float[] lifted(FaceGeometry g, float lift) {
        return new float[]{g.foreheadX + g.upX * g.faceHeight * lift,
                g.foreheadY + g.upY * g.faceHeight * lift};
    }

    /** Width of the artwork in target space. */
    public static float targetWidth(FaceEffect effect, FaceGeometry g) {
        Part part = singlePart(effect);
        if (part == null) {
            throw new IllegalArgumentException("not a single-artwork accessory: " + effect);
        }
        return targetWidth(part, g);
    }

    public static float targetWidth(Part part, FaceGeometry g) {
        Spec spec = specFor(part);
        if (part == Part.GLASSES) {
            float outer = (float) Math.hypot(g.outerRightX - g.outerLeftX, g.outerRightY - g.outerLeftY);
            return outer * spec.widthFactor;
        }
        return g.faceWidth * spec.widthFactor;
    }

    /**
     * Transform from artwork pixels (0..assetW, 0..assetH) to target space, or {@code null} for a
     * non-accessory / multi-part effect or an invalid artwork size.
     */
    public static Mat3 assetToTarget(FaceEffect effect, FaceGeometry g, float assetW, float assetH) {
        Part part = singlePart(effect);
        return part == null ? null : assetToTarget(part, g, assetW, assetH);
    }

    public static Mat3 assetToTarget(Part part, FaceGeometry g, float assetW, float assetH) {
        if (part == null || g == null || !(assetW > 0) || !(assetH > 0)) {
            return null;
        }
        Spec spec = specFor(part);
        float[] anchor = faceAnchor(part, g);
        float scale = targetWidth(part, g) / assetW;
        return Mat3.translate(-spec.anchorX * assetW, -spec.anchorY * assetH)
                .then(Mat3.scale(scale, scale))
                .then(Mat3.rotate((float) Math.toDegrees(g.rollRadians)))
                .then(Mat3.translate(anchor[0], anchor[1]));
    }
}

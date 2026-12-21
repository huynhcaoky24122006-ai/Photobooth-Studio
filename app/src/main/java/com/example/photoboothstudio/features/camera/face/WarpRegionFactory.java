package com.example.photoboothstudio.features.camera.face;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Turns face geometry into bounded warp regions for Big Eyes (Task 4) and Big Mouth (Task 5).
 *
 * <p>Region sizes come from the face's own measurements (eye width, inter-ocular distance, mouth
 * width/height, mouth→chin distance), never from fixed screen coordinates. The ellipses are
 * aligned to the head roll and sized so that the two eye regions never overlap and the mouth
 * region stays clear of the chin.</p>
 */
public final class WarpRegionFactory {

    /**
     * Strength at intensity 1.0: eyes ≈1.7×, mouth ≈1.8× magnification at the centre (raised from
     * 0.35 / 0.38 after on-device review: the old values read as barely changed).
     */
    public static final float EYE_STRENGTH = 0.42f;
    public static final float MOUTH_STRENGTH = 0.45f;

    /**
     * Funny Face (reference image 1): eyes and lips magnified and stretched sideways. Along the
     * face's left-right axis the centre is magnified 1/(1-0.6) = 2.5×, vertically ≈ 1.7–2×.
     */
    public static final float FUNNY_EYE_STRENGTH_X = 0.6f;
    public static final float FUNNY_EYE_STRENGTH_Y = 0.42f;
    public static final float FUNNY_MOUTH_STRENGTH_X = 0.6f;
    public static final float FUNNY_MOUTH_STRENGTH_Y = 0.5f;
    /** Funny Face eye regions are shifted this far (× inter-ocular distance) towards the temples. */
    static final float FUNNY_EYE_OUTWARD = 0.08f;
    /** Largest Funny Face eye semi-axis (× inter-ocular distance); inner edge stays 0.03 from the midline. */
    static final float FUNNY_EYE_MAX_RX = 0.55f;

    private WarpRegionFactory() {
    }

    /** Clamps a user intensity to [0, 1]; NaN → 0. */
    public static float clampIntensity(float intensity) {
        if (!Float.isFinite(intensity) || intensity <= 0f) {
            return 0f;
        }
        return Math.min(1f, intensity);
    }

    public static List<WarpRegion> regionsFor(FaceEffect effect, FaceGeometry g, float intensity) {
        float k = clampIntensity(intensity);
        if (g == null || effect == null || !effect.isWarp() || k == 0f) {
            return Collections.emptyList();
        }
        List<WarpRegion> out = new ArrayList<>(3);
        if (effect == FaceEffect.BIG_EYES) {
            out.add(eyeRegion(g.leftEyeX, g.leftEyeY, g.leftEyeWidth, g, k));
            out.add(eyeRegion(g.rightEyeX, g.rightEyeY, g.rightEyeWidth, g, k));
        } else if (effect == FaceEffect.BIG_MOUTH) {
            out.add(mouthRegion(g, k));
        } else if (effect == FaceEffect.FUNNY_FACE) {
            separate(funnyEye(g.leftEyeX, g.leftEyeY, g.leftEyeWidth, -1, g, k),
                    funnyEye(g.rightEyeX, g.rightEyeY, g.rightEyeWidth, 1, g, k),
                    funnyMouth(g, k), out);
        } else {
            combined(g, k, out);
        }
        return out;
    }

    /** Shrink steps tried before giving up on a region (0.9^8 ≈ 0.43 of the original radii). */
    static final int MAX_SHRINK_STEPS = 8;
    static final float SHRINK = 0.9f;

    /**
     * Big Eyes & Big Mouth: the same eye and mouth regions as the individual effects, made
     * pairwise disjoint. Every region is the identity on its border and samples the unmodified
     * source, so disjoint regions compose in a single pass (CPU and shader) with no seam and no
     * region overwriting another. If the mouth ellipse would reach an eye ellipse (wide-open mouth,
     * strong tilt) the mouth shrinks first, then the eyes; a region that still cannot be separated
     * is dropped rather than allowed to overlap.
     */
    static void combined(FaceGeometry g, float k, List<WarpRegion> out) {
        separate(eyeRegion(g.leftEyeX, g.leftEyeY, g.leftEyeWidth, g, k),
                eyeRegion(g.rightEyeX, g.rightEyeY, g.rightEyeWidth, g, k),
                mouthRegion(g, k), out);
    }

    /** Shared by the combined effects: shrink mouth, then eyes, until the regions are disjoint. */
    static void separate(WarpRegion left, WarpRegion right, WarpRegion mouth, List<WarpRegion> out) {
        for (int i = 0; i < MAX_SHRINK_STEPS && touches(mouth, left, right); i++) {
            mouth = mouth.withRadiusScale(SHRINK);
        }
        for (int i = 0; i < MAX_SHRINK_STEPS && touches(mouth, left, right); i++) {
            left = left.withRadiusScale(SHRINK);
            right = right.withRadiusScale(SHRINK);
        }
        out.add(left);
        out.add(right);
        if (!touches(mouth, left, right)) {
            out.add(mouth);
        }
    }

    private static boolean touches(WarpRegion mouth, WarpRegion left, WarpRegion right) {
        return mouth.overlaps(left) || mouth.overlaps(right);
    }

    static WarpRegion eyeRegion(float cx, float cy, float eyeWidth, FaceGeometry g, float k) {
        float iod = g.interocularDistance;
        // Half the inter-ocular distance is the hard limit that keeps both regions apart.
        float rx = clamp(eyeWidth * 1.05f, iod * 0.25f, iod * 0.45f);
        float ry = rx * 0.85f;
        return new WarpRegion(cx, cy, rx, ry, g.rollRadians, EYE_STRENGTH * k);
    }

    static WarpRegion mouthRegion(FaceGeometry g, float k) {
        float rx = g.mouthWidth * 0.85f;
        float chinDist = (float) Math.hypot(g.chinX - g.mouthCenterX, g.chinY - g.mouthCenterY);
        float desired = g.mouthHeight * 0.8f + g.mouthWidth * 0.25f;
        float ry = clamp(desired, g.mouthWidth * 0.3f, Math.max(g.mouthWidth * 0.3f, chinDist * 0.75f));
        return new WarpRegion(g.mouthCenterX, g.mouthCenterY, rx, ry, g.rollRadians, MOUTH_STRENGTH * k);
    }

    /**
     * Funny Face eye: larger than the Big Eyes region and shifted towards the temple
     * ({@code side} -1 = eye on the viewer's left, +1 = right), so the eye is stretched outwards as
     * in the reference. The inner edge stays at most {@code FUNNY_EYE_MAX_RX - FUNNY_EYE_OUTWARD}
     * = 0.47 inter-ocular distances from the eye centre, so the two eye regions never meet.
     */
    static WarpRegion funnyEye(float cx, float cy, float eyeWidth, int side, FaceGeometry g, float k) {
        float iod = g.interocularDistance;
        float rx = clamp(eyeWidth * 1.6f, iod * 0.35f, iod * FUNNY_EYE_MAX_RX);
        float ry = rx * 0.8f;
        float shift = side * iod * FUNNY_EYE_OUTWARD;
        return new WarpRegion(cx + g.rightX * shift, cy + g.rightY * shift, rx, ry, g.rollRadians,
                FUNNY_EYE_STRENGTH_X * k, FUNNY_EYE_STRENGTH_Y * k);
    }

    /** Funny Face lips: a wide region so the lips spread towards the cheeks as in the reference. */
    static WarpRegion funnyMouth(FaceGeometry g, float k) {
        float rx = g.mouthWidth * 1.3f;
        float chinDist = (float) Math.hypot(g.chinX - g.mouthCenterX, g.chinY - g.mouthCenterY);
        float desired = g.mouthHeight * 1.0f + g.mouthWidth * 0.4f;
        float ry = clamp(desired, g.mouthWidth * 0.35f, Math.max(g.mouthWidth * 0.35f, chinDist * 0.85f));
        return new WarpRegion(g.mouthCenterX, g.mouthCenterY, rx, ry, g.rollRadians,
                FUNNY_MOUTH_STRENGTH_X * k, FUNNY_MOUTH_STRENGTH_Y * k);
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}

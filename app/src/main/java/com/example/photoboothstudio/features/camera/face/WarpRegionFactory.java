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

    /** Strength at intensity 1.0 (≈1.5× magnification at the centre). */
    public static final float EYE_STRENGTH = 0.35f;
    public static final float MOUTH_STRENGTH = 0.38f;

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
        List<WarpRegion> out = new ArrayList<>(2);
        if (effect == FaceEffect.BIG_EYES) {
            out.add(eyeRegion(g.leftEyeX, g.leftEyeY, g.leftEyeWidth, g, k));
            out.add(eyeRegion(g.rightEyeX, g.rightEyeY, g.rightEyeWidth, g, k));
        } else {
            out.add(mouthRegion(g, k));
        }
        return out;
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

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}

package com.example.photoboothstudio.features.camera.face;

/**
 * One bounded elliptical magnification region (Task 4/5, Funny Face).
 *
 * <p>Let {@code (u, v)} be the offset of an output point from the centre expressed in the
 * ellipse's own (rotated) axes and {@code t} the normalized elliptical distance (0 at the centre,
 * 1 on the border), {@code k = 1 - t²}. The source sample is the point with local offset
 * {@code (u * (1 - strengthX * k²), v * (1 - strengthY * k²))}. The factors are 1 on the border,
 * so the deformation is continuous and leaves everything outside the ellipse untouched. With
 * {@code strengthX == strengthY} this is the isotropic magnification of Big Eyes / Big Mouth;
 * a larger {@code strengthX} additionally stretches the feature along the ellipse's x axis (the
 * face's left-right axis), which Funny Face uses. Both strengths are clamped to
 * {@link #MAX_STRENGTH}; the Jacobian stays positive in that range (no fold-over, unit-tested).</p>
 *
 * <p>Pure Java: the CPU photo warp and the GPU shader use exactly this formula.</p>
 */
public final class WarpRegion {

    public static final float MAX_STRENGTH = 0.6f;

    public final float centerX;
    public final float centerY;
    /** Semi-axis along the rotated x axis. */
    public final float radiusX;
    /** Semi-axis along the rotated y axis. */
    public final float radiusY;
    /** Rotation of the ellipse in radians (head roll). */
    public final float angle;
    /** Strength along the ellipse x axis. */
    public final float strengthX;
    /** Strength along the ellipse y axis. */
    public final float strengthY;
    /** {@code max(strengthX, strengthY)}: 0 means the region changes nothing. */
    public final float strength;

    public WarpRegion(float centerX, float centerY, float radiusX, float radiusY, float angle,
                      float strength) {
        this(centerX, centerY, radiusX, radiusY, angle, strength, strength);
    }

    public WarpRegion(float centerX, float centerY, float radiusX, float radiusY, float angle,
                      float strengthX, float strengthY) {
        if (!Float.isFinite(centerX) || !Float.isFinite(centerY) || !Float.isFinite(angle)
                || !(radiusX > 0f) || !(radiusY > 0f) || !Float.isFinite(radiusX)
                || !Float.isFinite(radiusY)) {
            throw new IllegalArgumentException("invalid warp region");
        }
        this.centerX = centerX;
        this.centerY = centerY;
        this.radiusX = radiusX;
        this.radiusY = radiusY;
        this.angle = angle;
        this.strengthX = clampStrength(strengthX);
        this.strengthY = clampStrength(strengthY);
        this.strength = Math.max(this.strengthX, this.strengthY);
    }

    /** True when both axes use the same strength (plain magnification). */
    public boolean isIsotropic() {
        return strengthX == strengthY;
    }

    public static float clampStrength(float s) {
        if (!Float.isFinite(s) || s <= 0f) {
            return 0f;
        }
        return Math.min(s, MAX_STRENGTH);
    }

    /** Radius of the circle enclosing the ellipse. */
    public float boundingRadius() {
        return Math.max(radiusX, radiusY);
    }

    /** True when (x, y) lies strictly inside the ellipse (where the warp changes pixels). */
    public boolean contains(float x, float y) {
        float dx = x - centerX;
        float dy = y - centerY;
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        float lx = (dx * cos + dy * sin) / radiusX;
        float ly = (-dx * sin + dy * cos) / radiusY;
        return lx * lx + ly * ly < 1f;
    }

    /** Same centre, angle and strength; both radii multiplied by {@code factor} (> 0). */
    public WarpRegion withRadiusScale(float factor) {
        return new WarpRegion(centerX, centerY, radiusX * factor, radiusY * factor, angle,
                strengthX, strengthY);
    }

    /**
     * Conservative overlap test between two (rotated) ellipses. Two convex regions intersect only
     * if a boundary point of one lies inside the other or one contains the other's centre. The
     * boundaries are sampled densely on a 3 % inflated ellipse, so near-misses count as overlaps.
     */
    public boolean overlaps(WarpRegion o) {
        float reach = boundingRadius() + o.boundingRadius();
        if (Math.hypot(centerX - o.centerX, centerY - o.centerY) >= reach * 1.03f) {
            return false;
        }
        if (contains(o.centerX, o.centerY) || o.contains(centerX, centerY)) {
            return true;
        }
        return boundaryTouches(this, o) || boundaryTouches(o, this);
    }

    private static boolean boundaryTouches(WarpRegion a, WarpRegion b) {
        final int samples = 96;
        final float inflate = 1.03f;
        float cos = (float) Math.cos(a.angle);
        float sin = (float) Math.sin(a.angle);
        for (int i = 0; i < samples; i++) {
            double t = 2 * Math.PI * i / samples;
            float ex = (float) (a.radiusX * inflate * Math.cos(t));
            float ey = (float) (a.radiusY * inflate * Math.sin(t));
            float x = a.centerX + ex * cos - ey * sin;
            float y = a.centerY + ex * sin + ey * cos;
            if (b.contains(x, y)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Writes the source position for output point (x, y) into {@code out[0..1]}.
     * Returns {@code false} (and leaves out unchanged) when the point is outside the region.
     */
    public boolean sourceFor(float x, float y, float[] out) {
        float dx = x - centerX;
        float dy = y - centerY;
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        float lx = (dx * cos + dy * sin) / radiusX;
        float ly = (-dx * sin + dy * cos) / radiusY;
        float t2 = lx * lx + ly * ly;
        if (t2 >= 1f) {
            return false;
        }
        float k = 1f - t2;
        float kk = k * k;
        // Scale the local (rotated) offset per axis, then rotate back.
        float u = (dx * cos + dy * sin) * (1f - strengthX * kk);
        float v = (-dx * sin + dy * cos) * (1f - strengthY * kk);
        out[0] = centerX + u * cos - v * sin;
        out[1] = centerY + u * sin + v * cos;
        return true;
    }

    /** Returns a copy with geometry transformed into another space (strength unchanged). */
    public WarpRegion transformed(Mat3 m) {
        float cx = m.mapX(centerX, centerY);
        float cy = m.mapY(centerX, centerY);
        float s = m.meanScale();
        // Map the ellipse x-axis direction to recover the new angle.
        float ax = m.mapX(centerX + (float) Math.cos(angle), centerY + (float) Math.sin(angle)) - cx;
        float ay = m.mapY(centerX + (float) Math.cos(angle), centerY + (float) Math.sin(angle)) - cy;
        return new WarpRegion(cx, cy, radiusX * s, radiusY * s, (float) Math.atan2(ay, ax),
                strengthX, strengthY);
    }
}

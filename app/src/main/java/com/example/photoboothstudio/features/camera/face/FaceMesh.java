package com.example.photoboothstudio.features.camera.face;

import java.util.Arrays;

/**
 * Immutable set of face landmarks in one coordinate space.
 *
 * <p>The space is defined by whoever creates the mesh: normalized [0..1] coordinates of the
 * MediaPipe input image, pixel coordinates of a captured photo, or view coordinates of the
 * preview. Use {@link #transformed(Mat3)} or {@link #scaled(float, float)} to move between
 * spaces; never mix meshes from different spaces.</p>
 *
 * <p>Points are copied on construction, so a mesh can be shared between threads.</p>
 */
public final class FaceMesh {

    private final float[] xs;
    private final float[] ys;

    public FaceMesh(float[] xs, float[] ys) {
        if (xs == null || ys == null || xs.length != ys.length) {
            throw new IllegalArgumentException("xs/ys must be non-null and of equal length");
        }
        this.xs = Arrays.copyOf(xs, xs.length);
        this.ys = Arrays.copyOf(ys, ys.length);
    }

    /** Internal constructor that takes ownership of the arrays (no copy). */
    private FaceMesh(float[] xs, float[] ys, boolean owned) {
        this.xs = xs;
        this.ys = ys;
    }

    static FaceMesh wrap(float[] xs, float[] ys) {
        return new FaceMesh(xs, ys, true);
    }

    public int size() {
        return xs.length;
    }

    public float x(int index) {
        return xs[index];
    }

    public float y(int index) {
        return ys[index];
    }

    /**
     * True when the mesh has the full 468-point face topology and every coordinate is finite.
     * Iris points (468–477) are optional.
     */
    public boolean isValid() {
        if (xs.length < FaceLandmarkIndex.FACE_MESH_POINTS) {
            return false;
        }
        for (int i = 0; i < xs.length; i++) {
            if (!Float.isFinite(xs[i]) || !Float.isFinite(ys[i])) {
                return false;
            }
        }
        return true;
    }

    public boolean hasIris() {
        return xs.length >= FaceLandmarkIndex.FACE_MESH_WITH_IRIS_POINTS;
    }

    /** Returns a copy with every point multiplied by (sx, sy), e.g. normalized → pixels. */
    public FaceMesh scaled(float sx, float sy) {
        float[] nx = new float[xs.length];
        float[] ny = new float[ys.length];
        for (int i = 0; i < xs.length; i++) {
            nx[i] = xs[i] * sx;
            ny[i] = ys[i] * sy;
        }
        return wrap(nx, ny);
    }

    /** Returns a copy with every point mapped by the affine matrix. */
    public FaceMesh transformed(Mat3 m) {
        float[] nx = new float[xs.length];
        float[] ny = new float[ys.length];
        for (int i = 0; i < xs.length; i++) {
            nx[i] = m.mapX(xs[i], ys[i]);
            ny[i] = m.mapY(xs[i], ys[i]);
        }
        return wrap(nx, ny);
    }

    /** Axis-aligned bounds {minX, minY, maxX, maxY} of all points. */
    public float[] bounds() {
        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        for (int i = 0; i < xs.length; i++) {
            minX = Math.min(minX, xs[i]);
            minY = Math.min(minY, ys[i]);
            maxX = Math.max(maxX, xs[i]);
            maxY = Math.max(maxY, ys[i]);
        }
        return new float[]{minX, minY, maxX, maxY};
    }

    /** Center of the bounds; used by the tracker. */
    public float centerX() {
        float[] b = bounds();
        return (b[0] + b[2]) * 0.5f;
    }

    public float centerY() {
        float[] b = bounds();
        return (b[1] + b[3]) * 0.5f;
    }

    /** Exponential blend {@code this + alpha * (target - this)}; meshes must have equal size. */
    public FaceMesh blendTowards(FaceMesh target, float alpha) {
        if (target.size() != size()) {
            return target;
        }
        float[] nx = new float[xs.length];
        float[] ny = new float[ys.length];
        for (int i = 0; i < xs.length; i++) {
            nx[i] = xs[i] + alpha * (target.xs[i] - xs[i]);
            ny[i] = ys[i] + alpha * (target.ys[i] - ys[i]);
        }
        return wrap(nx, ny);
    }
}

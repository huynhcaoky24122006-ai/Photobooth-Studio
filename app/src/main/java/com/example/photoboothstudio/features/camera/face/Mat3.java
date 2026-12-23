package com.example.photoboothstudio.features.camera.face;

/**
 * Minimal immutable 2D affine matrix in the same row-major layout as
 * {@code android.graphics.Matrix#getValues} ({@code [sx, kx, tx, ky, sy, ty, 0, 0, 1]}).
 *
 * <p>Pure Java so coordinate transforms can be unit-tested on the JVM. Perspective terms are
 * ignored (CameraX sensor/buffer/view transforms are affine).</p>
 */
public final class Mat3 {

    public static final Mat3 IDENTITY = new Mat3(1, 0, 0, 0, 1, 0);

    // x' = a*x + b*y + c ; y' = d*x + e*y + f
    private final float a, b, c, d, e, f;

    public Mat3(float a, float b, float c, float d, float e, float f) {
        this.a = a;
        this.b = b;
        this.c = c;
        this.d = d;
        this.e = e;
        this.f = f;
    }

    /** From {@code android.graphics.Matrix#getValues} output. */
    public static Mat3 fromValues(float[] v) {
        if (v == null || v.length < 6) {
            throw new IllegalArgumentException("need 9 matrix values");
        }
        return new Mat3(v[0], v[1], v[2], v[3], v[4], v[5]);
    }

    public float[] toValues() {
        return new float[]{a, b, c, d, e, f, 0f, 0f, 1f};
    }

    public static Mat3 translate(float tx, float ty) {
        return new Mat3(1, 0, tx, 0, 1, ty);
    }

    public static Mat3 scale(float sx, float sy) {
        return new Mat3(sx, 0, 0, 0, sy, 0);
    }

    /** Rotation by {@code degrees} (clockwise on a y-down screen for positive values). */
    public static Mat3 rotate(float degrees) {
        double r = Math.toRadians(degrees);
        float cos = (float) Math.cos(r);
        float sin = (float) Math.sin(r);
        // Snap tiny values so 90° rotations are exact.
        if (Math.abs(cos) < 1e-6f) cos = 0f;
        if (Math.abs(sin) < 1e-6f) sin = 0f;
        return new Mat3(cos, -sin, 0, sin, cos, 0);
    }

    /** Returns {@code other ∘ this}: first apply this, then {@code other}. */
    public Mat3 then(Mat3 other) {
        return new Mat3(
                other.a * a + other.b * d,
                other.a * b + other.b * e,
                other.a * c + other.b * f + other.c,
                other.d * a + other.e * d,
                other.d * b + other.e * e,
                other.d * c + other.e * f + other.f);
    }

    public float determinant() {
        return a * e - b * d;
    }

    /** Inverse, or {@code null} when the matrix is singular. */
    public Mat3 invert() {
        float det = determinant();
        if (Math.abs(det) < 1e-12f || !Float.isFinite(det)) {
            return null;
        }
        float inv = 1f / det;
        float na = e * inv;
        float nb = -b * inv;
        float nd = -d * inv;
        float ne = a * inv;
        float nc = -(na * c + nb * f);
        float nf = -(nd * c + ne * f);
        return new Mat3(na, nb, nc, nd, ne, nf);
    }

    public float mapX(float x, float y) {
        return a * x + b * y + c;
    }

    public float mapY(float x, float y) {
        return d * x + e * y + f;
    }

    /** Average scale factor (sqrt of |det|); used to convert lengths between spaces. */
    public float meanScale() {
        return (float) Math.sqrt(Math.abs(determinant()));
    }

    /** True when the transform flips handedness (mirror). */
    public boolean isMirroring() {
        return determinant() < 0f;
    }

    @Override
    public String toString() {
        return "Mat3[" + a + ", " + b + ", " + c + "; " + d + ", " + e + ", " + f + "]";
    }
}

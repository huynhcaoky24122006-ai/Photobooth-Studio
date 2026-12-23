package com.example.photoboothstudio.features.camera.face;

import static com.example.photoboothstudio.features.camera.face.FaceLandmarkIndex.*;

/**
 * Deterministic synthetic landmark fixtures for pure geometry unit tests ONLY.
 *
 * <p>They place the landmarks that the geometry code reads at anatomically plausible positions of
 * an upright frontal face, then apply a similarity transform (scale, roll, translation, optional
 * mirror). They are NOT evidence that face detection works; real-model checks live in
 * {@code FaceLandmarkerRealModelInstrumentedTest}. Unused points are placed at the face centre.</p>
 */
final class FaceMeshFixtures {

    private FaceMeshFixtures() {
    }

    /**
     * Canonical face in a unit frame: x to the viewer's right, y down, origin between the eyes,
     * inter-ocular distance 1. Eye A (index 33…) is on the viewer's left like an un-mirrored photo.
     */
    static float[][] canonical(boolean mouthOpen) {
        int n = FACE_MESH_WITH_IRIS_POINTS;
        float[] xs = new float[n];
        float[] ys = new float[n];
        for (int i = 0; i < n; i++) {
            xs[i] = 0f;
            ys[i] = 0.6f;
        }
        set(xs, ys, EYE_A_OUTER, -0.75f, 0f);
        set(xs, ys, EYE_A_INNER, -0.25f, 0f);
        set(xs, ys, EYE_A_UPPER, -0.5f, -0.08f);
        set(xs, ys, EYE_A_LOWER, -0.5f, 0.08f);
        set(xs, ys, EYE_A_IRIS, -0.5f, 0f);
        set(xs, ys, EYE_B_OUTER, 0.75f, 0f);
        set(xs, ys, EYE_B_INNER, 0.25f, 0f);
        set(xs, ys, EYE_B_UPPER, 0.5f, -0.08f);
        set(xs, ys, EYE_B_LOWER, 0.5f, 0.08f);
        set(xs, ys, EYE_B_IRIS, 0.5f, 0f);
        set(xs, ys, FOREHEAD_TOP, 0f, -0.9f);
        set(xs, ys, CHIN, 0f, 1.6f);
        set(xs, ys, NOSE_TIP, 0f, 0.55f);
        set(xs, ys, NOSE_BRIDGE, 0f, 0f);
        set(xs, ys, FACE_SIDE_A, -1.15f, 0.3f);
        set(xs, ys, FACE_SIDE_B, 1.15f, 0.3f);
        float lipHalf = mouthOpen ? 0.25f : 0.1f;
        // Outer lip ring: an ellipse centred at (0, 1.05).
        for (int k = 0; k < OUTER_LIPS.length; k++) {
            double a = 2 * Math.PI * k / OUTER_LIPS.length;
            set(xs, ys, OUTER_LIPS[k], (float) (0.42 * Math.cos(a)), (float) (1.05 + lipHalf * Math.sin(a)));
        }
        set(xs, ys, MOUTH_CORNER_A, -0.42f, 1.05f);
        set(xs, ys, MOUTH_CORNER_B, 0.42f, 1.05f);
        set(xs, ys, UPPER_LIP_TOP, 0f, 1.05f - lipHalf);
        set(xs, ys, LOWER_LIP_BOTTOM, 0f, 1.05f + lipHalf);
        return new float[][]{xs, ys};
    }

    /** Face with inter-ocular distance {@code scale}, rolled by {@code rollDeg}, eyes' midpoint at (cx, cy). */
    static FaceMesh face(float cx, float cy, float scale, float rollDeg, boolean mirror, boolean mouthOpen) {
        float[][] c = canonical(mouthOpen);
        Mat3 m = Mat3.scale(mirror ? -scale : scale, scale)
                .then(Mat3.rotate(rollDeg))
                .then(Mat3.translate(cx, cy));
        float[] xs = new float[c[0].length];
        float[] ys = new float[c[0].length];
        for (int i = 0; i < xs.length; i++) {
            xs[i] = m.mapX(c[0][i], c[1][i]);
            ys[i] = m.mapY(c[0][i], c[1][i]);
        }
        return new FaceMesh(xs, ys);
    }

    static FaceMesh face(float cx, float cy, float scale) {
        return face(cx, cy, scale, 0f, false, false);
    }

    private static void set(float[] xs, float[] ys, int i, float x, float y) {
        xs[i] = x;
        ys[i] = y;
    }
}

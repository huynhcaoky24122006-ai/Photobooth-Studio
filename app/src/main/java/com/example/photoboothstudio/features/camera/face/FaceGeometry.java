package com.example.photoboothstudio.features.camera.face;

import static com.example.photoboothstudio.features.camera.face.FaceLandmarkIndex.*;

/**
 * Face measurements derived from real landmarks in one target space (view, photo or GPU buffer).
 *
 * <p>The face frame is built from the landmarks themselves, so it is correct for front (mirrored)
 * and back cameras alike: {@code right} points from the eye on the viewer's left to the eye on the
 * viewer's right, {@code up} points from the chin towards the forehead and is perpendicular to
 * {@code right}. Head roll is the angle of {@code right}.</p>
 */
public final class FaceGeometry {

    /** Eye centers ordered left → right as seen in the target space. */
    public final float leftEyeX, leftEyeY, rightEyeX, rightEyeY;
    /** Eye widths (corner to corner) matching the ordered eyes. */
    public final float leftEyeWidth, rightEyeWidth;
    public final float leftEyeOpenness, rightEyeOpenness;
    /** Outer eye corners ordered left → right. */
    public final float outerLeftX, outerLeftY, outerRightX, outerRightY;
    /** Unit vectors of the face frame. */
    public final float rightX, rightY, upX, upY;
    /** Roll angle of the face in radians (0 = upright). */
    public final float rollRadians;
    public final float interocularDistance;
    public final float faceWidth;
    public final float faceHeight;
    public final float foreheadX, foreheadY;
    public final float chinX, chinY;
    public final float noseBridgeX, noseBridgeY;
    public final float noseTipX, noseTipY;
    public final float mouthCenterX, mouthCenterY;
    public final float mouthWidth;
    /** Distance between outer upper and lower lip edges. */
    public final float mouthHeight;
    /** Upper-lip top and mouth corners (target space; corners ordered left → right). */
    public final float upperLipX, upperLipY;
    public final float mouthLeftX, mouthLeftY, mouthRightX, mouthRightY;
    /**
     * The landmarks this geometry was computed from, in the same target space. Used by effects
     * that follow contours (face oval, eye outlines); never modified.
     */
    public final FaceMesh mesh;

    private FaceGeometry(Builder b) {
        leftEyeX = b.leftEyeX;
        leftEyeY = b.leftEyeY;
        rightEyeX = b.rightEyeX;
        rightEyeY = b.rightEyeY;
        leftEyeWidth = b.leftEyeWidth;
        rightEyeWidth = b.rightEyeWidth;
        leftEyeOpenness = b.leftEyeOpenness;
        rightEyeOpenness = b.rightEyeOpenness;
        outerLeftX = b.outerLeftX;
        outerLeftY = b.outerLeftY;
        outerRightX = b.outerRightX;
        outerRightY = b.outerRightY;
        rightX = b.rightX;
        rightY = b.rightY;
        upX = b.upX;
        upY = b.upY;
        rollRadians = b.roll;
        interocularDistance = b.interocular;
        faceWidth = b.faceWidth;
        faceHeight = b.faceHeight;
        foreheadX = b.foreheadX;
        foreheadY = b.foreheadY;
        chinX = b.chinX;
        chinY = b.chinY;
        noseBridgeX = b.noseBridgeX;
        noseBridgeY = b.noseBridgeY;
        noseTipX = b.noseTipX;
        noseTipY = b.noseTipY;
        upperLipX = b.upperLipX;
        upperLipY = b.upperLipY;
        mouthLeftX = b.mouthLeftX;
        mouthLeftY = b.mouthLeftY;
        mouthRightX = b.mouthRightX;
        mouthRightY = b.mouthRightY;
        mesh = b.mesh;
        mouthCenterX = b.mouthX;
        mouthCenterY = b.mouthY;
        mouthWidth = b.mouthWidth;
        mouthHeight = b.mouthHeight;
    }

    /**
     * Computes the geometry, or returns {@code null} when the mesh is incomplete, contains
     * non-finite values or is degenerate (zero-size face).
     */
    public static FaceGeometry from(FaceMesh mesh) {
        if (mesh == null || !mesh.isValid()) {
            return null;
        }
        boolean iris = mesh.hasIris();
        float aX = iris ? mesh.x(EYE_A_IRIS) : mid(mesh.x(EYE_A_OUTER), mesh.x(EYE_A_INNER));
        float aY = iris ? mesh.y(EYE_A_IRIS) : mid(mesh.y(EYE_A_OUTER), mesh.y(EYE_A_INNER));
        float bX = iris ? mesh.x(EYE_B_IRIS) : mid(mesh.x(EYE_B_OUTER), mesh.x(EYE_B_INNER));
        float bY = iris ? mesh.y(EYE_B_IRIS) : mid(mesh.y(EYE_B_OUTER), mesh.y(EYE_B_INNER));
        float aW = dist(mesh, EYE_A_OUTER, EYE_A_INNER);
        float bW = dist(mesh, EYE_B_OUTER, EYE_B_INNER);
        float aOpen = dist(mesh, EYE_A_UPPER, EYE_A_LOWER);
        float bOpen = dist(mesh, EYE_B_UPPER, EYE_B_LOWER);

        float chinX = mesh.x(CHIN);
        float chinY = mesh.y(CHIN);
        float fhX = mesh.x(FOREHEAD_TOP);
        float fhY = mesh.y(FOREHEAD_TOP);
        float faceHeight = (float) Math.hypot(fhX - chinX, fhY - chinY);
        float faceWidth = dist(mesh, FACE_SIDE_A, FACE_SIDE_B);
        float interocular = (float) Math.hypot(bX - aX, bY - aY);
        if (faceHeight < 1e-6f || faceWidth < 1e-6f || interocular < 1e-6f) {
            return null;
        }

        // Rough "up" from the chin to the forehead decides which eye is on the viewer's left.
        float roughUpX = (fhX - chinX) / faceHeight;
        float roughUpY = (fhY - chinY) / faceHeight;
        // On a y-down screen, rotating "up" by +90° gives "right": (x, y) -> (-y, x).
        float roughRightX = -roughUpY;
        float roughRightY = roughUpX;
        boolean aIsLeft = (bX - aX) * roughRightX + (bY - aY) * roughRightY >= 0f;

        Builder g = new Builder();
        if (aIsLeft) {
            g.leftEyeX = aX; g.leftEyeY = aY; g.rightEyeX = bX; g.rightEyeY = bY;
            g.leftEyeWidth = aW; g.rightEyeWidth = bW;
            g.leftEyeOpenness = aOpen; g.rightEyeOpenness = bOpen;
            g.outerLeftX = mesh.x(EYE_A_OUTER); g.outerLeftY = mesh.y(EYE_A_OUTER);
            g.outerRightX = mesh.x(EYE_B_OUTER); g.outerRightY = mesh.y(EYE_B_OUTER);
        } else {
            g.leftEyeX = bX; g.leftEyeY = bY; g.rightEyeX = aX; g.rightEyeY = aY;
            g.leftEyeWidth = bW; g.rightEyeWidth = aW;
            g.leftEyeOpenness = bOpen; g.rightEyeOpenness = aOpen;
            g.outerLeftX = mesh.x(EYE_B_OUTER); g.outerLeftY = mesh.y(EYE_B_OUTER);
            g.outerRightX = mesh.x(EYE_A_OUTER); g.outerRightY = mesh.y(EYE_A_OUTER);
        }
        g.rightX = (g.rightEyeX - g.leftEyeX) / interocular;
        g.rightY = (g.rightEyeY - g.leftEyeY) / interocular;
        // up = right rotated by -90° on a y-down screen: (x, y) -> (y, -x)
        g.upX = g.rightY;
        g.upY = -g.rightX;
        g.roll = (float) Math.atan2(g.rightY, g.rightX);
        g.interocular = interocular;
        g.faceWidth = faceWidth;
        g.faceHeight = faceHeight;
        g.foreheadX = fhX;
        g.foreheadY = fhY;
        g.chinX = chinX;
        g.chinY = chinY;
        g.noseBridgeX = mesh.x(NOSE_BRIDGE);
        g.noseBridgeY = mesh.y(NOSE_BRIDGE);
        g.noseTipX = mesh.x(NOSE_TIP);
        g.noseTipY = mesh.y(NOSE_TIP);
        g.upperLipX = mesh.x(UPPER_LIP_TOP);
        g.upperLipY = mesh.y(UPPER_LIP_TOP);
        boolean cornerAIsLeft = (mesh.x(MOUTH_CORNER_B) - mesh.x(MOUTH_CORNER_A)) * g.rightX
                + (mesh.y(MOUTH_CORNER_B) - mesh.y(MOUTH_CORNER_A)) * g.rightY >= 0f;
        int cl = cornerAIsLeft ? MOUTH_CORNER_A : MOUTH_CORNER_B;
        int cr = cornerAIsLeft ? MOUTH_CORNER_B : MOUTH_CORNER_A;
        g.mouthLeftX = mesh.x(cl);
        g.mouthLeftY = mesh.y(cl);
        g.mouthRightX = mesh.x(cr);
        g.mouthRightY = mesh.y(cr);
        g.mesh = mesh;

        float sx = 0f;
        float sy = 0f;
        for (int idx : OUTER_LIPS) {
            sx += mesh.x(idx);
            sy += mesh.y(idx);
        }
        g.mouthX = sx / OUTER_LIPS.length;
        g.mouthY = sy / OUTER_LIPS.length;
        g.mouthWidth = dist(mesh, MOUTH_CORNER_A, MOUTH_CORNER_B);
        g.mouthHeight = dist(mesh, UPPER_LIP_TOP, LOWER_LIP_BOTTOM);
        if (g.mouthWidth < 1e-6f) {
            return null;
        }
        return new FaceGeometry(g);
    }

    private static float mid(float p, float q) {
        return (p + q) * 0.5f;
    }

    private static float dist(FaceMesh m, int i, int j) {
        return (float) Math.hypot(m.x(i) - m.x(j), m.y(i) - m.y(j));
    }

    private static final class Builder {
        float leftEyeX, leftEyeY, rightEyeX, rightEyeY;
        float leftEyeWidth, rightEyeWidth, leftEyeOpenness, rightEyeOpenness;
        float outerLeftX, outerLeftY, outerRightX, outerRightY;
        float rightX, rightY, upX, upY, roll;
        float interocular, faceWidth, faceHeight;
        float foreheadX, foreheadY, chinX, chinY, noseBridgeX, noseBridgeY, noseTipX, noseTipY;
        float upperLipX, upperLipY, mouthLeftX, mouthLeftY, mouthRightX, mouthRightY;
        FaceMesh mesh;
        float mouthX, mouthY, mouthWidth, mouthHeight;
    }
}

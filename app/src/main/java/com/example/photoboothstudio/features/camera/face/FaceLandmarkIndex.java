package com.example.photoboothstudio.features.camera.face;

/**
 * Landmark indices of the MediaPipe Face Landmarker model in use
 * ({@code face_landmarker.task}, float16 v1: 468 face-mesh points + 10 iris points = 478).
 *
 * <p>"Left/right" follow MediaPipe's canonical face model, i.e. the <em>subject's</em> right eye
 * has the indices 33/133 and appears on the image's left side for an un-mirrored photo. Geometry
 * code never relies on this: it orders points by the face's own up/right axes.</p>
 */
public final class FaceLandmarkIndex {

    public static final int FACE_MESH_POINTS = 468;
    public static final int FACE_MESH_WITH_IRIS_POINTS = 478;

    /** Eye A (subject's right eye): outer/inner corner, upper/lower lid, iris center. */
    public static final int EYE_A_OUTER = 33;
    public static final int EYE_A_INNER = 133;
    public static final int EYE_A_UPPER = 159;
    public static final int EYE_A_LOWER = 145;
    public static final int EYE_A_IRIS = 468;

    /** Eye B (subject's left eye). */
    public static final int EYE_B_OUTER = 263;
    public static final int EYE_B_INNER = 362;
    public static final int EYE_B_UPPER = 386;
    public static final int EYE_B_LOWER = 374;
    public static final int EYE_B_IRIS = 473;

    public static final int FOREHEAD_TOP = 10;
    public static final int CHIN = 152;
    public static final int NOSE_TIP = 1;
    public static final int NOSE_BRIDGE = 168;
    /** Face oval extremes at cheek height. */
    public static final int FACE_SIDE_A = 234;
    public static final int FACE_SIDE_B = 454;

    /** Mouth corners and lip centers. */
    public static final int MOUTH_CORNER_A = 61;
    public static final int MOUTH_CORNER_B = 291;
    public static final int UPPER_LIP_TOP = 0;
    public static final int LOWER_LIP_BOTTOM = 17;
    public static final int UPPER_LIP_INNER = 13;
    public static final int LOWER_LIP_INNER = 14;

    /** Outer lip contour (MediaPipe FACEMESH_LIPS outer ring). */
    public static final int[] OUTER_LIPS = {
            61, 146, 91, 181, 84, 17, 314, 405, 321, 375, 291,
            409, 270, 269, 267, 0, 37, 39, 40, 185
    };

    private FaceLandmarkIndex() {
    }
}

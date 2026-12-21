package com.example.photoboothstudio.features.camera.face;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Task 3: landmark geometry and accessory placement with deterministic fixtures. */
public class FaceGeometryAndAccessoryTest {

    @Test
    public void upright_measurementsFollowLandmarks() {
        FaceGeometry g = FaceGeometry.from(FaceMeshFixtures.face(500, 400, 100));
        assertNotNull(g);
        assertEquals(450f, g.leftEyeX, 0.01f);
        assertEquals(550f, g.rightEyeX, 0.01f);
        assertEquals(100f, g.interocularDistance, 0.01f);
        assertEquals(0f, g.rollRadians, 1e-4f);
        assertEquals(0f, g.upX, 1e-4f);
        assertEquals(-1f, g.upY, 1e-4f); // up is towards smaller y on screen
        assertEquals(230f, g.faceWidth, 0.01f);
        assertEquals(250f, g.faceHeight, 0.01f);
        assertEquals(500f, g.mouthCenterX, 0.5f);
        assertEquals(505f, g.mouthCenterY, 0.5f);
        assertEquals(84f, g.mouthWidth, 0.01f);
    }

    @Test
    public void mirrored_eyesAreStillOrderedLeftToRight() {
        FaceGeometry g = FaceGeometry.from(FaceMeshFixtures.face(500, 400, 100, 0f, true, false));
        assertNotNull(g);
        assertTrue(g.leftEyeX < g.rightEyeX);
        assertEquals(0f, g.rollRadians, 1e-4f);
        assertEquals(-1f, g.upY, 1e-4f);
    }

    @Test
    public void headTilt_rollMatchesFaceRotation() {
        for (float roll : new float[]{-35f, -10f, 20f, 45f}) {
            FaceGeometry g = FaceGeometry.from(FaceMeshFixtures.face(300, 300, 80, roll, false, false));
            assertEquals(roll, (float) Math.toDegrees(g.rollRadians), 0.01f);
            FaceGeometry gm = FaceGeometry.from(FaceMeshFixtures.face(300, 300, 80, roll, true, false));
            assertEquals("mirrored roll " + roll, roll, (float) Math.toDegrees(gm.rollRadians), 0.01f);
        }
    }

    @Test
    public void invalidMeshes_returnNull() {
        assertNull(FaceGeometry.from(null));
        assertNull(FaceGeometry.from(new FaceMesh(new float[100], new float[100])));
        FaceMesh good = FaceMeshFixtures.face(10, 10, 5);
        float[] xs = new float[good.size()];
        float[] ys = new float[good.size()];
        for (int i = 0; i < xs.length; i++) {
            xs[i] = good.x(i);
            ys[i] = good.y(i);
        }
        xs[FaceLandmarkIndex.CHIN] = Float.NaN;
        assertNull(FaceGeometry.from(new FaceMesh(xs, ys)));
        float[] zeros = new float[478];
        assertNull("degenerate face", FaceGeometry.from(new FaceMesh(zeros, zeros)));
    }

    @Test
    public void withoutIris_usesEyeCornerMidpoints() {
        FaceMesh full = FaceMeshFixtures.face(500, 400, 100);
        float[] xs = new float[468];
        float[] ys = new float[468];
        for (int i = 0; i < 468; i++) {
            xs[i] = full.x(i);
            ys[i] = full.y(i);
        }
        FaceGeometry g = FaceGeometry.from(new FaceMesh(xs, ys));
        assertNotNull(g);
        assertEquals(450f, g.leftEyeX, 0.01f);
    }

    @Test
    public void glasses_anchorAtEyesAndRotateWithHead() {
        float assetW = 640, assetH = 224;
        for (float roll : new float[]{0f, 25f}) {
            FaceGeometry g = FaceGeometry.from(FaceMeshFixtures.face(400, 300, 100, roll, false, false));
            Mat3 m = AccessoryPlacement.assetToTarget(FaceEffect.GLASSES, g, assetW, assetH);
            AccessoryPlacement.Spec s = AccessoryPlacement.specFor(FaceEffect.GLASSES);
            // The artwork's anchor lands exactly between the eyes.
            assertEquals(400f, m.mapX(s.anchorX * assetW, s.anchorY * assetH), 0.01f);
            assertEquals(300f, m.mapY(s.anchorX * assetW, s.anchorY * assetH), 0.01f);
            // The artwork's horizontal axis follows the eye line.
            float dx = m.mapX(assetW, 0) - m.mapX(0, 0);
            float dy = m.mapY(assetW, 0) - m.mapY(0, 0);
            assertEquals(roll, (float) Math.toDegrees(Math.atan2(dy, dx)), 0.01f);
            // Width = outer eye corners (150 px) × factor.
            assertEquals(150f * s.widthFactor, (float) Math.hypot(dx, dy), 0.05f);
        }
    }

    @Test
    public void headwear_sitsAboveForeheadAndScalesWithFace() {
        FaceGeometry small = FaceGeometry.from(FaceMeshFixtures.face(400, 300, 50));
        FaceGeometry big = FaceGeometry.from(FaceMeshFixtures.face(400, 300, 100));
        for (FaceEffect e : Arrays.asList(FaceEffect.CAT_EARS, FaceEffect.FROG_HAT)) {
            float[] a = AccessoryPlacement.faceAnchor(e, big);
            assertTrue(e + " above forehead", a[1] < big.foreheadY);
            assertEquals(400f, a[0], 0.01f);
            assertEquals(2f, AccessoryPlacement.targetWidth(e, big) / AccessoryPlacement.targetWidth(e, small), 1e-4f);
        }
    }

    @Test
    public void headwear_tiltedFace_anchorMovesAlongFaceUpAxis() {
        FaceGeometry g = FaceGeometry.from(FaceMeshFixtures.face(400, 300, 100, 30f, false, false));
        float[] a = AccessoryPlacement.faceAnchor(FaceEffect.CAT_EARS, g);
        float vx = a[0] - g.foreheadX;
        float vy = a[1] - g.foreheadY;
        // Offset is parallel to the face's up vector (cross product ≈ 0, dot > 0).
        assertEquals(0f, vx * g.upY - vy * g.upX, 0.01f);
        assertTrue(vx * g.upX + vy * g.upY > 0);
    }

    @Test
    public void nonAccessoryOrMissingInputs_returnNull() {
        FaceGeometry g = FaceGeometry.from(FaceMeshFixtures.face(400, 300, 100));
        assertNull(AccessoryPlacement.assetToTarget(FaceEffect.BIG_EYES, g, 10, 10));
        assertNull(AccessoryPlacement.assetToTarget(FaceEffect.GLASSES, null, 10, 10));
        assertNull(AccessoryPlacement.assetToTarget(FaceEffect.GLASSES, g, 0, 10));
    }
}

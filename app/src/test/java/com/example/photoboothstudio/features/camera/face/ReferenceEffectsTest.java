package com.example.photoboothstudio.features.camera.face;

import com.example.photoboothstudio.features.camera.face.gpu.WarpShaderAccess;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static com.example.photoboothstudio.features.camera.face.FaceLandmarkIndex.EYE_A_CONTOUR;
import static com.example.photoboothstudio.features.camera.face.FaceLandmarkIndex.EYE_B_CONTOUR;
import static com.example.photoboothstudio.features.camera.face.FaceLandmarkIndex.FACE_OVAL;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Effects reproduced from reference_images/: Funny Face (image 1, warp), Robot Cat (image 2,
 * procedural mask) and Pig (image 3, artwork). Landmarks come from the deterministic geometry
 * fixtures; these tests check geometry and pixel logic, not face detection.
 */
public class ReferenceEffectsTest {

    private final float[] out = new float[2];

    private static FaceGeometry geo(float cx, float cy, float iod, float roll, boolean mirror, boolean open) {
        return FaceGeometry.from(FaceMeshFixtures.face(cx, cy, iod, roll, mirror, open));
    }

    private static List<WarpRegion> funny(FaceGeometry g) {
        return WarpRegionFactory.regionsFor(FaceEffect.FUNNY_FACE, g, 1f);
    }

    /**
     * Fixture face with the contours the robot cat follows (face oval on an ellipse around the
     * face, eye rings around each eye), placed in the canonical frame and transformed like
     * FaceMeshFixtures.face.
     */
    static FaceMesh contourFace(float cx, float cy, float scale, float rollDeg, boolean mirror) {
        float[][] c = FaceMeshFixtures.canonical(false);
        float[] xs = c[0];
        float[] ys = c[1];
        for (int k = 0; k < FACE_OVAL.length; k++) {
            // Clockwise from the top (index 10 at the forehead top, (0, -0.9)), centred at (0, 0.35).
            double a = -Math.PI / 2 + 2 * Math.PI * k / FACE_OVAL.length;
            xs[FACE_OVAL[k]] = (float) (1.15 * Math.cos(a));
            ys[FACE_OVAL[k]] = (float) (0.35 + 1.25 * Math.sin(a));
        }
        for (int k = 0; k < EYE_A_CONTOUR.length; k++) {
            double a = Math.PI + 2 * Math.PI * k / EYE_A_CONTOUR.length;
            xs[EYE_A_CONTOUR[k]] = (float) (-0.5 + 0.25 * Math.cos(a));
            ys[EYE_A_CONTOUR[k]] = (float) (0.08 * Math.sin(a));
            xs[EYE_B_CONTOUR[k]] = (float) (0.5 - 0.25 * Math.cos(a));
            ys[EYE_B_CONTOUR[k]] = (float) (0.08 * Math.sin(a));
        }
        Mat3 m = Mat3.scale(mirror ? -scale : scale, scale).then(Mat3.rotate(rollDeg)).then(Mat3.translate(cx, cy));
        float[] tx = new float[xs.length];
        float[] ty = new float[ys.length];
        for (int i = 0; i < xs.length; i++) {
            tx[i] = m.mapX(xs[i], ys[i]);
            ty[i] = m.mapY(xs[i], ys[i]);
        }
        return new FaceMesh(tx, ty);
    }

    // ---------------- Effect definitions ----------------

    @Test
    public void newEffects_areDistinctAndCorrectlyClassified() {
        assertTrue(FaceEffect.FUNNY_FACE.isWarp());
        assertFalse(FaceEffect.FUNNY_FACE.isAccessory());
        assertTrue(FaceEffect.PIG.isAccessory());
        assertFalse(FaceEffect.PIG.isWarp());
        assertTrue(FaceEffect.ROBOT_CAT.isAccessory());
        assertFalse(FaceEffect.ROBOT_CAT.isWarp());
        List<FaceEffect> all = Arrays.asList(FaceEffect.values());
        for (FaceEffect kept : new FaceEffect[]{FaceEffect.GLASSES, FaceEffect.CAT_EARS, FaceEffect.FROG_HAT,
                FaceEffect.BIG_EYES, FaceEffect.BIG_MOUTH, FaceEffect.BIG_EYES_MOUTH}) {
            assertTrue("existing effect kept: " + kept, all.contains(kept));
        }
        // every effect has its own label (selection chips)
        java.util.Set<String> labels = new java.util.HashSet<>();
        for (FaceEffect e : all) {
            assertTrue("duplicate label " + e.getLabel(), labels.add(e.getLabel()));
        }
    }

    // ---------------- Funny Face (image 1) ----------------

    @Test
    public void funnyFace_eyesAndMouthSimultaneously_onLandmarks() {
        FaceGeometry g = geo(500, 400, 100, 0f, false, false);
        List<WarpRegion> rs = funny(g);
        assertEquals(3, rs.size());
        // eye regions: on each eye, shifted towards the temple along the face's right axis
        float shift = g.interocularDistance * WarpRegionFactory.FUNNY_EYE_OUTWARD;
        assertEquals(g.leftEyeX - shift, rs.get(0).centerX, 1e-3f);
        assertEquals(g.leftEyeY, rs.get(0).centerY, 1e-3f);
        assertEquals(g.rightEyeX + shift, rs.get(1).centerX, 1e-3f);
        assertTrue(rs.get(0).contains(g.leftEyeX, g.leftEyeY));
        assertTrue(rs.get(1).contains(g.rightEyeX, g.rightEyeY));
        assertEquals(g.mouthCenterX, rs.get(2).centerX, 1e-3f);
        assertEquals(g.mouthCenterY, rs.get(2).centerY, 1e-3f);
        for (WarpRegion r : rs) {
            assertFalse("funny face stretches sideways", r.isIsotropic());
            assertTrue(r.strengthX > r.strengthY);
        }
        assertDisjoint(rs);
    }

    @Test
    public void funnyFace_strongerThanBigEyesMouth_andWider() {
        FaceGeometry g = geo(500, 400, 100, 0f, false, false);
        List<WarpRegion> f = funny(g);
        List<WarpRegion> c = WarpRegionFactory.regionsFor(FaceEffect.BIG_EYES_MOUTH, g, 1f);
        for (int i = 0; i < 3; i++) {
            assertTrue(f.get(i).strengthX > c.get(i).strength);
            assertTrue(f.get(i).radiusX >= c.get(i).radiusX);
        }
    }

    @Test
    public void funnyFace_stretchesHorizontallyMoreThanVertically() {
        FaceGeometry g = geo(500, 400, 100, 0f, false, false);
        WarpRegion eye = funny(g).get(0);
        float d = 5f;
        // A point d px to the right of the centre samples from closer to the centre than a point
        // d px below it: the sideways magnification is larger.
        assertTrue(eye.sourceFor(eye.centerX + d, eye.centerY, out));
        float horizontal = Math.abs(out[0] - eye.centerX);
        assertTrue(eye.sourceFor(eye.centerX, eye.centerY + d, out));
        float vertical = Math.abs(out[1] - eye.centerY);
        assertTrue(horizontal < vertical);
        float kx = 1 - (d / eye.radiusX) * (d / eye.radiusX);
        float ky = 1 - (d / eye.radiusY) * (d / eye.radiusY);
        assertEquals(d * (1 - eye.strengthX * kx * kx), horizontal, 1e-3f);
        assertEquals(d * (1 - eye.strengthY * ky * ky), vertical, 1e-3f);
    }

    @Test
    public void funnyFace_followsRollAndMirror() {
        for (float roll : new float[]{-35f, 0f, 20f, 40f}) {
            for (boolean mirror : new boolean[]{false, true}) {
                FaceGeometry g = geo(400, 400, 90, roll, mirror, true);
                List<WarpRegion> rs = funny(g);
                assertEquals(3, rs.size());
                for (WarpRegion r : rs) {
                    assertEquals(g.rollRadians, r.angle, 1e-5f);
                }
                assertTrue(rs.get(0).contains(g.leftEyeX, g.leftEyeY));
                assertTrue(rs.get(1).contains(g.rightEyeX, g.rightEyeY));
                assertTrue(rs.get(2).contains(g.mouthCenterX, g.mouthCenterY));
                assertDisjoint(rs);
            }
        }
    }

    @Test
    public void anisotropicWarp_hasNoFoldOver() {
        WarpRegion r = new WarpRegion(0, 0, 50, 35, 0.4f, WarpRegion.MAX_STRENGTH, 0.2f);
        WarpRegion q = new WarpRegion(0, 0, 50, 35, -0.7f, 0.1f, WarpRegion.MAX_STRENGTH);
        for (WarpRegion w : new WarpRegion[]{r, q}) {
            float h = 0.25f;
            for (float y = -50; y <= 50; y += 1.7f) {
                for (float x = -50; x <= 50; x += 1.7f) {
                    float[] p0 = src(w, x, y), px = src(w, x + h, y), py = src(w, x, y + h);
                    float j = (px[0] - p0[0]) * (py[1] - p0[1]) - (px[1] - p0[1]) * (py[0] - p0[0]);
                    assertTrue("Jacobian must stay positive at " + x + "," + y, j > 0f);
                }
            }
        }
    }

    @Test
    public void isotropicConstructor_matchesOriginalFormula() {
        WarpRegion r = new WarpRegion(100, 80, 40, 30, 0.3f, 0.35f);
        assertTrue(r.isIsotropic());
        for (float y = 50; y <= 110; y += 3) {
            for (float x = 60; x <= 140; x += 3) {
                if (!r.sourceFor(x, y, out)) {
                    continue;
                }
                float dx = x - 100, dy = y - 80;
                float c = (float) Math.cos(0.3), s = (float) Math.sin(0.3);
                float lx = (dx * c + dy * s) / 40, ly = (-dx * s + dy * c) / 30;
                float k = 1 - (lx * lx + ly * ly);
                float f = 1 - 0.35f * k * k;
                assertEquals(100 + dx * f, out[0], 1e-3f);
                assertEquals(80 + dy * f, out[1], 1e-3f);
            }
        }
    }

    @Test
    public void transformAndShrink_keepBothStrengths() {
        WarpRegion r = new WarpRegion(10, 10, 20, 10, 0f, 0.5f, 0.3f);
        WarpRegion t = r.transformed(Mat3.scale(2f, 2f).then(Mat3.rotate(30f)));
        assertEquals(0.5f, t.strengthX, 1e-6f);
        assertEquals(0.3f, t.strengthY, 1e-6f);
        WarpRegion s = r.withRadiusScale(0.9f);
        assertEquals(0.5f, s.strengthX, 1e-6f);
        assertEquals(0.3f, s.strengthY, 1e-6f);
        assertEquals(0.6f, new WarpRegion(0, 0, 1, 1, 0, 5f, 0.1f).strengthX, 1e-6f);
    }

    @Test
    public void funnyFace_multipleFacesAreIsolated() {
        FaceGeometry a = geo(250, 300, 80, 10f, false, true);
        FaceGeometry b = geo(650, 320, 100, -15f, true, false);
        List<WarpRegion> ra = funny(a);
        List<WarpRegion> rb = funny(b);
        List<WarpRegion> all = new ArrayList<>(ra);
        all.addAll(rb);
        assertDisjoint(all);
        // Regions of face A never touch face B's landmarks (and vice versa).
        for (WarpRegion r : ra) {
            assertFalse(r.contains(b.leftEyeX, b.leftEyeY));
            assertFalse(r.contains(b.mouthCenterX, b.mouthCenterY));
        }
        for (WarpRegion r : rb) {
            assertFalse(r.contains(a.rightEyeX, a.rightEyeY));
            assertFalse(r.contains(a.mouthCenterX, a.mouthCenterY));
        }
        // Each face's regions depend only on its own landmarks.
        assertEquals(ra.get(2).centerX, funny(a).get(2).centerX, 0f);
    }

    @Test
    public void funnyFace_cpuWarp_atImageBorder_isSafeAndLocal() {
        int w = 200, h = 160;
        int[] src = new int[w * h];
        for (int i = 0; i < src.length; i++) {
            src[i] = 0xFF000000 | (int) ((i * 2654435761L) & 0xFFFFFF);
        }
        int[] dst = new int[w * h];
        // Face mostly outside the image (eyes near the top-left corner).
        List<WarpRegion> rs = funny(geo(10, 5, 70, 25f, false, true));
        int touched = FaceWarpCpu.apply(src, dst, w, h, rs);
        assertTrue(touched > 0);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                boolean inside = false;
                for (WarpRegion r : rs) {
                    inside |= r.contains(x + 0.5f, y + 0.5f);
                }
                if (!inside) {
                    assertEquals(src[y * w + x], dst[y * w + x]);
                }
            }
        }
    }

    @Test
    public void funnyFace_shaderMatchesCpu() {
        FaceTracker t = new FaceTracker(false);
        FaceMesh m1 = FaceMeshFixtures.face(300, 250, 110, -22f, true, true);
        FaceMesh m2 = FaceMeshFixtures.face(720, 300, 90, 12f, false, false);
        FaceFrame f = new FaceFrame(1, 1_000_000_000L, 0, 1000, 1000, 0, 0, 1000, 1000,
                Mat3.IDENTITY.toValues(), false, t.update(Arrays.asList(m1, m2), 0), null, true, 20);
        LiveWarpPlanner.Plan plan = new LiveWarpPlanner.Plan(WarpShaderAccess.maxRegions());
        LiveWarpPlanner.plan(plan, f, FaceEffect.FUNNY_FACE, 1f, Mat3.IDENTITY.toValues(), 1000, 1000,
                1_000_000_000L, 0);
        assertEquals(6, plan.count);
        List<WarpRegion> rs = new ArrayList<>(funny(FaceGeometry.from(m1)));
        rs.addAll(funny(FaceGeometry.from(m2)));
        for (int y = 100; y < 520; y += 3) {
            for (int x = 150; x < 900; x += 3) {
                float sx = x, sy = y;
                for (WarpRegion r : rs) {
                    if (r.sourceFor(x, y, out)) {
                        sx = out[0];
                        sy = out[1];
                    }
                }
                float[] gpu = CombinedFaceEffectTest.shaderSource(plan, x, y);
                assertEquals(sx, gpu[0], 1e-2f);
                assertEquals(sy, gpu[1], 1e-2f);
            }
        }
    }

    // ---------------- Pig (image 3) ----------------

    @Test
    public void pig_hasEarsAndSnoutParts() {
        assertArrayEquals(new AccessoryPlacement.Part[]{AccessoryPlacement.Part.PIG_EARS,
                AccessoryPlacement.Part.PIG_SNOUT}, AccessoryPlacement.partsFor(FaceEffect.PIG));
        assertEquals(0, AccessoryPlacement.partsFor(FaceEffect.ROBOT_CAT).length);
        assertEquals(0, AccessoryPlacement.partsFor(FaceEffect.BIG_EYES).length);
        assertEquals(1, AccessoryPlacement.partsFor(FaceEffect.GLASSES).length);
        // multi-part effects are not reachable through the single-artwork API
        assertNull(AccessoryPlacement.assetToTarget(FaceEffect.PIG, geo(0, 0, 10, 0, false, false), 10, 10));
    }

    @Test
    public void pigSnout_sitsOnNoseTip_earsAboveForehead() {
        FaceGeometry g = geo(500, 400, 100, 0f, false, false);
        float[] snout = AccessoryPlacement.faceAnchor(AccessoryPlacement.Part.PIG_SNOUT, g);
        float noseToLip = (float) Math.hypot(g.upperLipX - g.noseTipX, g.upperLipY - g.noseTipY);
        assertEquals(g.noseTipX, snout[0], 1e-3f);
        assertTrue(snout[1] > g.noseTipY && snout[1] < g.noseTipY + noseToLip * 0.5f);
        float[] ears = AccessoryPlacement.faceAnchor(AccessoryPlacement.Part.PIG_EARS, g);
        assertTrue("ears above the forehead (y down)", ears[1] < g.foreheadY);
        assertTrue(AccessoryPlacement.targetWidth(AccessoryPlacement.Part.PIG_EARS, g) > g.faceWidth);
        float snoutW = AccessoryPlacement.targetWidth(AccessoryPlacement.Part.PIG_SNOUT, g);
        assertTrue(snoutW > g.mouthWidth * 0.8f && snoutW < g.faceWidth * 0.7f);
    }

    @Test
    public void pigParts_followRollScaleAndMirror() {
        for (boolean mirror : new boolean[]{false, true}) {
            FaceGeometry g = geo(400, 300, 80, 30f, mirror, false);
            FaceGeometry big = geo(400, 300, 160, 30f, mirror, false);
            for (AccessoryPlacement.Part p : AccessoryPlacement.partsFor(FaceEffect.PIG)) {
                Mat3 m = AccessoryPlacement.assetToTarget(p, g, 200, 100);
                assertNotNull(m);
                AccessoryPlacement.Spec s = AccessoryPlacement.specFor(p);
                float[] a = AccessoryPlacement.faceAnchor(p, g);
                assertEquals(a[0], m.mapX(s.anchorX * 200, s.anchorY * 100), 1e-2f);
                assertEquals(a[1], m.mapY(s.anchorX * 200, s.anchorY * 100), 1e-2f);
                // artwork x axis follows the face's right axis (roll)
                float dx = m.mapX(200, 0) - m.mapX(0, 0);
                float dy = m.mapY(200, 0) - m.mapY(0, 0);
                assertEquals(g.rollRadians, (float) Math.atan2(dy, dx), 1e-4f);
                assertEquals(2f, AccessoryPlacement.targetWidth(p, big) / AccessoryPlacement.targetWidth(p, g), 1e-4f);
            }
        }
    }

    // ---------------- Robot cat (image 2) ----------------

    @Test
    public void robotCat_layoutFollowsLandmarks() {
        FaceGeometry g = FaceGeometry.from(contourFace(500, 400, 100, 0f, false));
        RobotCatPainter.Layout l = RobotCatPainter.Layout.of(g);
        assertNotNull(l);
        // red nose on the nose tip
        assertEquals(g.noseTipX, l.noseX, 1e-3f);
        assertEquals(g.noseTipY, l.noseY, 1e-3f);
        // eye rings enclose the eyes, are placed slightly above them and do not overlap each other
        assertTrue(inEllipse(g.leftEyeX, g.leftEyeY, l.ringLeftCx, l.ringLeftCy, l.ringRx, l.ringRy, g.rollRadians));
        assertTrue(inEllipse(g.rightEyeX, g.rightEyeY, l.ringRightCx, l.ringRightCy, l.ringRx, l.ringRy, g.rollRadians));
        assertTrue(l.ringLeftCy < g.leftEyeY);
        assertTrue(l.ringRightCx - l.ringLeftCx > 2 * l.ringRx);
        // hood surrounds the whole face oval and reaches the chin
        for (int i = 0; i + 1 < l.faceOval.length; i += 2) {
            assertTrue(inEllipse(l.faceOval[i], l.faceOval[i + 1], l.hoodCx, l.hoodCy, l.hoodRx * 1.001f,
                    l.hoodRy * 1.001f, g.rollRadians));
        }
        assertTrue(l.hoodCy + l.hoodRy >= g.chinY);
        // the hood opening uncovers the hair: its top is above the forehead landmark
        float minY = Float.MAX_VALUE;
        for (int i = 1; i < l.hoodOpening.length; i += 2) {
            minY = Math.min(minY, l.hoodOpening[i]);
        }
        assertTrue(minY < g.foreheadY - 0.1f * g.faceHeight);
        // 3 whiskers per side, starting beside the nose and pointing outwards
        assertEquals(24, l.whiskers.length);
        for (int i = 0; i < 24; i += 4) {
            boolean leftSide = i < 12;
            float x0 = l.whiskers[i], x1 = l.whiskers[i + 2];
            assertTrue(leftSide ? x0 < g.noseTipX && x1 < x0 : x0 > g.noseTipX && x1 > x0);
        }
        // eye holes around the real eyes
        assertTrue(contains(l.eyeHoleLeft, g.mesh.x(FaceLandmarkIndex.EYE_A_IRIS), g.mesh.y(FaceLandmarkIndex.EYE_A_IRIS)));
        assertTrue(contains(l.eyeHoleRight, g.mesh.x(FaceLandmarkIndex.EYE_B_IRIS), g.mesh.y(FaceLandmarkIndex.EYE_B_IRIS)));
    }

    @Test
    public void robotCat_layoutRotatesWithHead_andScales() {
        FaceGeometry up = FaceGeometry.from(contourFace(500, 400, 100, 0f, false));
        FaceGeometry rolled = FaceGeometry.from(contourFace(500, 400, 100, 35f, true));
        FaceGeometry big = FaceGeometry.from(contourFace(500, 400, 200, 0f, false));
        RobotCatPainter.Layout a = RobotCatPainter.Layout.of(up);
        RobotCatPainter.Layout r = RobotCatPainter.Layout.of(rolled);
        RobotCatPainter.Layout b = RobotCatPainter.Layout.of(big);
        assertEquals(a.hoodRx, r.hoodRx, 1e-2f);
        assertEquals(a.ringRy, r.ringRy, 1e-3f);
        assertEquals(2f, b.hoodRx / a.hoodRx, 1e-3f);
        assertEquals(2f, b.noseRadius / a.noseRadius, 1e-3f);
        // the hood centre moves with the head: offset from the nose bridge is along the face's up axis
        float ox = r.hoodCx - rolled.noseBridgeX, oy = r.hoodCy - rolled.noseBridgeY;
        float len = (float) Math.hypot(ox, oy);
        assertEquals(1f, (ox * rolled.upX + oy * rolled.upY) / len, 1e-4f);
    }

    @Test
    public void robotCat_rejectsMissingGeometry() {
        assertNull(RobotCatPainter.Layout.of(null));
    }

    // ---------------- helpers ----------------

    private static float[] src(WarpRegion w, float x, float y) {
        float[] o = new float[2];
        if (!w.sourceFor(x, y, o)) {
            o[0] = x;
            o[1] = y;
        }
        return o;
    }

    private static boolean inEllipse(float x, float y, float cx, float cy, float rx, float ry, float angle) {
        float dx = x - cx, dy = y - cy;
        float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
        float lx = (dx * c + dy * s) / rx, ly = (-dx * s + dy * c) / ry;
        return lx * lx + ly * ly <= 1f;
    }

    /** Even-odd point-in-polygon. */
    static boolean contains(float[] poly, float x, float y) {
        boolean in = false;
        int n = poly.length / 2;
        for (int i = 0, j = n - 1; i < n; j = i++) {
            float xi = poly[2 * i], yi = poly[2 * i + 1], xj = poly[2 * j], yj = poly[2 * j + 1];
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) {
                in = !in;
            }
        }
        return in;
    }

    private static void assertDisjoint(List<WarpRegion> rs) {
        for (int i = 0; i < rs.size(); i++) {
            for (int j = i + 1; j < rs.size(); j++) {
                assertFalse("regions " + i + "/" + j + " overlap", rs.get(i).overlaps(rs.get(j)));
            }
        }
    }
}

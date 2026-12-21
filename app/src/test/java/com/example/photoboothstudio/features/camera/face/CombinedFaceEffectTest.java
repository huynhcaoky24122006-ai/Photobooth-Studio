package com.example.photoboothstudio.features.camera.face;

import com.example.photoboothstudio.features.camera.face.gpu.WarpShaderAccess;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * Big Eyes & Big Mouth (combined effect). Landmarks come from the deterministic geometry fixtures
 * (FaceMeshFixtures); these tests check geometry and pixel logic, not face detection.
 */
public class CombinedFaceEffectTest {

    private final float[] out = new float[2];

    private static FaceGeometry geo(float cx, float cy, float iod, float roll, boolean mirror, boolean open) {
        return FaceGeometry.from(FaceMeshFixtures.face(cx, cy, iod, roll, mirror, open));
    }

    private static List<WarpRegion> combined(FaceGeometry g) {
        return WarpRegionFactory.regionsFor(FaceEffect.BIG_EYES_MOUTH, g, 1f);
    }

    // ---------------- Effect definition ----------------

    @Test
    public void isDistinctSelectableWarpEffect() {
        FaceEffect e = FaceEffect.BIG_EYES_MOUTH;
        assertTrue(e.isWarp());
        assertFalse(e.isAccessory());
        assertEquals("Mắt & miệng to", e.getLabel());
        List<FaceEffect> all = Arrays.asList(FaceEffect.values());
        assertTrue(all.contains(FaceEffect.BIG_EYES));
        assertTrue(all.contains(FaceEffect.BIG_MOUTH));
        // NONE, 3 original accessories, PIG, ROBOT_CAT, BIG_EYES, BIG_MOUTH, BIG_EYES_MOUTH, FUNNY_FACE
        assertEquals(10, all.size());
    }

    // ---------------- Regions ----------------

    @Test
    public void producesBothEyesAndMouthSimultaneously() {
        FaceGeometry g = geo(500, 400, 100, 0f, false, false);
        List<WarpRegion> rs = combined(g);
        assertEquals(3, rs.size());
        WarpRegion l = rs.get(0), r = rs.get(1), m = rs.get(2);
        assertEquals(g.leftEyeX, l.centerX, 1e-3f);
        assertEquals(g.leftEyeY, l.centerY, 1e-3f);
        assertEquals(g.rightEyeX, r.centerX, 1e-3f);
        assertEquals(g.rightEyeY, r.centerY, 1e-3f);
        assertEquals(g.mouthCenterX, m.centerX, 1e-3f);
        assertEquals(g.mouthCenterY, m.centerY, 1e-3f);
        assertEquals(WarpRegionFactory.EYE_STRENGTH, l.strength, 1e-6f);
        assertEquals(WarpRegionFactory.EYE_STRENGTH, r.strength, 1e-6f);
        assertEquals(WarpRegionFactory.MOUTH_STRENGTH, m.strength, 1e-6f);
    }

    @Test
    public void withoutConflict_equalsUnionOfTheIndividualEffects() {
        FaceGeometry g = geo(500, 400, 100, 12f, false, false);
        List<WarpRegion> eyes = WarpRegionFactory.regionsFor(FaceEffect.BIG_EYES, g, 1f);
        List<WarpRegion> mouth = WarpRegionFactory.regionsFor(FaceEffect.BIG_MOUTH, g, 1f);
        List<WarpRegion> both = combined(g);
        assertSameRegion(eyes.get(0), both.get(0));
        assertSameRegion(eyes.get(1), both.get(1));
        assertSameRegion(mouth.get(0), both.get(2));
    }

    @Test
    public void leftAndRightEyeAreIndependent() {
        // Different eye widths per side (head turned slightly): each eye gets its own size.
        FaceMesh base = FaceMeshFixtures.face(500, 400, 100);
        float[] xs = new float[base.size()];
        float[] ys = new float[base.size()];
        for (int i = 0; i < xs.length; i++) {
            xs[i] = base.x(i);
            ys[i] = base.y(i);
        }
        // Narrow the right eye (inner corner moves outwards).
        xs[FaceLandmarkIndex.EYE_B_INNER] += 15f;
        FaceGeometry g = FaceGeometry.from(new FaceMesh(xs, ys));
        List<WarpRegion> rs = combined(g);
        assertNotEquals(rs.get(0).radiusX, rs.get(1).radiusX, 0.5f);
        // Each eye region contains its own eye centre and not the other.
        assertTrue(rs.get(0).contains(g.leftEyeX, g.leftEyeY));
        assertFalse(rs.get(0).contains(g.rightEyeX, g.rightEyeY));
        assertTrue(rs.get(1).contains(g.rightEyeX, g.rightEyeY));
        assertFalse(rs.get(1).contains(g.leftEyeX, g.leftEyeY));
    }

    @Test
    public void regionsArePairwiseDisjoint_acrossPosesSizesAndExpressions() {
        for (float roll : new float[]{-40f, -15f, 0f, 20f, 45f}) {
            for (float iod : new float[]{30f, 80f, 200f}) {
                for (boolean mirror : new boolean[]{false, true}) {
                    for (boolean open : new boolean[]{false, true}) {
                        List<WarpRegion> rs = combined(geo(400, 400, iod, roll, mirror, open));
                        assertEquals(3, rs.size());
                        assertDisjoint(rs, "roll " + roll + " iod " + iod + " open " + open);
                    }
                }
            }
        }
    }

    @Test
    public void mouthCloseToEyes_mouthShrinksAndNeverOverlaps() {
        FaceMesh base = FaceMeshFixtures.face(500, 400, 100, 0f, false, true);
        float[] xs = new float[base.size()];
        float[] ys = new float[base.size()];
        for (int i = 0; i < xs.length; i++) {
            xs[i] = base.x(i);
            ys[i] = base.y(i);
        }
        // Squash the lower face: move the whole mouth 55 px up towards the eyes (eyes at y=400).
        for (int i : FaceLandmarkIndex.OUTER_LIPS) {
            ys[i] -= 55f;
        }
        int[] mouthPts = {FaceLandmarkIndex.MOUTH_CORNER_A, FaceLandmarkIndex.MOUTH_CORNER_B,
                FaceLandmarkIndex.UPPER_LIP_TOP, FaceLandmarkIndex.LOWER_LIP_BOTTOM};
        for (int i : mouthPts) {
            ys[i] -= 55f;
        }
        FaceGeometry g = FaceGeometry.from(new FaceMesh(xs, ys));
        WarpRegion individualMouth = WarpRegionFactory.regionsFor(FaceEffect.BIG_MOUTH, g, 1f).get(0);
        WarpRegion individualEye = WarpRegionFactory.regionsFor(FaceEffect.BIG_EYES, g, 1f).get(0);
        assertTrue("fixture must create a conflict", individualMouth.overlaps(individualEye));

        List<WarpRegion> rs = combined(g);
        assertDisjoint(rs, "squashed face");
        assertEquals("mouth kept after shrinking", 3, rs.size());
        WarpRegion mouth = rs.get(2);
        assertTrue("mouth was shrunk", mouth.radiusX < individualMouth.radiusX);
        assertEquals(individualMouth.centerX, mouth.centerX, 1e-3f);
    }

    @Test
    public void intensityZeroOrMissingGeometry_noRegions() {
        FaceGeometry g = geo(500, 400, 100, 0f, false, false);
        assertTrue(WarpRegionFactory.regionsFor(FaceEffect.BIG_EYES_MOUTH, g, 0f).isEmpty());
        assertTrue(WarpRegionFactory.regionsFor(FaceEffect.BIG_EYES_MOUTH, null, 1f).isEmpty());
        assertEquals(WarpRegionFactory.MOUTH_STRENGTH * 0.5f,
                WarpRegionFactory.regionsFor(FaceEffect.BIG_EYES_MOUTH, g, 0.5f).get(2).strength, 1e-6f);
    }

    @Test
    public void overlapTest_detectsTouchingAndSeparatedEllipses() {
        WarpRegion a = new WarpRegion(0, 0, 10, 5, 0f, 0.3f);
        assertTrue(a.overlaps(new WarpRegion(15, 0, 6, 6, 0f, 0.3f)));
        assertFalse(a.overlaps(new WarpRegion(18, 0, 6, 6, 0f, 0.3f)));
        // Rotated: the long axis now vertical, so a point 12 px to the side is clear.
        WarpRegion v = new WarpRegion(0, 0, 10, 5, (float) Math.toRadians(90), 0.3f);
        assertFalse(v.overlaps(new WarpRegion(12, 0, 5, 5, 0f, 0.3f)));
        assertTrue(v.overlaps(new WarpRegion(0, 13, 5, 5, 0f, 0.3f)));
        // Containment.
        assertTrue(a.overlaps(new WarpRegion(1, 0, 1, 1, 0f, 0.3f)));
    }

    // ---------------- CPU warp ----------------

    private static int[] gradient(int w, int h) {
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                px[y * w + x] = 0xFF000000 | ((x * 7 & 0xFF) << 16) | ((y * 5 & 0xFF) << 8) | ((x * y) & 0xFF);
            }
        }
        return px;
    }

    @Test
    public void cpu_singlePass_changesEyesAndMouth_andEachAreaMatchesItsIndividualEffect() {
        int w = 400, h = 400;
        int[] src = gradient(w, h);
        FaceGeometry g = geo(200, 150, 100, 8f, false, true);
        int[] both = new int[w * h];
        int[] eyesOnly = new int[w * h];
        int[] mouthOnly = new int[w * h];
        FaceWarpCpu.apply(src, both, w, h, combined(g));
        FaceWarpCpu.apply(src, eyesOnly, w, h, WarpRegionFactory.regionsFor(FaceEffect.BIG_EYES, g, 1f));
        FaceWarpCpu.apply(src, mouthOnly, w, h, WarpRegionFactory.regionsFor(FaceEffect.BIG_MOUTH, g, 1f));

        List<WarpRegion> rs = combined(g);
        int eyeChanged = 0, mouthChanged = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                float px = x + 0.5f, py = y + 0.5f;
                boolean inEye = rs.get(0).contains(px, py) || rs.get(1).contains(px, py);
                boolean inMouth = rs.get(2).contains(px, py);
                assertFalse("pixel in two regions", inEye && inMouth);
                if (inEye) {
                    assertEquals("eye pixel overwritten at " + x + "," + y, eyesOnly[i], both[i]);
                    if (both[i] != src[i]) eyeChanged++;
                } else if (inMouth) {
                    assertEquals("mouth pixel overwritten at " + x + "," + y, mouthOnly[i], both[i]);
                    if (both[i] != src[i]) mouthChanged++;
                } else {
                    assertEquals("pixel outside regions changed at " + x + "," + y, src[i], both[i]);
                }
            }
        }
        assertTrue("eyes not deformed: " + eyeChanged, eyeChanged > 200);
        assertTrue("mouth not deformed: " + mouthChanged, mouthChanged > 200);
    }

    @Test
    public void cpu_faceAtImageEdge_samplesStayInsideImage() {
        int w = 160, h = 160;
        int[] src = gradient(w, h);
        int[] dst = new int[w * h];
        // Face centre near the top-left corner: regions extend beyond the image.
        for (float[] c : new float[][]{{10, 10}, {150, 5}, {5, 150}, {155, 155}}) {
            FaceWarpCpu.apply(src, dst, w, h, combined(geo(c[0], c[1], 70, 25f, true, true)));
        }
        // Totally outside: nothing changes.
        FaceWarpCpu.apply(src, dst, w, h, combined(geo(-500, -500, 70, 0f, false, false)));
        assertTrue(Arrays.equals(src, dst));
    }

    @Test
    public void cpu_twoFaces_areIsolated() {
        int w = 600, h = 300;
        int[] src = gradient(w, h);
        FaceGeometry a = geo(150, 100, 80, -10f, false, true);
        FaceGeometry b = geo(450, 110, 70, 15f, false, false);
        List<WarpRegion> ra = combined(a);
        List<WarpRegion> rb = combined(b);
        List<WarpRegion> all = new ArrayList<>(ra);
        all.addAll(rb);
        int[] both = new int[w * h];
        int[] onlyA = new int[w * h];
        int[] onlyB = new int[w * h];
        FaceWarpCpu.apply(src, both, w, h, all);
        FaceWarpCpu.apply(src, onlyA, w, h, ra);
        FaceWarpCpu.apply(src, onlyB, w, h, rb);
        for (WarpRegion r : ra) {
            for (WarpRegion s : rb) {
                assertFalse("regions of different faces overlap", r.overlaps(s));
            }
        }
        // Left half = face A only, right half = face B only.
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                assertEquals(x < w / 2 ? onlyA[i] : onlyB[i], both[i]);
            }
        }
        // Each face's regions are centred on its own features.
        assertEquals(a.mouthCenterX, ra.get(2).centerX, 1e-3f);
        assertEquals(b.mouthCenterX, rb.get(2).centerX, 1e-3f);
    }

    // ---------------- GPU planning / shader consistency ----------------

    private static FaceFrame frame(FaceMesh... meshes) {
        FaceTracker t = new FaceTracker(false);
        return new FaceFrame(1, 1_000_000_000L, 0, 1000, 1000, 0, 0, 1000, 1000,
                Mat3.IDENTITY.toValues(), false, t.update(Arrays.asList(meshes), 0), null, true, 20);
    }

    @Test
    public void planner_threeFacesCombined_fillNineSlots_allOrNothingPerFace() {
        FaceFrame f = frame(FaceMeshFixtures.face(200, 200, 60), FaceMeshFixtures.face(500, 200, 60),
                FaceMeshFixtures.face(800, 200, 60));
        LiveWarpPlanner.Plan plan = new LiveWarpPlanner.Plan(WarpShaderAccess.maxRegions());
        assertEquals(9, WarpShaderAccess.maxRegions());
        LiveWarpPlanner.plan(plan, f, FaceEffect.BIG_EYES_MOUTH, 1f, Mat3.IDENTITY.toValues(), 1000, 1000,
                1_000_000_000L, 0);
        assertEquals(9, plan.count);
        LiveWarpPlanner.Plan eight = new LiveWarpPlanner.Plan(8);
        LiveWarpPlanner.plan(eight, f, FaceEffect.BIG_EYES_MOUTH, 1f, Mat3.IDENTITY.toValues(), 1000, 1000,
                1_000_000_000L, 0);
        assertEquals("third face skipped entirely, not split", 6, eight.count);
    }

    /**
     * Mirrors the fragment shader's loop (WarpShader.FRAGMENT): every region is evaluated from the
     * output position p and a later region inside its ellipse replaces src. For disjoint regions
     * this must equal the CPU source position for every pixel.
     */
    @Test
    public void shaderCompositionMatchesCpu_forCombinedRegions() {
        FaceGeometry g = geo(300, 250, 120, -18f, false, true);
        LiveWarpPlanner.Plan plan = new LiveWarpPlanner.Plan(9);
        FaceFrame f = frame(FaceMeshFixtures.face(300, 250, 120, -18f, false, true));
        LiveWarpPlanner.plan(plan, f, FaceEffect.BIG_EYES_MOUTH, 1f, Mat3.IDENTITY.toValues(), 1000, 1000,
                1_000_000_000L, 0);
        assertEquals(3, plan.count);
        List<WarpRegion> rs = combined(g);
        assertTrue(WarpShaderAccess.fragmentSource().contains("vec2 w = lu * (1.0 - q.zw * (k * k));"));
        assertTrue(WarpShaderAccess.fragmentSource().contains(
                "src = c + vec2(w.x * q.x - w.y * q.y, w.x * q.y + w.y * q.x);"));
        for (int y = 0; y < 500; y += 3) {
            for (int x = 0; x < 600; x += 3) {
                float[] gpu = shaderSource(plan, x, y);
                float sx = x, sy = y;
                for (WarpRegion r : rs) {
                    if (r.sourceFor(x, y, out)) {
                        sx = out[0];
                        sy = out[1];
                    }
                }
                assertEquals(sx, gpu[0], 1e-2f);
                assertEquals(sy, gpu[1], 1e-2f);
            }
        }
    }

    /** Line-by-line Java transcription of WarpShader.FRAGMENT's region loop (PARAM_STRIDE = 4). */
    static float[] shaderSource(LiveWarpPlanner.Plan plan, float px, float py) {
        float sx = px, sy = py;
        int st = LiveWarpPlanner.PARAM_STRIDE;
        for (int i = 0; i < plan.count; i++) {
            float cx = plan.geom[i * 4], cy = plan.geom[i * 4 + 1];
            float rx = plan.geom[i * 4 + 2], ry = plan.geom[i * 4 + 3];
            float qx = plan.param[i * st], qy = plan.param[i * st + 1];
            float qz = plan.param[i * st + 2], qw = plan.param[i * st + 3];
            float dx = px - cx, dy = py - cy;
            float lux = dx * qx + dy * qy;
            float luy = -dx * qy + dy * qx;
            float lx = lux / rx, ly = luy / ry;
            float t2 = lx * lx + ly * ly;
            if (t2 < 1f) {
                float k = 1f - t2;
                float wx = lux * (1f - qz * (k * k));
                float wy = luy * (1f - qw * (k * k));
                sx = cx + (wx * qx - wy * qy);
                sy = cy + (wx * qy + wy * qx);
            }
        }
        return new float[]{sx, sy};
    }

    // ---------------- helpers ----------------

    private static void assertSameRegion(WarpRegion a, WarpRegion b) {
        assertEquals(a.centerX, b.centerX, 1e-4f);
        assertEquals(a.centerY, b.centerY, 1e-4f);
        assertEquals(a.radiusX, b.radiusX, 1e-4f);
        assertEquals(a.radiusY, b.radiusY, 1e-4f);
        assertEquals(a.angle, b.angle, 1e-6f);
        assertEquals(a.strength, b.strength, 1e-6f);
    }

    private static void assertDisjoint(List<WarpRegion> rs, String what) {
        for (int i = 0; i < rs.size(); i++) {
            for (int j = i + 1; j < rs.size(); j++) {
                assertFalse(what + ": regions " + i + "/" + j + " overlap", rs.get(i).overlaps(rs.get(j)));
            }
        }
    }
}

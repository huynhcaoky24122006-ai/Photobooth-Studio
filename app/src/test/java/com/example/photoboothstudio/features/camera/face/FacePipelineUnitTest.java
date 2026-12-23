package com.example.photoboothstudio.features.camera.face;

import org.junit.Test;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** Task 1/2/6/8: frame packing, timestamps, config/state, tracking and live warp planning. */
public class FacePipelineUnitTest {

    // ---------------- RgbaFramePacker ----------------

    private static ByteBuffer plane(int w, int h, int rowStride, boolean shortLastRow) {
        int size = shortLastRow ? (h - 1) * rowStride + w * 4 : h * rowStride;
        ByteBuffer b = ByteBuffer.allocateDirect(size);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int o = y * rowStride + x * 4;
                b.put(o, (byte) x);
                b.put(o + 1, (byte) y);
                b.put(o + 2, (byte) (x + y));
                b.put(o + 3, (byte) 0xFF);
            }
            for (int p = w * 4; p < rowStride && y * rowStride + p < size; p++) {
                b.put(y * rowStride + p, (byte) 0x7E); // padding garbage
            }
        }
        return b;
    }

    private static void assertPacked(ByteBuffer dst, int w, int h) {
        assertEquals(0, dst.position());
        assertEquals(w * h * 4, dst.limit());
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int o = (y * w + x) * 4;
                assertEquals((byte) x, dst.get(o));
                assertEquals((byte) y, dst.get(o + 1));
                assertEquals((byte) (x + y), dst.get(o + 2));
                assertEquals((byte) 0xFF, dst.get(o + 3));
            }
        }
    }

    @Test
    public void packer_tightlyPacked_singleCopy() {
        ByteBuffer src = plane(8, 5, 32, false);
        ByteBuffer dst = ByteBuffer.allocateDirect(8 * 5 * 4);
        assertTrue(RgbaFramePacker.pack(src, 8, 5, 32, 4, dst));
        assertPacked(dst, 8, 5);
    }

    @Test
    public void packer_paddedRows_andShortLastRow() {
        ByteBuffer src = plane(7, 6, 64, true);
        ByteBuffer dst = ByteBuffer.allocateDirect(7 * 6 * 4);
        assertFalse(RgbaFramePacker.pack(src, 7, 6, 64, 4, dst));
        assertPacked(dst, 7, 6);
    }

    @Test
    public void packer_ignoresAndPreservesSourcePosition() {
        ByteBuffer src = plane(4, 4, 20, false);
        src.position(13).limit(30);
        ByteBuffer dst = ByteBuffer.allocateDirect(64);
        RgbaFramePacker.pack(src, 4, 4, 20, 4, dst);
        assertPacked(dst, 4, 4);
        assertEquals(13, src.position());
        assertEquals(30, src.limit());
    }

    @Test
    public void packer_rejectsInvalidLayouts() {
        ByteBuffer dst = ByteBuffer.allocateDirect(1024);
        expectIae(() -> RgbaFramePacker.pack(((ByteBuffer) plane(4, 4, 16, true).duplicate().limit(10)).slice(), 4, 4, 16, 4, dst));
        expectIae(() -> RgbaFramePacker.pack(plane(4, 4, 16, false), 4, 4, 12, 4, dst)); // rowStride < w*4
        expectIae(() -> RgbaFramePacker.pack(plane(4, 4, 16, false), 4, 4, 16, 2, dst)); // YUV-like pixel stride
        expectIae(() -> RgbaFramePacker.pack(plane(4, 4, 16, false), 0, 4, 16, 4, dst));
        expectIae(() -> RgbaFramePacker.pack(plane(4, 4, 16, false), 4, 4, 16, 4, ByteBuffer.allocateDirect(8)));
        expectIae(() -> RgbaFramePacker.pack(null, 4, 4, 16, 4, dst));
    }

    private static void expectIae(Runnable r) {
        try {
            r.run();
            fail("expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // ok
        }
    }

    // ---------------- Timestamps / config / state ----------------

    @Test
    public void timestamps_areStrictlyIncreasing() {
        TimestampSequencer s = new TimestampSequencer();
        assertEquals(10, s.next(10_000_000L));
        assertEquals(11, s.next(10_400_000L));  // same millisecond → bumped
        assertEquals(12, s.next(5_000_000L));   // clock went back (camera switch) → bumped
        assertEquals(40, s.next(40_000_000L));
    }

    @Test
    public void config_validation() {
        FaceLandmarkerConfig live = FaceLandmarkerConfig.live();
        assertEquals(FaceLandmarkerConfig.Mode.LIVE_STREAM, live.mode);
        assertEquals(FaceLandmarkerConfig.MAX_FACES, live.numFaces);
        assertEquals(FaceLandmarkerConfig.Mode.IMAGE, FaceLandmarkerConfig.image().mode);
        expectIae(() -> new FaceLandmarkerConfig(null, 1, .5f, .5f, .5f, "m"));
        expectIae(() -> new FaceLandmarkerConfig(FaceLandmarkerConfig.Mode.IMAGE, 0, .5f, .5f, .5f, "m"));
        expectIae(() -> new FaceLandmarkerConfig(FaceLandmarkerConfig.Mode.IMAGE, 9, .5f, .5f, .5f, "m"));
        expectIae(() -> new FaceLandmarkerConfig(FaceLandmarkerConfig.Mode.IMAGE, 1, 1.5f, .5f, .5f, "m"));
        expectIae(() -> new FaceLandmarkerConfig(FaceLandmarkerConfig.Mode.IMAGE, 1, .5f, Float.NaN, .5f, "m"));
        expectIae(() -> new FaceLandmarkerConfig(FaceLandmarkerConfig.Mode.IMAGE, 1, .5f, .5f, .5f, " "));
    }

    @Test
    public void stateMachine_transitions() {
        EngineStateMachine sm = new EngineStateMachine();
        assertEquals(EngineStateMachine.State.NEW, sm.state());
        assertTrue(sm.beginInit());
        assertFalse("init twice", sm.beginInit());
        assertTrue(sm.markReady());
        assertTrue(sm.isReady());
        assertTrue(sm.close());
        assertFalse("close is idempotent", sm.close());
        assertFalse(sm.markReady());
        sm.markFailed("late");
        assertEquals(EngineStateMachine.State.CLOSED, sm.state());

        EngineStateMachine failing = new EngineStateMachine();
        failing.beginInit();
        failing.markFailed("model missing");
        assertEquals(EngineStateMachine.State.FAILED, failing.state());
        assertEquals("model missing", failing.error());
        assertFalse(failing.markReady());

        EngineStateMachine closedDuringInit = new EngineStateMachine();
        closedDuringInit.beginInit();
        closedDuringInit.close();
        assertFalse("ready after close must be refused", closedDuringInit.markReady());
    }

    // ---------------- FaceTracker ----------------

    @Test
    public void tracker_keepsIdsWhenDetectionOrderSwaps() {
        FaceTracker t = new FaceTracker(false);
        FaceMesh a = FaceMeshFixtures.face(100, 100, 40);
        FaceMesh b = FaceMeshFixtures.face(400, 120, 40);
        List<FaceTracker.TrackedFace> f1 = t.update(Arrays.asList(a, b), 0);
        int idA = idNear(f1, 100), idB = idNear(f1, 400);
        assertNotEquals(idA, idB);
        List<FaceTracker.TrackedFace> f2 = t.update(Arrays.asList(
                FaceMeshFixtures.face(410, 125, 40), FaceMeshFixtures.face(105, 98, 40)), 33);
        assertEquals(idA, idNear(f2, 105));
        assertEquals(idB, idNear(f2, 410));
    }

    @Test
    public void tracker_neverMixesFacesWhenSmoothing() {
        FaceTracker t = new FaceTracker(true);
        t.update(Arrays.asList(FaceMeshFixtures.face(100, 100, 40), FaceMeshFixtures.face(400, 100, 40)), 0);
        List<FaceTracker.TrackedFace> out = t.update(Arrays.asList(
                FaceMeshFixtures.face(402, 100, 40), FaceMeshFixtures.face(98, 100, 40)), 33);
        for (FaceTracker.TrackedFace f : out) {
            FaceGeometry g = FaceGeometry.from(f.mesh);
            float cx = (g.leftEyeX + g.rightEyeX) / 2;
            assertTrue("face data mixed: " + cx, Math.abs(cx - 100) < 5 || Math.abs(cx - 400) < 5);
        }
    }

    @Test
    public void tracker_smoothingDampsJitterButFollowsLargeMotion() {
        FaceTracker t = new FaceTracker(true);
        t.update(Collections.singletonList(FaceMeshFixtures.face(200, 200, 50)), 0);
        FaceTracker.TrackedFace jitter = t.update(Collections.singletonList(FaceMeshFixtures.face(202, 200, 50)), 33).get(0);
        float jx = (FaceGeometry.from(jitter.mesh).leftEyeX + FaceGeometry.from(jitter.mesh).rightEyeX) / 2;
        assertTrue(jx > 200 && jx < 202);
        FaceTracker.TrackedFace jump = t.update(Collections.singletonList(FaceMeshFixtures.face(240, 200, 50)), 66).get(0);
        float mx = (FaceGeometry.from(jump.mesh).leftEyeX + FaceGeometry.from(jump.mesh).rightEyeX) / 2;
        assertEquals(240f, mx, 1f);
    }

    @Test
    public void tracker_disappearAndReappear() {
        FaceTracker t = new FaceTracker(false);
        int id = t.update(Collections.singletonList(FaceMeshFixtures.face(100, 100, 40)), 0).get(0).id;
        assertTrue(t.update(Collections.<FaceMesh>emptyList(), 100).isEmpty());
        assertEquals("brief occlusion keeps id", id,
                t.update(Collections.singletonList(FaceMeshFixtures.face(102, 100, 40)), 200).get(0).id);
        t.update(null, 300);
        int later = t.update(Collections.singletonList(FaceMeshFixtures.face(102, 100, 40)),
                300 + FaceTracker.TRACK_MEMORY_MS + 300).get(0).id;
        assertNotEquals("long absence starts a new track", id, later);
    }

    private static int idNear(List<FaceTracker.TrackedFace> faces, float cx) {
        for (FaceTracker.TrackedFace f : faces) {
            FaceGeometry g = FaceGeometry.from(f.mesh);
            if (Math.abs((g.leftEyeX + g.rightEyeX) / 2 - cx) < 20) {
                return f.id;
            }
        }
        fail("no face near " + cx);
        return -1;
    }

    // ---------------- LiveWarpPlanner ----------------

    private static FaceFrame frame(long sensorNs, long uptime, FaceMesh... meshes) {
        FaceTracker t = new FaceTracker(false);
        return new FaceFrame(1, sensorNs, uptime, 480, 640, 0, 0, 480, 640,
                Mat3.IDENTITY.toValues(), false, t.update(Arrays.asList(meshes), 0), null, true, 20);
    }

    @Test
    public void planner_multiFaceProducesIndependentRegions() {
        LiveWarpPlanner.Plan plan = new LiveWarpPlanner.Plan(6);
        FaceFrame f = frame(1_000_000_000L, 0, FaceMeshFixtures.face(100, 100, 40),
                FaceMeshFixtures.face(300, 100, 40), FaceMeshFixtures.face(200, 400, 40));
        LiveWarpPlanner.plan(plan, f, FaceEffect.BIG_EYES, 1f, Mat3.IDENTITY.toValues(), 480, 640, 1_050_000_000L, 0);
        assertEquals(6, plan.count);
        LiveWarpPlanner.plan(plan, f, FaceEffect.BIG_MOUTH, 1f, Mat3.IDENTITY.toValues(), 480, 640, 1_050_000_000L, 0);
        assertEquals(3, plan.count);
        // Capacity is respected even with more regions than slots.
        LiveWarpPlanner.Plan small = new LiveWarpPlanner.Plan(4);
        LiveWarpPlanner.plan(small, f, FaceEffect.BIG_EYES, 1f, Mat3.IDENTITY.toValues(), 480, 640, 1_050_000_000L, 0);
        assertEquals(4, small.count);
    }

    @Test
    public void planner_staleOrDisabled_meansUnmodifiedFrame() {
        LiveWarpPlanner.Plan plan = new LiveWarpPlanner.Plan(6);
        FaceFrame f = frame(1_000_000_000L, 1000, FaceMeshFixtures.face(100, 100, 40));
        LiveWarpPlanner.plan(plan, f, FaceEffect.BIG_EYES, 1f, Mat3.IDENTITY.toValues(), 480, 640,
                1_000_000_000L + (LiveWarpPlanner.MAX_LANDMARK_AGE_MS + 50) * 1_000_000L, 0);
        assertEquals("stale landmarks", 0, plan.count);
        LiveWarpPlanner.plan(plan, f, FaceEffect.GLASSES, 1f, Mat3.IDENTITY.toValues(), 480, 640, 1_000_000_000L, 0);
        assertEquals(0, plan.count);
        LiveWarpPlanner.plan(plan, f, FaceEffect.BIG_EYES, 1f, null, 480, 640, 1_000_000_000L, 0);
        assertEquals(0, plan.count);
        LiveWarpPlanner.plan(plan, null, FaceEffect.BIG_EYES, 1f, Mat3.IDENTITY.toValues(), 480, 640, 1, 0);
        assertEquals(0, plan.count);
    }

    @Test
    public void planner_unrelatedClocks_fallBackToUptimeAge() {
        FaceFrame f = frame(1_000L, 5_000, FaceMeshFixtures.face(100, 100, 40));
        assertEquals(100, LiveWarpPlanner.landmarkAgeMs(f, 900_000_000_000L, 5_100));
        assertEquals(30, LiveWarpPlanner.landmarkAgeMs(f, 1_000L + 30_000_000L, 0));
    }
}

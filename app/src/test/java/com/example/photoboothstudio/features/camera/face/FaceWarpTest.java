package com.example.photoboothstudio.features.camera.face;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Task 4/5: warp formula, region factory and CPU warp. */
public class FaceWarpTest {

    private final float[] out = new float[2];

    @Test
    public void region_outsideUntouched_borderContinuous_centreMagnified() {
        WarpRegion r = new WarpRegion(100, 100, 40, 30, 0f, 0.4f);
        assertFalse(r.sourceFor(141, 100, out));
        assertFalse(r.sourceFor(100, 131, out));
        // Just inside the border the source is (almost) the same point.
        assertTrue(r.sourceFor(139.9f, 100, out));
        assertEquals(139.9f, out[0], 0.01f);
        // Near the centre the source is pulled towards it by (1 - strength) → magnification.
        assertTrue(r.sourceFor(102, 100, out));
        assertEquals(100 + 2 * (1 - 0.4f), out[0], 0.01f);
    }

    @Test
    public void region_isMonotonicAlongRays_noFoldOver() {
        WarpRegion r = new WarpRegion(0, 0, 50, 50, 0.3f, WarpRegion.MAX_STRENGTH);
        float prev = -1;
        for (float d = 0.5f; d < 50; d += 0.5f) {
            assertTrue(r.sourceFor(d, 0, out));
            float s = (float) Math.hypot(out[0], out[1]);
            assertTrue("fold-over at " + d, s > prev);
            prev = s;
        }
    }

    @Test
    public void region_rotatedEllipseUsesFaceAxes() {
        WarpRegion r = new WarpRegion(0, 0, 40, 10, (float) Math.toRadians(90), 0.3f);
        assertTrue(r.sourceFor(0, 35, out));   // long axis is now vertical
        assertFalse(r.sourceFor(35, 0, out));
    }

    @Test
    public void strength_isClamped() {
        assertEquals(WarpRegion.MAX_STRENGTH, new WarpRegion(0, 0, 1, 1, 0, 5f).strength, 0f);
        assertEquals(0f, new WarpRegion(0, 0, 1, 1, 0, -1f).strength, 0f);
        assertEquals(0f, new WarpRegion(0, 0, 1, 1, 0, Float.NaN).strength, 0f);
        assertEquals(1f, WarpRegionFactory.clampIntensity(7f), 0f);
        assertEquals(0f, WarpRegionFactory.clampIntensity(Float.NaN), 0f);
    }

    @Test(expected = IllegalArgumentException.class)
    public void region_rejectsInvalidRadius() {
        new WarpRegion(0, 0, 0, 5, 0, 0.3f);
    }

    @Test
    public void region_transformedKeepsShapeInNewSpace() {
        WarpRegion r = new WarpRegion(10, 20, 8, 4, 0f, 0.3f);
        WarpRegion t = r.transformed(Mat3.scale(2, 2).then(Mat3.rotate(90)));
        assertEquals(-40f, t.centerX, 1e-3f);
        assertEquals(20f, t.centerY, 1e-3f);
        assertEquals(16f, t.radiusX, 1e-3f);
        assertEquals(90f, (float) Math.toDegrees(t.angle), 1e-3f);
    }

    @Test
    public void bigEyes_twoNonOverlappingRegionsCenteredOnEyes() {
        FaceGeometry g = FaceGeometry.from(FaceMeshFixtures.face(500, 400, 100, 15f, false, false));
        List<WarpRegion> rs = WarpRegionFactory.regionsFor(FaceEffect.BIG_EYES, g, 1f);
        assertEquals(2, rs.size());
        WarpRegion a = rs.get(0), b = rs.get(1);
        assertEquals(g.leftEyeX, a.centerX, 1e-3f);
        assertEquals(g.rightEyeY, b.centerY, 1e-3f);
        float gap = (float) Math.hypot(a.centerX - b.centerX, a.centerY - b.centerY);
        assertTrue("eye regions overlap", a.boundingRadius() + b.boundingRadius() <= gap + 1e-3f);
        assertEquals(g.rollRadians, a.angle, 1e-5f);
        assertEquals(WarpRegionFactory.EYE_STRENGTH, a.strength, 1e-6f);
    }

    @Test
    public void bigMouth_regionStaysClearOfChinAndGrowsWhenOpen() {
        FaceGeometry closed = FaceGeometry.from(FaceMeshFixtures.face(500, 400, 100, 0f, false, false));
        FaceGeometry open = FaceGeometry.from(FaceMeshFixtures.face(500, 400, 100, 0f, false, true));
        WarpRegion rc = WarpRegionFactory.regionsFor(FaceEffect.BIG_MOUTH, closed, 1f).get(0);
        WarpRegion ro = WarpRegionFactory.regionsFor(FaceEffect.BIG_MOUTH, open, 1f).get(0);
        assertEquals(closed.mouthCenterX, rc.centerX, 1e-3f);
        assertTrue(rc.centerY + rc.radiusY < closed.chinY);
        assertTrue(ro.radiusY > rc.radiusY);
        // Eye region untouched by the mouth warp.
        assertFalse(rc.sourceFor(closed.leftEyeX, closed.leftEyeY, out));
    }

    @Test
    public void factory_returnsNothingForDisabledOrInvalidInput() {
        FaceGeometry g = FaceGeometry.from(FaceMeshFixtures.face(500, 400, 100));
        assertTrue(WarpRegionFactory.regionsFor(FaceEffect.BIG_EYES, g, 0f).isEmpty());
        assertTrue(WarpRegionFactory.regionsFor(FaceEffect.GLASSES, g, 1f).isEmpty());
        assertTrue(WarpRegionFactory.regionsFor(FaceEffect.NONE, g, 1f).isEmpty());
        assertTrue(WarpRegionFactory.regionsFor(FaceEffect.BIG_EYES, null, 1f).isEmpty());
        assertEquals(WarpRegionFactory.EYE_STRENGTH * 0.5f,
                WarpRegionFactory.regionsFor(FaceEffect.BIG_EYES, g, 0.5f).get(0).strength, 1e-6f);
    }

    private static int[] gradient(int w, int h) {
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                px[y * w + x] = 0xFF000000 | ((x * 255 / (w - 1)) << 16) | ((y * 255 / (h - 1)) << 8) | ((x ^ y) & 0xFF);
            }
        }
        return px;
    }

    @Test
    public void cpuWarp_changesOnlyInsideRegion_andNeverTouchesSource() {
        int w = 120, h = 100;
        int[] src = gradient(w, h);
        int[] copy = src.clone();
        int[] dst = new int[w * h];
        WarpRegion r = new WarpRegion(60, 50, 20, 15, 0.2f, 0.5f);
        int touched = FaceWarpCpu.apply(src, dst, w, h, Collections.singletonList(r));
        assertTrue(touched > 0);
        assertArrayEquals("source modified", copy, src);
        int changedInside = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                boolean inside = r.sourceFor(x + 0.5f, y + 0.5f, out);
                if (!inside) {
                    assertEquals("pixel outside region changed at " + x + "," + y, src[y * w + x], dst[y * w + x]);
                } else if (src[y * w + x] != dst[y * w + x]) {
                    changedInside++;
                }
            }
        }
        assertTrue(changedInside > 100);
    }

    @Test
    public void cpuWarp_disabledEqualsOriginal_andRepeatedRunsDoNotAccumulate() {
        int w = 64, h = 64;
        int[] src = gradient(w, h);
        int[] dst = new int[w * h];
        assertEquals(0, FaceWarpCpu.apply(src, dst, w, h, null));
        assertArrayEquals(src, dst);
        List<WarpRegion> rs = Arrays.asList(new WarpRegion(20, 20, 10, 10, 0, 0.4f),
                new WarpRegion(45, 45, 10, 10, 0, 0.4f));
        int[] first = new int[w * h];
        int[] second = new int[w * h];
        FaceWarpCpu.apply(src, first, w, h, rs);
        FaceWarpCpu.apply(src, second, w, h, rs);
        assertArrayEquals("each frame must derive from its own source", first, second);
    }

    @Test
    public void cpuWarp_regionAtImageEdgeIsClampedSafely() {
        int w = 30, h = 30;
        int[] src = gradient(w, h);
        int[] dst = new int[w * h];
        FaceWarpCpu.apply(src, dst, w, h, Collections.singletonList(new WarpRegion(0, 0, 25, 25, 0, 0.6f)));
        FaceWarpCpu.apply(src, dst, w, h, Collections.singletonList(new WarpRegion(-100, -100, 5, 5, 0, 0.6f)));
        assertArrayEquals(src, dst); // fully outside → identical
    }

    @Test(expected = IllegalArgumentException.class)
    public void cpuWarp_rejectsSameArray() {
        int[] a = new int[4];
        FaceWarpCpu.apply(a, a, 2, 2, null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void cpuWarp_rejectsWrongSize() {
        FaceWarpCpu.apply(new int[3], new int[4], 2, 2, null);
    }

    @Test
    public void bilinear_interpolatesChannels() {
        int[] px = {0xFF000000, 0xFFFF0000, 0xFF000000, 0xFFFF0000};
        int c = FaceWarpCpu.sampleBilinear(px, 2, 2, 0.5f, 0.5f);
        assertEquals(128, (c >> 16) & 0xFF, 1);
        assertEquals(0xFF, c >>> 24);
    }
}

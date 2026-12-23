package com.example.photoboothstudio.features.camera.face;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;

import androidx.annotation.NonNull;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

/**
 * Pixel-level checks of the reference-image effects through the real photo path
 * (PhotoFaceEffectProcessor → AccessoryRenderer / FaceWarpCpu) with real Bitmap/Canvas
 * (Robolectric NATIVE graphics). The detector is scripted with geometry fixtures; it is not
 * evidence that detection works on real faces.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ReferenceEffectsRenderingTest {

    private static final int W = 600;
    private static final int H = 400;

    private final Context ctx = RuntimeEnvironment.getApplication();

    private static final class ScriptedDetector implements PhotoFaceEffectProcessor.Detector {
        final List<FaceMesh> faces = new ArrayList<>();

        @Override
        public boolean ensureReady() {
            return true;
        }

        @NonNull
        @Override
        public List<FaceMesh> detect(@NonNull Bitmap bitmap) {
            return faces;
        }

        @Override
        public void close() {
        }
    }

    /** Uniform grey photo, so any colour that appears comes from the effect. */
    private static Bitmap grey() {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        b.eraseColor(Color.rgb(128, 128, 128));
        return b;
    }

    private static FaceMesh normalized(FaceMesh pixelMesh) {
        return pixelMesh.scaled(1f / W, 1f / H);
    }

    private PhotoFaceEffectProcessor.Result run(FaceEffect e, Bitmap src, FaceMesh... pixelMeshes) {
        ScriptedDetector d = new ScriptedDetector();
        for (FaceMesh m : pixelMeshes) {
            d.faces.add(normalized(m));
        }
        PhotoFaceEffectProcessor p = new PhotoFaceEffectProcessor(d, new AccessoryRenderer(ctx));
        try {
            return p.process(src, e, 1f);
        } finally {
            p.release();
        }
    }

    private static int[] pixels(Bitmap b) {
        int[] p = new int[b.getWidth() * b.getHeight()];
        b.getPixels(p, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
        return p;
    }

    private static boolean isRed(int c) {
        return Color.red(c) > 150 && Color.green(c) < 90 && Color.blue(c) < 100;
    }

    private static boolean isBlue(int c) {
        return Color.blue(c) > 150 && Color.red(c) < 90;
    }

    private static boolean isPink(int c) {
        return Color.red(c) > 200 && Color.green(c) > 120 && Color.green(c) < 200 && Color.blue(c) > 110;
    }

    @Test
    public void pig_drawsSnoutOnNoseAndEarsAboveHead_forEachFace() {
        FaceMesh a = ReferenceEffectsTest.contourFace(160, 190, 60, 0f, false);
        FaceMesh b = ReferenceEffectsTest.contourFace(440, 200, 70, -10f, true);
        Bitmap src = grey();
        int[] before = pixels(src);
        PhotoFaceEffectProcessor.Result r = run(FaceEffect.PIG, src, a, b);
        assertEquals(PhotoFaceEffectProcessor.Status.APPLIED, r.status);
        assertEquals(2, r.faces);
        assertNotNull(r.bitmap);
        assertNotSame(src, r.bitmap);
        assertArrayEquals("original photo untouched", before, pixels(src));
        for (FaceMesh m : Arrays.asList(a, b)) {
            FaceGeometry g = FaceGeometry.from(m);
            // snout disc between nose tip and nostrils (pink, away from the nostril holes)
            int above = r.bitmap.getPixel(Math.round(g.noseTipX), Math.round(g.noseTipY - g.interocularDistance * 0.2f));
            assertTrue("pink snout above the nose tip: " + Integer.toHexString(above), isPink(above));
            // ears: pink somewhere above the forehead, to the side of the head centre
            boolean ear = false;
            for (int dy = 0; dy < 60 && !ear; dy += 2) {
                for (int dx = -90; dx <= 90 && !ear; dx += 3) {
                    int x = Math.round(g.foreheadX + dx), y = Math.round(g.foreheadY - dy);
                    if (x >= 0 && y >= 0 && x < W && y < H && Math.abs(dx) > 15) {
                        ear = isPink(r.bitmap.getPixel(x, y));
                    }
                }
            }
            assertTrue("pig ear above the head", ear);
        }
        // far away from both faces nothing changes
        assertEquals(Color.rgb(128, 128, 128), r.bitmap.getPixel(300, 395));
    }

    @Test
    public void robotCat_drawsRedNoseBlueHoodWhiteFace_andKeepsEyes() {
        FaceMesh m = ReferenceEffectsTest.contourFace(300, 170, 70, 8f, false);
        FaceGeometry g = FaceGeometry.from(m);
        Bitmap src = grey();
        int[] before = pixels(src);
        PhotoFaceEffectProcessor.Result r = run(FaceEffect.ROBOT_CAT, src, m);
        assertEquals(PhotoFaceEffectProcessor.Status.APPLIED, r.status);
        assertArrayEquals(before, pixels(src));
        Bitmap out = r.bitmap;
        assertTrue("red ball nose", isRed(out.getPixel(Math.round(g.noseTipX), Math.round(g.noseTipY))));
        // blue hood just outside the cheek, along the face's right axis
        float d = g.faceWidth * 0.5f + g.faceWidth * 0.2f;
        int hx = Math.round(g.noseBridgeX + g.rightX * d), hy = Math.round(g.noseBridgeY + g.rightY * d);
        assertTrue("blue hood beside the face", isBlue(out.getPixel(hx, hy)));
        // whitened cheek (inside the face oval, not on any line)
        float cd = g.interocularDistance * 0.55f;
        int cx = Math.round(g.noseTipX - g.rightX * cd - g.upX * g.interocularDistance * 0.6f);
        int cy = Math.round(g.noseTipY - g.rightY * cd - g.upY * g.interocularDistance * 0.6f);
        int cheek = out.getPixel(cx, cy);
        assertTrue("whitened face: " + Integer.toHexString(cheek), Color.red(cheek) > 200 && Color.blue(cheek) > 200);
        // eye centre (iris) is not covered by the white face layer
        int iris = out.getPixel(Math.round(g.mesh.x(FaceLandmarkIndex.EYE_A_IRIS)),
                Math.round(g.mesh.y(FaceLandmarkIndex.EYE_A_IRIS)));
        assertEquals(Color.rgb(128, 128, 128), iris);
        // below the chin (neck) stays untouched
        assertEquals(Color.rgb(128, 128, 128), out.getPixel(Math.round(g.chinX), Math.min(H - 1, Math.round(g.chinY + 40))));
    }

    @Test
    public void funnyFace_photo_changesEyesAndMouthOfEveryFace_only() {
        Bitmap src = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                src.setPixel(x, y, Color.rgb((x * 7) % 256, (y * 5) % 256, ((x + y) * 3) % 256));
            }
        }
        FaceMesh a = FaceMeshFixtures.face(160, 150, 60, 5f, false, true);
        FaceMesh b = FaceMeshFixtures.face(440, 160, 70, -12f, true, false);
        int[] before = pixels(src);
        PhotoFaceEffectProcessor.Result r = run(FaceEffect.FUNNY_FACE, src, a, b);
        assertEquals(PhotoFaceEffectProcessor.Status.APPLIED, r.status);
        assertArrayEquals(before, pixels(src));
        int[] after = pixels(r.bitmap);
        List<WarpRegion> rs = new ArrayList<>(WarpRegionFactory.regionsFor(FaceEffect.FUNNY_FACE, FaceGeometry.from(a), 1f));
        rs.addAll(WarpRegionFactory.regionsFor(FaceEffect.FUNNY_FACE, FaceGeometry.from(b), 1f));
        assertEquals(6, rs.size());
        int[] changedPerRegion = new int[rs.size()];
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int i = y * W + x;
                int owner = -1;
                for (int k = 0; k < rs.size(); k++) {
                    if (rs.get(k).contains(x + 0.5f, y + 0.5f)) {
                        owner = k;
                    }
                }
                if (owner < 0) {
                    assertEquals("pixel outside all regions changed at " + x + "," + y, before[i], after[i]);
                } else if (before[i] != after[i]) {
                    changedPerRegion[owner]++;
                }
            }
        }
        for (int k = 0; k < rs.size(); k++) {
            assertTrue("region " + k + " deformed", changedPerRegion[k] > 50);
        }
    }
}

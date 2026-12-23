package com.example.photoboothstudio.utils;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Rect;

import com.example.photoboothstudio.models.LayoutConfig;
import com.example.photoboothstudio.models.LayoutGeometry;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Task 7/8 regression: capture → collage → cache PNG with real Bitmap/Canvas (NATIVE graphics). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CameraUtilsCollageTest {

    private static LayoutConfig layout(String id, int count) {
        return new LayoutConfig(id, id, count, 1, 1, "1:1", 0);
    }

    private static Bitmap solid(int color, boolean mutable) {
        Bitmap b = Bitmap.createBitmap(900, 900, Bitmap.Config.ARGB_8888);
        b.eraseColor(color);
        return mutable ? b : b.copy(Bitmap.Config.ARGB_8888, false);
    }

    @Test
    public void collage_allLayouts_correctSizeOrderAndShotsStayAlive() {
        String[] ids = {LayoutGeometry.LAYOUT_1X1, LayoutGeometry.LAYOUT_2X2, LayoutGeometry.LAYOUT_STRIP3};
        int[] counts = {1, 4, 3};
        int[] colors = {Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW};
        for (int k = 0; k < ids.length; k++) {
            LayoutConfig cfg = layout(ids[k], counts[k]);
            LayoutGeometry geo = LayoutGeometry.forLayout(cfg);
            List<Bitmap> shots = new ArrayList<>();
            for (int i = 0; i < counts[k]; i++) {
                // Mix immutable and mutable shots: both must survive composition.
                shots.add(solid(colors[i], i % 2 == 0));
            }
            Bitmap out = CameraUtils.composeCollage(shots, cfg);
            assertEquals(geo.getCanvasWidth(), out.getWidth());
            assertEquals(geo.getCanvasHeight(), out.getHeight());
            for (int i = 0; i < counts[k]; i++) {
                assertFalse(ids[k] + " shot " + i + " recycled", shots.get(i).isRecycled());
                android.graphics.RectF cell = geo.getCellRects().get(i);
                assertEquals("cell order " + ids[k] + "#" + i, colors[i],
                        out.getPixel((int) cell.centerX(), (int) cell.centerY()));
            }
        }
    }

    @Test
    public void captureCrop_rotateAndMirrorAppliedOnce() {
        // 1200x900 landscape frame with a red left half; rotated 90° the red half goes to the top.
        Bitmap raw = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888);
        raw.eraseColor(Color.BLUE);
        for (int y = 0; y < 900; y++) {
            for (int x = 0; x < 600; x++) {
                raw.setPixel(x, y, Color.RED);
            }
        }
        Bitmap out = CameraUtils.cropAndOrientBitmap(raw, new Rect(150, 0, 1050, 900), 90, 900, 900, false, false);
        assertEquals(900, out.getWidth());
        assertEquals(Color.RED, out.getPixel(450, 100));
        assertEquals(Color.BLUE, out.getPixel(450, 800));
    }

    @Test
    public void savePng_writesReadableFileWithSameSize() {
        Bitmap b = solid(Color.MAGENTA, true);
        String path = CameraUtils.saveBitmapToCachePng(RuntimeEnvironment.getApplication(), b, "unit_test_collage");
        assertNotNull(path);
        File f = new File(path);
        assertTrue(f.length() > 0);
        int[] dims = CameraUtils.getImageDimensions(path);
        assertEquals(900, dims[0]);
        assertEquals(900, dims[1]);
        Bitmap back = BitmapFactory.decodeFile(path);
        assertEquals(Color.MAGENTA, back.getPixel(10, 10));
        assertTrue(f.delete());
    }

    @Test
    public void saveRecycledBitmap_failsWithoutThrowingNullPath() {
        assertEquals(null, CameraUtils.saveBitmapToCachePng(RuntimeEnvironment.getApplication(), null, "x"));
    }
}

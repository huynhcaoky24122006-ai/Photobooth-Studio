package com.example.photoboothstudio.features.editor;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Filter intensity (0..100): matrix interpolation and real pixel output of the export path
 * (Paint + ColorMatrixColorFilter on a Bitmap, NATIVE graphics).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class FilterIntensityTest {

    private static final int[] LEVELS = {0, 1, 10, 25, 37, 50, 63, 75, 99, 100};
    private static final int SOURCE = Color.rgb(180, 120, 60);
    private static final float[] IDENTITY = {
            1, 0, 0, 0, 0,
            0, 1, 0, 0, 0,
            0, 0, 1, 0, 0,
            0, 0, 0, 1, 0
    };

    /** Draws a solid SOURCE bitmap through the same filter the export uses and returns the pixel. */
    private static int render(FilterProcessor.FilterType type, int intensity) {
        Bitmap src = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888);
        src.eraseColor(SOURCE);
        Bitmap out = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888);
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        paint.setColorFilter(FilterProcessor.buildColorFilter(type, intensity));
        new Canvas(out).drawBitmap(src, 0, 0, paint);
        int px = out.getPixel(1, 1);
        src.recycle();
        out.recycle();
        return px;
    }

    private static int channelDistance(int a, int b) {
        return Math.abs(Color.red(a) - Color.red(b))
                + Math.abs(Color.green(a) - Color.green(b))
                + Math.abs(Color.blue(a) - Color.blue(b));
    }

    @Test
    public void zeroIntensityAndNoneProduceNoFilter() {
        for (FilterProcessor.FilterType type : FilterProcessor.FilterType.values()) {
            assertNull(type.name(), FilterProcessor.buildColorFilter(type, 0));
            assertEquals(type.name(), SOURCE, render(type, 0));
        }
        assertNull(FilterProcessor.buildColorFilter(FilterProcessor.FilterType.NONE, 100));
        assertNull(FilterProcessor.buildColorFilter(null, 100));
    }

    @Test
    public void fullIntensityMatchesLegacyMatrix() {
        for (FilterProcessor.FilterType type : FilterProcessor.FilterType.values()) {
            assertArrayEquals(type.name(),
                    FilterProcessor.buildMatrix(type).getArray(),
                    FilterProcessor.buildMatrix(type, 100).getArray(), 1e-6f);
        }
    }

    @Test
    public void matrixIsLinearInterpolationOfIdentityAndFull() {
        for (FilterProcessor.FilterType type : FilterProcessor.FilterType.values()) {
            float[] full = FilterProcessor.buildMatrix(type, 100).getArray();
            for (int level : LEVELS) {
                float t = level / 100f;
                float[] m = FilterProcessor.buildMatrix(type, level).getArray();
                for (int i = 0; i < 20; i++) {
                    assertEquals(type + "@" + level + "[" + i + "]",
                            IDENTITY[i] + (full[i] - IDENTITY[i]) * t, m[i], 1e-5f);
                }
            }
        }
    }

    @Test
    public void pixelOutputMovesMonotonicallyFromOriginalToFullEffect() {
        for (FilterProcessor.FilterType type : FilterProcessor.FilterType.values()) {
            if (!type.supportsIntensity()) continue;
            int full = render(type, 100);
            assertTrue(type + " must change the pixel at 100", channelDistance(full, SOURCE) > 10);
            int previousDistanceFromSource = -1;
            for (int level : LEVELS) {
                int px = render(type, level);
                int d = channelDistance(px, SOURCE);
                assertTrue(type + "@" + level + " not monotonic", d >= previousDistanceFromSource);
                previousDistanceFromSource = d;
                // Pixel equals the blend (1-t)*original + t*filtered (±2 per channel for rounding).
                float t = level / 100f;
                assertEquals(type + "@" + level + " R",
                        Color.red(SOURCE) + (Color.red(full) - Color.red(SOURCE)) * t, Color.red(px), 2f);
                assertEquals(type + "@" + level + " G",
                        Color.green(SOURCE) + (Color.green(full) - Color.green(SOURCE)) * t, Color.green(px), 2f);
                assertEquals(type + "@" + level + " B",
                        Color.blue(SOURCE) + (Color.blue(full) - Color.blue(SOURCE)) * t, Color.blue(px), 2f);
            }
        }
    }

    @Test
    public void intermediateLevelsProduceDistinctOutput() {
        int a = render(FilterProcessor.FilterType.GRAYSCALE, 37);
        int b = render(FilterProcessor.FilterType.GRAYSCALE, 63);
        assertNotEquals(a, b);
        assertNotEquals(SOURCE, render(FilterProcessor.FilterType.SEPIA, 10));
        assertNotEquals(render(FilterProcessor.FilterType.WARM, 99), render(FilterProcessor.FilterType.WARM, 50));
    }

    @Test
    public void outOfRangeIntensityIsClamped() {
        assertArrayEquals(FilterProcessor.buildMatrix(FilterProcessor.FilterType.COOL, 100).getArray(),
                FilterProcessor.buildMatrix(FilterProcessor.FilterType.COOL, 250).getArray(), 1e-6f);
        assertNull(FilterProcessor.buildColorFilter(FilterProcessor.FilterType.COOL, -5));
        ColorMatrixColorFilter f = FilterProcessor.buildColorFilter(FilterProcessor.FilterType.COOL, 1);
        assertTrue(f != null);
    }

    @Test
    public void repeatedApplicationDoesNotAccumulate() {
        // Matrix is always rebuilt from (type, intensity), never from a previous result.
        float[] first = FilterProcessor.buildMatrix(FilterProcessor.FilterType.VINTAGE, 63).getArray();
        for (int i = 0; i < 50; i++) {
            FilterProcessor.buildMatrix(FilterProcessor.FilterType.VINTAGE, i * 2);
        }
        assertArrayEquals(first,
                FilterProcessor.buildMatrix(FilterProcessor.FilterType.VINTAGE, 63).getArray(), 0f);
    }
}

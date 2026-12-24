package com.example.photoboothstudio.features.camera;

import android.graphics.Bitmap;
import android.graphics.Color;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CaptureBrightnessTest {
    @Test public void correctsDarkCaptureBeforeEffects() {
        Bitmap original = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        original.eraseColor(Color.rgb(80, 80, 80));
        Bitmap result = CaptureBrightness.match(original, 120f);
        assertEquals(120f, CaptureBrightness.averageLuminance(result), 2f);
        assertTrue(original.isRecycled());
        result.recycle();
    }

    @Test public void keepsMatchingCaptureAndHandlesUnavailablePreview() {
        Bitmap original = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        original.eraseColor(Color.rgb(120, 120, 120));
        assertSame(original, CaptureBrightness.match(original, 122f));
        assertSame(original, CaptureBrightness.match(original, -1f));
        assertEquals(1.8f, CaptureBrightness.gain(240f, 20f), 0.001f);
        assertEquals(0.67f, CaptureBrightness.gain(20f, 240f), 0.001f);
        original.recycle();
    }
}

package com.example.photoboothstudio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.photoboothstudio.data.local.SharedPrefManager;
import com.example.photoboothstudio.features.editor.FrameTemplateValidator;
import com.example.photoboothstudio.models.Frame;
import com.example.photoboothstudio.models.LayoutConfig;
import com.example.photoboothstudio.models.LayoutGeometry;
import com.example.photoboothstudio.models.PhotoWindow;
import com.example.photoboothstudio.utils.CameraUtils;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class PhotoboothPipelineInstrumentedTest {

    private Context getContext() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    private Bitmap createAsymmetricTestBitmap(int width, int height) {
        Bitmap bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        canvas.drawColor(Color.WHITE);
        // Left edge: RED, Right edge: BLUE, Center: GREEN
        android.graphics.Paint p = new android.graphics.Paint();
        p.setColor(Color.RED);
        canvas.drawRect(0, 0, width * 0.25f, height, p);
        p.setColor(Color.GREEN);
        canvas.drawRect(width * 0.25f, 0, width * 0.75f, height, p);
        p.setColor(Color.BLUE);
        canvas.drawRect(width * 0.75f, 0, width, height, p);
        return bmp;
    }

    @Test
    public void outputDimensions_exactFor1x1_2x2_and_Strip3() {
        Context ctx = getContext();

        // 1x1 -> 948 x 948
        List<Bitmap> shots1 = Collections.singletonList(createAsymmetricTestBitmap(900, 900));
        LayoutConfig cfg1 = new LayoutConfig(LayoutGeometry.LAYOUT_1X1, "1x1", 1, 1, 1, "1:1", 0);
        Bitmap collage1 = CameraUtils.composeCollage(shots1, cfg1);
        String png1 = CameraUtils.saveBitmapToCachePng(ctx, collage1, "test_1x1");
        String jpg1 = CameraUtils.saveBitmapToCacheJpeg(ctx, collage1, "test_1x1_out", 95);
        assertNotNull(png1);
        assertNotNull(jpg1);
        int[] dims1 = CameraUtils.getImageDimensions(jpg1);
        assertEquals(948, dims1[0]);
        assertEquals(948, dims1[1]);
        collage1.recycle();

        // 2x2 -> 1896 x 1896
        List<Bitmap> shots2 = new ArrayList<>();
        for (int i = 0; i < 4; i++) shots2.add(createAsymmetricTestBitmap(900, 900));
        LayoutConfig cfg2 = new LayoutConfig(LayoutGeometry.LAYOUT_2X2, "2x2", 4, 2, 2, "1:1", 0);
        Bitmap collage2 = CameraUtils.composeCollage(shots2, cfg2);
        String jpg2 = CameraUtils.saveBitmapToCacheJpeg(ctx, collage2, "test_2x2_out", 95);
        assertNotNull(jpg2);
        int[] dims2 = CameraUtils.getImageDimensions(jpg2);
        assertEquals(1896, dims2[0]);
        assertEquals(1896, dims2[1]);
        collage2.recycle();

        // Strip3 -> 948 x 2796 (must NOT downsample)
        List<Bitmap> shots3 = new ArrayList<>();
        for (int i = 0; i < 3; i++) shots3.add(createAsymmetricTestBitmap(900, 900));
        LayoutConfig cfg3 = new LayoutConfig(LayoutGeometry.LAYOUT_STRIP3, "Strip3", 3, 3, 1, "1:3", 0);
        Bitmap collage3 = CameraUtils.composeCollage(shots3, cfg3);
        String png3 = CameraUtils.saveBitmapToCachePng(ctx, collage3, "test_strip3");
        Bitmap decodedOriginal = CameraUtils.decodeFile(png3, 0);
        assertNotNull(decodedOriginal);
        assertEquals(948, decodedOriginal.getWidth());
        assertEquals(2796, decodedOriginal.getHeight());
        String jpg3 = CameraUtils.saveBitmapToCacheJpeg(ctx, decodedOriginal, "test_strip3_out", 95);
        int[] dims3 = CameraUtils.getImageDimensions(jpg3);
        assertEquals(948, dims3[0]);
        assertEquals(2796, dims3[1]);
        collage3.recycle();
        decodedOriginal.recycle();
    }

    @Test
    public void cropAndOrientBitmap_mirrorSelfieAndCropRectBehaveCorrectly() {
        // 1600x1200 landscape sensor buffer with centered 1200x1200 square cropRect
        Bitmap raw = createAsymmetricTestBitmap(1600, 1200);
        Rect cropRect = new Rect(200, 0, 1400, 1200);

        // Mirror OFF -> left stays RED, right stays BLUE
        Bitmap noMirror = CameraUtils.cropAndOrientBitmap(
                raw.copy(Bitmap.Config.ARGB_8888, false),
                cropRect, 0, 900, 900, true, false);
        assertNotNull(noMirror);
        assertEquals(900, noMirror.getWidth());
        assertEquals(900, noMirror.getHeight());
        assertEquals(Color.RED, noMirror.getPixel(50, 450));
        assertEquals(Color.BLUE, noMirror.getPixel(850, 450));
        noMirror.recycle();

        // Mirror ON (front camera) -> flipped ONCE: left becomes BLUE, right becomes RED
        Bitmap mirrored = CameraUtils.cropAndOrientBitmap(
                raw.copy(Bitmap.Config.ARGB_8888, false),
                cropRect, 0, 900, 900, true, true);
        assertNotNull(mirrored);
        assertEquals(Color.BLUE, mirrored.getPixel(50, 450));
        assertEquals(Color.RED, mirrored.getPixel(850, 450));
        mirrored.recycle();
        raw.recycle();
    }

    @Test
    public void frameTemplateValidator_checksAlphaInPhotoWindows() {
        // Transparent window template (948x948)
        Bitmap transparentFrame = Bitmap.createBitmap(948, 948, Bitmap.Config.ARGB_8888);
        transparentFrame.eraseColor(Color.TRANSPARENT);
        Frame validFrame = new Frame("f_ok", "Valid", "url", false, 0, "Basic",
                LayoutGeometry.LAYOUT_1X1, 948, 948,
                Collections.singletonList(new PhotoWindow(24, 24, 900, 900, 0)));
        FrameTemplateValidator.ValidationResult okResult =
                FrameTemplateValidator.validate(validFrame, transparentFrame, LayoutGeometry.LAYOUT_1X1);
        assertTrue(okResult.isValid());
        assertFalse(okResult.hasWarnings());
        transparentFrame.recycle();

        // Opaque frame blocking photoWindow -> valid=true with alpha warning
        Bitmap opaqueFrame = Bitmap.createBitmap(948, 948, Bitmap.Config.ARGB_8888);
        opaqueFrame.eraseColor(Color.BLACK);
        FrameTemplateValidator.ValidationResult warnResult =
                FrameTemplateValidator.validate(validFrame, opaqueFrame, LayoutGeometry.LAYOUT_1X1);
        assertTrue(warnResult.isValid());
        assertTrue(warnResult.hasWarnings());
        opaqueFrame.recycle();
    }

    @Test
    public void settings_clearSessionPreservesSettings_andQualityChangesFileSize() {
        Context ctx = getContext();
        SharedPrefManager prefs = SharedPrefManager.getInstance(ctx);

        prefs.setDefaultCamera("front");
        prefs.setMirrorSelfieEnabled(false);
        prefs.setOutputQuality(75);
        prefs.setDefaultPrivacy("PUBLIC");
        prefs.saveUserSession("uid1", "a@b.com", "User", "MEMBER");

        prefs.clearSession();

        assertFalse(prefs.isLoggedIn());
        assertEquals("front", prefs.getDefaultCamera());
        assertFalse(prefs.isMirrorSelfieEnabled());
        assertEquals(75, prefs.getOutputQuality());
        assertEquals("PUBLIC", prefs.getDefaultPrivacy());

        // Verify quality 75 vs 95 produces different JPEG file sizes
        Bitmap testBmp = createAsymmetricTestBitmap(948, 948);
        String q75 = CameraUtils.saveBitmapToCacheJpeg(ctx, testBmp, "q75_test", 75);
        String q95 = CameraUtils.saveBitmapToCacheJpeg(ctx, testBmp, "q95_test", 95);
        assertNotNull(q75);
        assertNotNull(q95);
        assertTrue(new File(q95).length() > new File(q75).length());
        testBmp.recycle();
    }
}

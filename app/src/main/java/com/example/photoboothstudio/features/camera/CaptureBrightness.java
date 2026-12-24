package com.example.photoboothstudio.features.camera;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;

/** Matches the still capture's luminance to the camera preview at shutter time. */
public final class CaptureBrightness {
    private CaptureBrightness() {}

    public static float averageLuminance(Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled()) return -1f;
        int width = bitmap.getWidth(), height = bitmap.getHeight();
        int stepX = Math.max(1, width / 32), stepY = Math.max(1, height / 32);
        double total = 0;
        int count = 0;
        for (int y = stepY / 2; y < height; y += stepY) {
            for (int x = stepX / 2; x < width; x += stepX) {
                int color = bitmap.getPixel(x, y);
                if ((color >>> 24) < 128) continue;
                total += 0.2126 * ((color >> 16) & 255)
                        + 0.7152 * ((color >> 8) & 255) + 0.0722 * (color & 255);
                count++;
            }
        }
        return count == 0 ? -1f : (float) (total / count);
    }

    static float gain(float preview, float captured) {
        if (!Float.isFinite(preview) || !Float.isFinite(captured)
                || preview < 8f || captured < 8f) return 1f;
        float ratio = preview / captured;
        if (Math.abs(ratio - 1f) < 0.05f) return 1f;
        return Math.max(0.67f, Math.min(1.8f, ratio));
    }

    public static Bitmap match(Bitmap captured, float previewLuminance) {
        if (captured == null) return null;
        float gain = gain(previewLuminance, averageLuminance(captured));
        if (gain == 1f) return captured;
        Bitmap corrected = Bitmap.createBitmap(captured.getWidth(), captured.getHeight(), Bitmap.Config.ARGB_8888);
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        paint.setColorFilter(new ColorMatrixColorFilter(new float[]{
                gain, 0, 0, 0, 0,
                0, gain, 0, 0, 0,
                0, 0, gain, 0, 0,
                0, 0, 0, 1, 0
        }));
        new Canvas(corrected).drawBitmap(captured, 0, 0, paint);
        captured.recycle();
        return corrected;
    }
}

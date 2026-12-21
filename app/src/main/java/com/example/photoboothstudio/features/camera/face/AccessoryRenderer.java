package com.example.photoboothstudio.features.camera.face;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.content.res.AppCompatResources;

import com.example.photoboothstudio.R;

import java.util.EnumMap;
import java.util.Map;

/**
 * Draws accessory artwork (vector drawables {@code fx_*.xml}) at landmark-derived placements.
 *
 * <p>Each vector is rasterized once (on first use) into an ARGB bitmap with a transparent
 * background and reused for every frame/photo; nothing is decoded per frame. One instance belongs
 * to one thread (the overlay view uses its own on the main thread, the photo processor its own on
 * the photo thread). {@link #release()} recycles the cached bitmaps.</p>
 */
public final class AccessoryRenderer {

    private static final String TAG = "AccessoryRenderer";
    /** Raster width of the cached artwork; enough for 900 px photo cells. */
    static final int RASTER_WIDTH = 640;

    private final Context appContext;
    private final Map<FaceEffect, Bitmap> cache = new EnumMap<>(FaceEffect.class);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Matrix matrix = new Matrix();
    private boolean released;

    public AccessoryRenderer(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
    }

    static int drawableFor(FaceEffect effect) {
        switch (effect) {
            case GLASSES:
                return R.drawable.fx_glasses;
            case CAT_EARS:
                return R.drawable.fx_cat_ears;
            case FROG_HAT:
                return R.drawable.fx_frog_hat;
            default:
                return 0;
        }
    }

    /** Cached raster of the artwork, or null for non-accessory effects / load failure. */
    @Nullable
    Bitmap artwork(FaceEffect effect) {
        if (released || effect == null || !effect.isAccessory()) {
            return null;
        }
        Bitmap cached = cache.get(effect);
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }
        Drawable d = AppCompatResources.getDrawable(appContext, drawableFor(effect));
        if (d == null || d.getIntrinsicWidth() <= 0 || d.getIntrinsicHeight() <= 0) {
            Log.e(TAG, "Artwork missing for " + effect);
            return null;
        }
        int w = RASTER_WIDTH;
        int h = Math.max(1, Math.round(w * d.getIntrinsicHeight() / (float) d.getIntrinsicWidth()));
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, w, h);
        d.draw(new Canvas(bmp));
        cache.put(effect, bmp);
        return bmp;
    }

    /**
     * Draws the accessory for one face. Returns false (and draws nothing) when the effect is not
     * an accessory, the geometry is null or the artwork is unavailable.
     */
    public boolean draw(@NonNull Canvas canvas, FaceEffect effect, @Nullable FaceGeometry geometry) {
        if (geometry == null) {
            return false;
        }
        Bitmap art = artwork(effect);
        if (art == null) {
            return false;
        }
        Mat3 m = AccessoryPlacement.assetToTarget(effect, geometry, art.getWidth(), art.getHeight());
        if (m == null) {
            return false;
        }
        matrix.setValues(m.toValues());
        canvas.drawBitmap(art, matrix, paint);
        return true;
    }

    public void release() {
        released = true;
        for (Bitmap b : cache.values()) {
            if (b != null && !b.isRecycled()) {
                b.recycle();
            }
        }
        cache.clear();
    }
}

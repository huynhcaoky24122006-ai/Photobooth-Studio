package com.example.photoboothstudio.features.camera.face;

import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Transparent view above the PreviewView that draws landmark-based accessories for every tracked
 * face (Task 3/8). Main thread only.
 *
 * <p>Each {@link #render} call replaces the previous state completely (one result → one draw, no
 * accumulation). Warp effects are rendered by the GPU processor, never here, so nothing is drawn
 * twice.</p>
 */
public class FaceEffectOverlayView extends View {

    private final List<FaceGeometry> geometries = new ArrayList<>();
    private FaceEffect effect = FaceEffect.NONE;
    private AccessoryRenderer renderer;

    public FaceEffectOverlayView(Context context) {
        this(context, null);
    }

    public FaceEffectOverlayView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setWillNotDraw(false);
    }

    private AccessoryRenderer renderer() {
        if (renderer == null) {
            renderer = new AccessoryRenderer(getContext());
        }
        return renderer;
    }

    /**
     * Replaces the drawn faces.
     *
     * @param frame         latest face frame (null clears)
     * @param bufferToView  analysis buffer → this view transform (null clears)
     * @return geometries in view coordinates (for tests / hints)
     */
    @NonNull
    public List<FaceGeometry> render(@Nullable FaceFrame frame, @Nullable Mat3 bufferToView,
                                     @NonNull FaceEffect currentEffect) {
        effect = currentEffect;
        geometries.clear();
        if (frame != null && bufferToView != null) {
            for (FaceTracker.TrackedFace face : frame.faces) {
                FaceGeometry g = FaceGeometry.from(face.mesh.transformed(bufferToView));
                if (g != null) {
                    geometries.add(g);
                }
            }
        }
        invalidate();
        return Collections.unmodifiableList(new ArrayList<>(geometries));
    }

    public void clear() {
        if (!geometries.isEmpty()) {
            geometries.clear();
            invalidate();
        }
    }

    public int faceCount() {
        return geometries.size();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (!effect.isAccessory() || geometries.isEmpty()) {
            return;
        }
        AccessoryRenderer r = renderer();
        for (FaceGeometry g : geometries) {
            r.draw(canvas, effect, g);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (renderer != null) {
            renderer.release();
            renderer = null;
        }
    }
}

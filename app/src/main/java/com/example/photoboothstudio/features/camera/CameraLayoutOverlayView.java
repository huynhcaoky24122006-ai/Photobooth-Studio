package com.example.photoboothstudio.features.camera;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.models.LayoutConfig;
import com.example.photoboothstudio.models.LayoutGeometry;

import java.util.ArrayList;
import java.util.List;

/**
 * CameraLayoutOverlayView phủ lên trên PreviewView để minh họa bố cục chụp ảnh
 * và hỗ trợ cắt ô xem trước (transparent window cutout) chính xác theo LayoutGeometry.
 */
public class CameraLayoutOverlayView extends View {

    private final Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint clearPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activeBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private LayoutConfig layoutConfig;
    private int activeShotIndex = 0;
    private final List<RectF> slotRects = new ArrayList<>();

    public CameraLayoutOverlayView(Context context) {
        this(context, null);
    }

    public CameraLayoutOverlayView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setLayerType(LAYER_TYPE_SOFTWARE, null);

        maskPaint.setColor(Color.parseColor("#60000000"));
        maskPaint.setStyle(Paint.Style.FILL);

        clearPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));

        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dp(2));
        borderPaint.setColor(Color.parseColor("#60FFFFFF"));

        activeBorderPaint.setStyle(Paint.Style.STROKE);
        activeBorderPaint.setStrokeWidth(dp(4));
        activeBorderPaint.setColor(ContextCompat.getColor(context, R.color.coral_pink));
    }

    public void setLayoutConfig(LayoutConfig layout) {
        this.layoutConfig = layout;
        invalidate();
    }

    public void setActiveShotIndex(int index) {
        this.activeShotIndex = index;
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        // Draw translucent dark mask over full screen
        canvas.drawRect(0, 0, w, h, maskPaint);

        if (layoutConfig == null) return;

        LayoutGeometry geometry = LayoutGeometry.forLayout(layoutConfig);
        slotRects.clear();
        slotRects.addAll(geometry.calculateViewSlots(w, h, dp(24)));

        for (int i = 0; i < slotRects.size(); i++) {
            RectF rect = slotRects.get(i);

            // Cut out transparent hole for camera preview
            canvas.drawRoundRect(rect, dp(14), dp(14), clearPaint);

            // Draw border
            if (i == activeShotIndex) {
                canvas.drawRoundRect(rect, dp(14), dp(14), activeBorderPaint);
            } else {
                canvas.drawRoundRect(rect, dp(14), dp(14), borderPaint);
            }
        }
    }

    private float dp(int value) {
        return value * getResources().getDisplayMetrics().density;
    }
}


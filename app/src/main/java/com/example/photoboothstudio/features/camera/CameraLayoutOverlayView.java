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

import java.util.ArrayList;
import java.util.List;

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

        int rows = Math.max(1, layoutConfig.getRows());
        int cols = Math.max(1, layoutConfig.getColumns());
        int count = Math.max(1, layoutConfig.getFrameCount());

        // Calculate aspect ratio of total layout
        int cellSize = 900;
        int gap = 24;
        int padding = 24;
        int totalWidth = cols * cellSize + (cols + 1) * gap;
        int totalHeight = rows * cellSize + (rows + 1) * gap;

        float targetRatio = totalWidth / (float) totalHeight;
        float viewRatio = w / (float) h;

        float containerW, containerH, containerLeft, containerTop;
        if (viewRatio > targetRatio) {
            containerH = h * 0.70f;
            containerW = containerH * targetRatio;
        } else {
            containerW = w * 0.82f;
            containerH = containerW / targetRatio;
        }

        containerLeft = (w - containerW) / 2f;
        containerTop = (h - containerH) / 2f - dp(24);

        slotRects.clear();
        float scale = containerW / (float) totalWidth;

        for (int i = 0; i < count; i++) {
            int r = i / cols;
            int c = i % cols;

            float cellLeft = containerLeft + (gap + c * (cellSize + gap)) * scale;
            float cellTop = containerTop + (padding + r * (cellSize + gap)) * scale;
            float cellRight = cellLeft + cellSize * scale;
            float cellBottom = cellTop + cellSize * scale;

            RectF rect = new RectF(cellLeft, cellTop, cellRight, cellBottom);
            slotRects.add(rect);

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

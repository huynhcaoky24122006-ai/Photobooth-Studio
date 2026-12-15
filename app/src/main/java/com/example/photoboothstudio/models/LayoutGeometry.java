package com.example.photoboothstudio.models;

import android.graphics.RectF;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * LayoutGeometry chuẩn hóa các thông số hình học (canvas width/height, cell positions/sizes, gap, padding, aspect ratio)
 * cho tất cả các bố cục chụp ảnh (1x1, 2x2, Strip3,...).
 */
public class LayoutGeometry implements Serializable {

    public static final String LAYOUT_1X1 = "layout_1x1";
    public static final String LAYOUT_2X2 = "layout_2x2";
    public static final String LAYOUT_STRIP3 = "layout_strip3";

    private final String layoutId;
    private final int canvasWidth;
    private final int canvasHeight;
    private final int rows;
    private final int columns;
    private final int frameCount;
    private final int cellSize;
    private final int padding;
    private final int gap;
    private final List<RectF> cellRects;

    public LayoutGeometry(String layoutId, int canvasWidth, int canvasHeight,
                          int rows, int columns, int frameCount,
                          int cellSize, int padding, int gap, List<RectF> cellRects) {
        this.layoutId = layoutId;
        this.canvasWidth = canvasWidth;
        this.canvasHeight = canvasHeight;
        this.rows = rows;
        this.columns = columns;
        this.frameCount = frameCount;
        this.cellSize = cellSize;
        this.padding = padding;
        this.gap = gap;
        this.cellRects = Collections.unmodifiableList(cellRects);
    }

    /**
     * Tạo LayoutGeometry dựa theo ID hoặc LayoutConfig.
     */
    public static LayoutGeometry forLayout(LayoutConfig config) {
        String id = config != null ? config.getId() : LAYOUT_1X1;
        return forLayoutId(id);
    }

    public static LayoutGeometry forLayoutId(String layoutId) {
        String id = layoutId != null ? layoutId.trim().toLowerCase() : LAYOUT_1X1;

        if (LAYOUT_2X2.equals(id)) {
            // 2x2: Canvas 1896x1896, cell 900x900, padding 24, gap 48
            // 24 + 900 + 48 + 900 + 24 = 1896
            int cellSize = 900;
            int padding = 24;
            int gap = 48;
            int width = 1896;
            int height = 1896;
            List<RectF> rects = new ArrayList<>();
            rects.add(new RectF(24, 24, 924, 924));
            rects.add(new RectF(972, 24, 1872, 924));
            rects.add(new RectF(24, 972, 924, 1872));
            rects.add(new RectF(972, 972, 1872, 1872));
            return new LayoutGeometry(LAYOUT_2X2, width, height, 2, 2, 4, cellSize, padding, gap, rects);
        } else if (LAYOUT_STRIP3.equals(id)) {
            // Strip 3: Canvas 948x2796, cell 900x900, padding 24, gap 24
            // W: 24 + 900 + 24 = 948
            // H: 24 + 900 + 24 + 900 + 24 + 900 + 24 = 2796
            int cellSize = 900;
            int padding = 24;
            int gap = 24;
            int width = 948;
            int height = 2796;
            List<RectF> rects = new ArrayList<>();
            rects.add(new RectF(24, 24, 924, 924));
            rects.add(new RectF(24, 948, 924, 1848));
            rects.add(new RectF(24, 1872, 924, 2772));
            return new LayoutGeometry(LAYOUT_STRIP3, width, height, 3, 1, 3, cellSize, padding, gap, rects);
        } else {
            // 1x1 default: Canvas 948x948, cell 900x900, padding 24, gap 24
            // 24 + 900 + 24 = 948
            int cellSize = 900;
            int padding = 24;
            int gap = 24;
            int width = 948;
            int height = 948;
            List<RectF> rects = new ArrayList<>();
            rects.add(new RectF(24, 24, 924, 924));
            return new LayoutGeometry(LAYOUT_1X1, width, height, 1, 1, 1, cellSize, padding, gap, rects);
        }
    }

    public String getLayoutId() {
        return layoutId;
    }

    public int getCanvasWidth() {
        return canvasWidth;
    }

    public int getCanvasHeight() {
        return canvasHeight;
    }

    public int getRows() {
        return rows;
    }

    public int getColumns() {
        return columns;
    }

    public int getFrameCount() {
        return frameCount;
    }

    public int getCellSize() {
        return cellSize;
    }

    public int getPadding() {
        return padding;
    }

    public int getGap() {
        return gap;
    }

    public float getAspectRatio() {
        return canvasWidth / (float) canvasHeight;
    }

    public List<RectF> getCellRects() {
        return cellRects;
    }

    /**
     * Tính toán vị trí các ô cell quy đổi theo kích thước của View container (px),
     * duy trì đúng tỉ lệ canvas layout.
     */
    public List<RectF> calculateViewSlots(int viewWidth, int viewHeight, float topOffset) {
        List<RectF> result = new ArrayList<>();
        if (viewWidth <= 0 || viewHeight <= 0) return result;

        float targetRatio = getAspectRatio();
        float viewRatio = viewWidth / (float) viewHeight;

        float containerW, containerH, containerLeft, containerTop;
        if (viewRatio > targetRatio) {
            containerH = viewHeight * 0.75f;
            containerW = containerH * targetRatio;
        } else {
            containerW = viewWidth * 0.85f;
            containerH = containerW / targetRatio;
        }

        containerLeft = (viewWidth - containerW) / 2f;
        containerTop = (viewHeight - containerH) / 2f - topOffset;

        float scale = containerW / (float) canvasWidth;

        for (RectF base : cellRects) {
            float left = containerLeft + base.left * scale;
            float top = containerTop + base.top * scale;
            float right = containerLeft + base.right * scale;
            float bottom = containerTop + base.bottom * scale;
            result.add(new RectF(left, top, right, bottom));
        }

        return result;
    }

    /**
     * Tính toán vị trí các ô cell vừa khít trong vùng Stage của CameraActivity,
     * giữ nguyên tỷ lệ chuẩn của LayoutGeometry mà không cần offset thủ công.
     */
    public List<RectF> calculateStageSlots(int stageWidth, int stageHeight) {
        List<RectF> result = new ArrayList<>();
        if (stageWidth <= 0 || stageHeight <= 0) return result;

        float targetRatio = getAspectRatio();
        float stageRatio = stageWidth / (float) stageHeight;
        float fillFraction = 0.92f;

        float containerW, containerH;
        if (stageRatio > targetRatio) {
            containerH = stageHeight * fillFraction;
            containerW = containerH * targetRatio;
        } else {
            containerW = stageWidth * fillFraction;
            containerH = containerW / targetRatio;
        }

        float containerLeft = (stageWidth - containerW) / 2f;
        float containerTop = (stageHeight - containerH) / 2f;
        float scale = containerW / (float) canvasWidth;

        for (RectF base : cellRects) {
            float left = containerLeft + base.left * scale;
            float top = containerTop + base.top * scale;
            float right = containerLeft + base.right * scale;
            float bottom = containerTop + base.bottom * scale;
            result.add(new RectF(left, top, right, bottom));
        }

        return result;
    }
}

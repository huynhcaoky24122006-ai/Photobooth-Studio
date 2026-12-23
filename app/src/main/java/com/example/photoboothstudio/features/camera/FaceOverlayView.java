package com.example.photoboothstudio.features.camera;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.photoboothstudio.R;

import java.util.ArrayList;
import java.util.List;

/**
 * FaceOverlayView - vẽ khung quanh khuôn mặt và tính gợi ý căn chỉnh.
 * Khung nhận vào đã ở toạ độ view (CameraActivity quy đổi bằng ma trận sensor → view của
 * PreviewView, nên đã tính cả crop, xoay và lật gương camera trước).
 */
public class FaceOverlayView extends View {

    public enum Hint {
        NO_FACE, MULTIPLE_FACES, MOVE_LEFT, MOVE_RIGHT, MOVE_UP, MOVE_DOWN,
        TOO_FAR, TOO_CLOSE, GOOD
    }

    private static final float OFFSET_X_LIMIT = 0.15f;   // lệch ngang tối đa (tỉ lệ chiều rộng view)
    private static final float OFFSET_Y_LIMIT = 0.15f;   // lệch dọc tối đa (tỉ lệ chiều cao view)
    private static final float TARGET_CENTER_Y = 0.40f;  // tâm mong muốn, hơi cao vì panel bố cục che phía dưới
    private static final float MIN_FACE_RATIO = 0.18f;   // chiều cao mặt / chiều cao view
    private static final float MAX_FACE_RATIO = 0.55f;

    private final Paint boxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<RectF> boxes = new ArrayList<>();
    private Hint hint = Hint.NO_FACE;
    private boolean drawBoxes = true;

    public FaceOverlayView(Context context) {
        this(context, null);
    }

    public FaceOverlayView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        // Kiểu ô lấy nét của camera: chỉ vẽ 4 góc, nét bo tròn.
        boxPaint.setStyle(Paint.Style.STROKE);
        boxPaint.setStrokeWidth(dp(4));
        boxPaint.setStrokeCap(Paint.Cap.ROUND);
    }

    /** Bật/tắt vẽ khung góc (tắt khi đang dùng hiệu ứng khuôn mặt để không che phụ kiện). */
    public void setDrawBoxes(boolean drawBoxes) {
        if (this.drawBoxes != drawBoxes) {
            this.drawBoxes = drawBoxes;
            invalidate();
        }
    }

    /**
     * Cập nhật khuôn mặt mới nhất (đã quy đổi sẵn sang toạ độ của view này, gồm cả lật gương
     * camera trước), vẽ lại và trả về gợi ý căn chỉnh.
     */
    @NonNull
    public Hint updateViewRects(@Nullable List<RectF> viewRects) {
        boxes.clear();
        int vw = getWidth();
        int vh = getHeight();
        if (viewRects == null || viewRects.isEmpty() || vw <= 0 || vh <= 0) {
            hint = Hint.NO_FACE;
            invalidate();
            return hint;
        }
        for (RectF r : viewRects) {
            boxes.add(new RectF(r));
        }
        hint = computeHint(vw, vh);
        invalidate();
        return hint;
    }

    /** Xoá khung và đưa về trạng thái chưa thấy mặt. */
    public void clear() {
        boxes.clear();
        hint = Hint.NO_FACE;
        invalidate();
    }

    private Hint computeHint(int vw, int vh) {
        if (boxes.size() > 1) {
            return Hint.MULTIPLE_FACES;
        }
        RectF b = boxes.get(0);
        float offsetX = (b.centerX() - vw / 2f) / vw;
        float offsetY = (b.centerY() - vh * TARGET_CENTER_Y) / vh;

        // Mặt nằm bên phải màn hình thì người chụp cần dịch sang trái, và ngược lại.
        if (offsetX > OFFSET_X_LIMIT) return Hint.MOVE_LEFT;
        if (offsetX < -OFFSET_X_LIMIT) return Hint.MOVE_RIGHT;
        if (offsetY > OFFSET_Y_LIMIT) return Hint.MOVE_UP;
        if (offsetY < -OFFSET_Y_LIMIT) return Hint.MOVE_DOWN;

        float ratio = b.height() / vh;
        if (ratio < MIN_FACE_RATIO) return Hint.TOO_FAR;
        if (ratio > MAX_FACE_RATIO) return Hint.TOO_CLOSE;
        return Hint.GOOD;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);

        // Trắng khi cần chỉnh, hồng thương hiệu khi đã đẹp.
        boxPaint.setColor(hint == Hint.GOOD
                ? ContextCompat.getColor(getContext(), R.color.coral_pink)
                : 0xFFFFFFFF);
        if (!drawBoxes) {
            return;
        }
        for (RectF box : boxes) {
            drawCorners(canvas, box);
        }
    }

    private void drawCorners(Canvas canvas, RectF b) {
        float len = Math.min(b.width(), b.height()) * 0.22f;
        // Trái trên
        canvas.drawLine(b.left, b.top, b.left + len, b.top, boxPaint);
        canvas.drawLine(b.left, b.top, b.left, b.top + len, boxPaint);
        // Phải trên
        canvas.drawLine(b.right, b.top, b.right - len, b.top, boxPaint);
        canvas.drawLine(b.right, b.top, b.right, b.top + len, boxPaint);
        // Trái dưới
        canvas.drawLine(b.left, b.bottom, b.left + len, b.bottom, boxPaint);
        canvas.drawLine(b.left, b.bottom, b.left, b.bottom - len, boxPaint);
        // Phải dưới
        canvas.drawLine(b.right, b.bottom, b.right - len, b.bottom, boxPaint);
        canvas.drawLine(b.right, b.bottom, b.right, b.bottom - len, boxPaint);
    }

    private float dp(int value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
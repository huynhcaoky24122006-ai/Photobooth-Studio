package com.example.photoboothstudio.features.editor;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.RectF;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.photoboothstudio.models.Frame;
import com.example.photoboothstudio.models.LayoutGeometry;
import com.example.photoboothstudio.models.PhotoWindow;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Kiểm tra tính tương thích layout, metadata photoWindows và kênh alpha của Frame PNG.
 * Không tự động chỉnh sửa PNG gốc.
 */
public final class FrameTemplateValidator {

    private static final int ALPHA_TRANSPARENT_MAX = 15;
    private static final int ALPHA_OPAQUE_MIN = 230;
    private static final float MIN_TRANSPARENT_RATIO = 0.50f;
    private static final float ASPECT_RATIO_TOLERANCE = 0.08f;

    private FrameTemplateValidator() {
    }

    public static class WindowAlphaStat {
        public final int index;
        public final float transparentRatio;
        public final float semiTransparentRatio;
        public final float opaqueRatio;

        public WindowAlphaStat(int index, float transparentRatio,
                               float semiTransparentRatio, float opaqueRatio) {
            this.index = index;
            this.transparentRatio = transparentRatio;
            this.semiTransparentRatio = semiTransparentRatio;
            this.opaqueRatio = opaqueRatio;
        }
    }

    public static class ValidationResult {
        private final boolean valid;
        private final List<String> errors;
        private final List<String> warnings;
        private final List<WindowAlphaStat> alphaStats;

        public ValidationResult(boolean valid, List<String> errors,
                                List<String> warnings, List<WindowAlphaStat> alphaStats) {
            this.valid = valid;
            this.errors = Collections.unmodifiableList(errors);
            this.warnings = Collections.unmodifiableList(warnings);
            this.alphaStats = Collections.unmodifiableList(alphaStats);
        }

        public boolean isValid() {
            return valid;
        }

        public boolean hasWarnings() {
            return !warnings.isEmpty();
        }

        public List<String> getErrors() {
            return errors;
        }

        public List<String> getWarnings() {
            return warnings;
        }

        public List<WindowAlphaStat> getAlphaStats() {
            return alphaStats;
        }

        public String getSummaryMessage() {
            if (!errors.isEmpty()) {
                return String.join("\n", errors);
            }
            if (!warnings.isEmpty()) {
                return String.join("\n", warnings);
            }
            return "Frame hợp lệ.";
        }
    }

    /**
     * Kiểm tra Frame targetLayout có tương thích với layout hiện tại không.
     * "ALL" (hoặc null/rỗng) tương thích với cả 1x1, 2x2 và Strip3.
     */
    public static boolean matchesLayout(@Nullable String targetLayout, @Nullable String currentLayoutId) {
        if (currentLayoutId == null || currentLayoutId.trim().isEmpty()) {
            return true;
        }
        String curLayout = currentLayoutId.trim();
        String tgtLayout = (targetLayout != null && !targetLayout.trim().isEmpty())
                ? targetLayout.trim() : "ALL";

        if ("ALL".equalsIgnoreCase(tgtLayout)) {
            return true;
        }
        return tgtLayout.equalsIgnoreCase(curLayout);
    }

    /**
     * Kiểm tra targetLayout có phải giá trị hợp lệ được hệ thống hỗ trợ không.
     */
    public static boolean isValidTargetLayout(@Nullable String targetLayout) {
        if (targetLayout == null || targetLayout.trim().isEmpty()) {
            return true; // fallback về ALL
        }
        String t = targetLayout.trim();
        return "ALL".equalsIgnoreCase(t)
                || LayoutGeometry.LAYOUT_1X1.equalsIgnoreCase(t)
                || LayoutGeometry.LAYOUT_2X2.equalsIgnoreCase(t)
                || LayoutGeometry.LAYOUT_STRIP3.equalsIgnoreCase(t);
    }

    /**
     * Phân biệt Frame Template toàn canvas (có targetLayout riêng hoặc có photoWindows)
     * với Frame cũ dùng chung per-cell ("ALL" và không có photoWindows).
     */
    public static boolean isFullCanvasTemplate(@Nullable Frame frame) {
        if (frame == null) return false;
        boolean hasCustomWindows = frame.getPhotoWindows() != null && !frame.getPhotoWindows().isEmpty();
        boolean isSpecificLayout = !"ALL".equalsIgnoreCase(frame.getTargetLayout());
        return isSpecificLayout || hasCustomWindows;
    }

    /**
     * Kiểm tra đầy đủ tính hợp lệ của Frame metadata và Bitmap PNG.
     */
    @NonNull
    public static ValidationResult validate(@Nullable Frame frame,
                                            @Nullable Bitmap frameBitmap,
                                            @Nullable String currentLayoutId) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        List<WindowAlphaStat> alphaStats = new ArrayList<>();

        if (frame == null) {
            errors.add("Thiếu thông tin Frame.");
            return new ValidationResult(false, errors, warnings, alphaStats);
        }
        if (frameBitmap == null || frameBitmap.getWidth() <= 0 || frameBitmap.getHeight() <= 0) {
            errors.add("Không thể giải mã ảnh PNG của Frame.");
            return new ValidationResult(false, errors, warnings, alphaStats);
        }

        String targetLayout = frame.getTargetLayout();
        if (!isValidTargetLayout(targetLayout)) {
            errors.add("targetLayout không hợp lệ: " + targetLayout);
        }
        if (currentLayoutId != null && !matchesLayout(targetLayout, currentLayoutId)) {
            errors.add("Frame (" + targetLayout + ") không tương thích với bố cục " + currentLayoutId + ".");
        }

        if (!frameBitmap.hasAlpha()) {
            warnings.add("PNG không có kênh alpha; ảnh phía dưới có thể bị che khuất.");
        }

        int canvasW = frame.getCanvasWidth();
        int canvasH = frame.getCanvasHeight();
        if (canvasW <= 0 || canvasH <= 0) {
            errors.add("Kích thước canvasWidth/canvasHeight không hợp lệ.");
        } else if (isFullCanvasTemplate(frame)) {
            float bitmapRatio = frameBitmap.getWidth() / (float) frameBitmap.getHeight();
            float canvasRatio = canvasW / (float) canvasH;
            if (Math.abs(bitmapRatio - canvasRatio) > ASPECT_RATIO_TOLERANCE) {
                errors.add("Tỷ lệ PNG (" + frameBitmap.getWidth() + "x" + frameBitmap.getHeight()
                        + ") không khớp Canvas (" + canvasW + "x" + canvasH + ").");
            }
        }

        List<PhotoWindow> windows = frame.getPhotoWindows();
        if (windows != null && !windows.isEmpty() && canvasW > 0 && canvasH > 0) {
            validatePhotoWindows(windows, targetLayout, canvasW, canvasH,
                    frameBitmap, errors, warnings, alphaStats);
        }

        return new ValidationResult(errors.isEmpty(), errors, warnings, alphaStats);
    }

    private static void validatePhotoWindows(List<PhotoWindow> windows,
                                             String targetLayout,
                                             int canvasW,
                                             int canvasH,
                                             Bitmap frameBitmap,
                                             List<String> errors,
                                             List<String> warnings,
                                             List<WindowAlphaStat> alphaStats) {
        if (!"ALL".equalsIgnoreCase(targetLayout)) {
            int expectedCount = LayoutGeometry.forLayoutId(targetLayout).getFrameCount();
            if (windows.size() != expectedCount) {
                errors.add("Số photoWindows (" + windows.size()
                        + ") không khớp bố cục " + targetLayout + " (cần " + expectedCount + ").");
            }
        }

        Set<Integer> seenIndices = new HashSet<>();
        List<RectF> windowRects = new ArrayList<>();

        for (int i = 0; i < windows.size(); i++) {
            PhotoWindow w = windows.get(i);
            if (w == null) {
                errors.add("photoWindow tại vị trí " + i + " bị null.");
                continue;
            }
            if (w.getWidth() <= 0 || w.getHeight() <= 0) {
                errors.add("photoWindow[" + w.getIndex() + "] có kích thước <= 0.");
                continue;
            }
            if (w.getX() < -1f || w.getY() < -1f
                    || w.getX() + w.getWidth() > canvasW + 1f
                    || w.getY() + w.getHeight() > canvasH + 1f) {
                errors.add("photoWindow[" + w.getIndex() + "] vượt ra ngoài phạm vi Canvas ("
                        + canvasW + "x" + canvasH + ").");
            }
            if (!seenIndices.add(w.getIndex())) {
                errors.add("Trùng index photoWindow: " + w.getIndex());
            }

            RectF rect = new RectF(w.getX(), w.getY(),
                    w.getX() + w.getWidth(), w.getY() + w.getHeight());
            for (int j = 0; j < windowRects.size(); j++) {
                RectF other = windowRects.get(j);
                RectF intersect = new RectF(rect);
                if (intersect.intersect(other) && intersect.width() > 2f && intersect.height() > 2f) {
                    errors.add("photoWindow[" + w.getIndex() + "] bị chồng lấn với ô khác.");
                    break;
                }
            }
            windowRects.add(rect);

            WindowAlphaStat stat = inspectWindowAlpha(frameBitmap, w, canvasW, canvasH);
            alphaStats.add(stat);
            if (stat.transparentRatio < MIN_TRANSPARENT_RATIO) {
                warnings.add(String.format("Vùng ảnh #%d chỉ trong suốt %.0f%% (có thể che ảnh).",
                        w.getIndex(), stat.transparentRatio * 100f));
            }
        }

        for (int expectedIdx = 0; expectedIdx < windows.size(); expectedIdx++) {
            if (!seenIndices.contains(expectedIdx)) {
                errors.add("Thiếu index photoWindow: " + expectedIdx);
            }
        }
    }

    private static WindowAlphaStat inspectWindowAlpha(Bitmap bitmap, PhotoWindow window,
                                                      int canvasW, int canvasH) {
        int bmpW = bitmap.getWidth();
        int bmpH = bitmap.getHeight();
        float scaleX = bmpW / (float) canvasW;
        float scaleY = bmpH / (float) canvasH;

        // Lấy mẫu vùng 80% bên trong cửa sổ để tránh viền trang trí sát mép
        float insetX = window.getWidth() * 0.1f;
        float insetY = window.getHeight() * 0.1f;
        int startX = Math.max(0, Math.round((window.getX() + insetX) * scaleX));
        int endX = Math.min(bmpW - 1, Math.round((window.getX() + window.getWidth() - insetX) * scaleX));
        int startY = Math.max(0, Math.round((window.getY() + insetY) * scaleY));
        int endY = Math.min(bmpH - 1, Math.round((window.getY() + window.getHeight() - insetY) * scaleY));

        if (endX <= startX || endY <= startY) {
            return new WindowAlphaStat(window.getIndex(), 0f, 0f, 1f);
        }

        int stepX = Math.max(1, (endX - startX) / 16);
        int stepY = Math.max(1, (endY - startY) / 16);
        int total = 0;
        int transparent = 0;
        int semi = 0;
        int opaque = 0;

        for (int y = startY; y <= endY; y += stepY) {
            for (int x = startX; x <= endX; x += stepX) {
                int alpha = Color.alpha(bitmap.getPixel(x, y));
                total++;
                if (alpha <= ALPHA_TRANSPARENT_MAX) {
                    transparent++;
                } else if (alpha >= ALPHA_OPAQUE_MIN) {
                    opaque++;
                } else {
                    semi++;
                }
            }
        }

        if (total == 0) {
            return new WindowAlphaStat(window.getIndex(), 0f, 0f, 1f);
        }
        return new WindowAlphaStat(
                window.getIndex(),
                transparent / (float) total,
                semi / (float) total,
                opaque / (float) total
        );
    }
}

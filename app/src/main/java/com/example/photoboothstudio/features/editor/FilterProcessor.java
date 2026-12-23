package com.example.photoboothstudio.features.editor;

import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.widget.ImageView;

/**
 * FilterProcessor - tập hợp các bộ lọc màu cơ bản áp dụng cho ảnh trong Editor.
 *
 * <p>Mọi bộ lọc là phép biến đổi màu affine (ColorMatrix 4x5). Cường độ 0..100 được áp dụng bằng
 * nội suy tuyến tính giữa ma trận identity (ảnh gốc) và ma trận đầy đủ của bộ lọc:
 * {@code M(t) = (1 - t) * I + t * M}. Vì phép biến đổi là tuyến tính theo màu, điều này tương đương
 * chính xác với trộn từng pixel {@code (1 - t) * gốc + t * đã lọc}, nhưng không cần tạo bitmap trung gian.
 * Preview (ImageView) và export (Paint) dùng chung {@link #buildMatrix(FilterType, int)} nên luôn khớp nhau.</p>
 */
public final class FilterProcessor {

    public static final int MIN_INTENSITY = 0;
    public static final int MAX_INTENSITY = 100;
    /** Cường độ mặc định khi chọn một bộ lọc lần đầu trong phiên: hiển thị đầy đủ hiệu ứng. */
    public static final int DEFAULT_INTENSITY = MAX_INTENSITY;

    /** Ma trận identity 4x5 (giống {@code new ColorMatrix()}), khai báo tĩnh để kiểm thử được trên JVM. */
    private static final float[] IDENTITY = {
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
    };

    public enum FilterType {
        NONE("Gốc"),
        GRAYSCALE("Đen trắng"),
        SEPIA("Sepia"),
        WARM("Ấm"),
        COOL("Lạnh"),
        VINTAGE("Cổ điển");

        private final String displayName;

        FilterType(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }

        /** NONE là ảnh gốc nên không có cường độ để chỉnh. */
        public boolean supportsIntensity() {
            return this != NONE;
        }
    }

    private FilterProcessor() {
    }

    /** Áp dụng bộ lọc với cường độ tối đa (giữ hành vi cũ). */
    public static void applyTo(ImageView imageView, FilterType type) {
        applyTo(imageView, type, MAX_INTENSITY);
    }

    /**
     * Áp dụng bộ lọc lên ImageView dưới dạng ColorFilter: không sao chép pixel, rẻ để gọi liên tục
     * khi kéo thanh trượt. Bitmap nguồn của ImageView không bị thay đổi nên không có hiệu ứng cộng dồn.
     */
    public static void applyTo(ImageView imageView, FilterType type, int intensity) {
        if (imageView == null) {
            return;
        }
        ColorMatrix matrix = buildMatrixOrNull(type, intensity);
        if (matrix == null) {
            imageView.clearColorFilter();
            return;
        }
        imageView.setColorFilter(new ColorMatrixColorFilter(matrix));
    }

    /**
     * ColorFilter cho export, hoặc null khi không cần lọc (NONE hoặc cường độ 0).
     */
    public static ColorMatrixColorFilter buildColorFilter(FilterType type, int intensity) {
        ColorMatrix matrix = buildMatrixOrNull(type, intensity);
        return matrix == null ? null : new ColorMatrixColorFilter(matrix);
    }

    private static ColorMatrix buildMatrixOrNull(FilterType type, int intensity) {
        if (type == null || !type.supportsIntensity() || clampIntensity(intensity) == MIN_INTENSITY) {
            return null;
        }
        return buildMatrix(type, intensity);
    }

    /** Ma trận đầy đủ của bộ lọc (cường độ 100). */
    public static ColorMatrix buildMatrix(FilterType type) {
        return buildMatrix(type, MAX_INTENSITY);
    }

    /** Ma trận của bộ lọc ở cường độ {@code intensity} (0..100, giá trị ngoài khoảng bị kẹp). */
    public static ColorMatrix buildMatrix(FilterType type, int intensity) {
        float[] full = buildFullMatrix(type).getArray();
        return new ColorMatrix(lerpWithIdentity(full, clampIntensity(intensity) / (float) MAX_INTENSITY));
    }

    /** Nội suy {@code (1 - t) * I + t * full}; t ngoài [0, 1] bị kẹp. */
    static float[] lerpWithIdentity(float[] full, float t) {
        float k = Math.max(0f, Math.min(1f, t));
        float[] out = new float[IDENTITY.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = IDENTITY[i] + (full[i] - IDENTITY[i]) * k;
        }
        return out;
    }

    public static int clampIntensity(int intensity) {
        return Math.max(MIN_INTENSITY, Math.min(MAX_INTENSITY, intensity));
    }

    private static ColorMatrix buildFullMatrix(FilterType type) {
        ColorMatrix matrix = new ColorMatrix();
        if (type == null) {
            return matrix;
        }
        switch (type) {
            case GRAYSCALE:
                matrix.setSaturation(0f);
                break;
            case SEPIA:
                matrix.setSaturation(0.35f);
                matrix.postConcat(new ColorMatrix(new float[]{
                        1.15f, 0.05f, 0f, 0f, 12f,
                        0.05f, 1.0f, 0f, 0f, 4f,
                        0f, 0.05f, 0.82f, 0f, -8f,
                        0f, 0f, 0f, 1f, 0f
                }));
                break;
            case WARM:
                matrix.postConcat(new ColorMatrix(new float[]{
                        1.12f, 0f, 0f, 0f, 12f,
                        0f, 1.02f, 0f, 0f, 2f,
                        0f, 0f, 0.88f, 0f, -10f,
                        0f, 0f, 0f, 1f, 0f
                }));
                break;
            case COOL:
                matrix.postConcat(new ColorMatrix(new float[]{
                        0.88f, 0f, 0f, 0f, -8f,
                        0f, 1.0f, 0f, 0f, 2f,
                        0f, 0f, 1.14f, 0f, 12f,
                        0f, 0f, 0f, 1f, 0f
                }));
                break;
            case VINTAGE:
                matrix.setSaturation(0.55f);
                matrix.postConcat(new ColorMatrix(new float[]{
                        0.95f, 0.08f, 0f, 0f, 8f,
                        0.04f, 0.92f, 0f, 0f, 4f,
                        0f, 0.06f, 0.85f, 0f, -6f,
                        0f, 0f, 0f, 1f, 0f
                }));
                break;
            case NONE:
            default:
                break;
        }
        return matrix;
    }
}

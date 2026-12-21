package com.example.photoboothstudio.features.editor;

import java.util.EnumMap;
import java.util.Map;

/**
 * Trạng thái bộ lọc trong một phiên chỉnh sửa: bộ lọc đang chọn và cường độ riêng của từng bộ lọc.
 *
 * <p>Bộ lọc chưa từng chỉnh dùng {@link FilterProcessor#DEFAULT_INTENSITY} (100). Quay lại một bộ lọc
 * đã chỉnh sẽ khôi phục cường độ đã chọn. NONE (ảnh gốc) luôn có cường độ hiệu dụng 0.</p>
 */
public final class FilterIntensityState {

    private final Map<FilterProcessor.FilterType, Integer> intensities =
            new EnumMap<>(FilterProcessor.FilterType.class);
    private FilterProcessor.FilterType current = FilterProcessor.FilterType.NONE;

    public FilterProcessor.FilterType getCurrent() {
        return current;
    }

    public void select(FilterProcessor.FilterType type) {
        current = type == null ? FilterProcessor.FilterType.NONE : type;
    }

    /** Cường độ của bộ lọc đang chọn (0 với NONE). */
    public int getCurrentIntensity() {
        return getIntensity(current);
    }

    public int getIntensity(FilterProcessor.FilterType type) {
        if (type == null || !type.supportsIntensity()) {
            return FilterProcessor.MIN_INTENSITY;
        }
        Integer value = intensities.get(type);
        return value == null ? FilterProcessor.DEFAULT_INTENSITY : value;
    }

    /** Ghi cường độ cho bộ lọc đang chọn; bỏ qua với NONE. */
    public void setCurrentIntensity(int intensity) {
        if (current.supportsIntensity()) {
            intensities.put(current, FilterProcessor.clampIntensity(intensity));
        }
    }

    /** Mảng cường độ theo thứ tự {@code FilterType.values()}, dùng cho onSaveInstanceState. */
    public int[] toArray() {
        FilterProcessor.FilterType[] types = FilterProcessor.FilterType.values();
        int[] out = new int[types.length];
        for (int i = 0; i < types.length; i++) {
            out[i] = getIntensity(types[i]);
        }
        return out;
    }

    /** Khôi phục từ {@link #toArray()}; an toàn với mảng null hoặc độ dài khác. */
    public void restore(String currentName, int[] values) {
        FilterProcessor.FilterType[] types = FilterProcessor.FilterType.values();
        if (values != null) {
            for (int i = 0; i < Math.min(values.length, types.length); i++) {
                if (types[i].supportsIntensity()) {
                    intensities.put(types[i], FilterProcessor.clampIntensity(values[i]));
                }
            }
        }
        if (currentName != null) {
            for (FilterProcessor.FilterType type : types) {
                if (type.name().equals(currentName)) {
                    current = type;
                    break;
                }
            }
        }
    }
}

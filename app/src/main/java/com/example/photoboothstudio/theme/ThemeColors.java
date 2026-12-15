package com.example.photoboothstudio.theme;

/**
 * ThemeColors cung cấp các semantic colors tương ứng với chế độ Light/Dark,
 * Palette được chọn, và màu tùy chỉnh (Primary/Accent).
 * Sử dụng thuần Java cho tính toán tương phản WCAG & phối màu mượt mà.
 */
public class ThemeColors {
    public final boolean isDark;
    public final int primary;
    public final int onPrimary;
    public final int primaryContainer;
    public final int onPrimaryContainer;

    public final int secondary;
    public final int onSecondary;
    public final int secondaryContainer;
    public final int onSecondaryContainer;

    public final int accent;
    public final int onAccent;
    public final int accentContainer;
    public final int onAccentContainer;

    public final int background;
    public final int onBackground;

    public final int surface;
    public final int onSurface;
    public final int surfaceVariant;
    public final int onSurfaceVariant;

    public final int cardBackground;
    public final int dialogBackground;
    public final int inputBackground;

    public final int outline;
    public final int divider;

    public final int error;
    public final int success;
    public final int warning;
    public final int vipGold;

    public ThemeColors(boolean isDark, int primary, int accent, int lightBg, int lightSurface, int darkBg, int darkSurface) {
        this.isDark = isDark;
        this.primary = primary;
        this.accent = accent;

        // Tính toán màu chữ trên Primary (onPrimary) và Accent (onAccent) với contrast tối thiểu 4.5:1
        this.onPrimary = getOptimalTextColor(primary);
        this.onAccent = getOptimalTextColor(accent);

        int colorWhite = ThemePalette.parseHexColor("#FFFFFF");
        int colorBlack = ThemePalette.parseHexColor("#000000");

        if (isDark) {
            this.background = darkBg;
            this.surface = darkSurface;
            this.surfaceVariant = blendARGB(darkSurface, colorWhite, 0.08f);
            this.onBackground = ThemePalette.parseHexColor("#EEEEEE");
            this.onSurface = ThemePalette.parseHexColor("#E1E2E1");
            this.onSurfaceVariant = ThemePalette.parseHexColor("#C4C7C5");

            this.primaryContainer = blendARGB(primary, colorBlack, 0.4f);
            this.onPrimaryContainer = blendARGB(primary, colorWhite, 0.7f);

            this.secondary = blendARGB(primary, colorWhite, 0.3f);
            this.onSecondary = colorBlack;
            this.secondaryContainer = blendARGB(secondary, colorBlack, 0.5f);
            this.onSecondaryContainer = blendARGB(secondary, colorWhite, 0.8f);

            this.accentContainer = blendARGB(accent, colorBlack, 0.4f);
            this.onAccentContainer = blendARGB(accent, colorWhite, 0.7f);

            this.cardBackground = darkSurface;
            this.dialogBackground = blendARGB(darkSurface, colorWhite, 0.05f);
            this.inputBackground = blendARGB(darkSurface, colorWhite, 0.07f);

            this.outline = ThemePalette.parseHexColor("#444746");
            this.divider = ThemePalette.parseHexColor("#2C2E2D");

            this.error = ThemePalette.parseHexColor("#FF8A80");
            this.success = ThemePalette.parseHexColor("#81C784");
            this.warning = ThemePalette.parseHexColor("#FFB74D");
        } else {
            this.background = lightBg;
            this.surface = lightSurface;
            this.surfaceVariant = blendARGB(lightSurface, colorBlack, 0.05f);
            this.onBackground = ThemePalette.parseHexColor("#1C1B1F");
            this.onSurface = ThemePalette.parseHexColor("#1C1B1F");
            this.onSurfaceVariant = ThemePalette.parseHexColor("#49454F");

            this.primaryContainer = blendARGB(primary, colorWhite, 0.8f);
            this.onPrimaryContainer = blendARGB(primary, colorBlack, 0.4f);

            this.secondary = blendARGB(primary, colorBlack, 0.2f);
            this.onSecondary = colorWhite;
            this.secondaryContainer = blendARGB(secondary, colorWhite, 0.85f);
            this.onSecondaryContainer = blendARGB(secondary, colorBlack, 0.4f);

            this.accentContainer = blendARGB(accent, colorWhite, 0.8f);
            this.onAccentContainer = blendARGB(accent, colorBlack, 0.4f);

            this.cardBackground = lightSurface;
            this.dialogBackground = blendARGB(lightSurface, colorBlack, 0.02f);
            this.inputBackground = blendARGB(lightSurface, colorBlack, 0.04f);

            this.outline = ThemePalette.parseHexColor("#79747E");
            this.divider = ThemePalette.parseHexColor("#E0E0E0");

            this.error = ThemePalette.parseHexColor("#D32F2F");
            this.success = ThemePalette.parseHexColor("#388E3C");
            this.warning = ThemePalette.parseHexColor("#F57C00");
        }

        this.vipGold = ThemePalette.parseHexColor("#FFD700");
    }

    /**
     * Tính toán màu chữ tối ưu (Trắng hoặc Đen) dựa trên chỉ số tương phản WCAG (Contrast Ratio).
     */
    public static int getOptimalTextColor(int backgroundColor) {
        int colorWhite = ThemePalette.parseHexColor("#FFFFFF");
        int colorDark = ThemePalette.parseHexColor("#111111");

        double contrastWithWhite = calculateContrast(colorWhite, backgroundColor);
        double contrastWithDark = calculateContrast(colorDark, backgroundColor);

        return contrastWithWhite >= contrastWithDark ? colorWhite : colorDark;
    }

    /**
     * Kiểm tra tương phản WCAG (tối thiểu 4.5:1 cho text thường, 3.0:1 cho text lớn)
     */
    public static boolean hasValidContrast(int foreground, int background, boolean isLargeText) {
        double contrast = calculateContrast(foreground, background);
        double minContrast = isLargeText ? 3.0 : 4.5;
        return contrast >= minContrast;
    }

    public static double calculateLuminance(int color) {
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;

        double dr = r / 255.0;
        double dg = g / 255.0;
        double db = b / 255.0;

        double lr = (dr <= 0.03928) ? dr / 12.92 : Math.pow((dr + 0.055) / 1.055, 2.4);
        double lg = (dg <= 0.03928) ? dg / 12.92 : Math.pow((dg + 0.055) / 1.055, 2.4);
        double lb = (db <= 0.03928) ? db / 12.92 : Math.pow((db + 0.055) / 1.055, 2.4);

        return 0.2126 * lr + 0.7152 * lg + 0.0722 * lb;
    }

    public static double calculateContrast(int color1, int color2) {
        double l1 = calculateLuminance(color1);
        double l2 = calculateLuminance(color2);
        double lighter = Math.max(l1, l2);
        double darker = Math.min(l1, l2);
        return (lighter + 0.05) / (darker + 0.05);
    }

    public static int blendARGB(int color1, int color2, float ratio) {
        float inverseRatio = 1.0f - ratio;

        int a1 = (color1 >> 24) & 0xFF;
        int r1 = (color1 >> 16) & 0xFF;
        int g1 = (color1 >> 8) & 0xFF;
        int b1 = color1 & 0xFF;

        int a2 = (color2 >> 24) & 0xFF;
        int r2 = (color2 >> 16) & 0xFF;
        int g2 = (color2 >> 8) & 0xFF;
        int b2 = color2 & 0xFF;

        int a = Math.round(a1 * inverseRatio + a2 * ratio);
        int r = Math.round(r1 * inverseRatio + r2 * ratio);
        int g = Math.round(g1 * inverseRatio + g2 * ratio);
        int b = Math.round(b1 * inverseRatio + b2 * ratio);

        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}

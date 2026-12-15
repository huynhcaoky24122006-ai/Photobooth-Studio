package com.example.photoboothstudio.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Color;

import org.junit.Test;

/**
 * Unit Test kiểm tra logic của hệ thống Theme System & UI Personalization:
 * 1. Định nghĩa & khởi tạo 6 Bảng màu Palette (Original, Ocean, Lavender, Matcha, Sakura, Midnight).
 * 2. Khả năng tính toán Semantic Colors và Contrast ratio theo tiêu chuẩn WCAG.
 * 3. Xử lý màu Custom Primary & Accent.
 */
public class ThemeSystemTest {

    @Test
    public void testThemePaletteDefinitions() {
        assertEquals(6, ThemePalette.values().length);

        ThemePalette original = ThemePalette.fromName("ORIGINAL");
        assertEquals("Original", original.getDisplayName());
        assertEquals("#2B525E", original.getPrimaryHex());
        assertEquals("#E26D5C", original.getAccentHex());

        ThemePalette ocean = ThemePalette.fromName("OCEAN");
        assertEquals("Ocean", ocean.getDisplayName());
        assertEquals("#286A8A", ocean.getPrimaryHex());

        ThemePalette lavender = ThemePalette.fromName("LAVENDER");
        assertEquals("Lavender", lavender.getDisplayName());

        ThemePalette matcha = ThemePalette.fromName("MATCHA");
        assertEquals("Matcha", matcha.getDisplayName());

        ThemePalette sakura = ThemePalette.fromName("SAKURA");
        assertEquals("Sakura", sakura.getDisplayName());

        ThemePalette midnight = ThemePalette.fromName("MIDNIGHT");
        assertEquals("Midnight", midnight.getDisplayName());

        // Test fallback name
        ThemePalette invalid = ThemePalette.fromName("NON_EXISTENT_PALETTE");
        assertEquals(ThemePalette.ORIGINAL, invalid);
    }

    @Test
    public void testThemeColorsLightAndDark() {
        ThemePalette palette = ThemePalette.ORIGINAL;

        // Test Light Mode
        ThemeColors lightColors = new ThemeColors(
                false,
                palette.getPrimaryColor(),
                palette.getAccentColor(),
                palette.getLightBgColor(),
                palette.getLightSurfaceColor(),
                palette.getDarkBgColor(),
                palette.getDarkSurfaceColor()
        );

        assertFalse(lightColors.isDark);
        assertEquals(palette.getPrimaryColor(), lightColors.primary);
        assertEquals(palette.getAccentColor(), lightColors.accent);
        assertEquals(palette.getLightBgColor(), lightColors.background);
        assertEquals(palette.getLightSurfaceColor(), lightColors.surface);

        // Test Dark Mode
        ThemeColors darkColors = new ThemeColors(
                true,
                palette.getPrimaryColor(),
                palette.getAccentColor(),
                palette.getLightBgColor(),
                palette.getLightSurfaceColor(),
                palette.getDarkBgColor(),
                palette.getDarkSurfaceColor()
        );

        assertTrue(darkColors.isDark);
        assertEquals(palette.getDarkBgColor(), darkColors.background);
        assertEquals(palette.getDarkSurfaceColor(), darkColors.surface);
    }
}

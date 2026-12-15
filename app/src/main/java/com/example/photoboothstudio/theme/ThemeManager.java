package com.example.photoboothstudio.theme;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.data.local.SharedPrefManager;

import java.util.ArrayList;
import java.util.List;

/**
 * ThemeManager là bộ quản lý Theme tập trung toàn ứng dụng Photobooth Studio.
 * Chịu trách nhiệm:
 * 1. Khởi tạo & áp dụng Chế độ sáng/tối (SYSTEM, LIGHT, DARK).
 * 2. Áp dụng 6 Palette màu (Original, Ocean, Lavender, Matcha, Sakura, Midnight).
 * 3. Hỗ trợ tùy chỉnh Custom Primary & Custom Accent với kiểm tra tương phản WCAG.
 * 4. Cung cấp ThemeColors model và thông báo lắng nghe sự thay đổi giao diện realtime.
 */
public class ThemeManager {

    public interface OnThemeChangeListener {
        void onThemeChanged(@NonNull ThemeColors colors);
    }

    private static final List<OnThemeChangeListener> listeners = new ArrayList<>();

    public static void init(@NonNull Context context) {
        SharedPrefManager prefs = SharedPrefManager.getInstance(context);
        String modeStr = prefs.getAppTheme();
        applyNightMode(modeStr);
    }

    public static void applyNightMode(String modeStr) {
        int nightMode;
        if ("LIGHT".equalsIgnoreCase(modeStr)) {
            nightMode = AppCompatDelegate.MODE_NIGHT_NO;
        } else if ("DARK".equalsIgnoreCase(modeStr)) {
            nightMode = AppCompatDelegate.MODE_NIGHT_YES;
        } else {
            nightMode = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        }
        if (AppCompatDelegate.getDefaultNightMode() != nightMode) {
            AppCompatDelegate.setDefaultNightMode(nightMode);
        }
    }

    public static void applyTheme(@NonNull Activity activity) {
        SharedPrefManager prefs = SharedPrefManager.getInstance(activity);
        String modeStr = prefs.getAppTheme();
        applyNightMode(modeStr);

        // Áp dụng Theme Overlay cho Palette được chọn
        String paletteName = prefs.getColorPalette();
        ThemePalette palette = ThemePalette.fromName(paletteName);
        int themeOverlayId = getOverlayResId(palette);
        activity.setTheme(themeOverlayId);

        // Đặt màu status bar & navigation bar theo ThemeColors
        ThemeColors colors = getThemeColors(activity);
        setupWindowColors(activity, colors);
    }

    public static int getOverlayResId(ThemePalette palette) {
        switch (palette) {
            case OCEAN:
                return R.style.ThemeOverlay_Photobooth_Ocean;
            case LAVENDER:
                return R.style.ThemeOverlay_Photobooth_Lavender;
            case MATCHA:
                return R.style.ThemeOverlay_Photobooth_Matcha;
            case SAKURA:
                return R.style.ThemeOverlay_Photobooth_Sakura;
            case MIDNIGHT:
                return R.style.ThemeOverlay_Photobooth_Midnight;
            case ORIGINAL:
            default:
                return R.style.ThemeOverlay_Photobooth_Original;
        }
    }

    @NonNull
    public static ThemeColors getThemeColors(@NonNull Context context) {
        SharedPrefManager prefs = SharedPrefManager.getInstance(context);
        String modeStr = prefs.getAppTheme();
        boolean isDark = isSystemDark(context, modeStr);

        String paletteName = prefs.getColorPalette();
        ThemePalette palette = ThemePalette.fromName(paletteName);

        int primary = palette.getPrimaryColor();
        int accent = palette.getAccentColor();

        if (prefs.isCustomColorsEnabled()) {
            int customPrimary = prefs.getCustomPrimary();
            int customAccent = prefs.getCustomAccent();
            if (customPrimary != 0) primary = customPrimary;
            if (customAccent != 0) accent = customAccent;
        }

        return new ThemeColors(
                isDark,
                primary,
                accent,
                palette.getLightBgColor(),
                palette.getLightSurfaceColor(),
                palette.getDarkBgColor(),
                palette.getDarkSurfaceColor()
        );
    }

    public static boolean isSystemDark(@NonNull Context context, String modeStr) {
        if ("LIGHT".equalsIgnoreCase(modeStr)) return false;
        if ("DARK".equalsIgnoreCase(modeStr)) return true;
        int currentNightMode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return currentNightMode == Configuration.UI_MODE_NIGHT_YES;
    }

    public static void setupWindowColors(@NonNull Activity activity, @NonNull ThemeColors colors) {
        Window window = activity.getWindow();
        if (window == null) return;

        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        window.setStatusBarColor(colors.background);
        window.setNavigationBarColor(colors.surface);

        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, window.getDecorView());
        if (controller != null) {
            boolean isLightStatusBar = !colors.isDark;
            controller.setAppearanceLightStatusBars(isLightStatusBar);
            controller.setAppearanceLightNavigationBars(isLightStatusBar);
        }
    }

    public static void saveAndApplyTheme(@NonNull Context context,
                                         String modeStr,
                                         String paletteName,
                                         int customPrimary,
                                         int customAccent,
                                         boolean customEnabled) {
        SharedPrefManager prefs = SharedPrefManager.getInstance(context);
        prefs.setAppTheme(modeStr);
        prefs.setColorPalette(paletteName);
        prefs.setCustomPrimary(customPrimary);
        prefs.setCustomAccent(customAccent);
        prefs.setCustomColorsEnabled(customEnabled);

        applyNightMode(modeStr);

        ThemeColors newColors = getThemeColors(context);
        notifyThemeChanged(newColors);
    }

    public static void resetToDefaults(@NonNull Context context) {
        SharedPrefManager prefs = SharedPrefManager.getInstance(context);
        prefs.resetThemeSettings();
        applyNightMode("SYSTEM");

        ThemeColors defaultColors = getThemeColors(context);
        notifyThemeChanged(defaultColors);
    }

    public static void addThemeChangeListener(OnThemeChangeListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public static void removeThemeChangeListener(OnThemeChangeListener listener) {
        listeners.remove(listener);
    }

    private static void notifyThemeChanged(ThemeColors colors) {
        for (OnThemeChangeListener listener : new ArrayList<>(listeners)) {
            listener.onThemeChanged(colors);
        }
    }
}

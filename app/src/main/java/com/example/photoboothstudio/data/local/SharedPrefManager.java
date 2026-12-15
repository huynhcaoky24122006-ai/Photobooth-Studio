package com.example.photoboothstudio.data.local;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * SharedPrefManager quản lý lưu trữ Session & Cache cục bộ (Level 0)
 * Lưu thông tin User ID, Role, Token đăng nhập, Ngày điểm danh gần nhất,
 * Cài đặt ứng dụng (Camera, Quality, Privacy), cũng như Cấu hình Theme & UI Personalization.
 */
public class SharedPrefManager {
    private static final String PREF_NAME = "photobooth_studio_pref";

    // User Session Keys
    private static final String KEY_USER_ID = "key_user_id";
    private static final String KEY_USER_EMAIL = "key_user_email";
    private static final String KEY_USER_NAME = "key_user_name";
    private static final String KEY_USER_ROLE = "key_user_role"; // "GUEST", "MEMBER", "ADMIN"
    private static final String KEY_IS_LOGGED_IN = "key_is_logged_in";
    private static final String KEY_LAST_CHECKIN_DATE = "key_last_checkin_date";

    // Theme & Personalization Keys
    public static final String KEY_APP_THEME = "key_app_theme";             // "SYSTEM", "LIGHT", "DARK"
    public static final String KEY_COLOR_PALETTE = "key_color_palette";       // "ORIGINAL", "OCEAN", "LAVENDER", "MATCHA", "SAKURA", "MIDNIGHT"
    public static final String KEY_CUSTOM_PRIMARY = "key_custom_primary";     // Color int
    public static final String KEY_CUSTOM_ACCENT = "key_custom_accent";       // Color int
    public static final String KEY_CUSTOM_COLORS_ENABLED = "key_custom_colors_enabled"; // boolean

    // Camera & Export Settings Keys
    private static final String KEY_DEFAULT_CAMERA = "key_default_camera";         // "back" / "front"
    private static final String KEY_HAPTIC_FEEDBACK = "key_haptic_feedback";       // boolean
    private static final String KEY_MIRROR_SELFIE = "key_mirror_selfie";           // boolean
    private static final String KEY_OUTPUT_QUALITY = "key_output_quality";         // int (70 - 100)
    private static final String KEY_DEFAULT_PRIVACY = "key_default_privacy";       // "private" / "public"

    private static SharedPrefManager instance;
    private final SharedPreferences sharedPreferences;

    private SharedPrefManager(Context context) {
        sharedPreferences = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static synchronized SharedPrefManager getInstance(Context context) {
        if (instance == null) {
            instance = new SharedPrefManager(context.getApplicationContext());
        }
        return instance;
    }

    // --- Luồng Quản lý Session Đăng Nhập ---

    public void saveUserSession(String userId, String email, String name, String role) {
        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.putString(KEY_USER_ID, userId);
        editor.putString(KEY_USER_EMAIL, email);
        editor.putString(KEY_USER_NAME, name);
        editor.putString(KEY_USER_ROLE, role);
        editor.putBoolean(KEY_IS_LOGGED_IN, true);
        editor.apply();
    }

    public boolean isLoggedIn() {
        return sharedPreferences.getBoolean(KEY_IS_LOGGED_IN, false);
    }

    public String getUserId() {
        return sharedPreferences.getString(KEY_USER_ID, null);
    }

    public String getUserEmail() {
        return sharedPreferences.getString(KEY_USER_EMAIL, "");
    }

    public String getUserName() {
        return sharedPreferences.getString(KEY_USER_NAME, "Khách");
    }

    public String getUserRole() {
        return sharedPreferences.getString(KEY_USER_ROLE, "GUEST");
    }

    public void setUserRole(String role) {
        sharedPreferences.edit().putString(KEY_USER_ROLE, role).apply();
    }

    public void clearSession() {
        // Bảo tồn toàn bộ Cấu hình Theme & App Settings khi logout
        String currentTheme = getAppTheme();
        String currentPalette = getColorPalette();
        int customPrimary = getCustomPrimary();
        int customAccent = getCustomAccent();
        boolean customEnabled = isCustomColorsEnabled();

        String defaultCam = getDefaultCamera();
        boolean haptic = isHapticFeedbackEnabled();
        boolean mirror = isMirrorSelfieEnabled();
        int quality = getOutputQuality();
        String privacy = getDefaultPrivacy();

        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.clear();

        // Khôi phục Theme settings
        editor.putString(KEY_APP_THEME, currentTheme);
        editor.putString(KEY_COLOR_PALETTE, currentPalette);
        editor.putInt(KEY_CUSTOM_PRIMARY, customPrimary);
        editor.putInt(KEY_CUSTOM_ACCENT, customAccent);
        editor.putBoolean(KEY_CUSTOM_COLORS_ENABLED, customEnabled);

        // Khôi phục App & Camera Settings
        editor.putString(KEY_DEFAULT_CAMERA, defaultCam);
        editor.putBoolean(KEY_HAPTIC_FEEDBACK, haptic);
        editor.putBoolean(KEY_MIRROR_SELFIE, mirror);
        editor.putInt(KEY_OUTPUT_QUALITY, quality);
        editor.putString(KEY_DEFAULT_PRIVACY, privacy);

        editor.apply();
    }

    // --- Quản lý Điểm danh Hàng ngày (Daily Check-in) ---

    public void setLastCheckinDate(String dateStr) {
        sharedPreferences.edit().putString(KEY_LAST_CHECKIN_DATE, dateStr).apply();
    }

    public String getLastCheckinDate() {
        return sharedPreferences.getString(KEY_LAST_CHECKIN_DATE, "");
    }

    // --- Quản lý Theme & UI Personalization ---

    public String getAppTheme() {
        return sharedPreferences.getString(KEY_APP_THEME, "SYSTEM");
    }

    public void setAppTheme(String themeMode) {
        sharedPreferences.edit().putString(KEY_APP_THEME, themeMode).apply();
    }

    public String getColorPalette() {
        return sharedPreferences.getString(KEY_COLOR_PALETTE, "ORIGINAL");
    }

    public void setColorPalette(String paletteName) {
        sharedPreferences.edit().putString(KEY_COLOR_PALETTE, paletteName).apply();
    }

    public int getCustomPrimary() {
        return sharedPreferences.getInt(KEY_CUSTOM_PRIMARY, 0);
    }

    public void setCustomPrimary(int colorInt) {
        sharedPreferences.edit().putInt(KEY_CUSTOM_PRIMARY, colorInt).apply();
    }

    public int getCustomAccent() {
        return sharedPreferences.getInt(KEY_CUSTOM_ACCENT, 0);
    }

    public void setCustomAccent(int colorInt) {
        sharedPreferences.edit().putInt(KEY_CUSTOM_ACCENT, colorInt).apply();
    }

    public boolean isCustomColorsEnabled() {
        return sharedPreferences.getBoolean(KEY_CUSTOM_COLORS_ENABLED, false);
    }

    public void setCustomColorsEnabled(boolean enabled) {
        sharedPreferences.edit().putBoolean(KEY_CUSTOM_COLORS_ENABLED, enabled).apply();
    }

    public void resetThemeSettings() {
        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.remove(KEY_APP_THEME);
        editor.remove(KEY_COLOR_PALETTE);
        editor.remove(KEY_CUSTOM_PRIMARY);
        editor.remove(KEY_CUSTOM_ACCENT);
        editor.remove(KEY_CUSTOM_COLORS_ENABLED);
        editor.apply();
    }

    // --- Camera & Export Settings ---

    public String getDefaultCamera() {
        return sharedPreferences.getString(KEY_DEFAULT_CAMERA, "back");
    }

    public void setDefaultCamera(String camera) {
        sharedPreferences.edit().putString(KEY_DEFAULT_CAMERA, camera).apply();
    }

    public boolean isHapticFeedbackEnabled() {
        return sharedPreferences.getBoolean(KEY_HAPTIC_FEEDBACK, true);
    }

    public void setHapticFeedbackEnabled(boolean enabled) {
        sharedPreferences.edit().putBoolean(KEY_HAPTIC_FEEDBACK, enabled).apply();
    }

    public boolean isMirrorSelfieEnabled() {
        return sharedPreferences.getBoolean(KEY_MIRROR_SELFIE, true);
    }

    public void setMirrorSelfieEnabled(boolean enabled) {
        sharedPreferences.edit().putBoolean(KEY_MIRROR_SELFIE, enabled).apply();
    }

    public int getOutputQuality() {
        return sharedPreferences.getInt(KEY_OUTPUT_QUALITY, 95);
    }

    public void setOutputQuality(int quality) {
        sharedPreferences.edit().putInt(KEY_OUTPUT_QUALITY, quality).apply();
    }

    public String getDefaultPrivacy() {
        return sharedPreferences.getString(KEY_DEFAULT_PRIVACY, "private");
    }

    public void setDefaultPrivacy(String privacy) {
        sharedPreferences.edit().putString(KEY_DEFAULT_PRIVACY, privacy).apply();
    }
}

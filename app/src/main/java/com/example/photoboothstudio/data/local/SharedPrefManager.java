package com.example.photoboothstudio.data.local;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * SharedPrefManager quản lý lưu trữ Session & Cache cục bộ (Level 0)
 * Lưu thông tin User ID, Role, Token đăng nhập, Ngày điểm danh gần nhất...
 */
public class SharedPrefManager {
    private static final String PREF_NAME = "photobooth_studio_pref";

    // Keys
    private static final String KEY_USER_ID = "key_user_id";
    private static final String KEY_USER_EMAIL = "key_user_email";
    private static final String KEY_USER_NAME = "key_user_name";
    private static final String KEY_USER_ROLE = "key_user_role"; // "GUEST", "MEMBER", "ADMIN"
    private static final String KEY_IS_LOGGED_IN = "key_is_logged_in";
    private static final String KEY_LAST_CHECKIN_DATE = "key_last_checkin_date";

    private static SharedPrefManager instance;
    private final SharedPreferences sharedPreferences;

    private SharedPrefManager(Context context) {
        sharedPreferences = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    // Singleton Pattern để đảm bảo chỉ tạo 1 instance duy nhất
    public static synchronized SharedPrefManager getInstance(Context context) {
        if (instance == null) {
            instance = new SharedPrefManager(context);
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
        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.remove(KEY_USER_ID);
        editor.remove(KEY_USER_EMAIL);
        editor.remove(KEY_USER_NAME);
        editor.remove(KEY_USER_ROLE);
        editor.remove(KEY_IS_LOGGED_IN);
        editor.apply();
    }

    // --- Quản lý Cài Đặt (Settings) ---

    private static final String KEY_DEFAULT_CAMERA = "key_default_camera"; // "front" or "back"
    private static final String KEY_MIRROR_SELFIE = "key_mirror_selfie"; // boolean
    private static final String KEY_HAPTIC_FEEDBACK = "key_haptic_feedback"; // boolean
    private static final String KEY_DEFAULT_PRIVACY = "key_default_privacy"; // "PRIVATE" or "PUBLIC"
    private static final String KEY_OUTPUT_QUALITY = "key_output_quality"; // int (e.g. 95)
    private static final String KEY_APP_THEME = "key_app_theme"; // "SYSTEM", "LIGHT", "DARK"

    public String getDefaultCamera() {
        return sharedPreferences.getString(KEY_DEFAULT_CAMERA, "back");
    }

    public void setDefaultCamera(String camera) {
        sharedPreferences.edit().putString(KEY_DEFAULT_CAMERA, camera).apply();
    }

    public boolean isMirrorSelfieEnabled() {
        return sharedPreferences.getBoolean(KEY_MIRROR_SELFIE, true);
    }

    public void setMirrorSelfieEnabled(boolean enabled) {
        sharedPreferences.edit().putBoolean(KEY_MIRROR_SELFIE, enabled).apply();
    }

    public boolean isHapticFeedbackEnabled() {
        return sharedPreferences.getBoolean(KEY_HAPTIC_FEEDBACK, true);
    }

    public void setHapticFeedbackEnabled(boolean enabled) {
        sharedPreferences.edit().putBoolean(KEY_HAPTIC_FEEDBACK, enabled).apply();
    }

    public String getDefaultPrivacy() {
        return sharedPreferences.getString(KEY_DEFAULT_PRIVACY, "PRIVATE");
    }

    public void setDefaultPrivacy(String privacy) {
        sharedPreferences.edit().putString(KEY_DEFAULT_PRIVACY, privacy).apply();
    }

    public int getOutputQuality() {
        return sharedPreferences.getInt(KEY_OUTPUT_QUALITY, 95);
    }

    public void setOutputQuality(int quality) {
        sharedPreferences.edit().putInt(KEY_OUTPUT_QUALITY, quality).apply();
    }

    public String getAppTheme() {
        return sharedPreferences.getString(KEY_APP_THEME, "SYSTEM");
    }

    public void setAppTheme(String theme) {
        sharedPreferences.edit().putString(KEY_APP_THEME, theme).apply();
    }

    // --- Quản lý Điểm danh Hàng ngày (Daily Check-in) ---

    public void setLastCheckinDate(String dateStr) {
        sharedPreferences.edit().putString(KEY_LAST_CHECKIN_DATE, dateStr).apply();
    }

    public String getLastCheckinDate() {
        return sharedPreferences.getString(KEY_LAST_CHECKIN_DATE, "");
    }
}
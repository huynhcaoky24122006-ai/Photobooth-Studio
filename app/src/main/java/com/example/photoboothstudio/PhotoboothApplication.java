package com.example.photoboothstudio;

import android.app.Application;

import com.example.photoboothstudio.theme.ThemeManager;

/**
 * PhotoboothApplication khởi tạo hệ thống Theme & Configs toàn ứng dụng
 * ngay khi ứng dụng bắt đầu để tránh flickering giao diện.
 */
public class PhotoboothApplication extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        // Khởi tạo Theme System
        ThemeManager.init(this);
    }
}

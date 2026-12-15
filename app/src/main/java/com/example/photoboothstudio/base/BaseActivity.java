package com.example.photoboothstudio.base;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.photoboothstudio.theme.ThemeColors;
import com.example.photoboothstudio.theme.ThemeManager;

/**
 * BaseActivity là lớp cơ sở cho tất cả Activity trong Photobooth Studio.
 * Đảm bảo mọi Activity áp dụng đúng Theme, Palette và Custom Colors
 * đồng nhất trước khi render giao diện.
 */
public abstract class BaseActivity extends AppCompatActivity implements ThemeManager.OnThemeChangeListener {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        ThemeManager.applyTheme(this);
        super.onCreate(savedInstanceState);
        ThemeManager.addThemeChangeListener(this);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ThemeManager.removeThemeChangeListener(this);
    }

    @Override
    public void onThemeChanged(@NonNull ThemeColors colors) {
        // Tự động làm mới Activity khi có sự thay đổi Theme lớn từ Settings
        if (!isFinishing() && !isDestroyed()) {
            recreate();
        }
    }
}

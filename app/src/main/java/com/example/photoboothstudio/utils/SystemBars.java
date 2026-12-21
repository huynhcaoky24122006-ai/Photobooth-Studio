package com.example.photoboothstudio.utils;

import android.graphics.Color;

import androidx.activity.ComponentActivity;
import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;

/**
 * Edge-to-edge with system-bar icon colours that match the design system rather than the phone's
 * dark-mode setting: app screens are light paper (dark icons), the camera is dark (light icons).
 */
public final class SystemBars {

    private SystemBars() {
    }

    /** Light screens: transparent bars, dark status / navigation icons. */
    public static void enableLight(ComponentActivity activity) {
        EdgeToEdge.enable(activity,
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT));
    }

    /** Dark screens (camera): transparent bars, light icons. */
    public static void enableDark(ComponentActivity activity) {
        EdgeToEdge.enable(activity,
                SystemBarStyle.dark(Color.TRANSPARENT),
                SystemBarStyle.dark(Color.TRANSPARENT));
    }
}

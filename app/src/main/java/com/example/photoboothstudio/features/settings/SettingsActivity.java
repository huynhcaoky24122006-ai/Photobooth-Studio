package com.example.photoboothstudio.features.settings;

import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.base.BaseActivity;
import com.example.photoboothstudio.data.local.SharedPrefManager;
import com.example.photoboothstudio.dialogs.ColorPickerDialog;
import com.example.photoboothstudio.theme.ThemeColors;
import com.example.photoboothstudio.theme.ThemeManager;
import com.example.photoboothstudio.theme.ThemePalette;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.switchmaterial.SwitchMaterial;

/**
 * SettingsActivity cho phép người dùng tùy chỉnh hệ thống giao diện:
 * 1. Chế độ Light / Dark / Follow System.
 * 2. Chọn một trong 6 bảng màu (Original, Ocean, Lavender, Matcha, Sakura, Midnight).
 * 3. Tùy chỉnh màu Primary và Accent riêng.
 * 4. Xem trước giao diện thực tế (Live Preview).
 * 5. Lưu lựa chọn bền vững.
 */
public class SettingsActivity extends BaseActivity {

    private RadioGroup rgThemeMode;
    private RadioButton rbSystem, rbLight, rbDark;
    private GridLayout gridPalettes;

    private SwitchMaterial swCustomColors;
    private LinearLayout layoutCustomControls;
    private View vCustomPrimaryPreview, vCustomAccentPreview;
    private MaterialButton btnPickPrimary, btnPickAccent, btnResetCustomColors;

    private MaterialCardView cardLivePreview;
    private LinearLayout layoutPreviewContainer, prevToolbar, prevBottomNav;
    private TextView prevToolbarTitle, prevVipBadge, prevBodyText;
    private TextView prevNavTab1, prevNavTab2, prevNavTab3;
    private MaterialButton prevBtnPrimary, prevBtnAccent;

    private MaterialButton btnResetDefaults, btnApplyTheme;

    // Working state cho Live Preview trước khi bấm Áp dụng
    private String tempMode;
    private String tempPalette;
    private int tempCustomPrimary;
    private int tempCustomAccent;
    private boolean tempCustomEnabled;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        initViews();
        loadCurrentSettings();
        setupPaletteCards();
        setupListeners();
        updateLivePreview();
    }

    private void initViews() {
        ImageButton btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        rgThemeMode = findViewById(R.id.rgThemeMode);
        rbSystem = findViewById(R.id.rbSystem);
        rbLight = findViewById(R.id.rbLight);
        rbDark = findViewById(R.id.rbDark);
        gridPalettes = findViewById(R.id.gridPalettes);

        swCustomColors = findViewById(R.id.swCustomColors);
        layoutCustomControls = findViewById(R.id.layoutCustomControls);
        vCustomPrimaryPreview = findViewById(R.id.vCustomPrimaryPreview);
        vCustomAccentPreview = findViewById(R.id.vCustomAccentPreview);
        btnPickPrimary = findViewById(R.id.btnPickPrimary);
        btnPickAccent = findViewById(R.id.btnPickAccent);
        btnResetCustomColors = findViewById(R.id.btnResetCustomColors);

        cardLivePreview = findViewById(R.id.cardLivePreview);
        layoutPreviewContainer = findViewById(R.id.layoutPreviewContainer);
        prevToolbar = findViewById(R.id.prevToolbar);
        prevBottomNav = findViewById(R.id.prevBottomNav);
        prevToolbarTitle = findViewById(R.id.prevToolbarTitle);
        prevVipBadge = findViewById(R.id.prevVipBadge);
        prevBodyText = findViewById(R.id.prevBodyText);
        prevNavTab1 = findViewById(R.id.prevNavTab1);
        prevNavTab2 = findViewById(R.id.prevNavTab2);
        prevNavTab3 = findViewById(R.id.prevNavTab3);
        prevBtnPrimary = findViewById(R.id.prevBtnPrimary);
        prevBtnAccent = findViewById(R.id.prevBtnAccent);

        btnResetDefaults = findViewById(R.id.btnResetDefaults);
        btnApplyTheme = findViewById(R.id.btnApplyTheme);
    }

    private void loadCurrentSettings() {
        SharedPrefManager prefs = SharedPrefManager.getInstance(this);
        tempMode = prefs.getAppTheme();
        tempPalette = prefs.getColorPalette();
        tempCustomPrimary = prefs.getCustomPrimary();
        tempCustomAccent = prefs.getCustomAccent();
        tempCustomEnabled = prefs.isCustomColorsEnabled();

        if (tempCustomPrimary == 0) {
            tempCustomPrimary = ThemePalette.fromName(tempPalette).getPrimaryColor();
        }
        if (tempCustomAccent == 0) {
            tempCustomAccent = ThemePalette.fromName(tempPalette).getAccentColor();
        }

        if ("LIGHT".equalsIgnoreCase(tempMode)) {
            rbLight.setChecked(true);
        } else if ("DARK".equalsIgnoreCase(tempMode)) {
            rbDark.setChecked(true);
        } else {
            rbSystem.setChecked(true);
        }

        swCustomColors.setChecked(tempCustomEnabled);
        layoutCustomControls.setVisibility(tempCustomEnabled ? View.VISIBLE : View.GONE);
        vCustomPrimaryPreview.setBackgroundColor(tempCustomPrimary);
        vCustomAccentPreview.setBackgroundColor(tempCustomAccent);
    }

    private void setupPaletteCards() {
        if (gridPalettes == null) return;
        gridPalettes.removeAllViews();

        int margin = (int) (6 * getResources().getDisplayMetrics().density);
        ThemePalette[] palettes = ThemePalette.values();

        for (ThemePalette palette : palettes) {
            MaterialCardView card = new MaterialCardView(this);
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = 0;
            params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            params.setMargins(margin, margin, margin, margin);
            card.setLayoutParams(params);

            card.setRadius(32f);
            card.setCardElevation(4f);
            card.setStrokeWidth(tempPalette.equalsIgnoreCase(palette.name()) ? 6 : 2);
            card.setStrokeColor(tempPalette.equalsIgnoreCase(palette.name())
                    ? palette.getPrimaryColor()
                    : Color.parseColor("#CCCCCC"));

            LinearLayout layout = new LinearLayout(this);
            layout.setOrientation(LinearLayout.VERTICAL);
            layout.setPadding(24, 20, 24, 20);
            layout.setGravity(Gravity.CENTER_HORIZONTAL);
            layout.setBackgroundColor(palette.getLightSurfaceColor());

            // Swatch Preview circles row
            LinearLayout swatchesRow = new LinearLayout(this);
            swatchesRow.setOrientation(LinearLayout.HORIZONTAL);
            swatchesRow.setGravity(Gravity.CENTER);

            View pCircle = createSwatchCircle(palette.getPrimaryColor());
            View aCircle = createSwatchCircle(palette.getAccentColor());
            View bCircle = createSwatchCircle(palette.getLightBgColor());

            swatchesRow.addView(pCircle);
            swatchesRow.addView(aCircle);
            swatchesRow.addView(bCircle);

            TextView tvName = new TextView(this);
            tvName.setText(palette.getDisplayName());
            tvName.setTextSize(14);
            tvName.setTypeface(null, android.graphics.Typeface.BOLD);
            tvName.setTextColor(palette.getPrimaryColor());
            tvName.setGravity(Gravity.CENTER);
            tvName.setPadding(0, 12, 0, 0);

            layout.addView(swatchesRow);
            layout.addView(tvName);
            card.addView(layout);

            card.setOnClickListener(v -> {
                tempPalette = palette.name();
                if (!tempCustomEnabled) {
                    tempCustomPrimary = palette.getPrimaryColor();
                    tempCustomAccent = palette.getAccentColor();
                    vCustomPrimaryPreview.setBackgroundColor(tempCustomPrimary);
                    vCustomAccentPreview.setBackgroundColor(tempCustomAccent);
                }
                setupPaletteCards();
                updateLivePreview();
            });

            gridPalettes.addView(card);
        }
    }

    private View createSwatchCircle(int colorInt) {
        int size = (int) (22 * getResources().getDisplayMetrics().density);
        int margin = (int) (3 * getResources().getDisplayMetrics().density);

        View v = new View(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
        params.setMargins(margin, 0, margin, 0);
        v.setLayoutParams(params);

        android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
        shape.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        shape.setColor(colorInt);
        shape.setStroke(2, Color.parseColor("#D0D0D0"));
        v.setBackground(shape);

        return v;
    }

    private void setupListeners() {
        rgThemeMode.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.rbLight) {
                tempMode = "LIGHT";
            } else if (checkedId == R.id.rbDark) {
                tempMode = "DARK";
            } else {
                tempMode = "SYSTEM";
            }
            updateLivePreview();
        });

        swCustomColors.setOnCheckedChangeListener((buttonView, isChecked) -> {
            tempCustomEnabled = isChecked;
            layoutCustomControls.setVisibility(isChecked ? View.VISIBLE : View.GONE);
            updateLivePreview();
        });

        btnPickPrimary.setOnClickListener(v -> {
            ColorPickerDialog dialog = new ColorPickerDialog(this, "Chọn màu Primary", tempCustomPrimary, colorInt -> {
                tempCustomPrimary = colorInt;
                vCustomPrimaryPreview.setBackgroundColor(tempCustomPrimary);
                updateLivePreview();
            });
            dialog.show();
        });

        btnPickAccent.setOnClickListener(v -> {
            ColorPickerDialog dialog = new ColorPickerDialog(this, "Chọn màu Accent", tempCustomAccent, colorInt -> {
                tempCustomAccent = colorInt;
                vCustomAccentPreview.setBackgroundColor(tempCustomAccent);
                updateLivePreview();
            });
            dialog.show();
        });

        btnResetCustomColors.setOnClickListener(v -> {
            ThemePalette p = ThemePalette.fromName(tempPalette);
            tempCustomPrimary = p.getPrimaryColor();
            tempCustomAccent = p.getAccentColor();
            vCustomPrimaryPreview.setBackgroundColor(tempCustomPrimary);
            vCustomAccentPreview.setBackgroundColor(tempCustomAccent);
            updateLivePreview();
            Toast.makeText(this, "Đã đặt lại màu tùy chỉnh theo Palette " + p.getDisplayName(), Toast.LENGTH_SHORT).show();
        });

        btnApplyTheme.setOnClickListener(v -> {
            ThemeManager.saveAndApplyTheme(
                    this,
                    tempMode,
                    tempPalette,
                    tempCustomPrimary,
                    tempCustomAccent,
                    tempCustomEnabled
            );
            Toast.makeText(this, "Đã áp dụng giao diện thành công!", Toast.LENGTH_SHORT).show();
            recreate();
        });

        btnResetDefaults.setOnClickListener(v -> {
            ThemeManager.resetToDefaults(this);
            loadCurrentSettings();
            setupPaletteCards();
            updateLivePreview();
            Toast.makeText(this, "Đã khôi phục giao diện mặc định!", Toast.LENGTH_SHORT).show();
        });
    }

    private void updateLivePreview() {
        boolean isDark = ThemeManager.isSystemDark(this, tempMode);
        ThemePalette palette = ThemePalette.fromName(tempPalette);

        int primary = tempCustomEnabled ? tempCustomPrimary : palette.getPrimaryColor();
        int accent = tempCustomEnabled ? tempCustomAccent : palette.getAccentColor();

        ThemeColors sampleColors = new ThemeColors(
                isDark,
                primary,
                accent,
                palette.getLightBgColor(),
                palette.getLightSurfaceColor(),
                palette.getDarkBgColor(),
                palette.getDarkSurfaceColor()
        );

        // Apply Live Preview component colors
        cardLivePreview.setCardBackgroundColor(sampleColors.surface);
        cardLivePreview.setStrokeColor(sampleColors.outline);
        layoutPreviewContainer.setBackgroundColor(sampleColors.background);

        prevToolbar.setBackgroundColor(sampleColors.primary);
        prevToolbarTitle.setTextColor(sampleColors.onPrimary);

        prevBodyText.setTextColor(sampleColors.onBackground);

        prevBtnPrimary.setBackgroundColor(sampleColors.primary);
        prevBtnPrimary.setTextColor(sampleColors.onPrimary);

        prevBtnAccent.setBackgroundColor(sampleColors.accent);
        prevBtnAccent.setTextColor(sampleColors.onAccent);

        prevBottomNav.setBackgroundColor(sampleColors.surface);
        prevNavTab1.setTextColor(sampleColors.primary);
        prevNavTab2.setTextColor(sampleColors.onSurfaceVariant);
        prevNavTab3.setTextColor(sampleColors.onSurfaceVariant);
    }
}

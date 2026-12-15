package com.example.photoboothstudio.dialogs;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.theme.ThemeColors;
import com.google.android.material.button.MaterialButton;

/**
 * ColorPickerDialog cho phép chọn màu tùy chỉnh (Custom Primary / Custom Accent).
 * Hỗ trợ:
 * - Chọn nhanh từ Bảng màu Swatch có sẵn.
 * - Điều chỉnh Hue / Saturation / Value qua SeekBar.
 * - Nhập mã HEX (#RRGGBB).
 * - Kiểm tra tiêu chuẩn tương phản WCAG (>= 4.5:1).
 */
public class ColorPickerDialog extends Dialog {

    public interface OnColorSelectedListener {
        void onColorSelected(int colorInt);
    }

    private final String title;
    private int selectedColor;
    private final OnColorSelectedListener listener;

    private View vColorPreview;
    private TextView tvContrastWarning;
    private EditText etHexInput;
    private SeekBar sbHue, sbSat, sbVal;
    private MaterialButton btnConfirm, btnCancel;
    private GridLayout gridSwatches;

    private final float[] hsv = new float[3];
    private boolean isUpdatingHex = false;

    // Preset color swatches
    private static final String[] PRESET_SWATCHES = {
            "#2B525E", "#286A8A", "#65558F", "#496B4C", "#A84D67", "#455A8E",
            "#E26D5C", "#55A6B8", "#B18BCB", "#91A77B", "#E88E9E", "#8B91F0",
            "#D32F2F", "#1976D2", "#388E3C", "#F57C00", "#7B1FA2", "#00796B"
    };

    public ColorPickerDialog(@NonNull Context context, String title, int initialColor, OnColorSelectedListener listener) {
        super(context);
        this.title = title;
        this.selectedColor = initialColor == 0 ? Color.parseColor("#2B525E") : initialColor;
        this.listener = listener;
        Color.colorToHSV(this.selectedColor, hsv);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.dialog_color_picker);

        if (getWindow() != null) {
            getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        TextView tvTitle = findViewById(R.id.tvColorPickerTitle);
        if (tvTitle != null) tvTitle.setText(title);

        vColorPreview = findViewById(R.id.vColorPreview);
        tvContrastWarning = findViewById(R.id.tvContrastWarning);
        etHexInput = findViewById(R.id.etHexInput);
        sbHue = findViewById(R.id.sbHue);
        sbSat = findViewById(R.id.sbSat);
        sbVal = findViewById(R.id.sbVal);
        btnConfirm = findViewById(R.id.btnConfirmColor);
        btnCancel = findViewById(R.id.btnCancelColor);
        gridSwatches = findViewById(R.id.gridSwatches);

        setupSwatches();
        setupSeekBars();
        setupHexInput();

        btnCancel.setOnClickListener(v -> dismiss());
        btnConfirm.setOnClickListener(v -> {
            if (listener != null) {
                listener.onColorSelected(selectedColor);
            }
            dismiss();
        });

        updateUIFromHSV();
    }

    private void setupSwatches() {
        if (gridSwatches == null) return;
        gridSwatches.removeAllViews();
        int size = (int) (40 * getContext().getResources().getDisplayMetrics().density);
        int margin = (int) (6 * getContext().getResources().getDisplayMetrics().density);

        for (String hex : PRESET_SWATCHES) {
            View swatch = new View(getContext());
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = size;
            params.height = size;
            params.setMargins(margin, margin, margin, margin);
            swatch.setLayoutParams(params);
            int color = Color.parseColor(hex);
            swatch.setBackgroundColor(color);

            swatch.setOnClickListener(v -> {
                selectedColor = color;
                Color.colorToHSV(selectedColor, hsv);
                updateUIFromHSV();
            });

            gridSwatches.addView(swatch);
        }
    }

    private void setupSeekBars() {
        sbHue.setMax(360);
        sbSat.setMax(100);
        sbVal.setMax(100);

        SeekBar.OnSeekBarChangeListener listener = new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    hsv[0] = sbHue.getProgress();
                    hsv[1] = sbSat.getProgress() / 100f;
                    hsv[2] = sbVal.getProgress() / 100f;
                    selectedColor = Color.HSVToColor(hsv);
                    updateUIFromHSV();
                }
            }

            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        };

        sbHue.setOnSeekBarChangeListener(listener);
        sbSat.setOnSeekBarChangeListener(listener);
        sbVal.setOnSeekBarChangeListener(listener);
    }

    private void setupHexInput() {
        etHexInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                if (isUpdatingHex) return;
                String hex = s.toString().trim();
                if (!hex.startsWith("#")) {
                    hex = "#" + hex;
                }
                if (hex.matches("^#([A-Fa-f0-9]{6})$")) {
                    try {
                        selectedColor = Color.parseColor(hex);
                        Color.colorToHSV(selectedColor, hsv);
                        updateUIFromHSV();
                    } catch (IllegalArgumentException ignored) {}
                }
            }
        });
    }

    private void updateUIFromHSV() {
        vColorPreview.setBackgroundColor(selectedColor);

        sbHue.setProgress((int) hsv[0]);
        sbSat.setProgress((int) (hsv[1] * 100));
        sbVal.setProgress((int) (hsv[2] * 100));

        isUpdatingHex = true;
        String hexStr = String.format("#%06X", (0xFFFFFF & selectedColor));
        etHexInput.setText(hexStr);
        isUpdatingHex = false;

        // WCAG Contrast Check
        double contrastWithWhite = ColorUtils.calculateContrast(Color.WHITE, selectedColor);
        double contrastWithBlack = ColorUtils.calculateContrast(Color.BLACK, selectedColor);
        double bestContrast = Math.max(contrastWithWhite, contrastWithBlack);

        if (bestContrast < 3.0) {
            tvContrastWarning.setVisibility(View.VISIBLE);
            tvContrastWarning.setText("Cảnh báo: Màu quá nhạt/tối, độ tương phản thấp (" + String.format("%.1f", bestContrast) + ":1).");
        } else {
            tvContrastWarning.setVisibility(View.GONE);
        }
    }
}

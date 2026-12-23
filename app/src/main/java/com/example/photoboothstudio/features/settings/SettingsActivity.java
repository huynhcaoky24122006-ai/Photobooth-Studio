package com.example.photoboothstudio.features.settings;

import com.example.photoboothstudio.utils.SystemBars;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.data.local.SharedPrefManager;
import com.google.android.material.materialswitch.MaterialSwitch;

/**
 * SettingsActivity quản lý lưu/đọc các tùy chọn ứng dụng một cách bền vững qua SharedPreferences.
 */
public class SettingsActivity extends AppCompatActivity {

    private ImageButton btnBack;
    private Spinner spinnerDefaultCamera;
    private MaterialSwitch switchMirrorSelfie;
    private MaterialSwitch switchHapticFeedback;
    private Spinner spinnerDefaultPrivacy;
    private Spinner spinnerOutputQuality;

    private SharedPrefManager prefs;
    private boolean isInitializing = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SystemBars.enableLight(this);
        setContentView(R.layout.activity_settings);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        prefs = SharedPrefManager.getInstance(this);

        initViews();
        setupSpinners();
        loadSettings();
        setupListeners();

        isInitializing = false;
    }

    private void initViews() {
        btnBack = findViewById(R.id.btnBack);
        spinnerDefaultCamera = findViewById(R.id.spinnerDefaultCamera);
        switchMirrorSelfie = findViewById(R.id.switchMirrorSelfie);
        switchHapticFeedback = findViewById(R.id.switchHapticFeedback);
        spinnerDefaultPrivacy = findViewById(R.id.spinnerDefaultPrivacy);
        spinnerOutputQuality = findViewById(R.id.spinnerOutputQuality);
    }

    private void setupSpinners() {
        // Spinner Camera
        ArrayAdapter<String> cameraAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item,
                new String[]{"Camera sau", "Camera trước"});
        cameraAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerDefaultCamera.setAdapter(cameraAdapter);

        // Spinner Privacy
        ArrayAdapter<String> privacyAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item,
                new String[]{"Riêng tư (Private)", "Công khai (Public)"});
        privacyAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerDefaultPrivacy.setAdapter(privacyAdapter);

        // Spinner Quality
        ArrayAdapter<String> qualityAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item,
                new String[]{"Cao (95%)", "Vừa (85%)", "Chuẩn (75%)"});
        qualityAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerOutputQuality.setAdapter(qualityAdapter);
    }

    private void loadSettings() {
        // Load Camera Setting
        String defaultCam = prefs.getDefaultCamera();
        spinnerDefaultCamera.setSelection("front".equalsIgnoreCase(defaultCam) ? 1 : 0);

        // Load Mirror Selfie Setting
        switchMirrorSelfie.setChecked(prefs.isMirrorSelfieEnabled());

        // Load Haptic Feedback Setting
        switchHapticFeedback.setChecked(prefs.isHapticFeedbackEnabled());

        // Load Privacy Setting
        String privacy = prefs.getDefaultPrivacy();
        spinnerDefaultPrivacy.setSelection("PUBLIC".equalsIgnoreCase(privacy) ? 1 : 0);

        // Load Quality Setting
        int quality = prefs.getOutputQuality();
        if (quality >= 95) {
            spinnerOutputQuality.setSelection(0);
        } else if (quality >= 85) {
            spinnerOutputQuality.setSelection(1);
        } else {
            spinnerOutputQuality.setSelection(2);
        }
    }

    private void setupListeners() {
        btnBack.setOnClickListener(v -> finish());

        spinnerDefaultCamera.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (isInitializing) return;
                prefs.setDefaultCamera(position == 1 ? "front" : "back");
                showSavedToast();
            }

            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        switchMirrorSelfie.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isInitializing) return;
            prefs.setMirrorSelfieEnabled(isChecked);
            showSavedToast();
        });

        switchHapticFeedback.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isInitializing) return;
            prefs.setHapticFeedbackEnabled(isChecked);
            showSavedToast();
        });

        spinnerDefaultPrivacy.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (isInitializing) return;
                prefs.setDefaultPrivacy(position == 1 ? "PUBLIC" : "PRIVATE");
                showSavedToast();
            }

            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        spinnerOutputQuality.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (isInitializing) return;
                int quality = position == 0 ? 95 : (position == 1 ? 85 : 75);
                prefs.setOutputQuality(quality);
                showSavedToast();
            }

            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void showSavedToast() {
        Toast.makeText(this, "Đã lưu cài đặt", Toast.LENGTH_SHORT).show();
    }
}

package com.example.photoboothstudio.features.camera;

import android.Manifest;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.data.local.SharedPrefManager;
import com.example.photoboothstudio.dialogs.CustomAlertDialog;
import com.example.photoboothstudio.features.auth.WelcomeActivity;
import com.example.photoboothstudio.features.editor.EditorActivity;
import com.example.photoboothstudio.models.LayoutConfig;
import com.example.photoboothstudio.utils.CameraUtils;
import com.example.photoboothstudio.utils.PermissionHelper;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.common.util.concurrent.ListenableFuture;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * CameraActivity - màn hình chụp ảnh dùng chung cho Guest và Member.
 * Cho phép chọn bố cục, chọn thời gian đếm ngược (3s hoặc 5s), chuyển camera trước/sau,
 * và chụp đủ số ảnh theo bố cục.
 */
public class CameraActivity extends AppCompatActivity {

    private static final int COUNTDOWN_SHORT_SECONDS = 3;
    private static final int COUNTDOWN_LONG_SECONDS = 5;
    private static final long COUNTDOWN_INTERVAL = 1000L;
    private static final long NEXT_SHOT_DELAY = 600L;

    private PreviewView previewView;
    private FaceOverlayView faceOverlay;
    private TextView tvFaceHint;
    private ImageButton btnBack;
    private ImageButton btnSwitchCamera;
    private FloatingActionButton btnCapture;
    private TextView tvCountdown;
    private RecyclerView rvLayouts;
    private LinearLayout layoutPanel;
    private ChipGroup chipGroupCountdown;

    private ProcessCameraProvider cameraProvider;
    private ImageCapture imageCapture;
    private ImageAnalysis imageAnalysis;
    private FaceAnalyzer faceAnalyzer;
    private ExecutorService cameraExecutor;
    private CountdownTimer countdownTimer;

    private final List<Bitmap> capturedShots = new ArrayList<>();
    private LayoutConfig selectedLayout;
    private boolean capturing;
    private int currentLensFacing = CameraSelector.LENS_FACING_BACK;

    // Thời gian đếm ngược đang chọn (giây); áp dụng cho mọi tấm trong một lượt chụp.
    private int countdownSeconds = COUNTDOWN_SHORT_SECONDS;

    // Giữ tham chiếu để hủy được khi rời màn hình giữa hai tấm ảnh.
    private final Runnable nextShotRunnable = this::startCountdownForNextShot;

    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean granted = result.get(Manifest.permission.CAMERA);
                if (Boolean.TRUE.equals(granted) || PermissionHelper.hasCameraPermission(this)) {
                    startCamera();
                } else {
                    CustomAlertDialog.showWarning(this, "Thiếu quyền Camera",
                            "Ứng dụng cần quyền Camera để chụp ảnh. Vui lòng cấp quyền trong phần Cài đặt.");
                    finish();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_camera);

        previewView = findViewById(R.id.previewView);
        faceOverlay = findViewById(R.id.faceOverlay);
        tvFaceHint = findViewById(R.id.tvFaceHint);
        btnBack = findViewById(R.id.btnBack);
        btnSwitchCamera = findViewById(R.id.btnSwitchCamera);
        btnCapture = findViewById(R.id.btnCapture);
        tvCountdown = findViewById(R.id.tvCountdown);
        rvLayouts = findViewById(R.id.rvLayouts);
        layoutPanel = findViewById(R.id.layoutPanel);
        chipGroupCountdown = findViewById(R.id.chipGroupCountdown);

        applyWindowInsets();

        cameraExecutor = Executors.newSingleThreadExecutor();
        faceAnalyzer = new FaceAnalyzer(this::onFacesDetected);

        // Load default camera setting from SharedPreferences
        String defaultCam = SharedPrefManager.getInstance(this).getDefaultCamera();
        if ("front".equalsIgnoreCase(defaultCam)) {
            currentLensFacing = CameraSelector.LENS_FACING_FRONT;
        } else {
            currentLensFacing = CameraSelector.LENS_FACING_BACK;
        }

        setupLayoutList();
        setupCountdownChips();
        setupListeners();

        if (PermissionHelper.hasCameraPermission(this)) {
            startCamera();
        } else {
            permissionLauncher.launch(PermissionHelper.CAMERA_PERMISSIONS);
        }
    }

    private void applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());

            ViewGroup.MarginLayoutParams backParams =
                    (ViewGroup.MarginLayoutParams) btnBack.getLayoutParams();
            backParams.leftMargin = dp(12) + systemBars.left;
            backParams.topMargin = dp(12) + systemBars.top;
            btnBack.setLayoutParams(backParams);

            if (btnSwitchCamera != null) {
                ViewGroup.MarginLayoutParams switchParams =
                        (ViewGroup.MarginLayoutParams) btnSwitchCamera.getLayoutParams();
                switchParams.topMargin = dp(12) + systemBars.top;
                btnSwitchCamera.setLayoutParams(switchParams);
            }

            ViewGroup.MarginLayoutParams chipParams =
                    (ViewGroup.MarginLayoutParams) chipGroupCountdown.getLayoutParams();
            chipParams.rightMargin = dp(12) + systemBars.right;
            chipParams.topMargin = dp(12) + systemBars.top;
            chipGroupCountdown.setLayoutParams(chipParams);

            layoutPanel.setPadding(
                    layoutPanel.getPaddingLeft(),
                    layoutPanel.getPaddingTop(),
                    layoutPanel.getPaddingRight(),
                    dp(16) + systemBars.bottom);
            return insets;
        });
    }

    private void setupLayoutList() {
        List<LayoutConfig> layouts = buildPresetLayouts();
        selectedLayout = layouts.get(0);

        LayoutAdapter adapter = new LayoutAdapter(layouts, layout ->
                selectedLayout = layout);
        rvLayouts.setLayoutManager(
                new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvLayouts.setAdapter(adapter);
    }

    private List<LayoutConfig> buildPresetLayouts() {
        List<LayoutConfig> layouts = new ArrayList<>();
        layouts.add(new LayoutConfig("layout_1x1", "1 ô", 1, 1, 1,
                "1:1", R.drawable.ic_layout_1x1));
        layouts.add(new LayoutConfig("layout_2x2", "2x2", 4, 2, 2,
                "1:1", R.drawable.ic_layout_2x2));
        layouts.add(new LayoutConfig("layout_strip3", "Strip 3", 3, 3, 1,
                "1:3", R.drawable.ic_layout_strip3));
        return layouts;
    }

    private void setupCountdownChips() {
        chipGroupCountdown.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                return;
            }
            int checkedId = checkedIds.get(0);
            countdownSeconds = checkedId == R.id.chipCountdown5
                    ? COUNTDOWN_LONG_SECONDS
                    : COUNTDOWN_SHORT_SECONDS;
        });
    }

    private void setupListeners() {
        btnBack.setOnClickListener(v -> navigateBack());
        if (btnSwitchCamera != null) {
            btnSwitchCamera.setOnClickListener(v -> switchCameraLens());
        }
        btnCapture.setOnClickListener(v -> startCaptureSequence());

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (!capturing) {
                    navigateBack();
                }
            }
        });
    }

    private void switchCameraLens() {
        if (capturing || cameraProvider == null) return;

        int nextFacing = (currentLensFacing == CameraSelector.LENS_FACING_BACK)
                ? CameraSelector.LENS_FACING_FRONT
                : CameraSelector.LENS_FACING_BACK;

        try {
            CameraSelector selector = new CameraSelector.Builder().requireLensFacing(nextFacing).build();
            if (cameraProvider.hasCamera(selector)) {
                currentLensFacing = nextFacing;
                bindCameraUseCases();
            } else {
                Toast.makeText(this, "Camera này không khả dụng trên thiết bị.", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Không thể chuyển camera: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    // ================= CameraX =================

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> providerFuture =
                ProcessCameraProvider.getInstance(this);
        providerFuture.addListener(() -> {
            try {
                cameraProvider = providerFuture.get();
                bindCameraUseCases();
            } catch (Exception e) {
                Toast.makeText(this, "Không thể khởi động Camera: " + e.getMessage(),
                        Toast.LENGTH_LONG).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @SuppressWarnings("deprecation")
    private void bindCameraUseCases() {
        if (cameraProvider == null) {
            return;
        }
        int rotation = getWindowManager().getDefaultDisplay().getRotation();

        Preview preview = new Preview.Builder().build();
        preview.setSurfaceProvider(previewView.getSurfaceProvider());

        imageCapture = new ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setTargetRotation(rotation)
                .build();

        imageAnalysis = new ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setTargetRotation(rotation)
                .build();
        imageAnalysis.setAnalyzer(cameraExecutor, faceAnalyzer);

        CameraSelector cameraSelector = new CameraSelector.Builder()
                .requireLensFacing(currentLensFacing)
                .build();

        try {
            cameraProvider.unbindAll();
            cameraProvider.bindToLifecycle(this, cameraSelector,
                    preview, imageCapture, imageAnalysis);
        } catch (Exception e) {
            Toast.makeText(this, "Không thể mở Camera: " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    // ================= Nhận diện khuôn mặt =================

    private void onFacesDetected(@NonNull List<Rect> faces, int imageWidth, int imageHeight) {
        if (capturing || isFinishing() || isDestroyed()) {
            return;
        }
        FaceOverlayView.Hint hint = faceOverlay.update(faces, imageWidth, imageHeight);
        tvFaceHint.setText(hintText(hint));
        tvFaceHint.setVisibility(hint == FaceOverlayView.Hint.GOOD
                ? View.INVISIBLE : View.VISIBLE);
    }

    private String hintText(FaceOverlayView.Hint hint) {
        switch (hint) {
            case MULTIPLE_FACES:
                return "Chỉ để một người trong khung";
            case MOVE_LEFT:
                return "Dịch sang trái";
            case MOVE_RIGHT:
                return "Dịch sang phải";
            case MOVE_UP:
                return "Dịch lên trên";
            case MOVE_DOWN:
                return "Dịch xuống dưới";
            case TOO_FAR:
                return "Lại gần hơn một chút";
            case TOO_CLOSE:
                return "Lùi ra xa hơn một chút";
            case GOOD:
                return "";
            case NO_FACE:
            default:
                return "Đưa khuôn mặt vào giữa khung";
        }
    }

    // ================= Luồng chụp ảnh =================

    private void startCaptureSequence() {
        if (capturing || imageCapture == null || selectedLayout == null) {
            return;
        }
        capturing = true;
        setCaptureUiEnabled(false);
        recycleCapturedShots();
        startCountdownForNextShot();
    }

    private void startCountdownForNextShot() {
        if (!capturing) {
            return;
        }
        tvCountdown.setVisibility(View.VISIBLE);
        tvCountdown.setText(String.valueOf(countdownSeconds));

        if (countdownTimer != null) {
            countdownTimer.cancel();
        }
        countdownTimer = new CountdownTimer(countdownSeconds * 1000L, COUNTDOWN_INTERVAL,
                new CountdownTimer.Callback() {
                    @Override
                    public void onTick(int secondsRemaining) {
                        tvCountdown.setText(String.valueOf(Math.max(1, secondsRemaining)));
                    }

                    @Override
                    public void onFinishCountdown() {
                        tvCountdown.setText("Chụp!");
                        if (SharedPrefManager.getInstance(CameraActivity.this).isHapticFeedbackEnabled()) {
                            previewView.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                        }
                        captureOneShot();
                    }
                });
        countdownTimer.start();
    }

    private void captureOneShot() {
        final File outputFile;
        try {
            outputFile = CameraUtils.createTempImageFile(this);
        } catch (IOException e) {
            onCaptureFailed("Không thể tạo file ảnh tạm.");
            return;
        }

        ImageCapture.OutputFileOptions outputOptions =
                new ImageCapture.OutputFileOptions.Builder(outputFile).build();

        imageCapture.takePicture(outputOptions, ContextCompat.getMainExecutor(this),
                new ImageCapture.OnImageSavedCallback() {
                    @Override
                    public void onImageSaved(@NonNull ImageCapture.OutputFileResults outputFileResults) {
                        if (!capturing) {
                            //noinspection ResultOfMethodCallIgnored
                            outputFile.delete();
                            return;
                        }

                        boolean isFront = currentLensFacing == CameraSelector.LENS_FACING_FRONT;
                        boolean isMirror = SharedPrefManager.getInstance(CameraActivity.this).isMirrorSelfieEnabled();
                        Bitmap shot = CameraUtils.decodeAndOrient(outputFile, isFront, isMirror);
                        if (shot != null) {
                            capturedShots.add(shot);
                        }

                        if (capturedShots.size() < selectedLayout.getFrameCount()) {
                            tvCountdown.postDelayed(nextShotRunnable, NEXT_SHOT_DELAY);
                        } else {
                            finishCaptureSequence();
                        }
                    }

                    @Override
                    public void onError(@NonNull ImageCaptureException exception) {
                        if (!capturing) {
                            return;
                        }
                        onCaptureFailed("Chụp ảnh thất bại: " + exception.getMessage());
                    }
                });
    }

    private void finishCaptureSequence() {
        Bitmap collage = CameraUtils.composeCollage(capturedShots, selectedLayout);
        String path = CameraUtils.saveBitmapToCache(
                this, collage, "capture_" + System.currentTimeMillis());

        recycleCapturedShots();
        if (collage != null && !collage.isRecycled()) {
            collage.recycle();
        }

        capturing = false;
        setCaptureUiEnabled(true);
        tvCountdown.setVisibility(View.GONE);

        if (path == null) {
            Toast.makeText(this, "Không thể lưu ảnh vừa chụp.", Toast.LENGTH_LONG).show();
            return;
        }

        Intent intent = new Intent(this, EditorActivity.class);
        intent.putExtra(EditorActivity.EXTRA_IMAGE_PATH, path);
        intent.putExtra(EditorActivity.EXTRA_LAYOUT_CONFIG, selectedLayout);
        startActivity(intent);
    }

    private void onCaptureFailed(String message) {
        cancelCaptureSequence();
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void cancelCaptureSequence() {
        if (countdownTimer != null) {
            countdownTimer.cancel();
        }
        tvCountdown.removeCallbacks(nextShotRunnable);
        recycleCapturedShots();
        capturing = false;
        setCaptureUiEnabled(true);
        tvCountdown.setVisibility(View.GONE);
    }

    private void recycleCapturedShots() {
        for (Bitmap shot : capturedShots) {
            if (shot != null && !shot.isRecycled()) {
                shot.recycle();
            }
        }
        capturedShots.clear();
    }

    private void setCaptureUiEnabled(boolean enabled) {
        btnCapture.setEnabled(enabled);
        btnBack.setEnabled(enabled);
        if (btnSwitchCamera != null) {
            btnSwitchCamera.setEnabled(enabled);
            btnSwitchCamera.setAlpha(enabled ? 1f : 0.5f);
        }
        btnCapture.setAlpha(enabled ? 1f : 0.5f);
        rvLayouts.setAlpha(enabled ? 1f : 0.5f);

        chipGroupCountdown.setAlpha(enabled ? 1f : 0.5f);
        for (int i = 0; i < chipGroupCountdown.getChildCount(); i++) {
            chipGroupCountdown.getChildAt(i).setEnabled(enabled);
        }

        if (faceAnalyzer != null) {
            faceAnalyzer.setEnabled(enabled);
        }
        if (!enabled) {
            faceOverlay.clear();
        }
        int visibility = enabled ? View.VISIBLE : View.GONE;
        faceOverlay.setVisibility(visibility);
        tvFaceHint.setVisibility(visibility);
        if (enabled) {
            tvFaceHint.setText(hintText(FaceOverlayView.Hint.NO_FACE));
        }
    }

    private void navigateBack() {
        if ("GUEST".equalsIgnoreCase(SharedPrefManager.getInstance(this).getUserRole())) {
            Intent intent = new Intent(this, WelcomeActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
        }
        finish();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (capturing) {
            cancelCaptureSequence();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (countdownTimer != null) {
            countdownTimer.cancel();
        }
        tvCountdown.removeCallbacks(nextShotRunnable);
        recycleCapturedShots();
        if (imageAnalysis != null) {
            imageAnalysis.clearAnalyzer();
        }
        if (cameraProvider != null) {
            cameraProvider.unbindAll();
        }
        if (faceAnalyzer != null) {
            faceAnalyzer.release();
        }
        if (cameraExecutor != null) {
            cameraExecutor.shutdown();
        }
    }
}

package com.example.photoboothstudio.features.camera;

import android.Manifest;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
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
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.core.UseCaseGroup;
import androidx.camera.core.ViewPort;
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
import com.example.photoboothstudio.models.LayoutGeometry;
import com.example.photoboothstudio.utils.CameraUtils;
import com.example.photoboothstudio.utils.PermissionHelper;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.common.util.concurrent.ListenableFuture;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * CameraActivity - màn hình chụp ảnh dùng chung cho Guest và Member.
 * Cho phép chọn bố cục, chọn thời gian đếm ngược (3s hoặc 5s), chuyển camera trước/sau,
 * và chụp đủ số ảnh theo bố cục.
 */
import com.example.photoboothstudio.base.BaseActivity;

public class CameraActivity extends BaseActivity {

    public static final String EXTRA_SELECTED_FRAME_ID = "extra_selected_frame_id";
    public static final String EXTRA_SELECTED_STICKER_ID = "extra_selected_sticker_id";

    private static final int COUNTDOWN_SHORT_SECONDS = 3;
    private static final int COUNTDOWN_LONG_SECONDS = 5;
    private static final long COUNTDOWN_INTERVAL = 1000L;
    private static final long NEXT_SHOT_DELAY = 600L;

    private FrameLayout cameraStageContainer;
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
    private final List<CellViewHolder> cellHolders = new ArrayList<>();
    private final List<RectF> currentSlotRects = new ArrayList<>();
    private int activeShotIndex = 0;

    private LayoutConfig selectedLayout;
    private boolean capturing;
    private int currentLensFacing = CameraSelector.LENS_FACING_BACK;
    private String selectedFrameId;
    private String selectedStickerId;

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

        cameraStageContainer = findViewById(R.id.cameraStageContainer);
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

        if (savedInstanceState != null) {
            selectedFrameId = savedInstanceState.getString(EXTRA_SELECTED_FRAME_ID);
            selectedStickerId = savedInstanceState.getString(EXTRA_SELECTED_STICKER_ID);
        }
        if (selectedFrameId == null) {
            selectedFrameId = getIntent().getStringExtra(EXTRA_SELECTED_FRAME_ID);
        }
        if (selectedStickerId == null) {
            selectedStickerId = getIntent().getStringExtra(EXTRA_SELECTED_STICKER_ID);
        }

        // Load default camera setting from SharedPreferences
        String defaultCam = SharedPrefManager.getInstance(this).getDefaultCamera();
        if ("front".equalsIgnoreCase(defaultCam)) {
            currentLensFacing = CameraSelector.LENS_FACING_FRONT;
        } else {
            currentLensFacing = CameraSelector.LENS_FACING_BACK;
        }

        setupLayoutList();
        setupStageLayoutObserver();
        setupCountdownChips();
        setupListeners();

        if (PermissionHelper.hasCameraPermission(this)) {
            startCamera();
        } else {
            permissionLauncher.launch(PermissionHelper.CAMERA_PERMISSIONS);
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (selectedFrameId != null) {
            outState.putString(EXTRA_SELECTED_FRAME_ID, selectedFrameId);
        }
        if (selectedStickerId != null) {
            outState.putString(EXTRA_SELECTED_STICKER_ID, selectedStickerId);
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

        LayoutAdapter adapter = new LayoutAdapter(layouts, layout -> {
            if (capturing) return;
            selectedLayout = layout;
            activeShotIndex = 0;
            rebuildStageCells();
        });
        rvLayouts.setLayoutManager(
                new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvLayouts.setAdapter(adapter);
    }

    private void setupStageLayoutObserver() {
        cameraStageContainer.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            int newW = right - left;
            int newH = bottom - top;
            int oldW = oldRight - oldLeft;
            int oldH = oldBottom - oldTop;
            if (newW > 0 && newH > 0 && (newW != oldW || newH != oldH || cellHolders.isEmpty())) {
                rebuildStageCells();
            }
        });
    }

    private void rebuildStageCells() {
        int stageW = cameraStageContainer.getWidth();
        int stageH = cameraStageContainer.getHeight();
        if (stageW <= 0 || stageH <= 0 || selectedLayout == null) {
            return;
        }

        // Xóa các cell view cũ, giữ lại previewView và faceOverlay
        for (CellViewHolder holder : cellHolders) {
            cameraStageContainer.removeView(holder.container);
        }
        cellHolders.clear();
        currentSlotRects.clear();

        LayoutGeometry geometry = LayoutGeometry.forLayout(selectedLayout);
        currentSlotRects.addAll(geometry.calculateStageSlots(stageW, stageH));

        for (int i = 0; i < currentSlotRects.size(); i++) {
            RectF rect = currentSlotRects.get(i);
            CellViewHolder holder = createCellView(i, rect);
            cellHolders.add(holder);
            cameraStageContainer.addView(holder.container);
        }

        // Đảm bảo previewView và faceOverlay nằm phía trên placeholder nhưng dưới viền active
        updateActivePreviewCell();

        // Bind lại CameraX sau khi previewView đã có kích thước ô mới
        if (cameraProvider != null) {
            previewView.post(this::bindCameraUseCases);
        }
    }

    private CellViewHolder createCellView(int index, RectF rect) {
        FrameLayout cellContainer = new FrameLayout(this);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                Math.max(1, Math.round(rect.width())),
                Math.max(1, Math.round(rect.height())));
        params.leftMargin = Math.round(rect.left);
        params.topMargin = Math.round(rect.top);
        cellContainer.setLayoutParams(params);
        cellContainer.setBackgroundColor(Color.parseColor("#1E1E1E"));

        TextView tvPlaceholder = new TextView(this);
        FrameLayout.LayoutParams phParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER);
        tvPlaceholder.setLayoutParams(phParams);
        tvPlaceholder.setText(String.valueOf(index + 1));
        tvPlaceholder.setTextColor(Color.parseColor("#88FFFFFF"));
        tvPlaceholder.setTextSize(22);
        tvPlaceholder.setTypeface(null, Typeface.BOLD);

        ImageView ivCaptured = new ImageView(this);
        ivCaptured.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        ivCaptured.setScaleType(ImageView.ScaleType.CENTER_CROP);
        ivCaptured.setVisibility(View.GONE);

        View borderView = new View(this);
        borderView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        cellContainer.addView(tvPlaceholder);
        cellContainer.addView(ivCaptured);
        cellContainer.addView(borderView);

        return new CellViewHolder(cellContainer, tvPlaceholder, ivCaptured, borderView);
    }

    private void updateActivePreviewCell() {
        if (currentSlotRects.isEmpty() || cellHolders.isEmpty()) {
            previewView.setVisibility(View.INVISIBLE);
            faceOverlay.setVisibility(View.INVISIBLE);
            return;
        }

        int targetIndex = Math.min(activeShotIndex, currentSlotRects.size() - 1);
        RectF activeRect = currentSlotRects.get(targetIndex);

        FrameLayout.LayoutParams previewParams = new FrameLayout.LayoutParams(
                Math.max(1, Math.round(activeRect.width())),
                Math.max(1, Math.round(activeRect.height())));
        previewParams.leftMargin = Math.round(activeRect.left);
        previewParams.topMargin = Math.round(activeRect.top);
        previewView.setLayoutParams(previewParams);
        previewView.setVisibility(View.VISIBLE);

        FrameLayout.LayoutParams overlayParams = new FrameLayout.LayoutParams(
                Math.max(1, Math.round(activeRect.width())),
                Math.max(1, Math.round(activeRect.height())));
        overlayParams.leftMargin = Math.round(activeRect.left);
        overlayParams.topMargin = Math.round(activeRect.top);
        faceOverlay.setLayoutParams(overlayParams);
        faceOverlay.setVisibility(capturing ? View.GONE : View.VISIBLE);

        previewView.bringToFront();
        faceOverlay.bringToFront();

        for (int i = 0; i < cellHolders.size(); i++) {
            CellViewHolder holder = cellHolders.get(i);
            boolean isActive = (i == targetIndex);
            GradientDrawable border = new GradientDrawable();
            border.setColor(Color.TRANSPARENT);
            border.setStroke(
                    dp(isActive ? 3 : 1),
                    isActive ? ContextCompat.getColor(this, R.color.coral_pink)
                            : Color.parseColor("#66FFFFFF"));
            holder.borderView.setBackground(border);
            holder.borderView.bringToFront();
        }
    }

    private static class CellViewHolder {
        final FrameLayout container;
        final TextView tvPlaceholder;
        final ImageView ivCaptured;
        final View borderView;

        CellViewHolder(FrameLayout container, TextView tvPlaceholder,
                       ImageView ivCaptured, View borderView) {
            this.container = container;
            this.tvPlaceholder = tvPlaceholder;
            this.ivCaptured = ivCaptured;
            this.borderView = borderView;
        }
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
        if (previewView.getWidth() <= 0 || previewView.getHeight() <= 0) {
            previewView.post(this::bindCameraUseCases);
            return;
        }
        ViewPort viewPort = previewView.getViewPort();
        if (viewPort == null) {
            previewView.post(this::bindCameraUseCases);
            return;
        }

        int rotation = getWindowManager().getDefaultDisplay().getRotation();
        faceOverlay.setFrontCamera(currentLensFacing == CameraSelector.LENS_FACING_FRONT);

        previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);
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
            UseCaseGroup useCaseGroup = new UseCaseGroup.Builder()
                    .setViewPort(viewPort)
                    .addUseCase(preview)
                    .addUseCase(imageCapture)
                    .addUseCase(imageAnalysis)
                    .build();
            cameraProvider.bindToLifecycle(this, cameraSelector, useCaseGroup);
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
        activeShotIndex = 0;
        setCaptureUiEnabled(false);
        recycleCapturedShots();
        updateActivePreviewCell();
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
        final int shotIndex = activeShotIndex;
        final boolean isFront = currentLensFacing == CameraSelector.LENS_FACING_FRONT;
        final boolean isMirror = SharedPrefManager.getInstance(CameraActivity.this).isMirrorSelfieEnabled();
        final int cellSize = LayoutGeometry.forLayout(selectedLayout).getCellSize();

        imageCapture.takePicture(cameraExecutor, new ImageCapture.OnImageCapturedCallback() {
            @Override
            public void onCaptureSuccess(@NonNull ImageProxy image) {
                Bitmap shot = null;
                try {
                    if (!capturing) {
                        return;
                    }
                    Rect cropRect = image.getCropRect();
                    int rotationDegrees = image.getImageInfo().getRotationDegrees();
                    ByteBuffer buffer = image.getPlanes()[0].getBuffer();
                    byte[] bytes = new byte[buffer.remaining()];
                    buffer.get(bytes);

                    shot = CameraUtils.processCapturedJpeg(
                            bytes, cropRect, rotationDegrees,
                            cellSize, cellSize, isFront, isMirror);
                } finally {
                    image.close();
                }

                final Bitmap finalShot = shot;
                runOnUiThread(() -> {
                    if (!capturing || isFinishing() || isDestroyed()) {
                        if (finalShot != null && !finalShot.isRecycled()) {
                            finalShot.recycle();
                        }
                        return;
                    }
                    if (finalShot == null) {
                        onCaptureFailed("Không thể xử lý ảnh vừa chụp.");
                        return;
                    }

                    capturedShots.add(finalShot);
                    if (shotIndex < cellHolders.size()) {
                        CellViewHolder holder = cellHolders.get(shotIndex);
                        holder.ivCaptured.setImageBitmap(finalShot);
                        holder.ivCaptured.setVisibility(View.VISIBLE);
                    }

                    if (capturedShots.size() < selectedLayout.getFrameCount()) {
                        activeShotIndex = capturedShots.size();
                        updateActivePreviewCell();
                        tvCountdown.postDelayed(nextShotRunnable, NEXT_SHOT_DELAY);
                    } else {
                        finishCaptureSequence();
                    }
                });
            }

            @Override
            public void onError(@NonNull ImageCaptureException exception) {
                runOnUiThread(() -> {
                    if (!capturing || isFinishing() || isDestroyed()) {
                        return;
                    }
                    onCaptureFailed("Chụp ảnh thất bại: " + exception.getMessage());
                });
            }
        });
    }

    private void finishCaptureSequence() {
        Bitmap collage = CameraUtils.composeCollage(capturedShots, selectedLayout);
        String path = CameraUtils.saveBitmapToCachePng(
                this, collage, "capture_" + System.currentTimeMillis());

        recycleCapturedShots();
        if (collage != null && !collage.isRecycled()) {
            collage.recycle();
        }

        capturing = false;
        activeShotIndex = 0;
        setCaptureUiEnabled(true);
        updateActivePreviewCell();
        tvCountdown.setVisibility(View.GONE);

        if (path == null) {
            Toast.makeText(this, "Không thể lưu ảnh vừa chụp.", Toast.LENGTH_LONG).show();
            return;
        }

        Intent intent = new Intent(this, EditorActivity.class);
        intent.putExtra(EditorActivity.EXTRA_IMAGE_PATH, path);
        intent.putExtra(EditorActivity.EXTRA_LAYOUT_CONFIG, selectedLayout);
        if (selectedFrameId != null) {
            intent.putExtra(EXTRA_SELECTED_FRAME_ID, selectedFrameId);
        }
        if (selectedStickerId != null) {
            intent.putExtra(EXTRA_SELECTED_STICKER_ID, selectedStickerId);
        }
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
        activeShotIndex = 0;
        setCaptureUiEnabled(true);
        updateActivePreviewCell();
        tvCountdown.setVisibility(View.GONE);
    }

    private void recycleCapturedShots() {
        for (CellViewHolder holder : cellHolders) {
            holder.ivCaptured.setImageDrawable(null);
            holder.ivCaptured.setVisibility(View.GONE);
        }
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

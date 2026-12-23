package com.example.photoboothstudio.features.camera;

import com.example.photoboothstudio.utils.SystemBars;
import android.Manifest;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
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
import com.example.photoboothstudio.features.camera.face.EngineStateMachine;
import com.example.photoboothstudio.features.camera.face.FaceEffect;
import com.example.photoboothstudio.features.camera.face.FaceEffectOverlayView;
import com.example.photoboothstudio.features.camera.face.FaceFrame;
import com.example.photoboothstudio.features.camera.face.FaceFrameAnalyzer;
import com.example.photoboothstudio.features.camera.face.FaceGeometry;
import com.example.photoboothstudio.features.camera.face.FaceLandmarkerConfig;
import com.example.photoboothstudio.features.camera.face.FaceLandmarkerEngine;
import com.example.photoboothstudio.features.camera.face.Mat3;
import com.example.photoboothstudio.features.camera.face.PhotoFaceEffectProcessor;
import com.example.photoboothstudio.features.camera.face.gpu.FaceWarpCameraEffect;
import com.example.photoboothstudio.features.camera.face.gpu.FaceWarpSurfaceProcessor;
import com.example.photoboothstudio.features.editor.EditorActivity;
import com.example.photoboothstudio.models.LayoutConfig;
import com.example.photoboothstudio.models.LayoutGeometry;
import com.example.photoboothstudio.utils.CameraUtils;
import com.example.photoboothstudio.utils.PermissionHelper;
import com.example.photoboothstudio.utils.RoleManager;
import com.google.android.material.chip.ChipGroup;
import com.google.common.util.concurrent.ListenableFuture;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * CameraActivity - màn hình chụp ảnh dùng chung cho Guest và Member.
 * Cho phép chọn bố cục, chọn thời gian đếm ngược (3s hoặc 5s), chuyển camera trước/sau,
 * và chụp đủ số ảnh theo bố cục.
 */
public class CameraActivity extends AppCompatActivity {

    public static final String EXTRA_SELECTED_FRAME_ID = "extra_selected_frame_id";
    public static final String EXTRA_SELECTED_STICKER_ID = "extra_selected_sticker_id";
    public static final String EXTRA_ADMIN_PREVIEW = "extra_admin_preview";

    private static final int COUNTDOWN_SHORT_SECONDS = 3;
    private static final int COUNTDOWN_LONG_SECONDS = 5;
    private static final long COUNTDOWN_INTERVAL = 1000L;
    private static final long NEXT_SHOT_DELAY = 600L;
    private static final String TAG = "CameraActivity";
    /** Overlay/hint are cleared if no face result arrives for this long. */
    private static final long FACE_RESULT_STALE_MS = 400L;

    private FrameLayout cameraStageContainer;
    private PreviewView previewView;
    private FaceOverlayView faceOverlay;
    private FaceEffectOverlayView faceEffectOverlay;
    private RecyclerView rvEffects;
    private EffectPickerAdapter effectAdapter;
    private TextView tabEffectsAll;
    private TextView tabEffectsAccessory;
    private TextView tabEffectsWarp;
    private View effectTabs;
    private View topBar;
    private View flashView;
    private TextView tvEffectName;
    private TextView tvFaceHint;
    private ImageButton btnBack;
    private ImageButton btnSwitchCamera;
    private ImageButton btnCapture;
    private TextView tvCountdown;
    private RecyclerView rvLayouts;
    private LinearLayout layoutPanel;
    private ChipGroup chipGroupCountdown;

    private ProcessCameraProvider cameraProvider;
    private ImageCapture imageCapture;
    private ImageAnalysis imageAnalysis;
    private ExecutorService cameraExecutor;
    /** Decode, photo effects, collage and PNG save; never the main thread. */
    private ExecutorService photoExecutor;

    // ---- Face effects (Task 1–8) ----
    private FaceLandmarkerEngine liveEngine;
    private FaceFrameAnalyzer faceFrameAnalyzer;
    private PhotoFaceEffectProcessor photoEffectProcessor;
    private FaceWarpSurfaceProcessor gpuProcessor;
    private FaceWarpCameraEffect gpuEffect;
    /** Set when GPU init or the bound effect failed; preview then runs without the GPU effect. */
    private boolean gpuDisabled;
    private boolean gpuInitDone;
    private volatile FaceEffect currentEffect = FaceEffect.NONE;
    private FaceFrame latestFaceFrame;
    private volatile boolean destroyed;
    private boolean composingCollage;
    private boolean pendingRebind;
    private int captureSessionId;
    private final Runnable clearStaleFacesRunnable = this::clearStaleFaces;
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
    private boolean adminPreview;
    private boolean adminPreviewAuthorized;
    private boolean previewCameraRequested;

    // Thời gian đếm ngược đang chọn (giây); áp dụng cho mọi tấm trong một lượt chụp.
    private int countdownSeconds = COUNTDOWN_SHORT_SECONDS;

    // Giữ tham chiếu để hủy được khi rời màn hình giữa hai tấm ảnh.
    private final Runnable nextShotRunnable = this::startCountdownForNextShot;

    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean granted = result.get(Manifest.permission.CAMERA);
                if (Boolean.TRUE.equals(granted) || PermissionHelper.hasCameraPermission(this)) {
                    if (!adminPreview || adminPreviewAuthorized) startCamera();
                    else previewCameraRequested = false;
                } else {
                    CustomAlertDialog.showWarning(this, "Thiếu quyền Camera",
                            "Ứng dụng cần quyền Camera để chụp ảnh. Vui lòng cấp quyền trong phần Cài đặt.");
                    finish();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        adminPreview = getIntent().getBooleanExtra(EXTRA_ADMIN_PREVIEW, false);
        SystemBars.enableDark(this);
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
        faceEffectOverlay = findViewById(R.id.faceEffectOverlay);
        rvEffects = findViewById(R.id.rvEffects);
        tabEffectsAll = findViewById(R.id.tabEffectsAll);
        tabEffectsAccessory = findViewById(R.id.tabEffectsAccessory);
        tabEffectsWarp = findViewById(R.id.tabEffectsWarp);
        effectTabs = findViewById(R.id.effectTabs);
        topBar = findViewById(R.id.topBar);
        flashView = findViewById(R.id.flashView);
        tvEffectName = findViewById(R.id.tvEffectName);

        applyWindowInsets();

        cameraExecutor = Executors.newSingleThreadExecutor();
        photoExecutor = Executors.newSingleThreadExecutor();
        liveEngine = new FaceLandmarkerEngine(this, FaceLandmarkerConfig.live(), new FaceLandmarkerEngine.LiveListener() {
            @Override
            public void onLiveResult(long timestampMs, @NonNull List<com.example.photoboothstudio.features.camera.face.FaceMesh> faces) {
                FaceFrameAnalyzer analyzer = faceFrameAnalyzer;
                if (analyzer != null) {
                    analyzer.onLiveResult(timestampMs, faces);
                }
            }

            @Override
            public void onLiveError(@NonNull String message) {
                FaceFrameAnalyzer analyzer = faceFrameAnalyzer;
                if (analyzer != null) {
                    analyzer.onLiveError(message);
                }
            }
        });
        faceFrameAnalyzer = new FaceFrameAnalyzer(liveEngine, this::onFaceFrameFromAnalyzer);
        photoEffectProcessor = new PhotoFaceEffectProcessor(this);
        initFaceEngines();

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
        setupEffectChips();
        setupListeners();

        if (adminPreview) {
            findViewById(R.id.adminPreviewNotice).setVisibility(View.VISIBLE);
            RoleManager.requireAdminPreview(this, allowed -> {
                adminPreviewAuthorized = allowed;
                if (allowed && !previewCameraRequested) {
                    previewCameraRequested = true;
                    requestCameraPermission();
                }
            });
        } else requestCameraPermission();
    }

    private void requestCameraPermission() {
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

            topBar.setPadding(dp(16) + systemBars.left, dp(8) + systemBars.top,
                    dp(16) + systemBars.right, dp(8));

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
            previewView.post(this::requestRebind);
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
        cellContainer.setBackgroundColor(ContextCompat.getColor(this, R.color.ds_dark_raised));

        TextView tvPlaceholder = new TextView(this);
        FrameLayout.LayoutParams phParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER);
        tvPlaceholder.setLayoutParams(phParams);
        tvPlaceholder.setText(String.valueOf(index + 1));
        tvPlaceholder.setTextColor(ContextCompat.getColor(this, R.color.ds_dark_text_tertiary));
        tvPlaceholder.setTextSize(28);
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
            faceEffectOverlay.setVisibility(View.INVISIBLE);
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

        FrameLayout.LayoutParams effectParams = new FrameLayout.LayoutParams(
                Math.max(1, Math.round(activeRect.width())),
                Math.max(1, Math.round(activeRect.height())));
        effectParams.leftMargin = Math.round(activeRect.left);
        effectParams.topMargin = Math.round(activeRect.top);
        faceEffectOverlay.setLayoutParams(effectParams);
        faceEffectOverlay.setVisibility(View.VISIBLE);
        // The analysis/overlay of the previous cell position is no longer valid.
        faceEffectOverlay.clear();

        previewView.bringToFront();
        faceOverlay.bringToFront();
        faceEffectOverlay.bringToFront();

        for (int i = 0; i < cellHolders.size(); i++) {
            CellViewHolder holder = cellHolders.get(i);
            boolean isActive = (i == targetIndex);
            GradientDrawable border = new GradientDrawable();
            border.setColor(Color.TRANSPARENT);
            border.setStroke(
                    dp(isActive ? 3 : 1),
                    isActive ? ContextCompat.getColor(this, R.color.ds_accent)
                            : ContextCompat.getColor(this, R.color.ds_dark_outline));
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
        btnCapture.setOnClickListener(v -> {
            haptic(v, android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            startCaptureSequence();
        });
        btnSwitchCamera.setOnClickListener(v -> {
            v.animate().rotationBy(180f).setDuration(280).start();
            switchCameraLens();
        });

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
        if (capturing || composingCollage || cameraProvider == null) return;

        int nextFacing = (currentLensFacing == CameraSelector.LENS_FACING_BACK)
                ? CameraSelector.LENS_FACING_FRONT
                : CameraSelector.LENS_FACING_BACK;

        try {
            CameraSelector selector = new CameraSelector.Builder().requireLensFacing(nextFacing).build();
            if (cameraProvider.hasCamera(selector)) {
                currentLensFacing = nextFacing;
                clearFaceUi();
                bindCameraUseCases();
            } else {
                Toast.makeText(this, "Camera này không khả dụng trên thiết bị.", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Log.e(TAG, "Switch camera failed", e);
            Toast.makeText(this, "Không thể chuyển camera: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    // ================= Face engines =================

    /**
     * Initializes the GPU warp processor and the live Face Landmarker on the camera executor, and
     * warms up the photo processor on the photo executor. All failures are non-fatal: the camera
     * keeps working, effects that need the failed part are disabled.
     */
    private void initFaceEngines() {
        cameraExecutor.execute(() -> {
            FaceWarpSurfaceProcessor processor = new FaceWarpSurfaceProcessor(this::onGpuError);
            boolean gpuOk = processor.initialize();
            if (!gpuOk) {
                processor.release();
            }
            runOnUiThread(() -> {
                if (destroyed) {
                    processor.release();
                    return;
                }
                if (gpuOk) {
                    gpuProcessor = processor;
                    gpuProcessor.setEffect(currentEffect, 1f);
                    gpuEffect = new FaceWarpCameraEffect(processor, this::onGpuEffectError);
                } else {
                    gpuDisabled = true;
                    Log.w(TAG, "GPU face warp unavailable; live Big Eyes/Mouth preview disabled");
                }
                gpuInitDone = true;
                // The first bind waits for this so the effect is included without a re-bind.
                if (cameraProvider != null) {
                    requestRebind();
                }
            });
            boolean landmarkerOk = liveEngine.initialize();
            if (!landmarkerOk) {
                runOnUiThread(() -> {
                    if (destroyed) return;
                    Log.w(TAG, "Live Face Landmarker unavailable: " + liveEngine.getError());
                    updateEffectChipsAvailability();
                    Toast.makeText(this, "Hiệu ứng khuôn mặt không khả dụng trên thiết bị này.",
                            Toast.LENGTH_LONG).show();
                });
            }
        });
        photoExecutor.execute(() -> {
            if (!photoEffectProcessor.warmUp()) {
                Log.w(TAG, "Photo face effect processor unavailable; photos are saved without effects");
            }
        });
    }

    /** GL thread → main thread. */
    private void onGpuError(@NonNull Throwable error) {
        runOnUiThread(() -> disableGpuEffect("GPU processor error: " + error));
    }

    /** CameraX effect error listener (GL thread) → main thread. */
    private void onGpuEffectError(@NonNull Throwable error) {
        runOnUiThread(() -> disableGpuEffect("CameraEffect error: " + error));
    }

    private void disableGpuEffect(String reason) {
        if (destroyed || gpuDisabled) {
            return;
        }
        Log.e(TAG, "Disabling GPU face warp: " + reason);
        gpuDisabled = true;
        if (currentEffect.isWarp()) {
            Toast.makeText(this, "Xem trước biến dạng không khả dụng; ảnh chụp vẫn có hiệu ứng.",
                    Toast.LENGTH_LONG).show();
        }
        requestRebind();
    }

    private boolean gpuEffectUsable() {
        return !gpuDisabled && gpuEffect != null && gpuProcessor != null && gpuProcessor.isReady();
    }

    // ================= Effect selection =================

    private void setupEffectChips() {
        effectAdapter = new EffectPickerAdapter(this::onEffectSelected);
        rvEffects.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvEffects.setItemAnimator(null);
        rvEffects.setAdapter(effectAdapter);
        tabEffectsAll.setOnClickListener(v -> selectEffectCategory(EffectPickerAdapter.Category.ALL));
        tabEffectsAccessory.setOnClickListener(v -> selectEffectCategory(EffectPickerAdapter.Category.ACCESSORY));
        tabEffectsWarp.setOnClickListener(v -> selectEffectCategory(EffectPickerAdapter.Category.WARP));
        updateEffectTabs();
    }

    private void selectEffectCategory(@NonNull EffectPickerAdapter.Category category) {
        if (capturing || composingCollage) {
            return;
        }
        effectAdapter.setCategory(category);
        updateEffectTabs();
        int pos = effectAdapter.positionOf(currentEffect);
        rvEffects.scrollToPosition(Math.max(0, pos));
    }

    private void updateEffectTabs() {
        EffectPickerAdapter.Category c = effectAdapter.getCategory();
        tabEffectsAll.setSelected(c == EffectPickerAdapter.Category.ALL);
        tabEffectsAccessory.setSelected(c == EffectPickerAdapter.Category.ACCESSORY);
        tabEffectsWarp.setSelected(c == EffectPickerAdapter.Category.WARP);
    }

    private void updateEffectChipsAvailability() {
        boolean landmarksAvailable = liveEngine.getState() != EngineStateMachine.State.FAILED;
        effectAdapter.setAvailability(landmarksAvailable, !capturing && !composingCollage);
        boolean tabsEnabled = !capturing && !composingCollage;
        tabEffectsAll.setEnabled(tabsEnabled);
        tabEffectsAccessory.setEnabled(tabsEnabled);
        tabEffectsWarp.setEnabled(tabsEnabled);
        if (!landmarksAvailable && currentEffect != FaceEffect.NONE) {
            selectEffectChip(FaceEffect.NONE);
        }
    }

    /** Selects an effect programmatically (same path as a tap on its thumbnail). */
    private void selectEffectChip(FaceEffect effect) {
        effectAdapter.setSelected(effect);
        onEffectSelected(effect);
    }

    /** Smoothly scrolls the carousel so the selected effect sits in the middle. */
    private void centerEffect(@NonNull FaceEffect effect) {
        int pos = effectAdapter.positionOf(effect);
        RecyclerView.LayoutManager lm = rvEffects.getLayoutManager();
        if (pos < 0 || lm == null) {
            return;
        }
        androidx.recyclerview.widget.LinearSmoothScroller scroller =
                new androidx.recyclerview.widget.LinearSmoothScroller(this) {
                    @Override
                    public int calculateDtToFit(int viewStart, int viewEnd, int boxStart, int boxEnd,
                                                int snapPreference) {
                        return (boxStart + (boxEnd - boxStart) / 2) - (viewStart + (viewEnd - viewStart) / 2);
                    }
                };
        scroller.setTargetPosition(pos);
        lm.startSmoothScroll(scroller);
    }

    /** Shows the selected effect's name over the preview for a moment. */
    private void flashEffectName(@NonNull FaceEffect effect) {
        tvEffectName.animate().cancel();
        if (effect == FaceEffect.NONE) {
            tvEffectName.setAlpha(0f);
            return;
        }
        tvEffectName.setText(effect.getLabel());
        tvEffectName.setAlpha(0f);
        tvEffectName.setTranslationY(dp(8));
        tvEffectName.animate().alpha(1f).translationY(0).setDuration(180)
                .withEndAction(() -> tvEffectName.animate().alpha(0f).setStartDelay(900)
                        .setDuration(260).start())
                .start();
    }

    private void onEffectSelected(@NonNull FaceEffect effect) {
        if (capturing || composingCollage) {
            effectAdapter.setSelected(currentEffect);
            return;
        }
        boolean changed = effect != currentEffect;
        currentEffect = effect;
        if (changed) {
            flashEffectName(effect);
            centerEffect(effect);
            haptic(rvEffects, android.view.HapticFeedbackConstants.KEYBOARD_TAP);
        }
        if (gpuProcessor != null) {
            gpuProcessor.setEffect(effect, 1f);
        }
        faceOverlay.setDrawBoxes(effect == FaceEffect.NONE);
        if (effect.isWarp() && gpuInitDone && !gpuEffectUsable()) {
            Toast.makeText(this, "Máy không hỗ trợ xem trước biến dạng; ảnh chụp vẫn áp dụng hiệu ứng.",
                    Toast.LENGTH_LONG).show();
        }
        renderFaceFrame(latestFaceFrame);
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
                Log.e(TAG, "Camera provider failed", e);
                Toast.makeText(this, "Không thể khởi động Camera: " + e.getMessage(),
                        Toast.LENGTH_LONG).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    /** Rebinds now, or after the running capture sequence (rebinding replaces ImageCapture). */
    private void requestRebind() {
        if (destroyed) return;
        if (capturing || composingCollage) {
            pendingRebind = true;
            return;
        }
        bindCameraUseCases();
    }

    @SuppressWarnings("deprecation")
    private void bindCameraUseCases() {
        if (cameraProvider == null || destroyed) {
            return;
        }
        if (!gpuInitDone) {
            // initFaceEngines() calls requestRebind() as soon as the GPU check finishes.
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
        pendingRebind = false;

        int rotation = getWindowManager().getDefaultDisplay().getRotation();
        boolean front = currentLensFacing == CameraSelector.LENS_FACING_FRONT;
        faceFrameAnalyzer.setFrontCamera(front);
        clearFaceUi();

        previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        Preview preview = new Preview.Builder().build();
        preview.setSurfaceProvider(previewView.getSurfaceProvider());

        imageCapture = new ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setTargetRotation(rotation)
                .build();

        // RGBA + rotation enabled: MediaPipe gets an upright RGBA frame (Task 2). Default analysis
        // resolution (640x480) keeps inference cheap.
        imageAnalysis = new ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .setOutputImageRotationEnabled(true)
                .setTargetRotation(rotation)
                .build();
        imageAnalysis.setAnalyzer(cameraExecutor, faceFrameAnalyzer);

        CameraSelector cameraSelector = new CameraSelector.Builder()
                .requireLensFacing(currentLensFacing)
                .build();

        boolean withEffect = gpuEffectUsable();
        try {
            bindGroup(cameraSelector, viewPort, preview, withEffect);
        } catch (Exception e) {
            Exception failure = e;
            if (withEffect) {
                // The normal camera must never depend on the GPU effect.
                Log.e(TAG, "Bind with GPU effect failed; retrying without it", e);
                gpuDisabled = true;
                try {
                    bindGroup(cameraSelector, viewPort, preview, false);
                    return;
                } catch (Exception retry) {
                    failure = retry;
                }
            }
            Log.e(TAG, "Camera bind failed", failure);
            Toast.makeText(this, "Không thể mở Camera: " + failure.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void bindGroup(CameraSelector selector, ViewPort viewPort, Preview preview, boolean withEffect) {
        cameraProvider.unbindAll();
        UseCaseGroup.Builder builder = new UseCaseGroup.Builder()
                .setViewPort(viewPort)
                .addUseCase(preview)
                .addUseCase(imageCapture)
                .addUseCase(imageAnalysis);
        if (withEffect) {
            builder.addEffect(gpuEffect);
        }
        cameraProvider.bindToLifecycle(this, selector, builder.build());
        Log.i(TAG, "Camera bound (front=" + (currentLensFacing == CameraSelector.LENS_FACING_FRONT)
                + ", gpuEffect=" + withEffect + ")");
    }

    // ================= Nhận diện khuôn mặt =================

    /** MediaPipe / ML Kit callback thread. */
    private void onFaceFrameFromAnalyzer(@NonNull FaceFrame frame) {
        FaceWarpSurfaceProcessor gpu = gpuProcessor;
        if (gpu != null) {
            gpu.setFaceFrame(frame);
        }
        runOnUiThread(() -> {
            if (destroyed || isFinishing()) {
                return;
            }
            latestFaceFrame = frame;
            renderFaceFrame(frame);
        });
    }

    /** Main thread: maps the frame to the preview and updates effect overlay + framing hint. */
    private void renderFaceFrame(FaceFrame frame) {
        tvFaceHint.removeCallbacks(clearStaleFacesRunnable);
        if (frame == null) {
            clearFaceUi();
            return;
        }
        Mat3 bufferToView = null;
        Matrix sensorToView = previewView.getSensorToViewTransform();
        float[] s2v = null;
        if (sensorToView != null) {
            s2v = new float[9];
            sensorToView.getValues(s2v);
        }
        try {
            bufferToView = frame.bufferToTarget(s2v, previewView.getWidth(), previewView.getHeight());
        } catch (IllegalArgumentException e) {
            Log.w(TAG, "Cannot map face frame to preview", e);
        }
        List<FaceGeometry> placed = faceEffectOverlay.render(frame, bufferToView, currentEffect);
        logMappingDiagnostics(frame, s2v, bufferToView, placed);

        List<RectF> viewBoxes = new ArrayList<>(frame.boxes.size());
        if (bufferToView != null) {
            for (float[] b : frame.boxes) {
                viewBoxes.add(mapBox(bufferToView, b));
            }
        }
        if (!capturing) {
            FaceOverlayView.Hint hint = faceOverlay.updateViewRects(viewBoxes);
            String text = hintText(hint);
            if (hint == FaceOverlayView.Hint.MULTIPLE_FACES && currentEffect != FaceEffect.NONE) {
                // Multi-face effects are supported (Task 8): inform instead of asking to leave.
                text = "Đã nhận diện " + viewBoxes.size() + " khuôn mặt";
            }
            tvFaceHint.setText(text);
            tvFaceHint.setVisibility(hint == FaceOverlayView.Hint.GOOD
                    ? View.INVISIBLE : View.VISIBLE);
        }
        long age = SystemClock.uptimeMillis() - frame.resultUptimeMs;
        tvFaceHint.postDelayed(clearStaleFacesRunnable, Math.max(0, FACE_RESULT_STALE_MS - age));
    }

    private long lastMappingLogMs;

    /** Rate-limited (2 s) mapping evidence for device verification of Task 2/3. */
    private void logMappingDiagnostics(FaceFrame frame, @Nullable float[] s2v,
                                       @Nullable Mat3 bufferToView, List<FaceGeometry> placed) {
        long now = SystemClock.uptimeMillis();
        if (frame.faces.isEmpty() || now - lastMappingLogMs < 2000) {
            return;
        }
        lastMappingLogMs = now;
        StringBuilder sb = new StringBuilder("map: buffer=").append(frame.imageWidth).append('x')
                .append(frame.imageHeight).append(" crop=[").append(frame.cropLeft).append(',').append(frame.cropTop)
                .append(',').append(frame.cropRight).append(',').append(frame.cropBottom).append("] view=").append(previewView.getWidth()).append('x')
                .append(previewView.getHeight()).append(" s2b=").append(java.util.Arrays.toString(frame.sensorToBuffer))
                .append(" s2v=").append(java.util.Arrays.toString(s2v))
                .append(" b2v=").append(bufferToView == null ? "null" : java.util.Arrays.toString(bufferToView.toValues()));
        FaceGeometry gb = FaceGeometry.from(frame.faces.get(0).mesh);
        if (gb != null) {
            sb.append(" eyesBuf=(").append(Math.round(gb.leftEyeX)).append(',').append(Math.round(gb.leftEyeY))
                    .append(")(").append(Math.round(gb.rightEyeX)).append(',').append(Math.round(gb.rightEyeY)).append(')');
        }
        if (!placed.isEmpty()) {
            FaceGeometry g = placed.get(0);
            sb.append(" eyesView=(").append(Math.round(g.leftEyeX)).append(',').append(Math.round(g.leftEyeY))
                    .append(")(").append(Math.round(g.rightEyeX)).append(',').append(Math.round(g.rightEyeY)).append(')');
        }
        Log.d(TAG, sb.toString());
    }

    private static RectF mapBox(Mat3 m, float[] b) {
        float x0 = m.mapX(b[0], b[1]);
        float y0 = m.mapY(b[0], b[1]);
        float x1 = m.mapX(b[2], b[3]);
        float y1 = m.mapY(b[2], b[3]);
        return new RectF(Math.min(x0, x1), Math.min(y0, y1), Math.max(x0, x1), Math.max(y0, y1));
    }

    /** No result for a while (analysis paused, camera rebinding): drop old faces from the UI. */
    private void clearStaleFaces() {
        latestFaceFrame = null;
        clearFaceUi();
    }

    private void clearFaceUi() {
        tvFaceHint.removeCallbacks(clearStaleFacesRunnable);
        faceEffectOverlay.clear();
        FaceWarpSurfaceProcessor gpu = gpuProcessor;
        if (gpu != null) {
            gpu.setFaceFrame(null);
        }
        if (!capturing) {
            faceOverlay.clear();
            tvFaceHint.setText(hintText(FaceOverlayView.Hint.NO_FACE));
            tvFaceHint.setVisibility(View.VISIBLE);
        }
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
        if (adminPreview && !adminPreviewAuthorized) return;
        if (capturing || composingCollage || imageCapture == null || selectedLayout == null) {
            return;
        }
        capturing = true;
        captureSessionId++;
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
        showCountdownValue(String.valueOf(countdownSeconds));

        if (countdownTimer != null) {
            countdownTimer.cancel();
        }
        countdownTimer = new CountdownTimer(countdownSeconds * 1000L, COUNTDOWN_INTERVAL,
                new CountdownTimer.Callback() {
                    @Override
                    public void onTick(int secondsRemaining) {
                        String value = String.valueOf(Math.max(1, secondsRemaining));
                        if (!value.contentEquals(tvCountdown.getText())) {
                            showCountdownValue(value);
                        }
                    }

                    @Override
                    public void onFinishCountdown() {
                        showCountdownValue("Chụp!");
                        float previewLuminance = samplePreviewLuminance();
                        playCaptureFlash();
                        if (SharedPrefManager.getInstance(CameraActivity.this).isHapticFeedbackEnabled()) {
                            previewView.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                        }
                        captureOneShot(previewLuminance);
                    }
                });
        countdownTimer.start();
    }

    /** Haptic tick, only when the user has haptic feedback enabled in Settings. */
    private void haptic(@NonNull View v, int type) {
        if (SharedPrefManager.getInstance(this).isHapticFeedbackEnabled()) {
            v.performHapticFeedback(type);
        }
    }

    /** Countdown number pops in (scale + fade) on every change. */
    private void showCountdownValue(@NonNull String value) {
        tvCountdown.animate().cancel();
        tvCountdown.setText(value);
        tvCountdown.setTextSize(value.length() > 2 ? 64 : 112);
        tvCountdown.setScaleX(1.45f);
        tvCountdown.setScaleY(1.45f);
        tvCountdown.setAlpha(0f);
        tvCountdown.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(260)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }

    /** Short white flash over the stage when the shutter fires. */
    private void playCaptureFlash() {
        flashView.animate().cancel();
        flashView.setAlpha(0.85f);
        flashView.animate().alpha(0f).setDuration(320).start();
    }

    private float samplePreviewLuminance() {
        Bitmap frame = null;
        try {
            if (previewView.getPreviewStreamState().getValue() != PreviewView.StreamState.STREAMING) return -1f;
            frame = previewView.getBitmap();
            return CaptureBrightness.averageLuminance(frame);
        } catch (RuntimeException | OutOfMemoryError error) {
            Log.w(TAG, "Could not sample the camera preview", error);
            return -1f;
        } finally {
            if (frame != null) frame.recycle();
        }
    }

    private void captureOneShot(float previewLuminance) {
        if (!capturing || imageCapture == null) {
            return;
        }
        final int shotIndex = activeShotIndex;
        final int session = captureSessionId;
        final boolean isFront = currentLensFacing == CameraSelector.LENS_FACING_FRONT;
        final boolean isMirror = SharedPrefManager.getInstance(CameraActivity.this).isMirrorSelfieEnabled();
        final int cellSize = LayoutGeometry.forLayout(selectedLayout).getCellSize();
        // The effect visible when the shutter fires is the one applied to this photo.
        final FaceEffect shotEffect = currentEffect;

        try {
            imageCapture.takePicture(photoExecutor, new ImageCapture.OnImageCapturedCallback() {
                @Override
                public void onCaptureSuccess(@NonNull ImageProxy image) {
                    byte[] bytes = null;
                    Rect cropRect = null;
                    int rotationDegrees = 0;
                    try {
                        cropRect = new Rect(image.getCropRect());
                        rotationDegrees = image.getImageInfo().getRotationDegrees();
                        ByteBuffer buffer = image.getPlanes()[0].getBuffer();
                        bytes = new byte[buffer.remaining()];
                        buffer.get(bytes);
                    } catch (RuntimeException e) {
                        Log.e(TAG, "Reading captured image failed", e);
                        bytes = null;
                    } finally {
                        image.close();
                    }
                    Bitmap shot = null;
                    if (bytes != null && !destroyed && session == captureSessionId) {
                        try {
                            shot = CameraUtils.processCapturedJpeg(
                                    bytes, cropRect, rotationDegrees,
                                    cellSize, cellSize, isFront, isMirror);
                            shot = CaptureBrightness.match(shot, previewLuminance);
                        } catch (Exception | OutOfMemoryError e) {
                            Log.e(TAG, "Decoding captured photo failed", e);
                        }
                    }
                    Bitmap finalShot = applyPhotoEffect(shot, shotEffect);
                    postShotResult(session, shotIndex, finalShot);
                }

                @Override
                public void onError(@NonNull ImageCaptureException exception) {
                    Log.e(TAG, "takePicture failed", exception);
                    runOnUiThread(() -> {
                        if (!capturing || destroyed || isFinishing() || session != captureSessionId) {
                            return;
                        }
                        onCaptureFailed("Chụp ảnh thất bại: " + exception.getMessage());
                    });
                }
            });
        } catch (RejectedExecutionException e) {
            Log.w(TAG, "Photo executor already shut down", e);
        }
    }

    /**
     * Photo executor. Returns the processed photo (and recycles the original) when the effect was
     * applied, otherwise the untouched original. Never returns null for a non-null input.
     */
    private Bitmap applyPhotoEffect(Bitmap shot, FaceEffect effect) {
        if (shot == null || effect == FaceEffect.NONE) {
            return shot;
        }
        PhotoFaceEffectProcessor.Result result = photoEffectProcessor.process(shot, effect, 1f);
        Log.i(TAG, "Photo effect " + effect + ": " + result.status + ", faces=" + result.faces
                + ", " + result.durationMs + " ms" + (result.error != null ? ", error=" + result.error : ""));
        if (result.status == PhotoFaceEffectProcessor.Status.APPLIED && result.bitmap != null) {
            // The original was only read by the processor; nothing else references it.
            shot.recycle();
            return result.bitmap;
        }
        return shot;
    }

    private void postShotResult(int session, int shotIndex, Bitmap finalShot) {
        runOnUiThread(() -> {
            if (!capturing || destroyed || isFinishing() || session != captureSessionId) {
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

    /**
     * Composes the collage and writes the PNG on the photo executor, then opens the Editor.
     * The shots move into the background task; they stay displayed in the cells until the task
     * returns to the main thread, where the views are cleared before the bitmaps are recycled.
     */
    private void finishCaptureSequence() {
        final List<Bitmap> shots = new ArrayList<>(capturedShots);
        capturedShots.clear();
        final LayoutConfig layout = selectedLayout;
        final int session = captureSessionId;
        final String frameId = selectedFrameId;
        final String stickerId = selectedStickerId;
        capturing = false;
        composingCollage = true;
        tvCountdown.setVisibility(View.GONE);

        try {
            photoExecutor.execute(() -> {
                String path = null;
                Bitmap collage = null;
                try {
                    collage = CameraUtils.composeCollage(shots, layout);
                    path = CameraUtils.saveBitmapToCachePng(
                            getApplicationContext(), collage,
                            (adminPreview ? CameraUtils.ADMIN_PREVIEW_PREFIX : "capture_")
                                    + System.currentTimeMillis());
                } catch (Exception | OutOfMemoryError e) {
                    Log.e(TAG, "Collage failed", e);
                } finally {
                    if (collage != null && !collage.isRecycled()) {
                        collage.recycle();
                    }
                }
                final String finalPath = path;
                runOnUiThread(() -> onCollageReady(session, shots, finalPath, layout, frameId, stickerId));
            });
        } catch (RejectedExecutionException e) {
            Log.w(TAG, "Photo executor shut down before collage", e);
            onCollageReady(session, shots, null, layout, frameId, stickerId);
        }
    }

    private void onCollageReady(int session, List<Bitmap> shots, String path, LayoutConfig layout,
                                String frameId, String stickerId) {
        composingCollage = false;
        // Views first, then bitmaps: an ImageView must never draw a recycled bitmap.
        recycleCapturedShots();
        for (Bitmap shot : shots) {
            if (shot != null && !shot.isRecycled()) {
                shot.recycle();
            }
        }
        if (destroyed || isFinishing()) {
            if (adminPreview) CameraUtils.deleteAdminPreviewPhoto(this, path);
            return;
        }
        activeShotIndex = 0;
        setCaptureUiEnabled(true);
        updateActivePreviewCell();
        if (pendingRebind) {
            bindCameraUseCases();
        }
        if (session != captureSessionId || (adminPreview && !adminPreviewAuthorized)) {
            if (adminPreview) CameraUtils.deleteAdminPreviewPhoto(this, path);
            return; // cancelled (e.g. app went to background) while composing
        }
        if (path == null) {
            Toast.makeText(this, "Không thể lưu ảnh vừa chụp.", Toast.LENGTH_LONG).show();
            return;
        }

        Intent intent = new Intent(this, EditorActivity.class);
        intent.putExtra(EditorActivity.EXTRA_IMAGE_PATH, path);
        intent.putExtra(EditorActivity.EXTRA_LAYOUT_CONFIG, layout);
        if (adminPreview) intent.putExtra(EXTRA_ADMIN_PREVIEW, true);
        if (frameId != null) {
            intent.putExtra(EXTRA_SELECTED_FRAME_ID, frameId);
        }
        if (stickerId != null) {
            intent.putExtra(EXTRA_SELECTED_STICKER_ID, stickerId);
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
        captureSessionId++;
        recycleCapturedShots();
        capturing = false;
        activeShotIndex = 0;
        tvCountdown.setVisibility(View.GONE);
        if (composingCollage) {
            // onCollageReady() restores the UI and recycles the shots it owns.
            return;
        }
        setCaptureUiEnabled(true);
        updateActivePreviewCell();
        if (pendingRebind) {
            bindCameraUseCases();
        }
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
        rvLayouts.setAlpha(enabled ? 1f : 0.4f);
        rvLayouts.setEnabled(enabled);

        chipGroupCountdown.setAlpha(enabled ? 1f : 0.5f);
        for (int i = 0; i < chipGroupCountdown.getChildCount(); i++) {
            chipGroupCountdown.getChildAt(i).setEnabled(enabled);
        }
        effectTabs.setAlpha(enabled ? 1f : 0.5f);
        updateEffectChipsAvailability();

        // Keep tracking faces during the countdown when an effect is on, so the preview keeps
        // showing exactly the effect that will be applied to the photo.
        if (faceFrameAnalyzer != null) {
            faceFrameAnalyzer.setEnabled(enabled || currentEffect != FaceEffect.NONE);
        }
        if (!enabled) {
            faceOverlay.clear();
            if (currentEffect == FaceEffect.NONE) {
                faceEffectOverlay.clear();
            }
        }
        int visibility = enabled ? View.VISIBLE : View.GONE;
        faceOverlay.setVisibility(visibility);
        tvFaceHint.setVisibility(visibility);
        if (enabled) {
            tvFaceHint.setText(hintText(FaceOverlayView.Hint.NO_FACE));
        }
    }

    private void navigateBack() {
        if (!adminPreview && "GUEST".equalsIgnoreCase(SharedPrefManager.getInstance(this).getUserRole())) {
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
        destroyed = true;
        super.onDestroy();
        if (countdownTimer != null) {
            countdownTimer.cancel();
        }
        tvCountdown.removeCallbacks(nextShotRunnable);
        tvFaceHint.removeCallbacks(clearStaleFacesRunnable);
        captureSessionId++;
        recycleCapturedShots();
        if (faceFrameAnalyzer != null) {
            faceFrameAnalyzer.dispose();
        }
        if (imageAnalysis != null) {
            imageAnalysis.clearAnalyzer();
        }
        if (cameraProvider != null) {
            cameraProvider.unbindAll();
        }
        if (gpuProcessor != null) {
            gpuProcessor.release();
        }
        final FaceFrameAnalyzer analyzer = faceFrameAnalyzer;
        final FaceLandmarkerEngine engine = liveEngine;
        try {
            // Same single thread as init and analysis → runs after them, never concurrently.
            cameraExecutor.execute(() -> {
                analyzer.releaseResources();
                engine.close();
            });
        } catch (RejectedExecutionException e) {
            Log.w(TAG, "Camera executor already shut down", e);
        }
        cameraExecutor.shutdown();
        final PhotoFaceEffectProcessor processor = photoEffectProcessor;
        try {
            photoExecutor.execute(processor::release);
        } catch (RejectedExecutionException e) {
            Log.w(TAG, "Photo executor already shut down", e);
        }
        photoExecutor.shutdown();
    }
}

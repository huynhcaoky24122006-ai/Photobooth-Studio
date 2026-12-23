package com.example.photoboothstudio.features.editor;

import com.example.photoboothstudio.utils.SystemBars;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
import com.example.photoboothstudio.MainActivity;
import com.example.photoboothstudio.R;
import com.example.photoboothstudio.data.local.SharedPrefManager;
import com.example.photoboothstudio.data.remote.FirebaseAuthHelper;
import com.example.photoboothstudio.data.remote.FirestoreHelper;
import com.example.photoboothstudio.data.repository.ResourceRepository;
import com.example.photoboothstudio.dialogs.CustomAlertDialog;
import com.example.photoboothstudio.features.camera.CameraActivity;
import com.example.photoboothstudio.features.export.ResultActivity;
import com.example.photoboothstudio.models.Frame;
import com.example.photoboothstudio.models.LayoutConfig;
import com.example.photoboothstudio.models.LayoutGeometry;
import com.example.photoboothstudio.models.Sticker;
import com.example.photoboothstudio.models.User;
import com.example.photoboothstudio.utils.CameraUtils;
import com.example.photoboothstudio.utils.ResourceStatusHelper;
import com.example.photoboothstudio.utils.RoleManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;

import java.util.ArrayList;
import java.util.List;

public class EditorActivity extends AppCompatActivity {

    public static final String EXTRA_IMAGE_PATH = "extra_image_path";
    public static final String EXTRA_LAYOUT_CONFIG = "extra_layout_config";
    private static final int MAX_PREVIEW_SIZE = 1600;
    private static final String STATE_FILTER = "state_filter";
    private static final String STATE_FILTER_INTENSITIES = "state_filter_intensities";

    public enum ResourceFilter {
        ALL, FREE, PAID, VIP, OWNED
    }

    private FrameLayout canvasArea;
    private FrameLayout canvasContainer;
    private FrameLayout stickerLayer;
    private ImageView ivPhoto;
    private ImageView ivFrame;

    private RecyclerView rvFrames;
    private HorizontalScrollView scrollStickers;
    private View filterPanel;
    private SeekBar seekIntensity;
    private TextView tvIntensityValue;
    private View intensityRow;
    private HorizontalScrollView scrollResourceFilters;
    private LinearLayout stickerList;
    private LinearLayout filterList;
    private View progressResources;
    private ImageButton btnDeleteSticker;
    private Chip chipFilterAll, chipFilterFree, chipFilterPaid, chipFilterVip, chipFilterOwned;

    private TextView tabFrame;
    private TextView tabSticker;
    private TextView tabFilter;

    private String sourceImagePath;
    private int originalWidth;
    private int originalHeight;
    private Bitmap sourceBitmap;
    private final FilterIntensityState filterState = new FilterIntensityState();
    private ResourceFilter currentResourceFilter = ResourceFilter.ALL;
    private LayoutConfig layoutConfig;

    private User currentUser;
    private boolean userLoaded;
    private boolean adminPreview;
    private boolean adminPreviewAuthorized;
    private View selectedSticker;
    private Frame currentSelectedFrame;
    private Bitmap currentFrameRawBitmap;
    private String pendingFrameId;
    private String pendingStickerId;
    private int loadingResourceBatches;

    private final List<Frame> allFrames = new ArrayList<>();
    private final List<Frame> displayedFrames = new ArrayList<>();
    private final List<Sticker> allStickers = new ArrayList<>();
    private FrameAdapter frameAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        adminPreview = getIntent().getBooleanExtra(CameraActivity.EXTRA_ADMIN_PREVIEW, false);
        SystemBars.enableLight(this);
        setContentView(R.layout.activity_editor);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        initViews();

        sourceImagePath = getIntent().getStringExtra(EXTRA_IMAGE_PATH);
        layoutConfig = (LayoutConfig) getIntent().getSerializableExtra(EXTRA_LAYOUT_CONFIG);
        if (savedInstanceState != null) {
            pendingFrameId = savedInstanceState.getString(CameraActivity.EXTRA_SELECTED_FRAME_ID);
            pendingStickerId = savedInstanceState.getString(CameraActivity.EXTRA_SELECTED_STICKER_ID);
            filterState.restore(savedInstanceState.getString(STATE_FILTER),
                    savedInstanceState.getIntArray(STATE_FILTER_INTENSITIES));
        }
        if (pendingFrameId == null) {
            pendingFrameId = getIntent().getStringExtra(CameraActivity.EXTRA_SELECTED_FRAME_ID);
        }
        if (pendingStickerId == null) {
            pendingStickerId = getIntent().getStringExtra(CameraActivity.EXTRA_SELECTED_STICKER_ID);
        }

        int[] dims = CameraUtils.getImageDimensions(sourceImagePath);
        originalWidth = dims[0];
        originalHeight = dims[1];
        sourceBitmap = CameraUtils.decodeFile(sourceImagePath, MAX_PREVIEW_SIZE);
        if (sourceBitmap == null) {
            Toast.makeText(this, "Không tìm thấy ảnh để chỉnh sửa.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        if (originalWidth <= 0 || originalHeight <= 0) {
            originalWidth = sourceBitmap.getWidth();
            originalHeight = sourceBitmap.getHeight();
        }

        ivPhoto.setImageBitmap(sourceBitmap);
        loadCurrentUser();

        setupCanvasSize();
        setupToolbar();
        setupTabs();
        setupResourceFilters();
        setupFrameList();
        setupStickerList();
        setupFilterList();
        setupIntensitySlider();
        applyCurrentFilter();
        selectTab(0);
        if (adminPreview) {
            RoleManager.requireAdminPreview(this, allowed -> {
                adminPreviewAuthorized = allowed;
                if (allowed) {
                    refreshFilteredLists();
                    tryApplyPendingInventoryFrame();
                    tryApplyPendingInventorySticker();
                }
            });
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (pendingFrameId != null) {
            outState.putString(CameraActivity.EXTRA_SELECTED_FRAME_ID, pendingFrameId);
        } else if (currentSelectedFrame != null && !"frame_none".equals(currentSelectedFrame.getId())) {
            outState.putString(CameraActivity.EXTRA_SELECTED_FRAME_ID, currentSelectedFrame.getId());
        }
        if (pendingStickerId != null) {
            outState.putString(CameraActivity.EXTRA_SELECTED_STICKER_ID, pendingStickerId);
        }
        outState.putString(STATE_FILTER, filterState.getCurrent().name());
        outState.putIntArray(STATE_FILTER_INTENSITIES, filterState.toArray());
    }

    private void initViews() {
        canvasArea = findViewById(R.id.canvasArea);
        canvasContainer = findViewById(R.id.canvasContainer);
        stickerLayer = findViewById(R.id.stickerLayer);
        ivPhoto = findViewById(R.id.ivPhoto);
        ivFrame = findViewById(R.id.ivFrame);

        rvFrames = findViewById(R.id.rvFrames);
        scrollStickers = findViewById(R.id.scrollStickers);
        filterPanel = findViewById(R.id.filterPanel);
        intensityRow = findViewById(R.id.intensityRow);
        seekIntensity = findViewById(R.id.seekIntensity);
        tvIntensityValue = findViewById(R.id.tvIntensityValue);
        scrollResourceFilters = findViewById(R.id.scrollResourceFilters);
        stickerList = findViewById(R.id.stickerList);
        filterList = findViewById(R.id.filterList);
        progressResources = findViewById(R.id.progressResources);

        btnDeleteSticker = findViewById(R.id.btnDeleteSticker);
        if (btnDeleteSticker != null) {
            btnDeleteSticker.setOnClickListener(v -> deleteSelectedSticker());
        }

        chipFilterAll = findViewById(R.id.chipFilterAll);
        chipFilterFree = findViewById(R.id.chipFilterFree);
        chipFilterPaid = findViewById(R.id.chipFilterPaid);
        chipFilterVip = findViewById(R.id.chipFilterVip);
        chipFilterOwned = findViewById(R.id.chipFilterOwned);

        tabFrame = findViewById(R.id.tabFrame);
        tabSticker = findViewById(R.id.tabSticker);
        tabFilter = findViewById(R.id.tabFilter);
    }

    private void setupCanvasSize() {
        canvasArea.addOnLayoutChangeListener(
                (v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
                        layoutCanvas());
        canvasArea.post(this::layoutCanvas);
    }

    private void layoutCanvas() {
        if (sourceBitmap == null) return;
        int maxWidth = canvasArea.getWidth() - canvasArea.getPaddingLeft() - canvasArea.getPaddingRight();
        int maxHeight = canvasArea.getHeight() - canvasArea.getPaddingTop() - canvasArea.getPaddingBottom();
        if (maxWidth <= 0 || maxHeight <= 0) return;

        float ratio = sourceBitmap.getWidth() / (float) sourceBitmap.getHeight();
        int width = maxWidth;
        int height = Math.round(width / ratio);
        if (height > maxHeight) {
            height = maxHeight;
            width = Math.round(height * ratio);
        }

        ViewGroup.LayoutParams params = canvasContainer.getLayoutParams();
        width = Math.max(1, width);
        height = Math.max(1, height);
        if (params.width == width && params.height == height) return;
        params.width = width;
        params.height = height;
        canvasContainer.setLayoutParams(params);
    }

    private void setupToolbar() {
        ImageButton btnBack = findViewById(R.id.btnBack);
        MaterialButton btnDone = findViewById(R.id.btnDone);
        btnBack.setOnClickListener(v -> finish());
        if (adminPreview) {
            TextView title = findViewById(R.id.editorTitle);
            title.setText("Xem thử ảnh");
            findViewById(R.id.adminEditorPreviewNotice).setVisibility(View.VISIBLE);
            if (chipFilterOwned != null) chipFilterOwned.setVisibility(View.GONE);
            btnDone.setText("Chụp lại");
            btnDone.setOnClickListener(v -> finish());
        } else btnDone.setOnClickListener(v -> exportImage());
    }

    private void setupTabs() {
        tabFrame.setOnClickListener(v -> selectTab(0));
        tabSticker.setOnClickListener(v -> selectTab(1));
        tabFilter.setOnClickListener(v -> selectTab(2));
    }

    private void selectTab(int index) {
        rvFrames.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
        scrollStickers.setVisibility(index == 1 ? View.VISIBLE : View.GONE);
        filterPanel.setVisibility(index == 2 ? View.VISIBLE : View.GONE);
        if (index == 2) {
            scrollResourceFilters.setVisibility(View.GONE);
        } else {
            scrollResourceFilters.setVisibility(View.VISIBLE);
        }

        updateTabStyle(tabFrame, index == 0);
        updateTabStyle(tabSticker, index == 1);
        updateTabStyle(tabFilter, index == 2);
    }

    private void updateTabStyle(TextView tab, boolean selected) {
        tab.setBackgroundResource(selected ? R.drawable.bg_editor_tab_selected : R.drawable.bg_editor_tab_unselected);
        tab.setTextColor(ContextCompat.getColor(this,
                selected ? R.color.ds_on_accent : R.color.ds_ink_secondary));
        tab.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
    }

    // ================= Bộ lọc tài nguyên (All, Free, Paid, VIP, Owned) =================

    private void setupResourceFilters() {
        if (chipFilterAll != null) chipFilterAll.setOnClickListener(v -> applyResourceFilter(ResourceFilter.ALL));
        if (chipFilterFree != null) chipFilterFree.setOnClickListener(v -> applyResourceFilter(ResourceFilter.FREE));
        if (chipFilterPaid != null) chipFilterPaid.setOnClickListener(v -> applyResourceFilter(ResourceFilter.PAID));
        if (chipFilterVip != null) chipFilterVip.setOnClickListener(v -> applyResourceFilter(ResourceFilter.VIP));
        if (chipFilterOwned != null) chipFilterOwned.setOnClickListener(v -> applyResourceFilter(ResourceFilter.OWNED));
        if (chipFilterAll != null) chipFilterAll.setChecked(true);
    }

    private void applyResourceFilter(ResourceFilter filter) {
        currentResourceFilter = filter;
        refreshFilteredLists();
    }

    private void refreshFilteredLists() {
        displayedFrames.clear();
        displayedFrames.add(new Frame("frame_none", "Bỏ khung", "", false, 0, ""));
        List<String> ownedFrames = currentUser != null && currentUser.getUnlockedFrameIds() != null
                ? currentUser.getUnlockedFrameIds() : new ArrayList<>();
        String currentLayoutId = layoutConfig != null ? layoutConfig.getId() : "layout_1x1";

        for (Frame f : allFrames) {
            if ("frame_none".equals(f.getId())) continue;
            if (matchesFilter(f.isVIP(), f.getPriceInCoins(), f.getId(), ownedFrames)
                    && matchesLayout(f.getTargetLayout(), currentLayoutId)) {
                displayedFrames.add(f);
            }
        }
        if (frameAdapter != null) {
            frameAdapter.notifyDataSetChanged();
        }

        List<String> ownedStickers = currentUser != null && currentUser.getUnlockedStickerIds() != null
                ? currentUser.getUnlockedStickerIds() : new ArrayList<>();
        List<Sticker> filteredStickers = new ArrayList<>();
        for (Sticker s : allStickers) {
            if (matchesFilter(s.isVIP(), s.getPriceInCoins(), s.getId(), ownedStickers)) {
                filteredStickers.add(s);
            }
        }
        populateStickers(filteredStickers);
    }

    private boolean matchesLayout(String targetLayout, String currentLayoutId) {
        return FrameTemplateValidator.matchesLayout(targetLayout, currentLayoutId);
    }

    private boolean matchesFilter(boolean isVip, int price, String id, List<String> ownedIds) {
        ResourceStatusHelper.Status status = ResourceStatusHelper.getStatus(id, isVip, price, ownedIds);
        switch (currentResourceFilter) {
            case FREE:
                return status == ResourceStatusHelper.Status.FREE;
            case PAID:
                return status == ResourceStatusHelper.Status.NOT_PURCHASED;
            case VIP:
                return status == ResourceStatusHelper.Status.VIP;
            case OWNED:
                return status == ResourceStatusHelper.Status.OWNED;
            case ALL:
            default:
                return true;
        }
    }

    // ================= Khung ảnh =================

    private void setupFrameList() {
        beginResourcesLoading();
        frameAdapter = new FrameAdapter(
                displayedFrames,
                this::applyFrameWithPermission,
                frame -> !"frame_none".equals(frame.getId()) && !canUseResource(frame.isVIP(),
                        frame.getPriceInCoins(),
                        currentUser != null && currentUser.getUnlockedFrameIds() != null
                                ? currentUser.getUnlockedFrameIds() : new ArrayList<>(), frame.getId()),
                frame -> ResourceStatusHelper.getStatus(
                        frame.getId(),
                        frame.isVIP(),
                        frame.getPriceInCoins(),
                        currentUser != null ? currentUser.getUnlockedFrameIds() : null));
        rvFrames.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvFrames.setAdapter(frameAdapter);

        ResourceRepository.getInstance(this).getFrames(new ResourceRepository.ResourceCallback<List<Frame>>() {
            @Override public void onCacheLoaded(List<Frame> cachedFrames) {
                if (isFinishing() || isDestroyed()) return;
                allFrames.clear();
                allFrames.addAll(cachedFrames);
                refreshFilteredLists();
                tryApplyPendingInventoryFrame();
            }

            @Override public void onRemoteUpdated(List<Frame> remoteFrames) {
                if (isFinishing() || isDestroyed()) return;
                allFrames.clear();
                allFrames.addAll(remoteFrames);
                refreshFilteredLists();
                tryApplyPendingInventoryFrame();
                finishResourcesLoading();
            }

            @Override public void onRefreshError(String message) {
                if (isFinishing() || isDestroyed()) return;
                finishResourcesLoading();
            }

            @Override public void onPersistenceError(String message) {
                if (isFinishing() || isDestroyed()) return;
            }

            @Override public void onError(@NonNull String message) {
                if (isFinishing() || isDestroyed()) return;
                finishResourcesLoading();
                Toast.makeText(EditorActivity.this, "Không tải được khung: " + message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void applyFrameWithPermission(Frame frame) {
        if ("frame_none".equals(frame.getId()) || TextUtils.isEmpty(frame.getImageUrl())) {
            currentSelectedFrame = null;
            currentFrameRawBitmap = null;
            ivFrame.setImageDrawable(null);
            ivFrame.setVisibility(View.GONE);
            return;
        }
        if (!canUseResource(frame.isVIP(),
                frame.getPriceInCoins(),
                currentUser != null && currentUser.getUnlockedFrameIds() != null
                        ? currentUser.getUnlockedFrameIds() : new ArrayList<>(), frame.getId())) {
            showResourceLocked(frame.isVIP(), frame.getPriceInCoins());
            return;
        }
        applyFrame(frame);
    }

    private void applyFrame(Frame frame) {
        if (frame == null || TextUtils.isEmpty(frame.getImageUrl())) {
            currentSelectedFrame = null;
            currentFrameRawBitmap = null;
            ivFrame.setImageDrawable(null);
            ivFrame.setVisibility(View.GONE);
            return;
        }

        Object model;
        if (frame.getImageUrl().startsWith("http://") || frame.getImageUrl().startsWith("https://")) {
            model = frame.getImageUrl();
        } else {
            int resId = resolveDrawable(frame.getImageUrl());
            if (resId == 0) {
                ivFrame.setImageDrawable(null);
                ivFrame.setVisibility(View.GONE);
                return;
            }
            model = resId;
        }

        Glide.with(this)
                .asBitmap()
                .load(model)
                .into(new CustomTarget<Bitmap>() {
                    @Override
                    public void onResourceReady(@NonNull Bitmap resource, @Nullable Transition<? super Bitmap> transition) {
                        if (isFinishing() || isDestroyed()) return;
                        String currentLayoutId = layoutConfig != null ? layoutConfig.getId() : LayoutGeometry.LAYOUT_1X1;
                        FrameTemplateValidator.ValidationResult validation =
                                FrameTemplateValidator.validate(frame, resource, currentLayoutId);
                        if (!validation.isValid()) {
                            CustomAlertDialog.showWarning(EditorActivity.this,
                                    "Frame không tương thích", validation.getSummaryMessage());
                            return;
                        }
                        if (validation.hasWarnings()) {
                            Toast.makeText(EditorActivity.this,
                                    validation.getSummaryMessage(), Toast.LENGTH_LONG).show();
                        }
                        currentSelectedFrame = frame;
                        currentFrameRawBitmap = resource;
                        renderCompositeFrame(frame, resource);
                    }

                    @Override
                    public void onLoadCleared(@Nullable Drawable placeholder) {
                    }
                });
    }

    private void renderCompositeFrame(@NonNull Frame frame, @NonNull Bitmap frameBitmap) {
        if (sourceBitmap == null) {
            ivFrame.setImageBitmap(frameBitmap);
            ivFrame.setVisibility(View.VISIBLE);
            return;
        }

        int bitmapW = sourceBitmap.getWidth();
        int bitmapH = sourceBitmap.getHeight();

        Bitmap composite = Bitmap.createBitmap(bitmapW, bitmapH, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(composite);
        drawFrameToCanvas(canvas, frame, frameBitmap, bitmapW, bitmapH);

        ivFrame.setImageBitmap(composite);
        ivFrame.setVisibility(View.VISIBLE);
    }

    private void drawFrameToCanvas(@NonNull Canvas canvas,
                                   @NonNull Frame frame,
                                   @NonNull Bitmap frameBitmap,
                                   int canvasW,
                                   int canvasH) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        if (FrameTemplateValidator.isFullCanvasTemplate(frame)) {
            RectF fullRect = new RectF(0, 0, canvasW, canvasH);
            canvas.drawBitmap(frameBitmap, null, fullRect, paint);
            return;
        }

        LayoutGeometry geometry = LayoutGeometry.forLayout(layoutConfig);
        List<RectF> cellRects = geometry.getCellRects();
        float scaleX = canvasW / (float) geometry.getCanvasWidth();
        float scaleY = canvasH / (float) geometry.getCanvasHeight();

        for (RectF cellRect : cellRects) {
            RectF scaledRect = new RectF(
                    cellRect.left * scaleX,
                    cellRect.top * scaleY,
                    cellRect.right * scaleX,
                    cellRect.bottom * scaleY);
            canvas.drawBitmap(frameBitmap, null, scaledRect, paint);
        }
    }

    // ================= Sticker & Xóa Sticker =================

    private void selectSticker(View sticker) {
        selectedSticker = sticker;
        if (selectedSticker != null) {
            selectedSticker.bringToFront();
            if (btnDeleteSticker != null) {
                btnDeleteSticker.setVisibility(View.VISIBLE);
                btnDeleteSticker.setEnabled(true);
            }
        }
    }

    private void deleteSelectedSticker() {
        if (selectedSticker != null) {
            stickerLayer.removeView(selectedSticker);
            selectedSticker = null;
            if (btnDeleteSticker != null) {
                btnDeleteSticker.setVisibility(View.GONE);
            }
        }
    }

    private void setupStickerList() {
        beginResourcesLoading();
        stickerList.removeAllViews();
        ResourceRepository.getInstance(this).getStickers(new ResourceRepository.ResourceCallback<List<Sticker>>() {
            @Override public void onCacheLoaded(List<Sticker> stickers) {
                if (isFinishing() || isDestroyed()) return;
                allStickers.clear();
                allStickers.addAll(stickers);
                refreshFilteredLists();
                tryApplyPendingInventorySticker();
            }

            @Override public void onRemoteUpdated(List<Sticker> stickers) {
                if (isFinishing() || isDestroyed()) return;
                allStickers.clear();
                allStickers.addAll(stickers);
                refreshFilteredLists();
                tryApplyPendingInventorySticker();
                finishResourcesLoading();
            }

            @Override public void onRefreshError(String message) {
                if (isFinishing() || isDestroyed()) return;
                finishResourcesLoading();
            }

            @Override public void onPersistenceError(String message) {
                if (isFinishing() || isDestroyed()) return;
            }

            @Override public void onError(@NonNull String message) {
                if (isFinishing() || isDestroyed()) return;
                finishResourcesLoading();
                Toast.makeText(EditorActivity.this, "Không tải được sticker: " + message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void populateStickers(List<Sticker> stickers) {
        stickerList.removeAllViews();
        List<String> ownedIds = currentUser != null && currentUser.getUnlockedStickerIds() != null
                ? currentUser.getUnlockedStickerIds() : new ArrayList<>();

        for (Sticker sticker : stickers) {
            FrameLayout thumbnailRoot = new FrameLayout(EditorActivity.this);
            int size = dp(70);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
            params.setMargins(dp(6), 0, dp(6), 0);
            thumbnailRoot.setLayoutParams(params);

            ImageView thumbnail = new ImageView(EditorActivity.this);
            FrameLayout.LayoutParams imageParams = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT);
            thumbnail.setLayoutParams(imageParams);
            thumbnail.setPadding(dp(8), dp(8), dp(8), dp(8));
            thumbnail.setBackgroundColor(Color.parseColor("#F2F2F2"));
            thumbnail.setContentDescription(sticker.getName());

            TextView vipBadge = new TextView(EditorActivity.this);
            FrameLayout.LayoutParams vipParams = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.START);
            vipParams.setMargins(dp(4), dp(4), 0, 0);
            vipBadge.setLayoutParams(vipParams);
            vipBadge.setText("VIP");
            vipBadge.setTextSize(10);
            vipBadge.setTypeface(null, Typeface.BOLD);
            vipBadge.setTextColor(ContextCompat.getColor(EditorActivity.this, R.color.vip_gold));
            vipBadge.setBackgroundResource(R.drawable.bg_badge_role);
            vipBadge.setPadding(dp(6), dp(2), dp(6), dp(2));
            vipBadge.setVisibility(sticker.isVIP() ? View.VISIBLE : View.GONE);

            ImageView ivLock = new ImageView(EditorActivity.this);
            FrameLayout.LayoutParams lockParams = new FrameLayout.LayoutParams(
                    dp(16), dp(16), Gravity.TOP | Gravity.END);
            lockParams.setMargins(0, dp(4), dp(4), 0);
            ivLock.setLayoutParams(lockParams);
            ivLock.setImageResource(android.R.drawable.ic_lock_lock);
            ivLock.setColorFilter(ContextCompat.getColor(EditorActivity.this, R.color.deep_teal));
            boolean locked = !canUseResource(sticker.isVIP(),
                    sticker.getPriceInCoins(),
                    ownedIds, sticker.getId());
            ivLock.setVisibility(locked ? View.VISIBLE : View.GONE);

            Object model = sticker.getImageUrl();
            if (model instanceof String && !((String) model).startsWith("http")) {
                int resId = resolveDrawable((String) model);
                if (resId != 0) thumbnail.setImageResource(resId);
            } else {
                Glide.with(EditorActivity.this).load(model).placeholder(R.drawable.ic_frame_none).into(thumbnail);
            }
            thumbnailRoot.addView(thumbnail);
            thumbnailRoot.addView(vipBadge);
            thumbnailRoot.addView(ivLock);
            thumbnailRoot.setOnClickListener(v -> addStickerWithPermission(sticker));
            stickerList.addView(thumbnailRoot);
        }
    }

    private void addStickerWithPermission(Sticker sticker) {
        if (!canUseResource(sticker.isVIP(),
                sticker.getPriceInCoins(),
                currentUser != null && currentUser.getUnlockedStickerIds() != null
                        ? currentUser.getUnlockedStickerIds() : new ArrayList<>(), sticker.getId())) {
            showResourceLocked(sticker.isVIP(), sticker.getPriceInCoins());
            return;
        }
        addSticker(sticker.getImageUrl());
    }

    private void addSticker(String imageUrl) {
        ImageView sticker = new ImageView(this);
        int size = dp(110);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(size, size);
        params.gravity = Gravity.CENTER;
        sticker.setLayoutParams(params);
        sticker.setElevation(dp(4));
        sticker.setContentDescription("Sticker động");
        if (imageUrl != null && (imageUrl.startsWith("http://") || imageUrl.startsWith("https://"))) {
            Glide.with(this).load(imageUrl).into(sticker);
        } else {
            int resId = resolveDrawable(imageUrl);
            if (resId != 0) sticker.setImageResource(resId);
        }
        sticker.setOnTouchListener(new StickerTouchListener(sticker, this::selectSticker));
        stickerLayer.addView(sticker);
        selectSticker(sticker);
    }

    private boolean canUseResource(boolean isVipResource, int priceInCoins, List<String> ownedIds, String resourceId) {
        if (adminPreview) return adminPreviewAuthorized;
        return ResourceStatusHelper.canUse(resourceId, isVipResource, priceInCoins, ownedIds, currentUser);
    }

    private void tryApplyPendingInventoryFrame() {
        if (pendingFrameId == null || !userLoaded || allFrames.isEmpty()
                || (adminPreview && !adminPreviewAuthorized)) {
            return;
        }
        String targetId = pendingFrameId;
        Frame found = null;
        for (Frame f : allFrames) {
            if (targetId.equals(f.getId())) {
                found = f;
                break;
            }
        }
        if (found == null) {
            return;
        }
        pendingFrameId = null;

        List<String> owned = currentUser != null && currentUser.getUnlockedFrameIds() != null
                ? currentUser.getUnlockedFrameIds() : new ArrayList<>();
        if (!canUseResource(found.isVIP(), found.getPriceInCoins(), owned, found.getId())) {
            Toast.makeText(this, "Bạn không có quyền sử dụng Frame này.", Toast.LENGTH_SHORT).show();
            return;
        }
        String currentLayoutId = layoutConfig != null ? layoutConfig.getId() : LayoutGeometry.LAYOUT_1X1;
        if (!matchesLayout(found.getTargetLayout(), currentLayoutId)) {
            Toast.makeText(this, "Frame này chỉ hỗ trợ bố cục " + found.getTargetLayout()
                    + ", không tương thích với " + currentLayoutId + ".", Toast.LENGTH_LONG).show();
            return;
        }
        if (frameAdapter != null) {
            frameAdapter.selectFrameById(found.getId());
        }
        applyFrame(found);
    }

    private void tryApplyPendingInventorySticker() {
        if (pendingStickerId == null || !userLoaded || allStickers.isEmpty()
                || (adminPreview && !adminPreviewAuthorized)) {
            return;
        }
        String targetId = pendingStickerId;
        Sticker found = null;
        for (Sticker s : allStickers) {
            if (targetId.equals(s.getId())) {
                found = s;
                break;
            }
        }
        if (found == null) {
            return;
        }
        pendingStickerId = null;

        List<String> owned = currentUser != null && currentUser.getUnlockedStickerIds() != null
                ? currentUser.getUnlockedStickerIds() : new ArrayList<>();
        if (!canUseResource(found.isVIP(), found.getPriceInCoins(), owned, found.getId())) {
            Toast.makeText(this, "Bạn không có quyền sử dụng Sticker này.", Toast.LENGTH_SHORT).show();
            return;
        }
        addSticker(found.getImageUrl());
    }

    private void showResourceLocked(boolean isVip, int priceInCoins) {
        if (adminPreview) return;
        String msg;
        if (isVip && (currentUser == null || !currentUser.isVIP())) {
            msg = "Mục này dành riêng cho thành viên VIP.";
        } else if (!isVip && priceInCoins > 0) {
            msg = "Mở khóa mục này với " + priceInCoins + " Xu trong Cửa hàng.";
        } else {
            msg = "Yêu cầu VIP hoặc mở khóa trong Shop.";
        }

        CustomAlertDialog.showConfirm(this, "Chưa mở khóa", msg,
                "Mở Shop", () -> {
                    Intent intent = new Intent(this, MainActivity.class);
                    intent.putExtra(MainActivity.EXTRA_INITIAL_TAB, MainActivity.TAB_SHOP);
                    intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    startActivity(intent);
                });
    }

    // ================= Bộ lọc =================

    private void setupFilterList() {
        for (FilterProcessor.FilterType type : FilterProcessor.FilterType.values()) {
            Chip chip = new Chip(this);
            chip.setText(type.getDisplayName());
            chip.setCheckable(true);
            chip.setChecked(type == filterState.getCurrent());
            chip.setTag(type);
            chip.setOnClickListener(v -> {
                filterState.select(type);
                applyCurrentFilter();
                updateFilterChips();
                syncIntensityControls();
            });

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.setMargins(dp(4), 0, dp(4), 0);
            chip.setLayoutParams(params);
            filterList.addView(chip);
        }
    }

    private void updateFilterChips() {
        for (int i = 0; i < filterList.getChildCount(); i++) {
            View child = filterList.getChildAt(i);
            if (child instanceof Chip) {
                Chip chip = (Chip) child;
                chip.setChecked(filterState.getCurrent().equals(chip.getTag()));
            }
        }
    }

    private void setupIntensitySlider() {
        seekIntensity.setMax(FilterProcessor.MAX_INTENSITY);
        seekIntensity.setMin(FilterProcessor.MIN_INTENSITY);
        seekIntensity.setKeyProgressIncrement(1);
        seekIntensity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                tvIntensityValue.setText(String.valueOf(progress));
                if (!fromUser || !filterState.getCurrent().supportsIntensity()) {
                    return;
                }
                filterState.setCurrentIntensity(progress);
                applyCurrentFilter();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        syncIntensityControls();
    }

    private void syncIntensityControls() {
        boolean enabled = filterState.getCurrent().supportsIntensity();
        int value = filterState.getCurrentIntensity();
        seekIntensity.setEnabled(enabled);
        intensityRow.setAlpha(enabled ? 1f : 0.45f);
        seekIntensity.setProgress(value);
        tvIntensityValue.setText(String.valueOf(value));
    }

    private void applyCurrentFilter() {
        FilterProcessor.applyTo(ivPhoto, filterState.getCurrent(), filterState.getCurrentIntensity());
    }

    // ================= Xuất ảnh =================

    private void exportImage() {
        if (adminPreview || sourceBitmap == null) {
            return;
        }

        int viewWidth = canvasContainer.getWidth();
        int viewHeight = canvasContainer.getHeight();
        if (viewWidth <= 0 || viewHeight <= 0) {
            Toast.makeText(this, "Vùng ảnh chưa sẵn sàng, vui lòng thử lại.", Toast.LENGTH_SHORT).show();
            return;
        }

        Bitmap originalBitmap = CameraUtils.decodeFile(sourceImagePath, 0);
        if (originalBitmap == null) {
            originalBitmap = sourceBitmap;
        }

        int outW = originalBitmap.getWidth();
        int outH = originalBitmap.getHeight();
        Bitmap output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        canvas.drawColor(Color.WHITE);

        Paint photoPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        photoPaint.setColorFilter(FilterProcessor.buildColorFilter(
                filterState.getCurrent(), filterState.getCurrentIntensity()));
        canvas.drawBitmap(originalBitmap, null, new RectF(0, 0, outW, outH), photoPaint);
        if (originalBitmap != sourceBitmap && !originalBitmap.isRecycled()) {
            originalBitmap.recycle();
        }

        if (currentSelectedFrame != null && currentFrameRawBitmap != null && !currentFrameRawBitmap.isRecycled()) {
            drawFrameToCanvas(canvas, currentSelectedFrame, currentFrameRawBitmap, outW, outH);
        }

        canvas.save();
        canvas.scale(outW / (float) viewWidth, outH / (float) viewHeight);
        stickerLayer.draw(canvas);
        canvas.restore();

        int quality = SharedPrefManager.getInstance(this).getOutputQuality();
        String path = CameraUtils.saveBitmapToCacheJpeg(
                this, output, "edited_" + System.currentTimeMillis(), quality);
        output.recycle();

        if (path == null) {
            Toast.makeText(this, "Không thể lưu ảnh đã chỉnh sửa.", Toast.LENGTH_LONG).show();
            return;
        }

        Intent intent = new Intent(this, ResultActivity.class);
        intent.putExtra(ResultActivity.EXTRA_IMAGE_PATH, path);
        startActivity(intent);
        finish();
    }

    // ================= Tiện ích =================

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void beginResourcesLoading() {
        loadingResourceBatches++;
        if (progressResources != null) {
            progressResources.setVisibility(View.VISIBLE);
        }
    }

    private void finishResourcesLoading() {
        loadingResourceBatches = Math.max(0, loadingResourceBatches - 1);
        if (progressResources != null && loadingResourceBatches == 0) {
            progressResources.setVisibility(View.GONE);
        }
    }

    private int resolveDrawable(String name) {
        if (TextUtils.isEmpty(name)) {
            return 0;
        }
        return getResources().getIdentifier(name, "drawable", getPackageName());
    }

    // ================= Load User =================

    private void loadCurrentUser() {
        String uid = FirebaseAuthHelper.getInstance().getCurrentUid();
        if (uid == null) {
            currentUser = null;
            userLoaded = true;
            tryApplyPendingInventoryFrame();
            tryApplyPendingInventorySticker();
            return;
        }
        FirestoreHelper.getInstance().getUser(uid, new FirestoreHelper.FirestoreCallback<User>() {
            @Override public void onSuccess(User user) {
                if (isFinishing() || isDestroyed()) return;
                currentUser = user;
                userLoaded = true;
                refreshFilteredLists();
                tryApplyPendingInventoryFrame();
                tryApplyPendingInventorySticker();
            }
            @Override public void onError(@NonNull String message) {
                if (isFinishing() || isDestroyed()) return;
                currentUser = null;
                userLoaded = true;
                tryApplyPendingInventoryFrame();
                tryApplyPendingInventorySticker();
            }
        });
    }

    @Override protected void onDestroy() {
        if (adminPreview && isFinishing()) {
            CameraUtils.deleteAdminPreviewPhoto(this, sourceImagePath);
        }
        super.onDestroy();
    }
}

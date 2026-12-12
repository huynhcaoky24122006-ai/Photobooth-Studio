package com.example.photoboothstudio.features.editor;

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
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.activity.EdgeToEdge;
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
import com.example.photoboothstudio.data.remote.FirebaseAuthHelper;
import com.example.photoboothstudio.data.remote.FirestoreHelper;
import com.example.photoboothstudio.data.repository.ResourceRepository;
import com.example.photoboothstudio.dialogs.CustomAlertDialog;
import com.example.photoboothstudio.features.export.ResultActivity;
import com.example.photoboothstudio.models.Frame;
import com.example.photoboothstudio.models.LayoutConfig;
import com.example.photoboothstudio.models.Sticker;
import com.example.photoboothstudio.models.User;
import com.example.photoboothstudio.utils.CameraUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;

import java.util.ArrayList;
import java.util.List;

/**
 * EditorActivity - chỉnh sửa ảnh sau khi chụp: chọn khung, dán sticker,
 * kéo/xoay/phóng to sticker và áp dụng bộ lọc màu.
 * Hỗ trợ phủ Frame từng ô ảnh (per-cell overlay) cho "ALL" và trùm toàn canvas cho Frame riêng.
 */
public class EditorActivity extends AppCompatActivity {

    public static final String EXTRA_IMAGE_PATH = "extra_image_path";
    public static final String EXTRA_LAYOUT_CONFIG = "extra_layout_config";

    public enum ResourceFilter {
        ALL, FREE, VIP, OWNED
    }

    private FrameLayout canvasArea;
    private FrameLayout canvasContainer;
    private FrameLayout stickerLayer;
    private ImageView ivPhoto;
    private ImageView ivFrame;

    private RecyclerView rvFrames;
    private HorizontalScrollView scrollStickers;
    private HorizontalScrollView scrollFilters;
    private HorizontalScrollView scrollResourceFilters;
    private LinearLayout stickerList;
    private LinearLayout filterList;
    private View progressResources;
    private ImageButton btnDeleteSticker;
    private Chip chipFilterAll, chipFilterFree, chipFilterVip, chipFilterOwned;

    private TextView tabFrame;
    private TextView tabSticker;
    private TextView tabFilter;

    private Bitmap sourceBitmap;
    private FilterProcessor.FilterType currentFilter = FilterProcessor.FilterType.NONE;
    private ResourceFilter currentResourceFilter = ResourceFilter.ALL;
    private LayoutConfig layoutConfig;

    private User currentUser;
    private View selectedSticker;
    private Frame currentSelectedFrame;
    private int loadingResourceBatches;

    private final List<Frame> allFrames = new ArrayList<>();
    private final List<Frame> displayedFrames = new ArrayList<>();
    private final List<Sticker> allStickers = new ArrayList<>();
    private FrameAdapter frameAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_editor);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        initViews();

        String imagePath = getIntent().getStringExtra(EXTRA_IMAGE_PATH);
        layoutConfig = (LayoutConfig) getIntent().getSerializableExtra(EXTRA_LAYOUT_CONFIG);

        sourceBitmap = CameraUtils.decodeFile(imagePath);
        if (sourceBitmap == null) {
            Toast.makeText(this, "Không tìm thấy ảnh để chỉnh sửa.", Toast.LENGTH_LONG).show();
            finish();
            return;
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
        selectTab(0);
    }

    private void initViews() {
        canvasArea = findViewById(R.id.canvasArea);
        canvasContainer = findViewById(R.id.canvasContainer);
        stickerLayer = findViewById(R.id.stickerLayer);
        ivPhoto = findViewById(R.id.ivPhoto);
        ivFrame = findViewById(R.id.ivFrame);

        rvFrames = findViewById(R.id.rvFrames);
        scrollStickers = findViewById(R.id.scrollStickers);
        scrollFilters = findViewById(R.id.scrollFilters);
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
        if (sourceBitmap == null) {
            return;
        }
        int maxWidth = canvasArea.getWidth()
                - canvasArea.getPaddingLeft() - canvasArea.getPaddingRight();
        int maxHeight = canvasArea.getHeight()
                - canvasArea.getPaddingTop() - canvasArea.getPaddingBottom();
        if (maxWidth <= 0 || maxHeight <= 0) {
            return;
        }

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
        btnDone.setOnClickListener(v -> exportImage());
    }

    private void setupTabs() {
        tabFrame.setOnClickListener(v -> selectTab(0));
        tabSticker.setOnClickListener(v -> selectTab(1));
        tabFilter.setOnClickListener(v -> selectTab(2));
    }

    private void selectTab(int index) {
        rvFrames.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
        scrollStickers.setVisibility(index == 1 ? View.VISIBLE : View.GONE);
        scrollFilters.setVisibility(index == 2 ? View.VISIBLE : View.GONE);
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
                selected ? R.color.coral_pink : R.color.gray_dark));
        tab.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
    }

    // ================= Bộ lọc tài nguyên (All, Free, VIP, Owned) =================

    private void setupResourceFilters() {
        chipFilterAll.setOnClickListener(v -> applyResourceFilter(ResourceFilter.ALL));
        chipFilterFree.setOnClickListener(v -> applyResourceFilter(ResourceFilter.FREE));
        chipFilterVip.setOnClickListener(v -> applyResourceFilter(ResourceFilter.VIP));
        chipFilterOwned.setOnClickListener(v -> applyResourceFilter(ResourceFilter.OWNED));
        chipFilterAll.setChecked(true);
    }

    private void applyResourceFilter(ResourceFilter filter) {
        currentResourceFilter = filter;
        refreshFilteredLists();
    }

    private void refreshFilteredLists() {
        // Filter Frames by Access Permission & Matching Layout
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

        // Filter Stickers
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
        if (currentLayoutId == null || currentLayoutId.trim().isEmpty()) {
            return true;
        }

        String curLayout = currentLayoutId.trim();
        String tgtLayout = targetLayout != null ? targetLayout.trim() : "ALL";

        // Đối với Strip 3: Chỉ cho phép các Khung thiết kế riêng cho Strip 3 (targetLayout = "layout_strip3")
        if ("layout_strip3".equalsIgnoreCase(curLayout)) {
            return "layout_strip3".equalsIgnoreCase(tgtLayout);
        }

        // Đối với các bố cục khác (1x1, 2x2): Cho phép khung dùng chung "ALL" hoặc khung khớp với bố cục hiện tại
        if ("ALL".equalsIgnoreCase(tgtLayout)) {
            return true;
        }
        return tgtLayout.equalsIgnoreCase(curLayout);
    }

    private boolean matchesFilter(boolean isVip, int price, String id, List<String> ownedIds) {
        switch (currentResourceFilter) {
            case FREE:
                return !isVip && price <= 0;
            case VIP:
                return isVip;
            case OWNED:
                return ownedIds.contains(id);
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
                                ? currentUser.getUnlockedFrameIds() : new ArrayList<>(), frame.getId()));
        rvFrames.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvFrames.setAdapter(frameAdapter);

        ResourceRepository.getInstance(this).getFrames(new ResourceRepository.ResourceCallback<List<Frame>>() {
            @Override public void onCacheLoaded(List<Frame> cachedFrames) {
                if (isFinishing() || isDestroyed()) return;
                allFrames.clear();
                allFrames.addAll(cachedFrames);
                refreshFilteredLists();
            }

            @Override public void onRemoteUpdated(List<Frame> remoteFrames) {
                if (isFinishing() || isDestroyed()) return;
                allFrames.clear();
                allFrames.addAll(remoteFrames);
                refreshFilteredLists();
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
            ivFrame.setImageDrawable(null);
            ivFrame.setVisibility(View.GONE);
            return;
        }
        if (!canUseResource(frame.isVIP(),
                frame.getPriceInCoins(),
                currentUser != null && currentUser.getUnlockedFrameIds() != null
                        ? currentUser.getUnlockedFrameIds() : new ArrayList<>(), frame.getId())) {
            showResourceLocked("Frame này yêu cầu VIP hoặc mở khóa trong Shop.");
            return;
        }
        applyFrame(frame);
    }

    private void applyFrame(Frame frame) {
        currentSelectedFrame = frame;
        if (frame == null || TextUtils.isEmpty(frame.getImageUrl())) {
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
                        renderCompositeFrame(resource);
                    }

                    @Override
                    public void onLoadCleared(@Nullable Drawable placeholder) {
                    }
                });
    }

    private void renderCompositeFrame(@NonNull Bitmap frameBitmap) {
        if (sourceBitmap == null) {
            ivFrame.setImageBitmap(frameBitmap);
            ivFrame.setVisibility(View.VISIBLE);
            return;
        }

        int bitmapW = sourceBitmap.getWidth();
        int bitmapH = sourceBitmap.getHeight();

        String targetLayout = currentSelectedFrame != null ? currentSelectedFrame.getTargetLayout() : "ALL";

        // Nếu là khung dành riêng cho bố cục cụ thể (layout_strip3, layout_2x2, layout_1x1): phủ trùm toàn bộ canvas!
        if (!"ALL".equalsIgnoreCase(targetLayout)) {
            Bitmap fullOverlay = Bitmap.createBitmap(bitmapW, bitmapH, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(fullOverlay);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            RectF fullRect = new RectF(0, 0, bitmapW, bitmapH);
            canvas.drawBitmap(frameBitmap, null, fullRect, paint);

            ivFrame.setImageBitmap(fullOverlay);
            ivFrame.setVisibility(View.VISIBLE);
            return;
        }

        // Nếu là khung dùng chung "ALL": phủ từng ô nhỏ (Per-Cell Overlay) cho cả 1x1, 2x2 và Strip 3!
        int rows = layoutConfig != null ? Math.max(1, layoutConfig.getRows()) : 1;
        int cols = layoutConfig != null ? Math.max(1, layoutConfig.getColumns()) : 1;
        int frameCount = layoutConfig != null ? Math.max(1, layoutConfig.getFrameCount()) : 1;

        if (rows == 1 && cols == 1) {
            ivFrame.setImageBitmap(frameBitmap);
            ivFrame.setVisibility(View.VISIBLE);
            return;
        }

        int cellSize = 900;
        int gap = 24;
        int padding = 24;

        Bitmap composite = Bitmap.createBitmap(bitmapW, bitmapH, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(composite);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        RectF cellRect = new RectF();

        for (int i = 0; i < frameCount; i++) {
            int row = i / cols;
            int col = i % cols;

            int left = gap + col * (cellSize + gap);
            int top = padding + row * (cellSize + gap);

            cellRect.set(left, top, left + cellSize, top + cellSize);
            canvas.drawBitmap(frameBitmap, null, cellRect, paint);
        }

        ivFrame.setImageBitmap(composite);
        ivFrame.setVisibility(View.VISIBLE);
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
            }

            @Override public void onRemoteUpdated(List<Sticker> stickers) {
                if (isFinishing() || isDestroyed()) return;
                allStickers.clear();
                allStickers.addAll(stickers);
                refreshFilteredLists();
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
                    currentUser != null && currentUser.getUnlockedStickerIds() != null
                            ? currentUser.getUnlockedStickerIds() : new ArrayList<>(), sticker.getId());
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
            showResourceLocked("Sticker này yêu cầu VIP hoặc mở khóa trong Shop.");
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
        // 1. Đã sở hữu tài nguyên
        if (ownedIds != null && ownedIds.contains(resourceId)) {
            return true;
        }
        // 2. Tài nguyên VIP: bắt buộc phải là VIP
        if (isVipResource) {
            return currentUser != null && currentUser.isVIP();
        }
        // 3. Tài nguyên không phải VIP và miễn phí
        if (priceInCoins <= 0) {
            return true;
        }
        // 4. Trả phí chưa sở hữu
        return false;
    }

    private void showResourceLocked(String message) {
        CustomAlertDialog.showConfirm(this, "Chưa mở khóa", message,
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
            chip.setChecked(type == currentFilter);
            chip.setTag(type);
            chip.setOnClickListener(v -> {
                currentFilter = type;
                FilterProcessor.applyTo(ivPhoto, type);
                updateFilterChips();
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
                chip.setChecked(currentFilter.equals(chip.getTag()));
            }
        }
    }

    // ================= Xuất ảnh =================

    private void exportImage() {
        if (sourceBitmap == null) {
            return;
        }

        int viewWidth = canvasContainer.getWidth();
        int viewHeight = canvasContainer.getHeight();
        if (viewWidth <= 0 || viewHeight <= 0) {
            Toast.makeText(this, "Vùng ảnh chưa sẵn sàng, vui lòng thử lại.", Toast.LENGTH_SHORT).show();
            return;
        }

        Bitmap output = Bitmap.createBitmap(
                sourceBitmap.getWidth(), sourceBitmap.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        canvas.drawColor(Color.WHITE);
        canvas.scale(
                output.getWidth() / (float) viewWidth,
                output.getHeight() / (float) viewHeight);
        canvasContainer.draw(canvas);

        String path = CameraUtils.saveBitmapToCache(
                this, output, "edited_" + System.currentTimeMillis());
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
            return;
        }
        FirestoreHelper.getInstance().getUser(uid, new FirestoreHelper.FirestoreCallback<User>() {
            @Override public void onSuccess(User user) {
                if (isFinishing() || isDestroyed()) return;
                currentUser = user;
                // Refresh frame list and sticker list UI with updated ownership & VIP state
                refreshFilteredLists();
            }
            @Override public void onError(@NonNull String message) {
                if (isFinishing() || isDestroyed()) return;
                currentUser = null;
            }
        });
    }
}

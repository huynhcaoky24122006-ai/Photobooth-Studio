package com.example.photoboothstudio.features.shop;

import com.example.photoboothstudio.utils.SystemBars;
import com.example.photoboothstudio.utils.RoleManager;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.data.remote.FirebaseAuthHelper;
import com.example.photoboothstudio.data.remote.FirestoreHelper;
import com.example.photoboothstudio.data.repository.ResourceRepository;
import com.example.photoboothstudio.dialogs.CustomAlertDialog;
import com.example.photoboothstudio.features.camera.CameraActivity;
import com.example.photoboothstudio.features.member.GalleryActivity;
import com.example.photoboothstudio.features.member.ProfileActivity;
import com.example.photoboothstudio.models.Frame;
import com.example.photoboothstudio.models.Sticker;
import com.example.photoboothstudio.models.User;
import com.example.photoboothstudio.utils.CoinManager;
import com.google.android.material.chip.Chip;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.List;

public class FrameShopActivity extends AppCompatActivity implements ShopAdapter.PurchaseListener {
    private TextView tvCoins, tvMessage;
    private ProgressBar progressLoading;
    private RecyclerView rvShop;
    private ShopAdapter adapter;
    private Chip chipAll;
    private Chip chipFrames;
    private Chip chipStickers;
    private ResourceRepository resourceRepository;
    private CoinManager coinManager;
    private User currentUser;
    private ListenerRegistration userListenerRegistration;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!RoleManager.requireMember(this)) return;
        SystemBars.enableLight(this);
        setContentView(R.layout.activity_shop);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0);

            LinearLayout bottomNav = findViewById(R.id.bottomNavigation);
            if (bottomNav != null) {
                bottomNav.setPadding(0, 0, 0, systemBars.bottom);
            }
            return insets;
        });

        tvCoins = findViewById(R.id.tvCoins);
        tvMessage = findViewById(R.id.tvMessage);
        progressLoading = findViewById(R.id.progressLoading);
        rvShop = findViewById(R.id.rvShop);
        chipAll = findViewById(R.id.chipAll);
        chipFrames = findViewById(R.id.chipFrames);
        chipStickers = findViewById(R.id.chipStickers);
        ImageButton btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        rvShop.setLayoutManager(new GridLayoutManager(this, 2));
        adapter = new ShopAdapter(new ArrayList<>(), new ArrayList<>(), this);
        rvShop.setAdapter(adapter);
        setupFilters();
        setupBottomNavigation();

        resourceRepository = ResourceRepository.getInstance(this);
        coinManager = CoinManager.getInstance();
        loadShop();
    }

    @Override
    protected void onStart() {
        super.onStart();
        startRealtimeUserListener();
    }

    @Override
    protected void onStop() {
        super.onStop();
        stopRealtimeUserListener();
    }

    private void startRealtimeUserListener() {
        stopRealtimeUserListener();
        String uid = FirebaseAuthHelper.getInstance().getCurrentUid();
        if (uid == null) return;

        userListenerRegistration = coinManager.observeUser(uid, new FirestoreHelper.FirestoreCallback<User>() {
            @Override
            public void onSuccess(User user) {
                if (user == null) return;
                currentUser = user;
                if (tvCoins != null) {
                    tvCoins.setText(user.getCoins() + " Xu");
                }
                if (adapter != null) {
                    adapter.setOwned(
                            user.getUnlockedFrameIds() == null ? new ArrayList<>() : user.getUnlockedFrameIds(),
                            user.getUnlockedStickerIds() == null ? new ArrayList<>() : user.getUnlockedStickerIds());
                }
            }

            @Override
            public void onError(@NonNull String message) {
            }
        });
    }

    private void stopRealtimeUserListener() {
        if (userListenerRegistration != null) {
            userListenerRegistration.remove();
            userListenerRegistration = null;
        }
    }

    private void setupBottomNavigation() {
        LinearLayout btnNavProfile = findViewById(R.id.btnNavProfile);
        LinearLayout btnNavCamera = findViewById(R.id.btnNavCamera);
        LinearLayout btnNavGallery = findViewById(R.id.btnNavGallery);
        LinearLayout btnNavShop = findViewById(R.id.btnNavShop);

        if (btnNavProfile != null) {
            btnNavProfile.setOnClickListener(v -> {
                Intent intent = new Intent(FrameShopActivity.this, ProfileActivity.class);
                startActivity(intent);
                finish();
            });
        }

        if (btnNavCamera != null) {
            btnNavCamera.setOnClickListener(v -> {
                Intent intent = new Intent(FrameShopActivity.this, CameraActivity.class);
                startActivity(intent);
            });
        }

        if (btnNavGallery != null) {
            btnNavGallery.setOnClickListener(v -> {
                Intent intent = new Intent(FrameShopActivity.this, GalleryActivity.class);
                startActivity(intent);
                finish();
            });
        }

        if (btnNavShop != null) {
            btnNavShop.setOnClickListener(v -> {
                Toast.makeText(this, "Bạn đang ở Cửa hàng", Toast.LENGTH_SHORT).show();
            });
        }
    }

    private void setupFilters() {
        chipAll.setOnClickListener(v -> adapter.setFilter(ShopAdapter.Filter.ALL));
        chipFrames.setOnClickListener(v -> adapter.setFilter(ShopAdapter.Filter.FRAMES));
        chipStickers.setOnClickListener(v -> adapter.setFilter(ShopAdapter.Filter.STICKERS));
        chipAll.setChecked(true);
        adapter.setFilter(ShopAdapter.Filter.ALL);
    }

    private void loadShop() {
        progressLoading.setVisibility(View.VISIBLE);
        tvMessage.setVisibility(View.GONE);
        rvShop.setVisibility(View.GONE);

        String uid = FirebaseAuthHelper.getInstance().getCurrentUid();
        if (uid == null) {
            showMessage("Vui lòng đăng nhập để mua tài nguyên.");
            return;
        }
        coinManager.getUser(uid, new FirestoreHelper.FirestoreCallback<User>() {
            @Override public void onSuccess(User user) {
                if (user == null) {
                    showMessage("Không tìm thấy dữ liệu người dùng.");
                    return;
                }
                currentUser = user;
                tvCoins.setText(user.getCoins() + " Xu");
                resourceRepository.refreshResources(new ResourceRepository.ResourcesCallback() {
                    @Override public void onSuccess(@NonNull List<Frame> frames, @NonNull List<Sticker> stickers) {
                        progressLoading.setVisibility(View.GONE);
                        if (frames.isEmpty() && stickers.isEmpty()) {
                            showMessage("Cửa hàng đang trống.");
                            return;
                        }
                        adapter.setOwned(
                                user.getUnlockedFrameIds() == null ? new ArrayList<>() : user.getUnlockedFrameIds(),
                                user.getUnlockedStickerIds() == null ? new ArrayList<>() : user.getUnlockedStickerIds());
                        adapter.setResources(frames, stickers);
                        rvShop.setVisibility(View.VISIBLE);
                        tvMessage.setVisibility(View.GONE);
                    }
                    @Override public void onPersistenceError(String message) {}
                    @Override public void onError(@NonNull String message) { showMessage(message); }
                });
            }
            @Override public void onError(@NonNull String message) { showMessage(message); }
        });
    }

    private void refreshAfterPurchase() {
        loadShop();
    }

    @Override public void onBuyFrame(@NonNull Frame frame) {
        if (currentUser == null) return;
        if (currentUser.getUnlockedFrameIds() != null && currentUser.getUnlockedFrameIds().contains(frame.getId())) {
            CustomAlertDialog.showWarning(this, "Đã sở hữu", "Bạn đã sở hữu Frame này.");
            return;
        }
        String uid = FirebaseAuthHelper.getInstance().getCurrentUid();
        if (uid == null) return;
        progressLoading.setVisibility(View.VISIBLE);
        coinManager.buyFrame(uid, frame.getId(), new FirestoreHelper.FirestoreCallback<Integer>() {
            @Override public void onSuccess(Integer newBalance) {
                progressLoading.setVisibility(View.GONE);
                tvCoins.setText(newBalance + " Xu");
                CustomAlertDialog.showSuccess(FrameShopActivity.this, "Mua thành công", "Frame đã được mở khóa.");
                refreshAfterPurchase();
            }
            @Override public void onError(@NonNull String message) {
                progressLoading.setVisibility(View.GONE);
                CustomAlertDialog.showWarning(FrameShopActivity.this, "Không thể mua Frame", message);
            }
        });
    }

    @Override public void onBuySticker(@NonNull Sticker sticker) {
        if (currentUser == null) return;
        if (currentUser.getUnlockedStickerIds() != null && currentUser.getUnlockedStickerIds().contains(sticker.getId())) {
            CustomAlertDialog.showWarning(this, "Đã sở hữu", "Bạn đã sở hữu Sticker này.");
            return;
        }
        String uid = FirebaseAuthHelper.getInstance().getCurrentUid();
        if (uid == null) return;
        progressLoading.setVisibility(View.VISIBLE);
        coinManager.buySticker(uid, sticker.getId(), new FirestoreHelper.FirestoreCallback<Integer>() {
            @Override public void onSuccess(Integer newBalance) {
                progressLoading.setVisibility(View.GONE);
                tvCoins.setText(newBalance + " Xu");
                CustomAlertDialog.showSuccess(FrameShopActivity.this, "Mua thành công", "Sticker đã được mở khóa.");
                refreshAfterPurchase();
            }
            @Override public void onError(@NonNull String message) {
                progressLoading.setVisibility(View.GONE);
                CustomAlertDialog.showWarning(FrameShopActivity.this, "Không thể mua Sticker", message);
            }
        });
    }

    private void showMessage(@NonNull String message) {
        progressLoading.setVisibility(View.GONE);
        rvShop.setVisibility(View.GONE);
        tvMessage.setVisibility(View.VISIBLE);
        tvMessage.setText(message);
    }
}

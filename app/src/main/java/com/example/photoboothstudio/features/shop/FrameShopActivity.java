package com.example.photoboothstudio.features.shop;

import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.data.remote.FirebaseAuthHelper;
import com.example.photoboothstudio.data.remote.FirestoreHelper;
import com.example.photoboothstudio.data.repository.ResourceRepository;
import com.example.photoboothstudio.dialogs.CustomAlertDialog;
import com.example.photoboothstudio.models.Frame;
import com.example.photoboothstudio.models.Sticker;
import com.example.photoboothstudio.models.User;
import com.example.photoboothstudio.utils.CoinManager;

import java.util.ArrayList;
import java.util.List;

public class FrameShopActivity extends AppCompatActivity implements ShopAdapter.PurchaseListener {
    private TextView tvCoins, tvMessage;
    private ProgressBar progressLoading;
    private RecyclerView rvShop;
    private ShopAdapter adapter;
    private ResourceRepository resourceRepository;
    private CoinManager coinManager;
    private User currentUser;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_shop);

        tvCoins = findViewById(R.id.tvCoins);
        tvMessage = findViewById(R.id.tvMessage);
        progressLoading = findViewById(R.id.progressLoading);
        rvShop = findViewById(R.id.rvShop);
        ImageButton btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        rvShop.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ShopAdapter(new ArrayList<>(), new ArrayList<>(), this);
        rvShop.setAdapter(adapter);

        resourceRepository = ResourceRepository.getInstance(this);
        coinManager = CoinManager.getInstance();
        loadShop();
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
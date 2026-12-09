package com.example.photoboothstudio.features.shop;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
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
import com.google.android.material.chip.Chip;

import java.util.ArrayList;
import java.util.List;

public class ShopFragment extends Fragment implements ShopAdapter.PurchaseListener {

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

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_shop, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        tvCoins = view.findViewById(R.id.tvCoins);
        tvMessage = view.findViewById(R.id.tvMessage);
        progressLoading = view.findViewById(R.id.progressLoading);
        rvShop = view.findViewById(R.id.rvShop);
        chipAll = view.findViewById(R.id.chipAll);
        chipFrames = view.findViewById(R.id.chipFrames);
        chipStickers = view.findViewById(R.id.chipStickers);

        rvShop.setLayoutManager(new GridLayoutManager(requireContext(), 2));
        adapter = new ShopAdapter(new ArrayList<>(), new ArrayList<>(), this);
        rvShop.setAdapter(adapter);
        setupFilters();

        resourceRepository = ResourceRepository.getInstance(requireContext());
        coinManager = CoinManager.getInstance();
        loadShop();
    }

    private void setupFilters() {
        chipAll.setOnClickListener(v -> adapter.setFilter(ShopAdapter.Filter.ALL));
        chipFrames.setOnClickListener(v -> adapter.setFilter(ShopAdapter.Filter.FRAMES));
        chipStickers.setOnClickListener(v -> adapter.setFilter(ShopAdapter.Filter.STICKERS));
        chipAll.setChecked(true);
        adapter.setFilter(ShopAdapter.Filter.ALL);
    }

    private void loadShop() {
        if (!isAdded()) return;
        progressLoading.setVisibility(View.VISIBLE);
        tvMessage.setVisibility(View.GONE);
        rvShop.setVisibility(View.GONE);

        String uid = FirebaseAuthHelper.getInstance().getCurrentUid();
        if (uid == null) {
            showMessage("Vui lòng đăng nhập để mua tài nguyên.");
            return;
        }
        coinManager.getUser(uid, new FirestoreHelper.FirestoreCallback<User>() {
            @Override
            public void onSuccess(User user) {
                if (!isAdded()) return;
                if (user == null) {
                    showMessage("Không tìm thấy dữ liệu người dùng.");
                    return;
                }
                currentUser = user;
                tvCoins.setText(user.getCoins() + " Xu");
                resourceRepository.refreshResources(new ResourceRepository.ResourcesCallback() {
                    @Override
                    public void onSuccess(@NonNull List<Frame> frames, @NonNull List<Sticker> stickers) {
                        if (!isAdded()) return;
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

                    @Override
                    public void onPersistenceError(String message) {
                        // Vẫn hiển thị dữ liệu remote/cache thành công, chỉ log persistence warning
                    }

                    @Override
                    public void onError(@NonNull String message) {
                        if (!isAdded()) return;
                        showMessage(message);
                    }
                });
            }

            @Override
            public void onError(@NonNull String message) {
                if (!isAdded()) return;
                showMessage(message);
            }
        });
    }

    private void refreshAfterPurchase() {
        loadShop();
    }

    @Override
    public void onBuyFrame(@NonNull Frame frame) {
        if (currentUser == null || !isAdded() || getContext() == null) return;
        if (currentUser.getUnlockedFrameIds() != null && currentUser.getUnlockedFrameIds().contains(frame.getId())) {
            CustomAlertDialog.showWarning(requireContext(), "Đã sở hữu", "Bạn đã sở hữu Frame này.");
            return;
        }
        String uid = FirebaseAuthHelper.getInstance().getCurrentUid();
        if (uid == null) return;
        progressLoading.setVisibility(View.VISIBLE);
        coinManager.buyFrame(uid, frame.getId(), new FirestoreHelper.FirestoreCallback<Integer>() {
            @Override
            public void onSuccess(Integer newBalance) {
                if (!isAdded()) return;
                progressLoading.setVisibility(View.GONE);
                tvCoins.setText(newBalance + " Xu");
                CustomAlertDialog.showSuccess(requireContext(), "Mua thành công", "Frame đã được mở khóa.");
                refreshAfterPurchase();
            }

            @Override
            public void onError(@NonNull String message) {
                if (!isAdded()) return;
                progressLoading.setVisibility(View.GONE);
                CustomAlertDialog.showWarning(requireContext(), "Không thể mua Frame", message);
            }
        });
    }

    @Override
    public void onBuySticker(@NonNull Sticker sticker) {
        if (currentUser == null || !isAdded() || getContext() == null) return;
        if (currentUser.getUnlockedStickerIds() != null && currentUser.getUnlockedStickerIds().contains(sticker.getId())) {
            CustomAlertDialog.showWarning(requireContext(), "Đã sở hữu", "Bạn đã sở hữu Sticker này.");
            return;
        }
        String uid = FirebaseAuthHelper.getInstance().getCurrentUid();
        if (uid == null) return;
        progressLoading.setVisibility(View.VISIBLE);
        coinManager.buySticker(uid, sticker.getId(), new FirestoreHelper.FirestoreCallback<Integer>() {
            @Override
            public void onSuccess(Integer newBalance) {
                if (!isAdded()) return;
                progressLoading.setVisibility(View.GONE);
                tvCoins.setText(newBalance + " Xu");
                CustomAlertDialog.showSuccess(requireContext(), "Mua thành công", "Sticker đã được mở khóa.");
                refreshAfterPurchase();
            }

            @Override
            public void onError(@NonNull String message) {
                if (!isAdded()) return;
                progressLoading.setVisibility(View.GONE);
                CustomAlertDialog.showWarning(requireContext(), "Không thể mua Sticker", message);
            }
        });
    }

    private void showMessage(@NonNull String message) {
        if (!isAdded()) return;
        progressLoading.setVisibility(View.GONE);
        rvShop.setVisibility(View.GONE);
        tvMessage.setVisibility(View.VISIBLE);
        tvMessage.setText(message);
    }
}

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
import com.google.android.material.chip.ChipGroup;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.List;

public class ShopFragment extends Fragment implements ShopAdapter.PurchaseListener, ShopAdapter.DetailsListener {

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
        adapter = new ShopAdapter(new ArrayList<>(), new ArrayList<>(), this, this);
        rvShop.setAdapter(adapter);
        setupFilters();

        resourceRepository = ResourceRepository.getInstance(requireContext());
        coinManager = CoinManager.getInstance();
        loadShop();
    }

    @Override
    public void onStart() {
        super.onStart();
        startRealtimeUserListener();
    }

    @Override
    public void onStop() {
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
                if (!isAdded() || user == null) return;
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

    private void setupFilters() {
        ChipGroup chipGroupFilters = getView() != null ? getView().findViewById(R.id.chipGroupFilters) : null;
        if (chipGroupFilters != null) {
            chipGroupFilters.setSelectionRequired(true);
            chipGroupFilters.setOnCheckedChangeListener((group, checkedId) -> {
                if (checkedId == R.id.chipAll) {
                    adapter.setFilter(ShopAdapter.Filter.ALL);
                } else if (checkedId == R.id.chipFrames) {
                    adapter.setFilter(ShopAdapter.Filter.FRAMES);
                } else if (checkedId == R.id.chipStickers) {
                    adapter.setFilter(ShopAdapter.Filter.STICKERS);
                }
            });
        }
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
    public void onViewFrameDetails(@NonNull Frame frame) {
        if (currentUser == null || !isAdded()) return;
        boolean owned = currentUser.getUnlockedFrameIds() != null && currentUser.getUnlockedFrameIds().contains(frame.getId());
        ResourceDetailBottomSheet bottomSheet = ResourceDetailBottomSheet.newInstanceFrame(frame, owned);
        bottomSheet.setOnBuyClickListener(new ResourceDetailBottomSheet.OnBuyClickListener() {
            @Override
            public void onBuyFrame(@NonNull Frame f) {
                ShopFragment.this.onBuyFrame(f);
            }

            @Override
            public void onBuySticker(@NonNull Sticker s) {
            }
        });
        bottomSheet.show(getChildFragmentManager(), "ResourceDetailBottomSheet");
    }

    @Override
    public void onViewStickerDetails(@NonNull Sticker sticker) {
        if (currentUser == null || !isAdded()) return;
        boolean owned = currentUser.getUnlockedStickerIds() != null && currentUser.getUnlockedStickerIds().contains(sticker.getId());
        ResourceDetailBottomSheet bottomSheet = ResourceDetailBottomSheet.newInstanceSticker(sticker, owned);
        bottomSheet.setOnBuyClickListener(new ResourceDetailBottomSheet.OnBuyClickListener() {
            @Override
            public void onBuyFrame(@NonNull Frame f) {
            }

            @Override
            public void onBuySticker(@NonNull Sticker s) {
                ShopFragment.this.onBuySticker(s);
            }
        });
        bottomSheet.show(getChildFragmentManager(), "ResourceDetailBottomSheet");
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

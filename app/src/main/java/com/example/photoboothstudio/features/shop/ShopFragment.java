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
import com.example.photoboothstudio.utils.ResourceStatusHelper;
import com.google.android.material.chip.ChipGroup;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.List;

public class ShopFragment extends Fragment implements ShopAdapter.PurchaseListener, ShopAdapter.DetailsListener {

    private TextView tvCoins, tvMessage;
    private ProgressBar progressLoading;
    private RecyclerView rvShop;
    private ShopAdapter adapter;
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

        rvShop.setLayoutManager(new GridLayoutManager(requireContext(), 2));
        adapter = new ShopAdapter(new ArrayList<>(), new ArrayList<>(), this, this);
        rvShop.setAdapter(adapter);
        setupFilters(view);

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
                    adapter.setCurrentUser(user);
                    adapter.setOwned(
                            user.getUnlockedFrameIds() == null ? new ArrayList<>() : user.getUnlockedFrameIds(),
                            user.getUnlockedStickerIds() == null ? new ArrayList<>() : user.getUnlockedStickerIds());
                    checkEmptyShop();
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

    private void setupFilters(View view) {
        ChipGroup chipGroupTypeFilters = view.findViewById(R.id.chipGroupTypeFilters);
        if (chipGroupTypeFilters != null) {
            chipGroupTypeFilters.setSelectionRequired(true);
            chipGroupTypeFilters.setOnCheckedChangeListener((group, checkedId) -> {
                if (checkedId == R.id.chipAll) {
                    adapter.setTypeFilter(ShopAdapter.TypeFilter.ALL);
                } else if (checkedId == R.id.chipFrames) {
                    adapter.setTypeFilter(ShopAdapter.TypeFilter.FRAMES);
                } else if (checkedId == R.id.chipStickers) {
                    adapter.setTypeFilter(ShopAdapter.TypeFilter.STICKERS);
                }
                checkEmptyShop();
            });
        }

        ChipGroup chipGroupTierFilters = view.findViewById(R.id.chipGroupTierFilters);
        if (chipGroupTierFilters != null) {
            chipGroupTierFilters.setSelectionRequired(true);
            chipGroupTierFilters.setOnCheckedChangeListener((group, checkedId) -> {
                if (checkedId == R.id.chipTierAll) {
                    adapter.setTierFilter(ShopAdapter.TierFilter.ALL);
                } else if (checkedId == R.id.chipTierFree) {
                    adapter.setTierFilter(ShopAdapter.TierFilter.FREE);
                } else if (checkedId == R.id.chipTierPaid) {
                    adapter.setTierFilter(ShopAdapter.TierFilter.PAID);
                } else if (checkedId == R.id.chipTierVip) {
                    adapter.setTierFilter(ShopAdapter.TierFilter.VIP);
                } else if (checkedId == R.id.chipTierOwned) {
                    adapter.setTierFilter(ShopAdapter.TierFilter.OWNED);
                }
                checkEmptyShop();
            });
        }
    }

    private void checkEmptyShop() {
        if (adapter != null && adapter.getItemCount() == 0) {
            tvMessage.setText("Không có vật phẩm nào trong mục này hoặc tất cả đã được mở khóa!");
            tvMessage.setVisibility(View.VISIBLE);
        } else {
            tvMessage.setVisibility(View.GONE);
        }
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
                adapter.setCurrentUser(user);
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
                        checkEmptyShop();
                    }

                    @Override
                    public void onPersistenceError(String message) {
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
        ResourceDetailBottomSheet bottomSheet = ResourceDetailBottomSheet.newInstanceFrame(frame, currentUser);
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
        ResourceDetailBottomSheet bottomSheet = ResourceDetailBottomSheet.newInstanceSticker(sticker, currentUser);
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

        List<String> ownedFrames = currentUser.getUnlockedFrameIds() != null ? currentUser.getUnlockedFrameIds() : new ArrayList<>();
        ResourceStatusHelper.Status status = ResourceStatusHelper.getStatus(frame.getId(), frame.isVIP(), frame.getPriceInCoins(), ownedFrames);

        if (status == ResourceStatusHelper.Status.OWNED) {
            CustomAlertDialog.showWarning(requireContext(), "Đã sở hữu", "Bạn đã sở hữu Frame này.");
            return;
        }
        if (status == ResourceStatusHelper.Status.FREE) {
            CustomAlertDialog.showSuccess(requireContext(), "Miễn phí", "Frame này miễn phí, bạn có thể chọn dùng ngay trong Editor!");
            return;
        }
        if (status == ResourceStatusHelper.Status.VIP) {
            if (currentUser.isVIP()) {
                CustomAlertDialog.showSuccess(requireContext(), "Đặc quyền VIP", "Bạn đang là thành viên VIP, có thể dùng ngay Frame này trong Editor!");
            } else {
                CustomAlertDialog.showWarning(requireContext(), "Cần VIP", "Frame này dành riêng cho thành viên VIP. Vui lòng nâng cấp tài khoản VIP!");
            }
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
                CustomAlertDialog.showSuccess(requireContext(), "Mua thành công", "Frame đã được mở khóa và chuyển vào Kho Đồ của bạn.");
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

        List<String> ownedStickers = currentUser.getUnlockedStickerIds() != null ? currentUser.getUnlockedStickerIds() : new ArrayList<>();
        ResourceStatusHelper.Status status = ResourceStatusHelper.getStatus(sticker.getId(), sticker.isVIP(), sticker.getPriceInCoins(), ownedStickers);

        if (status == ResourceStatusHelper.Status.OWNED) {
            CustomAlertDialog.showWarning(requireContext(), "Đã sở hữu", "Bạn đã sở hữu Sticker này.");
            return;
        }
        if (status == ResourceStatusHelper.Status.FREE) {
            CustomAlertDialog.showSuccess(requireContext(), "Miễn phí", "Sticker này miễn phí, bạn có thể chọn dùng ngay trong Editor!");
            return;
        }
        if (status == ResourceStatusHelper.Status.VIP) {
            if (currentUser.isVIP()) {
                CustomAlertDialog.showSuccess(requireContext(), "Đặc quyền VIP", "Bạn đang là thành viên VIP, có thể dùng ngay Sticker này trong Editor!");
            } else {
                CustomAlertDialog.showWarning(requireContext(), "Cần VIP", "Sticker này dành riêng cho thành viên VIP. Vui lòng nâng cấp tài khoản VIP!");
            }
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
                CustomAlertDialog.showSuccess(requireContext(), "Mua thành công", "Sticker đã được mở khóa và chuyển vào Kho Đồ của bạn.");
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

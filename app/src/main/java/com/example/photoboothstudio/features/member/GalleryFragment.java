package com.example.photoboothstudio.features.member;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.data.remote.FirebaseAuthHelper;
import com.example.photoboothstudio.data.remote.FirestoreHelper;
import com.example.photoboothstudio.data.repository.PhotoRepository;
import com.example.photoboothstudio.data.repository.ResourceRepository;
import com.example.photoboothstudio.features.camera.CameraActivity;
import com.example.photoboothstudio.models.Frame;
import com.example.photoboothstudio.models.Photo;
import com.example.photoboothstudio.models.Sticker;
import com.example.photoboothstudio.models.User;
import com.example.photoboothstudio.utils.ResourceStatusHelper;
import com.google.android.material.tabs.TabLayout;

import java.util.ArrayList;
import java.util.List;

public class GalleryFragment extends Fragment implements InventoryAdapter.OnItemUseListener {

    private static final int PHOTO_SPAN_COUNT = 3;
    private static final int RESOURCE_SPAN_COUNT = 2;

    private TabLayout tabLayoutInventory;
    private RecyclerView rvPhotos;
    private RecyclerView rvOwnedFrames;
    private RecyclerView rvOwnedStickers;
    private ProgressBar progressLoading;
    private TextView tvMessage;

    private GalleryAdapter photoAdapter;
    private InventoryAdapter frameInventoryAdapter;
    private InventoryAdapter stickerInventoryAdapter;

    private PhotoRepository photoRepository;
    private ResourceRepository resourceRepository;
    private boolean syncCompleted;
    private User currentUser;
    private int currentTabPosition = 0;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_gallery, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        photoRepository = PhotoRepository.getInstance(requireContext());
        resourceRepository = ResourceRepository.getInstance(requireContext());

        tabLayoutInventory = view.findViewById(R.id.tabLayoutInventory);
        rvPhotos = view.findViewById(R.id.rvPhotos);
        rvOwnedFrames = view.findViewById(R.id.rvOwnedFrames);
        rvOwnedStickers = view.findViewById(R.id.rvOwnedStickers);
        progressLoading = view.findViewById(R.id.progressLoading);
        tvMessage = view.findViewById(R.id.tvMessage);

        setupAdapters();
        setupTabLayout();
    }

    private void setupAdapters() {
        photoAdapter = new GalleryAdapter(this::onPhotoClicked);
        rvPhotos.setLayoutManager(new GridLayoutManager(requireContext(), PHOTO_SPAN_COUNT));
        rvPhotos.setAdapter(photoAdapter);

        frameInventoryAdapter = new InventoryAdapter(this);
        rvOwnedFrames.setLayoutManager(new GridLayoutManager(requireContext(), RESOURCE_SPAN_COUNT));
        rvOwnedFrames.setAdapter(frameInventoryAdapter);

        stickerInventoryAdapter = new InventoryAdapter(this);
        rvOwnedStickers.setLayoutManager(new GridLayoutManager(requireContext(), RESOURCE_SPAN_COUNT));
        rvOwnedStickers.setAdapter(stickerInventoryAdapter);
    }

    private void setupTabLayout() {
        tabLayoutInventory.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                currentTabPosition = tab.getPosition();
                switchTabContent(currentTabPosition);
            }

            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        loadCurrentUserData();
    }

    private void loadCurrentUserData() {
        String uid = FirebaseAuthHelper.getInstance().getCurrentUid();
        if (uid == null) {
            showMessage("Vui lòng đăng nhập để xem Kho đồ & Ảnh.");
            return;
        }

        FirestoreHelper.getInstance().getUser(uid, new FirestoreHelper.FirestoreCallback<User>() {
            @Override
            public void onSuccess(User user) {
                if (!isAdded()) return;
                currentUser = user;
                switchTabContent(currentTabPosition);
            }

            @Override
            public void onError(@NonNull String message) {
                if (!isAdded()) return;
                switchTabContent(currentTabPosition);
            }
        });
    }

    private void switchTabContent(int position) {
        rvPhotos.setVisibility(View.GONE);
        rvOwnedFrames.setVisibility(View.GONE);
        rvOwnedStickers.setVisibility(View.GONE);
        tvMessage.setVisibility(View.GONE);

        if (position == 0) {
            rvPhotos.setVisibility(View.VISIBLE);
            loadPhotos();
        } else if (position == 1) {
            rvOwnedFrames.setVisibility(View.VISIBLE);
            loadOwnedFrames();
        } else if (position == 2) {
            rvOwnedStickers.setVisibility(View.VISIBLE);
            loadOwnedStickers();
        }
    }

    private void loadPhotos() {
        if (!FirebaseAuthHelper.getInstance().isSignedIn()) {
            showMessage("Vui lòng đăng nhập để xem Thư viện.");
            return;
        }

        syncCompleted = false;
        if (photoAdapter.getItemCount() == 0) {
            showLoading();
        }

        photoRepository.getCachedPhotos(new PhotoRepository.RepoCallback<List<Photo>>() {
            @Override
            public void onSuccess(List<Photo> cached) {
                if (!isAdded() || syncCompleted || cached.isEmpty()) {
                    return;
                }
                photoAdapter.setPhotos(cached);
                showPhotosList();
            }

            @Override
            public void onError(@NonNull String message) {
            }
        });

        photoRepository.syncPhotos(new PhotoRepository.RepoCallback<List<Photo>>() {
            @Override
            public void onSuccess(List<Photo> photos) {
                if (!isAdded()) {
                    return;
                }
                syncCompleted = true;
                photoAdapter.setPhotos(photos);
                if (photos.isEmpty()) {
                    showMessage("Kho Ảnh đang trống.\nHãy chụp ảnh và bấm Lưu ảnh để thêm vào đây.");
                } else {
                    showPhotosList();
                }
            }

            @Override
            public void onError(@NonNull String message) {
                if (!isAdded()) {
                    return;
                }
                if (photoAdapter.getItemCount() == 0) {
                    showMessage(message);
                } else {
                    if (getContext() != null) {
                        Toast.makeText(getContext(), message, Toast.LENGTH_SHORT).show();
                    }
                }
            }
        });
    }

    private void loadOwnedFrames() {
        showLoading();
        List<String> unlockedIds = currentUser != null && currentUser.getUnlockedFrameIds() != null
                ? currentUser.getUnlockedFrameIds() : new ArrayList<>();

        resourceRepository.getFrames(new ResourceRepository.ResourceCallback<List<Frame>>() {
            @Override
            public void onCacheLoaded(List<Frame> cachedFrames) {
                if (!isAdded()) return;
                filterAndDisplayFrames(cachedFrames, unlockedIds);
            }

            @Override
            public void onRemoteUpdated(List<Frame> remoteFrames) {
                if (!isAdded()) return;
                filterAndDisplayFrames(remoteFrames, unlockedIds);
            }

            @Override public void onRefreshError(String message) { finishLoading(); }
            @Override public void onPersistenceError(String message) {}
            @Override
            public void onError(@NonNull String message) {
                if (!isAdded()) return;
                finishLoading();
                showMessage("Không tải được danh sách Khung: " + message);
            }
        });
    }

    private void filterAndDisplayFrames(List<Frame> allFrames, List<String> unlockedIds) {
        finishLoading();
        List<Frame> ownedFrames = new ArrayList<>();
        if (allFrames != null) {
            for (Frame f : allFrames) {
                if ("frame_none".equals(f.getId())) continue;
                boolean isOwned = unlockedIds.contains(f.getId());
                boolean isUsableVip = f.isVIP() && currentUser != null && currentUser.isVIP();
                boolean isFree = !f.isVIP() && f.getPriceInCoins() <= 0;

                if (isOwned || isUsableVip || isFree) {
                    ownedFrames.add(f);
                }
            }
        }
        frameInventoryAdapter.setItems(ownedFrames);
        if (ownedFrames.isEmpty()) {
            showMessage("Kho Frame đang trống.\nHãy mở khóa thêm Frame đẹp tại Cửa Hàng!");
        } else {
            tvMessage.setVisibility(View.GONE);
            rvOwnedFrames.setVisibility(View.VISIBLE);
        }
    }

    private void loadOwnedStickers() {
        showLoading();
        List<String> unlockedIds = currentUser != null && currentUser.getUnlockedStickerIds() != null
                ? currentUser.getUnlockedStickerIds() : new ArrayList<>();

        resourceRepository.getStickers(new ResourceRepository.ResourceCallback<List<Sticker>>() {
            @Override
            public void onCacheLoaded(List<Sticker> cachedStickers) {
                if (!isAdded()) return;
                filterAndDisplayStickers(cachedStickers, unlockedIds);
            }

            @Override
            public void onRemoteUpdated(List<Sticker> remoteStickers) {
                if (!isAdded()) return;
                filterAndDisplayStickers(remoteStickers, unlockedIds);
            }

            @Override public void onRefreshError(String message) { finishLoading(); }
            @Override public void onPersistenceError(String message) {}
            @Override
            public void onError(@NonNull String message) {
                if (!isAdded()) return;
                finishLoading();
                showMessage("Không tải được danh sách Sticker: " + message);
            }
        });
    }

    private void filterAndDisplayStickers(List<Sticker> allStickers, List<String> unlockedIds) {
        finishLoading();
        List<Sticker> ownedStickers = new ArrayList<>();
        if (allStickers != null) {
            for (Sticker s : allStickers) {
                boolean isOwned = unlockedIds.contains(s.getId());
                boolean isUsableVip = s.isVIP() && currentUser != null && currentUser.isVIP();
                boolean isFree = !s.isVIP() && s.getPriceInCoins() <= 0;

                if (isOwned || isUsableVip || isFree) {
                    ownedStickers.add(s);
                }
            }
        }
        stickerInventoryAdapter.setItems(ownedStickers);
        if (ownedStickers.isEmpty()) {
            showMessage("Kho Sticker đang trống.\nHãy mở khóa thêm Sticker tại Cửa Hàng!");
        } else {
            tvMessage.setVisibility(View.GONE);
            rvOwnedStickers.setVisibility(View.VISIBLE);
        }
    }

    @Override
    public void onUseFrame(@NonNull Frame frame) {
        if (!isAdded()) return;
        List<String> owned = currentUser != null && currentUser.getUnlockedFrameIds() != null
                ? currentUser.getUnlockedFrameIds() : new ArrayList<>();
        if (!ResourceStatusHelper.canUse(
                frame.getId(), frame.isVIP(), frame.getPriceInCoins(), owned, currentUser)) {
            Toast.makeText(requireContext(), "Bạn chưa sở hữu Frame này.", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(requireContext(), CameraActivity.class);
        intent.putExtra(CameraActivity.EXTRA_SELECTED_FRAME_ID, frame.getId());
        startActivity(intent);
    }

    @Override
    public void onUseSticker(@NonNull Sticker sticker) {
        if (!isAdded()) return;
        List<String> owned = currentUser != null && currentUser.getUnlockedStickerIds() != null
                ? currentUser.getUnlockedStickerIds() : new ArrayList<>();
        if (!ResourceStatusHelper.canUse(
                sticker.getId(), sticker.isVIP(), sticker.getPriceInCoins(), owned, currentUser)) {
            Toast.makeText(requireContext(), "Bạn chưa sở hữu Sticker này.", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(requireContext(), CameraActivity.class);
        intent.putExtra(CameraActivity.EXTRA_SELECTED_STICKER_ID, sticker.getId());
        startActivity(intent);
    }

    private void onPhotoClicked(@NonNull Photo photo) {
        if (!isAdded() || getContext() == null) return;
        Intent intent = new Intent(getContext(), PhotoDetailActivity.class);
        intent.putExtra(PhotoDetailActivity.EXTRA_PHOTO, photo);
        startActivity(intent);
    }

    private void showLoading() {
        progressLoading.setVisibility(View.VISIBLE);
        tvMessage.setVisibility(View.GONE);
    }

    private void finishLoading() {
        progressLoading.setVisibility(View.GONE);
    }

    private void showPhotosList() {
        progressLoading.setVisibility(View.GONE);
        tvMessage.setVisibility(View.GONE);
        rvPhotos.setVisibility(View.VISIBLE);
    }

    private void showMessage(String message) {
        progressLoading.setVisibility(View.GONE);
        rvPhotos.setVisibility(View.GONE);
        rvOwnedFrames.setVisibility(View.GONE);
        rvOwnedStickers.setVisibility(View.GONE);
        tvMessage.setText(message);
        tvMessage.setVisibility(View.VISIBLE);
    }
}

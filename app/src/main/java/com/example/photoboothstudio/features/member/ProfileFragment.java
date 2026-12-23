package com.example.photoboothstudio.features.member;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.example.photoboothstudio.R;
import com.example.photoboothstudio.data.local.SharedPrefManager;
import com.example.photoboothstudio.data.remote.FeaturedService;
import com.example.photoboothstudio.data.remote.FirebaseStorageHelper;
import com.example.photoboothstudio.data.repository.AuthRepository;
import com.example.photoboothstudio.data.repository.PhotoRepository;
import com.example.photoboothstudio.data.repository.ResourceRepository;
import com.example.photoboothstudio.dialogs.CustomAlertDialog;
import com.example.photoboothstudio.features.auth.WelcomeActivity;
import com.example.photoboothstudio.features.rewards.DailyCheckinActivity;
import com.example.photoboothstudio.features.settings.SettingsActivity;
import com.example.photoboothstudio.models.Frame;
import com.example.photoboothstudio.models.Photo;
import com.example.photoboothstudio.models.Sticker;
import com.example.photoboothstudio.models.User;
import com.example.photoboothstudio.utils.ResourceStatusHelper;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ProfileFragment extends Fragment {

    private ImageView imgAvatar;
    private TextView tvUserName, tvUserEmail, tvUserRole, tvCoinBalance;
    private TextView tvStatPhotos, tvStatFrames, tvStatStickers;
    private LinearLayout btnDailyCheckin, btnLogout, btnNavSettings;

    private AuthRepository authRepository;
    private PhotoRepository photoRepository;
    private ResourceRepository resourceRepository;
    private SharedPrefManager prefs;
    private ListenerRegistration userRealtimeListener;
    private ListenerRegistration featuredInviteListener, featuredCoverListener;
    private String featuredInviteStatus;
    private boolean respondingToInvite;
    private final ActivityResultLauncher<Intent> featuredPicker = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == Activity.RESULT_OK && isAdded()) openFeatured();
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_profile, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        authRepository = AuthRepository.getInstance(requireContext());
        photoRepository = PhotoRepository.getInstance(requireContext());
        resourceRepository = ResourceRepository.getInstance(requireContext());
        prefs = SharedPrefManager.getInstance(requireContext());

        initViews(view);
        setupListeners();
        view.findViewById(R.id.btnFeatured).setOnClickListener(button -> openFeatured());
        view.findViewById(R.id.featuredAccept).setOnClickListener(button -> {
            if ("ACCEPTED".equals(featuredInviteStatus)) chooseFeaturedPhoto();
            else respondToFeaturedInvite(true);
        });
        view.findViewById(R.id.featuredDecline).setOnClickListener(button -> respondToFeaturedInvite(false));
    }

    @Override
    public void onStart() {
        super.onStart();
        startRealtimeUserListener();
        startFeaturedListeners();
        loadPhotoStats();
    }

    @Override
    public void onStop() {
        super.onStop();
        if (userRealtimeListener != null) {
            userRealtimeListener.remove();
            userRealtimeListener = null;
        }
        if (featuredInviteListener != null) featuredInviteListener.remove();
        if (featuredCoverListener != null) featuredCoverListener.remove();
    }

    private void startFeaturedListeners() {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return;
        featuredInviteListener = FeaturedService.invitation(uid).addSnapshotListener((invite, error) -> {
            if (getView() == null || error != null) return;
            featuredInviteStatus = invite == null ? null : invite.getString("status");
            renderFeaturedInvite();
        });
        featuredCoverListener = FeaturedService.listenToActivePhotos(true, photos -> {
            View view = getView();
            if (view == null) return;
            ImageView cover = view.findViewById(R.id.featuredCover);
            TextView name = view.findViewById(R.id.featuredCoverName);
            DocumentSnapshot latest = photos == null || photos.isEmpty() ? null : photos.get(0);
            String path = latest == null ? null : latest.getString("storagePath");
            if (path == null) {
                Glide.with(this).clear(cover);
                cover.setImageResource(R.drawable.ic_nav_gallery);
                name.setText("Xem ảnh nổi bật");
            } else {
                name.setText(latest.getString("displayName"));
                Glide.with(this).load(FirebaseStorageHelper.getInstance().getMemberPhotoReference(path))
                        .diskCacheStrategy(DiskCacheStrategy.NONE).skipMemoryCache(true)
                        .centerCrop().placeholder(R.drawable.ic_nav_gallery)
                        .error(R.drawable.ic_nav_gallery).into(cover);
            }
        });
    }

    private void renderFeaturedInvite() {
        View view = getView();
        if (view == null) return;
        boolean pending = "PENDING".equals(featuredInviteStatus);
        boolean accepted = "ACCEPTED".equals(featuredInviteStatus);
        view.findViewById(R.id.featuredInviteCard).setVisibility(pending || accepted ? View.VISIBLE : View.GONE);
        TextView message = view.findViewById(R.id.featuredInviteMessage);
        message.setText(accepted ? "Chọn ảnh để xuất hiện trong mục Người nổi bật"
                : "Bạn được chọn trở thành Người nổi bật");
        TextView accept = view.findViewById(R.id.featuredAccept);
        accept.setText(accepted ? "Chọn ảnh" : "Đồng ý");
        accept.setEnabled(!respondingToInvite);
        View decline = view.findViewById(R.id.featuredDecline);
        decline.setVisibility(pending ? View.VISIBLE : View.GONE);
        decline.setEnabled(!respondingToInvite);
    }

    private void respondToFeaturedInvite(boolean accepted) {
        if (respondingToInvite || !"PENDING".equals(featuredInviteStatus)) return;
        respondingToInvite = true;
        renderFeaturedInvite();
        FeaturedService.respond(accepted).addOnCompleteListener(result -> {
            respondingToInvite = false;
            if (getView() == null || !isAdded()) return;
            if (result.isSuccessful()) {
                featuredInviteStatus = accepted ? "ACCEPTED" : "DECLINED";
                if (accepted && isResumed() && !isHidden()) chooseFeaturedPhoto();
            } else {
                Toast.makeText(requireContext(), FeaturedService.message(result.getException()), Toast.LENGTH_LONG).show();
            }
            renderFeaturedInvite();
        });
    }

    private void chooseFeaturedPhoto() {
        featuredPicker.launch(new Intent(requireContext(), FeaturedActivity.class)
                .putExtra(FeaturedActivity.EXTRA_PICK_PHOTO, true));
    }

    private void openFeatured() {
        startActivity(new Intent(requireContext(), FeaturedActivity.class));
    }

    private void initViews(View view) {
        imgAvatar = view.findViewById(R.id.imgAvatar);
        tvUserName = view.findViewById(R.id.tvUserName);
        tvUserEmail = view.findViewById(R.id.tvUserEmail);
        tvUserRole = view.findViewById(R.id.tvUserRole);
        tvCoinBalance = view.findViewById(R.id.tvCoinBalance);

        tvStatPhotos = view.findViewById(R.id.tvStatPhotos);
        tvStatFrames = view.findViewById(R.id.tvStatFrames);
        tvStatStickers = view.findViewById(R.id.tvStatStickers);

        btnDailyCheckin = view.findViewById(R.id.btnDailyCheckin);
        btnLogout = view.findViewById(R.id.btnLogout);
        btnNavSettings = view.findViewById(R.id.btnNavSettings);

        // Nạp trước dữ liệu từ Cache SharedPreferences để UI không bị trống
        String cachedName = prefs.getUserName();
        String cachedEmail = prefs.getUserEmail();
        String cachedRole = prefs.getUserRole();

        tvUserName.setText(cachedName != null && !cachedName.trim().isEmpty() ? cachedName : "Tên Tài Khoản");
        tvUserEmail.setText(cachedEmail != null && !cachedEmail.trim().isEmpty() ? cachedEmail : "Email Tài Khoản");
        tvUserRole.setText(cachedRole != null ? cachedRole : "Member");
    }

    private void setupListeners() {
        btnDailyCheckin.setOnClickListener(v -> {
            Intent intent = new Intent(requireContext(), DailyCheckinActivity.class);
            startActivity(intent);
        });

        btnLogout.setOnClickListener(v -> showLogoutConfirmationDialog());

        btnNavSettings.setOnClickListener(v -> {
            startActivity(new Intent(requireContext(), SettingsActivity.class));
        });
    }

    private void loadPhotoStats() {
        photoRepository.getCachedPhotos(new PhotoRepository.RepoCallback<List<Photo>>() {
            @Override
            public void onSuccess(List<Photo> photos) {
                if (isAdded() && tvStatPhotos != null) {
                    tvStatPhotos.setText(String.valueOf(photos != null ? photos.size() : 0));
                }
            }

            @Override
            public void onError(@NonNull String message) {
            }
        });
    }

    private void startRealtimeUserListener() {
        if (userRealtimeListener != null) {
            userRealtimeListener.remove();
        }

        userRealtimeListener = authRepository.listenCurrentUser(new AuthRepository.RepoCallback<User>() {
            @Override
            public void onSuccess(User user) {
                if (user != null && isAdded()) {
                    displayUser(user);
                }
            }

            @Override
            public void onError(@NonNull String message) {
                if (!isAdded()) return;
                authRepository.getCachedUser(new AuthRepository.RepoCallback<User>() {
                    @Override
                    public void onSuccess(User cachedUser) {
                        if (cachedUser != null && isAdded()) {
                            displayUser(cachedUser);
                        }
                    }

                    @Override
                    public void onError(@NonNull String localError) {
                    }
                });
            }
        });
    }

    private void displayUser(@NonNull User user) {
        if (user.getName() != null && !user.getName().trim().isEmpty()) {
            tvUserName.setText(user.getName());
        }
        if (user.getEmail() != null && !user.getEmail().trim().isEmpty()) {
            tvUserEmail.setText(user.getEmail());
        }

        if (user.isVIP()) {
            tvUserRole.setText("VIP Member");
        } else if (user.getRole() != null) {
            tvUserRole.setText(user.getRole());
        } else {
            tvUserRole.setText("Member");
        }

        tvCoinBalance.setText(NumberFormat.getNumberInstance(Locale.US).format(user.getCoins()));

        loadResourceStats(user);
    }

    private void loadResourceStats(@NonNull User user) {
        List<String> unlockedFrames = user.getUnlockedFrameIds() != null ? user.getUnlockedFrameIds() : new ArrayList<>();
        List<String> unlockedStickers = user.getUnlockedStickerIds() != null ? user.getUnlockedStickerIds() : new ArrayList<>();

        resourceRepository.getFrames(new ResourceRepository.ResourceCallback<List<Frame>>() {
            @Override
            public void onCacheLoaded(List<Frame> frames) {
                updateFrameCount(frames, unlockedFrames, user);
            }

            @Override
            public void onRemoteUpdated(List<Frame> frames) {
                updateFrameCount(frames, unlockedFrames, user);
            }

            @Override public void onRefreshError(String message) {}
            @Override public void onPersistenceError(String message) {}
            @Override public void onError(@NonNull String message) {}
        });

        resourceRepository.getStickers(new ResourceRepository.ResourceCallback<List<Sticker>>() {
            @Override
            public void onCacheLoaded(List<Sticker> stickers) {
                updateStickerCount(stickers, unlockedStickers, user);
            }

            @Override
            public void onRemoteUpdated(List<Sticker> stickers) {
                updateStickerCount(stickers, unlockedStickers, user);
            }

            @Override public void onRefreshError(String message) {}
            @Override public void onPersistenceError(String message) {}
            @Override public void onError(@NonNull String message) {}
        });
    }

    private void updateFrameCount(List<Frame> allFrames, List<String> unlockedIds, User user) {
        if (!isAdded() || tvStatFrames == null || allFrames == null) return;
        int count = 0;
        for (Frame f : allFrames) {
            if ("frame_none".equals(f.getId())) continue;
            if (ResourceStatusHelper.canUse(f.getId(), f.isVIP(), f.getPriceInCoins(), unlockedIds, user)) {
                count++;
            }
        }
        tvStatFrames.setText(String.valueOf(count));
    }

    private void updateStickerCount(List<Sticker> allStickers, List<String> unlockedIds, User user) {
        if (!isAdded() || tvStatStickers == null || allStickers == null) return;
        int count = 0;
        for (Sticker s : allStickers) {
            if (ResourceStatusHelper.canUse(s.getId(), s.isVIP(), s.getPriceInCoins(), unlockedIds, user)) {
                count++;
            }
        }
        tvStatStickers.setText(String.valueOf(count));
    }

    private void showLogoutConfirmationDialog() {
        if (!isAdded()) return;
        CustomAlertDialog.showConfirm(requireContext(), "Đăng xuất", "Bạn có chắc muốn đăng xuất không?",
                "Đăng xuất", () -> handleLogout());
    }

    private void handleLogout() {
        authRepository.logout();
        if (getContext() != null) {
            Toast.makeText(getContext(), "Đã đăng xuất thành công!", Toast.LENGTH_SHORT).show();
            Intent intent = new Intent(getContext(), WelcomeActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            if (getActivity() != null) {
                getActivity().finish();
            }
        }
    }
}

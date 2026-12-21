package com.example.photoboothstudio.features.member;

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
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.data.remote.FirebaseAuthHelper;
import com.example.photoboothstudio.data.repository.PhotoRepository;
import com.example.photoboothstudio.features.camera.CameraActivity;
import com.example.photoboothstudio.features.shop.FrameShopActivity;
import com.example.photoboothstudio.models.Photo;

import java.util.List;

/**
 * GalleryActivity - Kho Ảnh cá nhân của Member.
 *
 * Luồng tải: hiện ngay ảnh từ cache Room (mở nhanh, dùng được khi mất mạng),
 * đồng thời đồng bộ từ Firestore rồi cập nhật lại danh sách.
 */
public class GalleryActivity extends AppCompatActivity {

    private static final int SPAN_COUNT = 3;

    private RecyclerView rvPhotos;
    private ProgressBar progressLoading;
    private TextView tvMessage;

    private GalleryAdapter adapter;
    private PhotoRepository photoRepository;

    // Đã đồng bộ xong từ Firestore chưa; nếu rồi thì bỏ qua kết quả cache đến muộn.
    private boolean syncCompleted;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!RoleManager.requireMember(this)) return;
        SystemBars.enableLight(this);
        setContentView(R.layout.activity_gallery);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0);

            LinearLayout bottomNav = findViewById(R.id.bottomNavigation);
            if (bottomNav != null) {
                bottomNav.setPadding(0, 0, 0, systemBars.bottom);
            }
            return insets;
        });

        photoRepository = PhotoRepository.getInstance(this);

        rvPhotos = findViewById(R.id.rvPhotos);
        progressLoading = findViewById(R.id.progressLoading);
        tvMessage = findViewById(R.id.tvMessage);

        ImageButton btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        adapter = new GalleryAdapter(this::onPhotoClicked);
        rvPhotos.setLayoutManager(new GridLayoutManager(this, SPAN_COUNT));
        rvPhotos.setAdapter(adapter);

        setupBottomNavigation();
    }

    private void setupBottomNavigation() {
        LinearLayout btnNavProfile = findViewById(R.id.btnNavProfile);
        LinearLayout btnNavCamera = findViewById(R.id.btnNavCamera);
        LinearLayout btnNavGallery = findViewById(R.id.btnNavGallery);
        LinearLayout btnNavShop = findViewById(R.id.btnNavShop);

        if (btnNavProfile != null) {
            btnNavProfile.setOnClickListener(v -> {
                Intent intent = new Intent(GalleryActivity.this, ProfileActivity.class);
                startActivity(intent);
                finish();
            });
        }

        if (btnNavCamera != null) {
            btnNavCamera.setOnClickListener(v -> {
                Intent intent = new Intent(GalleryActivity.this, CameraActivity.class);
                startActivity(intent);
            });
        }

        if (btnNavGallery != null) {
            btnNavGallery.setOnClickListener(v -> {
                Toast.makeText(this, "Bạn đang ở Thư viện", Toast.LENGTH_SHORT).show();
            });
        }

        if (btnNavShop != null) {
            btnNavShop.setOnClickListener(v -> {
                Intent intent = new Intent(GalleryActivity.this, FrameShopActivity.class);
                startActivity(intent);
                finish();
            });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (isFinishing()) return;
        loadPhotos();
    }

    private void loadPhotos() {
        if (!FirebaseAuthHelper.getInstance().isSignedIn()) {
            showMessage("Vui lòng đăng nhập để xem Thư viện.");
            return;
        }

        syncCompleted = false;
        if (adapter.getItemCount() == 0) {
            showLoading();
        }

        photoRepository.getCachedPhotos(new PhotoRepository.RepoCallback<List<Photo>>() {
            @Override
            public void onSuccess(List<Photo> cached) {
                if (isUnavailable() || syncCompleted || cached.isEmpty()) {
                    return;
                }
                adapter.setPhotos(cached);
                showList();
            }

            @Override
            public void onError(@NonNull String message) {
                // Cache lỗi thì chờ kết quả đồng bộ.
            }
        });

        photoRepository.syncPhotos(new PhotoRepository.RepoCallback<List<Photo>>() {
            @Override
            public void onSuccess(List<Photo> photos) {
                if (isUnavailable()) {
                    return;
                }
                syncCompleted = true;
                adapter.setPhotos(photos);
                if (photos.isEmpty()) {
                    showMessage("Kho Ảnh đang trống.\nHãy chụp ảnh và bấm Lưu ảnh để thêm vào đây.");
                } else {
                    showList();
                }
            }

            @Override
            public void onError(@NonNull String message) {
                if (isUnavailable()) {
                    return;
                }
                if (adapter.getItemCount() == 0) {
                    showMessage(message);
                } else {
                    // Đang hiện ảnh từ cache, chỉ báo nhẹ.
                    Toast.makeText(GalleryActivity.this, message, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void onPhotoClicked(@NonNull Photo photo) {
        Intent intent = new Intent(this, PhotoDetailActivity.class);
        intent.putExtra(PhotoDetailActivity.EXTRA_PHOTO, photo);
        startActivity(intent);
    }

    private boolean isUnavailable() {
        return isFinishing() || isDestroyed();
    }

    // ================= Trạng thái hiển thị =================

    private void showLoading() {
        progressLoading.setVisibility(View.VISIBLE);
        tvMessage.setVisibility(View.GONE);
    }

    private void showList() {
        progressLoading.setVisibility(View.GONE);
        tvMessage.setVisibility(View.GONE);
        rvPhotos.setVisibility(View.VISIBLE);
    }

    private void showMessage(String message) {
        progressLoading.setVisibility(View.GONE);
        rvPhotos.setVisibility(View.GONE);
        tvMessage.setText(message);
        tvMessage.setVisibility(View.VISIBLE);
    }
}

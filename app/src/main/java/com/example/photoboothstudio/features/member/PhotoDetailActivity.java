package com.example.photoboothstudio.features.member;

import com.example.photoboothstudio.utils.RoleManager;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.IntentCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.bumptech.glide.Glide;
import com.example.photoboothstudio.R;
import com.example.photoboothstudio.data.remote.FirebaseStorageHelper;
import com.example.photoboothstudio.data.repository.PhotoRepository;
import com.example.photoboothstudio.dialogs.CustomAlertDialog;
import com.example.photoboothstudio.models.Photo;
import com.example.photoboothstudio.utils.CameraUtils;
import com.example.photoboothstudio.utils.PermissionHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * PhotoDetailActivity - xem ảnh lớn trong Kho Ảnh, tải về máy, xóa và đổi quyền riêng tư.
 * Nhận Photo qua Intent (EXTRA_PHOTO); mọi thao tác dữ liệu đi qua PhotoRepository.
 */
import com.example.photoboothstudio.base.BaseActivity;

public class PhotoDetailActivity extends BaseActivity {

    public static final String EXTRA_PHOTO = "extra_photo";

    private static final String TAG = "PhotoDetailActivity";

    private ImageView ivPhoto;
    private ProgressBar progressBusy;
    private TextView tvDate;
    private MaterialSwitch switchPrivate;
    private MaterialButton btnDownload;
    private MaterialButton btnDelete;

    private PhotoRepository photoRepository;
    private Photo photo;

    // Đang xử lý (tải về / xóa / đổi quyền): khóa các nút và chặn nút Back.
    private boolean busy;
    // Đặt switch bằng code thì không kích hoạt listener.
    private boolean updatingSwitch;

    private final ActivityResultLauncher<String[]> storagePermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                if (PermissionHelper.hasStoragePermission(this)) {
                    downloadToDevice();
                } else {
                    CustomAlertDialog.showWarning(this, "Thiếu quyền bộ nhớ",
                            "Ứng dụng cần quyền lưu ảnh để ghi ảnh vào thư viện của máy.");
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!RoleManager.requireMember(this)) return;
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_photo_detail);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        photo = IntentCompat.getSerializableExtra(getIntent(), EXTRA_PHOTO, Photo.class);
        if (photo == null || photo.getId() == null) {
            Toast.makeText(this, "Không tìm thấy ảnh.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        photoRepository = PhotoRepository.getInstance(this);

        initViews();
        setupListeners();
        showPhoto();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (!busy) {
                    finish();
                }
            }
        });
    }

    private void initViews() {
        ivPhoto = findViewById(R.id.ivPhoto);
        progressBusy = findViewById(R.id.progressBusy);
        tvDate = findViewById(R.id.tvDate);
        switchPrivate = findViewById(R.id.switchPrivate);
        btnDownload = findViewById(R.id.btnDownload);
        btnDelete = findViewById(R.id.btnDelete);
    }

    private void setupListeners() {
        ImageButton btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> {
            if (!busy) {
                finish();
            }
        });

        btnDownload.setOnClickListener(v -> onDownloadClicked());
        btnDelete.setOnClickListener(v -> confirmDelete());
        switchPrivate.setOnCheckedChangeListener((button, isChecked) -> {
            if (!updatingSwitch) {
                changePrivacy(isChecked);
            }
        });
    }

    private void showPhoto() {
        Object glideModel;
        if ((photo.getStoragePath() == null || photo.getStoragePath().trim().isEmpty())
                && photo.getPhotoUrl() != null && !photo.getPhotoUrl().trim().isEmpty()) {
            glideModel = photo.getPhotoUrl();
        } else {
            glideModel = FirebaseStorageHelper.getInstance().resolveMemberPhotoReference(photo);
        }
        Glide.with(this)
                .load(glideModel)
                .error(R.drawable.ic_frame_none)
                .into(ivPhoto);

        tvDate.setText(new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                .format(new Date(photo.getCreatedAt())));
        setSwitchChecked(photo.isPrivate());
    }

    // ================= Tải về máy =================

    private void onDownloadClicked() {
        if (busy) {
            return;
        }
        if (PermissionHelper.hasStoragePermission(this)) {
            downloadToDevice();
        } else {
            storagePermissionLauncher.launch(PermissionHelper.storagePermissions());
        }
    }

    private void downloadToDevice() {
        if (busy) {
            return;
        }
        final boolean legacyUrlFallback =
                (photo.getStoragePath() == null || photo.getStoragePath().trim().isEmpty())
                        && photo.getPhotoUrl() != null && !photo.getPhotoUrl().trim().isEmpty();
        if (!legacyUrlFallback
                && (photo.getStoragePath() == null || photo.getStoragePath().trim().isEmpty())
                && (photo.getId() == null || photo.getOwnerId() == null)) {
            CustomAlertDialog.showError(this, "Tải ảnh thất bại", "Ảnh này thiếu storagePath và metadata legacy.");
            return;
        }

        setBusy(true);
        final Context appContext = getApplicationContext();

        new Thread(() -> {
            boolean saved = false;
            try {
                Object glideModel;
                if (legacyUrlFallback) {
                    glideModel = photo.getPhotoUrl();
                } else {
                    glideModel = FirebaseStorageHelper.getInstance().resolveMemberPhotoReference(photo);
                }
                Bitmap bitmap = Glide.with(appContext).asBitmap().load(glideModel).submit().get();
                saved = CameraUtils.saveBitmapToGallery(
                        appContext, bitmap, "photobooth_" + System.currentTimeMillis());
            } catch (Exception e) {
                Log.w(TAG, "Không tải được ảnh về máy", e);
            }
            final boolean success = saved;
            runOnUiThread(() -> {
                setBusy(false);
                if (success) {
                    CustomAlertDialog.showSuccess(this, "Đã tải ảnh",
                            "Ảnh đã được lưu vào thư viện: Pictures/PhotoboothStudio");
                } else {
                    CustomAlertDialog.showError(this, "Tải ảnh thất bại",
                            "Không thể tải ảnh về máy. Vui lòng kiểm tra mạng và thử lại.");
                }
            });
        }).start();
    }

    // ================= Xóa ảnh =================

    private void confirmDelete() {
        if (busy) {
            return;
        }
        CustomAlertDialog.showConfirm(this, "Xóa ảnh",
                "Ảnh sẽ bị xóa vĩnh viễn khỏi Kho Ảnh và không thể khôi phục.",
                "Xóa", this::deletePhoto);
    }

    private void deletePhoto() {
        setBusy(true);
        photoRepository.deletePhoto(photo, new PhotoRepository.RepoCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                Toast.makeText(PhotoDetailActivity.this, "Đã xóa ảnh.", Toast.LENGTH_SHORT).show();
                finish();
            }

            @Override
            public void onError(@NonNull String message) {
                setBusy(false);
                CustomAlertDialog.showError(PhotoDetailActivity.this, "Xóa ảnh thất bại", message);
            }
        });
    }

    // ================= Quyền riêng tư =================

    private void changePrivacy(boolean makePrivate) {
        setBusy(true);
        photoRepository.setPhotoPrivate(photo, makePrivate, new PhotoRepository.RepoCallback<Photo>() {
            @Override
            public void onSuccess(Photo updated) {
                photo = updated;
                setBusy(false);
                Toast.makeText(PhotoDetailActivity.this,
                        makePrivate ? "Ảnh đã chuyển sang riêng tư." : "Ảnh đã chuyển sang công khai.",
                        Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(@NonNull String message) {
                setBusy(false);
                setSwitchChecked(photo.isPrivate()); // hoàn lại trạng thái cũ
                CustomAlertDialog.showError(PhotoDetailActivity.this, "Không đổi được quyền", message);
            }
        });
    }

    private void setSwitchChecked(boolean checked) {
        updatingSwitch = true;
        switchPrivate.setChecked(checked);
        updatingSwitch = false;
    }

    // ================= Trạng thái bận =================

    private void setBusy(boolean value) {
        busy = value;
        progressBusy.setVisibility(value ? View.VISIBLE : View.GONE);
        btnDownload.setEnabled(!value);
        btnDelete.setEnabled(!value);
        switchPrivate.setEnabled(!value);
    }
}

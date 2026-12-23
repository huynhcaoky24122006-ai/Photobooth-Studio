package com.example.photoboothstudio.features.export;

import com.example.photoboothstudio.utils.SystemBars;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.photoboothstudio.MainActivity;
import com.example.photoboothstudio.R;
import com.example.photoboothstudio.data.local.SharedPrefManager;
import com.example.photoboothstudio.data.remote.FirebaseAuthHelper;
import com.example.photoboothstudio.data.repository.PhotoRepository;
import com.example.photoboothstudio.dialogs.CustomAlertDialog;
import com.example.photoboothstudio.features.admin.DashboardActivity;
import com.example.photoboothstudio.features.auth.WelcomeActivity;
import com.example.photoboothstudio.features.camera.CameraActivity;
import com.example.photoboothstudio.models.Photo;
import com.example.photoboothstudio.utils.CameraUtils;
import com.example.photoboothstudio.utils.CloudFunctionHelper;
import com.example.photoboothstudio.utils.PermissionHelper;
import com.google.android.material.button.MaterialButton;

/**
 * ResultActivity - hiển thị ảnh hoàn chỉnh, cho phép in và lưu ảnh về máy.
 * Với Member: bấm "Lưu ảnh" còn tải ảnh lên Kho Ảnh (Firebase) qua PhotoRepository.
 * Với Guest: tự gửi ảnh lên server để tạo mã QR tải ảnh có token và hết hạn sau ít phút.
 */
public class ResultActivity extends AppCompatActivity {

    public static final String EXTRA_IMAGE_PATH = "extra_image_path";

    private static final String TAG = "ResultActivity";
    private static final String PRINT_JOB_NAME = "Photobooth Studio";
    private static final int QR_SIZE = 640;

    private ImageView ivResult;
    private ImageView ivQrCode;
    private ProgressBar progressQr;
    private TextView tvQrCaption;
    private LinearLayout layoutQr;
    private Bitmap resultBitmap;
    private String imagePath;
    private boolean saving;
    // Ảnh này đã được tải lên Kho Ảnh chưa; tránh tải trùng khi bấm Lưu nhiều lần.
    private boolean cloudSaved;
    // Trạng thái mã QR của Guest.
    private boolean qrUploading;
    private boolean qrReady;

    private final ActivityResultLauncher<String[]> storagePermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                if (PermissionHelper.hasStoragePermission(this)) {
                    saveImageToGallery();
                } else {
                    CustomAlertDialog.showWarning(this, "Thiếu quyền bộ nhớ",
                            "Ứng dụng cần quyền lưu ảnh để ghi ảnh vào thư viện của máy.");
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SystemBars.enableLight(this);
        setContentView(R.layout.activity_result);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        ivResult = findViewById(R.id.ivResult);
        ivQrCode = findViewById(R.id.ivQrCode);
        progressQr = findViewById(R.id.progressQr);
        tvQrCaption = findViewById(R.id.tvQrCaption);
        layoutQr = findViewById(R.id.layoutQr);

        imagePath = getIntent().getStringExtra(EXTRA_IMAGE_PATH);
        // Giải mã bản preview vừa đủ hiển thị mượt mà; khi lưu vẫn dùng file gốc độ phân giải đầy đủ.
        resultBitmap = CameraUtils.decodeFile(imagePath, 2048);
        if (resultBitmap == null) {
            Toast.makeText(this, "Không tìm thấy ảnh kết quả.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        ivResult.setImageBitmap(resultBitmap);

        setupButtons();
        setupGuestQr();
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (!saving) {
                    navigateHome();
                }
            }
        });
    }

    private void setupButtons() {
        ImageButton btnBack = findViewById(R.id.btnBack);
        MaterialButton btnSave = findViewById(R.id.btnSave);
        MaterialButton btnPrint = findViewById(R.id.btnPrint);
        MaterialButton btnNewShot = findViewById(R.id.btnNewShot);

        btnBack.setOnClickListener(v -> navigateHome());
        btnSave.setOnClickListener(v -> onSaveClicked());
        btnPrint.setOnClickListener(v -> printImage());
        btnNewShot.setOnClickListener(v -> {
            Intent intent = new Intent(this, CameraActivity.class);
            startActivity(intent);
            finish();
        });
    }

    // ================= QR cho Guest =================

    /** Chỉ Guest mới có mã QR; Member xem ảnh trong Kho Ảnh nên không hiện khối này. */
    private void setupGuestQr() {
        String role = SharedPrefManager.getInstance(this).getUserRole();
        if (!"GUEST".equalsIgnoreCase(role)) {
            layoutQr.setVisibility(View.GONE);
            return;
        }
        layoutQr.setVisibility(View.VISIBLE);
        // Khi lỗi, bấm vào dòng chữ để thử lại.
        tvQrCaption.setOnClickListener(v -> {
            if (!qrUploading && !qrReady) {
                requestGuestQr();
            }
        });
        requestGuestQr();
    }

    private void requestGuestQr() {
        if (imagePath == null) {
            return;
        }
        qrUploading = true;
        ivQrCode.setImageDrawable(null);
        progressQr.setVisibility(View.VISIBLE);
        tvQrCaption.setText("Đang tạo mã QR...");

        CloudFunctionHelper.uploadGuestPhoto(imagePath, new CloudFunctionHelper.GuestUploadCallback() {
            @Override
            public void onSuccess(@NonNull String qrUrl, int ttlSeconds) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                qrUploading = false;
                progressQr.setVisibility(View.GONE);
                Bitmap qr = QRCodeGenerator.generate(qrUrl, QR_SIZE);
                if (qr == null) {
                    tvQrCaption.setText("Không tạo được mã QR. Bấm vào đây để thử lại.");
                    return;
                }
                qrReady = true;
                ivQrCode.setImageBitmap(qr);
                tvQrCaption.setText("Quét mã QR để tải ảnh (hiệu lực khoảng "
                        + Math.max(1, ttlSeconds / 60) + " phút)");
            }

            @Override
            public void onError(@NonNull String error) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                qrUploading = false;
                progressQr.setVisibility(View.GONE);
                tvQrCaption.setText(error + "\nBấm vào đây để thử lại.");
            }
        });
    }

    // ================= In ảnh =================

    /**
     * In ảnh kết quả bằng dịch vụ in của hệ thống (máy in mạng, Save as PDF...).
     * Dùng tên đầy đủ androidx.print.PrintHelper vì cùng tên với lớp trong project.
     */
    private void printImage() {
        if (resultBitmap == null || resultBitmap.isRecycled()) {
            Toast.makeText(this, "Không có ảnh để in.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            androidx.print.PrintHelper printer = new androidx.print.PrintHelper(this);
            printer.setScaleMode(androidx.print.PrintHelper.SCALE_MODE_FIT);
            printer.printBitmap(PRINT_JOB_NAME, resultBitmap);
        } catch (Exception e) {
            Log.w(TAG, "Không mở được dịch vụ in", e);
            CustomAlertDialog.showError(this, "Không thể in",
                    "Thiết bị không mở được dịch vụ in. Bạn có thể lưu ảnh rồi in từ ứng dụng khác.");
        }
    }

    // ================= Lưu ảnh =================

    private void onSaveClicked() {
        if (saving) {
            return;
        }
        if (PermissionHelper.hasStoragePermission(this)) {
            saveImageToGallery();
        } else {
            storagePermissionLauncher.launch(PermissionHelper.storagePermissions());
        }
    }

    /** Lưu vào thư viện máy từ file gốc (giữ nguyên độ phân giải & quality); nếu là Member thì tải lên Kho Ảnh. */
    private void saveImageToGallery() {
        if (imagePath == null || saving) {
            return;
        }
        saving = true;
        final String displayName = "photobooth_" + System.currentTimeMillis();

        new Thread(() -> {
            boolean success = CameraUtils.saveFileToGallery(
                    getApplicationContext(), imagePath, displayName);
            if (!success) {
                Bitmap fullBitmap = CameraUtils.decodeFile(imagePath, 0);
                if (fullBitmap != null) {
                    success = CameraUtils.saveBitmapToGallery(
                            getApplicationContext(), fullBitmap, displayName);
                    if (!fullBitmap.isRecycled()) {
                        fullBitmap.recycle();
                    }
                }
            }
            final boolean finalSuccess = success;
            runOnUiThread(() -> {
                if (!finalSuccess) {
                    saving = false;
                    CustomAlertDialog.showError(this, "Lưu ảnh thất bại",
                            "Không thể lưu ảnh vào bộ nhớ. Vui lòng thử lại.");
                } else if (shouldUploadToCloud()) {
                    uploadToCloud();
                } else {
                    saving = false;
                    CustomAlertDialog.showSuccess(this, "Đã lưu ảnh",
                            "Ảnh đã được lưu vào thư viện: Pictures/PhotoboothStudio");
                }
            });
        }).start();
    }

    /** Chỉ Member đã đăng nhập mới có Kho Ảnh; Guest và Admin thì không. */
    private boolean shouldUploadToCloud() {
        if (cloudSaved || imagePath == null) {
            return false;
        }
        String role = SharedPrefManager.getInstance(this).getUserRole();
        return "MEMBER".equalsIgnoreCase(role) && FirebaseAuthHelper.getInstance().isSignedIn();
    }

    private void uploadToCloud() {
        String defaultPrivacy = SharedPrefManager.getInstance(this).getDefaultPrivacy();
        boolean isPrivate = !"PUBLIC".equalsIgnoreCase(defaultPrivacy);
        PhotoRepository.getInstance(this).saveMemberPhoto(imagePath, isPrivate,
                new PhotoRepository.RepoCallback<Photo>() {
                    @Override
                    public void onSuccess(Photo photo) {
                        saving = false;
                        cloudSaved = true;
                        CustomAlertDialog.showSuccess(ResultActivity.this, "Đã lưu ảnh",
                                "Ảnh đã được lưu vào thư viện máy và Kho Ảnh của bạn.");
                    }

                    @Override
                    public void onError(@NonNull String message) {
                        saving = false;
                        CustomAlertDialog.showWarning(ResultActivity.this, "Chưa tải lên Kho Ảnh",
                                "Ảnh đã lưu vào thư viện máy nhưng chưa tải lên Kho Ảnh: " + message
                                        + "\nBạn có thể bấm Lưu ảnh để thử lại.");
                    }
                });
    }

    private void navigateHome() {
        String role = SharedPrefManager.getInstance(this).getUserRole();
        Intent intent;
        if ("GUEST".equalsIgnoreCase(role)) {
            intent = new Intent(this, WelcomeActivity.class);
        } else if ("ADMIN".equalsIgnoreCase(role)) {
            intent = new Intent(this, DashboardActivity.class);
        } else {
            intent = new Intent(this, MainActivity.class);
            intent.putExtra(MainActivity.EXTRA_INITIAL_TAB, MainActivity.TAB_PROFILE);
        }
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}

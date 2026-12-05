package com.example.photoboothstudio.features.export;

import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.util.Log;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.data.local.SharedPrefManager;
import com.example.photoboothstudio.data.remote.FirebaseAuthHelper;
import com.example.photoboothstudio.data.repository.PhotoRepository;
import com.example.photoboothstudio.dialogs.CustomAlertDialog;
import com.example.photoboothstudio.features.admin.DashboardActivity;
import com.example.photoboothstudio.features.auth.WelcomeActivity;
import com.example.photoboothstudio.features.camera.CameraActivity;
import com.example.photoboothstudio.features.member.ProfileActivity;
import com.example.photoboothstudio.models.Photo;
import com.example.photoboothstudio.utils.CameraUtils;
import com.example.photoboothstudio.utils.PermissionHelper;
import com.google.android.material.button.MaterialButton;

/**
 * ResultActivity - hiển thị ảnh hoàn chỉnh, mã QR, cho phép in và lưu ảnh về máy.
 * Với Member: bấm "Lưu ảnh" còn tải ảnh lên Kho Ảnh (Firebase) qua PhotoRepository.
 */
public class ResultActivity extends AppCompatActivity {

    public static final String EXTRA_IMAGE_PATH = "extra_image_path";

    private static final String TAG = "ResultActivity";
    private static final String PRINT_JOB_NAME = "Photobooth Studio";

    private ImageView ivResult;
    private ImageView ivQrCode;
    private Bitmap resultBitmap;
    private String imagePath;
    private boolean saving;
    // Ảnh này đã được tải lên Kho Ảnh chưa; tránh tải trùng khi bấm Lưu nhiều lần.
    private boolean cloudSaved;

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
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_result);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        ivResult = findViewById(R.id.ivResult);
        ivQrCode = findViewById(R.id.ivQrCode);

        imagePath = getIntent().getStringExtra(EXTRA_IMAGE_PATH);
        resultBitmap = CameraUtils.decodeFile(imagePath);
        if (resultBitmap == null) {
            Toast.makeText(this, "Không tìm thấy ảnh kết quả.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        ivResult.setImageBitmap(resultBitmap);

        // QR demo: nội dung sẽ được thay bằng link tải ảnh thật ở giai đoạn sau.
        String qrContent = "https://photobooth.studio/p/" + System.currentTimeMillis();
        Bitmap qrBitmap = QRCodeGenerator.generate(qrContent, 640);
        if (qrBitmap != null) {
            ivQrCode.setImageBitmap(qrBitmap);
        }

        setupButtons();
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

    /** Lưu vào thư viện máy; nếu là Member thì tiếp tục tải lên Kho Ảnh. */
    private void saveImageToGallery() {
        if (resultBitmap == null || saving) {
            return;
        }
        saving = true;
        final Bitmap bitmap = resultBitmap;
        final String displayName = "photobooth_" + System.currentTimeMillis();

        new Thread(() -> {
            boolean success = CameraUtils.saveBitmapToGallery(
                    getApplicationContext(), bitmap, displayName);
            runOnUiThread(() -> {
                if (!success) {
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
        // Mặc định riêng tư: chỉ chủ sở hữu xem được.
        PhotoRepository.getInstance(this).saveMemberPhoto(imagePath, true,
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
            intent = new Intent(this, ProfileActivity.class);
        }
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
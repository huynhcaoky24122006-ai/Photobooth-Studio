package com.example.photoboothstudio.features.member;

import com.example.photoboothstudio.utils.RoleManager;

import android.content.Intent;
import android.os.Bundle;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.data.local.SharedPrefManager;
import com.example.photoboothstudio.data.repository.AuthRepository;
import com.example.photoboothstudio.dialogs.CustomAlertDialog;
import com.example.photoboothstudio.features.auth.WelcomeActivity;
import com.example.photoboothstudio.features.camera.CameraActivity;
import com.example.photoboothstudio.features.rewards.DailyCheckinActivity;
import com.example.photoboothstudio.features.shop.FrameShopActivity;
import com.example.photoboothstudio.models.User;
import com.google.firebase.firestore.ListenerRegistration;

import java.text.NumberFormat;
import java.util.Locale;

/**
 * ProfileActivity quản lý thông tin tài khoản cá nhân,
 * hiển thị số xu hiện có (Realtime update), điểm danh nhận xu, đăng xuất và thanh điều hướng chính.
 */
import com.example.photoboothstudio.base.BaseActivity;

public class ProfileActivity extends BaseActivity {

    private ImageView imgAvatar;
    private TextView tvUserName, tvUserEmail, tvUserRole, tvCoinBalance;
    private LinearLayout btnDailyCheckin, btnLogout;
    private LinearLayout btnNavProfile, btnNavCamera, btnNavGallery, btnNavShop;

    private AuthRepository authRepository;
    private SharedPrefManager prefs;

    private ListenerRegistration userRealtimeListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!RoleManager.requireMember(this)) return;
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_profile);

        // Xử lý Edge-to-Edge: Kéo dài chiều cao + nền trắng của BottomNavigation xuống tận đáy màn hình
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0);

            LinearLayout bottomNav = findViewById(R.id.bottomNavigation);
            if (bottomNav != null) {
                bottomNav.setPadding(0, 0, 0, systemBars.bottom);
            }
            return insets;
        });

        authRepository = AuthRepository.getInstance(this);
        prefs = SharedPrefManager.getInstance(this);

        initViews();
        setupListeners();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (isFinishing()) return;
        startRealtimeUserListener();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (userRealtimeListener != null) {
            userRealtimeListener.remove();
            userRealtimeListener = null;
        }
    }

    private void initViews() {
        imgAvatar = findViewById(R.id.imgAvatar);
        tvUserName = findViewById(R.id.tvUserName);
        tvUserEmail = findViewById(R.id.tvUserEmail);
        tvUserRole = findViewById(R.id.tvUserRole);
        tvCoinBalance = findViewById(R.id.tvCoinBalance);

        btnDailyCheckin = findViewById(R.id.btnDailyCheckin);
        btnLogout = findViewById(R.id.btnLogout);

        btnNavProfile = findViewById(R.id.btnNavProfile);
        btnNavCamera = findViewById(R.id.btnNavCamera);
        btnNavGallery = findViewById(R.id.btnNavGallery);
        btnNavShop = findViewById(R.id.btnNavShop);

        // Nạp trước dữ liệu từ Cache SharedPreferences để UI không bị trống
        String cachedName = prefs.getUserName();
        String cachedEmail = prefs.getUserEmail();
        String cachedRole = prefs.getUserRole();

        tvUserName.setText(cachedName != null && !cachedName.trim().isEmpty() ? cachedName : "Tên Tài Khoản");
        tvUserEmail.setText(cachedEmail != null && !cachedEmail.trim().isEmpty() ? cachedEmail : "Email Tài Khoản");
        tvUserRole.setText(cachedRole != null ? cachedRole : "Member");
    }

    private void setupListeners() {
        // Mở màn hình điểm danh hàng ngày
        btnDailyCheckin.setOnClickListener(v -> {
            Intent intent = new Intent(ProfileActivity.this, DailyCheckinActivity.class);
            startActivity(intent);
        });

        ImageButton btnSettings = findViewById(R.id.btnSettings);
        if (btnSettings != null) {
            btnSettings.setOnClickListener(v -> {
                Intent intent = new Intent(ProfileActivity.this, com.example.photoboothstudio.features.settings.SettingsActivity.class);
                startActivity(intent);
            });
        }

        // Đăng xuất tài khoản
        btnLogout.setOnClickListener(v -> showLogoutConfirmationDialog());

        // Thanh điều hướng (Bottom Navigation)
        btnNavProfile.setOnClickListener(v -> {
            Toast.makeText(this, "Bạn đang ở trang Profile", Toast.LENGTH_SHORT).show();
        });

        btnNavCamera.setOnClickListener(v -> {
            Intent intent = new Intent(ProfileActivity.this, CameraActivity.class);
            startActivity(intent);
        });

        btnNavGallery.setOnClickListener(v -> {
            Intent intent = new Intent(ProfileActivity.this, GalleryActivity.class);
            startActivity(intent);
        });

        btnNavShop.setOnClickListener(v -> {
            Intent intent = new Intent(ProfileActivity.this, FrameShopActivity.class);
            startActivity(intent);
        });
    }

    /**
     * Lắng nghe Realtime tự động các thay đổi từ Firestore.
     * Bất kể số Xu hay VIP được thay đổi ở đâu (App, Admin, Cloud Function), UI nhảy số ngay lập tức!
     */
    private void startRealtimeUserListener() {
        if (userRealtimeListener != null) {
            userRealtimeListener.remove();
        }

        userRealtimeListener = authRepository.listenCurrentUser(new AuthRepository.RepoCallback<User>() {
            @Override
            public void onSuccess(User user) {
                if (user != null) {
                    displayUser(user);
                }
            }

            @Override
            public void onError(@NonNull String message) {
                // Nếu mất mạng, lấy dữ liệu cache từ Room local
                authRepository.getCachedUser(new AuthRepository.RepoCallback<User>() {
                    @Override
                    public void onSuccess(User cachedUser) {
                        if (cachedUser != null) {
                            displayUser(cachedUser);
                        }
                    }

                    @Override
                    public void onError(@NonNull String localError) {
                        // Giữ nguyên dữ liệu cache cơ bản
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
    }

    private void showLogoutConfirmationDialog() {
        CustomAlertDialog.showConfirm(this, "Đăng xuất", "Bạn có chắc muốn đăng xuất không?",
                "Đăng xuất", () -> handleLogout());
    }

    private void handleLogout() {
        authRepository.logout();
        Toast.makeText(this, "Đã đăng xuất thành công!", Toast.LENGTH_SHORT).show();

        Intent intent = new Intent(ProfileActivity.this, WelcomeActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}

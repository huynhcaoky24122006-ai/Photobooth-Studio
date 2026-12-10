package com.example.photoboothstudio.features.member;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.data.local.SharedPrefManager;
import com.example.photoboothstudio.data.repository.AuthRepository;
import com.example.photoboothstudio.dialogs.CustomAlertDialog;
import com.example.photoboothstudio.features.auth.WelcomeActivity;
import com.example.photoboothstudio.features.rewards.DailyCheckinActivity;
import com.example.photoboothstudio.models.User;
import com.google.firebase.firestore.ListenerRegistration;

import java.text.NumberFormat;
import java.util.Locale;

public class ProfileFragment extends Fragment {

    private ImageView imgAvatar;
    private TextView tvUserName, tvUserEmail, tvUserRole, tvCoinBalance;
    private LinearLayout btnDailyCheckin, btnLogout;

    private AuthRepository authRepository;
    private SharedPrefManager prefs;
    private ListenerRegistration userRealtimeListener;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_profile, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        authRepository = AuthRepository.getInstance(requireContext());
        prefs = SharedPrefManager.getInstance(requireContext());

        initViews(view);
        setupListeners();
    }

    @Override
    public void onStart() {
        super.onStart();
        startRealtimeUserListener();
    }

    @Override
    public void onStop() {
        super.onStop();
        if (userRealtimeListener != null) {
            userRealtimeListener.remove();
            userRealtimeListener = null;
        }
    }

    private void initViews(View view) {
        imgAvatar = view.findViewById(R.id.imgAvatar);
        tvUserName = view.findViewById(R.id.tvUserName);
        tvUserEmail = view.findViewById(R.id.tvUserEmail);
        tvUserRole = view.findViewById(R.id.tvUserRole);
        tvCoinBalance = view.findViewById(R.id.tvCoinBalance);

        btnDailyCheckin = view.findViewById(R.id.btnDailyCheckin);
        btnLogout = view.findViewById(R.id.btnLogout);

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

package com.example.photoboothstudio.features.rewards;

import android.os.Bundle;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.data.remote.FirebaseAuthHelper;
import com.example.photoboothstudio.data.remote.FirestoreHelper;
import com.example.photoboothstudio.dialogs.CustomAlertDialog;
import com.example.photoboothstudio.models.RewardClaim;
import com.example.photoboothstudio.utils.CoinManager;
import com.google.android.material.button.MaterialButton;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;

public class DailyCheckinActivity extends AppCompatActivity {
    private ProgressBar progressLoading;
    private TextView tvStatus;
    private LinearLayout layoutDays;
    private MaterialButton btnClaim;
    private CoinManager coinManager;
    private String uid;
    private boolean claimedToday;
    private int currentStreak;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_daily_checkin);

        progressLoading = findViewById(R.id.progressLoading);
        tvStatus = findViewById(R.id.tvStatus);
        layoutDays = findViewById(R.id.layoutDays);
        btnClaim = findViewById(R.id.btnClaim);
        ImageButton btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        coinManager = CoinManager.getInstance();
        uid = FirebaseAuthHelper.getInstance().getCurrentUid();
        setupSevenDays();
        btnClaim.setOnClickListener(v -> claimReward());
        loadStatus();
    }

    private void setupSevenDays() {
        layoutDays.removeAllViews();
        for (int i = 1; i <= 7; i++) {
            TextView day = new TextView(this);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(42), dp(42));
            params.setMargins(dp(4), dp(4), dp(4), dp(4));
            day.setLayoutParams(params);
            day.setGravity(Gravity.CENTER);
            day.setText(String.valueOf(i));
            day.setTextSize(14);
            day.setBackgroundResource(R.drawable.bg_badge_role);
            day.setTag(false);
            layoutDays.addView(day);
        }
    }

    private void loadStatus() {
        if (uid == null) {
            tvStatus.setText("Vui lòng đăng nhập.");
            btnClaim.setEnabled(false);
            progressLoading.setVisibility(View.GONE);
            return;
        }
        progressLoading.setVisibility(View.VISIBLE);
        btnClaim.setEnabled(false);

        coinManager.hasClaimedToday(uid, new FirestoreHelper.FirestoreCallback<Boolean>() {
            @Override public void onSuccess(Boolean claimed) {
                claimedToday = Boolean.TRUE.equals(claimed);
                btnClaim.setEnabled(!Boolean.TRUE.equals(claimed));
                tvStatus.setText(Boolean.TRUE.equals(claimed)
                        ? "Hôm nay đã điểm danh" : "Bạn chưa điểm danh hôm nay");
                loadHistory();
            }
            @Override public void onError(@NonNull String message) {
                progressLoading.setVisibility(View.GONE);
                tvStatus.setText(message);
            }
        });
    }

    private void loadHistory() {
        FirestoreHelper.getInstance().getClaimsOfUser(uid,
                new FirestoreHelper.FirestoreCallback<List<RewardClaim>>() {
                    @Override public void onSuccess(List<RewardClaim> claims) {
                        progressLoading.setVisibility(View.GONE);
                        Set<String> dates = new HashSet<>();
                        for (RewardClaim claim : claims) {
                            if (claim.getClaimDate() != null) dates.add(claim.getClaimDate());
                        }
                        currentStreak = computeCurrentStreak(dates);
                        int dayProgress = currentStreak % 7;
                        if (dayProgress == 0 && currentStreak > 0) {
                            dayProgress = 7;
                        }
                        for (int i = 0; i < layoutDays.getChildCount(); i++) {
                            TextView day = (TextView) layoutDays.getChildAt(i);
                            boolean done = i < dayProgress;
                            day.setAlpha(done ? 1f : 0.35f);
                            day.setTypeface(null, done ? Typeface.BOLD : Typeface.NORMAL);
                        }
                        tvStatus.setText((claimedToday ? "Hôm nay đã điểm danh" : "Bạn chưa điểm danh hôm nay")
                                + " | Streak: " + currentStreak + " ngày");
                    }
                    @Override public void onError(@NonNull String message) {
                        progressLoading.setVisibility(View.GONE);
                        tvStatus.setText(message);
                    }
                });
    }

    private void claimReward() {
        if (uid == null) return;
        btnClaim.setEnabled(false);
        progressLoading.setVisibility(View.VISIBLE);
        coinManager.claimDailyReward(uid, new FirestoreHelper.FirestoreCallback<FirestoreHelper.DailyRewardResult>() {
            @Override public void onSuccess(FirestoreHelper.DailyRewardResult result) {
                progressLoading.setVisibility(View.GONE);
                btnClaim.setEnabled(false);
                claimedToday = true;
                currentStreak = result.streak;
                tvStatus.setText("Nhận " + result.rewardCoins + " Xu | Số dư: "
                        + result.newBalance + " | Day " + (result.dayIndex + 1)
                        + "/7 | Streak: " + result.streak);
                CustomAlertDialog.showSuccess(DailyCheckinActivity.this, "Điểm danh thành công",
                        "Bạn nhận " + result.rewardCoins + " Xu\nSố dư mới: " + result.newBalance
                                + "\nNgày: " + (result.dayIndex + 1) + "/7"
                                + "\nStreak: " + result.streak);
                loadHistory();
            }
            @Override public void onError(@NonNull String message) {
                progressLoading.setVisibility(View.GONE);
                if (message != null && (message.contains("đã điểm danh") || message.contains("ALREADY_EXISTS"))) {
                    claimedToday = true;
                    btnClaim.setEnabled(false);
                    tvStatus.setText("Hôm nay đã điểm danh | Streak: " + currentStreak + " ngày");
                    loadHistory();
                } else {
                    btnClaim.setEnabled(true);
                    tvStatus.setText(message);
                }
                if (message != null && message.contains("đã điểm danh")) {
                    CustomAlertDialog.showWarning(DailyCheckinActivity.this, "Đã điểm danh", message);
                }
            }
        });
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private int computeCurrentStreak(@NonNull Set<String> claimedDates) {
        if (claimedDates.isEmpty()) return 0;
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        sdf.setLenient(false);
        try {
            Date todayDate = sdf.parse(FirestoreHelper.getTodayDate());
            if (todayDate == null) return 0;
            Calendar calendar = Calendar.getInstance();
            calendar.setTime(todayDate);
            String today = sdf.format(calendar.getTime());
            if (!claimedDates.contains(today)) {
                calendar.add(Calendar.DAY_OF_YEAR, -1);
            }
            int streak = 0;
            while (streak < 365) {
                String key = sdf.format(calendar.getTime());
                if (!claimedDates.contains(key)) break;
                streak++;
                calendar.add(Calendar.DAY_OF_YEAR, -1);
            }
            return streak;
        } catch (ParseException e) {
            return 0;
        }
    }
}
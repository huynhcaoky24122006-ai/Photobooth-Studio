package com.example.photoboothstudio.features.rewards;

import com.example.photoboothstudio.utils.SystemBars;
import com.example.photoboothstudio.utils.RoleManager;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.data.remote.FirebaseAuthHelper;
import com.example.photoboothstudio.data.remote.FirestoreHelper;
import com.example.photoboothstudio.dialogs.CustomAlertDialog;
import com.example.photoboothstudio.models.RewardClaim;
import com.example.photoboothstudio.models.User;
import com.example.photoboothstudio.utils.CoinManager;
import com.google.android.material.button.MaterialButton;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class DailyCheckinActivity extends AppCompatActivity {
    private ProgressBar progressLoading;
    private TextView tvStatus;
    private TextView tvTodayReward;
    private TextView tvStreak;
    private TextView tvNewBalance;
    private LinearLayout layoutDays;
    private MaterialButton btnClaim;
    private CoinManager coinManager;
    private String uid;
    private boolean claimedToday;
    private int currentStreak;
    private final List<DayCell> dayCells = new ArrayList<>();

    private static class DayCell {
        final View root;
        final TextView tvDay;
        final TextView tvState;
        final ImageView ivCheck;

        DayCell(View root, TextView tvDay, TextView tvState, ImageView ivCheck) {
            this.root = root;
            this.tvDay = tvDay;
            this.tvState = tvState;
            this.ivCheck = ivCheck;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!RoleManager.requireMember(this)) return;
        SystemBars.enableLight(this);
        setContentView(R.layout.activity_daily_checkin);
        // Edge-to-edge: keep the header and the claim button clear of the status / navigation bars.
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            androidx.core.graphics.Insets bars =
                    insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        progressLoading = findViewById(R.id.progressLoading);
        tvStatus = findViewById(R.id.tvStatus);
        tvTodayReward = findViewById(R.id.tvTodayReward);
        tvStreak = findViewById(R.id.tvStreak);
        tvNewBalance = findViewById(R.id.tvNewBalance);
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
        dayCells.clear();
        for (int i = 1; i <= 7; i++) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER);
            card.setBackgroundResource(R.drawable.bg_checkin_day_idle);

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(90), 1f);
            params.setMargins(dp(2), dp(2), dp(2), dp(2));
            card.setLayoutParams(params);
            card.setPadding(dp(2), dp(6), dp(2), dp(6));

            TextView tvDay = new TextView(this);
            tvDay.setText("Ngày " + i);
            tvDay.setTextSize(11);
            tvDay.setTextColor(getColor(R.color.deep_teal));
            tvDay.setTypeface(null, Typeface.BOLD);
            tvDay.setGravity(Gravity.CENTER);

            ImageView ivCheck = new ImageView(this);
            ivCheck.setImageResource(android.R.drawable.checkbox_on_background);
            ivCheck.setVisibility(View.GONE);
            LinearLayout.LayoutParams imgParams = new LinearLayout.LayoutParams(dp(18), dp(18));
            imgParams.setMargins(0, dp(2), 0, dp(2));
            ivCheck.setLayoutParams(imgParams);

            TextView tvState = new TextView(this);
            tvState.setText("Chờ");
            tvState.setTextSize(10);
            tvState.setTextColor(getColor(R.color.gray_dark));
            tvState.setGravity(Gravity.CENTER);

            card.addView(tvDay);
            card.addView(ivCheck);
            card.addView(tvState);
            layoutDays.addView(card);
            dayCells.add(new DayCell(card, tvDay, tvState, ivCheck));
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
        tvTodayReward.setText("Nhận thưởng qua check-in");

        // Tải số dư xu hiện tại
        coinManager.getUser(uid, new FirestoreHelper.FirestoreCallback<User>() {
            @Override
            public void onSuccess(User user) {
                if (user != null) {
                    tvNewBalance.setText(user.getCoins() + " Xu");
                }
            }

            @Override
            public void onError(@NonNull String message) {
            }
        });

        coinManager.hasClaimedToday(uid, new FirestoreHelper.FirestoreCallback<Boolean>() {
            @Override public void onSuccess(Boolean claimed) {
                claimedToday = Boolean.TRUE.equals(claimed);
                btnClaim.setEnabled(!claimedToday);
                btnClaim.setAlpha(claimedToday ? 0.5f : 1f);
                if (claimedToday) {
                    btnClaim.setText("Hôm nay đã điểm danh");
                    tvTodayReward.setText("Đã điểm danh hôm nay");
                } else {
                    btnClaim.setText("Điểm danh ngay");
                }
                tvStatus.setText(claimedToday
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
                        tvStreak.setText(currentStreak + " ngày");
                        int dayProgress = currentStreak % 7;
                        if (dayProgress == 0 && currentStreak > 0) {
                            dayProgress = 7;
                        }
                        int todayIndex = Math.min(6, Math.max(0, dayProgress));
                        for (int i = 0; i < dayCells.size(); i++) {
                            DayCell day = dayCells.get(i);
                            boolean done = i < dayProgress;
                            boolean isToday = i == todayIndex && !claimedToday;
                            day.root.setBackgroundResource(done
                                    ? R.drawable.bg_checkin_day_claimed
                                    : (isToday ? R.drawable.bg_checkin_day_today : R.drawable.bg_checkin_day_idle));
                            day.root.setAlpha(done || isToday ? 1f : 0.65f);
                            day.ivCheck.setVisibility(done ? View.VISIBLE : View.GONE);
                            day.tvState.setText(done ? "Đã nhận" : (isToday ? "Hôm nay" : "Chờ"));
                            day.tvDay.setTextColor(getColor(done || isToday ? R.color.deep_teal : R.color.gray_dark));
                            day.tvState.setTextColor(getColor(done || isToday ? R.color.deep_teal : R.color.gray_dark));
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
        if (uid == null || claimedToday) return;

        btnClaim.setEnabled(false);
        btnClaim.setAlpha(0.5f);
        progressLoading.setVisibility(View.VISIBLE);
        coinManager.claimDailyReward(uid, new FirestoreHelper.FirestoreCallback<FirestoreHelper.DailyRewardResult>() {
            @Override public void onSuccess(FirestoreHelper.DailyRewardResult result) {
                progressLoading.setVisibility(View.GONE);
                claimedToday = true;
                btnClaim.setEnabled(false);
                btnClaim.setAlpha(0.5f);
                btnClaim.setText("Hôm nay đã điểm danh");
                currentStreak = result.streak;
                tvStatus.setText("Nhận " + result.rewardCoins + " Xu | Số dư: "
                        + result.newBalance + " | Day " + (result.dayIndex + 1)
                        + "/7 | Streak: " + result.streak);
                tvTodayReward.setText("+" + result.rewardCoins + " Xu");
                tvStreak.setText(result.streak + " ngày");
                tvNewBalance.setText(result.newBalance + " Xu");
                CustomAlertDialog.showSuccess(DailyCheckinActivity.this, "Điểm danh thành công",
                        "Bạn nhận " + result.rewardCoins + " Xu\nSố dư mới: " + result.newBalance
                                + "\nNgày: " + (result.dayIndex + 1) + "/7"
                                + "\nStreak: " + result.streak);
                loadHistory();
            }
            @Override public void onError(@NonNull String message) {
                progressLoading.setVisibility(View.GONE);
                if (message != null && (message.contains("đã điểm danh") || message.contains("ALREADY_EXISTS") || message.contains("already"))) {
                    claimedToday = true;
                    btnClaim.setEnabled(false);
                    btnClaim.setAlpha(0.5f);
                    btnClaim.setText("Hôm nay đã điểm danh");
                    tvStatus.setText("Hôm nay đã điểm danh | Streak: " + currentStreak + " ngày");
                    CustomAlertDialog.showWarning(DailyCheckinActivity.this, "Đã điểm danh",
                            "Hôm nay bạn đã điểm danh nhận xu rồi. Hãy quay lại vào ngày mai nhé!");
                    loadHistory();
                } else {
                    btnClaim.setEnabled(true);
                    btnClaim.setAlpha(1f);
                    tvStatus.setText(message);
                    CustomAlertDialog.showWarning(DailyCheckinActivity.this, "Thông báo", message);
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

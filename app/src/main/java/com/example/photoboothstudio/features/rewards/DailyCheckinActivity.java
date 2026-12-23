package com.example.photoboothstudio.features.rewards;

import android.content.Intent;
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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.data.remote.FirebaseAuthHelper;
import com.example.photoboothstudio.data.remote.FirestoreHelper;
import com.example.photoboothstudio.dialogs.CustomAlertDialog;
import com.example.photoboothstudio.features.camera.CameraActivity;
import com.example.photoboothstudio.features.member.GalleryActivity;
import com.example.photoboothstudio.models.DailyMission;
import com.example.photoboothstudio.models.RewardClaim;
import com.example.photoboothstudio.models.User;
import com.example.photoboothstudio.utils.CoinManager;
import com.example.photoboothstudio.utils.RoleManager;
import com.example.photoboothstudio.utils.SystemBars;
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
    private ProgressBar progressMissions;
    private TextView tvStatus;
    private TextView tvTodayReward;
    private TextView tvStreak;
    private TextView tvNewBalance;
    private TextView tvMissionSummary;
    private TextView tvMissionError;
    private LinearLayout layoutDays;
    private MaterialButton btnClaim;
    private RecyclerView rvDailyMissions;
    private DailyMissionAdapter missionAdapter;

    private CoinManager coinManager;
    private String uid;
    private boolean claimedToday;
    private int currentStreak;
    private boolean firstResume = true;
    private final List<DailyMission> missionList = new ArrayList<>();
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

        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            androidx.core.graphics.Insets bars =
                    insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        progressLoading = findViewById(R.id.progressLoading);
        progressMissions = findViewById(R.id.progressMissions);
        tvStatus = findViewById(R.id.tvStatus);
        tvTodayReward = findViewById(R.id.tvTodayReward);
        tvStreak = findViewById(R.id.tvStreak);
        tvNewBalance = findViewById(R.id.tvNewBalance);
        tvMissionSummary = findViewById(R.id.tvMissionSummary);
        tvMissionError = findViewById(R.id.tvMissionError);
        layoutDays = findViewById(R.id.layoutDays);
        btnClaim = findViewById(R.id.btnClaim);
        rvDailyMissions = findViewById(R.id.rvDailyMissions);

        ImageButton btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        coinManager = CoinManager.getInstance();
        uid = FirebaseAuthHelper.getInstance().getCurrentUid();

        setupSevenDays();
        setupMissionsList();
        btnClaim.setOnClickListener(v -> claimReward());
        loadStatus();
        loadMissions();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (firstResume) {
            firstResume = false;
            return;
        }
        if (uid != null) {
            loadMissions();
        }
    }

    private void setupMissionsList() {
        missionAdapter = new DailyMissionAdapter(new DailyMissionAdapter.OnMissionActionListener() {
            @Override
            public void onClaimClick(@NonNull DailyMission mission) {
                claimMission(mission);
            }

            @Override
            public void onGoClick(@NonNull DailyMission mission) {
                navigateForMission(mission);
            }
        });
        rvDailyMissions.setLayoutManager(new LinearLayoutManager(this));
        rvDailyMissions.setAdapter(missionAdapter);
    }

    private void navigateForMission(@NonNull DailyMission mission) {
        String id = mission.getId();
        if ("public_1_photo".equals(id)) {
            startActivity(new Intent(this, GalleryActivity.class));
        } else {
            startActivity(new Intent(this, CameraActivity.class));
        }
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

        coinManager.getUser(uid, new FirestoreHelper.FirestoreCallback<User>() {
            @Override
            public void onSuccess(User user) {
                if (isFinishing() || isDestroyed()) return;
                if (user != null) {
                    tvNewBalance.setText(user.getCoins() + " Xu");
                }
            }

            @Override
            public void onError(@NonNull String message) {
            }
        });

        coinManager.hasClaimedToday(uid, new FirestoreHelper.FirestoreCallback<Boolean>() {
            @Override
            public void onSuccess(Boolean claimed) {
                if (isFinishing() || isDestroyed()) return;
                claimedToday = Boolean.TRUE.equals(claimed);
                btnClaim.setEnabled(!claimedToday);
                btnClaim.setAlpha(claimedToday ? 0.5f : 1f);
                if (claimedToday) {
                    btnClaim.setText("Hôm nay đã điểm danh");
                    tvTodayReward.setText("Đã điểm danh hôm nay");
                } else {
                    btnClaim.setText("Điểm danh ngay");
                }
                updateBannerStatus();
                loadHistory();
            }

            @Override
            public void onError(@NonNull String message) {
                if (isFinishing() || isDestroyed()) return;
                progressLoading.setVisibility(View.GONE);
                tvStatus.setText(message);
            }
        });
    }

    private void loadHistory() {
        FirestoreHelper.getInstance().getClaimsOfUser(uid,
                new FirestoreHelper.FirestoreCallback<List<RewardClaim>>() {
                    @Override
                    public void onSuccess(List<RewardClaim> claims) {
                        if (isFinishing() || isDestroyed()) return;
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
                        updateBannerStatus();
                    }

                    @Override
                    public void onError(@NonNull String message) {
                        if (isFinishing() || isDestroyed()) return;
                        progressLoading.setVisibility(View.GONE);
                        tvStatus.setText(message);
                    }
                });
    }

    private void loadMissions() {
        if (uid == null) {
            tvMissionError.setVisibility(View.VISIBLE);
            tvMissionError.setText("Vui lòng đăng nhập để xem nhiệm vụ.");
            return;
        }
        progressMissions.setVisibility(View.VISIBLE);
        tvMissionError.setVisibility(View.GONE);

        coinManager.getDailyMissions(uid,
                new FirestoreHelper.FirestoreCallback<FirestoreHelper.DailyMissionsResult>() {
                    @Override
                    public void onSuccess(FirestoreHelper.DailyMissionsResult result) {
                        if (isFinishing() || isDestroyed()) return;
                        progressMissions.setVisibility(View.GONE);
                        missionList.clear();
                        if (result.missions != null) {
                            missionList.addAll(result.missions);
                        }
                        missionAdapter.setItems(missionList);
                        tvNewBalance.setText(result.coins + " Xu");
                        updateMissionSummary();
                        updateBannerStatus();
                    }

                    @Override
                    public void onError(@NonNull String message) {
                        if (isFinishing() || isDestroyed()) return;
                        progressMissions.setVisibility(View.GONE);
                        tvMissionError.setVisibility(View.VISIBLE);
                        tvMissionError.setText(message);
                    }
                });
    }

    private void claimMission(@NonNull DailyMission mission) {
        if (uid == null || !mission.canClaim()) return;

        missionAdapter.setClaimingMissionId(mission.getId());
        coinManager.claimMissionReward(uid, mission.getId(),
                new FirestoreHelper.FirestoreCallback<FirestoreHelper.MissionClaimResult>() {
                    @Override
                    public void onSuccess(FirestoreHelper.MissionClaimResult result) {
                        if (isFinishing() || isDestroyed()) return;
                        missionAdapter.setClaimingMissionId(null);
                        missionAdapter.markClaimed(mission.getId());
                        for (DailyMission item : missionList) {
                            if (mission.getId().equals(item.getId())) {
                                item.setClaimed(true);
                                break;
                            }
                        }
                        tvNewBalance.setText(result.newBalance + " Xu");
                        updateMissionSummary();
                        updateBannerStatus();
                        CustomAlertDialog.showSuccess(
                                DailyCheckinActivity.this,
                                "Nhận thưởng thành công",
                                "Hoàn thành: " + mission.getTitle()
                                        + "\nBạn nhận +" + result.rewardCoins + " Xu"
                                        + "\nSố dư mới: " + result.newBalance + " Xu"
                        );
                    }

                    @Override
                    public void onError(@NonNull String message) {
                        if (isFinishing() || isDestroyed()) return;
                        missionAdapter.setClaimingMissionId(null);
                        if (message.contains("đã nhận") || message.contains("ALREADY_EXISTS") || message.contains("already")) {
                            CustomAlertDialog.showWarning(
                                    DailyCheckinActivity.this,
                                    "Đã nhận thưởng",
                                    "Bạn đã nhận thưởng nhiệm vụ này hôm nay rồi."
                            );
                            loadMissions();
                        } else {
                            CustomAlertDialog.showWarning(
                                    DailyCheckinActivity.this,
                                    "Không thể nhận thưởng",
                                    message
                            );
                        }
                    }
                });
    }

    private void updateMissionSummary() {
        int claimedCount = 0;
        for (DailyMission mission : missionList) {
            if (mission.isClaimed()) claimedCount++;
        }
        tvMissionSummary.setText(claimedCount + "/" + missionList.size() + " đã nhận");
    }

    private void updateBannerStatus() {
        int claimableCount = 0;
        for (DailyMission mission : missionList) {
            if (mission.canClaim()) claimableCount++;
        }
        String base = claimedToday ? "Hôm nay đã điểm danh" : "Bạn chưa điểm danh hôm nay";
        if (claimableCount > 0) {
            tvStatus.setText(base + " | Có " + claimableCount + " nhiệm vụ chờ nhận thưởng!");
        } else {
            tvStatus.setText(base + " | Streak: " + currentStreak + " ngày");
        }
    }

    private void claimReward() {
        if (uid == null || claimedToday) return;

        btnClaim.setEnabled(false);
        btnClaim.setAlpha(0.5f);
        progressLoading.setVisibility(View.VISIBLE);
        coinManager.claimDailyReward(uid, new FirestoreHelper.FirestoreCallback<FirestoreHelper.DailyRewardResult>() {
            @Override
            public void onSuccess(FirestoreHelper.DailyRewardResult result) {
                if (isFinishing() || isDestroyed()) return;
                progressLoading.setVisibility(View.GONE);
                claimedToday = true;
                btnClaim.setEnabled(false);
                btnClaim.setAlpha(0.5f);
                btnClaim.setText("Hôm nay đã điểm danh");
                currentStreak = result.streak;
                tvTodayReward.setText("+" + result.rewardCoins + " Xu");
                tvStreak.setText(result.streak + " ngày");
                tvNewBalance.setText(result.newBalance + " Xu");
                updateBannerStatus();
                CustomAlertDialog.showSuccess(DailyCheckinActivity.this, "Điểm danh thành công",
                        "Bạn nhận " + result.rewardCoins + " Xu\nSố dư mới: " + result.newBalance
                                + "\nNgày: " + (result.dayIndex + 1) + "/7"
                                + "\nStreak: " + result.streak);
                loadHistory();
            }

            @Override
            public void onError(@NonNull String message) {
                if (isFinishing() || isDestroyed()) return;
                progressLoading.setVisibility(View.GONE);
                if (message.contains("đã điểm danh") || message.contains("ALREADY_EXISTS") || message.contains("already")) {
                    claimedToday = true;
                    btnClaim.setEnabled(false);
                    btnClaim.setAlpha(0.5f);
                    btnClaim.setText("Hôm nay đã điểm danh");
                    updateBannerStatus();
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
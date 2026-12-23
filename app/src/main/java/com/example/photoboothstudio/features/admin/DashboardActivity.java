package com.example.photoboothstudio.features.admin;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.features.camera.CameraActivity;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.firestore.AggregateSource;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;

public class DashboardActivity extends AdminActivity {
    private final TextView[] totals = new TextView[4];

    @Override protected void showAdminContent() {
        content.removeAllViews();
        addHeader();

        LinearLayout statistics = new LinearLayout(this);
        statistics.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label(statistics, "Tổng quan", 21);
        title.setTypeface(null, Typeface.BOLD);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        TextView reload = label(statistics, "Làm mới", 14);
        reload.setTypeface(null, Typeface.BOLD);
        reload.setGravity(Gravity.CENTER);
        reload.setMinHeight(dp(48));
        reload.setPadding(dp(12), 0, dp(4), 0);
        reload.setOnClickListener(v -> refreshCounts());
        addBlock(content, statistics, 16);

        LinearLayout top = new LinearLayout(this);
        top.setBaselineAligned(false);
        addMetric(top, 0, "Thành viên", R.drawable.ic_nav_profile, SAGE, 0);
        addMetric(top, 1, "Thành viên VIP", R.drawable.ic_star, 0xFFF8EDCC, 10);
        addBlock(content, top, 2);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setBaselineAligned(false);
        addMetric(bottom, 2, "Khung ảnh", R.drawable.ic_layout_2x2, PEACH, 0);
        addMetric(bottom, 3, "Sticker", R.drawable.ic_nav_shop, 0xFFEAE7F3, 10);
        addBlock(content, bottom, 10);

        TextView actions = new TextView(this);
        actions.setText("Thao tác");
        actions.setTextColor(INK);
        actions.setTextSize(21);
        actions.setTypeface(null, Typeface.BOLD);
        addBlock(content, actions, 22);
        addNavigation("Quản lý thành viên", R.drawable.ic_nav_profile, SAGE,
                () -> startActivity(new Intent(this, UserMgmtActivity.class)));
        addNavigation("Đăng khung ảnh / sticker", R.drawable.ic_nav_gallery, PEACH,
                () -> startActivity(new Intent(this, ResourceMgmtActivity.class)));
        addNavigation("Camera Preview", R.drawable.ic_nav_camera, 0xFFEAE7F3,
                () -> {
                    if (canAct()) startActivity(new Intent(this, CameraActivity.class)
                            .putExtra(CameraActivity.EXTRA_ADMIN_PREVIEW, true));
                });
        MaterialButton logout = actionButton(content, "Đăng xuất", false, this::logout);
        logout.setIconResource(R.drawable.ic_logout);
        logout.setIconTint(ColorStateList.valueOf(INK));
        logout.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        refreshCounts();
    }

    private void addHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackground(shape(INK, 24, 0));
        header.setPadding(dp(20), dp(20), dp(16), dp(20));

        LinearLayout heading = column();
        header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        TextView name = label(heading, "Photobooth Studio", 14);
        name.setTextColor(0xFFFFB39E);
        name.setTypeface(null, Typeface.BOLD);
        TextView title = label(heading, "Quản trị", 34);
        title.setTextColor(WHITE);
        title.setTypeface(null, Typeface.BOLD);

        ImageView camera = icon(R.drawable.ic_nav_camera, 0xFFFFC6B5);
        camera.setBackground(shape(0xFF34545C, 20, 0xFF527078));
        camera.setPadding(dp(15), dp(15), dp(15), dp(15));
        header.addView(camera, new LinearLayout.LayoutParams(dp(64), dp(64)));
        addBlock(content, header, 0);
    }

    private void addMetric(LinearLayout row, int index, String title, int drawable, int color, int gap) {
        LinearLayout card = column();
        card.setPadding(dp(14), dp(12), dp(12), dp(12));
        card.setBackground(shape(color, 18, 0));
        card.addView(icon(drawable, INK), new LinearLayout.LayoutParams(dp(23), dp(23)));
        totals[index] = label(card, "…", 29);
        totals[index].setTypeface(null, Typeface.BOLD);
        totals[index].setAccessibilityLiveRegion(TextView.ACCESSIBILITY_LIVE_REGION_POLITE);
        label(card, title, 14).setTextColor(MUTED);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, 1);
        params.setMarginStart(dp(gap));
        row.addView(card, params);
    }

    private void addNavigation(String title, int drawable, int color, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(10), dp(12), dp(10));
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x222B525E), shape(WHITE, 16, LINE), null));
        row.setOnClickListener(v -> action.run());
        row.setFocusable(true);
        row.setContentDescription(title);
        ImageView leading = icon(drawable, INK);
        leading.setBackground(shape(color, 12, 0));
        leading.setPadding(dp(9), dp(9), dp(9), dp(9));
        row.addView(leading, new LinearLayout.LayoutParams(dp(38), dp(38)));
        TextView text = label(row, title, 15);
        text.setTypeface(null, Typeface.BOLD);
        text.setPadding(dp(12), 0, dp(8), 0);
        text.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        ImageView arrow = icon(R.drawable.ic_arrow_back, MUTED);
        arrow.setRotation(180);
        row.addView(arrow, new LinearLayout.LayoutParams(dp(19), dp(19)));
        addBlock(content, row, 9);
    }

    private ImageView icon(int drawable, int tint) {
        ImageView icon = new ImageView(this);
        icon.setImageResource(drawable);
        icon.setColorFilter(tint);
        icon.setImportantForAccessibility(ImageView.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return icon;
    }

    private void refreshCounts() {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        Query members = db.collection("users").whereEqualTo("role", "MEMBER");
        count(totals[0], members);
        count(totals[1], members.whereEqualTo("vip", true));
        count(totals[2], db.collection("frames"));
        count(totals[3], db.collection("stickers"));
    }

    private void count(TextView value, Query query) {
        value.setTextSize(29);
        value.setText("…");
        query.count().get(AggregateSource.SERVER)
                .addOnSuccessListener(result -> {
                    value.setTextSize(29);
                    value.setText(String.valueOf(result.getCount()));
                })
                .addOnFailureListener(error -> {
                    value.setTextSize(15);
                    value.setText("Tải thất bại");
                });
    }
}

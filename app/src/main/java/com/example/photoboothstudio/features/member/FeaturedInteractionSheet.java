package com.example.photoboothstudio.features.member;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.data.remote.FeaturedService;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

final class FeaturedInteractionSheet {
    private final AppCompatActivity activity;
    private BottomSheetDialog dialog;
    private String publication;

    FeaturedInteractionSheet(AppCompatActivity activity) {
        this.activity = activity;
    }

    String publication() { return publication; }

    void close() {
        BottomSheetDialog current = dialog;
        clear();
        if (current != null) current.dismiss();
    }

    private void clear() {
        dialog = null;
        publication = null;
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private int color(int id) { return activity.getColor(id); }

    private LinearLayout column() {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.VERTICAL);
        return row;
    }

    private GradientDrawable rounded(int fill, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private TextView label(String text, int size, boolean bold) {
        TextView view = new TextView(activity);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color(R.color.deep_teal_dark));
        if (bold) view.setTypeface(null, Typeface.BOLD);
        return view;
    }

    private LinearLayout begin(DocumentSnapshot post, String title) {
        close();
        publication = post.getString("imageName");
        BottomSheetDialog current = new BottomSheetDialog(activity);
        dialog = current;
        LinearLayout body = column();
        body.setPadding(dp(18), dp(8), dp(18), dp(20));
        body.setBackground(rounded(color(R.color.white), 24));
        View handle = new View(activity);
        handle.setBackground(rounded(color(R.color.gray_light), 4));
        LinearLayout.LayoutParams handleParams = new LinearLayout.LayoutParams(dp(36), dp(4));
        handleParams.gravity = Gravity.CENTER_HORIZONTAL;
        handleParams.bottomMargin = dp(12);
        body.addView(handle, handleParams);

        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading = label(title, 22, true);
        header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        TextView close = label("×", 25, true);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("Đóng");
        close.setOnClickListener(v -> current.dismiss());
        header.addView(close, new LinearLayout.LayoutParams(dp(44), dp(44)));
        body.addView(header);
        current.setContentView(body);
        current.setOnDismissListener(ignored -> {
            if (dialog == current) clear();
        });
        return body;
    }

    private void show() {
        dialog.show();
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    private LinearLayout scrollItems(LinearLayout body) {
        ScrollView scroll = new ScrollView(activity);
        LinearLayout items = column();
        scroll.addView(items);
        int height = Math.min(dp(350), activity.getResources().getDisplayMetrics().heightPixels / 3);
        body.addView(scroll, new LinearLayout.LayoutParams(-1, height));
        return items;
    }

    private void status(LinearLayout items, String message) {
        TextView text = label(message, 14, false);
        text.setTextColor(color(R.color.gray_dark));
        text.setGravity(Gravity.CENTER);
        text.setPadding(dp(8), dp(24), dp(8), dp(24));
        items.addView(text, new LinearLayout.LayoutParams(-1, -2));
    }

    private LinearLayout personRow(String name) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));
        String safeName = name == null || name.trim().isEmpty() ? "Thành viên" : name.trim();
        TextView avatar = label(safeName.substring(0, safeName.offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.ROOT), 16, true);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(rounded(color(R.color.avatar_bg), 24));
        row.addView(avatar, new LinearLayout.LayoutParams(dp(42), dp(42)));
        return row;
    }

    private LinearLayout personContent(LinearLayout row) {
        LinearLayout content = column();
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
        params.setMarginStart(dp(12));
        row.addView(content, params);
        return content;
    }

    void openPicker(DocumentSnapshot post, FeaturedReaction selected, Consumer<FeaturedReaction> action) {
        LinearLayout body = begin(post, "Chọn cảm xúc");
        FeaturedReaction[] reactions = FeaturedReaction.values();
        for (int start = 0; start < reactions.length; start += 4) {
            LinearLayout row = new LinearLayout(activity);
            row.setGravity(Gravity.CENTER);
            for (int i = start; i < Math.min(start + 4, reactions.length); i++) {
                FeaturedReaction reaction = reactions[i];
                LinearLayout option = column();
                option.setGravity(Gravity.CENTER);
                option.setPadding(dp(3), dp(10), dp(3), dp(10));
                if (selected == reaction) option.setBackground(rounded(color(R.color.gray_light), 16));
                TextView icon = label(reaction.icon, 31, false);
                icon.setGravity(Gravity.CENTER);
                option.addView(icon);
                TextView caption = label(reaction.label, 11, false);
                caption.setGravity(Gravity.CENTER);
                option.addView(caption);
                option.setContentDescription("React " + reaction.label);
                option.setOnClickListener(v -> {
                    close();
                    action.accept(selected == reaction ? null : reaction);
                });
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(86), 1);
                params.setMargins(dp(2), dp(3), dp(2), dp(3));
                row.addView(option, params);
            }
            body.addView(row);
        }
        if (selected != null) {
            MaterialButton remove = new MaterialButton(activity, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            remove.setText("Bỏ cảm xúc");
            remove.setAllCaps(false);
            remove.setOnClickListener(v -> { close(); action.accept(null); });
            body.addView(remove, new LinearLayout.LayoutParams(-1, -2));
        }
        show();
    }

    void openReactions(DocumentSnapshot post) {
        LinearLayout body = begin(post, "Lượt tương tác");
        LinearLayout items = scrollItems(body);
        BottomSheetDialog current = dialog;
        status(items, "Đang tải tương tác…");
        show();
        loadReactions(post, 0, items, current);
    }

    private void loadReactions(DocumentSnapshot post, int page, LinearLayout items, BottomSheetDialog current) {
        FeaturedService.reactions(post, page).addOnCompleteListener(result -> {
            if (dialog != current || !current.isShowing()) return;
            if (page == 0) items.removeAllViews();
            if (!result.isSuccessful() || result.getResult() == null) {
                status(items, "Không thể tải tương tác.");
                return;
            }
            Object data = result.getResult().get("reactions");
            if (!(data instanceof List) || ((List<?>) data).isEmpty()) {
                if (page == 0) status(items, "Chưa có lượt tương tác.");
                return;
            }
            for (Object item : (List<?>) data) {
                if (!(item instanceof Map)) continue;
                Map<?, ?> entry = (Map<?, ?>) item;
                String name = entry.get("displayName") instanceof String ? (String) entry.get("displayName") : "Thành viên";
                FeaturedReaction reaction = FeaturedReaction.from((String) entry.get("reaction"));
                if (reaction == null) continue;
                LinearLayout row = personRow(name);
                LinearLayout content = personContent(row);
                content.addView(label(name, 16, true));
                content.addView(label(reaction.label, 12, false));
                TextView icon = label(reaction.icon, 28, false);
                icon.setGravity(Gravity.CENTER);
                row.addView(icon, new LinearLayout.LayoutParams(dp(48), dp(48)));
                items.addView(row);
            }
            if (Boolean.TRUE.equals(result.getResult().get("hasMore"))) {
                MaterialButton more = new MaterialButton(activity);
                more.setText("Xem thêm");
                more.setAllCaps(false);
                more.setOnClickListener(v -> {
                    items.removeView(more);
                    loadReactions(post, page + 1, items, current);
                });
                items.addView(more);
            }
        });
    }

}

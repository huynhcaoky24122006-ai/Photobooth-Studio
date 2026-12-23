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

}

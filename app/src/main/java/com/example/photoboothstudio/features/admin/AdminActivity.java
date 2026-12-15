package com.example.photoboothstudio.features.admin;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.annotation.ColorInt;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.base.BaseActivity;
import com.example.photoboothstudio.data.repository.AuthRepository;
import com.example.photoboothstudio.features.auth.WelcomeActivity;
import com.example.photoboothstudio.utils.RoleManager;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.ListenerRegistration;

public abstract class AdminActivity extends BaseActivity {
    protected static final int PAGE = 0xFFF8F5ED;
    protected static final int INK = 0xFF1D3B44;
    protected static final int MUTED = 0xFF52676A;
    protected static final int WHITE = 0xFFFFFFFF;
    protected static final int LINE = 0xFFE5E2D9;
    protected static final int SAGE = 0xFFE5EFEB;
    protected static final int PEACH = 0xFFF9E6DB;

    protected LinearLayout content;
    private LinearLayout gate;
    private ScrollView scroll;
    private ListenerRegistration roleListener;
    private boolean allowed;
    private String sessionUid;
    private final FirebaseAuth.AuthStateListener authListener = auth -> {
        if (sessionUid == null || !sessionUid.equals(auth.getUid())) finish();
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        EdgeToEdge.enable(this);
        WindowInsetsControllerCompat systemBars = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        systemBars.setAppearanceLightStatusBars(true);
        systemBars.setAppearanceLightNavigationBars(true);
        LinearLayout page = column();
        page.setBackgroundColor(PAGE);
        ViewCompat.setOnApplyWindowInsetsListener(page, (view, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        String title = childScreenTitle();
        if (title != null) addToolbar(page, title);

        gate = column();
        gate.setPadding(dp(20), dp(20), dp(20), 0);
        label(gate, "Cần xác nhận quyền Admin từ máy chủ.", 16);
        button(gate, "Đăng xuất", this::logout);
        page.addView(gate);

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        content = column();
        content.setPadding(dp(20), dp(12), dp(20), dp(24));
        content.setFocusableInTouchMode(true);
        scroll.addView(content);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        scroll.setVisibility(View.GONE);
        setContentView(page);
    }

    protected String childScreenTitle() { return null; }

    private void addToolbar(LinearLayout page, String title) {
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(16), dp(4), dp(16), dp(8));
        ImageButton back = new ImageButton(this);
        back.setImageResource(R.drawable.ic_arrow_back);
        back.setColorFilter(INK);
        back.setBackground(new RippleDrawable(ColorStateList.valueOf(0x222B525E), shape(WHITE, 16, LINE), null));
        back.setContentDescription("Quay lại");
        back.setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        toolbar.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView heading = label(toolbar, title, 23);
        heading.setTypeface(null, Typeface.BOLD);
        heading.setPadding(dp(12), 0, 0, 0);
        page.addView(toolbar, new LinearLayout.LayoutParams(-1, -2));
    }

    @Override protected void onStart() {
        super.onStart();
        FirebaseAuth auth = FirebaseAuth.getInstance();
        sessionUid = auth.getUid();
        if (sessionUid == null) { finish(); return; }
        auth.addAuthStateListener(authListener);
        roleListener = RoleManager.observeAdmin(sessionUid, grant -> {
            if (isFinishing() || isDestroyed()) return;
            boolean entering = grant && !allowed;
            allowed = grant;
            gate.setVisibility(grant ? View.GONE : View.VISIBLE);
            scroll.setVisibility(grant ? View.VISIBLE : View.GONE);
            if (entering) showAdminContent();
        });
    }

    @Override protected void onStop() {
        if (roleListener != null) roleListener.remove();
        FirebaseAuth.getInstance().removeAuthStateListener(authListener);
        allowed = false;
        scroll.setVisibility(View.GONE);
        gate.setVisibility(View.VISIBLE);
        super.onStop();
    }

    protected abstract void showAdminContent();

    protected boolean canAct() {
        return allowed && !isFinishing() && !isDestroyed()
                && sessionUid.equals(FirebaseAuth.getInstance().getUid());
    }

    protected void logout() {
        AuthRepository.getInstance(this).logout();
        startActivity(new Intent(this, WelcomeActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }

    protected LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    protected GradientDrawable shape(@ColorInt int fill, int radius, @ColorInt int stroke) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(fill);
        background.setCornerRadius(dp(radius));
        if (stroke != 0) background.setStroke(dp(1), stroke);
        return background;
    }

    protected void addBlock(LinearLayout parent, View child, int marginTop) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(marginTop);
        parent.addView(child, params);
    }

    protected int dp(int amount) {
        return Math.round(amount * getResources().getDisplayMetrics().density);
    }

    protected TextView label(LinearLayout parent, CharSequence title, int size) {
        TextView view = new TextView(this);
        view.setText(title);
        view.setTextSize(size);
        view.setTextColor(INK);
        parent.addView(view);
        return view;
    }

    protected Button button(LinearLayout parent, String title, Runnable action) {
        return actionButton(parent, title, false, action);
    }

    protected MaterialButton actionButton(LinearLayout parent, String title, boolean primary, Runnable action) {
        MaterialButton button = new MaterialButton(this);
        button.setText(title);
        button.setTextSize(14);
        button.setAllCaps(false);
        button.setTypeface(null, Typeface.BOLD);
        button.setCornerRadius(dp(14));
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setStrokeWidth(dp(1));
        button.setStrokeColor(ColorStateList.valueOf(primary ? INK : LINE));
        int[][] states = {{-android.R.attr.state_enabled}, {}};
        button.setBackgroundTintList(new ColorStateList(states,
                new int[]{0xFFE8E6DF, primary ? INK : WHITE}));
        button.setTextColor(new ColorStateList(states, new int[]{MUTED, primary ? WHITE : INK}));
        button.setOnClickListener(v -> action.run());
        addBlock(parent, button, 10);
        return button;
    }
}

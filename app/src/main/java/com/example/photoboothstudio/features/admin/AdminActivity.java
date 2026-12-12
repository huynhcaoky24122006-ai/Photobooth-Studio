package com.example.photoboothstudio.features.admin;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.example.photoboothstudio.data.repository.AuthRepository;
import com.example.photoboothstudio.features.auth.WelcomeActivity;
import com.example.photoboothstudio.utils.RoleManager;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.ListenerRegistration;

public abstract class AdminActivity extends AppCompatActivity {
    protected LinearLayout content;
    private LinearLayout gate;
    private LinearLayout page;
    private ListenerRegistration roleListener;
    private boolean allowed;
    private String sessionUid;
    private final FirebaseAuth.AuthStateListener authListener = auth -> {
        if (sessionUid == null || !sessionUid.equals(auth.getUid())) finish();
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        ViewCompat.setOnApplyWindowInsetsListener(page, (view, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(pad + bars.left, bars.top + pad, pad + bars.right, bars.bottom + pad);
            return insets;
        });
        gate = new LinearLayout(this);
        gate.setOrientation(LinearLayout.VERTICAL);
        label(gate, "Cần xác nhận quyền Admin từ máy chủ.", 18);
        button(gate, "Đăng xuất", this::logout);
        page.addView(gate);
        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        page.addView(scroll);
        content.setVisibility(View.GONE);
        setContentView(page);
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
            content.setVisibility(grant ? View.VISIBLE : View.GONE);
            if (entering) showAdminContent();
        });
    }

    @Override protected void onStop() {
        if (roleListener != null) roleListener.remove();
        FirebaseAuth.getInstance().removeAuthStateListener(authListener);
        allowed = false;
        content.setVisibility(View.GONE);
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

    protected TextView label(LinearLayout parent, String title, int size) {
        TextView view = new TextView(this);
        view.setText(title);
        view.setTextSize(size);
        parent.addView(view);
        return view;
    }

    protected Button button(LinearLayout parent, String title, Runnable action) {
        Button button = new Button(this);
        button.setText(title);
        button.setAllCaps(false);
        button.setOnClickListener(v -> action.run());
        parent.addView(button);
        return button;
    }
}

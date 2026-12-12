package com.example.photoboothstudio.features.admin;

import android.content.Intent;
import android.widget.TextView;
import com.google.firebase.firestore.AggregateSource;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;

public class DashboardActivity extends AdminActivity {
    @Override protected void showAdminContent() {
        content.removeAllViews();
        label(content, "Quản trị Photobooth", 26);
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        Query members = db.collection("users").whereEqualTo("role", "MEMBER");
        count("Thành viên", members);
        count("Thành viên VIP", members.whereEqualTo("vip", true));
        count("Khung ảnh", db.collection("frames"));
        count("Sticker", db.collection("stickers"));
        button(content, "Làm mới thống kê", this::showAdminContent);
        button(content, "Quản lý thành viên", () -> startActivity(new Intent(this, UserMgmtActivity.class)));
        button(content, "Đăng khung ảnh / sticker", () -> startActivity(new Intent(this, ResourceMgmtActivity.class)));
        button(content, "Đăng xuất", this::logout);
    }

    private void count(String title, Query query) {
        TextView row = label(content, title + " · Đang tải…", 18);
        query.count().get(AggregateSource.SERVER)
                .addOnSuccessListener(result -> row.setText(title + " · " + result.getCount()))
                .addOnFailureListener(error -> row.setText(title + " · Tải thất bại"));
    }
}

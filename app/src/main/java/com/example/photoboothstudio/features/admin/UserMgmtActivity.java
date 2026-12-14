package com.example.photoboothstudio.features.admin;

import android.graphics.Typeface;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.lifecycle.MutableLiveData;
import com.example.photoboothstudio.data.remote.FirestoreHelper;
import com.example.photoboothstudio.data.remote.FeaturedService;
import com.example.photoboothstudio.models.User;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class UserMgmtActivity extends AdminActivity {
    private static final String REMOVE_FEATURED = "Gỡ nổi bật";
    private final FirestoreHelper api = FirestoreHelper.getInstance();
    private Actions actions;
    private int generation;

    @Override protected String childScreenTitle() { return "Quản lý thành viên"; }

    public static class Actions extends ViewModel {
        final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
        String result = "";

        <T> FirestoreHelper.FirestoreCallback<T> start() {
            return start("Đã cập nhật thành viên.");
        }

        <T> FirestoreHelper.FirestoreCallback<T> start(String successMessage) {
            result = "";
            busy.setValue(true);
            return new FirestoreHelper.FirestoreCallback<T>() {
                public void onSuccess(T value) { complete(successMessage); }
                public void onError(String message) { complete("Lỗi: " + message); }
                private void complete(String message) {
                    result = message;
                    busy.setValue(false);
                }
            };
        }
    }

    @Override protected void showAdminContent() {
        if (actions == null) {
            actions = new ViewModelProvider(this).get(Actions.class);
            actions.busy.observe(this, busy -> { if (canAct()) load(); });
        } else load();
    }

    private void load() {
        int request = ++generation;
        content.removeAllViews();
        if (Boolean.TRUE.equals(actions.busy.getValue())) {
            label(content, "Đang cập nhật…", 16);
            return;
        }
        if (!actions.result.isEmpty()) label(content, actions.result, 16);
        LinearLayout summary = new LinearLayout(this);
        summary.setGravity(Gravity.CENTER_VERTICAL);
        TextView status = label(summary, "Đang tải danh sách…", 16);
        status.setTypeface(null, Typeface.BOLD);
        status.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        TextView refresh = label(summary, "Làm mới", 14);
        refresh.setGravity(Gravity.CENTER);
        refresh.setMinHeight(dp(48));
        refresh.setPadding(dp(12), 0, dp(4), 0);
        refresh.setTypeface(null, Typeface.BOLD);
        refresh.setOnClickListener(v -> load());
        addBlock(content, summary, 0);
        api.getAllMembers(new FirestoreHelper.FirestoreCallback<List<User>>() {
            public void onSuccess(List<User> members) {
                if (request != generation || !canAct()) return;
                status.setText("Thành viên: " + members.size());
                for (User member : members) addMember(member);
            }
            public void onError(String message) { status.setText("Lỗi: " + message); }
        });
    }

    private void addMember(User member) {
        String who = member.getName() + " · " + member.getEmail();
        LinearLayout card = column();
        card.setBackground(shape(WHITE, 18, LINE));
        card.setPadding(dp(14), dp(11), dp(14), dp(8));
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout identity = column();
        top.addView(identity, new LinearLayout.LayoutParams(0, -2, 1));
        label(identity, member.getName(), 16).setTypeface(null, Typeface.BOLD);
        label(identity, member.getEmail(), 13).setTextColor(MUTED);
        TextView balance = label(top, member.getCoins() + " Xu", 13);
        balance.setTypeface(null, Typeface.BOLD);
        balance.setBackground(shape(PEACH, 10, 0));
        balance.setPadding(dp(9), dp(5), dp(9), dp(5));
        card.addView(top);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        TextView state = label(bottom, (member.isVIP() ? "VIP" : "Thường")
                + " · " + (member.isLocked() ? "Đã khóa" : "Hoạt động"), 13);
        state.setTextColor(member.isLocked() ? 0xFFA23739 : MUTED);
        state.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        TextView manage = label(bottom, "Thao tác", 14);
        manage.setTypeface(null, Typeface.BOLD);
        manage.setMinHeight(dp(48));
        manage.setPadding(dp(12), 0, 0, 0);
        manage.setGravity(Gravity.CENTER);
        manage.setContentDescription("Thao tác với " + member.getName());
        manage.setOnClickListener(v -> {
            manage.setEnabled(false);
            FeaturedService.hasInvitation(member.getId()).addOnCompleteListener(result -> {
                manage.setEnabled(true);
                if (!canAct() || !manage.isAttachedToWindow() || Boolean.TRUE.equals(actions.busy.getValue())) return;
                List<String> choices = new ArrayList<>(Arrays.asList(
                        member.isVIP() ? "Thu hồi VIP" : "Cấp VIP",
                        member.isLocked() ? "Mở khóa" : "Khóa tài khoản", "Cộng Xu"));
                if (result.isSuccessful()) {
                    choices.add(Boolean.TRUE.equals(result.getResult()) ? REMOVE_FEATURED : "Chọn nổi bật");
                } else {
                    // Keep the other admin actions available if Firestore cannot load the invitation.
                    choices.add("Chọn nổi bật");
                    choices.add(REMOVE_FEATURED);
                }
                new AlertDialog.Builder(this).setTitle(who).setItems(choices.toArray(new String[0]),
                        (d, choice) -> confirm(member, choices.get(choice), choice)).show();
            });
        });
        card.addView(bottom);
        addBlock(content, card, 9);
    }

    private void confirm(User member, String action, int choice) {
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                .setTitle(action).setMessage(member.getName() + " · " + member.getEmail())
                .setNegativeButton("Hủy", null);
        if (REMOVE_FEATURED.equals(action)) {
            dialog.setMessage("Gỡ ảnh nổi bật và hủy lời mời của " + member.getName()
                    + ". Ảnh trong Kho ảnh vẫn được giữ.");
        } else if (choice == 3) {
            dialog.setMessage("Mời " + member.getName()
                    + " trở thành Người nổi bật. Thành viên sẽ tự quyết định có đăng ảnh hay không.");
        }
        EditText amount = new EditText(this);
        if (choice == 2) {
            amount.setInputType(InputType.TYPE_CLASS_NUMBER);
            amount.setHint("Số Xu từ 1 đến 1.000.000");
            dialog.setView(amount);
        }
        AlertDialog confirmation = dialog.setPositiveButton("Xác nhận", null).show();
        confirmation.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (!canAct() || Boolean.TRUE.equals(actions.busy.getValue())) { confirmation.dismiss(); return; }
            if (REMOVE_FEATURED.equals(action)) {
                FeaturedService.removeByAdmin(member.getId(), actions.start("Đã gỡ Người nổi bật."));
            } else if (choice == 3) {
                FeaturedService.invite(member.getId(), actions.start("Đã gửi lời mời Người nổi bật."));
            } else if (choice == 2) {
                int coins;
                try { coins = Integer.parseInt(amount.getText().toString()); }
                catch (NumberFormatException e) { coins = 0; }
                if (coins < 1 || coins > 1000000) {
                    amount.setError("Nhập từ 1 đến 1.000.000 Xu");
                    return;
                }
                api.addCoins(member.getId(), coins, actions.start());
            } else if (choice == 0) {
                api.setUserVip(member.getId(), !member.isVIP(), actions.start());
            } else {
                api.setUserLocked(member.getId(), !member.isLocked(), actions.start());
            }
            confirmation.dismiss();
        });
    }
}

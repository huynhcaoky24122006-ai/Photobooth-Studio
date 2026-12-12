package com.example.photoboothstudio.features.admin;

import android.text.InputType;
import android.widget.EditText;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.lifecycle.MutableLiveData;
import com.example.photoboothstudio.data.remote.FirestoreHelper;
import com.example.photoboothstudio.models.User;
import java.util.List;

public class UserMgmtActivity extends AdminActivity {
    private final FirestoreHelper api = FirestoreHelper.getInstance();
    private Actions actions;
    private int generation;

    public static class Actions extends ViewModel {
        final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
        String result = "";

        <T> FirestoreHelper.FirestoreCallback<T> start() {
            result = "";
            busy.setValue(true);
            return new FirestoreHelper.FirestoreCallback<T>() {
                public void onSuccess(T value) { complete("Đã cập nhật thành viên."); }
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
        label(content, "Quản lý thành viên", 26);
        if (Boolean.TRUE.equals(actions.busy.getValue())) {
            label(content, "Đang cập nhật…", 16);
            return;
        }
        if (!actions.result.isEmpty()) label(content, actions.result, 16);
        button(content, "Làm mới", this::load);
        TextView status = label(content, "Đang tải danh sách…", 16);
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
        label(content, who, 18);
        label(content, member.getCoins() + " Xu · " + (member.isVIP() ? "VIP" : "Thường")
                + " · " + (member.isLocked() ? "Đã khóa" : "Hoạt động"), 15);
        button(content, "Thao tác với " + member.getName(), () -> {
            String[] choices = {member.isVIP() ? "Thu hồi VIP" : "Cấp VIP",
                    member.isLocked() ? "Mở khóa" : "Khóa tài khoản", "Cộng Xu"};
            new AlertDialog.Builder(this).setTitle(who).setItems(choices, (d, choice) ->
                    confirm(member, choices[choice], choice)).show();
        });
    }

    private void confirm(User member, String action, int choice) {
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                .setTitle(action).setMessage(member.getName() + " · " + member.getEmail())
                .setNegativeButton("Hủy", null);
        EditText amount = new EditText(this);
        if (choice == 2) {
            amount.setInputType(InputType.TYPE_CLASS_NUMBER);
            amount.setHint("Số Xu từ 1 đến 1.000.000");
            dialog.setView(amount);
        }
        AlertDialog confirmation = dialog.setPositiveButton("Xác nhận", null).show();
        confirmation.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (!canAct() || Boolean.TRUE.equals(actions.busy.getValue())) { confirmation.dismiss(); return; }
            if (choice == 2) {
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

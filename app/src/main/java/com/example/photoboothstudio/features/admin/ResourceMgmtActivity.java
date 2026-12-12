package com.example.photoboothstudio.features.admin;

import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.lifecycle.ViewModelProvider;
import com.bumptech.glide.Glide;

public class ResourceMgmtActivity extends AdminActivity {
    private ResourceUpload upload;
    private Bundle draft;
    private ImageView preview;
    private EditText name, price, category;
    private Spinner layout;
    private CheckBox vip;
    private RadioButton frame;
    private TextView status;
    private Button publish, choose;
    private final ActivityResultLauncher<String> picker = registerForActivityResult(
            new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) upload.selected = uri;
                render();
            });

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        draft = state;
        upload = new ViewModelProvider(this).get(ResourceUpload.class);
    }

    @Override protected void showAdminContent() {
        if (preview != null) { render(); return; }
        label(content, "Đăng tài nguyên", 26);
        RadioGroup type = new RadioGroup(this);
        type.setOrientation(RadioGroup.HORIZONTAL);
        frame = new RadioButton(this);
        frame.setText("Khung ảnh");
        RadioButton sticker = new RadioButton(this);
        sticker.setText("Sticker");
        type.addView(frame);
        type.addView(sticker);
        frame.setChecked(true);
        content.addView(type);
        name = field("Tên tài nguyên");
        price = field("Giá Xu (0 nếu miễn phí)");
        price.setInputType(InputType.TYPE_CLASS_NUMBER);
        price.setText("0");
        vip = new CheckBox(this);
        vip.setText("Dành cho VIP");
        content.addView(vip);
        category = field("Chủ đề khung");
        layout = new Spinner(this);
        layout.setContentDescription("Bố cục khung");
        layout.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"ALL", "layout_1x1", "layout_2x2", "layout_strip3"}));
        content.addView(layout);
        type.setOnCheckedChangeListener((g, id) -> {
            int visibility = frame.isChecked() ? View.VISIBLE : View.GONE;
            category.setVisibility(visibility);
            layout.setVisibility(visibility);
        });
        choose = button(content, "Chọn ảnh PNG", () -> picker.launch("image/png"));
        preview = new ImageView(this);
        preview.setContentDescription("Xem trước tài nguyên");
        content.addView(preview, -1, Math.round(180 * getResources().getDisplayMetrics().density));
        publish = button(content, "Đăng tài nguyên", this::publish);
        status = label(content, "", 16);
        if (draft != null) {
            if (!draft.getBoolean("frame", true)) sticker.setChecked(true);
            name.setText(draft.getString("name", ""));
            price.setText(draft.getString("price", "0"));
            category.setText(draft.getString("category", ""));
            vip.setChecked(draft.getBoolean("vip"));
            layout.setSelection(draft.getInt("layout"));
        }
        upload.message.observe(this, message -> render());
        render();
    }

    private EditText field(String hint) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setHint(hint);
        content.addView(field);
        return field;
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (preview == null) return;
        out.putBoolean("frame", frame.isChecked());
        out.putString("name", name.getText().toString());
        out.putString("price", price.getText().toString());
        out.putString("category", category.getText().toString());
        out.putBoolean("vip", vip.isChecked());
        out.putInt("layout", layout.getSelectedItemPosition());
    }

    private void render() {
        if (preview == null) return;
        Glide.with(this).load(upload.selected).fitCenter().into(preview);
        choose.setEnabled(!upload.busy);
        publish.setEnabled(!upload.busy && upload.selected != null);
        status.setText(upload.message.getValue());
    }

    private void publish() {
        if (!canAct()) return;
        String title = name.getText().toString().trim();
        if (title.isEmpty()) { name.setError("Nhập tên tài nguyên"); return; }
        int coins;
        try { coins = Integer.parseInt(price.getText().toString()); }
        catch (NumberFormatException e) { coins = -1; }
        if (coins < 0) { price.setError("Giá Xu phải là số nguyên không âm"); return; }
        upload.publish(frame.isChecked(), title, coins, vip.isChecked(),
                category.getText().toString().trim(), layout.getSelectedItem().toString());
    }
}

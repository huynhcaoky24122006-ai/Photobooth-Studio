package com.example.photoboothstudio.features.admin;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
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
    private RadioGroup rgTier;
    private RadioButton rbFree, rbPaid, rbVip;
    private RadioButton frame;
    private TextView status;
    private Button publish, choose;
    private LinearLayout frameOptions;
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

    @Override protected String childScreenTitle() { return "Đăng tài nguyên"; }

    @Override protected void showAdminContent() {
        if (preview != null) { render(); return; }
        LinearLayout details = column();
        details.setBackground(shape(WHITE, 20, LINE));
        details.setPadding(dp(16), dp(14), dp(16), dp(12));
        addBlock(content, details, 0);
        label(details, "Thông tin tài nguyên", 18).setTypeface(null, Typeface.BOLD);
        RadioGroup type = new RadioGroup(this);
        type.setOrientation(RadioGroup.HORIZONTAL);
        type.setBackground(shape(SAGE, 12, 0));
        frame = addType(type, "Khung ảnh");
        RadioButton sticker = addType(type, "Sticker");
        type.check(frame.getId());
        addBlock(details, type, 10);
        name = field(details, "Tên tài nguyên", "Nhập tên");

        // Phân hạng tài nguyên (Miễn phí / Trả phí (Xu) / Độc quyền VIP)
        fieldLabel(details, "Phân hạng nội dung");
        rgTier = new RadioGroup(this);
        rgTier.setOrientation(RadioGroup.HORIZONTAL);
        rgTier.setBackground(shape(PAGE, 10, LINE));
        rgTier.setPadding(dp(8), dp(4), dp(8), dp(4));

        rbFree = addTierOption(rgTier, "Miễn phí");
        rbPaid = addTierOption(rgTier, "Trả phí (Xu)");
        rbVip = addTierOption(rgTier, "Độc quyền VIP");
        rgTier.check(rbFree.getId());
        addBlock(details, rgTier, 8);

        price = field(details, "Giá Xu", "10 Xu mặc định cho tài nguyên trả phí");
        price.setInputType(InputType.TYPE_CLASS_NUMBER);
        price.setText("0");
        price.setEnabled(false);

        rgTier.setOnCheckedChangeListener((g, checkedId) -> {
            if (checkedId == rbFree.getId()) {
                price.setText("0");
                price.setEnabled(false);
            } else if (checkedId == rbPaid.getId()) {
                price.setEnabled(true);
                if ("0".equals(price.getText().toString().trim()) || price.getText().toString().trim().isEmpty()) {
                    price.setText("10");
                }
            } else if (checkedId == rbVip.getId()) {
                price.setText("0");
                price.setEnabled(false);
            }
        });

        frameOptions = column();
        details.addView(frameOptions);
        category = field(frameOptions, "Chủ đề khung", "Nhập chủ đề");
        fieldLabel(frameOptions, "Bố cục khung");
        layout = new Spinner(this);
        layout.setContentDescription("Bố cục khung");
        layout.setMinimumHeight(dp(46));
        ArrayAdapter<String> layouts = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item,
                new String[]{"Tất cả bố cục", "Ảnh đơn (1×1)", "Lưới 2×2", "Dải 3 ảnh"}) {
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                TextView item = (TextView) super.getView(position, convertView, parent);
                item.setTextColor(INK);
                item.setTextSize(16);
                return item;
            }
        };
        layouts.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        layout.setAdapter(layouts);
        frameOptions.addView(layout, new LinearLayout.LayoutParams(-1, -2));
        type.setOnCheckedChangeListener((g, id) ->
                frameOptions.setVisibility(id == frame.getId() ? View.VISIBLE : View.GONE));

        LinearLayout image = column();
        image.setBackground(shape(PEACH, 20, 0));
        image.setPadding(dp(16), dp(12), dp(16), dp(12));
        label(image, "Ảnh PNG", 18).setTypeface(null, Typeface.BOLD);
        choose = button(image, "Chọn ảnh PNG", () -> picker.launch("image/png"));
        preview = new ImageView(this);
        preview.setContentDescription("Xem trước tài nguyên");
        preview.setBackground(shape(WHITE, 12, 0));
        preview.setVisibility(View.GONE);
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(-1, dp(145));
        previewParams.topMargin = dp(10);
        image.addView(preview, previewParams);
        addBlock(content, image, 12);
        publish = actionButton(content, "Đăng tài nguyên", true, this::publish);
        status = label(content, "", 16);
        if (draft != null) {
            if (!draft.getBoolean("frame", true)) sticker.setChecked(true);
            name.setText(draft.getString("name", ""));
            price.setText(draft.getString("price", "0"));
            category.setText(draft.getString("category", ""));
            boolean isVipDraft = draft.getBoolean("vip", false);
            int priceDraft = Integer.parseInt(draft.getString("price", "0"));
            if (isVipDraft) {
                rgTier.check(rbVip.getId());
            } else if (priceDraft > 0) {
                rgTier.check(rbPaid.getId());
            } else {
                rgTier.check(rbFree.getId());
            }
            layout.setSelection(draft.getInt("layout"));
        }
        upload.message.observe(this, message -> render());
        render();
    }

    private RadioButton addType(RadioGroup group, String name) {
        RadioButton button = new RadioButton(this);
        button.setId(View.generateViewId());
        button.setText(name);
        button.setTextColor(INK);
        button.setButtonTintList(ColorStateList.valueOf(INK));
        button.setMinHeight(dp(46));
        group.addView(button, new RadioGroup.LayoutParams(0, -2, 1));
        return button;
    }

    private RadioButton addTierOption(RadioGroup group, String labelText) {
        RadioButton button = new RadioButton(this);
        button.setId(View.generateViewId());
        button.setText(labelText);
        button.setTextSize(13);
        button.setTextColor(INK);
        button.setButtonTintList(ColorStateList.valueOf(INK));
        button.setMinHeight(dp(40));
        group.addView(button, new RadioGroup.LayoutParams(0, -2, 1));
        return button;
    }

    private void fieldLabel(LinearLayout parent, String title) {
        TextView label = new TextView(this);
        label.setText(title);
        label.setTextColor(INK);
        label.setTextSize(13);
        label.setTypeface(null, Typeface.BOLD);
        addBlock(parent, label, 6);
    }

    private EditText field(LinearLayout parent, String title, String hint) {
        fieldLabel(parent, title);
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setTextSize(16);
        field.setTextColor(INK);
        field.setHintTextColor(MUTED);
        field.setContentDescription(title);
        field.setHint(hint);
        field.setBackground(shape(PAGE, 10, LINE));
        field.setPadding(dp(12), 0, dp(12), 0);
        field.setMinHeight(dp(44));
        addBlock(parent, field, 3);
        return field;
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (preview == null) return;
        out.putBoolean("frame", frame.isChecked());
        out.putString("name", name.getText().toString());
        out.putString("price", price.getText().toString());
        out.putString("category", category.getText().toString());
        out.putBoolean("vip", rgTier.getCheckedRadioButtonId() == rbVip.getId());
        out.putInt("layout", layout.getSelectedItemPosition());
    }

    private void render() {
        if (preview == null) return;
        Glide.with(this).load(upload.selected).fitCenter().into(preview);
        preview.setVisibility(upload.selected == null ? View.GONE : View.VISIBLE);
        choose.setEnabled(!upload.busy);
        publish.setEnabled(!upload.busy && upload.selected != null);
        String message = upload.message.getValue();
        status.setText(message);
        status.setVisibility(message == null || message.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void publish() {
        if (!canAct()) return;
        String title = name.getText().toString().trim();
        if (title.isEmpty()) { name.setError("Nhập tên tài nguyên"); return; }

        boolean isVip = rgTier.getCheckedRadioButtonId() == rbVip.getId();
        boolean isPaid = rgTier.getCheckedRadioButtonId() == rbPaid.getId();

        int coins = 0;
        if (isPaid) {
            try { coins = Integer.parseInt(price.getText().toString()); }
            catch (NumberFormatException e) { coins = -1; }
            if (coins <= 0) { price.setError("Giá Xu cho tài nguyên trả phí phải lớn hơn 0"); return; }
        } else {
            coins = 0; // VIP hoặc Miễn phí đều set price = 0 (Cách A)
        }

        String[] layoutIds = {"ALL", "layout_1x1", "layout_2x2", "layout_strip3"};
        upload.publish(frame.isChecked(), title, coins, isVip,
                category.getText().toString().trim(), layoutIds[layout.getSelectedItemPosition()]);
    }
}
package com.example.photoboothstudio.features.member;

import android.content.Context;
import android.content.res.ColorStateList;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.photoboothstudio.R;
import com.example.photoboothstudio.models.Frame;
import com.example.photoboothstudio.models.Sticker;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

/**
 * InventoryAdapter hiển thị các vật phẩm Frame và Sticker trong Kho đồ.
 */
public class InventoryAdapter extends RecyclerView.Adapter<InventoryAdapter.ViewHolder> {

    public interface OnItemUseListener {
        void onUseFrame(@NonNull Frame frame);
        void onUseSticker(@NonNull Sticker sticker);
    }

    private final List<Object> items = new ArrayList<>();
    private final OnItemUseListener listener;

    public InventoryAdapter(OnItemUseListener listener) {
        this.listener = listener;
    }

    public void setItems(List<?> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_shop_resource, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Object item = items.get(position);
        Context context = holder.itemView.getContext();

        if (item instanceof Frame) {
            Frame frame = (Frame) item;
            holder.tvName.setText(frame.getName());

            String targetLayout = frame.getTargetLayout();
            String layoutLabel;
            if ("layout_1x1".equalsIgnoreCase(targetLayout)) {
                layoutLabel = "Khung ảnh (1x1)";
            } else if ("layout_2x2".equalsIgnoreCase(targetLayout)) {
                layoutLabel = "Khung ảnh (2x2)";
            } else if ("layout_strip3".equalsIgnoreCase(targetLayout)) {
                layoutLabel = "Khung ảnh (Strip 3)";
            } else {
                layoutLabel = "Khung ảnh (Mọi bố cục)";
            }
            holder.tvType.setText(layoutLabel);
            holder.tvPrice.setVisibility(View.GONE);

            Glide.with(holder.itemView)
                    .load(resolveImageModel(holder.itemView, frame.getImageUrl()))
                    .placeholder(R.drawable.ic_frame_none)
                    .error(R.drawable.ic_frame_none)
                    .into(holder.ivResource);

            holder.tvVipBadge.setVisibility(frame.isVIP() ? View.VISIBLE : View.GONE);
            holder.tvOwnedBadge.setVisibility(View.VISIBLE);
            
            if (frame.isVIP()) {
                holder.tvOwnedBadge.setText("VIP");
            } else if (frame.getPriceInCoins() <= 0) {
                holder.tvOwnedBadge.setText("Miễn phí");
            } else {
                holder.tvOwnedBadge.setText("Đã mua");
            }

            holder.btnBuy.setText("Dùng ngay");
            holder.btnBuy.setEnabled(true);
            holder.btnBuy.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.ds_accent)));
            holder.btnBuy.setTextColor(ContextCompat.getColor(context, R.color.ds_on_accent));

            holder.btnBuy.setOnClickListener(v -> {
                if (listener != null) listener.onUseFrame(frame);
            });
        } else if (item instanceof Sticker) {
            Sticker sticker = (Sticker) item;
            holder.tvName.setText(sticker.getName());
            holder.tvType.setText("Sticker trang trí");
            holder.tvPrice.setVisibility(View.GONE);

            Glide.with(holder.itemView)
                    .load(resolveImageModel(holder.itemView, sticker.getImageUrl()))
                    .placeholder(R.drawable.ic_frame_none)
                    .error(R.drawable.ic_frame_none)
                    .into(holder.ivResource);

            holder.tvVipBadge.setVisibility(sticker.isVIP() ? View.VISIBLE : View.GONE);
            holder.tvOwnedBadge.setVisibility(View.VISIBLE);

            if (sticker.isVIP()) {
                holder.tvOwnedBadge.setText("VIP");
            } else if (sticker.getPriceInCoins() <= 0) {
                holder.tvOwnedBadge.setText("Miễn phí");
            } else {
                holder.tvOwnedBadge.setText("Đã mua");
            }

            holder.btnBuy.setText("Dùng ngay");
            holder.btnBuy.setEnabled(true);
            holder.btnBuy.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.ds_accent)));
            holder.btnBuy.setTextColor(ContextCompat.getColor(context, R.color.ds_on_accent));

            holder.btnBuy.setOnClickListener(v -> {
                if (listener != null) listener.onUseSticker(sticker);
            });
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    private Object resolveImageModel(@NonNull View view, String imageUrl) {
        if (TextUtils.isEmpty(imageUrl)) return R.drawable.ic_frame_none;
        if (imageUrl.startsWith("http://") || imageUrl.startsWith("https://")) return imageUrl;
        int resId = view.getResources().getIdentifier(imageUrl, "drawable", view.getContext().getPackageName());
        return resId != 0 ? resId : R.drawable.ic_frame_none;
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        ImageView ivResource;
        TextView tvName, tvType, tvPrice, tvVipBadge, tvOwnedBadge;
        MaterialButton btnBuy;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            ivResource = itemView.findViewById(R.id.ivResource);
            tvName = itemView.findViewById(R.id.tvName);
            tvType = itemView.findViewById(R.id.tvType);
            tvPrice = itemView.findViewById(R.id.tvPrice);
            tvVipBadge = itemView.findViewById(R.id.tvVipBadge);
            tvOwnedBadge = itemView.findViewById(R.id.tvOwnedBadge);
            btnBuy = itemView.findViewById(R.id.btnBuy);
        }
    }
}

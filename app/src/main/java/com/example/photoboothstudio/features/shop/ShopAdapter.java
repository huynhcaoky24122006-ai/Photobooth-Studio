package com.example.photoboothstudio.features.shop;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.photoboothstudio.R;
import com.example.photoboothstudio.models.Frame;
import com.example.photoboothstudio.models.Sticker;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

public class ShopAdapter extends RecyclerView.Adapter<ShopAdapter.ViewHolder> {
    public interface PurchaseListener {
        void onBuyFrame(@NonNull Frame frame);
        void onBuySticker(@NonNull Sticker sticker);
    }

    private final List<Object> items = new ArrayList<>();
    private final PurchaseListener listener;
    private final List<String> unlockedFrames;
    private final List<String> unlockedStickers;

    public ShopAdapter(@NonNull List<String> unlockedFrames,
                       @NonNull List<String> unlockedStickers,
                       @NonNull PurchaseListener listener) {
        this.unlockedFrames = unlockedFrames;
        this.unlockedStickers = unlockedStickers;
        this.listener = listener;
    }

    public void setResources(@NonNull List<Frame> frames, @NonNull List<Sticker> stickers) {
        items.clear();
        items.addAll(frames);
        items.addAll(stickers);
        notifyDataSetChanged();
    }

    public void setOwned(@NonNull List<String> frames, @NonNull List<String> stickers) {
        unlockedFrames.clear();
        unlockedFrames.addAll(frames);
        unlockedStickers.clear();
        unlockedStickers.addAll(stickers);
        notifyDataSetChanged();
    }

    @NonNull @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_shop_resource, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Object item = items.get(position);
        if (item instanceof Frame) {
            Frame frame = (Frame) item;
            holder.tvName.setText(frame.getName());
            holder.tvType.setText("FRAME" + (frame.isVIP() ? " - VIP" : ""));
            holder.tvPrice.setText(frame.getPriceInCoins() + " Xu");
            Glide.with(holder.itemView)
                    .load(resolveImageModel(holder.itemView, frame.getImageUrl()))
                    .placeholder(R.drawable.ic_frame_none)
                    .error(R.drawable.ic_frame_none)
                    .into(holder.ivResource);
            boolean owned = unlockedFrames.contains(frame.getId());
            holder.btnBuy.setEnabled(!owned);
            holder.btnBuy.setText(owned ? "Đã sở hữu" : "Mua");
            holder.btnBuy.setOnClickListener(v -> listener.onBuyFrame(frame));
        } else {
            Sticker sticker = (Sticker) item;
            holder.tvName.setText(sticker.getName());
            holder.tvType.setText("STICKER" + (sticker.isVIP() ? " - VIP" : ""));
            holder.tvPrice.setText(sticker.getPriceInCoins() + " Xu");
            Glide.with(holder.itemView)
                    .load(resolveImageModel(holder.itemView, sticker.getImageUrl()))
                    .placeholder(R.drawable.ic_frame_none)
                    .error(R.drawable.ic_frame_none)
                    .into(holder.ivResource);
            boolean owned = unlockedStickers.contains(sticker.getId());
            holder.btnBuy.setEnabled(!owned);
            holder.btnBuy.setText(owned ? "Đã sở hữu" : "Mua");
            holder.btnBuy.setOnClickListener(v -> listener.onBuySticker(sticker));
        }
    }

    @Override public int getItemCount() { return items.size(); }

    private Object resolveImageModel(@NonNull View view, String imageUrl) {
        if (TextUtils.isEmpty(imageUrl)) return R.drawable.ic_frame_none;
        if (imageUrl.startsWith("http://") || imageUrl.startsWith("https://")) return imageUrl;
        int resId = view.getResources().getIdentifier(imageUrl, "drawable", view.getContext().getPackageName());
        return resId != 0 ? resId : R.drawable.ic_frame_none;
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        ImageView ivResource;
        TextView tvName, tvType, tvPrice;
        MaterialButton btnBuy;
        ViewHolder(@NonNull View itemView) {
            super(itemView);
            ivResource = itemView.findViewById(R.id.ivResource);
            tvName = itemView.findViewById(R.id.tvName);
            tvType = itemView.findViewById(R.id.tvType);
            tvPrice = itemView.findViewById(R.id.tvPrice);
            btnBuy = itemView.findViewById(R.id.btnBuy);
        }
    }
}
package com.example.photoboothstudio.features.shop;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.photoboothstudio.R;
import com.example.photoboothstudio.models.Frame;
import com.example.photoboothstudio.models.Sticker;
import com.example.photoboothstudio.utils.ResourceStatusHelper;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

public class ShopAdapter extends RecyclerView.Adapter<ShopAdapter.ViewHolder> {
    public enum Filter { ALL, FRAMES, STICKERS }

    public interface PurchaseListener {
        void onBuyFrame(@NonNull Frame frame);
        void onBuySticker(@NonNull Sticker sticker);
    }

    public interface DetailsListener {
        void onViewFrameDetails(@NonNull Frame frame);
        void onViewStickerDetails(@NonNull Sticker sticker);
    }

    private final List<Object> items = new ArrayList<>();
    private final List<Frame> allFrames = new ArrayList<>();
    private final List<Sticker> allStickers = new ArrayList<>();
    private final PurchaseListener listener;
    private DetailsListener detailsListener;
    private final List<String> unlockedFrames;
    private final List<String> unlockedStickers;
    private Filter currentFilter = Filter.ALL;

    public ShopAdapter(@NonNull List<String> unlockedFrames,
                       @NonNull List<String> unlockedStickers,
                       @NonNull PurchaseListener listener,
                       DetailsListener detailsListener) {
        this.unlockedFrames = unlockedFrames;
        this.unlockedStickers = unlockedStickers;
        this.listener = listener;
        this.detailsListener = detailsListener;
    }

    public ShopAdapter(@NonNull List<String> unlockedFrames,
                       @NonNull List<String> unlockedStickers,
                       @NonNull PurchaseListener listener) {
        this(unlockedFrames, unlockedStickers, listener, null);
    }

    public void setDetailsListener(DetailsListener detailsListener) {
        this.detailsListener = detailsListener;
    }

    public void setResources(@NonNull List<Frame> frames, @NonNull List<Sticker> stickers) {
        allFrames.clear();
        allFrames.addAll(frames);
        allStickers.clear();
        allStickers.addAll(stickers);
        applyFilter();
    }

    public void setOwned(@NonNull List<String> frames, @NonNull List<String> stickers) {
        unlockedFrames.clear();
        unlockedFrames.addAll(frames);
        unlockedStickers.clear();
        unlockedStickers.addAll(stickers);
        notifyDataSetChanged();
    }

    public void setFilter(@NonNull Filter filter) {
        currentFilter = filter;
        applyFilter();
    }

    private void applyFilter() {
        items.clear();
        if (currentFilter == Filter.ALL || currentFilter == Filter.FRAMES) {
            items.addAll(allFrames);
        }
        if (currentFilter == Filter.ALL || currentFilter == Filter.STICKERS) {
            items.addAll(allStickers);
        }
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

            String targetLayout = frame.getTargetLayout();
            String layoutLabel;
            if ("layout_1x1".equalsIgnoreCase(targetLayout)) {
                layoutLabel = "Khung ảnh (Ảnh đơn)";
            } else if ("layout_2x2".equalsIgnoreCase(targetLayout)) {
                layoutLabel = "Khung ảnh (2x2)";
            } else if ("layout_strip3".equalsIgnoreCase(targetLayout)) {
                layoutLabel = "Khung ảnh (Strip 3)";
            } else {
                layoutLabel = "Khung ảnh (Tất cả bố cục)";
            }
            holder.tvType.setText(layoutLabel);

            holder.tvPrice.setText(frame.getPriceInCoins() + " Xu");
            Glide.with(holder.itemView)
                    .load(resolveImageModel(holder.itemView, frame.getImageUrl()))
                    .placeholder(R.drawable.ic_frame_none)
                    .error(R.drawable.ic_frame_none)
                    .into(holder.ivResource);
            ResourceStatusHelper.Status status = ResourceStatusHelper.getStatus(
                    frame.getId(), frame.isVIP(), unlockedFrames);
            boolean owned = status == ResourceStatusHelper.Status.OWNED;
            holder.tvVipBadge.setVisibility(frame.isVIP() ? View.VISIBLE : View.GONE);
            holder.tvOwnedBadge.setVisibility(View.VISIBLE);
            holder.tvOwnedBadge.setText(status.getLabel());
            holder.btnBuy.setEnabled(!owned);
            holder.btnBuy.setText(owned ? ResourceStatusHelper.Status.OWNED.getLabel() : "Mua ngay");
            styleBuyButton(holder, owned);

            holder.itemView.setOnClickListener(v -> {
                if (detailsListener != null) {
                    detailsListener.onViewFrameDetails(frame);
                }
            });
            holder.btnBuy.setOnClickListener(v -> listener.onBuyFrame(frame));
        } else {
            Sticker sticker = (Sticker) item;
            holder.tvName.setText(sticker.getName());
            holder.tvType.setText("Sticker");
            holder.tvPrice.setText(sticker.getPriceInCoins() + " Xu");
            Glide.with(holder.itemView)
                    .load(resolveImageModel(holder.itemView, sticker.getImageUrl()))
                    .placeholder(R.drawable.ic_frame_none)
                    .error(R.drawable.ic_frame_none)
                    .into(holder.ivResource);
            ResourceStatusHelper.Status status = ResourceStatusHelper.getStatus(
                    sticker.getId(), sticker.isVIP(), unlockedStickers);
            boolean owned = status == ResourceStatusHelper.Status.OWNED;
            holder.tvVipBadge.setVisibility(sticker.isVIP() ? View.VISIBLE : View.GONE);
            holder.tvOwnedBadge.setVisibility(View.VISIBLE);
            holder.tvOwnedBadge.setText(status.getLabel());
            holder.btnBuy.setEnabled(!owned);
            holder.btnBuy.setText(owned ? ResourceStatusHelper.Status.OWNED.getLabel() : "Mua ngay");
            styleBuyButton(holder, owned);

            holder.itemView.setOnClickListener(v -> {
                if (detailsListener != null) {
                    detailsListener.onViewStickerDetails(sticker);
                }
            });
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

    /** Primary coral CTA when purchasable; quiet tonal state when already owned. */
    private static void styleBuyButton(@NonNull ViewHolder holder, boolean owned) {
        android.content.Context c = holder.itemView.getContext();
        holder.btnBuy.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(c, owned ? R.color.ds_primary_soft : R.color.ds_accent)));
        holder.btnBuy.setTextColor(ContextCompat.getColor(c, owned ? R.color.ds_primary : R.color.ds_on_accent));
    }
}

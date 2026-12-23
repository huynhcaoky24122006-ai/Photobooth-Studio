package com.example.photoboothstudio.features.shop;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.photoboothstudio.R;
import com.example.photoboothstudio.models.Frame;
import com.example.photoboothstudio.models.Sticker;
import com.example.photoboothstudio.models.User;
import com.example.photoboothstudio.utils.ResourceStatusHelper;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

public class ShopAdapter extends RecyclerView.Adapter<ShopAdapter.ViewHolder> {
    public enum TypeFilter { ALL, FRAMES, STICKERS }
    public enum TierFilter { ALL, FREE, PAID, VIP, OWNED }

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
    private TypeFilter currentTypeFilter = TypeFilter.ALL;
    private TierFilter currentTierFilter = TierFilter.ALL;
    private User currentUser;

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

    public void setCurrentUser(@Nullable User user) {
        this.currentUser = user;
        applyFilter();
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
        applyFilter();
    }

    public void setTypeFilter(@NonNull TypeFilter filter) {
        currentTypeFilter = filter;
        applyFilter();
    }

    public void setTierFilter(@NonNull TierFilter filter) {
        currentTierFilter = filter;
        applyFilter();
    }

    private void applyFilter() {
        items.clear();
        if (currentTypeFilter == TypeFilter.ALL || currentTypeFilter == TypeFilter.FRAMES) {
            for (Frame f : allFrames) {
                if ("frame_none".equals(f.getId())) continue;
                if (matchesTier(f.getId(), f.isVIP(), f.getPriceInCoins(), unlockedFrames)) {
                    items.add(f);
                }
            }
        }
        if (currentTypeFilter == TypeFilter.ALL || currentTypeFilter == TypeFilter.STICKERS) {
            for (Sticker s : allStickers) {
                if (matchesTier(s.getId(), s.isVIP(), s.getPriceInCoins(), unlockedStickers)) {
                    items.add(s);
                }
            }
        }
        notifyDataSetChanged();
    }

    private boolean matchesTier(String resourceId, boolean isVip, int price, List<String> ownedIds) {
        ResourceStatusHelper.Status status = ResourceStatusHelper.getStatus(resourceId, isVip, price, ownedIds);

        // Kiểm tra xem vật phẩm đã được sở hữu / mở khóa hoàn toàn cho user này chưa
        boolean isOwnedOrUnlocked = ResourceStatusHelper.canUse(resourceId, isVip, price, ownedIds, currentUser);

        // QUY TẮC CHUNG CHO CỬA HÀNG:
        // Nếu vật phẩm ĐÃ SỞ HỮU / ĐÃ MỞ KHÓA (dù là Free, Trả phí đã mua, hay VIP của thành viên VIP):
        // -> Sẽ TỰ ĐỘNG XÓA/ẨN KHỎI CỬA HÀNG ở các tab mua sắm!
        // -> Chỉ hiển thị duy nhất khi người dùng chủ động chọn tab "Đã sở hữu" (OWNED).
        if (isOwnedOrUnlocked) {
            return currentTierFilter == TierFilter.OWNED;
        }

        // Đối với các vật phẩm CHƯA SỞ HỮU / CHƯA MỞ KHÓA:
        switch (currentTierFilter) {
            case FREE:
                return status == ResourceStatusHelper.Status.FREE;
            case PAID:
                return status == ResourceStatusHelper.Status.NOT_PURCHASED;
            case VIP:
                return status == ResourceStatusHelper.Status.VIP;
            case OWNED:
                return false; // Tab "Đã sở hữu" chỉ hiện những vật phẩm đã sở hữu ở trên
            case ALL:
            default:
                return true; // Mặc định hiện tất cả vật phẩm CHƯA sở hữu trong Shop để người dùng mua
        }
    }

    @NonNull @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_shop_resource, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Object item = items.get(position);
        boolean isUserVip = currentUser != null && currentUser.isVIP();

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

            ResourceStatusHelper.Status status = ResourceStatusHelper.getStatus(
                    frame.getId(), frame.isVIP(), frame.getPriceInCoins(), unlockedFrames);

            String priceLabel = ResourceStatusHelper.getPriceLabel(frame.isVIP(), frame.getPriceInCoins());
            holder.tvPrice.setText(priceLabel);
            if (frame.isVIP() || frame.getPriceInCoins() <= 0) {
                holder.tvPrice.setCompoundDrawablesWithIntrinsicBounds(0, 0, 0, 0);
            } else {
                holder.tvPrice.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ds_coin_dot, 0, 0, 0);
            }

            Glide.with(holder.itemView)
                    .load(resolveImageModel(holder.itemView, frame.getImageUrl()))
                    .placeholder(R.drawable.ic_frame_none)
                    .error(R.drawable.ic_frame_none)
                    .into(holder.ivResource);

            holder.tvVipBadge.setVisibility(frame.isVIP() ? View.VISIBLE : View.GONE);
            holder.tvOwnedBadge.setVisibility(View.VISIBLE);
            holder.tvOwnedBadge.setText(status.getLabel());

            String ctaText = ResourceStatusHelper.getCtaText(status, isUserVip);
            holder.btnBuy.setText(ctaText);
            holder.btnBuy.setEnabled(true);
            styleBuyButton(holder, status, isUserVip);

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

            ResourceStatusHelper.Status status = ResourceStatusHelper.getStatus(
                    sticker.getId(), sticker.isVIP(), sticker.getPriceInCoins(), unlockedStickers);

            String priceLabel = ResourceStatusHelper.getPriceLabel(sticker.isVIP(), sticker.getPriceInCoins());
            holder.tvPrice.setText(priceLabel);
            if (sticker.isVIP() || sticker.getPriceInCoins() <= 0) {
                holder.tvPrice.setCompoundDrawablesWithIntrinsicBounds(0, 0, 0, 0);
            } else {
                holder.tvPrice.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ds_coin_dot, 0, 0, 0);
            }

            Glide.with(holder.itemView)
                    .load(resolveImageModel(holder.itemView, sticker.getImageUrl()))
                    .placeholder(R.drawable.ic_frame_none)
                    .error(R.drawable.ic_frame_none)
                    .into(holder.ivResource);

            holder.tvVipBadge.setVisibility(sticker.isVIP() ? View.VISIBLE : View.GONE);
            holder.tvOwnedBadge.setVisibility(View.VISIBLE);
            holder.tvOwnedBadge.setText(status.getLabel());

            String ctaText = ResourceStatusHelper.getCtaText(status, isUserVip);
            holder.btnBuy.setText(ctaText);
            holder.btnBuy.setEnabled(true);
            styleBuyButton(holder, status, isUserVip);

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

    private static void styleBuyButton(@NonNull ViewHolder holder, @NonNull ResourceStatusHelper.Status status, boolean isUserVip) {
        Context c = holder.itemView.getContext();
        int bgColor;
        int textColor;

        switch (status) {
            case OWNED:
            case FREE:
                bgColor = R.color.ds_primary_soft;
                textColor = R.color.ds_primary;
                break;
            case VIP:
                if (isUserVip) {
                    bgColor = R.color.ds_gold_soft;
                    textColor = R.color.ds_ink;
                } else {
                    bgColor = R.color.vip_gold;
                    textColor = R.color.ds_ink;
                }
                break;
            case NOT_PURCHASED:
            default:
                bgColor = R.color.ds_accent;
                textColor = R.color.ds_on_accent;
                break;
        }

        holder.btnBuy.setBackgroundTintList(ColorStateList.valueOf(
                ContextCompat.getColor(c, bgColor)));
        holder.btnBuy.setTextColor(ContextCompat.getColor(c, textColor));
    }
}

package com.example.photoboothstudio.features.shop;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.example.photoboothstudio.R;
import com.example.photoboothstudio.models.Frame;
import com.example.photoboothstudio.models.Sticker;
import com.example.photoboothstudio.models.User;
import com.example.photoboothstudio.utils.ResourceStatusHelper;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

public class ResourceDetailBottomSheet extends BottomSheetDialogFragment {

    private static final String ARG_RESOURCE = "arg_resource";
    private static final String ARG_IS_OWNED = "arg_is_owned";
    private static final String ARG_USER = "arg_user";

    public interface OnBuyClickListener {
        void onBuyFrame(@NonNull Frame frame);
        void onBuySticker(@NonNull Sticker sticker);
    }

    private Object resourceItem;
    private boolean isOwned;
    private User currentUser;
    private OnBuyClickListener buyClickListener;

    public static ResourceDetailBottomSheet newInstanceFrame(@NonNull Frame frame, boolean isOwned) {
        return newInstanceFrame(frame, isOwned, null);
    }

    public static ResourceDetailBottomSheet newInstanceFrame(@NonNull Frame frame, @Nullable User currentUser) {
        boolean owned = currentUser != null && currentUser.getUnlockedFrameIds() != null && currentUser.getUnlockedFrameIds().contains(frame.getId());
        return newInstanceFrame(frame, owned, currentUser);
    }

    public static ResourceDetailBottomSheet newInstanceFrame(@NonNull Frame frame, boolean isOwned, @Nullable User currentUser) {
        ResourceDetailBottomSheet fragment = new ResourceDetailBottomSheet();
        Bundle args = new Bundle();
        args.putSerializable(ARG_RESOURCE, frame);
        args.putBoolean(ARG_IS_OWNED, isOwned);
        if (currentUser != null) {
            args.putSerializable(ARG_USER, currentUser);
        }
        fragment.setArguments(args);
        return fragment;
    }

    public static ResourceDetailBottomSheet newInstanceSticker(@NonNull Sticker sticker, boolean isOwned) {
        return newInstanceSticker(sticker, isOwned, null);
    }

    public static ResourceDetailBottomSheet newInstanceSticker(@NonNull Sticker sticker, @Nullable User currentUser) {
        boolean owned = currentUser != null && currentUser.getUnlockedStickerIds() != null && currentUser.getUnlockedStickerIds().contains(sticker.getId());
        return newInstanceSticker(sticker, owned, currentUser);
    }

    public static ResourceDetailBottomSheet newInstanceSticker(@NonNull Sticker sticker, boolean isOwned, @Nullable User currentUser) {
        ResourceDetailBottomSheet fragment = new ResourceDetailBottomSheet();
        Bundle args = new Bundle();
        args.putSerializable(ARG_RESOURCE, sticker);
        args.putBoolean(ARG_IS_OWNED, isOwned);
        if (currentUser != null) {
            args.putSerializable(ARG_USER, currentUser);
        }
        fragment.setArguments(args);
        return fragment;
    }

    public void setOnBuyClickListener(OnBuyClickListener buyClickListener) {
        this.buyClickListener = buyClickListener;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.bottom_sheet_resource_detail, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        if (getArguments() != null) {
            resourceItem = getArguments().getSerializable(ARG_RESOURCE);
            isOwned = getArguments().getBoolean(ARG_IS_OWNED, false);
            currentUser = (User) getArguments().getSerializable(ARG_USER);
        }

        if (resourceItem == null) {
            dismiss();
            return;
        }

        ImageView ivDetailPreview = view.findViewById(R.id.ivDetailPreview);
        TextView tvDetailVipBadge = view.findViewById(R.id.tvDetailVipBadge);
        TextView tvDetailOwnedBadge = view.findViewById(R.id.tvDetailOwnedBadge);
        TextView tvDetailName = view.findViewById(R.id.tvDetailName);
        TextView tvDetailType = view.findViewById(R.id.tvDetailType);
        TextView tvDetailLayoutInfo = view.findViewById(R.id.tvDetailLayoutInfo);
        TextView tvDetailPrice = view.findViewById(R.id.tvDetailPrice);
        MaterialButton btnDetailBuy = view.findViewById(R.id.btnDetailBuy);

        boolean isUserVip = currentUser != null && currentUser.isVIP();

        if (resourceItem instanceof Frame) {
            Frame frame = (Frame) resourceItem;
            tvDetailName.setText(frame.getName());

            String categoryText = !TextUtils.isEmpty(frame.getCategory()) ? " • Chủ đề: " + frame.getCategory() : "";
            tvDetailType.setText("Loại: Khung ảnh" + categoryText);

            String targetLayout = frame.getTargetLayout();
            tvDetailLayoutInfo.setVisibility(View.VISIBLE);
            if ("layout_1x1".equalsIgnoreCase(targetLayout)) {
                tvDetailLayoutInfo.setText("Bố cục: Ảnh đơn (1x1)\nKhung được thiết kế chuẩn dáng cho ảnh đơn.");
            } else if ("layout_2x2".equalsIgnoreCase(targetLayout)) {
                tvDetailLayoutInfo.setText("Bố cục: 4 ảnh (2x2)\nKhung được thiết kế phủ toàn bộ lưới 2x2.");
            } else if ("layout_strip3".equalsIgnoreCase(targetLayout)) {
                tvDetailLayoutInfo.setText("Bố cục: Strip 3 ảnh\nKhung được thiết kế liền khối cho dải 3 ảnh dọc.");
            } else {
                tvDetailLayoutInfo.setText("Bố cục: Tất cả bố cục\nKhung vuông phủ đều trên từng ô ảnh.");
            }

            List<String> ownedFrames = currentUser != null && currentUser.getUnlockedFrameIds() != null ? currentUser.getUnlockedFrameIds() : new ArrayList<>();
            ResourceStatusHelper.Status status = ResourceStatusHelper.getStatus(frame.getId(), frame.isVIP(), frame.getPriceInCoins(), ownedFrames);

            tvDetailPrice.setText(ResourceStatusHelper.getPriceLabel(frame.isVIP(), frame.getPriceInCoins()));
            tvDetailVipBadge.setVisibility(frame.isVIP() ? View.VISIBLE : View.GONE);
            tvDetailOwnedBadge.setVisibility(View.VISIBLE);
            tvDetailOwnedBadge.setText(status.getLabel());

            Glide.with(this)
                    .load(resolveImageModel(view, frame.getImageUrl()))
                    .placeholder(R.drawable.ic_frame_none)
                    .error(R.drawable.ic_frame_none)
                    .into(ivDetailPreview);

            String ctaText = ResourceStatusHelper.getCtaText(status, isUserVip);
            btnDetailBuy.setText(ctaText);
            btnDetailBuy.setEnabled(true);

            btnDetailBuy.setOnClickListener(v -> {
                dismiss();
                if (buyClickListener != null) {
                    buyClickListener.onBuyFrame(frame);
                }
            });

        } else if (resourceItem instanceof Sticker) {
            Sticker sticker = (Sticker) resourceItem;
            tvDetailName.setText(sticker.getName());
            tvDetailType.setText("Loại: Sticker");
            tvDetailLayoutInfo.setVisibility(View.GONE);

            List<String> ownedStickers = currentUser != null && currentUser.getUnlockedStickerIds() != null ? currentUser.getUnlockedStickerIds() : new ArrayList<>();
            ResourceStatusHelper.Status status = ResourceStatusHelper.getStatus(sticker.getId(), sticker.isVIP(), sticker.getPriceInCoins(), ownedStickers);

            tvDetailPrice.setText(ResourceStatusHelper.getPriceLabel(sticker.isVIP(), sticker.getPriceInCoins()));
            tvDetailVipBadge.setVisibility(sticker.isVIP() ? View.VISIBLE : View.GONE);
            tvDetailOwnedBadge.setVisibility(View.VISIBLE);
            tvDetailOwnedBadge.setText(status.getLabel());

            Glide.with(this)
                    .load(resolveImageModel(view, sticker.getImageUrl()))
                    .placeholder(R.drawable.ic_frame_none)
                    .error(R.drawable.ic_frame_none)
                    .into(ivDetailPreview);

            String ctaText = ResourceStatusHelper.getCtaText(status, isUserVip);
            btnDetailBuy.setText(ctaText);
            btnDetailBuy.setEnabled(true);

            btnDetailBuy.setOnClickListener(v -> {
                dismiss();
                if (buyClickListener != null) {
                    buyClickListener.onBuySticker(sticker);
                }
            });
        }
    }

    private Object resolveImageModel(@NonNull View view, String imageUrl) {
        if (TextUtils.isEmpty(imageUrl)) return R.drawable.ic_frame_none;
        if (imageUrl.startsWith("http://") || imageUrl.startsWith("https://")) return imageUrl;
        int resId = view.getResources().getIdentifier(imageUrl, "drawable", view.getContext().getPackageName());
        return resId != 0 ? resId : R.drawable.ic_frame_none;
    }
}
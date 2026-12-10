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
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.example.photoboothstudio.R;
import com.example.photoboothstudio.models.Frame;
import com.example.photoboothstudio.models.Sticker;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;

public class ResourceDetailBottomSheet extends BottomSheetDialogFragment {

    private static final String ARG_RESOURCE = "arg_resource";
    private static final String ARG_IS_OWNED = "arg_is_owned";

    public interface OnBuyClickListener {
        void onBuyFrame(@NonNull Frame frame);
        void onBuySticker(@NonNull Sticker sticker);
    }

    private Object resourceItem;
    private boolean isOwned;
    private OnBuyClickListener buyClickListener;

    public static ResourceDetailBottomSheet newInstanceFrame(@NonNull Frame frame, boolean isOwned) {
        ResourceDetailBottomSheet fragment = new ResourceDetailBottomSheet();
        Bundle args = new Bundle();
        args.putSerializable(ARG_RESOURCE, frame);
        args.putBoolean(ARG_IS_OWNED, isOwned);
        fragment.setArguments(args);
        return fragment;
    }

    public static ResourceDetailBottomSheet newInstanceSticker(@NonNull Sticker sticker, boolean isOwned) {
        ResourceDetailBottomSheet fragment = new ResourceDetailBottomSheet();
        Bundle args = new Bundle();
        args.putSerializable(ARG_RESOURCE, sticker);
        args.putBoolean(ARG_IS_OWNED, isOwned);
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

            tvDetailPrice.setText(frame.getPriceInCoins() + " Xu");
            tvDetailVipBadge.setVisibility(frame.isVIP() ? View.VISIBLE : View.GONE);
            tvDetailOwnedBadge.setVisibility(isOwned ? View.VISIBLE : View.GONE);

            Glide.with(this)
                    .load(resolveImageModel(view, frame.getImageUrl()))
                    .placeholder(R.drawable.ic_frame_none)
                    .error(R.drawable.ic_frame_none)
                    .into(ivDetailPreview);

            btnDetailBuy.setEnabled(!isOwned);
            btnDetailBuy.setText(isOwned ? "Đã sở hữu" : "Mua ngay");
            btnDetailBuy.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    isOwned ? ContextCompat.getColor(requireContext(), R.color.muted_sage)
                            : ContextCompat.getColor(requireContext(), R.color.coral_pink)));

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

            tvDetailPrice.setText(sticker.getPriceInCoins() + " Xu");
            tvDetailVipBadge.setVisibility(sticker.isVIP() ? View.VISIBLE : View.GONE);
            tvDetailOwnedBadge.setVisibility(isOwned ? View.VISIBLE : View.GONE);

            Glide.with(this)
                    .load(resolveImageModel(view, sticker.getImageUrl()))
                    .placeholder(R.drawable.ic_frame_none)
                    .error(R.drawable.ic_frame_none)
                    .into(ivDetailPreview);

            btnDetailBuy.setEnabled(!isOwned);
            btnDetailBuy.setText(isOwned ? "Đã sở hữu" : "Mua ngay");
            btnDetailBuy.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    isOwned ? ContextCompat.getColor(requireContext(), R.color.muted_sage)
                            : ContextCompat.getColor(requireContext(), R.color.coral_pink)));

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

package com.example.photoboothstudio.features.editor;

import android.content.Context;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.photoboothstudio.R;
import com.example.photoboothstudio.models.Frame;
import com.example.photoboothstudio.utils.ResourceStatusHelper;
import com.google.android.material.card.MaterialCardView;

import java.util.List;

/**
 * FrameAdapter - hiển thị danh sách khung ảnh trong EditorActivity.
 */
public class FrameAdapter extends RecyclerView.Adapter<FrameAdapter.FrameViewHolder> {

    public interface OnFrameSelectedListener {
        void onFrameSelected(Frame frame);
    }

    public interface LockEvaluator {
        boolean isLocked(@NonNull Frame frame);
    }

    public interface StatusEvaluator {
        @NonNull
        ResourceStatusHelper.Status getStatus(@NonNull Frame frame);
    }

    private final List<Frame> frames;
    private final OnFrameSelectedListener listener;
    private final LockEvaluator lockEvaluator;
    private final StatusEvaluator statusEvaluator;
    private int selectedPosition;

    public FrameAdapter(List<Frame> frames,
                        OnFrameSelectedListener listener,
                        @NonNull LockEvaluator lockEvaluator) {
        this(frames, listener, lockEvaluator, frame ->
                frame.isVIP() ? ResourceStatusHelper.Status.VIP : ResourceStatusHelper.Status.NOT_PURCHASED);
    }

    public FrameAdapter(List<Frame> frames,
                        OnFrameSelectedListener listener,
                        @NonNull LockEvaluator lockEvaluator,
                        @NonNull StatusEvaluator statusEvaluator) {
        this.frames = frames;
        this.listener = listener;
        this.lockEvaluator = lockEvaluator;
        this.statusEvaluator = statusEvaluator;
    }

    public void selectFrameById(@Nullable String frameId) {
        if (frameId == null) return;
        for (int i = 0; i < frames.size(); i++) {
            if (frameId.equals(frames.get(i).getId())) {
                int old = selectedPosition;
                selectedPosition = i;
                notifyItemChanged(old);
                notifyItemChanged(selectedPosition);
                return;
            }
        }
    }

    @NonNull
    @Override
    public FrameViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_frame, parent, false);
        return new FrameViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull FrameViewHolder holder, int position) {
        Frame frame = frames.get(position);
        Context context = holder.itemView.getContext();

        holder.tvName.setText(frame.getName());
        Object model = resolveFrameModel(context, frame.getImageUrl());
        Glide.with(context)
                .load(model)
                .placeholder(R.drawable.ic_frame_none)
                .error(R.drawable.ic_frame_none)
                .into(holder.imgPreview);

        boolean isNone = "frame_none".equals(frame.getId());
        if (isNone) {
            holder.tvVipBadge.setVisibility(View.GONE);
            holder.ivLock.setVisibility(View.GONE);
            holder.tvStatusBadge.setVisibility(View.GONE);
        } else {
            ResourceStatusHelper.Status status = statusEvaluator.getStatus(frame);
            holder.tvVipBadge.setVisibility(frame.isVIP() ? View.VISIBLE : View.GONE);
            holder.ivLock.setVisibility(lockEvaluator.isLocked(frame) ? View.VISIBLE : View.GONE);
            holder.tvStatusBadge.setVisibility(View.VISIBLE);
            holder.tvStatusBadge.setText(status.getLabel());

            int badgeColor;
            switch (status) {
                case OWNED:
                    badgeColor = ContextCompat.getColor(context, R.color.muted_sage);
                    break;
                case FREE:
                    badgeColor = ContextCompat.getColor(context, R.color.success_green);
                    break;
                case VIP:
                    badgeColor = ContextCompat.getColor(context, R.color.vip_gold);
                    break;
                case NOT_PURCHASED:
                default:
                    badgeColor = ContextCompat.getColor(context, R.color.gray_dark);
                    break;
            }
            holder.tvStatusBadge.setTextColor(badgeColor);
        }

        boolean selected = position == selectedPosition;
        holder.card.setStrokeWidth(dp(context, selected ? 3 : 1));
        holder.card.setStrokeColor(ContextCompat.getColor(context,
                selected ? R.color.coral_pink : R.color.card_stroke_subtle));

        holder.itemView.setOnClickListener(v -> {
            int currentPosition = holder.getBindingAdapterPosition();
            if (currentPosition == RecyclerView.NO_POSITION) {
                return;
            }
            int oldPosition = selectedPosition;
            selectedPosition = currentPosition;
            notifyItemChanged(oldPosition);
            notifyItemChanged(selectedPosition);
            if (listener != null) {
                listener.onFrameSelected(frames.get(currentPosition));
            }
        });
    }

    @Override
    public int getItemCount() {
        return frames.size();
    }

    private static Object resolveFrameModel(Context context, String imageUrl) {
        if (TextUtils.isEmpty(imageUrl)) return R.drawable.ic_frame_none;
        if (imageUrl.startsWith("http://") || imageUrl.startsWith("https://")) return imageUrl;
        int resId = context.getResources().getIdentifier(imageUrl, "drawable", context.getPackageName());
        return resId != 0 ? resId : R.drawable.ic_frame_none;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static class FrameViewHolder extends RecyclerView.ViewHolder {
        final MaterialCardView card;
        final ImageView imgPreview;
        final ImageView ivLock;
        final TextView tvName;
        final TextView tvVipBadge;
        final TextView tvStatusBadge;

        FrameViewHolder(@NonNull View itemView) {
            super(itemView);
            card = itemView.findViewById(R.id.cardFrame);
            imgPreview = itemView.findViewById(R.id.imgFrame);
            ivLock = itemView.findViewById(R.id.ivLock);
            tvName = itemView.findViewById(R.id.tvFrameName);
            tvVipBadge = itemView.findViewById(R.id.tvVipBadge);
            tvStatusBadge = itemView.findViewById(R.id.tvStatusBadge);
        }
    }
}

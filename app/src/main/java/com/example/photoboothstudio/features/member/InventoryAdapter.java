package com.example.photoboothstudio.features.member;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.photoboothstudio.R;
import com.example.photoboothstudio.models.Frame;
import com.example.photoboothstudio.models.Sticker;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

public class InventoryAdapter extends RecyclerView.Adapter<InventoryAdapter.InventoryViewHolder> {

    public interface OnItemUseListener {
        void onUseFrame(@NonNull Frame frame);
        void onUseSticker(@NonNull Sticker sticker);
    }

    private final OnItemUseListener listener;
    private final List<Object> items = new ArrayList<>();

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
    public InventoryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_shop_resource, parent, false);
        return new InventoryViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull InventoryViewHolder holder, int position) {
        Object item = items.get(position);
        if (item instanceof Frame) {
            Frame frame = (Frame) item;
            holder.tvName.setText(frame.getName());
            holder.tvPrice.setText("Đã sở hữu");
            holder.btnBuy.setText("Dùng ngay");
            Glide.with(holder.itemView.getContext())
                    .load(frame.getImageUrl())
                    .placeholder(R.drawable.ic_launcher_background)
                    .into(holder.ivResource);

            holder.btnBuy.setOnClickListener(v -> {
                if (listener != null) listener.onUseFrame(frame);
            });
        } else if (item instanceof Sticker) {
            Sticker sticker = (Sticker) item;
            holder.tvName.setText(sticker.getName());
            holder.tvPrice.setText("Đã sở hữu");
            holder.btnBuy.setText("Dùng ngay");
            Glide.with(holder.itemView.getContext())
                    .load(sticker.getImageUrl())
                    .placeholder(R.drawable.ic_launcher_background)
                    .into(holder.ivResource);

            holder.btnBuy.setOnClickListener(v -> {
                if (listener != null) listener.onUseSticker(sticker);
            });
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class InventoryViewHolder extends RecyclerView.ViewHolder {
        ImageView ivResource;
        TextView tvName, tvPrice;
        MaterialButton btnBuy;

        public InventoryViewHolder(@NonNull View itemView) {
            super(itemView);
            ivResource = itemView.findViewById(R.id.ivResource);
            tvName = itemView.findViewById(R.id.tvName);
            tvPrice = itemView.findViewById(R.id.tvPrice);
            btnBuy = itemView.findViewById(R.id.btnBuy);
        }
    }
}

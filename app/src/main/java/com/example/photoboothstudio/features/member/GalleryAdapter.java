package com.example.photoboothstudio.features.member;

import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.photoboothstudio.R;
import com.example.photoboothstudio.data.remote.FirebaseStorageHelper;
import com.example.photoboothstudio.models.Photo;

import java.util.ArrayList;
import java.util.List;

/**
 * GalleryAdapter - hiển thị lưới ảnh trong Kho Ảnh của Member.
 * Ảnh mới tải bằng StorageReference. photoUrl chỉ là fallback tương thích dữ liệu cũ.
 */
public class GalleryAdapter extends RecyclerView.Adapter<GalleryAdapter.PhotoViewHolder> {

    public interface OnPhotoClickListener {
        void onPhotoClick(@NonNull Photo photo);
    }

    private final List<Photo> photos = new ArrayList<>();
    private final OnPhotoClickListener listener;

    public GalleryAdapter(OnPhotoClickListener listener) {
        this.listener = listener;
    }

    /** Thay toàn bộ danh sách ảnh đang hiển thị. */
    public void setPhotos(List<Photo> newPhotos) {
        photos.clear();
        if (newPhotos != null) {
            photos.addAll(newPhotos);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public PhotoViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_gallery_photo, parent, false);
        return new PhotoViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull PhotoViewHolder holder, int position) {
        Photo photo = photos.get(position);

        Object glideModel;
        if ((photo.getStoragePath() == null || photo.getStoragePath().trim().isEmpty())
                && photo.getPhotoUrl() != null && !photo.getPhotoUrl().trim().isEmpty()) {
            glideModel = photo.getPhotoUrl();
        } else {
            glideModel = FirebaseStorageHelper.getInstance().resolveMemberPhotoReference(photo);
        }
        Glide.with(holder.itemView.getContext())
                .load(glideModel)
                .centerCrop()
                .placeholder(new ColorDrawable(Color.parseColor("#EEEEEE")))
                .error(R.drawable.ic_frame_none)
                .into(holder.imgPhoto);

        holder.itemView.setOnClickListener(v -> {
            int currentPosition = holder.getBindingAdapterPosition();
            if (currentPosition == RecyclerView.NO_POSITION) {
                return;
            }
            if (listener != null) {
                listener.onPhotoClick(photos.get(currentPosition));
            }
        });
    }

    @Override
    public int getItemCount() {
        return photos.size();
    }

    static class PhotoViewHolder extends RecyclerView.ViewHolder {
        final ImageView imgPhoto;

        PhotoViewHolder(@NonNull View itemView) {
            super(itemView);
            imgPhoto = itemView.findViewById(R.id.imgPhoto);
        }
    }
}
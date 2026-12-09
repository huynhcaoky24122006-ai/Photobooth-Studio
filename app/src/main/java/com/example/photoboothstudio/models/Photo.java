package com.example.photoboothstudio.models;

import com.google.firebase.firestore.PropertyName;

import java.io.Serializable;

/**
 * Photo đại diện cho đối tượng Bức ảnh đã hoàn thành
 * ID, link đếm/tải trên Cloud Storage, thời gian tạo, ID chủ sở hữu và quyền riêng tư
 */
public class Photo implements Serializable {
    private String id;          // ID duy nhất của bức ảnh
    private String photoUrl;    // Link URL tải ảnh từ Firebase Storage
    private long createdAt;     // Timestamp thời điểm tạo/chụp ảnh (milliseconds)
    private String ownerId;     // ID người dùng sở hữu (Uid từ Firebase Auth hoặc "GUEST")
    private boolean isPrivate;  // Trạng thái riêng tư (true: chỉ chủ sở hữu xem được, false: công khai)
    private String storagePath; // Đường dẫn file trong Firebase Storage (vd: "photos/uid/id.jpg"); null với ảnh cũ

    // Đừng xóa constructor rỗng
    public Photo() {
    }

    // Constructor 5 tham số (giữ lại để code/test cũ vẫn dùng được, storagePath = null)
    public Photo(String id, String photoUrl, long createdAt, String ownerId, boolean isPrivate) {
        this(id, photoUrl, createdAt, ownerId, isPrivate, null);
    }

    // Constructor đầy đủ tham số
    public Photo(String id, String photoUrl, long createdAt, String ownerId, boolean isPrivate,
                 String storagePath) {
        this.id = id;
        this.photoUrl = photoUrl;
        this.createdAt = createdAt;
        this.ownerId = ownerId;
        this.isPrivate = isPrivate;
        this.storagePath = storagePath;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getPhotoUrl() {
        return photoUrl;
    }

    public void setPhotoUrl(String photoUrl) {
        this.photoUrl = photoUrl;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public String getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(String ownerId) {
        this.ownerId = ownerId;
    }

    @PropertyName("private")
    public boolean isPrivate() {
        return isPrivate;
    }

    @PropertyName("private")
    public void setPrivate(boolean aPrivate) {
        isPrivate = aPrivate;
    }

    public String getStoragePath() {
        return storagePath;
    }

    public void setStoragePath(String storagePath) {
        this.storagePath = storagePath;
    }

    // Migration: dữ liệu cũ có thể chỉ có photoUrl; dữ liệu mới lưu storagePath và để photoUrl trống/null.
    // storagePath là nguồn chuẩn để tải bằng Firebase Storage SDK; không tạo download URL mới.

}
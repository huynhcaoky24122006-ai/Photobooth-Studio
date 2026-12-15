package com.example.photoboothstudio.data.local.entities;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

import com.example.photoboothstudio.models.PhotoWindow;

import java.util.List;
import java.util.Objects;

/**
 * Bản ghi khung ảnh trong bảng frames của Room.
 * Các trường tương ứng với model Frame để FrameMapper chuyển đổi dữ liệu.
 */
@Entity(tableName = "frames")
public class FrameEntity {

    @PrimaryKey
    @NonNull
    private String id;

    private String name;
    private String imageUrl;
    private boolean isVIP;
    private int priceInCoins;
    private String category;

    @NonNull
    @ColumnInfo(name = "targetLayout", defaultValue = "'ALL'")
    private String targetLayout = "ALL";

    @ColumnInfo(name = "canvasWidth", defaultValue = "0")
    private int canvasWidth;

    @ColumnInfo(name = "canvasHeight", defaultValue = "0")
    private int canvasHeight;

    @ColumnInfo(name = "photoWindows")
    private List<PhotoWindow> photoWindows;

    public FrameEntity(@NonNull String id, String name, String imageUrl,
                       boolean isVIP, int priceInCoins, String category, @NonNull String targetLayout,
                       int canvasWidth, int canvasHeight, List<PhotoWindow> photoWindows) {
        this.id = Objects.requireNonNull(id, "Frame ID must not be null");
        this.name = name;
        this.imageUrl = imageUrl;
        this.isVIP = isVIP;
        this.priceInCoins = priceInCoins;
        this.category = category;
        setTargetLayout(targetLayout);
        this.canvasWidth = canvasWidth;
        this.canvasHeight = canvasHeight;
        this.photoWindows = photoWindows;
    }

    @Ignore
    public FrameEntity(@NonNull String id, String name, String imageUrl,
                       boolean isVIP, int priceInCoins, String category, @NonNull String targetLayout) {
        this(id, name, imageUrl, isVIP, priceInCoins, category, targetLayout, 0, 0, null);
    }

    @Ignore
    public FrameEntity(@NonNull String id, String name, String imageUrl,
                       boolean isVIP, int priceInCoins, String category) {
        this(id, name, imageUrl, isVIP, priceInCoins, category, "ALL");
    }

    @NonNull
    public String getId() {
        return id;
    }

    public void setId(@NonNull String id) {
        this.id = Objects.requireNonNull(id, "Frame ID must not be null");
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    public boolean isVIP() {
        return isVIP;
    }

    public void setVIP(boolean isVIP) {
        this.isVIP = isVIP;
    }

    public int getPriceInCoins() {
        return priceInCoins;
    }

    public void setPriceInCoins(int priceInCoins) {
        this.priceInCoins = priceInCoins;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    @NonNull
    public String getTargetLayout() {
        return (targetLayout != null && !targetLayout.trim().isEmpty()) ? targetLayout.trim() : "ALL";
    }

    public void setTargetLayout(@NonNull String targetLayout) {
        this.targetLayout = (targetLayout != null && !targetLayout.trim().isEmpty()) ? targetLayout.trim() : "ALL";
    }

    public int getCanvasWidth() {
        return canvasWidth;
    }

    public void setCanvasWidth(int canvasWidth) {
        this.canvasWidth = canvasWidth;
    }

    public int getCanvasHeight() {
        return canvasHeight;
    }

    public void setCanvasHeight(int canvasHeight) {
        this.canvasHeight = canvasHeight;
    }

    public List<PhotoWindow> getPhotoWindows() {
        return photoWindows;
    }

    public void setPhotoWindows(List<PhotoWindow> photoWindows) {
        this.photoWindows = photoWindows;
    }
}

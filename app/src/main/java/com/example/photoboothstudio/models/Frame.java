package com.example.photoboothstudio.models;

import java.io.Serializable;

/**
 * Frame đại diện cho đối tượng Khung ảnh (Level 0)
 * Chứa thông tin cấu hình khung: ID, link ảnh PNG, cờ VIP, giá Xu, loại danh mục và targetLayout (ALL, layout_1x1, layout_2x2, layout_strip3).
 */
public class Frame implements Serializable {
    private String id;           // ID duy nhất (vd: "frame_001")
    private String name;         // Tên khung (vd: "Khung Chào Xuân")
    private String imageUrl;     // URL ảnh PNG viền khung (lưu trên Firebase Storage)
    private boolean isVIP;       // Kiểm tra VIP
    private int priceInCoins;    // Giá mua bằng Xu (0 nếu là miễn phí)
    private String category;     // Danh mục/Chủ đề (vd: "Vintage", "Cute", "Event")
    private String targetLayout = "ALL"; // Mục tiêu bố cục: ALL, layout_1x1, layout_2x2, layout_strip3

    // Constructor rỗng dùng cho Firebase toObject()
    public Frame() {
    }

    // Constructor đầy đủ tham số tương thích ngược
    public Frame(String id, String name, String imageUrl, boolean isVIP, int priceInCoins, String category) {
        this(id, name, imageUrl, isVIP, priceInCoins, category, "ALL");
    }

    // Constructor đầy đủ bao gồm targetLayout
    public Frame(String id, String name, String imageUrl, boolean isVIP, int priceInCoins, String category, String targetLayout) {
        this.id = id;
        this.name = name;
        this.imageUrl = imageUrl;
        this.isVIP = isVIP;
        this.priceInCoins = priceInCoins;
        this.category = category;
        setTargetLayout(targetLayout);
    }

    // --- Getters and Setters ---

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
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

    public String getTargetLayout() {
        return (targetLayout != null && !targetLayout.trim().isEmpty()) ? targetLayout.trim() : "ALL";
    }

    public void setTargetLayout(String targetLayout) {
        this.targetLayout = (targetLayout != null && !targetLayout.trim().isEmpty()) ? targetLayout.trim() : "ALL";
    }
}

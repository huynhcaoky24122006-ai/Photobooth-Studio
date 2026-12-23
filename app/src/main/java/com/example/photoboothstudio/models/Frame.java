package com.example.photoboothstudio.models;

import android.graphics.RectF;
import com.google.firebase.firestore.PropertyName;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Frame đại diện cho đối tượng Khung ảnh (Level 0)
 * Chứa thông tin cấu hình khung: ID, link ảnh PNG, cờ VIP, giá Xu, loại danh mục, targetLayout và metadata photoWindows.
 */
public class Frame implements Serializable {
    private String id;           // ID duy nhất (vd: "frame_001")
    private String name;         // Tên khung (vd: "Khung Chào Xuân")
    private String imageUrl;     // URL ảnh PNG viền khung (lưu trên Firebase Storage)

    @PropertyName("vip")
    private boolean isVIP;       // Kiểm tra VIP
    private int priceInCoins;    // Giá mua bằng Xu (0 nếu là miễn phí)
    private String category;     // Danh mục/Chủ đề (vd: "Vintage", "Cute", "Event")
    private String targetLayout = "ALL"; // Mục tiêu bố cục: ALL, layout_1x1, layout_2x2, layout_strip3
    private int canvasWidth;     // Chiều rộng canvas (vd: 948, 1896)
    private int canvasHeight;    // Chiều cao canvas (vd: 948, 2796)
    private List<PhotoWindow> photoWindows; // Danh sách các ô cửa sổ ảnh

    // Constructor rỗng dùng cho Firebase toObject()
    public Frame() {
    }

    // Constructor tương thích ngược
    public Frame(String id, String name, String imageUrl, boolean isVIP, int priceInCoins, String category) {
        this(id, name, imageUrl, isVIP, priceInCoins, category, "ALL");
    }

    // Constructor bao gồm targetLayout
    public Frame(String id, String name, String imageUrl, boolean isVIP, int priceInCoins, String category, String targetLayout) {
        this(id, name, imageUrl, isVIP, priceInCoins, category, targetLayout, 0, 0, null);
    }

    // Constructor đầy đủ tham số bao gồm metadata
    public Frame(String id, String name, String imageUrl, boolean isVIP, int priceInCoins,
                 String category, String targetLayout, int canvasWidth, int canvasHeight, List<PhotoWindow> photoWindows) {
        this.id = id;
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

    @PropertyName("vip")
    public boolean isVIP() {
        return isVIP;
    }

    @PropertyName("vip")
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

    public int getCanvasWidth() {
        if (canvasWidth > 0) return canvasWidth;
        return LayoutGeometry.forLayoutId(getTargetLayout()).getCanvasWidth();
    }

    public void setCanvasWidth(int canvasWidth) {
        this.canvasWidth = canvasWidth;
    }

    public int getCanvasHeight() {
        if (canvasHeight > 0) return canvasHeight;
        return LayoutGeometry.forLayoutId(getTargetLayout()).getCanvasHeight();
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

    /**
     * Lấy danh sách PhotoWindow hiệu lực.
     * Nếu không có photoWindows cấu hình sẵn (khung cũ), tự động fallback tính từ LayoutGeometry.
     */
    public List<PhotoWindow> getEffectivePhotoWindows() {
        if (photoWindows != null && !photoWindows.isEmpty()) {
            return photoWindows;
        }
        List<PhotoWindow> defaults = new ArrayList<>();
        LayoutGeometry geometry = LayoutGeometry.forLayoutId(getTargetLayout());
        List<RectF> cellRects = geometry.getCellRects();
        for (int i = 0; i < cellRects.size(); i++) {
            RectF rect = cellRects.get(i);
            defaults.add(new PhotoWindow(rect.left, rect.top, rect.width(), rect.height(), i));
        }
        return defaults;
    }
}
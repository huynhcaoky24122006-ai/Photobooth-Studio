package com.example.photoboothstudio.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.photoboothstudio.models.User;

import java.util.List;

/**
 * Chuẩn hóa logic xác định phân hạng (FREE, PAID, VIP), trạng thái hiển thị ("Đã sở hữu", "Miễn phí", "VIP", "Chưa mua")
 * và quyền sử dụng tài nguyên (Frame/Sticker) đồng nhất trên Shop, Editor và Inventory.
 */
public final class ResourceStatusHelper {

    public enum Tier {
        FREE("Miễn phí"),
        PAID("Trả phí"),
        VIP("VIP");

        private final String label;

        Tier(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public enum Status {
        OWNED("Đã sở hữu"),
        FREE("Miễn phí"),
        VIP("VIP"),
        NOT_PURCHASED("Chưa mua");

        private final String label;

        Status(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    private ResourceStatusHelper() {
    }

    /**
     * Xác định phân hạng nội dung độc lập với trạng thái sở hữu của user.
     */
    @NonNull
    public static Tier getTier(boolean isVipResource, int priceInCoins) {
        if (isVipResource) {
            return Tier.VIP;
        }
        if (priceInCoins <= 0) {
            return Tier.FREE;
        }
        return Tier.PAID;
    }

    /**
     * Xác định trạng thái hiển thị của tài nguyên theo thứ tự ưu tiên:
     * 1. ID nằm trong danh sách sở hữu -> Đã sở hữu
     * 2. Tài nguyên VIP chưa sở hữu -> VIP
     * 3. Tài nguyên không VIP giá <= 0 -> Miễn phí
     * 4. Tài nguyên không VIP giá > 0 chưa sở hữu -> Chưa mua
     */
    @NonNull
    public static Status getStatus(@Nullable String resourceId,
                                   boolean isVipResource,
                                   int priceInCoins,
                                   @Nullable List<String> ownedIds) {
        if (resourceId != null && ownedIds != null && ownedIds.contains(resourceId)) {
            return Status.OWNED;
        }
        if (isVipResource) {
            return Status.VIP;
        }
        if (priceInCoins <= 0) {
            return Status.FREE;
        }
        return Status.NOT_PURCHASED;
    }

    /** Overload tương thích ngược */
    @NonNull
    public static Status getStatus(@Nullable String resourceId,
                                   boolean isVipResource,
                                   @Nullable List<String> ownedIds) {
        return getStatus(resourceId, isVipResource, 0, ownedIds);
    }

    /**
     * Trả về nhãn hiển thị giá/loại tài nguyên dùng chung cho Shop, BottomSheet & Editor.
     */
    @NonNull
    public static String getPriceLabel(boolean isVipResource, int priceInCoins) {
        if (isVipResource) {
            return "VIP";
        }
        if (priceInCoins <= 0) {
            return "Miễn phí";
        }
        return priceInCoins + " Xu";
    }

    /**
     * Trả về text hiển thị trên nút CTA.
     */
    @NonNull
    public static String getCtaText(@NonNull Status status, boolean isUserVip) {
        switch (status) {
            case OWNED:
                return "Đã sở hữu";
            case FREE:
                return "Dùng ngay";
            case VIP:
                return isUserVip ? "Dùng ngay" : "Cần VIP";
            case NOT_PURCHASED:
            default:
                return "Mua ngay";
        }
    }

    /**
     * Kiểm tra quyền sử dụng thực tế (Cách A: VIP được dùng ngay item VIP, không cần mua Xu):
     * - Đã sở hữu -> được dùng.
     * - Tài nguyên VIP -> người dùng có gói VIP (currentUser.isVIP() == true) được dùng ngay.
     * - Tài nguyên miễn phí (priceInCoins <= 0 và không VIP) -> được dùng ngay.
     */
    public static boolean canUse(@Nullable String resourceId,
                                 boolean isVipResource,
                                 int priceInCoins,
                                 @Nullable List<String> ownedIds,
                                 @Nullable User currentUser) {
        if (resourceId != null && ownedIds != null && ownedIds.contains(resourceId)) {
            return true;
        }
        if (isVipResource) {
            return currentUser != null && currentUser.isVIP();
        }
        return priceInCoins <= 0;
    }
}
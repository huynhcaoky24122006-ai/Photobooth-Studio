package com.example.photoboothstudio.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.photoboothstudio.models.User;

import java.util.List;

/**
 * Chuẩn hóa logic xác định trạng thái hiển thị ("Đã sở hữu", "VIP", "Chưa mua")
 * và quyền sử dụng tài nguyên (Frame/Sticker) đồng nhất trên Shop, Editor và Inventory.
 */
public final class ResourceStatusHelper {

    public enum Status {
        OWNED("Đã sở hữu"),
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
     * Xác định trạng thái hiển thị của tài nguyên theo thứ tự ưu tiên:
     * 1. ID nằm trong danh sách sở hữu -> Đã sở hữu
     * 2. Tài nguyên VIP chưa sở hữu -> VIP
     * 3. Tài nguyên không VIP chưa sở hữu -> Chưa mua
     */
    @NonNull
    public static Status getStatus(@Nullable String resourceId,
                                   boolean isVipResource,
                                   @Nullable List<String> ownedIds) {
        if (resourceId != null && ownedIds != null && ownedIds.contains(resourceId)) {
            return Status.OWNED;
        }
        if (isVipResource) {
            return Status.VIP;
        }
        return Status.NOT_PURCHASED;
    }

    /**
     * Kiểm tra quyền sử dụng thực tế:
     * - Đã sở hữu -> được dùng.
     * - Tài nguyên VIP -> người dùng có gói VIP vẫn dùng được dù ID chưa nằm trong danh sách unlocked.
     * - Tài nguyên miễn phí (priceInCoins <= 0 và không VIP) -> được dùng.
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

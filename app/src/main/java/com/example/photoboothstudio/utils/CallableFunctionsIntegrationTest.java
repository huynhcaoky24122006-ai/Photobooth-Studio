package com.example.photoboothstudio.utils;

import android.util.Log;

import androidx.annotation.NonNull;

import com.example.photoboothstudio.data.remote.FirestoreHelper;
import com.example.photoboothstudio.models.Frame;
import com.example.photoboothstudio.models.Sticker;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * CallableFunctionsIntegrationTest là lớp kiểm thử / debug chuyên biệt cho 6 Firebase Callable Functions.
 *
 * QUY TẮC KIỂM THỬ:
 * 1. Lớp này CHỈ được gọi thủ công khi cần debug/test, KHÔNG tự động chạy khi app khởi động.
 * 2. Không ghi log thông tin nhạy cảm hoặc Auth Token vào Logcat.
 * 3. Mỗi phép thử sẽ ghi log rõ ràng: Tên callable, kết quả thành công/thất bại, và dữ liệu phản hồi.
 */
public class CallableFunctionsIntegrationTest {

    private static final String TAG = "CallableTest";
    private static final String REGION = "us-central1";

    private final FirestoreHelper firestoreHelper;

    public CallableFunctionsIntegrationTest() {
        this.firestoreHelper = FirestoreHelper.getInstance();
    }

    // ==================== TEST CHỈ ĐỌC (READ-ONLY) ====================

    /**
     * Kiểm tra trạng thái xác thực Firebase Auth và cấu hình Region của Firebase Functions.
     */
    public void testAuthStatus() {
        Log.i(TAG, "=== [TEST READ-ONLY] KIỂM TRA TRẠNG THÁI XÁC THỰC & REGION ===");
        Log.i(TAG, "Configured Functions Region: " + REGION);

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser != null) {
            Log.i(TAG, "[SUCCESS] Firebase Auth đã đăng nhập.");
            Log.i(TAG, "  - Current UID: " + currentUser.getUid());
            Log.i(TAG, "  - Email: " + (currentUser.getEmail() != null ? currentUser.getEmail() : "N/A"));
        } else {
            Log.w(TAG, "[WARNING] Firebase Auth CHƯA đăng nhập. Các Callable Functions yêu cầu Auth sẽ bị từ chối!");
        }
    }

    /**
     * Tự động khởi tạo (Seed) dữ liệu mẫu cho collection 'frames' và 'stickers' trên Firestore,
     * đảm bảo chuẩn 100% tên trường (fields) mà backend coin.js đang đọc:
     * - 'vip' (boolean)
     * - 'priceInCoins' (number)
     */
    public void seedTestItems() {
        Log.i(TAG, "=== [SEED DATA] TẠO DỮ LIỆU THỬ NGHIỆM FRAMES & STICKERS ===");

        // 1. Tạo Document trong collection 'frames'
        Map<String, Object> frameData = new HashMap<>();
        frameData.put("id", "frame_test_001");
        frameData.put("name", "Khung Chào Xuân");
        frameData.put("imageUrl", "https://example.com/frame1.png");
        frameData.put("vip", false);
        frameData.put("priceInCoins", 10);
        frameData.put("category", "Event");

        FirebaseFirestore.getInstance().collection("frames").document("frame_test_001")
                .set(frameData)
                .addOnSuccessListener(unused -> Log.i(TAG, "[SEED SUCCESS] Đã tạo Frame 'frame_test_001' (vip=false, priceInCoins=10) trên Firestore."))
                .addOnFailureListener(e -> Log.e(TAG, "[SEED FAILED] Lỗi tạo Frame: " + e.getMessage()));

        // 2. Tạo Document trong collection 'stickers'
        Map<String, Object> stickerData = new HashMap<>();
        stickerData.put("id", "sticker_test_001");
        stickerData.put("name", "Sticker Mèo Cười");
        stickerData.put("imageUrl", "https://example.com/sticker1.png");
        stickerData.put("vip", false);
        stickerData.put("priceInCoins", 5);

        FirebaseFirestore.getInstance().collection("stickers").document("sticker_test_001")
                .set(stickerData)
                .addOnSuccessListener(unused -> Log.i(TAG, "[SEED SUCCESS] Đã tạo Sticker 'sticker_test_001' (vip=false, priceInCoins=5) trên Firestore."))
                .addOnFailureListener(e -> Log.e(TAG, "[SEED FAILED] Lỗi tạo Sticker: " + e.getMessage()));
    }

    /**
     * Liệt kê danh sách tất cả Frame và Sticker có sẵn trên Firestore.
     */
    public void listAvailableItems() {
        Log.i(TAG, "=== [READ-ONLY] LIỆT KÊ TÀI NGUYÊN TRÊN FIRESTORE ===");

        firestoreHelper.getAllFrames(new FirestoreHelper.FirestoreCallback<List<Frame>>() {
            @Override
            public void onSuccess(List<Frame> frames) {
                Log.i(TAG, "--- DANH SÁCH FRAMES (" + (frames != null ? frames.size() : 0) + ") ---");
                if (frames != null) {
                    for (Frame f : frames) {
                        Log.i(TAG, "  - ID: " + f.getId() + " | Name: " + f.getName()
                                + " | Price: " + f.getPriceInCoins() + " coins | VIP: " + f.isVIP());
                    }
                }
            }

            @Override
            public void onError(@NonNull String message) {
                Log.e(TAG, "Lỗi đọc danh sách Frames: " + message);
            }
        });

        firestoreHelper.getAllStickers(new FirestoreHelper.FirestoreCallback<List<Sticker>>() {
            @Override
            public void onSuccess(List<Sticker> stickers) {
                Log.i(TAG, "--- DANH SÁCH STICKERS (" + (stickers != null ? stickers.size() : 0) + ") ---");
                if (stickers != null) {
                    for (Sticker s : stickers) {
                        Log.i(TAG, "  - ID: " + s.getId() + " | Name: " + s.getName()
                                + " | Price: " + s.getPriceInCoins() + " coins | VIP: " + s.isVIP());
                    }
                }
            }

            @Override
            public void onError(@NonNull String message) {
                Log.e(TAG, "Lỗi đọc danh sách Stickers: " + message);
            }
        });
    }

    // ==================== TEST THAM SỐ VẬT PHẨM (MEMBER) ====================

    /**
     * Kiểm thử Callable Function purchaseFrame.
     */
    public void testPurchaseFrame(String frameId) {
        Log.i(TAG, "=== [TEST CALLABLE] purchaseFrame ===");
        Log.i(TAG, "  - Target Frame ID: " + frameId);

        firestoreHelper.purchaseFrame(null, frameId, new FirestoreHelper.FirestoreCallback<Integer>() {
            @Override
            public void onSuccess(Integer newBalance) {
                Log.i(TAG, "[SUCCESS] purchaseFrame - Mua Frame thành công!");
                Log.i(TAG, "  - New Coins Balance: " + newBalance);
            }

            @Override
            public void onError(@NonNull String message) {
                if (message != null && message.contains("Không tìm thấy")) {
                    Log.i(TAG, "[PASS - EXPECTED REJECTION] purchaseFrame: Từ chối giao dịch chính xác do vật phẩm không tồn tại.");
                } else {
                    Log.e(TAG, "[FAILED] purchaseFrame: " + message);
                }
            }
        });
    }

    /**
     * Kiểm thử Callable Function purchaseSticker.
     */
    public void testPurchaseSticker(String stickerId) {
        Log.i(TAG, "=== [TEST CALLABLE] purchaseSticker ===");
        Log.i(TAG, "  - Target Sticker ID: " + stickerId);

        firestoreHelper.purchaseSticker(null, stickerId, new FirestoreHelper.FirestoreCallback<Integer>() {
            @Override
            public void onSuccess(Integer newBalance) {
                Log.i(TAG, "[SUCCESS] purchaseSticker - Mua Sticker thành công!");
                Log.i(TAG, "  - New Coins Balance: " + newBalance);
            }

            @Override
            public void onError(@NonNull String message) {
                if (message != null && message.contains("Không tìm thấy")) {
                    Log.i(TAG, "[PASS - EXPECTED REJECTION] purchaseSticker: Từ chối giao dịch chính xác do vật phẩm không tồn tại.");
                } else {
                    Log.e(TAG, "[FAILED] purchaseSticker: " + message);
                }
            }
        });
    }

    /**
     * Kiểm thử Callable Function claimDailyReward.
     */
    public void testClaimDailyReward() {
        Log.i(TAG, "=== [TEST CALLABLE] claimDailyReward ===");

        firestoreHelper.claimDailyReward(null, new FirestoreHelper.FirestoreCallback<FirestoreHelper.DailyRewardResult>() {
            @Override
            public void onSuccess(FirestoreHelper.DailyRewardResult result) {
                Log.i(TAG, "[SUCCESS] claimDailyReward - Điểm danh thành công!");
                Log.i(TAG, "  - Claim Date: " + result.claimDate);
                Log.i(TAG, "  - Reward Coins: " + result.rewardCoins);
                Log.i(TAG, "  - New Balance: " + result.newBalance);
                Log.i(TAG, "  - Day Index: " + result.dayIndex);
                Log.i(TAG, "  - Streak: " + result.streak);
            }

            @Override
            public void onError(@NonNull String message) {
                Log.e(TAG, "[RESULT] claimDailyReward: " + message);
            }
        });
    }

    // ==================== TEST THAO TÁC QUẢN TRỊ (ADMIN) ====================

    /**
     * Kiểm thử Callable Function adminAddCoins.
     */
    public void testAdminAddCoins(String targetUid, int amount) {
        Log.i(TAG, "=== [TEST CALLABLE] adminAddCoins ===");
        Log.i(TAG, "  - Target UID: " + targetUid);
        Log.i(TAG, "  - Amount: " + amount);

        firestoreHelper.addCoins(targetUid, amount, new FirestoreHelper.FirestoreCallback<Integer>() {
            @Override
            public void onSuccess(Integer newBalance) {
                Log.i(TAG, "[SUCCESS] adminAddCoins - Tặng Xu thành công!");
                Log.i(TAG, "  - Response New Balance: " + newBalance);
            }

            @Override
            public void onError(@NonNull String message) {
                Log.e(TAG, "[FAILED] adminAddCoins: " + message);
            }
        });
    }

    /**
     * Kiểm thử Callable Function adminSetUserVip.
     */
    public void testAdminSetUserVip(String targetUid, boolean vip) {
        Log.i(TAG, "=== [TEST CALLABLE] adminSetUserVip ===");
        Log.i(TAG, "  - Target UID: " + targetUid);
        Log.i(TAG, "  - Set VIP Status: " + vip);

        firestoreHelper.setUserVip(targetUid, vip, new FirestoreHelper.FirestoreCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                Log.i(TAG, "[SUCCESS] adminSetUserVip - Cập nhật VIP thành công!");
                Log.i(TAG, "  - Target UID VIP updated to: " + vip);
            }

            @Override
            public void onError(@NonNull String message) {
                Log.e(TAG, "[FAILED] adminSetUserVip: " + message);
            }
        });
    }

    /**
     * Kiểm thử Callable Function adminSetUserLocked.
     */
    public void testAdminSetUserLocked(String targetUid, boolean locked) {
        Log.i(TAG, "=== [TEST CALLABLE] adminSetUserLocked ===");
        Log.i(TAG, "  - Target UID: " + targetUid);
        Log.i(TAG, "  - Set Locked Status: " + locked);

        firestoreHelper.setUserLocked(targetUid, locked, new FirestoreHelper.FirestoreCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                Log.i(TAG, "[SUCCESS] adminSetUserLocked - Cập nhật trạng thái Khóa thành công!");
                Log.i(TAG, "  - Target UID Locked updated to: " + locked);
            }

            @Override
            public void onError(@NonNull String message) {
                Log.e(TAG, "[FAILED] adminSetUserLocked: " + message);
            }
        });
    }
}

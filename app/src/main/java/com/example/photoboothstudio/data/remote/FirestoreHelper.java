package com.example.photoboothstudio.data.remote;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.photoboothstudio.models.Frame;
import com.example.photoboothstudio.models.Photo;
import com.example.photoboothstudio.models.RewardClaim;
import com.example.photoboothstudio.models.Sticker;
import com.example.photoboothstudio.models.User;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.functions.FirebaseFunctionsException;

import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * FirestoreHelper bọc FirebaseFirestore & FirebaseFunctions:
 * Đọc/ghi User, Frame, Sticker, Photo, RewardClaim và gọi các Callable Functions backend.
 */
public class FirestoreHelper {

    /** Callback chung cho các thao tác bất đồng bộ. */
    public interface FirestoreCallback<T> {
        void onSuccess(T result);

        void onError(@NonNull String message);
    }

    public static class DailyRewardResult {
        public final int newBalance;
        public final int rewardCoins;
        public final String claimDate;
        public final int dayIndex;
        public final int streak;

        public DailyRewardResult(
                int newBalance,
                int rewardCoins,
                String claimDate,
                int dayIndex,
                int streak
        ) {
            this.newBalance = newBalance;
            this.rewardCoins = rewardCoins;
            this.claimDate = claimDate;
            this.dayIndex = dayIndex;
            this.streak = streak;
        }
    }

    // ==================== TÊN COLLECTION / FIELD ====================

    public static final String COL_USERS = "users";
    public static final String COL_FRAMES = "frames";
    public static final String COL_STICKERS = "stickers";
    public static final String COL_PHOTOS = "photos";
    public static final String COL_REWARD_CLAIMS = "reward_claims";
    public static final String COL_OTP_CODES = "otp_codes";

    public static final String FIELD_ROLE = "role";
    public static final String FIELD_COINS = "coins";
    public static final String FIELD_VIP = "vip";
    public static final String FIELD_LOCKED = "locked";
    public static final String FIELD_UNLOCKED_FRAMES = "unlockedFrameIds";
    public static final String FIELD_UNLOCKED_STICKERS = "unlockedStickerIds";
    public static final String FIELD_PRICE = "priceInCoins";
    public static final String FIELD_OWNER_ID = "ownerId";
    public static final String FIELD_PRIVATE = "private";
    public static final String FIELD_USER_ID = "userId";

    private static final String ROLE_MEMBER = "MEMBER";

    private static volatile FirestoreHelper instance;

    private final FirebaseFirestore db;
    private final FirebaseFunctions functions;

    private FirestoreHelper() {
        this.db = FirebaseFirestore.getInstance();
        this.functions = FirebaseFunctions.getInstance("us-central1");
    }

    public static FirestoreHelper getInstance() {
        if (instance == null) {
            synchronized (FirestoreHelper.class) {
                if (instance == null) {
                    instance = new FirestoreHelper();
                }
            }
        }
        return instance;
    }

    // ==================== USER ====================

    /** Ghi toàn bộ User (dùng khi đăng ký). Document id = User.id = UID Firebase Auth. */
    public void saveUser(@NonNull User user, @NonNull FirestoreCallback<Void> callback) {
        if (isEmpty(user.getId())) {
            callback.onError("Thiếu ID người dùng.");
            return;
        }
        db.collection(COL_USERS).document(user.getId()).set(user)
                .addOnSuccessListener(unused -> callback.onSuccess(null))
                .addOnFailureListener(e -> callback.onError(toMessage(e)));
    }

    /** Đọc User theo UID. Trả về null (onSuccess(null)) nếu document không tồn tại. */
    public void getUser(String uid, @NonNull FirestoreCallback<User> callback) {
        if (isEmpty(uid)) {
            callback.onError("Thiếu ID người dùng.");
            return;
        }
        db.collection(COL_USERS).document(uid).get()
                .addOnSuccessListener(snapshot ->
                        callback.onSuccess(snapshot.exists() ? snapshot.toObject(User.class) : null))
                .addOnFailureListener(e -> callback.onError(toMessage(e)));
    }

    /** Lắng nghe Realtime các thay đổi của User (như số Xu, VIP, danh sách vật phẩm). */
    public ListenerRegistration listenUser(String uid, @NonNull FirestoreCallback<User> callback) {
        if (isEmpty(uid)) {
            callback.onError("Thiếu ID người dùng.");
            return null;
        }
        return db.collection(COL_USERS).document(uid)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        callback.onError(toMessage(error));
                        return;
                    }
                    if (snapshot != null && snapshot.exists()) {
                        callback.onSuccess(snapshot.toObject(User.class));
                    } else {
                        callback.onSuccess(null);
                    }
                });
    }

    /** Danh sách toàn bộ Member (cho màn Admin quản lý người dùng). */
    public void getAllMembers(@NonNull FirestoreCallback<List<User>> callback) {
        fetchList(db.collection(COL_USERS).whereEqualTo(FIELD_ROLE, ROLE_MEMBER),
                User.class, callback);
    }

    // ==================== ADMIN OPERATIONS ====================

    // Tặng Xu (Admin Callable)
    public void addCoins(
            String uid,
            int amount,
            @NonNull FirestoreCallback<Integer> callback
    ) {
        if (isEmpty(uid) || amount <= 0) {
            callback.onError("Thông tin tặng Xu không hợp lệ.");
            return;
        }

        if (!requireCurrentUser(null, callback)) {
            return;
        }

        Map<String, Object> data = new HashMap<>();
        data.put("targetUid", uid);
        data.put("amount", amount);

        functions.getHttpsCallable("adminAddCoins")
                .call(data)
                .addOnSuccessListener(result -> {
                    Object raw = result.getData();

                    if (!(raw instanceof Map)) {
                        callback.onError("Dữ liệu trả về không hợp lệ.");
                        return;
                    }

                    Object balance = ((Map<?, ?>) raw).get("newBalance");

                    if (!(balance instanceof Number)) {
                        callback.onError("Không đọc được số dư mới.");
                        return;
                    }

                    callback.onSuccess(((Number) balance).intValue());
                })
                .addOnFailureListener(e ->
                        callback.onError(toCallableMessage(e))
                );
    }

    // Cấp / thu hồi VIP (Admin Callable)
    public void setUserVip(
            String uid,
            boolean vip,
            @NonNull FirestoreCallback<Void> callback
    ) {
        if (isEmpty(uid)) {
            callback.onError("Thiếu ID người dùng.");
            return;
        }

        if (!requireCurrentUser(null, callback)) {
            return;
        }

        Map<String, Object> data = new HashMap<>();
        data.put("targetUid", uid);
        data.put("vip", vip);

        functions.getHttpsCallable("adminSetUserVip")
                .call(data)
                .addOnSuccessListener(result ->
                        callback.onSuccess(null)
                )
                .addOnFailureListener(e ->
                        callback.onError(toCallableMessage(e))
                );
    }

    // Khóa / mở khóa tài khoản (Admin Callable)
    public void setUserLocked(
            String uid,
            boolean locked,
            @NonNull FirestoreCallback<Void> callback
    ) {
        if (isEmpty(uid)) {
            callback.onError("Thiếu ID người dùng.");
            return;
        }

        if (!requireCurrentUser(null, callback)) {
            return;
        }

        Map<String, Object> data = new HashMap<>();
        data.put("targetUid", uid);
        data.put("locked", locked);

        functions.getHttpsCallable("adminSetUserLocked")
                .call(data)
                .addOnSuccessListener(result ->
                        callback.onSuccess(null)
                )
                .addOnFailureListener(e ->
                        callback.onError(toCallableMessage(e))
                );
    }

    // ==================== MUA FRAME / STICKER ====================

    public void purchaseFrame(
            String uid,
            String frameId,
            @NonNull FirestoreCallback<Integer> callback
    ) {
        purchaseItemCallable(uid, frameId, "purchaseFrame", callback);
    }

    public void purchaseSticker(
            String uid,
            String stickerId,
            @NonNull FirestoreCallback<Integer> callback
    ) {
        purchaseItemCallable(uid, stickerId, "purchaseSticker", callback);
    }

    private void purchaseItemCallable(
            String uid,
            String itemId,
            String functionName,
            FirestoreCallback<Integer> callback
    ) {
        if (isEmpty(itemId)) {
            callback.onError("Thiếu ID vật phẩm.");
            return;
        }

        if (!requireCurrentUser(uid, callback)) {
            return;
        }

        Map<String, Object> data = new HashMap<>();
        data.put("itemId", itemId);

        functions.getHttpsCallable(functionName)
                .call(data)
                .addOnSuccessListener(result -> {
                    Object raw = result.getData();

                    if (!(raw instanceof Map)) {
                        callback.onError("Dữ liệu trả về không hợp lệ.");
                        return;
                    }

                    Object balance = ((Map<?, ?>) raw).get("newBalance");

                    if (!(balance instanceof Number)) {
                        callback.onError("Không đọc được số dư Xu.");
                        return;
                    }

                    callback.onSuccess(((Number) balance).intValue());
                })
                .addOnFailureListener(e ->
                        callback.onError(toCallableMessage(e))
                );
    }

    // ==================== ĐIỂM DANH ====================

    /** Ngày hiện tại theo giờ Việt Nam (Asia/Ho_Chi_Minh), định dạng "yyyy-MM-dd". */
    public static String getTodayDate() {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        sdf.setTimeZone(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        return sdf.format(new Date());
    }

    /** Id của lượt điểm danh, ví dụ "claim_uid123_20261021". */
    public static String buildClaimId(String uid, String claimDate) {
        return "claim_" + uid + "_" + claimDate.replace("-", "");
    }

    // API mới điểm danh via Callable Function
    public void claimDailyReward(
            String uid,
            FirestoreCallback<DailyRewardResult> callback
    ) {
        if (!requireCurrentUser(uid, callback)) {
            return;
        }

        functions.getHttpsCallable("claimDailyReward")
                .call(new HashMap<>())
                .addOnSuccessListener(result -> {
                    Object raw = result.getData();

                    if (!(raw instanceof Map)) {
                        callback.onError("Dữ liệu điểm danh không hợp lệ.");
                        return;
                    }

                    Map<?, ?> data = (Map<?, ?>) raw;

                    try {
                        DailyRewardResult reward = new DailyRewardResult(
                                ((Number) data.get("newBalance")).intValue(),
                                ((Number) data.get("rewardCoins")).intValue(),
                                (String) data.get("claimDate"),
                                ((Number) data.get("dayIndex")).intValue(),
                                ((Number) data.get("streak")).intValue()
                        );

                        callback.onSuccess(reward);

                    } catch (Exception e) {
                        callback.onError("Không thể đọc kết quả điểm danh.");
                    }
                })
                .addOnFailureListener(e ->
                        callback.onError(toCallableMessage(e))
                );
    }

    // Giữ API cũ tương thích ngược
    public void claimDailyReward(
            String uid,
            int rewardCoins,
            FirestoreCallback<Integer> callback
    ) {
        claimDailyReward(uid, new FirestoreCallback<DailyRewardResult>() {
            @Override
            public void onSuccess(DailyRewardResult result) {
                callback.onSuccess(result.newBalance);
            }

            @Override
            public void onError(String message) {
                callback.onError(message);
            }
        });
    }

    /** Hôm nay user đã điểm danh chưa. */
    public void hasClaimedToday(String uid, @NonNull FirestoreCallback<Boolean> callback) {
        if (isEmpty(uid)) {
            callback.onError("Thiếu ID người dùng.");
            return;
        }
        String claimId = buildClaimId(uid, getTodayDate());
        db.collection(COL_REWARD_CLAIMS).document(claimId).get()
                .addOnSuccessListener(snapshot -> callback.onSuccess(snapshot.exists()))
                .addOnFailureListener(e -> callback.onError(toMessage(e)));
    }

    /** Lịch sử điểm danh của user, mới nhất trước. */
    public void getClaimsOfUser(String uid, @NonNull FirestoreCallback<List<RewardClaim>> callback) {
        if (isEmpty(uid)) {
            callback.onError("Thiếu ID người dùng.");
            return;
        }
        db.collection(COL_REWARD_CLAIMS).whereEqualTo(FIELD_USER_ID, uid).get()
                .addOnSuccessListener(snapshot -> {
                    List<RewardClaim> claims = snapshot.toObjects(RewardClaim.class);
                    Collections.sort(claims,
                            (a, b) -> Long.compare(b.getClaimedAt(), a.getClaimedAt()));
                    callback.onSuccess(claims);
                })
                .addOnFailureListener(e -> callback.onError(toMessage(e)));
    }

    // ==================== FRAME / STICKER ====================

    /** Ghi Frame (Admin upload). Document id = Frame.id. */
    public void saveFrame(@NonNull Frame frame, @NonNull FirestoreCallback<Void> callback) {
        if (isEmpty(frame.getId())) {
            callback.onError("Thiếu ID Frame.");
            return;
        }
        db.collection(COL_FRAMES).document(frame.getId()).set(frame)
                .addOnSuccessListener(unused -> callback.onSuccess(null))
                .addOnFailureListener(e -> callback.onError(toMessage(e)));
    }

    public void getAllFrames(@NonNull FirestoreCallback<List<Frame>> callback) {
        fetchList(db.collection(COL_FRAMES), Frame.class, callback);
    }

    /** Ghi Sticker (Admin upload). Document id = Sticker.id. */
    public void saveSticker(@NonNull Sticker sticker, @NonNull FirestoreCallback<Void> callback) {
        if (isEmpty(sticker.getId())) {
            callback.onError("Thiếu ID Sticker.");
            return;
        }
        db.collection(COL_STICKERS).document(sticker.getId()).set(sticker)
                .addOnSuccessListener(unused -> callback.onSuccess(null))
                .addOnFailureListener(e -> callback.onError(toMessage(e)));
    }

    public void getAllStickers(@NonNull FirestoreCallback<List<Sticker>> callback) {
        fetchList(db.collection(COL_STICKERS), Sticker.class, callback);
    }

    // ==================== PHOTO ====================

    /** Ghi Photo (metadata; file ảnh nằm trên Firebase Storage). Document id = Photo.id. */
    public void savePhoto(@NonNull Photo photo, @NonNull FirestoreCallback<Void> callback) {
        if (isEmpty(photo.getId())) {
            callback.onError("Thiếu ID ảnh.");
            return;
        }
        db.collection(COL_PHOTOS).document(photo.getId()).set(photo)
                .addOnSuccessListener(unused -> callback.onSuccess(null))
                .addOnFailureListener(e -> callback.onError(toMessage(e)));
    }

    /** Ảnh của một chủ sở hữu, mới nhất trước (cho Gallery). */
    public void getPhotosByOwner(String ownerId, @NonNull FirestoreCallback<List<Photo>> callback) {
        if (isEmpty(ownerId)) {
            callback.onError("Thiếu ID người dùng.");
            return;
        }
        db.collection(COL_PHOTOS).whereEqualTo(FIELD_OWNER_ID, ownerId).get()
                .addOnSuccessListener(snapshot -> {
                    List<Photo> photos = snapshot.toObjects(Photo.class);
                    Collections.sort(photos,
                            (a, b) -> Long.compare(b.getCreatedAt(), a.getCreatedAt()));
                    callback.onSuccess(photos);
                })
                .addOnFailureListener(e -> callback.onError(toMessage(e)));
    }

    /** Đổi trạng thái riêng tư của ảnh. */
    public void setPhotoPrivate(String photoId, boolean isPrivate, @NonNull FirestoreCallback<Void> callback) {
        if (isEmpty(photoId)) {
            callback.onError("Thiếu ID ảnh.");
            return;
        }
        db.collection(COL_PHOTOS).document(photoId).update(FIELD_PRIVATE, isPrivate)
                .addOnSuccessListener(unused -> callback.onSuccess(null))
                .addOnFailureListener(e -> callback.onError(toMessage(e)));
    }

    /** Xóa metadata của ảnh. Việc xóa file trên Storage do FirebaseStorageHelper làm. */
    public void deletePhoto(String photoId, @NonNull FirestoreCallback<Void> callback) {
        if (isEmpty(photoId)) {
            callback.onError("Thiếu ID ảnh.");
            return;
        }
        db.collection(COL_PHOTOS).document(photoId).delete()
                .addOnSuccessListener(unused -> callback.onSuccess(null))
                .addOnFailureListener(e -> callback.onError(toMessage(e)));
    }

    // ==================== OTP CODES ====================

    /**
     * Lưu mã OTP 6 số lên Firestore kèm thời gian hết hạn (5 phút).
     */
    public void saveOtpCode(String email, String code, @NonNull FirestoreCallback<Void> callback) {
        if (isEmpty(email) || isEmpty(code)) {
            callback.onError("Thiếu Email hoặc mã OTP.");
            return;
        }
        long now = System.currentTimeMillis();
        long expiresAt = now + (5 * 60 * 1000); // Hết hạn sau 5 phút

        Map<String, Object> data = new HashMap<>();
        data.put("email", email.trim().toLowerCase());
        data.put("code", code.trim());
        data.put("createdAt", now);
        data.put("expiresAt", expiresAt);

        db.collection(COL_OTP_CODES).document(email.trim().toLowerCase()).set(data)
                .addOnSuccessListener(unused -> callback.onSuccess(null))
                .addOnFailureListener(e -> callback.onError(toMessage(e)));
    }

    /**
     * Xác thực mã OTP 6 số người dùng nhập so với mã trên Firestore.
     */
    public void verifyOtpCode(String email, String inputCode, @NonNull FirestoreCallback<Boolean> callback) {
        if (isEmpty(email) || isEmpty(inputCode)) {
            callback.onError("Vui lòng nhập đầy đủ Email và mã OTP.");
            return;
        }
        String docId = email.trim().toLowerCase();
        db.collection(COL_OTP_CODES).document(docId).get()
                .addOnSuccessListener(snapshot -> {
                    if (!snapshot.exists()) {
                        callback.onError("Chưa có mã OTP được tạo cho Email này. Vui lòng bấm 'Gửi mã qua Email'!");
                        return;
                    }

                    Long expiresAt = snapshot.getLong("expiresAt");
                    String savedCode = snapshot.getString("code");

                    if (expiresAt == null || System.currentTimeMillis() > expiresAt) {
                        callback.onError("Mã OTP đã hết hạn (quá 5 phút). Vui lòng bấm gửi lại mã mới!");
                        return;
                    }

                    if (savedCode != null && savedCode.equals(inputCode.trim())) {
                        db.collection(COL_OTP_CODES).document(docId).delete();
                        callback.onSuccess(true);
                    } else {
                        callback.onError("Mã OTP không chính xác. Vui lòng kiểm tra lại!");
                    }
                })
                .addOnFailureListener(e -> callback.onError(toMessage(e)));
    }

    // ==================== HỖ TRỢ ====================

    private boolean requireCurrentUser(
            @Nullable String expectedUid,
            FirestoreCallback<?> callback
    ) {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();

        if (currentUser == null) {
            callback.onError("Vui lòng đăng nhập.");
            return false;
        }

        if (!isEmpty(expectedUid) && !expectedUid.equals(currentUser.getUid())) {
            callback.onError("Tài khoản đăng nhập không hợp lệ.");
            return false;
        }

        return true;
    }

    private <T> void fetchList(Query query, Class<T> clazz, FirestoreCallback<List<T>> callback) {
        query.get()
                .addOnSuccessListener(snapshot -> callback.onSuccess(snapshot.toObjects(clazz)))
                .addOnFailureListener(e -> callback.onError(toMessage(e)));
    }

    private static boolean isEmpty(@Nullable String s) {
        return s == null || s.trim().isEmpty();
    }

    /** Dịch exception của Firestore sang thông báo tiếng Việt. */
    @NonNull
    private String toMessage(@NonNull Exception e) {
        if (e instanceof FirebaseFirestoreException) {
            switch (((FirebaseFirestoreException) e).getCode()) {
                case PERMISSION_DENIED:
                    return "Bạn không có quyền thực hiện thao tác này.";
                case UNAVAILABLE:
                    return "Không có kết nối mạng. Vui lòng kiểm tra lại.";
                case NOT_FOUND:
                    return "Không tìm thấy dữ liệu.";
                case DEADLINE_EXCEEDED:
                    return "Kết nối quá chậm. Vui lòng thử lại.";
                default:
                    break;
            }
        }
        return "Đã xảy ra lỗi. Vui lòng thử lại.";
    }

    private String toCallableMessage(Exception e) {
        if (e instanceof FirebaseFunctionsException) {
            FirebaseFunctionsException fe = (FirebaseFunctionsException) e;
            android.util.Log.e("FirestoreHelper", "[RAW CALLABLE ERROR] code="
                    + fe.getCode() + ", message=" + fe.getMessage());

            if (fe.getMessage() != null && !fe.getMessage().trim().isEmpty()) {
                return fe.getMessage();
            }

            FirebaseFunctionsException.Code code = fe.getCode();

            switch (code) {
                case UNAUTHENTICATED:
                    return "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.";

                case PERMISSION_DENIED:
                    return "Bạn không có quyền thực hiện thao tác này.";

                case NOT_FOUND:
                    return "Không tìm thấy dữ liệu yêu cầu.";

                case ALREADY_EXISTS:
                    return "Bạn đã thực hiện thao tác này rồi.";

                case INVALID_ARGUMENT:
                    return "Thông tin gửi lên không hợp lệ.";

                case FAILED_PRECONDITION:
                    return "Không thể thực hiện thao tác trong trạng thái hiện tại.";

                case UNAVAILABLE:
                    return "Máy chủ hiện không khả dụng. Vui lòng thử lại.";

                case DEADLINE_EXCEEDED:
                    return "Máy chủ phản hồi quá chậm. Vui lòng thử lại.";

                default:
                    return "Đã xảy ra lỗi máy chủ. Vui lòng thử lại.";
            }
        }

        android.util.Log.e("FirestoreHelper", "[RAW CALLABLE EXCEPTION] " + e.getMessage(), e);
        return "Không thể kết nối máy chủ. Vui lòng kiểm tra Internet.";
    }
}

package com.example.photoboothstudio.data.remote;

import android.net.Uri;

import androidx.annotation.NonNull;

import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageException;
import com.google.firebase.storage.StorageMetadata;
import com.google.firebase.storage.StorageReference;

/**
 * FirebaseStorageHelper bọc FirebaseStorage: upload và xóa file ảnh.
 *
 * Quy ước:
 * - Lớp này CHỈ làm việc với Firebase Storage. Không đọc/ghi Firestore hay Room;
 *   việc phối hợp ba nơi thuộc về PhotoRepository.
 * - Callback chạy trên main thread (Firebase gọi listener trên main thread).
 * - Thông báo lỗi đã dịch sang tiếng Việt để hiển thị thẳng cho người dùng.
 * - Xóa một file không còn tồn tại được coi là THÀNH CÔNG (kết quả mong muốn đã đạt),
 *   giúp việc thử lại sau lỗi giữa chừng không bị kẹt.
 * - Dùng Singleton giống FirestoreHelper: FirebaseStorageHelper.getInstance().
 *
 * Cấu trúc đường dẫn đề xuất:
 *   photos/{uid}/{photoId}.jpg      (khớp Storage Rules: match /photos/{ownerId}/{fileName})
 *   guest-temp/{photoId}.jpg        (chưa có rule; ghi bằng Cloud Function/Admin SDK)
 *   frames/{fileName}, stickers/{fileName}  (do Admin upload)
 */
public class FirebaseStorageHelper {

    /** Callback upload: trả về URL tải và đường dẫn trong Storage. */
    public interface UploadCallback {
        void onSuccess(@NonNull String downloadUrl, @NonNull String storagePath);

        void onError(@NonNull String message);
    }

    /** Callback xóa file. */
    public interface DeleteCallback {
        void onSuccess();

        void onError(@NonNull String message);
    }

    private static final String CONTENT_TYPE_JPEG = "image/jpeg";

    private static volatile FirebaseStorageHelper instance;

    private final FirebaseStorage storage;

    private FirebaseStorageHelper() {
        this.storage = FirebaseStorage.getInstance();
    }

    public static FirebaseStorageHelper getInstance() {
        if (instance == null) {
            synchronized (FirebaseStorageHelper.class) {
                if (instance == null) {
                    instance = new FirebaseStorageHelper();
                }
            }
        }
        return instance;
    }

    // ==================== ĐƯỜNG DẪN ====================

    /** photos/{uid}/{photoId}.jpg */
    @NonNull
    public static String memberPhotoPath(@NonNull String uid, @NonNull String photoId) {
        return "photos/" + uid + "/" + photoId + ".jpg";
    }

    /** guest-temp/{photoId}.jpg */
    @NonNull
    public static String guestTempPath(@NonNull String photoId) {
        return "guest-temp/" + photoId + ".jpg";
    }

    // ==================== UPLOAD ====================

    /** Upload file ảnh JPEG từ Uri cục bộ (ví dụ Uri.fromFile). Chỉ lấy URL khi upload xong. */
    public void uploadFile(Uri localUri, String storagePath, @NonNull UploadCallback callback) {
        if (localUri == null || isEmpty(storagePath)) {
            callback.onError("Thiếu thông tin file cần tải lên.");
            return;
        }
        StorageReference ref = storage.getReference().child(storagePath);
        StorageMetadata metadata = new StorageMetadata.Builder()
                .setContentType(CONTENT_TYPE_JPEG)
                .build();

        ref.putFile(localUri, metadata)
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) {
                        Exception e = task.getException();
                        throw e != null ? e : new IllegalStateException("Upload thất bại");
                    }
                    return ref.getDownloadUrl();
                })
                .addOnSuccessListener(uri -> callback.onSuccess(uri.toString(), storagePath))
                .addOnFailureListener(e -> callback.onError(toMessage(e)));
    }

    /** Upload dữ liệu JPEG dạng byte[] (dùng khi ảnh vừa render trong bộ nhớ). */
    public void uploadBytes(byte[] data, String storagePath, @NonNull UploadCallback callback) {
        if (data == null || data.length == 0 || isEmpty(storagePath)) {
            callback.onError("Thiếu thông tin file cần tải lên.");
            return;
        }
        StorageReference ref = storage.getReference().child(storagePath);
        StorageMetadata metadata = new StorageMetadata.Builder()
                .setContentType(CONTENT_TYPE_JPEG)
                .build();

        ref.putBytes(data, metadata)
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) {
                        Exception e = task.getException();
                        throw e != null ? e : new IllegalStateException("Upload thất bại");
                    }
                    return ref.getDownloadUrl();
                })
                .addOnSuccessListener(uri -> callback.onSuccess(uri.toString(), storagePath))
                .addOnFailureListener(e -> callback.onError(toMessage(e)));
    }

    /** Upload Member photo kèm metadata bảo vệ cho Storage Rules. */
    public void uploadMemberPhoto(Uri localUri, String storagePath, @NonNull String ownerId,
                                  boolean isPrivate, @NonNull UploadCallback callback) {
        if (localUri == null || isEmpty(storagePath) || isEmpty(ownerId)) {
            callback.onError("Thiếu thông tin file cần tải lên.");
            return;
        }
        StorageReference ref = storage.getReference().child(storagePath);
        StorageMetadata metadata = new StorageMetadata.Builder()
                .setContentType(CONTENT_TYPE_JPEG)
                .setCustomMetadata("ownerId", ownerId)
                .setCustomMetadata("private", Boolean.toString(isPrivate))
                .build();

        ref.putFile(localUri, metadata)
                .addOnSuccessListener(unused -> callback.onSuccess("", storagePath))
                .addOnFailureListener(e -> callback.onError(toMessage(e)));
    }

    // ==================== XÓA ====================

    /** Xóa file theo đường dẫn. File không tồn tại vẫn tính là thành công. */
    public void deleteFile(String storagePath, @NonNull DeleteCallback callback) {
        if (isEmpty(storagePath)) {
            callback.onError("Thiếu đường dẫn file cần xóa.");
            return;
        }
        storage.getReference().child(storagePath).delete()
                .addOnSuccessListener(unused -> callback.onSuccess())
                .addOnFailureListener(e -> {
                    if (isObjectNotFound(e)) {
                        callback.onSuccess();
                    } else {
                        callback.onError(toMessage(e));
                    }
                });
    }

    /** Cập nhật private metadata trên Storage object sau khi đổi trạng thái trong Firestore. */
    public void updatePrivacy(String storagePath, boolean isPrivate,
                              @NonNull DeleteCallback callback) {
        if (isEmpty(storagePath)) {
            callback.onError("Thiếu đường dẫn file cần cập nhật.");
            return;
        }
        StorageReference ref = storage.getReference().child(storagePath);
        ref.getMetadata()
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) {
                        Exception e = task.getException();
                        throw e != null ? e : new IllegalStateException("Không đọc được metadata");
                    }
                    StorageMetadata current = task.getResult();
                    StorageMetadata.Builder builder = new StorageMetadata.Builder(current)
                            .setCustomMetadata("private", Boolean.toString(isPrivate));
                    return ref.updateMetadata(builder.build());
                })
                .addOnSuccessListener(unused -> callback.onSuccess())
                .addOnFailureListener(e -> callback.onError(toMessage(e)));
    }

    // ==================== HỖ TRỢ ====================

    private static boolean isObjectNotFound(@NonNull Exception e) {
        return e instanceof StorageException
                && ((StorageException) e).getErrorCode() == StorageException.ERROR_OBJECT_NOT_FOUND;
    }

    private static boolean isEmpty(String s) {
        return s == null || s.trim().isEmpty();
    }

    /** Dịch exception của Storage sang thông báo tiếng Việt. */
    @NonNull
    private String toMessage(@NonNull Exception e) {
        if (e instanceof StorageException) {
            switch (((StorageException) e).getErrorCode()) {
                case StorageException.ERROR_NOT_AUTHENTICATED:
                    return "Bạn cần đăng nhập để thực hiện thao tác này.";
                case StorageException.ERROR_NOT_AUTHORIZED:
                    return "Bạn không có quyền thực hiện thao tác này.";
                case StorageException.ERROR_OBJECT_NOT_FOUND:
                    return "Không tìm thấy file trên máy chủ.";
                case StorageException.ERROR_RETRY_LIMIT_EXCEEDED:
                    return "Kết nối quá chậm. Vui lòng kiểm tra mạng và thử lại.";
                case StorageException.ERROR_QUOTA_EXCEEDED:
                    return "Dung lượng lưu trữ đã đầy.";
                default:
                    break;
            }
        }
        return "Đã xảy ra lỗi. Vui lòng thử lại.";
    }

    /** Tạo StorageReference từ storagePath chuẩn. */
    @NonNull
    public StorageReference getMemberPhotoReference(@NonNull String storagePath) {
        return storage.getReference().child(storagePath);
    }

    /** Tạo reference fallback theo quy ước cho dữ liệu ảnh cũ chưa lưu storagePath. */
    @NonNull
    public StorageReference resolveMemberPhotoReference(@NonNull com.example.photoboothstudio.models.Photo photo) {
        String path = photo.getStoragePath();
        if (path != null && !path.trim().isEmpty()) {
            return getMemberPhotoReference(path);
        }
        return storage.getReference().child(memberPhotoPath(photo.getOwnerId(), photo.getId()));
    }
}
package com.example.photoboothstudio.data.repository;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;

import com.example.photoboothstudio.data.local.AppDatabase;
import com.example.photoboothstudio.data.local.dao.PhotoDao;
import com.example.photoboothstudio.data.mapper.PhotoMapper;
import com.example.photoboothstudio.data.remote.FirebaseAuthHelper;
import com.example.photoboothstudio.data.remote.FirebaseStorageHelper;
import com.example.photoboothstudio.data.remote.FirestoreHelper;
import com.example.photoboothstudio.models.Photo;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * PhotoRepository điều phối ảnh của Member giữa ba nơi:
 * - FirebaseStorageHelper: file ảnh (photos/{uid}/{photoId}.jpg).
 * - FirestoreHelper: metadata ảnh (nguồn dữ liệu chuẩn).
 * - Room (PhotoDao): cache cục bộ để Gallery mở nhanh và dùng khi mất mạng.
 *
 * Quy ước:
 * - Activity chỉ gọi lớp này, không tự gọi Storage/Firestore/DAO.
 * - UID luôn lấy từ Firebase Auth, không nhận từ bên ngoài.
 * - Mọi callback trả về trên main thread; Room chạy trên executor nền.
 * - Lớp này CHỈ dành cho Member. Ảnh Guest đi theo luồng QR tạm (guest-temp), không vào đây.
 * - Lỗi ghi cache Room chỉ được ghi log, không làm thao tác thất bại: Firestore mới là
 *   nguồn chuẩn và cache sẽ được làm mới ở lần syncPhotos() sau.
 */
public class PhotoRepository {

    /** Callback chung của Repository. */
    public interface RepoCallback<T> {
        void onSuccess(T result);

        void onError(@NonNull String message);
    }

    private static final String TAG = "PhotoRepository";

    private static final String MSG_NOT_SIGNED_IN = "Bạn cần đăng nhập để thực hiện thao tác này.";
    private static final String MSG_NOT_OWNER = "Bạn không có quyền với ảnh này.";

    private static volatile PhotoRepository instance;

    private final Context appContext;
    private final FirebaseAuthHelper authHelper;
    private final FirestoreHelper firestoreHelper;
    private final FirebaseStorageHelper storageHelper;
    private final ExecutorService executor;
    private final Handler mainHandler;

    private volatile PhotoDao photoDao;

    private PhotoRepository(Context context) {
        this.appContext = context.getApplicationContext();
        this.authHelper = FirebaseAuthHelper.getInstance();
        this.firestoreHelper = FirestoreHelper.getInstance();
        this.storageHelper = FirebaseStorageHelper.getInstance();
        this.executor = Executors.newFixedThreadPool(2);
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public static PhotoRepository getInstance(Context context) {
        if (instance == null) {
            synchronized (PhotoRepository.class) {
                if (instance == null) {
                    instance = new PhotoRepository(context);
                }
            }
        }
        return instance;
    }

    /** Khởi tạo lười Room DAO; chỉ gọi từ luồng nền. */
    private PhotoDao getPhotoDao() {
        if (photoDao == null) {
            synchronized (this) {
                if (photoDao == null) {
                    photoDao = AppDatabase.getInstance(appContext).photoDao();
                }
            }
        }
        return photoDao;
    }

    // ==================== LƯU ẢNH ====================

    /**
     * Lưu ảnh Member: upload Storage, ghi metadata Firestore, rồi ghi cache Room.
     * Nếu ghi Firestore thất bại thì xóa file vừa upload để không để lại file rác.
     *
     * @param localImagePath đường dẫn file JPEG cuối cùng (ví dụ EXTRA_IMAGE_PATH của ResultActivity)
     * @param isPrivate      true nếu chỉ chủ sở hữu được xem
     */
    public void saveMemberPhoto(String localImagePath, boolean isPrivate,
                                @NonNull RepoCallback<Photo> callback) {
        String uid = authHelper.getCurrentUid();
        if (uid == null) {
            callback.onError(MSG_NOT_SIGNED_IN);
            return;
        }
        if (localImagePath == null || !new File(localImagePath).exists()) {
            callback.onError("Không tìm thấy file ảnh để lưu.");
            return;
        }

        final String photoId = UUID.randomUUID().toString();
        final String storagePath = FirebaseStorageHelper.memberPhotoPath(uid, photoId);
        final Uri localUri = Uri.fromFile(new File(localImagePath));

        storageHelper.uploadMemberPhoto(localUri, storagePath, uid, isPrivate, new FirebaseStorageHelper.UploadCallback() {
            @Override
            public void onSuccess(@NonNull String downloadUrl, @NonNull String uploadedPath) {
                final Photo photo = new Photo(photoId, null, System.currentTimeMillis(),
                        uid, isPrivate, uploadedPath);
                firestoreHelper.savePhoto(photo, new FirestoreHelper.FirestoreCallback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                        cacheLocally(photo);
                        callback.onSuccess(photo);
                    }

                    @Override
                    public void onError(@NonNull String message) {
                        rollbackUpload(uploadedPath);
                        callback.onError(message);
                    }
                });
            }

            @Override
            public void onError(@NonNull String message) {
                callback.onError(message);
            }
        });
    }

    /** Xóa file vừa upload khi bước ghi metadata thất bại. */
    private void rollbackUpload(@NonNull String storagePath) {
        storageHelper.deleteFile(storagePath, new FirebaseStorageHelper.DeleteCallback() {
            @Override
            public void onSuccess() {
                // Đã dọn file rác.
            }

            @Override
            public void onError(@NonNull String message) {
                Log.w(TAG, "Không xóa được file rác sau lỗi ghi metadata: " + storagePath
                        + " (" + message + ")");
            }
        });
    }

    // ==================== ĐỌC DANH SÁCH ====================

    /** Đọc ảnh của Member hiện tại từ Room (không cần mạng), mới nhất trước. */
    public void getCachedPhotos(@NonNull RepoCallback<List<Photo>> callback) {
        String uid = authHelper.getCurrentUid();
        if (uid == null) {
            callback.onSuccess(new ArrayList<>());
            return;
        }
        executor.execute(() -> {
            List<Photo> photos = new ArrayList<>();
            try {
                photos = PhotoMapper.toModelList(getPhotoDao().getPhotosByOwner(uid));
            } catch (Exception e) {
                Log.w(TAG, "Không đọc được ảnh từ Room", e);
            }
            List<Photo> result = photos;
            mainHandler.post(() -> callback.onSuccess(result));
        });
    }

    /**
     * Đồng bộ ảnh từ Firestore: lấy danh sách mới nhất rồi thay thế cache Room của user này.
     * Việc thay thế (xóa rồi ghi lại) giúp ảnh đã bị xóa ở nơi khác biến mất khỏi cache.
     */
    public void syncPhotos(@NonNull RepoCallback<List<Photo>> callback) {
        String uid = authHelper.getCurrentUid();
        if (uid == null) {
            callback.onError(MSG_NOT_SIGNED_IN);
            return;
        }
        firestoreHelper.getPhotosByOwner(uid, new FirestoreHelper.FirestoreCallback<List<Photo>>() {
            @Override
            public void onSuccess(List<Photo> photos) {
                replaceCache(uid, photos);
                callback.onSuccess(photos);
            }

            @Override
            public void onError(@NonNull String message) {
                callback.onError(message);
            }
        });
    }

    // ==================== XÓA ẢNH ====================

    /**
     * Xóa ảnh: file Storage, rồi document Firestore, rồi cache Room.
     * Nếu một bước thất bại thì dừng và báo lỗi; ảnh vẫn còn trong Firestore nên người dùng
     * có thể thử lại (xóa file đã mất được coi là thành công nên thử lại không bị kẹt).
     */
    public void deletePhoto(@NonNull Photo photo, @NonNull RepoCallback<Void> callback) {
        String uid = authHelper.getCurrentUid();
        if (uid == null) {
            callback.onError(MSG_NOT_SIGNED_IN);
            return;
        }
        if (photo.getId() == null || !uid.equals(photo.getOwnerId())) {
            callback.onError(MSG_NOT_OWNER);
            return;
        }

        final String photoId = photo.getId();
        final String storagePath = resolveStoragePath(photo);

        storageHelper.deleteFile(storagePath, new FirebaseStorageHelper.DeleteCallback() {
            @Override
            public void onSuccess() {
                firestoreHelper.deletePhoto(photoId, new FirestoreHelper.FirestoreCallback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                        deleteFromCache(photoId, callback);
                    }

                    @Override
                    public void onError(@NonNull String message) {
                        callback.onError(message);
                    }
                });
            }

            @Override
            public void onError(@NonNull String message) {
                callback.onError(message);
            }
        });
    }

    // ==================== ĐỔI QUYỀN RIÊNG TƯ ====================

    /**
     * Đổi quyền riêng tư: Storage metadata được cập nhật trước, Firestore metadata sau.
     * - Storage thất bại: không chạm Firestore/Room.
     * - Firestore thất bại: rollback Storage về trạng thái cũ, không đổi Room.
     * Room chỉ cập nhật sau khi cả hai bước thành công.
     */
    public void setPhotoPrivate(@NonNull Photo photo, boolean isPrivate,
                                @NonNull RepoCallback<Photo> callback) {
        String uid = authHelper.getCurrentUid();
        if (uid == null) {
            callback.onError(MSG_NOT_SIGNED_IN);
            return;
        }
        if (photo.getId() == null || !uid.equals(photo.getOwnerId())) {
            callback.onError(MSG_NOT_OWNER);
            return;
        }
        if (photo.isPrivate() == isPrivate) {
            callback.onSuccess(photo);
            return;
        }

        final String storagePath = resolveStoragePath(photo);
        final boolean previousPrivate = photo.isPrivate();

        storageHelper.updatePrivacy(storagePath, isPrivate,
                new FirebaseStorageHelper.DeleteCallback() {
                    @Override
                    public void onSuccess() {
                        firestoreHelper.setPhotoPrivate(photo.getId(), isPrivate,
                                new FirestoreHelper.FirestoreCallback<Void>() {
                                    @Override
                                    public void onSuccess(Void result) {
                                        Photo updated = new Photo(photo.getId(), photo.getPhotoUrl(),
                                                photo.getCreatedAt(), photo.getOwnerId(), isPrivate,
                                                photo.getStoragePath());
                                        cacheLocally(updated);
                                        callback.onSuccess(updated);
                                    }

                                    @Override
                                    public void onError(@NonNull String message) {
                                        storageHelper.updatePrivacy(storagePath, previousPrivate,
                                                new FirebaseStorageHelper.DeleteCallback() {
                                                    @Override
                                                    public void onSuccess() {
                                                        callback.onError("Không đồng bộ được quyền ảnh vào Firestore. "
                                                                + "Storage đã được rollback. Vui lòng thử lại. " + message);
                                                    }

                                                    @Override
                                                    public void onError(@NonNull String rollbackError) {
                                                        callback.onError("Không đồng bộ được quyền ảnh. Firestore thất bại: "
                                                                + message + " Rollback Storage thất bại: " + rollbackError
                                                                + ". Vui lòng thử lại.");
                                                    }
                                                });
                                    }
                                });
                    }

                    @Override
                    public void onError(@NonNull String message) {
                        callback.onError("Không cập nhật được quyền riêng tư trên Storage. "
                                + "Firestore và Room không đổi. Vui lòng thử lại. " + message);
                    }
                });
    }

    /** Dùng storagePath đã lưu; với ảnh cũ chưa có thì dựng lại theo quy ước photos/{uid}/{id}.jpg. */
    @NonNull
    private static String resolveStoragePath(@NonNull Photo photo) {
        String path = photo.getStoragePath();
        if (path != null && !path.trim().isEmpty()) {
            return path;
        }
        return FirebaseStorageHelper.memberPhotoPath(photo.getOwnerId(), photo.getId());
    }

    // ==================== ROOM (LUỒNG NỀN) ====================

    private void cacheLocally(@NonNull Photo photo) {
        executor.execute(() -> {
            try {
                getPhotoDao().insertPhoto(PhotoMapper.toEntity(photo));
            } catch (Exception e) {
                Log.w(TAG, "Không ghi được ảnh vào Room", e);
            }
        });
    }

    private void replaceCache(@NonNull String uid, @NonNull List<Photo> photos) {
        executor.execute(() -> {
            try {
                PhotoDao dao = getPhotoDao();
                AppDatabase.getInstance(appContext).runInTransaction(() -> {
                    dao.deletePhotosByOwner(uid);
                    dao.insertPhotos(PhotoMapper.toEntityList(photos));
                });
            } catch (Exception e) {
                Log.w(TAG, "Không làm mới được cache ảnh trong Room", e);
            }
        });
    }

    private void deleteFromCache(@NonNull String photoId, @NonNull RepoCallback<Void> callback) {
        executor.execute(() -> {
            try {
                getPhotoDao().deletePhotoById(photoId);
            } catch (Exception e) {
                Log.w(TAG, "Không xóa được ảnh khỏi Room", e);
            }
            mainHandler.post(() -> callback.onSuccess(null));
        });
    }
}
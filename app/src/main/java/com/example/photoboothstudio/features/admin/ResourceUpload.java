package com.example.photoboothstudio.features.admin;

import android.app.Application;
import android.graphics.BitmapFactory;
import android.net.Uri;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;
import com.example.photoboothstudio.data.repository.ResourceRepository;
import com.example.photoboothstudio.models.Frame;
import com.example.photoboothstudio.models.Sticker;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageMetadata;
import com.google.firebase.storage.StorageReference;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ResourceUpload extends AndroidViewModel {
    final MutableLiveData<String> message = new MutableLiveData<>("");
    boolean busy;
    Uri selected;
    private final ExecutorService reader = Executors.newSingleThreadExecutor();

    public ResourceUpload(@NonNull Application app) { super(app); }

    void publish(boolean frame, String name, int price, boolean vip, String category, String layout) {
        if (busy || selected == null) return;
        busy = true;
        message.setValue("Đang đăng tài nguyên…");
        String collection = frame ? "frames" : "stickers";
        DocumentReference doc = FirebaseFirestore.getInstance().collection(collection).document();
        StorageReference file = FirebaseStorage.getInstance().getReference()
                .child(collection + "/" + doc.getId() + ".png");
        Uri image = selected;
        Tasks.call(reader, () -> readPng(image)).onSuccessTask(bytes ->
                file.putBytes(bytes, new StorageMetadata.Builder().setContentType("image/png").build()))
                .addOnFailureListener(error -> finish("Đăng thất bại: " + error.getLocalizedMessage()))
                .addOnSuccessListener(uploaded -> {
                    Task<Void> save = file.getDownloadUrl().onSuccessTask(url -> {
                        Object metadata = frame
                                ? new Frame(doc.getId(), name, url.toString(), vip, price, category, layout)
                                : new Sticker(doc.getId(), name, url.toString(), vip, price);
                        return doc.set(metadata);
                    });
                    save.addOnFailureListener(error -> file.delete()
                            .addOnSuccessListener(v -> finish("Đã thu hồi ảnh. " + error.getLocalizedMessage()))
                            .addOnFailureListener(rollback -> finish("Ghi thông tin thất bại. Cần dọn " + file.getPath())))
                            .addOnSuccessListener(v -> refresh());
                });
    }

    private byte[] readPng(Uri uri) throws IOException {
        try (InputStream input = getApplication().getContentResolver().openInputStream(uri);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (input == null) throw new IOException("Không thể mở ảnh.");
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > 10 * 1024 * 1024) throw new IOException("PNG vượt quá 10 MB.");
                output.write(buffer, 0, count);
            }
            byte[] bytes = output.toByteArray();
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
            if (!"image/png".equals(bounds.outMimeType) || bounds.outWidth < 1 || bounds.outHeight < 1)
                throw new IOException("Ảnh PNG không hợp lệ.");
            return bytes;
        }
    }

    private void refresh() {
        selected = null;
        ResourceRepository.getInstance(getApplication()).refreshResources(new ResourceRepository.ResourcesCallback() {
            public void onSuccess(List<Frame> frames, List<Sticker> stickers) { finish("Đã đăng tài nguyên."); }
            public void onError(String error) { finish("Đã đăng. Lỗi làm mới danh sách: " + error); }
            public void onPersistenceError(String error) { finish("Đã đăng. Lỗi lưu cache: " + error); }
        });
    }

    private void finish(String result) {
        busy = false;
        message.setValue(result);
    }

    @Override protected void onCleared() { reader.shutdown(); }
}

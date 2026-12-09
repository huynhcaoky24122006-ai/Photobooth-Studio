package com.example.photoboothstudio.data.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.example.photoboothstudio.data.local.AppDatabase;
import com.example.photoboothstudio.data.mapper.FrameMapper;
import com.example.photoboothstudio.data.mapper.StickerMapper;
import com.example.photoboothstudio.data.remote.FirestoreHelper;
import com.example.photoboothstudio.models.Frame;
import com.example.photoboothstudio.models.Sticker;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ResourceRepository {
    public interface ResourceCallback<T> {
        void onSuccess(T result);
        void onError(@NonNull String message);
    }

    public interface ResourcesCallback {
        void onSuccess(@NonNull List<Frame> frames, @NonNull List<Sticker> stickers);
        void onError(@NonNull String message);
    }

    private static volatile ResourceRepository instance;
    private final Context appContext;
    private final FirestoreHelper firestore;
    private final ExecutorService executor;
    private final Handler mainHandler;

    private ResourceRepository(Context context) {
        appContext = context.getApplicationContext();
        firestore = FirestoreHelper.getInstance();
        executor = Executors.newFixedThreadPool(2);
        mainHandler = new Handler(Looper.getMainLooper());
    }

    public static ResourceRepository getInstance(Context context) {
        if (instance == null) {
            synchronized (ResourceRepository.class) {
                if (instance == null) instance = new ResourceRepository(context);
            }
        }
        return instance;
    }

    public void getFrames(@NonNull ResourceCallback<List<Frame>> callback) {
        executor.execute(() -> {
            List<Frame> cached;
            try {
                cached = FrameMapper.toModelList(AppDatabase.getInstance(appContext).frameDao().getAllFrames());
            } catch (Exception e) {
                cached = new ArrayList<>();
            }
            final List<Frame> result = cached;
            mainHandler.post(() -> {
                if (!result.isEmpty()) callback.onSuccess(result);
            });
        });

        firestore.getAllFrames(new FirestoreHelper.FirestoreCallback<List<Frame>>() {
            @Override public void onSuccess(List<Frame> frames) {
                final List<Frame> remote = frames == null ? new ArrayList<>() : frames;
                executor.execute(() -> {
                    try {
                        AppDatabase db = AppDatabase.getInstance(appContext);
                        db.runInTransaction(() -> {
                            db.frameDao().clearAllFrames();
                            db.frameDao().insertFrames(FrameMapper.toEntityList(remote));
                        });
                    } catch (Exception ignored) { }
                    mainHandler.post(() -> callback.onSuccess(remote));
                });
            }
            @Override public void onError(@NonNull String message) {
                executor.execute(() -> {
                    List<Frame> cached;
                    try {
                        cached = FrameMapper.toModelList(AppDatabase.getInstance(appContext).frameDao().getAllFrames());
                    } catch (Exception e) {
                        cached = new ArrayList<>();
                    }
                    final List<Frame> fallback = cached;
                    mainHandler.post(() -> {
                        if (fallback.isEmpty()) callback.onError(message);
                        else callback.onSuccess(fallback);
                    });
                });
            }
        });
    }

    public void getStickers(@NonNull ResourceCallback<List<Sticker>> callback) {
        executor.execute(() -> {
            List<Sticker> cached;
            try {
                cached = StickerMapper.toModelList(AppDatabase.getInstance(appContext).stickerDao().getAllStickers());
            } catch (Exception e) {
                cached = new ArrayList<>();
            }
            final List<Sticker> result = cached;
            mainHandler.post(() -> {
                if (!result.isEmpty()) callback.onSuccess(result);
            });
        });

        firestore.getAllStickers(new FirestoreHelper.FirestoreCallback<List<Sticker>>() {
            @Override public void onSuccess(List<Sticker> stickers) {
                final List<Sticker> remote = stickers == null ? new ArrayList<>() : stickers;
                executor.execute(() -> {
                    try {
                        AppDatabase db = AppDatabase.getInstance(appContext);
                        db.runInTransaction(() -> {
                            db.stickerDao().clearAllStickers();
                            db.stickerDao().insertStickers(StickerMapper.toEntityList(remote));
                        });
                    } catch (Exception ignored) { }
                    mainHandler.post(() -> callback.onSuccess(remote));
                });
            }
            @Override public void onError(@NonNull String message) {
                executor.execute(() -> {
                    List<Sticker> cached;
                    try {
                        cached = StickerMapper.toModelList(AppDatabase.getInstance(appContext).stickerDao().getAllStickers());
                    } catch (Exception e) {
                        cached = new ArrayList<>();
                    }
                    final List<Sticker> fallback = cached;
                    mainHandler.post(() -> {
                        if (fallback.isEmpty()) callback.onError(message);
                        else callback.onSuccess(fallback);
                    });
                });
            }
        });
    }

    public void refreshResources(@NonNull ResourcesCallback callback) {
        getFrames(new ResourceCallback<List<Frame>>() {
            @Override public void onSuccess(List<Frame> frames) {
                getStickers(new ResourceCallback<List<Sticker>>() {
                    @Override public void onSuccess(List<Sticker> stickers) { callback.onSuccess(frames, stickers); }
                    @Override public void onError(@NonNull String message) { callback.onError(message); }
                });
            }
            @Override public void onError(@NonNull String message) { callback.onError(message); }
        });
    }
}

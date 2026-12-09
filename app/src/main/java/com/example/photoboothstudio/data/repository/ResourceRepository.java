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
import java.util.concurrent.atomic.AtomicBoolean;

public class ResourceRepository {
    public interface ResourceCallback<T> {
        void onCacheLoaded(T data);
        void onRemoteUpdated(T data);
        void onRefreshError(String message);
        void onError(String message);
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
        final AtomicBoolean cacheEmitted = new AtomicBoolean(false);

        // 1. Load cache first
        executor.execute(() -> {
            List<Frame> cached;
            try {
                cached = FrameMapper.toModelList(AppDatabase.getInstance(appContext).frameDao().getAllFrames());
            } catch (Exception e) {
                cached = new ArrayList<>();
            }
            final List<Frame> result = cached;
            if (!result.isEmpty()) {
                cacheEmitted.set(true);
                mainHandler.post(() -> callback.onCacheLoaded(result));
            }

            // 2. Fetch remote and update cache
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
                        mainHandler.post(() -> callback.onRemoteUpdated(remote));
                    });
                }
                @Override public void onError(@NonNull String message) {
                    mainHandler.post(() -> {
                        if (cacheEmitted.get()) {
                            callback.onRefreshError(message);
                        } else {
                            executor.execute(() -> {
                                List<Frame> fallback;
                                try {
                                    fallback = FrameMapper.toModelList(AppDatabase.getInstance(appContext).frameDao().getAllFrames());
                                } catch (Exception e) {
                                    fallback = new ArrayList<>();
                                }
                                final List<Frame> finalFallback = fallback;
                                mainHandler.post(() -> {
                                    if (finalFallback.isEmpty()) {
                                        callback.onError(message);
                                    } else {
                                        callback.onCacheLoaded(finalFallback);
                                        callback.onRefreshError(message);
                                    }
                                });
                            });
                        }
                    });
                }
            });
        });
    }

    public void getStickers(@NonNull ResourceCallback<List<Sticker>> callback) {
        final AtomicBoolean cacheEmitted = new AtomicBoolean(false);

        // 1. Load cache first
        executor.execute(() -> {
            List<Sticker> cached;
            try {
                cached = StickerMapper.toModelList(AppDatabase.getInstance(appContext).stickerDao().getAllStickers());
            } catch (Exception e) {
                cached = new ArrayList<>();
            }
            final List<Sticker> result = cached;
            if (!result.isEmpty()) {
                cacheEmitted.set(true);
                mainHandler.post(() -> callback.onCacheLoaded(result));
            }

            // 2. Fetch remote and update cache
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
                        mainHandler.post(() -> callback.onRemoteUpdated(remote));
                    });
                }
                @Override public void onError(@NonNull String message) {
                    mainHandler.post(() -> {
                        if (cacheEmitted.get()) {
                            callback.onRefreshError(message);
                        } else {
                            executor.execute(() -> {
                                List<Sticker> fallback;
                                try {
                                    fallback = StickerMapper.toModelList(AppDatabase.getInstance(appContext).stickerDao().getAllStickers());
                                } catch (Exception e) {
                                    fallback = new ArrayList<>();
                                }
                                final List<Sticker> finalFallback = fallback;
                                mainHandler.post(() -> {
                                    if (finalFallback.isEmpty()) {
                                        callback.onError(message);
                                    } else {
                                        callback.onCacheLoaded(finalFallback);
                                        callback.onRefreshError(message);
                                    }
                                });
                            });
                        }
                    });
                }
            });
        });
    }

    @SuppressWarnings("unchecked")
    public void refreshResources(@NonNull ResourcesCallback callback) {
        final List<Frame>[] framesHolder = new List[1];
        final List<Sticker>[] stickersHolder = new List[1];
        final boolean[] framesDone = {false};
        final boolean[] stickersDone = {false};
        final AtomicBoolean completed = new AtomicBoolean(false);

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
                });
                synchronized (framesHolder) {
                    framesHolder[0] = remote;
                    framesDone[0] = true;
                    if (stickersDone[0] && !completed.getAndSet(true)) {
                        mainHandler.post(() -> callback.onSuccess(framesHolder[0], stickersHolder[0]));
                    }
                }
            }
            @Override public void onError(@NonNull String message) {
                executor.execute(() -> {
                    List<Frame> cached;
                    try {
                        cached = FrameMapper.toModelList(AppDatabase.getInstance(appContext).frameDao().getAllFrames());
                    } catch (Exception e) {
                        cached = new ArrayList<>();
                    }
                    synchronized (framesHolder) {
                        framesHolder[0] = cached;
                        framesDone[0] = true;
                        if (stickersDone[0] && !completed.getAndSet(true)) {
                            if (framesHolder[0].isEmpty() && stickersHolder[0].isEmpty()) {
                                mainHandler.post(() -> callback.onError(message));
                            } else {
                                mainHandler.post(() -> callback.onSuccess(framesHolder[0], stickersHolder[0]));
                            }
                        }
                    }
                });
            }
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
                });
                synchronized (stickersHolder) {
                    stickersHolder[0] = remote;
                    stickersDone[0] = true;
                    if (framesDone[0] && !completed.getAndSet(true)) {
                        mainHandler.post(() -> callback.onSuccess(framesHolder[0] != null ? framesHolder[0] : new ArrayList<>(), stickersHolder[0]));
                    }
                }
            }
            @Override public void onError(@NonNull String message) {
                executor.execute(() -> {
                    List<Sticker> cached;
                    try {
                        cached = StickerMapper.toModelList(AppDatabase.getInstance(appContext).stickerDao().getAllStickers());
                    } catch (Exception e) {
                        cached = new ArrayList<>();
                    }
                    synchronized (stickersHolder) {
                        stickersHolder[0] = cached;
                        stickersDone[0] = true;
                        if (framesDone[0] && !completed.getAndSet(true)) {
                            if (framesHolder[0] != null && framesHolder[0].isEmpty() && stickersHolder[0].isEmpty()) {
                                mainHandler.post(() -> callback.onError(message));
                            } else {
                                mainHandler.post(() -> callback.onSuccess(framesHolder[0] != null ? framesHolder[0] : new ArrayList<>(), stickersHolder[0]));
                            }
                        }
                    }
                });
            }
        });
    }
}

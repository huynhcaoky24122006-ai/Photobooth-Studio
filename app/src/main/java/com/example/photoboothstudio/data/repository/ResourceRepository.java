package com.example.photoboothstudio.data.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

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
    private static final String TAG = "ResourceRepository";

    public interface ResourceCallback<T> {
        void onCacheLoaded(T data);
        void onRemoteUpdated(T data);
        void onRefreshError(String message);
        void onPersistenceError(String message);
        void onError(String message);
    }

    public interface ResourcesCallback {
        void onSuccess(@NonNull List<Frame> frames, @NonNull List<Sticker> stickers);
        void onPersistenceError(String message);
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
        final AtomicBoolean remoteTerminalCalled = new AtomicBoolean(false);

        // 1. Load cache first on background thread with proper error logging
        executor.execute(() -> {
            List<Frame> cached = new ArrayList<>();
            try {
                cached = FrameMapper.toModelList(AppDatabase.getInstance(appContext).frameDao().getAllFrames());
            } catch (Exception e) {
                Log.e(TAG, "Room cache read error (frames): " + e.getMessage(), e);
            }
            final List<Frame> result = cached;
            if (!result.isEmpty()) {
                if (cacheEmitted.compareAndSet(false, true)) {
                    mainHandler.post(() -> callback.onCacheLoaded(result));
                }
            }

            // 2. Fetch remote and update cache
            firestore.getAllFrames(new FirestoreHelper.FirestoreCallback<List<Frame>>() {
                @Override public void onSuccess(List<Frame> frames) {
                    if (remoteTerminalCalled.getAndSet(true)) return;
                    final List<Frame> remote = frames == null ? new ArrayList<>() : frames;
                    executor.execute(() -> {
                        boolean persistenceSuccess = true;
                        String persistenceError = null;
                        try {
                            AppDatabase db = AppDatabase.getInstance(appContext);
                            db.runInTransaction(() -> {
                                db.frameDao().clearAllFrames();
                                db.frameDao().insertFrames(FrameMapper.toEntityList(remote));
                            });
                        } catch (Exception e) {
                            persistenceSuccess = false;
                            persistenceError = e.getMessage();
                            Log.e(TAG, "Room persistence error (frames): " + persistenceError, e);
                        }

                        final boolean success = persistenceSuccess;
                        final String err = persistenceError;
                        mainHandler.post(() -> {
                            callback.onRemoteUpdated(remote);
                            if (!success) {
                                callback.onPersistenceError(err != null ? err : "Lỗi lưu cache Frame.");
                            }
                        });
                    });
                }
                @Override public void onError(@NonNull String message) {
                    if (remoteTerminalCalled.getAndSet(true)) return;
                    executor.execute(() -> {
                        List<Frame> fallback = new ArrayList<>();
                        try {
                            fallback = FrameMapper.toModelList(AppDatabase.getInstance(appContext).frameDao().getAllFrames());
                        } catch (Exception e) {
                            Log.e(TAG, "Room cache fallback read error (frames): " + e.getMessage(), e);
                        }
                        final List<Frame> finalFallback = fallback;
                        mainHandler.post(() -> {
                            if (cacheEmitted.get()) {
                                callback.onRefreshError(message);
                            } else if (!finalFallback.isEmpty()) {
                                cacheEmitted.set(true);
                                callback.onCacheLoaded(finalFallback);
                                callback.onRefreshError(message);
                            } else {
                                callback.onError(message);
                            }
                        });
                    });
                }
            });
        });
    }

    public void getStickers(@NonNull ResourceCallback<List<Sticker>> callback) {
        final AtomicBoolean cacheEmitted = new AtomicBoolean(false);
        final AtomicBoolean remoteTerminalCalled = new AtomicBoolean(false);

        // 1. Load cache first on background thread with proper error logging
        executor.execute(() -> {
            List<Sticker> cached = new ArrayList<>();
            try {
                cached = StickerMapper.toModelList(AppDatabase.getInstance(appContext).stickerDao().getAllStickers());
            } catch (Exception e) {
                Log.e(TAG, "Room cache read error (stickers): " + e.getMessage(), e);
            }
            final List<Sticker> result = cached;
            if (!result.isEmpty()) {
                if (cacheEmitted.compareAndSet(false, true)) {
                    mainHandler.post(() -> callback.onCacheLoaded(result));
                }
            }

            // 2. Fetch remote and update cache
            firestore.getAllStickers(new FirestoreHelper.FirestoreCallback<List<Sticker>>() {
                @Override public void onSuccess(List<Sticker> stickers) {
                    if (remoteTerminalCalled.getAndSet(true)) return;
                    final List<Sticker> remote = stickers == null ? new ArrayList<>() : stickers;
                    executor.execute(() -> {
                        boolean persistenceSuccess = true;
                        String persistenceError = null;
                        try {
                            AppDatabase db = AppDatabase.getInstance(appContext);
                            db.runInTransaction(() -> {
                                db.stickerDao().clearAllStickers();
                                db.stickerDao().insertStickers(StickerMapper.toEntityList(remote));
                            });
                        } catch (Exception e) {
                            persistenceSuccess = false;
                            persistenceError = e.getMessage();
                            Log.e(TAG, "Room persistence error (stickers): " + persistenceError, e);
                        }

                        final boolean success = persistenceSuccess;
                        final String err = persistenceError;
                        mainHandler.post(() -> {
                            callback.onRemoteUpdated(remote);
                            if (!success) {
                                callback.onPersistenceError(err != null ? err : "Lỗi lưu cache Sticker.");
                            }
                        });
                    });
                }
                @Override public void onError(@NonNull String message) {
                    if (remoteTerminalCalled.getAndSet(true)) return;
                    executor.execute(() -> {
                        List<Sticker> fallback = new ArrayList<>();
                        try {
                            fallback = StickerMapper.toModelList(AppDatabase.getInstance(appContext).stickerDao().getAllStickers());
                        } catch (Exception e) {
                            Log.e(TAG, "Room cache fallback read error (stickers): " + e.getMessage(), e);
                        }
                        final List<Sticker> finalFallback = fallback;
                        mainHandler.post(() -> {
                            if (cacheEmitted.get()) {
                                callback.onRefreshError(message);
                            } else if (!finalFallback.isEmpty()) {
                                cacheEmitted.set(true);
                                callback.onCacheLoaded(finalFallback);
                                callback.onRefreshError(message);
                            } else {
                                callback.onError(message);
                            }
                        });
                    });
                }
            });
        });
    }

    private static class RefreshState {
        final Object lock = new Object();
        List<Frame> frames = new ArrayList<>();
        List<Sticker> stickers = new ArrayList<>();
        boolean framesDone = false;
        boolean stickersDone = false;
        boolean framesSucceeded = false;
        boolean stickersSucceeded = false;
        boolean completed = false;
        boolean framesPersistenceFailed = false;
        boolean stickersPersistenceFailed = false;
        String framesError = null;
        String stickersError = null;
    }

    public void refreshResources(@NonNull ResourcesCallback callback) {
        final RefreshState state = new RefreshState();
        final AtomicBoolean frameTerminal = new AtomicBoolean(false);
        final AtomicBoolean stickerTerminal = new AtomicBoolean(false);

        // Fetch Frames
        firestore.getAllFrames(new FirestoreHelper.FirestoreCallback<List<Frame>>() {
            @Override public void onSuccess(List<Frame> frames) {
                if (frameTerminal.getAndSet(true)) return;
                final List<Frame> remote = frames == null ? new ArrayList<>() : frames;
                executor.execute(() -> {
                    boolean persistenceSuccess = true;
                    try {
                        AppDatabase db = AppDatabase.getInstance(appContext);
                        db.runInTransaction(() -> {
                            db.frameDao().clearAllFrames();
                            db.frameDao().insertFrames(FrameMapper.toEntityList(remote));
                        });
                    } catch (Exception e) {
                        persistenceSuccess = false;
                        Log.e(TAG, "Refresh Room persistence error (frames): " + e.getMessage(), e);
                    }

                    Runnable actionToRun = null;
                    synchronized (state.lock) {
                        state.frames = remote;
                        state.framesDone = true;
                        state.framesSucceeded = true;
                        state.framesPersistenceFailed = !persistenceSuccess;
                        if (state.stickersDone && !state.completed) {
                            state.completed = true;
                            actionToRun = () -> dispatchRefreshCompletion(state, callback);
                        }
                    }
                    if (actionToRun != null) {
                        mainHandler.post(actionToRun);
                    }
                });
            }

            @Override public void onError(@NonNull String message) {
                if (frameTerminal.getAndSet(true)) return;
                executor.execute(() -> {
                    List<Frame> cached = new ArrayList<>();
                    try {
                        cached = FrameMapper.toModelList(AppDatabase.getInstance(appContext).frameDao().getAllFrames());
                    } catch (Exception e) {
                        Log.e(TAG, "Refresh Room fallback read error (frames): " + e.getMessage(), e);
                    }
                    Runnable actionToRun = null;
                    synchronized (state.lock) {
                        state.frames = cached;
                        state.framesDone = true;
                        state.framesSucceeded = !cached.isEmpty();
                        state.framesError = message;
                        if (state.stickersDone && !state.completed) {
                            state.completed = true;
                            actionToRun = () -> dispatchRefreshCompletion(state, callback);
                        }
                    }
                    if (actionToRun != null) {
                        mainHandler.post(actionToRun);
                    }
                });
            }
        });

        // Fetch Stickers
        firestore.getAllStickers(new FirestoreHelper.FirestoreCallback<List<Sticker>>() {
            @Override public void onSuccess(List<Sticker> stickers) {
                if (stickerTerminal.getAndSet(true)) return;
                final List<Sticker> remote = stickers == null ? new ArrayList<>() : stickers;
                executor.execute(() -> {
                    boolean persistenceSuccess = true;
                    try {
                        AppDatabase db = AppDatabase.getInstance(appContext);
                        db.runInTransaction(() -> {
                            db.stickerDao().clearAllStickers();
                            db.stickerDao().insertStickers(StickerMapper.toEntityList(remote));
                        });
                    } catch (Exception e) {
                        persistenceSuccess = false;
                        Log.e(TAG, "Refresh Room persistence error (stickers): " + e.getMessage(), e);
                    }

                    Runnable actionToRun = null;
                    synchronized (state.lock) {
                        state.stickers = remote;
                        state.stickersDone = true;
                        state.stickersSucceeded = true;
                        state.stickersPersistenceFailed = !persistenceSuccess;
                        if (state.framesDone && !state.completed) {
                            state.completed = true;
                            actionToRun = () -> dispatchRefreshCompletion(state, callback);
                        }
                    }
                    if (actionToRun != null) {
                        mainHandler.post(actionToRun);
                    }
                });
            }

            @Override public void onError(@NonNull String message) {
                if (stickerTerminal.getAndSet(true)) return;
                executor.execute(() -> {
                    List<Sticker> cached = new ArrayList<>();
                    try {
                        cached = StickerMapper.toModelList(AppDatabase.getInstance(appContext).stickerDao().getAllStickers());
                    } catch (Exception e) {
                        Log.e(TAG, "Refresh Room fallback read error (stickers): " + e.getMessage(), e);
                    }
                    Runnable actionToRun = null;
                    synchronized (state.lock) {
                        state.stickers = cached;
                        state.stickersDone = true;
                        state.stickersSucceeded = !cached.isEmpty();
                        state.stickersError = message;
                        if (state.framesDone && !state.completed) {
                            state.completed = true;
                            actionToRun = () -> dispatchRefreshCompletion(state, callback);
                        }
                    }
                    if (actionToRun != null) {
                        mainHandler.post(actionToRun);
                    }
                });
            }
        });
    }

    private void dispatchRefreshCompletion(@NonNull RefreshState state, @NonNull ResourcesCallback callback) {
        if (state.framesSucceeded || state.stickersSucceeded || !state.frames.isEmpty() || !state.stickers.isEmpty()) {
            callback.onSuccess(state.frames, state.stickers);
            if (state.framesPersistenceFailed || state.stickersPersistenceFailed) {
                callback.onPersistenceError("Lỗi lưu cache một phần tài nguyên vào Room.");
            }
        } else {
            String err = state.framesError != null ? state.framesError : (state.stickersError != null ? state.stickersError : "Không thể tải tài nguyên.");
            callback.onError(err);
        }
    }
}

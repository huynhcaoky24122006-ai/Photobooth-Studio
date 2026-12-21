package com.example.photoboothstudio.features.camera.face.gpu;

import androidx.annotation.NonNull;
import androidx.camera.core.CameraEffect;
import androidx.core.util.Consumer;

/**
 * Preview-only CameraX effect that routes preview frames through {@link FaceWarpSurfaceProcessor}.
 * ImageCapture is not affected: still photos get their effect from the CPU photo processor.
 */
public final class FaceWarpCameraEffect extends CameraEffect {

    public FaceWarpCameraEffect(@NonNull FaceWarpSurfaceProcessor processor,
                                @NonNull Consumer<Throwable> errorListener) {
        super(PREVIEW, processor.getGlExecutor(), processor, errorListener);
    }
}

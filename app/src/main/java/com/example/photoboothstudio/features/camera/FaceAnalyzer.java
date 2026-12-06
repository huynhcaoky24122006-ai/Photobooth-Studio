package com.example.photoboothstudio.features.camera;

import android.graphics.Rect;
import android.media.Image;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;

import java.util.ArrayList;
import java.util.List;

/**
 * FaceAnalyzer - phân tích từng khung hình camera bằng ML Kit Face Detection (chỉ phát hiện
 * khuôn mặt, không nhận diện danh tính). Khung hình chỉ xử lý cục bộ, không gửi lên Firebase.
 * Listener được gọi trên main thread (mặc định của ML Kit Task).
 */
public class FaceAnalyzer implements ImageAnalysis.Analyzer {

    public interface Listener {
        /** @param imageWidth/imageHeight kích thước ảnh phân tích SAU khi đã xoay đúng chiều. */
        void onFacesDetected(@NonNull List<Rect> faces, int imageWidth, int imageHeight);
    }

    private static final String TAG = "FaceAnalyzer";

    private final FaceDetector detector;
    private final Listener listener;
    private volatile boolean enabled = true;
    private volatile boolean released;

    public FaceAnalyzer(@NonNull Listener listener) {
        this.listener = listener;
        FaceDetectorOptions options = new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setMinFaceSize(0.15f) // bỏ qua mặt quá nhỏ ở phía sau
                .build();
        this.detector = FaceDetection.getClient(options);
    }

    /** Tạm dừng phân tích (ví dụ khi đang đếm ngược/chụp). */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /** Giải phóng detector khi Activity đóng. */
    public void release() {
        released = true;
        detector.close();
    }

    @Override
    @OptIn(markerClass = ExperimentalGetImage.class)
    public void analyze(@NonNull ImageProxy imageProxy) {
        Image mediaImage = imageProxy.getImage();
        if (!enabled || released || mediaImage == null) {
            imageProxy.close();
            return;
        }

        int rotation = imageProxy.getImageInfo().getRotationDegrees();
        boolean swap = rotation == 90 || rotation == 270;
        final int width = swap ? imageProxy.getHeight() : imageProxy.getWidth();
        final int height = swap ? imageProxy.getWidth() : imageProxy.getHeight();

        InputImage input = InputImage.fromMediaImage(mediaImage, rotation);
        detector.process(input)
                .addOnSuccessListener(faces -> {
                    if (!enabled || released) {
                        return;
                    }
                    List<Rect> boxes = new ArrayList<>(faces.size());
                    for (Face face : faces) {
                        boxes.add(face.getBoundingBox());
                    }
                    listener.onFacesDetected(boxes, width, height);
                })
                .addOnFailureListener(e -> Log.w(TAG, "Face detect lỗi: " + e.getMessage()))
                // Luôn đóng ImageProxy, nếu không pipeline sẽ nghẽn.
                .addOnCompleteListener(task -> imageProxy.close());
    }
}
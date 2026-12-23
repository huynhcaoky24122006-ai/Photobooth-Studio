package com.example.photoboothstudio.features.camera.face;

import androidx.annotation.Nullable;

import java.util.Collections;
import java.util.List;

/**
 * Immutable face-detection result of one analysis frame (Task 2). All coordinates are in
 * <b>analysis buffer pixels</b> of the upright frame ({@link #imageWidth} × {@link #imageHeight});
 * consumers map them to their own space with {@link #sensorToBuffer} or the crop rect.
 */
public final class FaceFrame {

    /** MediaPipe timestamp (strictly increasing). */
    public final long timestampMs;
    /** Camera sensor timestamp of the analysed frame (same clock as preview frames). */
    public final long sensorTimestampNs;
    /** Uptime when the result became available; used for staleness checks. */
    public final long resultUptimeMs;
    public final int imageWidth;
    public final int imageHeight;
    /** ViewPort crop rect in buffer pixels: left, top, right, bottom. */
    public final int cropLeft, cropTop, cropRight, cropBottom;
    /** {@code ImageInfo.getSensorToBufferTransformMatrix()} values, or null if unavailable. */
    @Nullable
    public final float[] sensorToBuffer;
    public final boolean frontCamera;
    /** Tracked faces with landmarks (empty when none or when landmarks are unavailable). */
    public final List<FaceTracker.TrackedFace> faces;
    /** Face boxes {l, t, r, b} for the framing hint; from landmarks or the ML Kit fallback. */
    public final List<float[]> boxes;
    /** False when only the ML Kit fallback (boxes, no landmarks) is running. */
    public final boolean landmarksAvailable;
    /** Time from frame submission to result. */
    public final long inferenceMs;

    public FaceFrame(long timestampMs, long sensorTimestampNs, long resultUptimeMs,
                     int imageWidth, int imageHeight,
                     int cropLeft, int cropTop, int cropRight, int cropBottom,
                     @Nullable float[] sensorToBuffer, boolean frontCamera,
                     List<FaceTracker.TrackedFace> faces, List<float[]> boxes,
                     boolean landmarksAvailable, long inferenceMs) {
        this.timestampMs = timestampMs;
        this.sensorTimestampNs = sensorTimestampNs;
        this.resultUptimeMs = resultUptimeMs;
        this.imageWidth = imageWidth;
        this.imageHeight = imageHeight;
        this.cropLeft = cropLeft;
        this.cropTop = cropTop;
        this.cropRight = cropRight;
        this.cropBottom = cropBottom;
        this.sensorToBuffer = sensorToBuffer == null ? null : sensorToBuffer.clone();
        this.frontCamera = frontCamera;
        this.faces = faces == null ? Collections.emptyList() : Collections.unmodifiableList(faces);
        this.boxes = boxes == null ? Collections.emptyList() : Collections.unmodifiableList(boxes);
        this.landmarksAvailable = landmarksAvailable;
        this.inferenceMs = inferenceMs;
    }

    /**
     * Buffer → target transform for a target of {@code targetW × targetH} that shows the ViewPort
     * crop centred (PreviewView FILL_CENTER, or the CameraEffect output buffer).
     *
     * <p>Rotation, mirroring and scale come from the sensor matrices when both are known; the
     * translation is then anchored so the crop-rect centre maps to the target centre (see
     * {@link CoordinateMapper#anchor}). Without sensor matrices: FILL_CENTER on the crop rect.</p>
     */
    @Nullable
    public Mat3 bufferToTarget(@Nullable float[] sensorToTarget, float targetW, float targetH) {
        int cw = cropRight - cropLeft;
        int ch = cropBottom - cropTop;
        if (cw <= 0 || ch <= 0 || targetW <= 0 || targetH <= 0) {
            return null;
        }
        if (sensorToBuffer != null && sensorToTarget != null) {
            Mat3 m = CoordinateMapper.bufferToTargetViaSensor(sensorToBuffer, sensorToTarget);
            if (m != null) {
                return CoordinateMapper.anchor(m, cropLeft + cw / 2f, cropTop + ch / 2f,
                        targetW / 2f, targetH / 2f);
            }
        }
        return CoordinateMapper.fillCenter(cropLeft, cropTop, cw, ch, targetW, targetH, frontCamera);
    }
}

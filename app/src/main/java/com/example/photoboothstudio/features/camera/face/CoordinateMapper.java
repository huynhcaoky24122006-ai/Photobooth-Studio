package com.example.photoboothstudio.features.camera.face;

/**
 * Builds transforms between the coordinate spaces used by the face pipeline.
 *
 * <pre>
 *  normalized landmark (0..1 of the MediaPipe input image)
 *        │  scale(imageW, imageH)
 *        ▼
 *  analysis buffer pixels (upright, because ImageAnalysis rotates its output)
 *        │  inverse(ImageInfo.getSensorToBufferTransformMatrix())
 *        ▼
 *  camera sensor coordinates
 *        │  PreviewView.getSensorToViewTransform()      → preview view pixels (overlay)
 *        │  SurfaceOutput.getSensorToBufferTransform()  → GPU effect output buffer pixels
 *        ▼
 *  target space
 * </pre>
 *
 * The sensor route is preferred because CameraX bakes crop rect, rotation, scale type and front
 * camera mirroring into those public matrices. {@link #fillCenter} reproduces the same mapping
 * from the crop rect when the view transform is not available yet (e.g. first frames).
 */
public final class CoordinateMapper {

    private CoordinateMapper() {
    }

    /** Normalized [0..1] → buffer pixels. */
    public static Mat3 normalizedToBuffer(int imageWidth, int imageHeight) {
        return Mat3.scale(imageWidth, imageHeight);
    }

    /**
     * Buffer → target through the sensor coordinate system.
     *
     * @param sensorToBuffer {@code ImageInfo.getSensorToBufferTransformMatrix()} values
     * @param sensorToTarget sensor → view / output buffer matrix values
     * @return the composed transform, or {@code null} if {@code sensorToBuffer} is singular
     */
    public static Mat3 bufferToTargetViaSensor(float[] sensorToBuffer, float[] sensorToTarget) {
        Mat3 bufferToSensor = Mat3.fromValues(sensorToBuffer).invert();
        if (bufferToSensor == null) {
            return null;
        }
        return bufferToSensor.then(Mat3.fromValues(sensorToTarget));
    }

    /**
     * Returns {@code m} with its translation replaced so that the source point (srcX, srcY) lands
     * exactly on (dstX, dstY); rotation, mirroring and scale are kept.
     *
     * <p>Used to anchor the ViewPort crop-rect centre to the target centre. On the OPPO CPH2521
     * (CameraX 1.4.2, front camera, {@code setOutputImageRotationEnabled(true)}) the translation of
     * {@code ImageInfo.getSensorToBufferTransformMatrix()} was measured 515 buffer px off while
     * its linear part was correct, which pushed every landmark below the preview.</p>
     */
    public static Mat3 anchor(Mat3 m, float srcX, float srcY, float dstX, float dstY) {
        float dx = dstX - m.mapX(srcX, srcY);
        float dy = dstY - m.mapY(srcX, srcY);
        return m.then(Mat3.translate(dx, dy));
    }

    /**
     * Buffer → view for a {@code PreviewView} in {@code FILL_CENTER} mode whose visible area is the
     * ViewPort crop rect of the analysis frame.
     *
     * @param mirror true for the front camera (PreviewView displays it mirrored)
     */
    public static Mat3 fillCenter(float cropLeft, float cropTop, float cropWidth, float cropHeight,
                                  float viewWidth, float viewHeight, boolean mirror) {
        if (cropWidth <= 0 || cropHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) {
            throw new IllegalArgumentException("crop and view sizes must be positive");
        }
        float s = Math.max(viewWidth / cropWidth, viewHeight / cropHeight);
        Mat3 m = Mat3.translate(-cropLeft, -cropTop)
                .then(Mat3.scale(s, s))
                .then(Mat3.translate((viewWidth - cropWidth * s) / 2f,
                        (viewHeight - cropHeight * s) / 2f));
        if (mirror) {
            m = m.then(new Mat3(-1, 0, viewWidth, 0, 1, 0));
        }
        return m;
    }

    /** Convenience: normalized landmarks → target, given buffer → target. */
    public static Mat3 normalizedToTarget(int imageWidth, int imageHeight, Mat3 bufferToTarget) {
        return normalizedToBuffer(imageWidth, imageHeight).then(bufferToTarget);
    }
}

package com.example.photoboothstudio.features.camera.face;

import java.nio.ByteBuffer;

/**
 * Copies a CameraX {@code RGBA_8888} plane into a tightly packed RGBA buffer that
 * {@code Bitmap#copyPixelsFromBuffer} (ARGB_8888, byte order R,G,B,A) can consume (Task 2).
 *
 * <p>Handles {@code rowStride > width * pixelStride} (row padding), a last row that is only
 * {@code width * pixelStride} bytes long, and source buffers whose position is not 0. The source
 * buffer's position/limit are never modified. Invalid layouts throw
 * {@link IllegalArgumentException} instead of producing a corrupted image.</p>
 */
public final class RgbaFramePacker {

    public static final int RGBA_PIXEL_STRIDE = 4;

    private RgbaFramePacker() {
    }

    /** Bytes of a tightly packed RGBA frame. */
    public static int packedSize(int width, int height) {
        return width * height * RGBA_PIXEL_STRIDE;
    }

    /**
     * Validates the plane layout and returns the number of bytes the plane must contain from
     * index 0 of the buffer.
     */
    public static int requiredBytes(int width, int height, int rowStride, int pixelStride) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("invalid size " + width + "x" + height);
        }
        if (pixelStride != RGBA_PIXEL_STRIDE) {
            throw new IllegalArgumentException("RGBA_8888 needs pixelStride 4, got " + pixelStride);
        }
        long minRow = (long) width * pixelStride;
        if (rowStride < minRow) {
            throw new IllegalArgumentException("rowStride " + rowStride + " < " + minRow);
        }
        long required = (long) (height - 1) * rowStride + minRow;
        if (required > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("frame too large");
        }
        return (int) required;
    }

    /**
     * Packs the plane into {@code dst}, starting at {@code dst} index 0. {@code dst} must have
     * capacity of at least {@link #packedSize}. After the call {@code dst} has position 0 and limit
     * {@code packedSize}, ready for {@code copyPixelsFromBuffer}.
     *
     * @param src plane buffer; pixel (0,0) is at absolute index 0 of the buffer (CameraX contract)
     * @return true when the source was already tightly packed (single bulk copy)
     */
    public static boolean pack(ByteBuffer src, int width, int height, int rowStride, int pixelStride,
                               ByteBuffer dst) {
        if (src == null || dst == null) {
            throw new IllegalArgumentException("buffers must not be null");
        }
        int required = requiredBytes(width, height, rowStride, pixelStride);
        if (src.capacity() < required) {
            throw new IllegalArgumentException("plane has " + src.capacity()
                    + " bytes, layout needs " + required);
        }
        int packed = packedSize(width, height);
        if (dst.capacity() < packed) {
            throw new IllegalArgumentException("destination too small: " + dst.capacity() + " < " + packed);
        }
        // Absolute access through a duplicate: never touch the caller's position/limit.
        ByteBuffer s = src.duplicate();
        s.clear();
        dst.clear();
        int rowBytes = width * RGBA_PIXEL_STRIDE;
        boolean tight = rowStride == rowBytes;
        if (tight) {
            s.position(0).limit(packed);
            dst.put(s);
        } else {
            for (int y = 0; y < height; y++) {
                int start = y * rowStride;
                s.limit(start + rowBytes).position(start);
                dst.put(s);
            }
        }
        dst.position(0).limit(packed);
        return tight;
    }
}

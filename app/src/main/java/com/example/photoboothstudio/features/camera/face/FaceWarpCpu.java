package com.example.photoboothstudio.features.camera.face;

import java.util.List;

/**
 * CPU implementation of the local face warp for still photos (Task 7, used by Big Eyes/Mouth).
 *
 * <p>Operates on packed ARGB {@code int[]} pixels (as returned by {@code Bitmap#getPixels}). The
 * source array is never modified; output pixels outside every region are copied unchanged. Only
 * the bounding box of each region is visited, so cost is proportional to the face area, not the
 * image size. Sampling is bilinear with edge clamping.</p>
 */
public final class FaceWarpCpu {

    private FaceWarpCpu() {
    }

    /**
     * @param src    source pixels, length {@code width * height}; not modified
     * @param dst    destination pixels, same length; must not be {@code src}
     * @param regions warp regions in pixel coordinates of this image
     * @return number of output pixels that were changed by a region
     */
    public static int apply(int[] src, int[] dst, int width, int height, List<WarpRegion> regions) {
        if (src == null || dst == null || src == dst) {
            throw new IllegalArgumentException("src and dst must be distinct non-null arrays");
        }
        if (width <= 0 || height <= 0 || src.length < width * height || dst.length < width * height) {
            throw new IllegalArgumentException("pixel arrays do not match " + width + "x" + height);
        }
        System.arraycopy(src, 0, dst, 0, width * height);
        if (regions == null || regions.isEmpty()) {
            return 0;
        }
        int touched = 0;
        float[] srcPos = new float[2];
        for (WarpRegion r : regions) {
            if (r == null || r.strength <= 0f) {
                continue;
            }
            float br = r.boundingRadius();
            int x0 = Math.max(0, (int) Math.floor(r.centerX - br));
            int x1 = Math.min(width - 1, (int) Math.ceil(r.centerX + br));
            int y0 = Math.max(0, (int) Math.floor(r.centerY - br));
            int y1 = Math.min(height - 1, (int) Math.ceil(r.centerY + br));
            for (int y = y0; y <= y1; y++) {
                int row = y * width;
                for (int x = x0; x <= x1; x++) {
                    // Sample at the pixel centre.
                    if (!r.sourceFor(x + 0.5f, y + 0.5f, srcPos)) {
                        continue;
                    }
                    // Regions do not overlap by construction; sampling from src keeps each
                    // region independent of the others and of previous frames.
                    dst[row + x] = sampleBilinear(src, width, height, srcPos[0] - 0.5f, srcPos[1] - 0.5f);
                    touched++;
                }
            }
        }
        return touched;
    }

    static int sampleBilinear(int[] px, int w, int h, float fx, float fy) {
        if (fx < 0f) fx = 0f;
        if (fy < 0f) fy = 0f;
        if (fx > w - 1) fx = w - 1;
        if (fy > h - 1) fy = h - 1;
        int x0 = (int) fx;
        int y0 = (int) fy;
        int x1 = Math.min(x0 + 1, w - 1);
        int y1 = Math.min(y0 + 1, h - 1);
        float ax = fx - x0;
        float ay = fy - y0;
        int c00 = px[y0 * w + x0];
        int c10 = px[y0 * w + x1];
        int c01 = px[y1 * w + x0];
        int c11 = px[y1 * w + x1];
        int a = lerp2(c00 >>> 24, c10 >>> 24, c01 >>> 24, c11 >>> 24, ax, ay);
        int r = lerp2((c00 >> 16) & 0xFF, (c10 >> 16) & 0xFF, (c01 >> 16) & 0xFF, (c11 >> 16) & 0xFF, ax, ay);
        int g = lerp2((c00 >> 8) & 0xFF, (c10 >> 8) & 0xFF, (c01 >> 8) & 0xFF, (c11 >> 8) & 0xFF, ax, ay);
        int b = lerp2(c00 & 0xFF, c10 & 0xFF, c01 & 0xFF, c11 & 0xFF, ax, ay);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int lerp2(int c00, int c10, int c01, int c11, float ax, float ay) {
        float top = c00 + (c10 - c00) * ax;
        float bottom = c01 + (c11 - c01) * ax;
        int v = Math.round(top + (bottom - top) * ay);
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }
}

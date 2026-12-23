package com.example.photoboothstudio.features.camera.face;

import java.util.List;

/**
 * Decides which warp regions the GPU draws on a given preview frame (Task 6). Pure Java.
 *
 * <p><b>Synchronization rule.</b> Landmarks always come from an earlier analysis frame (inference
 * latency). The newest landmark frame is used as long as it is not older than
 * {@link #MAX_LANDMARK_AGE_MS} relative to the preview frame. Both timestamps come from the camera
 * sensor clock; if they are more than {@link #CLOCK_MISMATCH_NS} apart the clocks are treated as
 * unrelated and the age is measured on the uptime clock instead. Stale landmarks → no warp
 * (an unmodified frame), never a warp at an old position.</p>
 */
public final class LiveWarpPlanner {

    public static final long MAX_LANDMARK_AGE_MS = 300;
    static final long CLOCK_MISMATCH_NS = 5_000_000_000L;

    /** Values per region in {@link Plan#param}: cos, sin, strengthX, strengthY. */
    public static final int PARAM_STRIDE = 4;

    /** Packed uniforms: geom = (cx, cy, rx, ry) × n, param = (cos, sin, strengthX, strengthY) × n. */
    public static final class Plan {
        public final float[] geom;
        public final float[] param;
        public int count;

        public Plan(int maxRegions) {
            geom = new float[maxRegions * 4];
            param = new float[maxRegions * PARAM_STRIDE];
        }
    }

    private LiveWarpPlanner() {
    }

    /** Age of the landmarks for a preview frame, in milliseconds. */
    public static long landmarkAgeMs(FaceFrame frame, long previewTimestampNs, long nowUptimeMs) {
        long diff = previewTimestampNs - frame.sensorTimestampNs;
        if (previewTimestampNs > 0 && Math.abs(diff) < CLOCK_MISMATCH_NS) {
            return diff / 1_000_000L;
        }
        return nowUptimeMs - frame.resultUptimeMs;
    }

    /**
     * Fills {@code plan} for one preview frame; {@code plan.count == 0} means "draw unmodified".
     *
     * @param sensorToOutput {@code SurfaceOutput.getSensorToBufferTransform()} values (required)
     * @param outputW        output buffer width (the output shows the ViewPort crop, centred)
     */
    public static void plan(Plan plan, FaceFrame frame, FaceEffect effect, float intensity,
                            float[] sensorToOutput, int outputW, int outputH,
                            long previewTimestampNs, long nowUptimeMs) {
        plan.count = 0;
        if (frame == null || effect == null || !effect.isWarp() || sensorToOutput == null
                || frame.sensorToBuffer == null || frame.faces.isEmpty()) {
            return;
        }
        if (landmarkAgeMs(frame, previewTimestampNs, nowUptimeMs) > MAX_LANDMARK_AGE_MS) {
            return;
        }
        Mat3 m = frame.bufferToTarget(sensorToOutput, outputW, outputH);
        if (m == null) {
            return;
        }
        int max = plan.param.length / PARAM_STRIDE;
        for (FaceTracker.TrackedFace face : frame.faces) {
            FaceGeometry g = FaceGeometry.from(face.mesh.transformed(m));
            List<WarpRegion> regions = WarpRegionFactory.regionsFor(effect, g, intensity);
            if (plan.count + regions.size() > max) {
                // All regions of a face or none: never eyes without the mouth (or vice versa).
                return;
            }
            for (WarpRegion r : regions) {
                if (r.strength <= 0f) {
                    continue;
                }
                int i = plan.count;
                plan.geom[i * 4] = r.centerX;
                plan.geom[i * 4 + 1] = r.centerY;
                plan.geom[i * 4 + 2] = r.radiusX;
                plan.geom[i * 4 + 3] = r.radiusY;
                int p = i * PARAM_STRIDE;
                plan.param[p] = (float) Math.cos(r.angle);
                plan.param[p + 1] = (float) Math.sin(r.angle);
                plan.param[p + 2] = r.strengthX;
                plan.param[p + 3] = r.strengthY;
                plan.count++;
            }
        }
    }
}

package com.example.photoboothstudio.features.camera.face;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Keeps per-face identity and temporal smoothing across live frames (Task 8).
 *
 * <p>MediaPipe does not guarantee the order of faces between frames and only smooths landmarks
 * itself when {@code numFaces == 1}. This tracker matches detections to existing tracks by
 * nearest centre (greedy, closest pairs first, gated by face size), so each face keeps its own id
 * and its own smoothing state; data of two faces is never blended together.</p>
 *
 * <p>Faces that are not detected in a frame are not returned (no ghost effects), but their track
 * is remembered for {@link #TRACK_MEMORY_MS} so that a face reappearing after a brief occlusion
 * keeps its id. Not thread-safe: use from one thread (the MediaPipe result thread).</p>
 */
public final class FaceTracker {

    public static final long TRACK_MEMORY_MS = 400;
    /** A detection can match a track if its centre moved less than this × face width. */
    static final float MATCH_GATE = 0.75f;
    static final float MIN_ALPHA = 0.55f;

    /** One output face. */
    public static final class TrackedFace {
        public final int id;
        /** Smoothed landmarks, in the same space as the input detections. */
        public final FaceMesh mesh;

        TrackedFace(int id, FaceMesh mesh) {
            this.id = id;
            this.mesh = mesh;
        }
    }

    private static final class Track {
        final int id;
        FaceMesh mesh;
        float cx, cy, width;
        long lastSeenMs;

        Track(int id, FaceMesh mesh, long ts) {
            this.id = id;
            set(mesh, ts);
        }

        void set(FaceMesh m, long ts) {
            mesh = m;
            float[] b = m.bounds();
            cx = (b[0] + b[2]) * 0.5f;
            cy = (b[1] + b[3]) * 0.5f;
            width = Math.max(1e-6f, b[2] - b[0]);
            lastSeenMs = ts;
        }
    }

    private final List<Track> tracks = new ArrayList<>();
    private int nextId = 1;
    private final boolean smoothing;

    public FaceTracker(boolean smoothing) {
        this.smoothing = smoothing;
    }

    public void reset() {
        tracks.clear();
    }

    public int activeTrackCount() {
        return tracks.size();
    }

    /**
     * @param detections meshes of this frame, all in one space (e.g. analysis buffer pixels)
     * @param timestampMs frame timestamp; must not go backwards (older frames reset the tracker)
     */
    public List<TrackedFace> update(List<FaceMesh> detections, long timestampMs) {
        // Forget tracks that have been missing for too long or that come from the "future".
        for (int i = tracks.size() - 1; i >= 0; i--) {
            Track t = tracks.get(i);
            if (timestampMs < t.lastSeenMs || timestampMs - t.lastSeenMs > TRACK_MEMORY_MS) {
                tracks.remove(i);
            }
        }
        if (detections == null || detections.isEmpty()) {
            return Collections.emptyList();
        }

        int n = detections.size();
        float[] dcx = new float[n];
        float[] dcy = new float[n];
        float[] dw = new float[n];
        for (int j = 0; j < n; j++) {
            float[] b = detections.get(j).bounds();
            dcx[j] = (b[0] + b[2]) * 0.5f;
            dcy[j] = (b[1] + b[3]) * 0.5f;
            dw[j] = Math.max(1e-6f, b[2] - b[0]);
        }

        // All candidate pairs within the gate, closest first.
        List<float[]> pairs = new ArrayList<>();
        for (int i = 0; i < tracks.size(); i++) {
            Track t = tracks.get(i);
            for (int j = 0; j < n; j++) {
                float d = (float) Math.hypot(dcx[j] - t.cx, dcy[j] - t.cy);
                if (d < MATCH_GATE * Math.max(t.width, dw[j])) {
                    pairs.add(new float[]{d, i, j});
                }
            }
        }
        Collections.sort(pairs, (p, q) -> Float.compare(p[0], q[0]));

        boolean[] trackUsed = new boolean[tracks.size()];
        int[] detTrack = new int[n];
        java.util.Arrays.fill(detTrack, -1);
        for (float[] p : pairs) {
            int i = (int) p[1];
            int j = (int) p[2];
            if (trackUsed[i] || detTrack[j] >= 0) {
                continue;
            }
            trackUsed[i] = true;
            detTrack[j] = i;
        }

        List<TrackedFace> out = new ArrayList<>(n);
        List<Track> created = new ArrayList<>();
        for (int j = 0; j < n; j++) {
            FaceMesh det = detections.get(j);
            if (detTrack[j] >= 0) {
                Track t = tracks.get(detTrack[j]);
                FaceMesh next = det;
                if (smoothing && t.mesh.size() == det.size()) {
                    float move = (float) Math.hypot(dcx[j] - t.cx, dcy[j] - t.cy) / dw[j];
                    // Fast motion → follow quickly (less lag); small jitter → smooth more.
                    float alpha = Math.min(1f, MIN_ALPHA + move * 4f);
                    next = t.mesh.blendTowards(det, alpha);
                }
                t.set(next, timestampMs);
                out.add(new TrackedFace(t.id, next));
            } else {
                Track t = new Track(nextId++, det, timestampMs);
                created.add(t);
                out.add(new TrackedFace(t.id, det));
            }
        }
        tracks.addAll(created);
        Collections.sort(out, (a, b) -> Integer.compare(a.id, b.id));
        return out;
    }
}

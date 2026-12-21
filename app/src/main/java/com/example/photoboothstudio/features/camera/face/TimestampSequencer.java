package com.example.photoboothstudio.features.camera.face;

/**
 * Produces strictly increasing millisecond timestamps for MediaPipe {@code LIVE_STREAM} mode,
 * which rejects a timestamp that is not greater than the previous one. Camera timestamps are in
 * nanoseconds and two frames can fall into the same millisecond, or the clock can restart after a
 * camera switch; both cases are bumped to {@code last + 1}. Thread-confined (analyzer thread).
 */
public final class TimestampSequencer {

    private long lastMs = Long.MIN_VALUE;

    public long next(long frameTimestampNs) {
        long ms = frameTimestampNs / 1_000_000L;
        if (lastMs != Long.MIN_VALUE && ms <= lastMs) {
            ms = lastMs + 1;
        }
        lastMs = ms;
        return ms;
    }

    public long last() {
        return lastMs;
    }
}

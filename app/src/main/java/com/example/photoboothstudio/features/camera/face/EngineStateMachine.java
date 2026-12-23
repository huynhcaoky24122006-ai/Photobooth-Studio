package com.example.photoboothstudio.features.camera.face;

/**
 * Lifecycle of a Face Landmarker instance (Task 1):
 * <pre>
 *   NEW ──initialize──▶ INITIALIZING ──ok──▶ READY
 *                             └──error──▶ FAILED
 *   any state ──close──▶ CLOSED (terminal, idempotent)
 * </pre>
 * Thread-safe; the engine uses it to reject work in the wrong state.
 */
public final class EngineStateMachine {

    public enum State { NEW, INITIALIZING, READY, FAILED, CLOSED }

    private State state = State.NEW;
    private String error;

    public synchronized State state() {
        return state;
    }

    public synchronized String error() {
        return error;
    }

    /** NEW → INITIALIZING. Returns false if initialization must not start. */
    public synchronized boolean beginInit() {
        if (state != State.NEW) {
            return false;
        }
        state = State.INITIALIZING;
        return true;
    }

    /** INITIALIZING → READY. Returns false if the engine was closed meanwhile. */
    public synchronized boolean markReady() {
        if (state != State.INITIALIZING) {
            return false;
        }
        state = State.READY;
        return true;
    }

    /** INITIALIZING/READY → FAILED with a message (CLOSED stays CLOSED). */
    public synchronized void markFailed(String message) {
        if (state == State.CLOSED) {
            return;
        }
        state = State.FAILED;
        error = message;
    }

    /** → CLOSED. Returns true only on the first call. */
    public synchronized boolean close() {
        if (state == State.CLOSED) {
            return false;
        }
        state = State.CLOSED;
        return true;
    }

    public synchronized boolean isReady() {
        return state == State.READY;
    }
}

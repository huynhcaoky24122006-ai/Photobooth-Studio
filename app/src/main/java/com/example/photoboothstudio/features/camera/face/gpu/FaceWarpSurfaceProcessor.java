package com.example.photoboothstudio.features.camera.face.gpu;

import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLExt;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;
import android.util.Size;
import android.view.Surface;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.core.SurfaceOutput;
import androidx.camera.core.SurfaceProcessor;
import androidx.camera.core.SurfaceRequest;

import com.example.photoboothstudio.features.camera.face.FaceEffect;
import com.example.photoboothstudio.features.camera.face.FaceFrame;
import com.example.photoboothstudio.features.camera.face.LiveWarpPlanner;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * OpenGL ES 2.0 {@link SurfaceProcessor} that renders the camera preview with live Big Eyes /
 * Big Mouth deformation (Task 6).
 *
 * <p><b>Threading.</b> Every EGL/GL call, every CameraX callback (the effect executor is
 * {@link #getGlExecutor()}) and every SurfaceTexture frame callback runs on one
 * {@link HandlerThread}. Landmarks arrive from the MediaPipe thread through an
 * {@link AtomicReference}; the effect selection is a volatile field. Exceptions on the GL thread
 * are caught and reported through {@link ErrorCallback} (an uncaught one would kill the app).</p>
 *
 * <p><b>Lifecycle.</b> {@link #initialize} creates the EGL context and compiles the program (the
 * caller binds the effect only if this succeeds). Input/output surfaces come and go with CameraX
 * binds (camera switch, pause/resume). {@link #release} frees everything on the GL thread and
 * stops it; it is idempotent.</p>
 *
 * <p>When no warp is active the frame is still drawn (pass-through), so switching effects never
 * needs a camera rebind.</p>
 */
public final class FaceWarpSurfaceProcessor implements SurfaceProcessor {

    private static final String TAG = "FaceWarpGpu";
    private static final long STATS_INTERVAL_MS = 5000;

    public interface ErrorCallback {
        /** Called on the GL thread. */
        void onGpuError(@NonNull Throwable error);
    }

    private static final float[] VERTICES = {-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f};
    private static final float[] TEX_COORDS = {0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f};

    private final HandlerThread thread;
    private final Handler handler;
    private final Executor glExecutor;
    private final ErrorCallback errorCallback;

    private final AtomicReference<FaceFrame> latestFrame = new AtomicReference<>();
    private volatile FaceEffect effect = FaceEffect.NONE;
    private volatile float intensity = 1f;
    private volatile boolean released;
    private volatile boolean glReady;

    // ---- GL thread state ----
    private EGLDisplay display = EGL14.EGL_NO_DISPLAY;
    private EGLContext context = EGL14.EGL_NO_CONTEXT;
    private EGLConfig eglConfig;
    private EGLSurface pbuffer = EGL14.EGL_NO_SURFACE;
    private int program;
    private int aPosition, aTexCoord, uTexMatrix, uOutSize, uCount, uGeom, uParam, sTexture;
    private FloatBuffer vertexBuffer, texBuffer;

    private SurfaceTexture inputTexture;
    private int inputTexId;
    /** Input surfaces provided to CameraX whose result callback has not arrived yet. */
    private int pendingInputs;
    private boolean eglTornDown;
    private SurfaceOutput output;
    private EGLSurface outputEgl = EGL14.EGL_NO_SURFACE;
    private Size outputSize;
    private float[] sensorToOutput;

    private final float[] stMatrix = new float[16];
    private final float[] texMatrix = new float[16];
    private final LiveWarpPlanner.Plan plan = new LiveWarpPlanner.Plan(WarpShader.MAX_REGIONS);
    private boolean loggedMissingTransform;

    // Stats
    private int statFrames, statWarpFrames;
    private long statDrawNs, statLast = SystemClock.uptimeMillis();

    public FaceWarpSurfaceProcessor(@NonNull ErrorCallback errorCallback) {
        this.errorCallback = errorCallback;
        thread = new HandlerThread("FaceWarpGL");
        thread.start();
        handler = new Handler(thread.getLooper());
        glExecutor = command -> {
            if (!handler.post(command)) {
                Log.w(TAG, "GL thread gone; dropping task");
            }
        };
    }

    @NonNull
    public Executor getGlExecutor() {
        return glExecutor;
    }

    public boolean isReady() {
        return glReady && !released;
    }

    /** Thread-safe: latest landmarks from the analyzer. */
    public void setFaceFrame(@Nullable FaceFrame frame) {
        latestFrame.set(frame);
    }

    /** Thread-safe. */
    public void setEffect(@NonNull FaceEffect effect, float intensity) {
        this.effect = effect;
        this.intensity = intensity;
    }

    /**
     * Creates the EGL context and shader program on the GL thread. Blocks up to 3 s; do not call
     * on the main thread.
     */
    public boolean initialize() {
        CountDownLatch latch = new CountDownLatch(1);
        final boolean[] ok = {false};
        glExecutor.execute(() -> {
            try {
                ok[0] = initGl();
            } catch (RuntimeException e) {
                Log.e(TAG, "GL init failed", e);
                ok[0] = false;
            } finally {
                latch.countDown();
            }
        });
        try {
            if (!latch.await(3, TimeUnit.SECONDS)) {
                Log.e(TAG, "GL init timed out");
                return false;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
        glReady = ok[0];
        return ok[0];
    }

    private boolean initGl() {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        if (display == EGL14.EGL_NO_DISPLAY) {
            throw new IllegalStateException("eglGetDisplay failed");
        }
        int[] version = new int[2];
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
            throw new IllegalStateException("eglInitialize failed: 0x" + Integer.toHexString(EGL14.eglGetError()));
        }
        int[] attribs = {
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT | EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_NONE
        };
        EGLConfig[] configs = new EGLConfig[1];
        int[] num = new int[1];
        if (!EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, num, 0) || num[0] < 1) {
            throw new IllegalStateException("eglChooseConfig failed");
        }
        eglConfig = configs[0];
        context = EGL14.eglCreateContext(display, eglConfig, EGL14.EGL_NO_CONTEXT,
                new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
        if (context == EGL14.EGL_NO_CONTEXT) {
            throw new IllegalStateException("eglCreateContext failed: 0x" + Integer.toHexString(EGL14.eglGetError()));
        }
        pbuffer = EGL14.eglCreatePbufferSurface(display, eglConfig,
                new int[]{EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE}, 0);
        if (pbuffer == EGL14.EGL_NO_SURFACE) {
            throw new IllegalStateException("eglCreatePbufferSurface failed");
        }
        makeCurrent(pbuffer);
        program = buildProgram(WarpShader.VERTEX, WarpShader.FRAGMENT);
        aPosition = GLES20.glGetAttribLocation(program, "aPosition");
        aTexCoord = GLES20.glGetAttribLocation(program, "aTexCoord");
        uTexMatrix = GLES20.glGetUniformLocation(program, "uTexMatrix");
        uOutSize = GLES20.glGetUniformLocation(program, "uOutSize");
        uCount = GLES20.glGetUniformLocation(program, "uCount");
        uGeom = GLES20.glGetUniformLocation(program, "uGeom");
        uParam = GLES20.glGetUniformLocation(program, "uParam");
        sTexture = GLES20.glGetUniformLocation(program, "sTexture");
        vertexBuffer = floatBuffer(VERTICES);
        texBuffer = floatBuffer(TEX_COORDS);
        Log.i(TAG, "GL ready: EGL " + version[0] + "." + version[1] + ", renderer="
                + GLES20.glGetString(GLES20.GL_RENDERER));
        return true;
    }

    // ---------------- CameraX callbacks (GL thread) ----------------

    @Override
    public void onInputSurface(@NonNull SurfaceRequest request) {
        if (released || !glReady) {
            request.willNotProvideSurface();
            return;
        }
        try {
            makeCurrent(pbuffer);
            int[] tex = new int[1];
            GLES20.glGenTextures(1, tex, 0);
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tex[0]);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            final int texId = tex[0];
            final SurfaceTexture st = new SurfaceTexture(texId);
            Size res = request.getResolution();
            st.setDefaultBufferSize(res.getWidth(), res.getHeight());
            final Surface surface = new Surface(st);
            st.setOnFrameAvailableListener(this::onFrameAvailable, handler);
            inputTexture = st;
            inputTexId = texId;
            pendingInputs++;
            request.provideSurface(surface, glExecutor, result -> {
                pendingInputs--;
                st.setOnFrameAvailableListener(null);
                st.release();
                surface.release();
                if (inputTexture == st) {
                    inputTexture = null;
                    inputTexId = 0;
                }
                if (!eglTornDown && display != EGL14.EGL_NO_DISPLAY) {
                    try {
                        makeCurrent(pbuffer);
                        GLES20.glDeleteTextures(1, new int[]{texId}, 0);
                    } catch (RuntimeException e) {
                        Log.w(TAG, "Texture delete failed", e);
                    }
                }
                if (released && pendingInputs <= 0) {
                    tearDownEgl();
                }
            });
            Log.i(TAG, "Input surface " + res);
        } catch (RuntimeException e) {
            request.willNotProvideSurface();
            fail(e);
        }
    }

    @Override
    public void onOutputSurface(@NonNull SurfaceOutput surfaceOutput) {
        if (released || !glReady) {
            surfaceOutput.close();
            return;
        }
        try {
            Surface surface = surfaceOutput.getSurface(glExecutor, event -> {
                if (event.getEventCode() == SurfaceOutput.Event.EVENT_REQUEST_CLOSE) {
                    if (output == surfaceOutput) {
                        releaseOutput();
                    } else {
                        surfaceOutput.close();
                    }
                }
            });
            EGLSurface egl = EGL14.eglCreateWindowSurface(display, eglConfig, surface,
                    new int[]{EGL14.EGL_NONE}, 0);
            if (egl == EGL14.EGL_NO_SURFACE) {
                surfaceOutput.close();
                throw new IllegalStateException("eglCreateWindowSurface failed: 0x"
                        + Integer.toHexString(EGL14.eglGetError()));
            }
            releaseOutput();
            output = surfaceOutput;
            outputEgl = egl;
            outputSize = surfaceOutput.getSize();
            Matrix m = surfaceOutput.getSensorToBufferTransform();
            float[] v = new float[9];
            m.getValues(v);
            sensorToOutput = v;
            loggedMissingTransform = false;
            Log.i(TAG, "Output surface " + outputSize);
        } catch (RuntimeException e) {
            fail(e);
        }
    }

    private void onFrameAvailable(SurfaceTexture st) {
        if (released || st != inputTexture) {
            return;
        }
        try {
            if (output == null || outputEgl == EGL14.EGL_NO_SURFACE) {
                makeCurrent(pbuffer);
                st.updateTexImage(); // consume the frame so the producer is not blocked
                return;
            }
            long t0 = System.nanoTime();
            makeCurrent(outputEgl);
            st.updateTexImage();
            st.getTransformMatrix(stMatrix);
            output.updateTransformMatrix(texMatrix, stMatrix);
            long ts = st.getTimestamp();
            LiveWarpPlanner.plan(plan, latestFrame.get(), effect, intensity, sensorToOutput,
                    outputSize.getWidth(), outputSize.getHeight(), ts, SystemClock.uptimeMillis());
            if (sensorToOutput == null && effect.isWarp() && !loggedMissingTransform) {
                loggedMissingTransform = true;
                Log.w(TAG, "No sensor-to-output transform; warp disabled");
            }
            draw();
            EGLExt.eglPresentationTimeANDROID(display, outputEgl, ts);
            if (!EGL14.eglSwapBuffers(display, outputEgl)) {
                Log.w(TAG, "eglSwapBuffers failed: 0x" + Integer.toHexString(EGL14.eglGetError()));
            }
            statFrames++;
            if (plan.count > 0) {
                statWarpFrames++;
            }
            statDrawNs += System.nanoTime() - t0;
            maybeLogStats();
        } catch (RuntimeException e) {
            fail(e);
        }
    }

    private void draw() {
        GLES20.glViewport(0, 0, outputSize.getWidth(), outputSize.getHeight());
        GLES20.glUseProgram(program);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, inputTexId);
        GLES20.glUniform1i(sTexture, 0);
        GLES20.glUniformMatrix4fv(uTexMatrix, 1, false, texMatrix, 0);
        GLES20.glUniform2f(uOutSize, outputSize.getWidth(), outputSize.getHeight());
        GLES20.glUniform1i(uCount, plan.count);
        if (plan.count > 0) {
            GLES20.glUniform4fv(uGeom, plan.count, plan.geom, 0);
            GLES20.glUniform4fv(uParam, plan.count, plan.param, 0);
        }
        GLES20.glEnableVertexAttribArray(aPosition);
        GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer);
        GLES20.glEnableVertexAttribArray(aTexCoord);
        GLES20.glVertexAttribPointer(aTexCoord, 2, GLES20.GL_FLOAT, false, 0, texBuffer);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(aPosition);
        GLES20.glDisableVertexAttribArray(aTexCoord);
    }

    private void maybeLogStats() {
        long now = SystemClock.uptimeMillis();
        if (now - statLast < STATS_INTERVAL_MS) {
            return;
        }
        float secs = (now - statLast) / 1000f;
        Log.i("FaceFx-Perf", String.format(Locale.US,
                "gpu: %.1f fps, warpFrames=%d/%d, avgFrameCpu=%.2f ms, out=%s, effect=%s",
                statFrames / secs, statWarpFrames, statFrames,
                statFrames > 0 ? statDrawNs / 1e6 / statFrames : 0.0, outputSize, effect));
        statFrames = statWarpFrames = 0;
        statDrawNs = 0;
        statLast = now;
    }

    private void releaseOutput() {
        if (outputEgl != EGL14.EGL_NO_SURFACE) {
            makeCurrent(pbuffer);
            EGL14.eglDestroySurface(display, outputEgl);
            outputEgl = EGL14.EGL_NO_SURFACE;
        }
        if (output != null) {
            output.close();
            output = null;
        }
        outputSize = null;
        sensorToOutput = null;
    }

    private void fail(Throwable e) {
        Log.e(TAG, "GPU face warp error", e);
        try {
            errorCallback.onGpuError(e);
        } catch (RuntimeException cbError) {
            Log.e(TAG, "GPU error callback failed", cbError);
        }
    }

    /**
     * Releases all GL resources and stops the GL thread. Idempotent, non-blocking. The EGL context
     * is kept until CameraX has returned every input surface (or 1.5 s passed), so the camera never
     * writes into a released SurfaceTexture.
     */
    public void release() {
        if (released) {
            return;
        }
        released = true;
        glExecutor.execute(() -> {
            try {
                releaseOutput();
            } catch (RuntimeException e) {
                Log.e(TAG, "Output release failed", e);
            }
            if (pendingInputs <= 0) {
                tearDownEgl();
            } else {
                handler.postDelayed(this::tearDownEgl, 1500);
            }
        });
    }

    private void tearDownEgl() {
        if (eglTornDown) {
            return;
        }
        eglTornDown = true;
        try {
            if (inputTexture != null) {
                inputTexture.setOnFrameAvailableListener(null);
                inputTexture.release();
                inputTexture = null;
            }
            if (display != EGL14.EGL_NO_DISPLAY) {
                if (pbuffer != EGL14.EGL_NO_SURFACE && program != 0) {
                    makeCurrent(pbuffer);
                    GLES20.glDeleteProgram(program);
                    program = 0;
                }
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                if (pbuffer != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(display, pbuffer);
                }
                if (context != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(display, context);
                }
                EGL14.eglReleaseThread();
            }
            Log.i(TAG, "GL released (pending inputs: " + pendingInputs + ")");
        } catch (RuntimeException e) {
            Log.e(TAG, "GL release failed", e);
        } finally {
            pbuffer = EGL14.EGL_NO_SURFACE;
            context = EGL14.EGL_NO_CONTEXT;
            display = EGL14.EGL_NO_DISPLAY;
            thread.quitSafely();
        }
    }

    // ---------------- helpers ----------------

    private void makeCurrent(EGLSurface surface) {
        if (!EGL14.eglMakeCurrent(display, surface, surface, context)) {
            throw new IllegalStateException("eglMakeCurrent failed: 0x" + Integer.toHexString(EGL14.eglGetError()));
        }
    }

    private static int buildProgram(String vs, String fs) {
        int v = compile(GLES20.GL_VERTEX_SHADER, vs);
        int f = compile(GLES20.GL_FRAGMENT_SHADER, fs);
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, v);
        GLES20.glAttachShader(p, f);
        GLES20.glLinkProgram(p);
        int[] status = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, status, 0);
        GLES20.glDeleteShader(v);
        GLES20.glDeleteShader(f);
        if (status[0] == 0) {
            String log = GLES20.glGetProgramInfoLog(p);
            GLES20.glDeleteProgram(p);
            throw new IllegalStateException("Program link failed: " + log);
        }
        return p;
    }

    private static int compile(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] status = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, status, 0);
        if (status[0] == 0) {
            String log = GLES20.glGetShaderInfoLog(s);
            GLES20.glDeleteShader(s);
            throw new IllegalStateException("Shader compile failed: " + log);
        }
        return s;
    }

    private static FloatBuffer floatBuffer(float[] data) {
        FloatBuffer b = ByteBuffer.allocateDirect(data.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        b.put(data).position(0);
        return b;
    }
}

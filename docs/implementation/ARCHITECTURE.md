# Face Effects & AI — Architecture (Task 1–8 rebuild)

Branch `rebuild/face-effects-task-1-8`. Java 11 source level, minSdk 28, compile/target SDK 37.
No Kotlin, no OpenCV. New code lives in package `com.example.photoboothstudio.features.camera.face`
(plus `face.gpu`). The UI is `features/camera/CameraActivity`.

## 1. Components

| Layer | Class | Responsibility | Thread |
|---|---|---|---|
| Model | `face_landmarker.task` (assets, stored uncompressed via `noCompress += "task"`) | Official MediaPipe Face Landmarker float16 v1, 478 landmarks (468 mesh + 10 iris). SHA-256 `64184e22…bc9ff`, 3,758,596 B | — |
| Config | `FaceLandmarkerConfig` | Running mode (LIVE_STREAM / IMAGE), `numFaces` 1..`MAX_FACES`=3, confidences in [0,1], validated in the constructor | any |
| State | `EngineStateMachine` | NEW → INITIALIZING → READY / FAILED; CLOSED is terminal; a late "ready" after close is refused | any (synchronized) |
| Engine | `FaceLandmarkerEngine` | Loads the model into a direct buffer, creates the landmarker (CPU delegate) under a static creation lock, `detectAsync` (live) / `detect` (image), converts results to `FaceMesh`, idempotent `close()`. Catches `Exception` and `LinkageError` (missing native library) and moves to FAILED | caller's background executor |
| Data | `FaceMesh`, `FaceFrame`, `Mat3` | Immutable landmark arrays; one analysis result (buffer size, crop rect, `sensorToBuffer`, lens facing, tracked faces, timing); a 3×3 affine matrix in `android.graphics.Matrix` value order | immutable |
| Frame input | `RgbaFramePacker` | Copies an RGBA_8888 `ImageProxy` plane to a tightly packed buffer, handling `rowStride` padding, a short last row and a nonzero position/limit (works on a duplicate). Rejects `pixelStride != 4` (YUV) and undersized buffers | analysis executor |
| Timestamps | `TimestampSequencer` | Strictly increasing millisecond timestamps for `detectAsync` (needed across camera switches / clock resets) | analysis executor |
| Analyzer | `FaceFrameAnalyzer` (CameraX `Analyzer` + engine `LiveListener`) | Bounded pipeline: at most one frame in flight (500 ms timeout), two alternating bitmaps, the `ImageProxy` closed in `finally` on every path, results accepted only for the matching timestamp, `FaceTracker` update, ML Kit box-only fallback when the engine FAILED, `FaceFx-Perf` stats every 5 s, `dispose()` stops callbacks | `cameraExecutor` + MediaPipe result thread |
| Tracking | `FaceTracker` | Greedy nearest-centre matching (gate 0.75 × face size), stable ids, per-track EMA smoothing (alpha ≥ 0.55, larger for big motion), 400 ms memory for brief occlusions | analysis thread |
| Mapping | `CoordinateMapper` | normalized → buffer px → (inverse `sensorToBuffer`) → sensor → target (`PreviewView.getSensorToViewTransform()` or `SurfaceOutput.getSensorToBufferTransform()`). Fallback: FILL_CENTER on the crop rect, mirrored for the front camera | any |
| Geometry | `FaceGeometry`, `FaceLandmarkIndex` | Eye centres (iris points when present, otherwise eye-corner midpoints), eyes ordered left→right along the face's own up axis (works mirrored), roll, inter-ocular distance, face width/height, mouth centre/size, forehead and chin | any |
| Accessories | `AccessoryPlacement`, `AccessoryRenderer`, `FaceEffectOverlayView` | Anchor + width + roll from landmarks (glasses: outer eye corners; ears/hat: forehead pushed along the face up axis). Vector artwork rasterized once (640 px wide) and cached. The overlay draws accessories only | main |
| Warp math | `WarpRegion`, `WarpRegionFactory`, `FaceWarpCpu` | Rotated elliptical bounded warp `src = c + (p−c)·(1 − s·(1−t²)²)`, monotonic for s < 1, strength clamped to 0.6. Eye regions are sized so they never overlap; the mouth region is limited so it never reaches the chin. The CPU warp reads `src`, writes `dst`, and only visits region bounding boxes | any |
| Live GPU | `gpu.FaceWarpSurfaceProcessor`, `gpu.FaceWarpCameraEffect`, `gpu.WarpShader`, `LiveWarpPlanner` | CameraX `CameraEffect(PREVIEW)`: EGL14 / GLES 2.0 on its own HandlerThread, OES input texture, the same warp formula in GLSL ES 1.00 (up to 9 regions = 3 faces × (2 eyes + mouth) for Big Eyes & Big Mouth). Landmarks older than 300 ms → passthrough frame | GL thread |
| Photo | `PhotoFaceEffectProcessor` | Runs IMAGE-mode detection on the captured bitmap (recomputed in photo space), then applies the CPU warp or draws accessories on a **new** bitmap. Status APPLIED / NO_EFFECT / NO_FACE / UNAVAILABLE / FAILED; never mutates or recycles its input | `photoExecutor` |

## 2. Data flow

```
CameraX ImageAnalysis (RGBA_8888, rotation applied, KEEP_ONLY_LATEST)
   └─ FaceFrameAnalyzer.analyze  [cameraExecutor]
        RgbaFramePacker → Bitmap A/B → MPImage → FaceLandmarkerEngine.detectAsync(ts)
        ImageProxy.close() (finally)
   └─ LiveListener.onLiveResult [MediaPipe thread]
        FaceTracker.update → FaceFrame (immutable)
        ├─ FaceWarpSurfaceProcessor.setFaceFrame  (volatile handoff to GL thread)
        └─ main thread: CameraActivity.renderFaceFrame
              bufferToView = CoordinateMapper(sensorToBuffer, PreviewView.getSensorToViewTransform())
              FaceEffectOverlayView.render(frame, bufferToView, effect)   (accessories only)

CameraX Preview ─ CameraEffect(PREVIEW) ─ FaceWarpSurfaceProcessor [GL thread]
   onFrameAvailable: updateTexImage → LiveWarpPlanner.plan(frame, effect, sensorToOutput, ts)
   → draw with WarpShader (0 regions = identity) → eglPresentationTime → swap

ImageCapture.takePicture(photoExecutor)
   decode/crop/orient → PhotoFaceEffectProcessor.process(original, effect snapshot at shutter)
   APPLIED → keep processed, recycle original; otherwise keep original
   → capturedShots → CameraUtils.composeCollage → cache PNG → EditorActivity (unchanged contract)
```

## 3. Design decisions

- **Live warp on GPU, accessories on Canvas.** Accessories are flat sprites, so a Canvas overlay is simple and cheap, while the warp has to resample camera pixels, which only the preview stream can do efficiently. Both read the same `FaceFrame`.
- **The same warp formula on CPU and GPU.** Photos use `FaceWarpCpu` (bit-exact unit tests). The shader runs the same maths, so live and captured output match.
- **Photo landmarks are recomputed** in IMAGE mode on the final oriented/cropped bitmap. Preview coordinates are never reused (different resolution, crop and timing).
- **Graceful degradation.** Engine FAILED → ML Kit box fallback, and landmark effects are disabled in the chips. GPU init or bind fails → rebind without the effect (live warp unavailable, accessories still work). Photo processing fails → the original photo is used.
- **The original photo stays untouched.** The processor returns a new bitmap; the activity recycles the original only after APPLIED.
- **Lifecycle.** `onDestroy` sets `destroyed`, disposes the analyzer (no more callbacks), unbinds, releases the GPU processor (waits for pending input surfaces), then closes the engines on their own executors before shutting them down.

## 4. Threading rules

- No inference or bitmap processing on the main thread.
- `cameraExecutor`: analysis + live engine lifecycle. `photoExecutor`: capture decode, photo effects, collage, PNG. GL thread: all EGL/GLES calls.
- Cross-thread handoff only through immutable objects (`FaceFrame`) and volatile fields; the overlay is updated on the main thread only.

## 5. Superseded code

`features/camera/FaceAnalyzer.java` (ML Kit bounding boxes) is no longer referenced by `CameraActivity`. It is left in place untouched, because deleting tracked files was out of scope for this rebuild and the owner may decide to remove it.

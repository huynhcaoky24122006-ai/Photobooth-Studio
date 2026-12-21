# Known issues and limitations

Last update: 2026-12-21. Git: branch `rebuild/face-effects-task-1-8`, HEAD `f798cf7` + uncommitted combined-effect changes. Device OPPO CPH2521 (`26ae34af`), Android 16.

## Resolved (with device evidence)

### K1 — SIGBUS when creating the photo (IMAGE-mode) model — **FIXED, verified on device**

**Symptom.** Native `SIGBUS (BUS_ADRERR)` in `libmediapipe_tasks_jni.so` (`Graph.nativeStartRunningGraph`) while `PhotoFaceEffectProcessor.warmUp()` created the IMAGE-mode landmarker. Two app crashes: 11:29:02 (pid 26091) and 11:30:46 (pid 29057), each about 1 s after the camera bound.

**Correction to the earlier report.** The 11:30:46 crash was **not** a build with the buffer fix. The source was edited at 04:30:13 UTC, and the app was relaunched at 04:30:34 **without rebuilding or reinstalling**, so both crashes ran the old `setModelAssetPath` code.

**Investigation.**
1. A GC/use-after-free theory was **ruled out from the bytecode**. MediaPipe 1.5.0 passes a direct buffer as a raw pointer (`BaseOptionsUtils`: `isDirect()` → `nativeGetDirectBufferAddress` → `FilePointerMeta`), but `FaceLandmarker$1.val$landmarkerOptions` keeps the options, and with them the buffer, reachable through `OutputHandler`/`TaskRunner`. A GC-stress test (8 rounds × forced GC + 48 MB overwrite) passed.
2. The IMAGE engine created **alone** works: 5/5 creations via asset path and 3 × 4/4 real-model tests.
3. **Reproduction.** The pre-fix app created the LIVE engine (`cameraExecutor`) and the IMAGE engine (`photoExecutor`) **at the same time**, with no lock. A temporary on-device experiment created both concurrently, 15 rounds per run:

| Model loading | Runs | Result |
|---|---|---|
| `setModelAssetPath` (pre-fix) | 4 | **4/4 failed**: 2 × `Fatal signal 7 (SIGBUS), code 2 (BUS_ADRERR)` (fault in `LiteRtCreateModelFromBuffer` on a MediaPipe graph thread), 2 × `MediaPipeException: Unable to read the file in zip archive` (graph.cc:495) |
| `setModelAssetBuffer` with a private direct buffer (fix) | 4 | **4/4 passed**, 60/60 rounds |

**Root cause.** Two landmarkers created concurrently, both reading `face_landmarker.task` straight from `base.apk` through MediaPipe's asset path. The asset is stored uncompressed at APK offset 139,727,740, which is not page-aligned (`% 4096 = 892`). That shared file-backed read of the model is not safe under concurrent creation: model bytes are read from an invalid file page (SIGBUS) or come back corrupted.

**Fix** (`FaceLandmarkerEngine`). Each engine reads the model into its own direct `ByteBuffer` (`loadModel`) and passes it with `setModelAssetBuffer`, so no shared file mapping is involved. The engine also holds that buffer for the landmarker's lifetime (`modelBuffer` field, released only after `close()`), because native code reads it by pointer. Creation is still serialized by `CREATE_LOCK` as cheap defense in depth; the code comment says that is not the fix. A comment in `loadModel` warns against going back to `setModelAssetPath`.

**Verification on device.**
- `FaceLandmarkerRealModelInstrumentedTest`: 6 tests, **3 consecutive runs, 18/18 passed**, including `liveAndImageEnginesInitializeConcurrently` (10 concurrent rounds per run through the production engine) and `modelBufferSurvivesGarbageCollection`. 0 entries in the crash buffer.
- **10/10 cold starts** of the camera screen in the app: IMAGE ready in 156–202 ms, LIVE in 222–296 ms, camera bound with the GPU effect, 0 init failures, 0 native crashes.
- Photo processing **after** init, on real captures: BIG_EYES APPLIED ×2 (224 ms, 86 ms), GLASSES APPLIED (51 ms).

The temporary experiment class was deleted after the run; its logs are in the session scratchpad.

### K8 — Accessories invisible / live warp never applied (face mapped off the preview) — **FIXED, verified on device**

**Symptom.** With "Kính" selected and a face tracked (`tracks=1`), nothing was drawn. GPU stats showed `warpFrames=0/83` for every effect.

**Evidence** (diagnostic log, front camera): buffer 480×640, crop `[0,80,480,560]`, view 986×986, `s2b=[0,0.195,0, -0.195,0,124.49]`, `s2v=[0,-0.4008,986.8, -0.4008,0,1150.3]`. Eyes in the buffer at (161,300)/(253,282) mapped to view y = 1474–1510, **below the 986-px view**. The linear part (mirror, scale 2.054) and x were right; y was off by +1059 px (= 2.054 × 515.5 buffer px). The translation of CameraX 1.4.2's `ImageInfo.getSensorToBufferTransformMatrix()` doesn't match the rotated buffer when `setOutputImageRotationEnabled(true)` is on, on this device.

**Fix.** `FaceFrame.bufferToTarget` keeps rotation, mirror and scale from the sensor route and re-anchors the translation so the ViewPort crop centre maps to the target centre (`CoordinateMapper.anchor`). That is the invariant `UseCaseGroup` + `ViewPort` guarantees for PreviewView FILL_CENTER and for the CameraEffect output buffer. `LiveWarpPlanner` now uses the same function with the output size.

**Verification.** After the fix, b2v ty = −164.33 (hand-computed FILL_CENTER value −164.4). Glasses, Cat Ears and Frog Hat are drawn on the face. Big Eyes `warpFrames=72–80/83`, Big Mouth `83/83`. Regression unit test `deviceMatrices_anchoredToCropCentre_matchFillCenter` uses the exact device matrices.

## Open

| ID | Severity | Issue | Evidence | Status / next step |
|---|---|---|---|---|
| K2 | Medium | APK grows from 55.6 MB to ~151 MB (MediaPipe native libraries for every ABI) | `app-debug.apk` size | Owner decision: ABI splits / App Bundle |
| K3 | Medium | Live warps (Big Eyes, Big Mouth, Big Eyes & Big Mouth) need the GPU `CameraEffect`. There is **no CPU live-preview fallback**: if GPU init or binding fails, the camera rebinds without the effect, shows a toast, and the live warp is unavailable. Accessories and **photo** warps (CPU) still work | `CameraActivity.bindGroup` / `disableGpuEffect` | By design. Fallback **NOT TESTED** on device (GPU init succeeded every time; no test hook to force failure) |
| K4 | Low | Live warp uses landmarks from an earlier analysis frame; landmarks older than 300 ms → unwarped frame | `LiveWarpPlanner.MAX_LANDMARK_AGE_MS` | By design |
| K5 | Low | At most 3 faces; GPU warp at most 9 regions (3 faces × eyes + mouth). Planner is all-or-nothing per face | config / `WarpShader.MAX_REGIONS` | By design |
| K11 | Low | Big Eyes & Big Mouth: when the mouth ellipse would touch an eye ellipse (very open mouth, squashed/near-profile face), the mouth region is shrunk (×0.9 steps), then the eyes; if they still touch, the mouth is skipped for that frame, so the mouth enlargement can look weaker or flicker in extreme poses | `WarpRegionFactory.combined`, `CombinedFaceEffectTest` | Deliberate (no overlapping deformation). Device appearance **NOT TESTED** |
| K12 | Info | The fragment shader uses ~25 uniform vectors (9 vec4 + 9 vec3 + mat4 + 3); the GLES 2.0 minimum is 16, but current GPUs (Adreno 730 and similar) provide ≥ 256. A GPU below the shader's needs fails program link, which triggers the K3 fallback | `WarpShader` | Accepted |
| K13 | Medium | Untested areas: combined effect on device, photo Big Mouth, no-face capture, 2 real faces, back camera / switching, Strip 3 / 2×2 → Editor → Result → Gallery, 10-min soak, GPU fallback, activity re-creation (rotation; `CameraActivity` has no fixed orientation) | DEVICE_TEST_REPORT.md | Pending device session |
| K6 | Low | `features/camera/FaceAnalyzer.java` is unused | grep | Left for the owner to delete |
| K7 | Info | Robolectric cannot load MediaPipe native code; real inference is verified only by the instrumented test and on device | — | — |
| K9 | Low (pre-existing UX) | Framing hint says "Dịch lên trên" (move up) even when the face is centred in the square preview. The thresholds in `FaceOverlayView` (`TARGET_CENTER_Y = 0.40`, …) are unchanged from the baseline and tuned for a preview partly covered by the bottom panel | screenshots e_glasses3, cat3, frog4 | Not changed (outside the face-effect scope); owner may retune |
| K10 | Low | A full-profile head turn is not detected by the Face Landmarker, so effects disappear until the face turns back | screenshot cat4 | Model limitation; no crash |

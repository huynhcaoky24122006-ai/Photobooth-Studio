---
name: mediapipe-face-landmarker
description: MediaPipe Tasks Vision 1.5.0 Face Landmarker in Java — FaceLandmarkerHelper (IMAGE / LIVE_STREAM), MPImage creation, timestamps, backpressure, result→overlay mapping, 478-landmark indices, multi-face, cleanup. Use for Task 1–8 face features (detection, overlay, Big Eyes/Mouth, photo effects, multi-face).
---

# MediaPipe Face Landmarker (project: `com.google.mediapipe:tasks-vision:1.5.0`)

Docs: developers.google.com/edge/mediapipe/solutions/vision/face_landmarker/android
Model: `app/src/main/assets/face_landmarker.task` (loaded with `BaseOptions.builder().setModelAssetPath("face_landmarker.task")`).

## Running modes
| Mode | Call | Notes |
|---|---|---|
| IMAGE | `landmarker.detect(mpImage)` | sync; used by `PhotoFaceEffectProcessor` on captured shots |
| VIDEO | `detectForVideo(mpImage, tsMs)` | sync, monotonic ts (not used) |
| LIVE_STREAM | `detectAsync(mpImage, tsMs)` | async; **requires** `setResultListener`; ts must strictly increase → `TimestampNormalizer` |

Options used: `setRunningMode`, `setNumFaces(3)` (Task 8), `setOutputFaceBlendshapes(false)`. Defaults: confidences 0.5. With `numFaces == 1` MediaPipe applies temporal smoothing; with >1 the app smooths itself (`EyeSmoother`, `MouthSmoother`, per-track IDs in `FaceEffectOverlayView`).

## Input rules
- `new BitmapImageBuilder(bitmap).build()` — bitmap must be **ARGB_8888** (not HARDWARE/RGB_565). Convert with `copy(ARGB_8888, false)`.
- `MediaImageBuilder(image)` only for RGBA_8888 media images with tightly packed rows; YUV must be converted first (never pass YUV to MediaPipe).
- Faces must be upright: the analyzer relies on `ImageAnalysis.setOutputImageRotationEnabled(true)`. (Alternative: `ImageProcessingOptions` rotation — not used; don't mix both.)
- Landmarks are normalized to the MPImage you passed (full buffer, not crop) → map with the same width/height and the ImageProxy `OutputTransform`.
- Mirrored input swaps the subject's left/right (blendshapes `*Left/*Right`).

## Lifecycle / ownership (FaceLandmarkerHelper)
- `initialize()` once on a background thread; catches `Exception | LinkageError` (native lib missing → returns false, app falls back to ML Kit / no effect).
- `send(...)`: helper owns the MPImage; one frame in flight (backpressure). Rejected/failed frames still call `onReleased` exactly once → ImageProxy closed.
- Result listener runs on a MediaPipe thread → hop to UI, drop if `destroyed`.
- `close()` idempotent; releases pending frames. Close on the executor that created it, after init.
- `PhotoFaceEffectProcessor.release()` waits on its internal lock so `detect()` is never interrupted.

## Landmark indices used (478-point mesh incl. iris)
Left eye 33/133 corners, 159/145 lids, iris 468 (+469–472); right eye 263/362, 386/374, iris 473 (+474–477); forehead 10; face sides 127/356; mouth via `BigMouthGeometry`. Check `pts.length` before indexing (iris needs 478 points).

## Never
- Fake a face mesh from a bounding box or invent landmarks.
- Call `detect` on the UI thread, or after `close()`.
- Draw the same result twice (Canvas overlay skips Big Eyes/Mouth when GPU warp renders them).

## Test checklist
- [ ] JVM: helper without native lib → `initialize()==false`, `detect()` → 0 faces, rejected `send` releases once (`FaceEffectFallbackTest`)
- [ ] Device: 0 / 1 / 3 faces, front+back, portrait; effect tracks faces without jitter
- [ ] Leave the camera screen during detection → no crash (logcat clean)

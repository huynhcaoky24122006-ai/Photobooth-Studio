# Audit and root-cause report

## Scope traced

Capture path, traced through the real classes: `CameraActivity` (bind, countdown, `takePicture`, decode → `CameraUtils.cropAndOrientBitmap`) → `capturedShots` → `CameraUtils.composeCollage(shots, LayoutConfig)` → `CameraUtils.saveBitmapToCachePng` → `EditorActivity` (extras `EXTRA_IMAGE_PATH`, `EXTRA_LAYOUT_CONFIG`, frame/sticker ids) → result/export. The rebuild keeps this contract unchanged.

## Findings

| # | Area | Finding | Impact | Action |
|---|---|---|---|---|
| A1 | Face detection | Only ML Kit bounding boxes existed; no landmark model | Tasks 1–8 could not be built on it | Added MediaPipe Face Landmarker (tasks-vision 1.5.0, official model) |
| A2 | Analysis format | `ImageAnalysis` used the default YUV_420_888 | Not accepted by MediaPipe's `BitmapImageBuilder` without conversion | Switched to `OUTPUT_IMAGE_FORMAT_RGBA_8888` + `setOutputImageRotationEnabled(true)`; `RgbaFramePacker` handles strides; YUV-like planes are rejected |
| A3 | Coordinate mapping | `FaceOverlayView` scaled boxes by the image/view ratio and mirrored by hand | Misplacement whenever crop/aspect/rotation differs (e.g. square ViewPort) | `UseCaseGroup` + `ViewPort`, mapping through `sensorToBuffer` and `PreviewView.getSensorToViewTransform()`; tested FILL_CENTER fallback |
| A4 | `CameraUtils.centerCrop` | Recycled `source` even when `createScaledBitmap` returned the same instance; crop size not clamped | Possible use of a recycled bitmap / `IllegalArgumentException` | Guarded `scaled != source`; clamped crop |
| A5 | `CameraUtils.saveBitmapToCache*` | `compress()` return value ignored | Empty/corrupt cache file passed to the Editor as success | Return value checked; error logged; `null` path on failure |
| A6 | Capture threading | `takePicture(cameraExecutor, …)` decoded/cropped on the same single-thread executor as the face analyzer | Capture and analysis queue behind each other; adding per-shot photo effects there would stall the analyzer | `takePicture(photoExecutor)`; effect snapshot at shutter time; session id prevents stale results after cancel |
| A7 | Lifecycle | Baseline guarded UI callbacks with `isFinishing()/isDestroyed()`, but `onDestroy` only shut the executor down; there was no engine to release | Adequate for ML Kit; not enough once native MediaPipe and EGL resources exist | `destroyed` flag, `FaceFrameAnalyzer.dispose()`, ordered release of GPU processor and engines on their own threads in `onDestroy` |
| A8 | APK size | MediaPipe ships native libs for all ABIs | APK grew from 55.6 MB to ~151 MB | Documented (KNOWN_ISSUES K2); no ABI split was added without the owner's decision |

## Previous attempt (stash / backup branch)

The stash and the backup branch contain an earlier face-effect attempt on `feature/min-sdk-28`. It was used as a reference only (the model file there is byte-identical to the official asset). Nothing was restored from it automatically, so the rebuild is traceable to this branch's own source.

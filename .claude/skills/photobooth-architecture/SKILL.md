---
name: photobooth-architecture
description: Map of Photobooth Studio — packages, screens, data flow, the face-effect Task 1–8 breakdown, threading model of CameraActivity, and which skill to load for each area. Use first when orienting in the codebase, planning a change across modules, or when the user mentions "Task 1–8".
---

# Photobooth Studio Architecture

Android app (Java) `com.example.photoboothstudio`, single module `:app`, Firebase backend in `functions/`.

## Packages (`app/src/main/java/com/example/photoboothstudio/`)
| Package | Contents |
|---|---|
| `features/camera` | CameraActivity, analyzers (MediaPipe `FaceLandmarkerCameraAnalyzer`, ML Kit `FaceAnalyzer` fallback), overlays, Big Eyes/Mouth geometry & smoothers, GPU warp (`GpuFaceWarp*`, `assets/shaders/face_warp.*`), `PhotoFaceEffectProcessor`, `FaceAccessoryRenderer` |
| `features/editor` | EditorActivity (frames, stickers via `StickerTouchListener`, filters `FilterProcessor`), export |
| `features/export` | ResultActivity, `QRCodeGenerator`, `PrintHelper` |
| `features/auth, member, shop, rewards, admin, settings` | Firebase-backed screens |
| `data/local` | Room `AppDatabase`, DAOs/entities, `SharedPrefManager` |
| `data/remote`, `data/repository`, `data/mapper` | Firebase helpers, repositories, DTO mappers |
| `models` | `LayoutConfig` (Serializable, passed by Intent), `LayoutGeometry` (canvas/cell sizes), Frame/Sticker/User/Photo |
| `utils` | `CameraUtils` (decode/crop/collage/save), `CoinManager`, `PermissionHelper`, … |

## Main flow
Welcome/Login → Main (tabs) → CameraActivity (layout, countdown, effect chips) → multi-shot capture → collage PNG in cache → EditorActivity → JPEG export → ResultActivity (gallery/QR/print).

## Face-effect Task 1–8 (no task doc in repo; derived from commits/comments)
1 FaceLandmarker IMAGE · 2 LIVE_STREAM analyzer + frame conversion · 3 coordinate mapping · 4 overlay accessories · 5 Big Eyes/Big Mouth · 6 GPU warp CameraEffect · 7 effect on captured photo · 8 multi-face (≤3) + tracking.

## CameraActivity threading model
- Main: UI, CameraX binding, overlay updates, capture state (`capturing`, `captureSessionId`, `composingCollage`, `pendingRebind`).
- `cameraExecutor` (single): analyzer frames, MediaPipe/GPU/processor init **and** their release in `onDestroy`.
- `photoProcessingExecutor` (single): JPEG decode, photo effects, collage + PNG save.
- GL HandlerThread inside `GpuFaceWarpSurfaceProcessor`; MediaPipe callback thread → hop to main.
- Effects are optional: any failure → original photo; GPU failure → Canvas overlay + rebind without effect; MediaPipe failure → ML Kit fallback.

## Which skill to load
Java/threads → `android-java-engineering` · camera/analyzer/GPU → `camerax-lifecycle` · landmarks/effects → `mediapipe-face-landmarker` · bitmaps/collage/export → `bitmap-image-processing` · Firebase/data → `firebase-android` · build/tests → `gradle-junit-robolectric` · before reporting → `android-regression-testing`.

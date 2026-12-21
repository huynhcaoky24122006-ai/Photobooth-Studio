# Task 1–8 report and traceability

Statuses: PASS (verified with evidence) / PARTIAL / FAIL / BLOCKED / NOT TESTED. Device = OPPO CPH2521 (`26ae34af`), Android 16. Git: branch `rebuild/face-effects-task-1-8`, HEAD `f798cf7` plus uncommitted combined-effect changes (see PROGRESS.md).

| Task | Implementation | Automated tests | Device evidence | Status |
|---|---|---|---|---|
| 1 Face Landmarker foundation | `FaceLandmarkerConfig`, `EngineStateMachine`, `FaceLandmarkerEngine` (private model buffer, CPU, numFaces 3) | config/state/failure (JVM); 6 real-model instrumented tests | 478 landmarks on a real image; K1 crash root-caused and fixed; 10/10 cold starts | **PASS** |
| 2 CameraX pipeline + mapping | RGBA analysis, `RgbaFramePacker`, `TimestampSequencer`, `FaceFrameAnalyzer`, `CoordinateMapper.anchor` | packer, timestamps, front/back mapping, device-matrix regression | front camera 16.4 fps, K8 fixed. Back camera / switching NOT TESTED | **PARTIAL** |
| 3 Accessories | `FaceGeometry`, `AccessoryPlacement`, `AccessoryRenderer`, `FaceEffectOverlayView` | geometry fixtures | Glasses, Cat Ears, Frog Hat correct and tracking (front) | **PASS** (front camera) |
| 4 Big Eyes | `WarpRegionFactory`, `FaceWarpCpu`, GLSL | 15 warp tests | live 72–80/83 warped frames; photo APPLIED ×2 | **PASS** |
| 5 Big Mouth | same | mouth region tests | live 83/83 frames. Photo Big Mouth on device NOT TESTED | **PARTIAL** |
| 6 GPU live warp | `FaceWarpSurfaceProcessor`, `FaceWarpCameraEffect`, `LiveWarpPlanner` | planner tests | 16.4 fps, 2.3–3.0 ms/frame. GPU-failure fallback NOT TESTED (cannot be forced without a test hook) | **PARTIAL** |
| 7 Photo effects | `PhotoFaceEffectProcessor`; original kept unless APPLIED | all status paths incl. no-face/failure | BIG_EYES, GLASSES APPLIED → Editor. No-face, collages, gallery NOT TESTED | **PARTIAL** |
| 8 Multi-face / hardening | `FaceTracker`, per-face regions, bounded queue | tracker + multi-face tests | `tracks=2` logged only; controlled 2-person test and 10-min soak NOT TESTED | **PARTIAL** |
| New: Big Eyes & Big Mouth | see below | 13 new JVM tests + photo-processor test + real-model instrumented loop (built, not run) | NOT TESTED (phone not connected) | **PARTIAL** (code + automated tests only) |

## New effect: Big Eyes & Big Mouth (`FaceEffect.BIG_EYES_MOUTH`)

**What it does.** For every detected face it enlarges the left eye, the right eye and the mouth **in the same pass**, using the same landmark-derived regions and strengths as Big Eyes (0.35) and Big Mouth (0.38).

**How** (reuses the existing pipeline; no parallel renderer):
- `FaceEffect`: new value, chip label "Mắt & miệng to", `isWarp()` true. Chips come from `FaceEffect.values()`, so it appears automatically next to the existing effects, which are unchanged.
- `WarpRegionFactory.combined()`: eye + eye + mouth regions, made **pairwise disjoint**. If the mouth ellipse would reach an eye ellipse (wide-open mouth, tilt, squashed face), the mouth shrinks by ×0.9 steps first, then the eyes; a region that still cannot be separated is dropped, never allowed to overlap.
- `WarpRegion.contains / overlaps / withRadiusScale`: conservative ellipse overlap test (centre containment + 96 sampled boundary points on a 3 % inflated ellipse + bounding-circle early-out).
- Single pass: every region is the identity on its border and samples the unmodified source, so disjoint regions never overwrite each other. This is true both in `FaceWarpCpu` (photo) and the shader (live).
- GPU: `WarpShader.MAX_REGIONS` 6 → 9 (3 faces × 3). `LiveWarpPlanner` is all-or-nothing per face (never eyes without mouth when the budget runs out).
- Photo / collage / editor: `PhotoFaceEffectProcessor` dispatches on `isWarp()`, so no change was needed.

**Automated tests** (`CombinedFaceEffectTest`, 13 tests, all pass):
- distinct selectable effect, existing effects still present
- eyes + mouth simultaneously
- identical to the union of the individual effects when there is no conflict
- independent left and right eye
- pairwise disjoint over roll −40…45°, inter-ocular distance 30–200 px, mirrored, open/closed mouth (60 cases)
- squashed face → mouth shrinks, still present, no overlap
- intensity 0 / no geometry
- overlap test cases
- CPU single pass: each eye/mouth pixel equals the individual effect's pixel (no overwrite), pixels outside unchanged, both areas deformed
- faces at the image edges (sampling clamped)
- two faces isolated (no cross-face overlap; each half equals its single-face result)
- planner 3 faces → 9 slots, 8 slots → whole third face skipped
- CPU vs shader composition match (a Java mirror of the GLSL loop; plus an assertion that the shader source contains the same formula)

The `PhotoFaceEffectProcessorTest` warp loop now includes the combined effect (new bitmap, original unchanged, corners untouched). The instrumented `photoProcessor_appliesEveryEffectWithoutTouchingOriginal` iterates `FaceEffect.values()` and so covers it on a real portrait, but it was **not run** (no device).

Landmarks in the JVM tests are deterministic geometry fixtures; they test geometry and pixel logic, not detection.

## Task 8 — APK size (measured, no configuration changed)

| Build | Size | Breakdown (stored) |
|---|---|---|
| debug `app-debug.apk` | 151.4 MB | dex 39.6, x86_64 38.4, arm64-v8a 30.9, armeabi-v7a 20.9, x86 9.7, assets 7.6, other 3.8 MB |
| release `app-release-unsigned.apk` (R8 off: `optimization.enable = false`) | 144.1 MB | dex 32.8, x86_64 38.4, arm64-v8a 30.9, armeabi-v7a 20.9, x86 9.7, other 11.0 MB |

Largest native libraries in arm64-v8a: `libmediapipe_tasks_jni.so` 12.8 MB, `libface_detector_v2_jni.so` (ML Kit fallback) 8.5 MB, `libLiteRt.so` 5.9 MB, `libLiteRtClGlAccelerator.so` 3.4 MB. MediaPipe ships no 32-bit x86 library.

**Recommendation** (owner decision; not applied):
1. **Publish an Android App Bundle** (AAB). Play delivers only the device's ABI. Arithmetic from the measured release APK: 144.1 − (38.4 + 20.9 + 9.7) ≈ **75 MB** for an arm64 phone (estimate, not a built artifact). No code change; needs a Play-side release flow.
2. If APKs are distributed directly: **ABI splits** (`splits.abi`) for arm64-v8a and armeabi-v7a, dropping x86/x86_64 (emulators only). Trade-off: several APKs to manage; emulator testing needs a universal or x86_64 build.
3. Enabling R8 (`optimization.enable = true`) would shrink the 32.8 MB dex but needs keep rules for MediaPipe/Firebase/protobuf and a full regression run. Not measured.
4. Removing ML Kit (8.5 MB per arm64 ABI) would lose the box-only fallback when MediaPipe fails to load. Not recommended without a replacement.

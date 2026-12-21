# Task 1–8 report and traceability

Statuses: PASS (tested and passed) / FAIL / BLOCKED / NOT TESTED; a row with several parts lists each part's status. Device = OPPO CPH2521 (`26ae34af`), Android 16. Git: the Task 1–8 rebuild is in `f798cf7` + `946de5d`, the reference-image effects in `238f096` (see the commit map in PROGRESS.md). Device results below are from the 2026-12-21 14:24–14:55 session (DEVICE_TEST_REPORT.md §G) unless noted.

| Task | Implementation | Automated tests | Device evidence | Status |
|---|---|---|---|---|
| 1 Face Landmarker foundation | `FaceLandmarkerConfig`, `EngineStateMachine`, `FaceLandmarkerEngine` (private model buffer, CPU, numFaces 3) | config/state/failure (JVM); 6 real-model instrumented tests | 478 landmarks on a real image; K1 fixed; instrumented suite 6/6 again on the current build | **PASS** |
| 2 CameraX pipeline + mapping | RGBA analysis, `RgbaFramePacker`, `TimestampSequencer`, `FaceFrameAnalyzer`, `CoordinateMapper.anchor` | packer, timestamps, front/back mapping, device-matrix regression | front 16.4 fps; rear camera bound and captured with a correctly placed Robot Cat; 10 front↔rear switches, every bind OK | **PASS** |
| 3 Accessories | `FaceGeometry`, `AccessoryPlacement` (now multi-part), `AccessoryRenderer`, `FaceEffectOverlayView` | geometry fixtures + new Pig/Robot Cat tests | Glasses, Cat Ears, Frog Hat (earlier session); Pig and Robot Cat live + photo (this session) | **PASS** |
| 4 Big Eyes | `WarpRegionFactory`, `FaceWarpCpu`, GLSL | warp tests | live 83/83 warped frames; photo APPLIED | **PASS** |
| 5 Big Mouth | same | mouth region tests | live 83/83; **photo Big Mouth on a real OPPO capture APPLIED (68 ms), lips enlarged, nose/chin intact** | **PASS** |
| 6 GPU live warp | `FaceWarpSurfaceProcessor`, `FaceWarpCameraEffect`, `LiveWarpPlanner`, `WarpShader` (now per-axis strength) | planner + CPU/shader equivalence tests | 16.4 fps 1 face (2.98–4.23 ms CPU/frame), 30 fps 3 faces (8.06 ms). GPU-failure fallback **BLOCKED** (no way to force a GL failure without a test hook) | **PASS** (live warp) / **BLOCKED** (fallback) |
| 7 Photo effects | `PhotoFaceEffectProcessor`; original kept unless APPLIED | all status paths incl. no-face/failure | Funny Face, Pig ×3, Big Eyes & Big Mouth ×4, Big Mouth, Robot Cat APPLIED; **no-face capture → NO_FACE, original kept**; Strip 3 and 2×2 → Editor; Editor → Result → Gallery saved with the effect | **PASS** |
| 8 Multi-face / hardening | `FaceTracker`, per-face regions, bounded queue | tracker + multi-face tests (incl. Funny Face isolation) | 3 faces (photos on a monitor) each with its own Robot Cat / Funny Face live and in a capture (`faces=3`); 10-min soak with Funny Face: 0 crashes, 16.4 fps, 99.8 % frames warped, PSS 237–287 MB with no trend | **PASS** (multi-face with face photos; two live people NOT TESTED) |
| Big Eyes & Big Mouth | below | 13 JVM tests + real-model instrumented loop | live 83/83 warped frames; 2×2 collage 4/4 APPLIED, eyes and mouth enlarged together | **PASS** |
| Reference image 1 → Funny Face | below | `ReferenceEffectsTest` + rendering test | live (83/83) and photo → Result → Gallery | **PASS** |
| Reference image 2 → Robot Cat | below | `ReferenceEffectsTest` + rendering test | live front, photo rear, 3 faces | **PASS** |
| Reference image 3 → Pig | below | `ReferenceEffectsTest` + rendering test | live, Strip 3 (3/3 APPLIED) | **PASS** |

## Effects from reference_images/ (2026-12-21)

The three files are JPEG (373×536, 335×597, 335×597). Each shows a different effect, so each has its own chip:

| Image | What it shows | Effect / chip | Kind |
|---|---|---|---|
| `images (1).jpg` | Caricature warp: both eyes enlarged and stretched sideways towards the temples, lips hugely enlarged and widened, rest of the face untouched | `FUNNY_FACE` "Mặt hài" | warp (GPU live, CPU photo) |
| `images (2).jpg` | Blue robot-cat hood around the head (hair visible inside), whitened face with the eyes uncovered, big black eye rings, red ball nose, 3 whiskers per side, nose-to-mouth line and mouth line | `ROBOT_CAT` "Mèo máy" | procedural overlay |
| `images (3).jpg` | Pink pig ears on the top corners of the head and a pink snout with two nostrils over the nose | `PIG` "Heo con" | artwork overlay (2 parts) |

**Funny Face.** Same machinery as Big Eyes & Big Mouth (3 regions per face, made disjoint by the shared `WarpRegionFactory.separate`), with two changes:
- `WarpRegion` got a per-axis strength (`strengthX` along the face's left-right axis, `strengthY` across). The old 6-argument constructor still means "isotropic", so Big Eyes / Big Mouth / Big Eyes & Big Mouth output is mathematically unchanged (`isotropicConstructor_matchesOriginalFormula`). Funny Face uses 0.6/0.42 for eyes and 0.6/0.5 for lips.
- Bigger regions: eye semi-axis up to 0.55 × inter-ocular distance, centre shifted 0.08 × IOD towards the temple (inner edge stays 0.03 IOD from the midline, so the eyes never meet); lips 1.3 × mouth width.
- Shader: `uParam` is now `vec4` (cos, sin, strengthX, strengthY), uploaded with `glUniform4fv`; `LiveWarpPlanner.PARAM_STRIDE = 4`. The CPU and the shader still implement the same formula (`funnyFace_shaderMatchesCpu`, `shaderCompositionMatchesCpu_forCombinedRegions`).
- First tuning (0.55 strength, smaller regions) was too mild on the real portrait; parameters were raised once after comparing with the reference.

**Robot Cat.** `RobotCatPainter` draws from the face's own landmarks every frame: hood = ellipse centred above the nose bridge reaching the chin, with the face oval (MediaPipe FACE_OVAL, upper half lifted to show the hair) cut out (even-odd path); face oval filled with 85 % white except the two eye contours (scaled ×1.35); eye rings, whiskers, mouth curve and philtrum in the face frame; radial-gradient red nose on landmark 1. `FaceGeometry` now carries `noseTip`, `upperLip`, ordered mouth corners and a reference to its (immutable) mesh. Geometry is split into a pure `Layout` (unit-tested), drawing into the renderer's Canvas.

**Pig.** `AccessoryPlacement` gained `Part` (GLASSES, CAT_EARS, FROG_HAT, PIG_EARS, PIG_SNOUT) so one effect can place several artworks from different landmarks: ears anchored above the forehead (1.85 face widths wide), snout on the nose tip moved 15 % towards the upper lip (0.5 face width). The per-effect API (`specFor/faceAnchor/targetWidth/assetToTarget(FaceEffect, …)`) is kept for single-artwork effects. New vectors `fx_pig_ears.xml`, `fx_pig_snout.xml`, rasterized once and cached like the existing ones.

**Not inferable / deliberately left out.** Image 1's lip colour is the person's lipstick, not an effect: no recolouring. Image 2 shows a yellow object above the hood, probably a propeller or bell, but it is cut off; it is not drawn. No character name or logo is used: the mask is a generic blue robot cat built from simple shapes.

**Automated tests.** `ReferenceEffectsTest` (17, pure geometry): classification and unique labels; Funny Face eyes + mouth simultaneously, anisotropy, exact per-axis magnification, roll/mirror, no fold-over (positive Jacobian on a grid), multi-face isolation, image-border safety, CPU = shader for 2 faces; per-axis strength preserved by transform/shrink; Pig parts, anchors, roll/scale/mirror; Robot Cat layout (nose, eye rings, hood around the oval and reaching the chin, hair opening, whiskers outwards, eye holes, rotation/scale). `ReferenceEffectsRenderingTest` (3, Robolectric NATIVE graphics, real Bitmap/Canvas through `PhotoFaceEffectProcessor`): pig snout and ears per face, Robot Cat red nose / blue hood / white cheek / uncovered iris / untouched neck, Funny Face changes all 6 regions of 2 faces and nothing outside. Existing tests changed only for the new layout: the effect count assertion 7 → 10 and the shader-mirror helper / shader-source assertion in `CombinedFaceEffectTest` now follow the vec4 parameter layout. No assertion was removed.

**Instrumented.** `photoProcessor_appliesEveryEffectWithoutTouchingOriginal` (real model, real portrait) now also writes each result to the app cache (`cache/fx_test/<EFFECT>.jpg`) for visual comparison. All 9 effects APPLIED, 57–301 ms.

## New effect: Big Eyes & Big Mouth (`FaceEffect.BIG_EYES_MOUTH`)

**What it does.** For every detected face it enlarges the left eye, the right eye and the mouth **in the same pass**, using the same landmark-derived regions and strengths as Big Eyes (0.35) and Big Mouth (0.38).

**How** (reuses the existing pipeline; no parallel renderer):
- `FaceEffect`: new value, chip label "Mắt & miệng to", `isWarp()` true. Chips come from `FaceEffect.values()`, so it appears automatically next to the existing effects, which are unchanged.
- `WarpRegionFactory.combined()`: eye + eye + mouth regions, made **pairwise disjoint**. If the mouth ellipse would reach an eye ellipse (wide-open mouth, tilt, squashed face), the mouth shrinks by ×0.9 steps first, then the eyes; a region that still cannot be separated is dropped, never allowed to overlap.
- `WarpRegion.contains / overlaps / withRadiusScale`: conservative ellipse overlap test (centre containment + 96 sampled boundary points on a 3 % inflated ellipse + bounding-circle early-out).
- Single pass: every region is the identity on its border and samples the unmodified source, so disjoint regions never overwrite each other. This is true both in `FaceWarpCpu` (photo) and the shader (live).
- GPU: `WarpShader.MAX_REGIONS` 6 → 9 (3 faces × 3). `LiveWarpPlanner` is all-or-nothing per face (never eyes without mouth when the budget runs out).
- Photo / collage / editor: `PhotoFaceEffectProcessor` dispatches on `isWarp()`, so no change was needed.
- (2026-12-21, later) The shared shrink logic moved into `WarpRegionFactory.separate`, also used by Funny Face.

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

The `PhotoFaceEffectProcessorTest` warp loop now includes the combined effect (new bitmap, original unchanged, corners untouched). The instrumented `photoProcessor_appliesEveryEffectWithoutTouchingOriginal` iterates `FaceEffect.values()` and so covers it on a real portrait, and was run on the device on 2026-12-21 (APPLIED, 105 ms).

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

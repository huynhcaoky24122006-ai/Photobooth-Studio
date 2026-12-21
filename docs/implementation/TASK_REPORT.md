# Task 1–8 report and traceability

Statuses: PASS / PARTIAL / BLOCKED / FAIL / NOT RUN. Device = OPPO CPH2521, Android 16 (see DEVICE_TEST_REPORT.md).

| Task | Implementation | Automated tests | Device evidence | Status |
|---|---|---|---|---|
| 1 Face Landmarker foundation | `FaceLandmarkerConfig`, `EngineStateMachine`, `FaceLandmarkerEngine` (private model buffer, CPU, numFaces 3) | config/state/failure path (JVM); 6 real-model instrumented tests | real inference 478 landmarks; K1 crash root-caused and fixed; 10/10 cold starts | **PASS** |
| 2 CameraX pipeline + mapping | RGBA analysis, `RgbaFramePacker`, `TimestampSequencer`, `FaceFrameAnalyzer` (1 in flight, close in finally), `CoordinateMapper` + anchor | packer (tight/padded/short row/offset/invalid), timestamps, front/back mapping, device-matrix regression | 16.4 fps analysis, 0 stale; K8 mapping bug found and fixed on device. Back camera **NOT RUN** | **PARTIAL** (back camera / switch not verified) |
| 3 Accessories | `FaceGeometry`, `AccessoryPlacement`, `AccessoryRenderer`, `FaceEffectOverlayView` | geometry fixtures, tilt, mirror, scale | Glasses, Cat Ears, Frog Hat placed correctly, follow movement and tilt; face loss handled | **PASS** (front camera) |
| 4 Big Eyes | `WarpRegionFactory`, `FaceWarpCpu`, GLSL warp | region/clamp/monotonic/no-overlap/CPU warp | live warp 72–80/83 frames, photo APPLIED | **PASS** |
| 5 Big Mouth | same | mouth region, chin limit, open/closed | live 83/83 frames, local to the mouth | **PASS** (live); photo Big Mouth on device **NOT RUN** (JVM + instrumented only) |
| 6 GPU live warp | `FaceWarpSurfaceProcessor`, `FaceWarpCameraEffect`, `LiveWarpPlanner` | planner staleness/capacity | 16.4 fps, 2.3–3.0 ms CPU/frame; GPU fallback path not exercised | **PARTIAL** (fallback + repeated init/release on device not measured) |
| 7 Photo effects | `PhotoFaceEffectProcessor`, capture on `photoExecutor`, original kept unless APPLIED | all status paths, original untouched, collage, PNG | BIG_EYES ×2 and GLASSES APPLIED → Editor. No-face capture, collages, export **NOT RUN** | **PARTIAL** |
| 8 Multi-face / hardening | `FaceTracker`, per-face regions, bounded queue | id stability, no mixing, occlusion, multi-face planner | `tracks=2` seen; controlled multi-face check, long session **NOT RUN** | **PARTIAL** |

## Defects found on device and fixed today

| ID | Defect | Root cause | Fix | Verified |
|---|---|---|---|---|
| K1 | SIGBUS when creating the photo model | concurrent creation via `setModelAssetPath` (shared read from the APK) | private direct buffer per engine | reproduced 4/4 before, 0 after; 18/18 tests; 10/10 cold starts |
| K8 | accessories invisible, live warp off | CameraX `getSensorToBufferTransformMatrix` translation wrong with output rotation | anchor crop centre → target centre | all 5 effects visible and correct on a real face |

## Files changed today

- `face/FaceLandmarkerEngine.java`: retains the model buffer; comments corrected (root cause, no asset path)
- `face/CoordinateMapper.java`: `anchor(...)`
- `face/FaceFrame.java`: `bufferToTarget` anchors the crop centre
- `face/LiveWarpPlanner.java`, `face/gpu/FaceWarpSurfaceProcessor.java`: planner uses the output size and the same mapping
- `CameraActivity.java`: rate-limited `map:` diagnostic log (debug)
- Tests: `CoordinateMapperTest` (+2), `FacePipelineUnitTest` (new signature), `FaceLandmarkerRealModelInstrumentedTest` (+2)

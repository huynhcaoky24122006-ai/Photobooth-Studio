# Progress (Task 1–8 rebuild + Big Eyes & Big Mouth + reference-image effects)

Last update: 2026-12-21, about 15:00 (UTC+7).

## Git state (verified locally with `git rev-parse HEAD` / `git status`)

| Item | Value |
|---|---|
| Branch | `rebuild/face-effects-task-1-8` |
| HEAD | `946de5d` "Rebuild" (`946de5d909aec7faf23844819dbc064f3b454ee2`), on top of `f798cf7` (the rebuild commit named in the brief is no longer HEAD) |
| Modified (uncommitted) | `FaceEffect`, `WarpRegion`, `WarpRegionFactory`, `LiveWarpPlanner`, `gpu/WarpShader`, `gpu/FaceWarpSurfaceProcessor`, `FaceGeometry`, `FaceLandmarkIndex`, `AccessoryPlacement`, `AccessoryRenderer`; tests `CombinedFaceEffectTest`, `FaceLandmarkerRealModelInstrumentedTest`; these docs |
| New (untracked) | `RobotCatPainter.java`, `res/drawable/fx_pig_ears.xml`, `fx_pig_snout.xml`, `ReferenceEffectsTest.java`, `ReferenceEffectsRenderingTest.java`. `reference_images/` was added by the owner |
| Not touched by Claude | `.idea/misc.xml` (IDE) |
| Commits / pushes by Claude | none |

## Last gate (final source, clean build)

`.\gradlew.bat clean testDebugUnitTest assembleDebug lintDebug assembleDebugAndroidTest --continue` → **BUILD SUCCESSFUL**
- Unit tests **147/147** (16 classes, 0 failures), 20 new (`ReferenceEffectsTest` 17, `ReferenceEffectsRenderingTest` 3)
- Lint **0 errors**, 398 warnings (+1 `VectorRaster` for the new pig-ears vector, see K16)
- `app-debug.apk` 151,390,405 B; test APK 1,595,358 B
- Instrumented (real model, on the OPPO): **6/6 PASS**

## Done this session

1. Inspected the three reference images: three different effects (TASK_REPORT.md §Effects from reference_images).
2. **Funny Face** (image 1): per-axis warp strength in `WarpRegion` + shader (vec4 params), regions from `WarpRegionFactory`, shared shrink logic with Big Eyes & Big Mouth.
3. **Robot Cat** (image 2): `RobotCatPainter`, procedural from face oval / eye contours / nose / mouth landmarks.
4. **Pig** (image 3): multi-part accessories (`AccessoryPlacement.Part`), ears + snout vectors.
5. Big Eyes & Big Mouth (from the previous session) verified on the device.
6. Device session (DEVICE_TEST_REPORT.md §G): all new effects live and in photos; Strip 3, 2×2, Editor → Result → Gallery, photo Big Mouth, no-face capture, rear camera, 10 front/rear switches, pause/resume, multi-face (face photos), 10-min soak.

## Remaining

- Two **live** people (only photos of faces on a monitor were available).
- GPU failure fallback: BLOCKED (no test hook).
- Rotation / activity re-creation: NOT TESTED.
- APK size decision (K2): unchanged; recommendation in TASK_REPORT.md.

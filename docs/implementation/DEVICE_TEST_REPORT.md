# Device test report

| Item | Value |
|---|---|
| Device serial | `26ae34af` (all commands used `adb -s 26ae34af`) |
| Model | OPPO CPH2521, Adreno 730 GPU, 4 KB pages |
| Android | 16 (SDK 36), build `CPH2521_16.0.5.1601(EX01)` |
| APK | `app/build/outputs/apk/debug/app-debug.apk`, debug variant, installed with `adb install -r` (never uninstalled; app data and login kept) |
| Test APK | `app-debug-androidTest.apk`, run with `am instrument` (not `connectedAndroidTest`, which uninstalls the app) |
| Date | 2026-12-21, 11:25–12:21 (UTC+7) |
| Camera | front camera (app default); a real person in front of it |

Status legend: PASS = verified on this device with the evidence given; PARTIAL; FAIL; NOT RUN.

## A. Model / engine (Task 1, K1)

| Check | Result | Evidence |
|---|---|---|
| IMAGE model on a real portrait: 1 face, 478 landmarks, plausible geometry | **PASS** | instrumented `imageMode_detectsOneRealFaceWith478Landmarks` |
| LIVE_STREAM model returns a result for a submitted frame | **PASS** | `liveMode_returnsResultForSubmittedFrame` |
| LIVE + IMAGE created concurrently (the K1 crash scenario), 10 rounds | **PASS** | `liveAndImageEnginesInitializeConcurrently`; suite of 6 tests × 3 runs = 18/18, 0 native crashes |
| Model buffer valid after forced GC | **PASS** | `modelBufferSurvivesGarbageCollection` |
| Photo processor applies every effect to the real portrait without changing the original | **PASS** | `photoProcessor_appliesEveryEffectWithoutTouchingOriginal` |
| Root cause of K1 reproduced and fix discriminated | **PASS** | asset path concurrent: 4/4 runs failed (2 × SIGBUS BUS_ADRERR, 2 × "Unable to read the file in zip archive"); private buffer concurrent: 4/4 passed, 60/60 rounds |
| 10 cold starts of the camera screen in the app | **PASS** | each: IMAGE ready 156–202 ms, LIVE ready 222–296 ms, `Camera bound (front=true, gpuEffect=true)`, 0 failures, 0 crashes |

## B. Live effects with a real face (Tasks 2–6)

| Effect | Placement | Tracking / stability | Result | Evidence |
|---|---|---|---|---|
| Glasses | lenses on both eyes, bridge on nose, follows roll | followed movement over ~10 s (left eye view-x 142…523); stayed on the eyes for near and far faces | **PASS** (after fix K8) | screenshots e_glasses3, gl_t6; `eyesView` log |
| Cat Ears | on top of head, band tilts with the head (~10° roll) | held with a hand partly covering the chin | **PASS** | cat3 |
| Frog Hat | on the head, brim at hairline, head width | — | **PASS** | frog4 |
| Big Eyes (GPU) | eyes visibly enlarged; local | `warpFrames=72–80/83` at 16.4 fps, 2.75–2.88 ms CPU/frame | **PASS** | frog2 screenshot, FaceFx-Perf |
| Big Mouth (GPU) | mouth enlarged; nose, eyes and chin undistorted | `warpFrames=83/83`, 16.4 fps, 2.56–2.76 ms CPU/frame | **PASS** | mouth2, FaceFx-Perf |
| Face lost (full profile) | effects disappear, no crash | — | **PASS** | cat4 |
| Face very close to camera | ears/hat partly outside the preview (expected) | — | info | gl_t4 |

Before fix K8, **all accessory effects failed on the device** (nothing drawn) and the live warp never engaged (`warpFrames=0`). Both were fixed and retested, with the results above.

## C. Performance (one face, front camera, 1080×1080 output)

| Metric | Value |
|---|---|
| Analysis | 16.4 frames/s submitted and answered, dropped 0–5 per 5 s, stale 0 |
| Inference (LIVE_STREAM, CPU) | avg 30–45 ms (88 ms in one 5 s window during an app transition) |
| GPU preview | 16.4–16.5 fps (camera-limited in this light), 2.3–3.0 ms CPU per frame |
| Memory (PSS during preview + effects) | 241.7 MB total, native heap 104.8 MB, graphics 6.2 MB |
| Model init | IMAGE 156–202 ms, LIVE 222–296 ms |

A prolonged-session memory trend has **NOT RUN** (single snapshot only).

## D. Capture with effects (Task 7)

| Check | Result | Evidence |
|---|---|---|
| Capture with Big Eyes → Editor | **PASS** | `Photo effect BIG_EYES: APPLIED, faces=1, 224 ms` and `… 86 ms`; Editor shows the photo, orientation correct |
| Capture with Glasses → Editor | **PASS** | `Photo effect GLASSES: APPLIED, faces=1, 51 ms`; glasses on the eyes in the captured photo |
| Capture with effect but no face → original kept | **NOT RUN** on device (a face stayed in view during the 40 s wait). Covered by JVM test `noFace_returnsNoBitmapSoOriginalIsUsed` |
| Effect failure → original kept, no crash | JVM only (`detectorFailure_isCaughtAndOriginalUntouched`); not reproducible on device on demand |
| 2×2 / Strip 3 collage with effects | **NOT RUN** |
| Editor → Result → save to gallery | **NOT RUN** |
| Back camera, camera switch | **NOT RUN** |
| Multi-face placement | PARTIAL: `tracks=2` logged with two people; no controlled screenshot of both faces carrying an effect yet |

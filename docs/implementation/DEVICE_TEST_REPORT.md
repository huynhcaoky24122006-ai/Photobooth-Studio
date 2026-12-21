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

Status legend: PASS (tested on this device and passed), FAIL, BLOCKED, NOT TESTED. Sections A–D were run on 2026-12-21 11:25–12:21 with the build that is now HEAD `f798cf7` (before the combined effect).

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

A prolonged-session memory trend is **NOT TESTED** (single snapshot only).

## D. Capture with effects (Task 7)

| Check | Result | Evidence |
|---|---|---|
| Capture with Big Eyes → Editor | **PASS** | `Photo effect BIG_EYES: APPLIED, faces=1, 224 ms` and `… 86 ms`; Editor shows the photo, orientation correct |
| Capture with Glasses → Editor | **PASS** | `Photo effect GLASSES: APPLIED, faces=1, 51 ms`; glasses on the eyes in the captured photo |
| Capture with effect but no face → original kept | **NOT TESTED** (a face stayed in view during the 40 s wait). JVM test `noFace_returnsNoBitmapSoOriginalIsUsed` only |
| Effect failure → original kept, no crash | JVM only (`detectorFailure_isCaughtAndOriginalUntouched`); not reproducible on device on demand |
| 2×2 / Strip 3 collage with effects | **NOT TESTED** |
| Editor → Result → save to gallery | **NOT TESTED** |
| Back camera, camera switch | **NOT TESTED** |
| Multi-face placement | **NOT TESTED** as a controlled test (`tracks=2` was logged once with two people; no screenshot of both faces carrying an effect) |

## E. Pending tests for the current build (combined effect) — all NOT TESTED

The phone was not connected while the combined effect was implemented (`adb devices` empty). Nothing below has been run.

| # | Test | Status |
|---|---|---|
| E1 | Install current debug APK (`adb -s 26ae34af install -r`) | NOT TESTED |
| E2 | Real-model instrumented suite incl. combined effect on the portrait (6 tests) | NOT TESTED |
| E3 | Live Big Eyes & Big Mouth on one face (eyes + mouth enlarged at once, `warpFrames`) | NOT TESTED |
| E4 | Photo Big Mouth (several expressions) | NOT TESTED |
| E5 | Photo Big Eyes & Big Mouth | NOT TESTED |
| E6 | Capture with no face (original kept, Editor/Gallery OK) | NOT TESTED |
| E7 | Two real people, combined effect on both, move/swap positions | NOT TESTED |
| E8 | Back camera, switch front↔back ×5 | NOT TESTED |
| E9 | Strip 3 and 2×2 with effects → Editor → Result → Gallery | NOT TESTED |
| E10 | 10-minute soak (memory, threads, fps, crashes) | NOT TESTED |
| E11 | Lifecycle: home/resume, leave and reopen camera ×5, rotate | NOT TESTED |
| E12 | GPU fallback | BLOCKED (cannot force GPU failure without adding a test hook) |

## F. Checklist for the owner (in order, about 30 minutes)

1. Plug in the phone, unlock it, keep the screen on. Tap **Install** when ColorOS asks.
2. Tell Claude "phone ready". Claude installs both APKs and runs E2 (no interaction needed).
3. Open the Camera screen (front camera) with **one person** in frame. Claude switches effects and takes screenshots (E3). Then 3 captures: Big Mouth with mouth closed, Big Mouth with a big smile, Big Eyes & Big Mouth (E4, E5).
4. **Point the camera at a wall** (no face) for one capture with an effect on (E6).
5. **Two people** in frame, side by side, then swap places (E7).
6. Claude taps the switch-camera button: point the **back camera** at a face, then switch back and forth 5 times (E8).
7. Choose **Strip 3**, take the 3 shots with Big Eyes & Big Mouth on, then Editor → Xong → Result → save to the gallery. Repeat with **2×2** (E9). Open the Gallery and check the image.
8. Leave the phone on the Camera screen with a face in view (or propped up) for **10 minutes** while Claude runs the soak script (E10).
9. Press Home, reopen the app, leave and reopen the camera a few times, rotate the phone once (E11).

Soak command (Claude runs it):
`bash <scratchpad>/soak.sh 10 <scratchpad>/soak` → memory CSV every 30 s, FaceFx-Perf log, crash buffer.

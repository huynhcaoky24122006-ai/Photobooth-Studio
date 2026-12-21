# Baseline report (before any source change)

Date: 2026-12-21. Host: Windows 11 Home, PowerShell 5.1 / Git Bash.

## Repository state at start

| Item | Value |
|---|---|
| Branch | `rebuild/face-effects-task-1-8` (created from the same commit as `main`, `origin/main` and `TuanKiet-CoGangTimCaiMoiDuHay`) |
| HEAD | `bc26012` Merge pull request #25 from huynhcaoky24122006-ai/HKy_fixUI |
| Working tree | clean except for the untracked `.claude/`, `CLAUDE.md`, `Photobooth_Studio_Task_1-8_Full_Rebuild_Plan.md` |
| Safety copies (kept untouched) | `stash@{0}` "On feature/min-sdk-28: Backup before Face Effects Task 1-8 rebuild" (its untracked parent holds the older `docs/implementation/*.md`); branch `backup/feature-min-sdk-28-pre-rebuild-20261221` |
| `docs/` | did not exist |

## Toolchain

| Component | Version (from wrapper / catalog / `gradlew --version`) |
|---|---|
| Gradle | 9.6.0 (wrapper) |
| Daemon JDK | Temurin 25.0.2 |
| AGP | 9.3.3 |
| compileSdk / targetSdk | 37 / 37 |
| minSdk at baseline | **24** (rebuild raises it to 28, as required by MediaPipe tasks-vision 1.5.0's AAR manifest and the `feature/min-sdk-28` rule) |
| Java source level | 11 |
| CameraX | 1.4.2 |
| ML Kit face detection | 16.1.7 (only face library at baseline; MediaPipe was absent) |
| Firebase BoM | 34.19.0 |
| JUnit | 4.13.2 |

## Baseline commands

| Command | Exit | Result |
|---|---|---|
| `git status --short --branch` | 0 | as above |
| `.\gradlew.bat testDebugUnitTest assembleDebug lintDebug --continue` | 0 | 1 m 40 s |
| unit tests | — | **49 tests, 7 classes, 0 failures** |
| `assembleDebug` | — | `app/build/outputs/apk/debug/app-debug.apk`, 55.6 MB |
| `lintDebug` | — | **0 errors, 392 warnings** |

No failure was environmental. Compilation and tests were green before any change.

## Face features at baseline (from source)

- `CameraActivity` bound `Preview + ImageCapture + ImageAnalysis` (default YUV format) with `FaceAnalyzer` (ML Kit), which produced **bounding boxes only**.
- `FaceOverlayView.update(List<Rect>, w, h)` drew boxes and a framing hint, with a hand-made front-camera mirror and no use of CameraX transforms.
- There were no landmarks, no MediaPipe, no accessories, no warp effects, no GPU pipeline and no photo effects. Tasks 1–8 had to be built from scratch on this branch. An earlier attempt exists only in the stash/backup and was not reused blindly (see AUDIT_REPORT.md).

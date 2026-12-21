# Progress (Task 1–8 rebuild + Big Eyes & Big Mouth)

Last update: 2026-12-21.

## Git state (verified locally)

| Item | Value |
|---|---|
| Branch | `rebuild/face-effects-task-1-8` |
| HEAD | `f798cf7` "Rebuild" (`f798cf709f309b4ad0300421ed7b92b97c70bba8`), on `origin/rebuild/face-effects-task-1-8` (pushed by the owner) |
| Uncommitted on top of HEAD | combined effect: `FaceEffect`, `WarpRegion`, `WarpRegionFactory`, `LiveWarpPlanner`, `gpu/WarpShader`; tests `CombinedFaceEffectTest`, `gpu/WarpShaderAccess`, `PhotoFaceEffectProcessorTest`; these docs. `.idea/misc.xml` is modified by the IDE (not touched by Claude) |
| Commits / pushes by Claude | none |

## Last gate (after the combined effect)

`.\gradlew.bat clean testDebugUnitTest assembleDebug lintDebug assembleDebugAndroidTest --continue` → **exit 0**
- Unit tests **127/127** (0 failures), including 13 new in `CombinedFaceEffectTest`
- Lint **0 errors**, 397 warnings (unchanged)
- `app/build/outputs/apk/debug/app-debug.apk` 151,372,236 B; test APK 1,594,470 B
- `assembleRelease` (measurement only, config unchanged): `app-release-unsigned.apk` 144,103,808 B

## Done this session (no device)

1. **Big Eyes & Big Mouth** (`BIG_EYES_MOUTH`, chip "Mắt & miệng to"). Live GPU, photo CPU, collage and editor all use the same `isWarp()` + `WarpRegionFactory` path, so no new pipeline. Details in TASK_REPORT.md.
2. APK size measured per ABI, with a recommendation (TASK_REPORT.md §Task 8 APK).
3. Lifecycle code review (no blocking release on the main thread; engines closed on their own executors).
4. Soak script prepared (`soak.sh` in the session scratchpad; commands in DEVICE_TEST_REPORT.md).

## Waiting for the device

The phone was not connected during this session (`adb devices` empty). The combined effect and the build above are **not installed or tested on the phone yet**. The ordered checklist is in DEVICE_TEST_REPORT.md §F.

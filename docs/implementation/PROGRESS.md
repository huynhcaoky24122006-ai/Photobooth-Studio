# Progress (Task 1–8 rebuild)

Last update: 2026-12-21 12:25. Branch `rebuild/face-effects-task-1-8`, HEAD `bc26012`. **Nothing committed or pushed.** Note: some new files appear staged in the index (not done by Claude, probably the IDE); the index was left untouched.

## Last gate

`.\gradlew.bat clean testDebugUnitTest assembleDebug lintDebug assembleDebugAndroidTest --continue` → **exit 0**, 2 m 39 s
- Unit tests **114/114** (49 baseline + 65 new)
- Lint **0 errors**, 397 warnings (baseline 392)
- `app-debug.apk` 151,372,236 B (debug)

## Today's fixes (verified on OPPO CPH2521)

1. **K1 photo-model SIGBUS.** Root cause reproduced: concurrent creation via `setModelAssetPath`. Fix: private direct model buffer per engine. 18/18 on-device tests, 10/10 cold starts, 0 crashes.
2. **K8 face mapped off the preview** (accessories invisible, live warp never engaged). The CameraX sensor→buffer translation is wrong with output rotation enabled. Fix: anchor the crop-rect centre to the target centre. All 5 effects now verified live with a real person.

## Status by task

See TASK_REPORT.md.

## Still to do on device (needs a person at the phone)

- Capture with an effect while **no face** is in view (original must be kept)
- Two faces at once, each with its own effect (controlled screenshot)
- 2×2 and Strip 3 collage with effects → Editor → Result → save to gallery
- Back camera and camera switch
- Long session (10+ min) memory trend

## Commands

```
adb -s 26ae34af install -r app\build\outputs\apk\debug\app-debug.apk
adb -s 26ae34af install -r -t app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk
adb -s 26ae34af shell am instrument -w -e class com.example.photoboothstudio.FaceLandmarkerRealModelInstrumentedTest com.example.photoboothstudio.test/androidx.test.runner.AndroidJUnitRunner
```
Never use `connectedAndroidTest` (it uninstalls the app).

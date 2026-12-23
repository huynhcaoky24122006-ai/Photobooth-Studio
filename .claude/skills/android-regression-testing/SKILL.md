---
name: android-regression-testing
description: Regression test plan for Photobooth Studio before declaring work done — automated gates plus a manual/adb device checklist for camera, face effects, capture→collage→editor→result, stickers/frames, export, and Firebase-adjacent flows. Use after any change to camera, effects, editor, export, or shared utils, and when reporting PASS/PARTIAL status.
---

# Android Regression Testing

## Status vocabulary (use in reports)
PASS = implemented **and** verified with evidence · PARTIAL = fixed but not fully verified (e.g. no device) · BLOCKED = environment/access · FAIL = still broken. Without a device, camera/ML/GPU behaviour is at most PARTIAL.

## 1. Automated gates (always)
```powershell
.\gradlew.bat clean testDebugUnitTest assembleDebug lintDebug
git status --short; git diff --stat
```
Report: tests run/failed, lint errors/warnings vs baseline (0 / ≈412), APK path, files changed. Never commit/push unless asked.

## 2. Device checks (when `adb devices` lists a device)
```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb logcat -c; adb logcat -s CameraActivity FlmCameraAnalyzer FaceLandmarkerHelper PhotoFaceEffectProcessor GpuFaceWarpSurfaceProcessor CameraUtils AndroidRuntime
```
Camera & effects
- [ ] Open camera (back, front per Settings default), switch lens, rotate device
- [ ] Each effect NONE/GLASSES/CAT_EARS/FROG_HAT/BIG_EYES/BIG_MOUTH on 0, 1, 2–3 faces
- [ ] Face hint text updates; overlay aligned on both lenses
Capture flow
- [ ] Countdown 3s/5s; layouts 1x1, 2x2, strip3 → correct shot count & order in collage
- [ ] Capture with each effect ≠ NONE completes and opens Editor (no "recycled bitmap" crash)
- [ ] Home/back mid-countdown and mid-collage → no crash, no Editor popping up later
Editor/Result
- [ ] Frame apply, sticker add/move/scale/rotate/delete, filter
- [ ] Export → Result shows image; save to gallery works; QR/print screens open
Other
- [ ] Guest vs member flows; shop balance live update still works (Firebase untouched)
- [ ] No `AndroidRuntime` FATAL in logcat

## 3. Evidence to keep
Command outputs (counts, BUILD lines), logcat excerpts for failures, which checks were not run and why.

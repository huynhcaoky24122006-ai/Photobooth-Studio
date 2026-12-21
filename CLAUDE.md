# Photobooth Studio — Claude notes

Android photobooth app. **Java only** (Java 11 source level; no Kotlin, no OpenCV), single Gradle module `:app`,
Firebase backend (Node.js Cloud Functions in `functions/`, rules in `firestore.rules` / `storage.rules`).

## Project facts (all branches)
- `minSdk 28` (required by MediaPipe tasks-vision 1.5.0), compile/target SDK 37, AGP 9.3.3, Gradle 9.6 wrapper (daemon JDK 25).
- Camera: CameraX 1.4.2 (Preview + ImageCapture + ImageAnalysis RGBA_8888, `CameraEffect` for the GPU warp).
- Faces: MediaPipe Face Landmarker (`app/src/main/assets/face_landmarker.task`, 478 landmarks, up to 3 faces) in
  `features/camera/face` (+ `face/gpu`). ML Kit face detection is only a box fallback when the engine fails.
- Packages: `features/{auth,camera,editor,export,member,rewards,shop,settings,admin}`, `data/{local(Room),remote,repository,mapper}`,
  `dialogs`, `models`, `utils`. UI uses the `ds_*` design system (`values/ds_*.xml`, `DS.*` styles, `utils/SystemBars`).
- Design and status docs: `docs/implementation/` (ARCHITECTURE, PROGRESS, TASK_REPORT, DEVICE_TEST_REPORT, KNOWN_ISSUES).
- Historical plans, reports and logs live outside the repo in `D:\Photobooth-Studio-Archive\`.

## Rules
- Never commit, push, reset, rebase, clean, stash or switch branches unless asked. Never overwrite uncommitted user work.
- Don't bump dependency versions unless a failure is proven to come from them. Keep `minSdk 28`.
- No secrets in code, logs or docs (API keys, service accounts, passwords, OTPs, user emails). Cloud Functions read
  credentials from Firebase Secret Manager (`defineSecret`), e.g. `GMAIL_USER` / `GMAIL_APP_PASSWORD`.
- Never deploy Cloud Functions or rules, or change Firebase production config, without explicit authorization.
- Don't delete tests/assertions, suppress lint, or stub production code to get green.
- Keep `app/google-services.json`, `face_landmarker.task`, the rules files and referenced resources. Frame/sticker
  drawables are resolved by name at runtime (`getIdentifier`), so lint's "unused" warning on them is wrong.
- On a device, always use the explicit serial (`adb -s <serial>`); never uninstall the app or clear its data.
- Report status as PASS / PARTIAL / BLOCKED / FAIL with evidence. Camera/ML/GPU behaviour without a device is at most PARTIAL.

## Verify
```powershell
.\gradlew.bat clean testDebugUnitTest assembleDebug lintDebug
```
Baseline: all unit tests green (147), lint 0 errors (~374 warnings). Robolectric tests need `@Config(sdk = 28)` on JDK 25.

## Skills (`.claude/skills/`, load on demand)
`photobooth-architecture` (start here) · `android-java-engineering` · `camerax-lifecycle` · `mediapipe-face-landmarker` · `bitmap-image-processing` · `firebase-android` · `gradle-junit-robolectric` · `android-regression-testing`

# Photobooth Studio — Claude notes

Android app, **Java only** (no Kotlin, no OpenCV), single module `:app`, Firebase backend in `functions/`.
Branch `feature/min-sdk-28`: keep `minSdk 28`. Don't bump dependency versions unless a failure is proven to come from them.

## Rules
- Never commit, push, reset, or overwrite uncommitted user work unless asked.
- No secrets (API keys, service accounts, OTPs, user emails) in code or logs.
- Don't delete tests/assertions, suppress lint, or stub production code to get green.
- Report status as PASS / PARTIAL / BLOCKED / FAIL with evidence; camera/ML/GPU behaviour without a device is at most PARTIAL.

## Verify
```powershell
.\gradlew.bat clean testDebugUnitTest assembleDebug lintDebug
```
Baseline: all unit tests green, lint 0 errors / ~412 warnings.

## Skills (`.claude/skills/`, load on demand)
`photobooth-architecture` (start here) · `android-java-engineering` · `camerax-lifecycle` · `mediapipe-face-landmarker` · `bitmap-image-processing` · `firebase-android` · `gradle-junit-robolectric` · `android-regression-testing`

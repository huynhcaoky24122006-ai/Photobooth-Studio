---
name: gradle-junit-robolectric
description: Build and unit-test toolchain for Photobooth Studio — Gradle 9.6 wrapper (daemon JDK 25), AGP 9.3.3, version catalog, JUnit 4.13.2, Robolectric 4.17 (incl. GraphicsMode NATIVE), lint, and how to diagnose test/classloader failures. Use when running/fixing builds, writing unit tests, or touching build.gradle.kts / libs.versions.toml.
---

# Gradle, JUnit & Robolectric

## Toolchain (verified 2026-12-21)
Gradle wrapper **9.6.0**, daemon JVM **25** (`gradle/gradle-daemon-jvm.properties`), AGP **9.3.3**, compileSdk 37, Java source/target 11, JUnit **4.13.2**, Robolectric **4.17**, `testOptions.unitTests { isReturnDefaultValues = true; isIncludeAndroidResources = true }`.
Do not change Gradle/AGP/Robolectric versions unless a failure is proven to come from them.

## Commands (PowerShell, repo root)
```powershell
.\gradlew.bat --version
.\gradlew.bat compileDebugJavaWithJavac
.\gradlew.bat testDebugUnitTest [--tests "*ClassName"]
.\gradlew.bat lintDebug          # report: app/build/reports/lint-results-debug.html/.sarif
.\gradlew.bat assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
.\gradlew.bat clean testDebugUnitTest assembleDebug lintDebug
```
Results: `app/build/test-results/testDebugUnitTest/*.xml`. Redirect long logs to a file (create the folder first) and grep `FAILED|error:|Lint found|BUILD`.

## Writing tests
- Pure Java logic (geometry, smoothers, mappers) → plain JUnit, no runner.
- Anything touching `android.*` (Bitmap, Matrix, Color, Context) → `@RunWith(RobolectricTestRunner.class)` + `@Config(sdk = 28)`.
- Real pixels/Canvas/Matrix math → add `@GraphicsMode(GraphicsMode.Mode.NATIVE)` (works on this Windows box). Legacy mode does not rasterize Canvas draws.
- Context: `RuntimeEnvironment.getApplication()`.
- MediaPipe native libs don't load in the JVM → good for testing "not ready" fallbacks; real detection needs `androidTest` on a device.
- Fake `ImageProxy`/`PlaneProxy` with small classes (see `FaceFrameConverterEdgeCaseTest`); no Mockito dependency exists — don't add one casually.
- Prove a regression test: temporarily revert the fix, see it fail, restore.

## Diagnosing failures
- `NoClassDefFoundError`/`ClassNotFoundException` in `SandboxClassLoader`/ASM `ClassReader` → JDK class-file version newer than Robolectric's ASM supports: check daemon/test JVM (`--version`), Robolectric version, `jvmToolchain`. (Not reproducible on the current stack.)
- "restricted method" warnings on JDK 22+ are warnings, not failures.
- Lint `RestrictedApi` errors fail `lintDebug` — fix with public APIs, never `@SuppressLint` or `abortOnError false`.
- Never delete tests/assertions or `@Ignore` to get green.

## Checklist
- [ ] New logic has a test that fails without the fix
- [ ] Full suite green (count ≥ previous; 187 as of 2026-12-21)
- [ ] `lintDebug` 0 errors, warnings not increased

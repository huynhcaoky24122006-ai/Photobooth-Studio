---
name: android-java-engineering
description: Java-only Android engineering rules for Photobooth Studio (Java 11 language level, minSdk 28, targetSdk/compileSdk 37). Use when writing or refactoring any Java code in app/, handling threads/executors/lifecycle, exceptions, or choosing Android/Java APIs.
---

# Android Java Engineering (Photobooth Studio)

## Hard constraints
- **Java only** (no Kotlin files, no Kotlin-only APIs such as `awaitInstance`, coroutines, KTX). No OpenCV.
- `compileOptions` = Java 11 (`app/build.gradle.kts`). minSdk **28** on `feature/min-sdk-28`, compile/target 37.
- Never bump dependency versions as a side effect of a fix. Versions live in `gradle/libs.versions.toml` + Firebase BoM in `app/build.gradle.kts`.

## Java 11 language level: allowed / forbidden
| OK | NOT allowed (compile error at source 11) |
|---|---|
| lambdas, method refs, `var` (locals) | `record`, `sealed`, switch expressions `->`, text blocks `"""` |
| `try-with-resources`, multi-catch `catch (A \| B e)` | pattern matching `instanceof X x` |
| `java.util.Optional`, streams (API 24+), `java.time` (API 26+, OK at minSdk 28) | `List.toList()` (Java 16), `String.strip()` is fine (11) |
No core-library desugaring is configured; do not add it unless asked.

## Threading rules
- UI/View access only on main thread. Post back with `runOnUiThread` / `ContextCompat.getMainExecutor(ctx)`.
- Long work (decode, MediaPipe detect, collage, file IO) on a dedicated `ExecutorService` (CameraActivity: `cameraExecutor`, `photoProcessingExecutor`).
- Fields written on a background thread and read on UI → `volatile` (or confine to one thread).
- After `onDestroy`, executors are shut down: `execute()` throws `RejectedExecutionException` → catch it in callbacks that can arrive late (CameraX capture callbacks, MediaPipe listeners).
- Release resources created on executor X **on executor X** (single-thread executor guarantees it runs after the init task).
- Uncaught exception in an `ExecutorService` task or `HandlerThread` (e.g. GL thread) **kills the app** — catch at the task boundary and report.

## Exceptions
- Catch `Exception | OutOfMemoryError` around bitmap-heavy optional features (effects), fall back to the original result.
- Native-library failures are `LinkageError` (`UnsatisfiedLinkError`, `NoClassDefFoundError`) — `catch (Exception e)` does NOT catch them.
- Never swallow silently: `Log.e(TAG, msg, e)`; never log secrets/tokens/emails.

## Lifecycle checklist for Activities touching camera/ML
- Guard UI callbacks with `if (destroyed || isFinishing()) return;` (a `volatile boolean destroyed` set first in `onDestroy`).
- Long sequences (multi-shot capture) carry a session id; stale callbacks compare it and drop/recycle their result.
- Do not rebind CameraX mid-capture; defer (`pendingRebind`).

## Common mistakes
- Using `Activity` as long-lived context in helpers → use `getApplicationContext()`.
- Toasts/dialogs from background threads.
- Comparing `Bitmap` identity after a transform that may return the same instance (see `bitmap-image-processing`).
- `@SuppressLint` / disabling lint to silence `RestrictedApi` — find the public API instead.

## Done checklist
- [ ] Compiles at Java 11 (`.\gradlew.bat compileDebugJavaWithJavac`)
- [ ] No new lint **errors** (`lintDebug`; baseline ≈412 warnings)
- [ ] Unit tests for new pure logic (`gradle-junit-robolectric` skill)
- [ ] Regression checklist (`android-regression-testing` skill)

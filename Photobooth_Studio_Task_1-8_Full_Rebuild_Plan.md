# PHOTOBOOTH STUDIO --- MASTER IMPLEMENTATION PLAN

## Complete rebuild of Face Effects & AI: Task 1--8

**Repository:** `huynhcaoky24122006-ai/Photobooth-Studio`\
**Working directory:** `D:\Photobooth-Studio`\
**Expected branch:** `feature/min-sdk-28` (verify before doing
anything)\
**Platform:** Android\
**Implementation language:** Java only\
**Minimum SDK:** 28\
**Scope:** Audit, redesign, rebuild, integrate, test and deliver Tasks
1--8\
**Important:** This document is the execution contract. Follow it from
top to bottom.

------------------------------------------------------------------------

# 0. Mission and non-negotiable rules

The current Face Effects & AI implementation has experienced repeated
defects and regressions. Do not continue blindly patching symptoms.
Reassess the existing implementation, identify root causes, redesign the
pipeline where justified, and rebuild Tasks 1--8 in dependency order.

"Rebuild from the beginning" means **rebuild the Task 1--8
implementation in a controlled, reviewable way**. It does **not** mean
deleting or resetting the Android project, erasing user work, or
rewriting unrelated features.

## Mandatory constraints

1.  Keep the project Java-only. Do not introduce Kotlin.
2.  Keep `minSdk 28`, unless the project owner explicitly approves a
    change.
3.  Do not introduce OpenCV.
4.  Preserve existing application features outside the approved Task
    1--8 scope.
5.  Do not fabricate Face Mesh landmarks, detections, benchmark results,
    test results, device results, or success claims.
6.  Do not substitute face bounding boxes for facial landmarks when a
    task requires actual landmarks.
7.  Do not disable tests, remove assertions, weaken validation, or add
    fake production fallbacks merely to obtain a green build.
8.  Preserve original captured photos. A face-detection or effect
    failure must not silently discard a photo or block the ordinary
    capture/save flow.
9.  Do not make broad dependency upgrades without demonstrating
    compatibility and necessity.
10. Do not commit, push, create tags, change branches, or rewrite Git
    history. The owner handles Git operations.
11. Never run destructive commands such as `git reset --hard`,
    `git clean -fd`, bulk `git restore`, or mass deletion of project
    files.
12. Do not overwrite or discard uncommitted work. Inspect and preserve
    it.
13. Never claim a task is complete merely because source code was
    written or compilation succeeded.
14. If a required external dependency, model asset, device, permission,
    or service is unavailable, report the limitation precisely and
    continue with independent work.
15. Use official documentation and the versions actually used by this
    repository. Verify API signatures rather than guessing.

## Definition of done

A task is complete only when: - Its requirements have been traced to
actual implementation. - Its code is integrated with the existing app. -
Relevant tests exist and pass, or an explicit blocker is documented. -
The relevant build/check commands have been run. - Regressions in
connected flows have been checked. - Evidence is included in the final
report.

Use these statuses: - **PASS** --- implemented and verified with
relevant evidence. - **PARTIAL** --- some implementation exists, but
acceptance evidence or requirements remain incomplete. - **BLOCKED** ---
cannot be verified or completed because of a clearly stated
external/environmental blocker. - **FAIL** --- known defect or
acceptance criterion not met. - **NOT RUN** --- check has not been
executed. Never relabel this as PASS.

------------------------------------------------------------------------

# 1. Phase 0 --- Repository safety and project discovery

Before changing any file:

1.  Confirm the current directory and repository root.
2.  Record:
    -   Current branch.
    -   Current `HEAD` commit.
    -   `git status --short --branch`.
    -   `git diff`.
    -   `git diff --cached`.
    -   Untracked files.
3.  Identify which changes are already present and which are
    uncommitted. Treat all existing changes as user-owned until proven
    otherwise.
4.  Do not stash, reset, clean, checkout another branch, or overwrite
    files without explicit approval.
5.  Read project-level instructions and documentation, including any
    existing:
    -   `CLAUDE.md`
    -   `AGENTS.md`
    -   `README.md`
    -   `PROJECT_DOCUMENTATION.md`
    -   Task specifications and implementation notes
    -   `.claude/skills/` and other installed skill locations
6.  Inspect the complete Android project structure and identify:
    -   Gradle wrapper version.
    -   Android Gradle Plugin version.
    -   Gradle runtime JDK (`gradlew --version`).
    -   Java source/target compatibility.
    -   `compileSdk`, `targetSdk`, `minSdk`.
    -   CameraX versions.
    -   MediaPipe Tasks Vision version.
    -   Model asset location and packaging.
    -   Test frameworks and versions, including JUnit and Robolectric if
        present.
    -   Existing render/GPU implementation and dependencies.
7.  Identify the actual Activity, Fragment, helper, analyzer, overlay,
    processor, editor and export classes. Do not assume class or method
    names from this document.
8.  Read the original Task 1--8 specifications available in the
    repository and compare them with this document. If a more
    authoritative original specification exists, preserve its exact
    functional requirements and document any conflict before
    implementation.
9.  Produce a concise discovery report before modifying code.

**Stop condition:** If the working tree contains changes that cannot
safely be distinguished from the current agent's work, do not overwrite
them. Explain the risk and ask the owner for direction.

------------------------------------------------------------------------

# 2. Phase 1 --- Baseline: capture the current state before repair

Run and record the baseline before changing implementation.

At minimum, attempt the following on Windows PowerShell:

``` powershell
git status --short --branch
git log -1 --oneline
git diff --stat
.\gradlew.bat --version
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
.\gradlew.bat lintDebug
```

Run commands individually if one failure prevents later commands. Do not
stop collecting independent evidence after one command fails.

For every command, record: - Exact command. - Exit code. - Relevant
output. - Whether it failed before or after any source compilation. -
Whether the failure appears environmental, dependency-related,
test-related, compile-related, or application-related.

Do not change code before the baseline has been recorded, except for a
necessary read-only diagnostic.

## Baseline investigation targets

Investigate known risk areas without assuming they are still present:

-   Robolectric/ASM/JDK incompatibility and `NoClassDefFoundError`
    during unit tests.
-   CameraX `ImageAnalysis` output format versus MediaPipe input
    requirements.
-   `YUV_420_888` being passed to an API requiring `RGBA_8888`.
-   RGBA conversion correctness for `rowStride`, `pixelStride`, buffer
    position/limit and crop rectangle.
-   Camera rotation, preview mirroring and front/back camera coordinate
    mapping.
-   `ImageProxy` closure and analyzer lifecycle.
-   Duplicate face-result/overlay processing.
-   Executor shutdown, callbacks after Activity destruction and resource
    leaks.
-   Face effect capture failure or loss of original photos.
-   Bitmap recycling/ownership errors.
-   Collage, frame, sticker, Editor and export regressions.
-   Missing or incorrectly passed Intent extras/metadata.
-   EGL/OpenGL context and thread lifecycle, if a GPU renderer exists.

The above are investigation leads, not statements that the current code
is defective. Confirm each against current source and logs.

Deliverable for this phase: `docs/implementation/BASELINE_REPORT.md` (or
an equivalent existing documentation location). Do not overwrite an
existing file without preserving its contents.

------------------------------------------------------------------------

# 3. Phase 2 --- Audit and root-cause analysis

Audit the existing Task 1--8 implementation end-to-end. Trace actual
code paths, not just filenames or comments.

For each task: 1. List the relevant classes and methods. 2. Describe the
actual data flow. 3. Identify defects with evidence: stack traces,
incorrect API contracts, lifecycle violations, invalid coordinate
transforms, failed tests or reproducible behavior. 4. Separate confirmed
defects from hypotheses. 5. Explain the root cause, not just the visible
symptom. 6. Identify dependencies on other tasks. 7. Identify existing
functionality that must remain unchanged. 8. Propose the smallest sound
architectural correction. A larger rewrite is acceptable only when the
audit demonstrates that incremental repair is unsafe or more complex.

Create: - `docs/implementation/AUDIT_REPORT.md` -
`docs/implementation/KNOWN_ISSUES.md` - A task-to-class/method
traceability matrix.

Do not start a broad rewrite until the audit and architecture proposal
are complete. The agent may fix a clear, isolated blocker discovered
during baseline only if the change is necessary to enable reliable
testing; document it separately.

------------------------------------------------------------------------

# 4. Phase 3 --- Architecture design

Design and document the complete pipeline before implementation.

Expected conceptual flow:

``` text
CameraX Preview / ImageAnalysis
          |
          v
Frame validation and conversion
          |
          v
MediaPipe Face Landmarker
          |
          v
Timestamped face / landmark result
          |
          +-------------------------------+
          |                               |
          v                               v
Landmark-based accessory geometry     Face warp geometry
          |                               |
          +---------------+---------------+
                          |
                          v
                  Preview renderer
                          |
                          v
                    Camera preview

Captured original photo
          |
          v
Photo orientation / mirror normalization
          |
          v
Photo-specific face detection / landmarks
          |
          v
Accessory and/or warp processing
          |
          v
Safe processed output (original retained)
          |
          v
Existing collage / frame / sticker / editor / export flow
```

The final architecture must be adapted to the actual project. Do not
create duplicate pipelines or abstractions without a concrete need.

## Architecture requirements

-   Separate camera frame acquisition, pixel conversion, inference,
    landmark geometry, rendering and photo processing.
-   Define thread ownership and lifecycle for every long-lived
    component.
-   Define image/buffer ownership explicitly.
-   Define timestamp and stale-result handling.
-   Define coordinate spaces and transformations explicitly:
    -   Sensor/image coordinates.
    -   Rotated image coordinates.
    -   Preview coordinates.
    -   Mirrored preview coordinates.
    -   Captured-photo coordinates.
    -   Overlay/render coordinates.
-   Define error and fallback behavior.
-   Keep UI rendering on the appropriate thread.
-   Keep expensive inference and image processing off the main thread.
-   Avoid unbounded queues and stale frames.
-   Keep the original photo immutable.
-   Document CPU/GPU boundaries and synchronization.
-   Preserve the ordinary camera path when Face Effects is disabled or
    unavailable.

Create `docs/implementation/ARCHITECTURE.md` and a Mermaid
data-flow/lifecycle diagram if useful.

------------------------------------------------------------------------

# 5. Phase 4 --- Rebuild Tasks 1--8 in dependency order

Implement in order. Do not begin dependent tasks until their
prerequisites have a working implementation and appropriate tests.

## Task 1 --- MediaPipe Face Landmarker foundation

Goal: reliable real facial landmark inference on Android Java.

Requirements: - Verify the MediaPipe Tasks Vision version and Android
compatibility against the repository's Gradle/JDK/minSdk
configuration. - Verify the model file, license/source, asset packaging
and runtime loading. - Configure Face Landmarker options explicitly,
including running mode and face count. - Provide clear initialization,
ready, error and close states. - Do not run inference on the main
thread. - Handle missing/corrupt model, initialization failure, invalid
image and disposed lifecycle. - Avoid retaining Activity references
unnecessarily. - Do not fabricate landmarks or return hardcoded
detections.

Acceptance: - Tests cover configuration validation and state transitions
where practical. - Real model initialization is verified on a supported
runtime/device. - Actual inference produces valid results for a real
test image/frame. - Failure states are surfaced and do not crash
unrelated camera features.

## Task 2 --- CameraX frame pipeline and landmark mapping

Goal: correctly pass camera frames into MediaPipe and map landmarks to
the preview.

Requirements: - Verify CameraX `ImageAnalysis` output format and
MediaPipe input contract. - Never pass `YUV_420_888` directly to an API
that requires `RGBA_8888`. - If conversion is required, correctly handle
`rowStride`, `pixelStride`, `cropRect`, buffer position/limit and
dimensions. - Handle rotation metadata and front/back camera
mirroring. - Define who owns and closes each `ImageProxy`; close exactly
once on every path. - Use bounded frame processing/backpressure. - Use
valid monotonic timestamps as required by the selected MediaPipe running
mode. - Stop analysis and suppress callbacks after lifecycle disposal. -
Do not let camera analysis block the preview/main thread.

Acceptance: - Unit tests cover tightly packed RGBA, padded rows, buffer
offsets/limits, invalid frames and rotation/mapping. - Test coordinate
transforms for front and back cameras. - Verify ImageProxy closure on
success and all error paths. - Verify preview remains responsive under
inference load.

## Task 3 --- Landmark-based accessory overlays

Goal: glasses, cat ears and frog hat follow the face using actual
landmarks.

Requirements: - Derive anchors, scale, rotation and position from
appropriate facial landmarks. - Do not use only a face bounding box for
placement. - Handle head tilt, face size, face movement, missing face
and invalid landmarks. - Handle front/back camera mirroring. - Separate
detection data from drawing/rendering. - Avoid drawing the same result
twice. - Cache/decode overlay assets efficiently; do not decode every
frame.

Acceptance: - Geometry unit tests use deterministic landmark fixtures. -
Verify all supported accessories on a real preview. - Verify stable
placement while moving and tilting the head. - No crash when the face
disappears or landmarks are incomplete.

## Task 4 --- Big Eyes effect

Goal: local eye-region deformation driven by facial landmarks.

Requirements: - Identify eye regions using the actual Face Landmarker
topology/version in use. - Use bounded local deformation; do not distort
the whole face or frame. - Expose safe intensity/radius parameters. -
Handle invalid or incomplete landmarks and multiple faces. - Avoid
cumulative deformation across frames; each frame must be derived from
its own source image.

Acceptance: - Unit tests cover geometry and parameter boundaries. -
Verify effect at different face angles and sizes. - Disabling the effect
returns to an unmodified frame.

## Task 5 --- Big Mouth effect

Goal: local mouth-region deformation driven by facial landmarks.

Requirements: - Identify mouth contour/anchors using the actual model
topology. - Restrict deformation to the intended region. - Preserve
unrelated regions such as nose, chin and background as much as the
algorithm allows. - Expose safe parameters and clamp extreme values. -
Handle open/closed mouth, head tilt, missing landmarks and multiple
faces. - Do not use fixed screen coordinates.

Acceptance: - Unit tests cover mouth geometry and parameter
boundaries. - Verify with different expressions and face angles. -
Repeated enable/disable does not accumulate distortion or leak bitmaps.

## Task 6 --- GPU live face-warp pipeline

Goal: efficient live face deformation using a GPU path when justified
and supported.

Requirements: - Audit the existing renderer before choosing or replacing
EGL/OpenGL ES components. - Do not rewrite a working renderer without
evidence. - Separate inference from rendering. - Define synchronization
of landmarks and frames by timestamp. - Manage EGL context, surface,
shader/program, texture and thread affinity correctly. - Handle surface
creation, resize, pause/resume, camera switch and release. - Avoid
blocking the main thread. - Provide a safe fallback or disable
unsupported effects if GPU initialization fails. - Measure actual
performance; do not claim realtime without measurements.

Acceptance: - Repeated renderer initialization/release does not crash or
leak. - Preview remains responsive when effects are enabled/disabled. -
Record device, Android version, resolution, FPS/frame time, dropped
frames and memory observations. - Clearly document any unsupported
device or fallback behavior.

## Task 7 --- Apply effects to captured photos

Goal: apply selected effects to still photos without breaking capture,
collage or export.

Requirements: - Use a still-photo processing path or share pure geometry
logic without relying on the preview lifecycle. - Recompute/use
landmarks in the captured photo's coordinate space. Do not blindly reuse
preview coordinates. - Normalize image orientation/mirroring
deliberately. - Preserve the original captured bitmap/file unchanged. -
Integrate with the actual existing capture → captured shots → collage →
cache → Editor → Result → export path, after tracing real classes and
methods. - If detection/effect processing fails, keep and continue with
the original photo. - Correctly manage bitmap ownership, recycling,
cache files, URI and Intent extras. - Do not block UI while processing
photos.

Acceptance: - Test no-face, one-face, effect-disabled, successful effect
and processing-failure paths. - Verify multi-shot and supported collage
layouts. - Verify exported image opens and has correct
dimensions/orientation. - Manually verify capture → editor → result →
save on a real device when available.

## Task 8 --- Multi-face, performance and end-to-end hardening

Goal: reliable multiple-face handling and full regression verification.

Requirements: - Verify the model's actual face-count capability and
configure limits appropriately. - Keep each face's landmarks, accessory
geometry and warp data independent. - Handle faces
appearing/disappearing, detection order changes, occlusion and tracking
interruption. - Bound queues and workload. - Measure CPU/GPU use,
memory, FPS, dropped frames and latency under one-face and multi-face
conditions. - Test long-running camera sessions. - Regression-test
camera startup/stop, camera switch, orientation, countdown, capture,
collage, frame, sticker, editor, result and export. - Regression-test
affected Firebase/auth/profile flows only if changes touch them.

Acceptance: - Multi-face tests demonstrate that data is not mixed
between faces. - No crash or sustained memory growth in a prolonged
test. - Benchmark results include device and test conditions. - All
checks have explicit PASS/PARTIAL/BLOCKED/FAIL/NOT RUN statuses.

------------------------------------------------------------------------

# 6. Phase 5 --- Regression testing

Regression testing is mandatory. Face Effects must not damage existing
Photobooth Studio functionality.

At minimum, verify:

## Camera

-   Camera permission granted/denied.
-   Camera starts and stops.
-   Front/back camera switching.
-   Orientation changes.
-   Preview mirror behavior.
-   Countdown behavior.
-   Face Effects on/off.
-   Camera continues to work when Face Landmarker is unavailable.

## Capture and composition

-   Single capture.
-   Multiple captures.
-   Captured shot ordering.
-   Supported collage layouts.
-   Frame alignment and rendering.
-   Sticker placement, scaling, rotation and deletion if these are
    existing supported features.
-   No loss of original image when an effect fails.

## Editor and export

-   Editor receives the correct image and metadata.
-   Result screen receives the correct output.
-   Export/save succeeds.
-   Output orientation, dimensions and image format are correct.
-   No stale cache or invalid URI/Intent extras.

## App stability

-   Navigate away from and back to camera.
-   Pause/resume app.
-   Repeatedly enable/disable effects.
-   Repeated camera switching.
-   Long camera session.
-   No duplicate listeners, callbacks or overlays.
-   No leaked ImageProxy, bitmap, executor or EGL resource.

Record exact steps and results. If a physical device is unavailable,
mark device checks BLOCKED or NOT RUN; do not infer them from
emulator/build results.

------------------------------------------------------------------------

# 7. Phase 6 --- Build, test and release verification

Run the appropriate checks after implementation. Use the repository's
actual Gradle tasks; do not assume a task exists without checking.

Suggested PowerShell commands:

``` powershell
.\gradlew.bat --version
.\gradlew.bat testDebugUnitTest
.\gradlew.bat lintDebug
.\gradlew.bat assembleDebug
```

Run the full sequence as appropriate:

``` powershell
.\gradlew.bat clean testDebugUnitTest lintDebug assembleDebug
```

If one command fails: - Capture the full relevant stack trace. -
Identify whether the failure is caused by source code, test code,
dependency incompatibility, JDK/Gradle environment or missing external
resources. - Fix the root cause where in scope. - Re-run the affected
test and then the relevant regression suite. - Do not hide failures or
report a partial run as a full pass.

## APK delivery

-   Identify the actual generated APK path from Gradle
    output/filesystem.
-   Confirm file exists and record its size and build variant.
-   Do not invent a path.
-   If installation/device testing is possible, record device model,
    Android version and test result.
-   Do not claim that the APK was tested on a physical device unless it
    actually was.

------------------------------------------------------------------------

# 8. Skills, documentation and tool usage

Before implementation: 1. Inspect available Claude Code Skills and
project-local skills. 2. Read the relevant skill instructions before
claiming to use them. 3. Prefer skills relevant to Android Java,
CameraX, MediaPipe, image processing, Gradle, testing and code review.
4. Use official Android Developers, Google AI Edge/MediaPipe, Firebase
and Gradle documentation. 5. Verify documentation against dependency
versions actually present in the repository. 6. Do not install a large
set of unrelated MCP servers/plugins. 7. Do not request GitHub, Firebase
or other external account permissions unless a specific task genuinely
requires them. 8. Keep project instructions concise. Put detailed
procedures in focused files under `docs/implementation/` or reusable
project Skills. 9. Do not copy huge documentation pages into context;
extract only relevant API contracts and version-specific details.

If the Android CLI or a documented skill-install command is unavailable,
do not invent a command. Report that it is unavailable and continue
using official documentation and repository inspection.

------------------------------------------------------------------------

# 9. Execution discipline and progress reporting

Work autonomously through the phases, but do not skip safety gates.

After each major milestone, update: -
`docs/implementation/PROGRESS.md` - Relevant task report/checklist -
Known issues and blockers

For each task, record: - What changed. - Why it changed. - Files
changed. - Tests added/updated. - Commands run and exit codes. -
Remaining defects. - Regression impact. - Status.

Do not stop after writing a plan. Once baseline, audit and architecture
are documented, proceed to implement Task 1 through Task 8 in dependency
order, provided no safety stop condition is triggered.

If context or session quota is running low: 1. Finish the current atomic
change. 2. Ensure files are saved. 3. Update `PROGRESS.md` with exact
current state and next steps. 4. Record the last successful test and the
next command to run. 5. Stop cleanly without leaving half-written files.
6. Do not repeat the entire audit in the next session; resume from the
progress report.

------------------------------------------------------------------------

# 10. Final deliverables

At completion, provide:

1.  `BASELINE_REPORT.md`
2.  `AUDIT_REPORT.md`
3.  `ARCHITECTURE.md`
4.  `PROGRESS.md`
5.  Task 1--8 implementation and test traceability report.
6.  Known issues and limitations.
7.  Exact list of modified/added/deleted files with reasons.
8.  Gradle/JDK/dependency versions relevant to the implementation.
9.  Exact commands executed and exit codes.
10. Unit test, lint and build results.
11. APK path and build variant, if successfully generated.
12. Physical-device test report, or an explicit statement that device
    testing was not performed.
13. Git branch, HEAD and final working-tree status.

Do not commit or push. Leave all changes available for the owner to
review.

------------------------------------------------------------------------

# 11. Master instruction to Claude Code

You are the senior Android engineer responsible for completing this
project. Follow this document as the execution contract.

**Do not merely provide recommendations or another plan. Execute the
work.**

Start with Phase 0 and Phase 1. Protect the working tree and establish
the baseline. Then complete the audit and architecture design. After
that, rebuild and integrate Task 1--8 in dependency order, run
regression tests, build the Debug APK and prepare the final report.

Make decisions autonomously when the repository evidence is sufficient.
When multiple implementation options exist, choose the simplest reliable
option compatible with the current project and document the reason. Ask
the owner only when a decision is destructive, irreversible, requires
external authorization, changes product behavior beyond the stated
scope, or cannot be resolved from repository evidence.

Never sacrifice correctness, existing features, user changes or truthful
test reporting to finish faster.

**Final success means the integrated application works and the evidence
supports that conclusion---not merely that the code looks complete.**

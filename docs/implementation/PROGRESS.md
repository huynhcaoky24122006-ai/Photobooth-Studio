# Progress (Task 1–8 rebuild + Big Eyes & Big Mouth + reference-image effects)

Last update: 2026-12-21, about 15:45 (UTC+7). UI/UX redesign section added at the end.

## Git state (verified locally with `git rev-parse HEAD` / `git status`)

| Item | Value |
|---|---|
| Branch | `rebuild/face-effects-task-1-8` |
| HEAD | `946de5d` "Rebuild" (`946de5d909aec7faf23844819dbc064f3b454ee2`), on top of `f798cf7` (the rebuild commit named in the brief is no longer HEAD) |
| Modified (uncommitted) | `FaceEffect`, `WarpRegion`, `WarpRegionFactory`, `LiveWarpPlanner`, `gpu/WarpShader`, `gpu/FaceWarpSurfaceProcessor`, `FaceGeometry`, `FaceLandmarkIndex`, `AccessoryPlacement`, `AccessoryRenderer`; tests `CombinedFaceEffectTest`, `FaceLandmarkerRealModelInstrumentedTest`; these docs |
| New (untracked) | `RobotCatPainter.java`, `res/drawable/fx_pig_ears.xml`, `fx_pig_snout.xml`, `ReferenceEffectsTest.java`, `ReferenceEffectsRenderingTest.java`. `reference_images/` was added by the owner |
| Not touched by Claude | `.idea/misc.xml` (IDE) |
| Commits / pushes by Claude | none |

## Last gate (final source, clean build)

`.\gradlew.bat clean testDebugUnitTest assembleDebug lintDebug assembleDebugAndroidTest --continue` → **BUILD SUCCESSFUL**
- Unit tests **147/147** (16 classes, 0 failures), 20 new (`ReferenceEffectsTest` 17, `ReferenceEffectsRenderingTest` 3)
- Lint **0 errors**, 398 warnings (+1 `VectorRaster` for the new pig-ears vector, see K16)
- `app-debug.apk` 151,390,405 B; test APK 1,595,358 B
- Instrumented (real model, on the OPPO): **6/6 PASS**

## Done this session

1. Inspected the three reference images: three different effects (TASK_REPORT.md §Effects from reference_images).
2. **Funny Face** (image 1): per-axis warp strength in `WarpRegion` + shader (vec4 params), regions from `WarpRegionFactory`, shared shrink logic with Big Eyes & Big Mouth.
3. **Robot Cat** (image 2): `RobotCatPainter`, procedural from face oval / eye contours / nose / mouth landmarks.
4. **Pig** (image 3): multi-part accessories (`AccessoryPlacement.Part`), ears + snout vectors.
5. Big Eyes & Big Mouth (from the previous session) verified on the device.
6. Device session (DEVICE_TEST_REPORT.md §G): all new effects live and in photos; Strip 3, 2×2, Editor → Result → Gallery, photo Big Mouth, no-face capture, rear camera, 10 front/rear switches, pause/resume, multi-face (face photos), 10-min soak.

## Remaining

- Two **live** people (only photos of faces on a monitor were available).
- GPU failure fallback: BLOCKED (no test hook).
- Rotation / activity re-creation: NOT TESTED.
- APK size decision (K2): unchanged; recommendation in TASK_REPORT.md.


## UI/UX redesign (P1 → P4), 2026-12-21 15:15–15:45

Design system (one source for every screen): `values/ds_colors.xml`, `ds_dimens.xml`, `ds_styles.xml`, `color/ds_*`, `drawable/ds_*`.
Theme maps it onto Material 3 (`colorPrimary` teal, `colorSecondary` coral, paper background, flat default card).
Legacy tokens in `colors.xml` (`cream`, `coral_pink`, `purple_primary`, `gray_*`, `dialog_surface` and others) now point at design-system values, so older screens match.
`utils/SystemBars` pins light or dark system-bar icons per screen, independent of the phone's dark mode.

| Priority | Changes | Device check (OPPO CPH2521) |
|---|---|---|
| P1 Camera + effects | Dark full-bleed stage; glass top bar (back, layout segment 1 ô/2x2/Strip 3, 3s/5s timer); floating face-hint pill; bottom sheet with category tabs (Tất cả / Phụ kiện / Biến hình) that filter, a round-thumbnail effect carousel (`EffectPickerAdapter`, `item_effect.xml`, new `ic_fx_*` icons) with coral ring, press scale, centring scroll and settings-aware haptics; ring shutter; flip button with rotation; effect-name toast; countdown pop animation; capture flash. Accessories get a baked soft contact shadow (`AccessoryRenderer.withSoftShadow`). Big Eyes / Big Mouth strength 0.35/0.38 → 0.42/0.45 | PASS: Funny Face, Pig (with shadow), Robot Cat live; countdown disables controls; capture → Editor → Result; Strip 3 + Combined, all 3 shots with the effect |
| P2 Home + nav | Shared `view_bottom_nav.xml` (included in main + 3 legacy layouts): pill indicator from selected state, coral camera action, fade between tabs | PASS: tab switching, status-bar icons readable in system dark mode |
| P3 Profile + Shop | Profile: identity header, teal wallet card (coins + check-in), stats card, featured card, settings row, quiet logout. Shop: title + coin pill, design-system chips, resource cards (paper tile, badges, coin price, coral / tonal CTA); also used by the Gallery inventory tabs | PASS (visual) |
| P4 Gallery / Editor / Result / dialogs | Gallery title + segmented tabs, rounded tiles, empty-state card; Editor chips and tabs; Result card fits the photo/strip with primary + secondary buttons; alert/loading dialogs restyled (no default card stroke) | PASS (visual): Gallery 3 tabs, Editor, Result 1 ô and Strip 3, unlock dialog |

Gate after the redesign: `clean testDebugUnitTest assembleDebug lintDebug` → BUILD SUCCESSFUL, **147/147** tests, lint **0 errors / 364 warnings** (was 398).
Not re-run after the redesign: the instrumented real-model test (face pipeline code unchanged except the two strength constants and the accessory shadow).
Not visually inspected: Settings, Daily check-in, Featured, Photo detail, the shop detail bottom sheet, auth screens. They inherit the theme and token changes but have no layout pass.

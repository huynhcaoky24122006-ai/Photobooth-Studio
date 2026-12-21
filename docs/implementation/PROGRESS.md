# Progress (Task 1–8 rebuild + Big Eyes & Big Mouth + reference-image effects)

Last update: 2026-12-21, about 15:45 (UTC+7). UI/UX redesign section added at the end.

## Git state (commit map, checked with `git log` on 2026-12-21 16:30)

The work is committed and pushed by the owner on branch `rebuild/face-effects-task-1-8`. Claude made no commits or pushes. Earlier versions of this table described uncommitted work that no longer exists; the old text is kept in the external archive (`D:\Photobooth-Studio-Archive\2026-12-21_cleanup\snapshot-before-edit\`).

| Commit | Content |
|---|---|
| `bc26012` | Baseline (merge of PR #25), branch point of the rebuild |
| `f798cf7` | Task 1–8 rebuild: MediaPipe engine, CameraX analysis, accessories, warps, GPU preview, photo effects, tests, docs |
| `946de5d` | Combined Big Eyes & Big Mouth effect |
| `238f096` | Reference-image effects (Funny Face, Robot Cat, Pig) and their tests |
| `fd2e75c` | UI/UX redesign (Material 3 design system) |
| `9ca72db` | Asset quality pass: launcher icon `ic_launcher_snap`, coin/calendar vectors, welcome background, Daily check-in insets |

Any change after `9ca72db` (project cleanup, Secret Manager for the OTP mailer) is described in the last section.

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


## Asset quality + launcher icon, 2026-12-21 15:50–16:05

- **Launcher icon** (was the template Android robot): new `@mipmap/ic_launcher_snap` / `ic_launcher_snap_round`, generated from `res/drawable/logo.png`, which is unchanged (git blob `93cf9ff`).
  - Adaptive (`mipmap-anydpi-v26/ic_launcher_snap*.xml`): background `@color/launcher_cream` (#F3EAD5); foreground `mipmap-*/ic_launcher_snap_foreground.png` with the logo at 60dp in the 108dp layer, inside the 66dp safe zone; monochrome `ic_launcher_snap_monochrome.png` from the logo alpha.
  - Legacy: `mipmap-{mdpi..xxxhdpi}/ic_launcher_snap.png` (cream rounded square) and `ic_launcher_snap_round.png` (cream circle), 48–192 px.
  - Manifest `android:icon` / `android:roundIcon` now point at these. The old `ic_launcher*` webp and drawables are kept.
- **Coins:** `img_coin.png` (31×25 pixel art, shown at up to 64dp) is replaced in layouts by the vector `ic_coin.xml`, a redraw with the same composition. The shop price dot `ds_coin_dot` uses the same palette.
- **Calendar:** `img_calendar.png` is replaced in layouts by the vector `ic_calendar.xml`. The original PNGs are kept.
- **Welcome background:** `bg_welcome.png` was stretched as a view background (522×838 onto about 1240×2772, distorted). It is now an ImageView, fit to width and top-aligned, on a matching cream (#F3ECD1).
- **Daily check-in:** the header overlapped the status bar (no inset handling). It now pads for the system bars.
- **Gate:** `clean testDebugUnitTest assembleDebug lintDebug` → 147/147 tests, lint 0 errors / 374 warnings. The extra warnings are the kept originals and old launcher resources now reported as unused.
- **OPPO CPH2521:** launcher icon checked on the home screen (cream background, centred, unclipped, sharp). Coins and calendar checked on Profile, Shop and Daily check-in. Shop frames, stickers and detail sheet render. The welcome layout was checked in an offscreen render, not on the device, because the account was not signed out.


## Project cleanup + secret removal, 2026-12-21 16:20–16:45

- Moved to `D:\Photobooth-Studio-Archive\2026-12-21_cleanup\` (SHA-256 verified, second copy under `backup-original-paths\`; see `MANIFEST.md` there):
  - the executed Task 1–8 plan;
  - `PROJECT_DOCUMENTATION.md`, superseded by the new README;
  - `firestore-debug.log`;
  - `functions.rar`, an October snapshot of `functions/`;
  - `functions/index_additions.txt` and `functions/README.txt`, already merged;
  - `AUDIT_REPORT.md`, `BASELINE_REPORT.md` and `DEVICE_LOGCAT.txt`, historical.
- The pre-edit versions of README, CLAUDE.md and the remaining reports are kept in `snapshot-before-edit\`.
- `functions/index.js` now uses Secret Manager (`defineSecret`) for the Gmail sender, and the transporter is created lazily inside `sendOtpEmail`. Nothing was deployed; see K23.
- Rewritten: README.md (actual Java/MediaPipe stack) and CLAUDE.md (branch-independent rules). The stale "uncommitted / HEAD 946de5d" lines in the reports were replaced by the commit map above.
- Gate: `testDebugUnitTest assembleDebug`, see the final report.

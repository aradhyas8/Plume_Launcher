# Split MainActivity: refactor plan

> **Archived:** completed plan; kept for history in `design/archive/`.
> **Status: complete (2026-12-11).** S0–S6 are merged to `main`; the last S6 commit is `5511aa7c`. `MainActivity.kt` went from 8,315 to 1,429 lines. See Final status at the end. After this plan, the S7 audit (#355) and S8 component independence (#357) are merged. Follow-on theme engine v2 implementation and physical TV acceptance are complete under the approved criteria (2026-12-15); see `design/theme-engine-v2-baseline.md` §8.5–8.7.

> **For agentic workers:** use superpowers:executing-plans or superpowers:subagent-driven-development. Each step is one branch and one PR off `main`. Steps use checkboxes.

**Goal:** Split the 8,315-line `MainActivity.kt` into feature folders, with no change in behaviour, look, preferences or performance.

**Architecture:** Feature packages under `dev.plume`. Data code moves into plain classes and functions with no Views. View code moves into classes that own their own views and state. `MainActivity` keeps the lifecycle, the receivers, key dispatch and the wiring between features.

**Tech stack:** Kotlin, native Android Views, `org.json`, JUnit 4 (tests only). No new dependencies.

**Baseline:** `main` at `3d702abb`. All line numbers below refer to that commit.

## Global constraints

- Behaviour, look, text, animations and timing stay identical. Each PR moves code; it does not redesign code.
- Zero runtime dependencies. `tools/pr-rules.sh` must pass.
- Classes named in the manifest stay in package `dev.plume` with their current names: `MainActivity`, `LauncherEntry`, `HomeOverride`, `MediaListener`, `InputActivity`, `ApkProvider`, `GalleryDream`, `GalleryPreview`, `IslandAlarm`, `Updated`. The system stores some of these names; for example, the TV saves `dev.plume/.HomeOverride` as an enabled accessibility service. A rename turns Home off for every user after the update.
- Preference keys, the `home` prefs file, file paths and the `SettingsTransfer` format (`version: 1`) do not change.
- minSdk 26 and targetSdk 36 do not change.
- No new interfaces, base classes, dependency injection, event buses or "manager" layers. A class exists only when it owns state or views.
- APK size grows by no more than 2 KB per PR and 6 KB in total, against the S0 baseline.
- Build and verify after every step. No public release per step: steps merge to `main`, and the next normal release ships them.
- The 1,500-line size for `MainActivity` is a guideline, not a requirement.

## Architecture rules

1. **Entry points stay at the root.** Every manifest class stays in `dev.plume`, in its own file.
2. **One folder per feature.** Code that changes together sits together. For example, the Cue settings pages go into `cue/`, not `settings/`.
3. **Data code has no Views.** Constructors take only what they use: `PackageManager`, `ContentResolver`, `SharedPreferences`, an `Executor`. Results are plain classes. JVM unit tests cover them.
4. **View code is a class that owns its views and state, and takes only what it uses.** Pass views, `SharedPreferences`, `Handler`/`Executor`, other extracted classes (for example `Tiles`), values that change as `() -> T` (for example `dark: () -> Boolean`), and actions in other features as lambdas (for example `onOpen: (App) -> Unit`). Example: `class AppRow(row: LinearLayout, prefs: SharedPreferences, tiles: Tiles, onOpen: (App) -> Unit)`. Pass `MainActivity` only when a class needs many Activity calls (dialogs, `startActivity`, permission requests, settings pages), and say why in the PR. The class holds its own fields, for example `lastApp`.
5. **Shared helpers become `Context` extensions** in `ui/Ui.kt`, for example `fun Context.dp(v: Int): Int` and `toast`.
6. **No new extension functions on `MainActivity`.** They hide dependencies. The existing `CueView` stays as it is.
7. **`MainActivity` orchestrates.** When one feature must refresh another (glass change → rows), `MainActivity` calls both.

## Folder structure (target)

```
app/src/main/java/dev/plume/
  MainActivity.kt        lifecycle, receivers, dispatchKeyEvent/routeKey, wiring (target ≤ 1,500 lines)
  HomeOverride.kt  MediaListener.kt  InputActivity.kt  ApkProvider.kt
  Gallery.kt (GalleryDream, GalleryPreview)  IslandAlarm.kt  Updated.kt
  home/        Home screen
    Apps.kt          App, loadApps, hdmiInputs, listed, sortedApps, pins, order        (data)
    Watch.kt         Prog, CardSource, Cards, queryWatchNext, readPrograms, splitCards,
                     appChannels, continueChannels, sort keys                          (data)
    ShowRows.kt      (existing)                                                         (data)
    Weather.kt       fetch, geo, cache read/write                                       (data)
    Appearance.kt    prefersDark, autoDark, applyTheme, clock face + Sun.kt (existing)
    Tiles.kt         style, rimCard, Baked, appTile, bannerTile, tile, glyph, accent
    AppRow.kt        renderApps, names, row label, align, edit/reorder, settleRow
    WatchRow.kt      showWatchNext, addCardsTo, watchCard, bindCard, swapCards, posters
    Ink.kt           fitInk, inkBehind, ink, inkFor
    HomeNav.kt       homeNav, focus memory, focusKey, homeViewFor (moved as is)
    HoldMenus.kt     onHold, appMenu, watchMenu, popupMenu
    TopBar.kt        (existing, pure) + TopBarEdit.kt (applyTopBar, edit mode, tray)
    HomePages.kt     settings pages for Home: row names, Continue Watching sources and
                     channels, weather city, clock formats
    ClockFormat.kt   (existing)
    AppPictures.kt  IconPacks.kt  (existing)
  allapps/     four independent components, each with its own state:
               AllApps.kt        All apps screen: the overlay frame (title, empty text, header), the grid,
                                 the Show/Hide mobile apps switch
               RecentApps.kt     Recent apps: open state, back target, Clear all, Remove, hold menu,
                                 Home double press; recentApps list rule + HomePress (existing)
               RecentWindows.kt  the window strip: windows, position and glide, window art cache,
                                 RecentWindowStrip (existing)
               RecentPreviews.kt saved last screens of apps, memory + files (existing object, own file)
  settings/    SettingsPanel.kt (panel, pages, router), Rows.kt (settingsRow, heroRow, choices,
               artChoices, switch), Lock.kt (PIN), Backup.kt (UI) + SettingsTransfer.kt (existing)
  wallpaper/   Wallpaper.kt (choices, load, decode), Pickers.kt (built-in, photos, video,
               uploads, shows), Bing.kt ShowsWall.kt Tmdb.kt TmdbKeyTransfer.kt WallpaperPack.kt
               WallpaperUpload.kt VideoWallpaper.kt PhotoWallpaperSurface.kt (existing)
  screensaver/ ScreensaverSettings.kt + AerialViews.kt ScreensaverTiming.kt (existing)
  cue/         Cue*.kt (existing) + CueSettings.kt (Cue, sports, live-now, timer pages)
  remote/      Remap.kt (existing) + KeyPages.kt (key remap pages)
  setup/       HomeSetup.kt (default-home flow, popups) + HomeWatch.kt HomeAlarm.kt LocalAdb.kt
  update/      Updater.kt (check, download, install, what's new)
  ui/          Ui.kt (dp, toast, shared constants) + Glass.kt FittingLabel.kt CrossfadeLabel.kt
               SnapScrollView.kt OptionArt.kt Qr.kt (existing)
app/src/test/java/dev/plume/   same folders as main
```

The views in `ui/` and `cue/` are named in XML (`<dev.plume.FittingLabel>` and others in `activity_main.xml` and `cue_body.xml`). Update those tags in the same PR that moves the class.

## Move map: MainActivity.kt → destination

| Lines (3d702abb) | Responsibility | Destination | Step |
|---|---|---|---|
| 1–315 | top-level helpers (`watchSortKey`, `inRow`, `hdmiIcon`, `hashPin`, `newerVersion`, `isBannerStyle`, …) | file of the feature that uses each | S2 |
| 296 | `Updated` receiver | `Updated.kt` (root) | S1 |
| 325–337 | `App`, `Prog`, `CardSource`, `Cards` | `home/Apps.kt`, `home/Watch.kt` | S3 |
| 446–720 | lifecycle | stays | – |
| 724–1130 | Home button service, default-home setup popups | `setup/HomeSetup.kt` | S6 |
| 1133–1310 | dark/light, clock formats, ink | `home/Appearance.kt`, `home/Ink.kt` | S4 |
| 1311–2458 | wallpaper choices, load, video, pickers, uploads; glass look and apply (1349–1450, glass follows the backdrop) | `wallpaper/Wallpaper.kt`, `wallpaper/Pickers.kt` | S5 |
| 2459–2746 | TMDB key, show-art sources, featured line | `wallpaper/Pickers.kt` | S5 |
| 2747–2828 | remote key pages | `remote/KeyPages.kt` | S6 |
| 2829–3165 | photo folders, QR upload | `wallpaper/Pickers.kt` | S5 |
| 3167–3610 | settings panel, `renderSettings` | `settings/SettingsPanel.kt` | S5 |
| 3612–3895 | Cue access, Cue and sports pages | `cue/CueSettings.kt` | S5 |
| 3896–3980 | clock format pages | `home/HomePages.kt` | S5 |
| 4033–4225 | PIN lock | `settings/Lock.kt` | S5 |
| 4226–4617 | settings widgets | `settings/Rows.kt` | S5 |
| 4619–4810 | apps data, HDMI inputs, pins | `home/Apps.kt` | S3 |
| 4812–5180 | apps row, tiles | `home/AppRow.kt`, `home/Tiles.kt` | S4 |
| 5181–5289 | `dispatchKeyEvent`, `routeKey` | stays | – |
| 5290–5338 | `homeNav`, `homeFocusable` | `home/HomeNav.kt` | S4 |
| 5339–5550 | hold-OK menus | `home/HoldMenus.kt` | S4 |
| 5551–5940 | top bar edit, tray, sources popup | `home/TopBarEdit.kt` | S4 |
| 5938–6118 | row edit, launch, return to tile | `home/AppRow.kt` | S4 |
| 6119–6490 | All apps frame, grid, mobile apps switch | `allapps/AllApps.kt` (class `AllApps`) | S5a |
| 6119–6490 | Recent apps: open state, back, Clear all, Remove, hold menu, Home double press | `allapps/RecentApps.kt` (class `RecentApps`) | S5a |
| 6119–6490 | recent window strip, window content, glide, window art cache | `allapps/RecentWindows.kt` (class `RecentWindows`) | S5a |
| `allapps/RecentApps.kt` | `RecentPreviews`, `overLimit` | `allapps/RecentPreviews.kt` | S5a |
| 6490–6750 | screensaver settings | `screensaver/ScreensaverSettings.kt` | S6 |
| 6750–7046 | self-update, backup UI | `update/Updater.kt`, `settings/Backup.kt` | S6 |
| 7047–7200 | weather fetch and city picker | `home/Weather.kt` (data) | S3; city picker to `home/HomePages.kt` in S5 |
| 7205–7580 | Continue Watching data, channel pages | `home/Watch.kt` (data) | S3; source and channel pages to `home/HomePages.kt` in S5 |
| 7583–7935 | cards row, posters | `home/WatchRow.kt` | S4 |
| 7937–8062 | `style`, `rimCard`, `Baked` | `home/Tiles.kt` | S4 |
| 8065 | `dp` | `ui/Ui.kt` | S2 |
| 8170–8315 | constants | file of the feature that uses each | with that step |

## Order

Each step is one branch and one draft PR. The app ships after every step. A PR only moves code, plus the smallest edits that make it compile (`private` → `internal`, or passing a value as a parameter). Review each PR with `git diff --color-moved=dimmed-zebra`.

- [x] **S0 Baseline (no code).** Record on `main`: release APK size; unit test count; on the TV, app-row jank %, PSS and warm start (method under Verification); the golden focus trace (see Characterization tests). Save the numbers in this file.
- [x] **S1 Folders.** `git mv` the existing files into the folders above, fix the `package` and `import` lines and the XML tags, move tests to match, and split `IslandAlarm` and `Updated` into root files. No logic changes.
- [x] **S2 Shared helpers and top-level functions.** Create `ui/Ui.kt` (`dp`, `toast`, shared constants). Move the top-level functions from lines 1–315 to their feature files. The existing tests cover them unchanged.
- [x] **S3 Home data.** First add `WatchTest` for `splitCards` on today's code (only `private` → `internal` in place). Then move apps, Continue Watching and weather data into `home/Apps.kt`, `home/Watch.kt` and `home/Weather.kt` as plain classes, and add `AppsTest` (row order from the `order`/`sort` prefs, `row_hidden`, pinned inputs) with `FakePrefs` from `RemapTest` moved into a shared test file. The golden focus trace also pins row order. **Perf gate.**
- [x] **S4a Tiles.** `style`, `rimCard`, `Baked`, `appTile`, `bannerTile`, `tile`, `glyph`, `accent` → `home/Tiles.kt`. Check: smoke 1, 6. **Perf gate** (focus motion runs here).
- [x] **S4b Ink.** `fitInk`, `inkBehind`, `ink` → `home/Ink.kt`. Check: smoke 6 on a light and a dark wallpaper.
- [x] **S4c Apps row.** `renderApps`, names, row label, align, edit/reorder, launch, `settleRow` → `home/AppRow.kt`, with `lastApp`, `returnTo`, `openedFrom`. Check: smoke 1, 2, 4, golden trace.
- [x] **S4d Cards row.** `showWatchNext`, `addCardsTo`, `watchCard`, `bindCard`, `swapCards`, posters → `home/WatchRow.kt`, with `lastCard`. Check: smoke 2, 5, golden trace. **Perf gate.**
- [x] **S4e Navigation and menus.** `homeNav` (unchanged), `homeFocusable`, focus keys → `home/HomeNav.kt`; hold menus → `home/HoldMenus.kt`. Check: smoke 1, 2, 3, golden trace.
- [x] **S4f Top bar edit.** `applyTopBar`, edit mode, tray, sources popup → `home/TopBarEdit.kt`, with `lastTop`. Check: smoke 3, golden trace.
- [x] **S4g Appearance.** dark/light choice, clock face, size and formats, `applyTheme` → `home/Appearance.kt`. Added during S4: the table above lists this code for S4, but no step had it.
- [x] **S5 Overlays.** One branch (`refactor/s5-overlays`) and one draft PR, one commit per subdivision (the user changed this from one PR per area on 2026-12-11). Settings pages that belong to a feature go to that feature's folder.
  - [x] **S5a All apps.** All Apps, Recent Apps, Recent Windows and Recent Previews become independent components (agreed change, 2026-12-11). Each is a class (or the existing object) that owns its own views and state, not a set of `MainActivity` extensions:
    - `AllApps(a)`: the overlay frame (`R.id.allApps`: title, empty text, header row), the grid, the mobile apps switch and its pref. `open()` shows the grid; `frame(recent, empty)` sets up the shared frame; `hide()` empties the grid.
    - `RecentApps(a, frame, windows)`: `open` (was `recentAppsOpen`), the back target (was `recentsBack`), Clear all, Remove, forget, the hold menu, `homePress` (was `systemHomePress`). `open(at)`, `hide()`, `close()`.
    - `RecentWindows(a, onRemove)`: the strip and its row, `at` and the glide animator (was `recentAt`, `recentMotion`), the start window (was `recentsFocus`), the window art cache (was `windowArt`), the open and Back animations.
    - `RecentPreviews` (existing object): moves to its own file with `overLimit`.
    - `MainActivity` keeps `openAllApps`/`closeAllApps` as thin wiring: it calls the components in order (rule 7). The classes take `MainActivity` because they use many Activity helpers (`style`, `label`, `pill`, `launch`, `holdMenu`, `homeFocusable`, `animationsOn`, `glass`).
    Check: unit tests, lint, release build. Smoke 7 is the TV check for this step (not run unless asked).
  - [x] **S5b Wallpaper.** `wallpaper/` (unchanged from the area list above).
  - [x] **S5c Settings.** `settings/` + `home/HomePages.kt` + `cue/CueSettings.kt` (unchanged from the area list above).
- [x] **S6 The rest.** `setup/`, `update/`, `screensaver/`, `remote/KeyPages.kt`. Aim for about 1,500 lines left in `MainActivity.kt`. **Perf gate.**
  One branch (`refactor/s6-final`) and one draft PR (#354), one commit per subdivision, as the user asked on 2026-12-11:
  - [x] **S6a Setup.** Home button service and Home setup popups → `setup/HomeSetupFlow.kt`.
  - [x] **S6b Remote keys.** Key pages → `remote/KeyPages.kt`.
  - [x] **S6c Screensaver.** Screensaver pages, Aerial scenes, preview → `screensaver/ScreensaverSettings.kt`.
  - [x] **S6d Update and backup.** Self-update and What's new → `update/UpdateFlow.kt`; backup page → `settings/Backup.kt`.
  - [x] **S6e Device tests.** Reflection replaced by direct calls (checklist below).
  **S6 verification checklist** (from the S5 TV pass, 2026-12-11):
  - [x] Device-test reflection: these lookups by name on `MainActivity` fail at run time because the code moved. Change each test to call the moved function directly (it is `internal`), as 0d09bc1f did for `ActivityTest`:
    - `ActivityTest.kt:256` `getDeclaredMethod("startApp")`: moved in S4c to `home/AppRow.kt`.
    - `AppPicturesCheck.kt:147` `getDeclaredMethod("appPictures")`: moved in S4e to `home/HoldMenus.kt`.
    - `AppPicturesCheck.kt:148` `getDeclaredMethod("renderApps")`: moved in S4c to `home/AppRow.kt`.
    - `CueSettingsCheck.kt:100` `call(activity, "cueGrantHere")` and `call(activity, "pickCueTimer")`: moved in S5c to `cue/CueSettings.kt`.
    - `CueSettingsCheck.kt:121` `pick(activity, "pickTeams")`: moved in S5c to `cue/CueSettings.kt`.
    - Still valid (fields or members that stay on `MainActivity`): `returnTo`, `upload`, `cueAdbEndpoint`, `cueAdbSocket`, `cueAdbDialog`, `testScreensaver`, `refreshApps`, `iconPack`, `HomePress.previous`. Recheck them after S6 moves `testScreensaver` (screensaver) and the update code.
  - [x] After each S6 commit: run `compileDebugAndroidTestKotlin` and search `app/src/androidTest` for `getDeclared` and string method names.
  - [x] Smoke test: Recent apps needs a double Home press within 350 ms. The single-press `/data/local/tmp/home.hid` cannot do that. Use `/data/local/tmp/home2.hid` (two presses 230 ms apart).
  - [x] Skipped by the user's decision (2026-12-11): the wallpaper apply step (preview, then OK to apply) was not run on the TV in S5, because the current wallpaper ("Your photo") is not in My uploads and could not be restored. Run it on S6 with a wallpaper that can be restored, or ask the user first.

## Characterization tests

Write these before the step that moves the logic. They must pass on today's code, then pass again unchanged after the move.

- **JVM tests** where the logic is already a function with inputs: the existing `InkTest`, `PinTest`, `LauncherAppsTest`, `HdmiInputsTest`, `ContinueWatchingTest`, `IconStyleTest` and `VersionTest` pin the top-level functions moved in S2. Before S2, add tests for any moved top-level function that has none (`newestPerApp`, `sourceCards`, `byWeight`, `dropSessions`, `preferTvApps`). Before S3, add `WatchTest` for `splitCards`.
- **Golden focus trace** for logic that only runs inside the Activity (row order, `homeNav`, return to tile, top bar): `tools/focus-trace.sh` sends a fixed list of D-pad keys over adb (never OK) and writes the focused element after each key. S0 saves the output as `design/focus-trace-s0.txt`. Each later PR reruns it on the TV; the output must match line for line, apart from lines for apps installed or removed since S0.
- The instrumented `ActivityTest` needs a debug build, which cannot install over the release-signed Plume on the TV without data loss. It is not used here.

## Verification

**Every PR (build and verify, no public release):**
- CI passes: `./gradlew testDebugUnitTest lintDebug assembleRelease`, `tools/pr-rules.sh`, APK size diff within budget.
- `git diff --color-moved` shows mostly moved blocks; any new line has a reason in the PR body.
- Install the release APK on the TV and run the smoke list. Run the TV performance tests only at the perf gates.

**Smoke list (TV, focus-checked keys, Home via the `hid` remote):**
1. Home opens with the first tile focused; Left/Right and Up/Down follow today's rules (apps row wraps at the end, cards stop).
2. Open an app from a tile and from a card; Home returns to the same tile/card and the row settles.
3. Hold OK on a tile, a card and a top-bar icon: the same menus appear.
4. Reorder the apps row; hide an app; pin an HDMI input; the order survives a restart.
5. Continue Watching: switch the source pill; per-channel paging with Up/Down.
6. Switch glass Off/Frosted/Clear and light/dark: rows rebuild, text colour follows the wallpaper.
7. All apps opens, recent windows show, Back returns to Home.
8. Settings: open each top-level page; change row size; Back closes.
9. Cue pill shows a timer; weather shows; screensaver test starts.
10. Back up settings, change two, restore: values return.

**Perf gate (TV method in the `tv-perf-testing` notes, same session as an S0 build):**

| Metric | Method | Pass |
|---|---|---|
| App-row jank | `dumpsys gfxinfo` reset, 2 × (9 Right + 9 Left), 3 runs | median ≤ S0 + 1 point |
| Memory | TOTAL PSS after fresh start, 3 runs | ≤ S0 + 2 MB |
| Warm start | `am start -W` HOME intent, 5 runs | median ≤ S0 + 10 ms |
| APK size | release build | ≤ S0 + 6 KB in total |

Never press Home after `am force-stop` (it drops `HomeOverride`). Cold start needs a method without force-stop; settle it in S0, or skip cold start.

## Review focus

1. **Direct Boot:** `onCreate` returns early before unlock. A moved class must not read prefs or files in its constructor. Create it lazily, or after the unlock check.
2. **Late callbacks:** results from `io` must not touch Views after `onDestroy` (see #147). Keep the existing checks when moving `ui.post` blocks.
3. **Rebuild triggers:** a package change while resumed, a glass change, the dark flip `recreate()`, and a changed icon pack must still rebuild the same rows.
4. **Focus memory:** `lastApp`/`lastCard`/`lastTop` move into their row classes; `homeNav` must still read them after a rebuild.
5. **Shared drawables:** `Baked` caches per key; one cache instance only, or memory grows on glass changes.

## Deferred (not in this plan)

Theme engine and layout document, focus map by regions, Look value, settings rows as data, Cue as a placeable surface, monetization and theme distribution. After S6 these become changes to single folders (`home/`, `settings/`) instead of edits across `MainActivity`.

## Before S1

Open PRs that touch moved files conflict with S1: #262 (`fix/home-setup-adb`) and #313 (`feat/play-build`). Merge or close them before S1, or rebase them after. #328 (translations) and #341 (website) do not conflict.

## S0 results

Measured on `main` at `3d702abb`, 2026-12-10.

| Metric | Value |
|---|---|
| Release APK (`app-release.apk`) | 576,754 B |
| Unit tests (`testDebugUnitTest`) | 311 passed, 0 failed, 0 skipped |
| `MainActivity.kt` | 8,315 lines |
| TV: app-row jank (3 runs, ~519 frames each) | 0.19 %, 0.19 %, 0.19 % |
| TV: TOTAL PSS after install (3 samples, 4 s apart) | 80.2, 69.6, 53.5 MB (median 69.6 MB; still settling, so noisy) |
| TV: warm start | 155, 136, 137, 142, 136 ms (median 137), measured 2026-12-10 in the S3 gate session. Method: `am start -a android.settings.SETTINGS`, wait 3 s, then `am start -W` the HOME intent. No force-stop. |
| Golden focus trace | `tools/focus-trace.sh`: 40 keys, 41 lines, recorded on the TV. Kept on the local machine, not in git, because it holds the names of the user's apps and Continue Watching titles. |

## Progress

| Step | Branch / PR | Commits | Result |
|---|---|---|---|
| S0 | `docs/refactor-plan` / #346 | see this PR | build numbers recorded; TV numbers and trace recorded on the TV, 2026-12-10 |
| S1 | `refactor/s1-folders` / #347, merged | 3e5bce5c, squashed to 35f69023 on `main` | 311 tests pass; lint 0 errors; release APK 576,794 B (+40 B); `pr-rules.sh` pass. TV: focus trace identical to S0; jank 0.19 % ×3; PSS 69.7, 61.6, 61.6 MB. Smoke (guarded OK): 1 trace pass; 2 tile → app → Home returns to the same tile (same on S0); 3 hold menus on tile and card pass; 7 All apps pass; 9 Cue music pill shows (weather off on this TV, same on S0); no crash in logcat. Not run (time): 4, 5, 6, 8, 10. Codex review: no findings. Merged 2026-12-10. |
| S2 | `refactor/s2-helpers` / #348, merged | e1e17846 + e60e6bd9 (unused imports dropped), squashed to 533969a5 on `main` | 311 tests pass; lint 0 errors; release APK 576,594 B (−160 B against S0); `pr-rules.sh` pass; `MainActivity.kt` 8,377 → 8,201 lines. Fresh review and Codex review: no findings. CI pass. TV: not run (no perf gate; the request was existing tests and CI). Merged 2026-12-10. |
| S3 | `refactor/s3-home-data` / #349, merged | 18f333ce (tests first) + e5da7ec1 (move), squashed to 97317b79 on `main` | 322 tests pass (311 + 11 new: `AppsTest`, `WatchTest`); lint 0 errors; release APK 577,086 B (+332 B against S0); `pr-rules.sh` pass; `MainActivity.kt` 8,197 → 7,923 lines. Fresh review: no behaviour findings. **Perf gate pass** (TV, same session as an S0 build): jank median 0.38 % (S0 0.38 %); PSS median 45.6 MB (S0 63.9 MB); warm start median 136 ms (S0 137 ms); golden focus trace identical (41 lines). Smoke 2 (guarded OK, Home via the `hid` virtual remote): tile → app → Home returns to the same tile, pass; card → app → Home returns to the same card, pass. Smoke 1 and row order: focus trace. Smoke 9 weather: off on this TV, same as S0. Not run: 3, 4, 5, 6, 7, 8, 10 (no S3 code in them). Codex review: no findings. CI pass. Merged 2026-12-10. |
| S4a | `refactor/s4a-tiles` / #350, merged | 865034df, squashed to d3bdbf5e on `main` | 322 tests pass; lint 0 errors; release APK 577,174 B (+88 B against S3, +420 B against S0); `pr-rules.sh` pass; `MainActivity.kt` 7,923 → 7,573 lines. Fresh review: no findings. **Perf gate pass** (TV, against a `main` build in the same session): jank 0.19 % ×3 (main 0.19 % ×3); PSS 56.9, 49.3, 48.9 MB (main 59.6, 50.2, 49.8); warm start median 142 ms (main 143 ms); golden focus trace identical to S0 (41 lines). Smoke 1: focus trace. Smoke 6 pass (Dark and Light × glass Off/Frosted/Clear; Light + Clear marks hard to see on a dark wallpaper, from the theme colour, not this move). Codex: usage limit, no review; a second fresh review (Opus) passed. CI pass. Merged 2026-12-10. |
| S5 | `refactor/s5-overlays` / #353, merged (rebase, one commit per step) | on `main`: S5a 583eb778, S5b 7d3cd2d8, S5c 5d35d0e9, device-test fix b8419cfd | S5a: 322 tests pass; release APK 578,226 B; `MainActivity.kt` 6,008 → 5,660 lines. S5b: 322 tests; APK 578,458 B; → 3,987 lines. S5c (full gate): 322 tests pass; lint 0 errors; release APK 578,594 B (+1,644 B against S4, +1,840 B against S0); `pr-rules.sh` pass (CHANGELOG warning only: no user-visible change); `MainActivity.kt` → 2,404 lines. TV not run (not required for S5; the user asked for build and unit checks only). Sonnet review of the whole branch: no behaviour change in the app code; one finding in device tests (reflection on the moved `systemHomePress`), fixed in 0d09bc1f, and `compileDebugAndroidTestKotlin` passes again. CI pass. Marked ready for review 2026-12-11. TV smoke 2026-12-11 (release APK on the TV, guarded OK, Home via the `hid` virtual remote): 7 All apps opens, grid focus moves, Back returns Home: pass. Recent apps (double Home press): Recent apps view with window previews (Netflix, Alder, Live TV, Spotify), Left/Right glides, Back returns Home: pass. Wallpaper: Built-in page opens; Forest Mist preview loads full screen with "OK to apply": pass; apply not run (see the S6 checklist). 8 Settings: Wallpaper, Style, Apps row and Shows row pages open, Back works; row size Standard → Large changes the Home row, then back to Standard: pass. 10 Backup to `Android/media/dev.plume/backup/plume-settings.json`, change row size and Shows row timing, restore: both values return: pass. No crash in `logcat -b crash`. Merged 2026-12-11 by the user's decision, without the wallpaper apply test. |
| S4b–S4g | `refactor/s4b-ink` / #352, merged (rebase, one commit per step) | on `main`: S4b 922a5fc8, S4c ce1fe1b2, S4d c40c7265, S4e 3b952eb4, S4f f4795cd5, S4g e386657b | 322 tests pass; lint pass; release APK 576,950 B (+196 B against S0); `pr-rules.sh` pass; CI pass; `MainActivity.kt` 7,573 → 6,008 lines. Sonnet review of the whole branch: no findings. **Perf gate pass** (TV, against the S4a numbers): jank 0.19, 0.19, 0.18 %; PSS 61.5, 51.2, 50.8 MB; warm start median 135 ms; golden focus trace identical to S0 (41 lines). Smoke 2 pass (tile and card). Smoke 3 pass (hold OK on an app tile: Move / Remove from row; Back returns focus to the tile). Not run: smoke 4, 5, and 6 for S4b/S4g. Merged 2026-12-11. |

| S6 | `refactor/s6-final` / #354, merged (rebase, one commit per step) | on `main`: S6a 0fa4b039, S6b 1f01fcba, S6c ca7e9058, S6d f34436af, S6e 024d3082, lint baseline 5511aa7c (branch: 76d886e4, d8e8ecc4, 7a5c8483, 1736baf6, 73f44d0b, 4a3898e2) | 322 tests pass (one run had a `UploadServerTest` socket abort on the local network; it passed on rerun, and S6 does not touch `UploadServer`); lint 0 errors, 117 warnings (S5: 118); `compileDebugAndroidTestKotlin` pass after every commit; release APK 579,286 B (+692 B against S5, +2,532 B against S0, within 6 KB); `pr-rules.sh` pass (CHANGELOG warning only); `MainActivity.kt` 2,404 → 1,429 lines (S0: 8,315). Sonnet review of the whole branch: no findings (moved lines compared as multisets; no name now resolves to a different function; device-test calls match the old reflection). **Final perf gate pass against S0** (TV, S0 build `3d702abb` and S6 installed over each other in the same session): jank S0 0.73, 0.18, 0.36 % (median 0.36) vs S6 0.55, 0.18, 0.19 % (median 0.19); PSS S0 53.4, 53.4, 53.3 MB vs S6 65.0, 54.8, 54.6 MB (median 54.8, +1.4 MB, within 2 MB; the first sample right after install is high, as in S0 earlier); warm start S0 141, 131, 136, 129, 127 ms (median 131) vs S6 145, 127, 138, 129, 125 ms (median 129). Golden focus trace: same ids and bounds on all 41 lines apart from line 0 (the first tile is drawn grown, `[96,816][292,965]` against `[96,816][284,960]`, the known cold-start focus growth difference) and the Continue Watching titles, which changed with the watch history since S0. TV smoke (S6 build, focus-checked keys, Home via the `hid` virtual remote): Remote keys page opens (no key added); Screensaver page shows choice, Preview and delay, Preview starts `GalleryPreview` and Back returns; Updates page shows "What's new in 1.8" and "Up to date (1.8)"; Backup page shows Save and Restore (not run; S5 ran a full backup and restore on the same code); Home from TV Settings with `home.hid` returns to Plume; double Home with `home2.hid` opens Recent apps (Netflix, Alder windows, Clear all, Remove), Back returns Home; no crash in `logcat -b crash`. Wallpaper apply: skipped by the user's decision. Codex review: no findings. CI pass. Merged 2026-12-11 on the user's request. |

Rulings made during execution:

- S0 TV parts are blocked by hardware, not failed. S1 has no perf gate, so S1 goes ahead as a draft PR. Its smoke list and trace comparison run on the TV, against an S0 build in the same session, before merge.
- Open PRs #262 and #313 are not merged or closed. They get a rebase after S1 merges (the plan allows this).
- S1: `lint-baseline.xml` paths for 3 entries follow their moved files, so lint output stays the same as on `main`.
- S1: tests whose subject stays in `MainActivity.kt` (for example `InkTest`, `PinTest`) stay in `dev.plume` until their subject moves.
- The golden trace stays out of git: it lists personal app names and watch titles. Each step compares against the local S0 file.
- The progress record lives in this file (the user asked for the plan to be the single source of truth), not in a separate ledger.
- S2: `toast` stays in `MainActivity`. It uses Activity state (`glassActive`, `glassSurface`, `noteView`, `ui`), so a `Context` extension would change behaviour. `ui/Ui.kt` holds only `dp` for now. Cost if wrong: one more small move later.
- S2: no constants move. Only `BRAND_COLOURS`, `DARK_TEXT` and `LOGOS` are used outside `MainActivity`; they belong to tiles and move in S4a.
- S2: the private `dp` copies in `cue/CueOverlay.kt` and `cue/CueViews.kt` stay, to keep the diff a pure move.
- S2: `dropSessions` gets no JVM test. It needs a real `PackageInstaller`. It moved unchanged to `update/Updater.kt`.
- S2: `RebootSetupAndWallpaperTest` stays in `dev.plume` with imports, because it covers two features (`setup/` and `wallpaper/`).
- S3: `WatchTest` could not run against `splitCards` "on today's code with only `private` → `internal`": it was a `MainActivity` method, and a JVM test cannot create an Activity (no Robolectric, no new dependencies). The first commit pulls the pure part out as top-level `splitCards(sources, off, picked)` and the row order as `sortApps`, with the tests. The move follows in a second commit. Cost if wrong: the small seam edit had no test before it; the fresh review checked it line by line.
- S3: `sortApps` is generic (`pkg`, `label` lambdas), because a JVM test cannot build an `App` (`Intent`, `Drawable`). Cost if wrong: two lambdas per sort, on about 20 apps.
- S3: the source builder in `Watch.split` (the "app · channel" names, CONTINUE/OTHER) has no JVM test: it needs a `Context`. It moved unchanged; the fresh review confirmed it. Cost if wrong: a wrong channel name would show only on the TV.
- S3: `listed()`, `pinnedInputs()`, `moveInputsToSources` and `togglePin` stay in `MainActivity`. They read Activity fields (`apps`, `sources`) or show a toast; they move with the apps row in S4c.
- S3: `Watch` takes a `Context` (for `getString`, `contentResolver`, `packageManager`), not each part. `MainActivity` creates it `by lazy`, so nothing reads prefs before the Direct Boot check.
- S3: the warm start method is settled (see S0 results). The S0 value was measured in the same session as S3, because it was missing.
- S4a: the moved functions become `internal fun MainActivity.x()` extensions in `home/Tiles.kt`, so their bodies stay unchanged; the members they read change `private` → `internal`. Cost if wrong: a wider visible surface on `MainActivity` until later steps move those members.
- S4a: `Baked` takes the Activity's `baked` map as a parameter. The cache stays one per Activity, not global, so a dark flip `recreate()` still frees it (review focus 5).
- S4a: `cachedGlyph` and `cachedAccent` move with `glyph` and `accent`. `GLYPHS` and `ACCENTS` stay in the companion, because the package-change receiver clears them.
- S4a: `DARK_TEXT` stays in `MainActivity`. It is a text colour, so it moves with the ink code in S4b.
- S4a: no new JVM tests. `glyph` and `accent` need real `Bitmap`s (no Robolectric). The perf gate and the focus trace cover this step.
- S4a: the perf gate compares against a `main` (S3) build, not an S0 build. S3 already matched S0 on every metric. Cost if wrong: a slow drift across steps hides under the threshold.
- S4b: `iconShadow` moves with `fitInk`, its only caller besides the Wi-Fi icon. `DARK_TEXT_2` moves with `DARK_TEXT`. The ink state (`wpThumb`, `wpFrames`, `appsInk`, `iconInk`, `watchInk`) stays in `MainActivity` as `internal`.
- S4b: the Light + Clear logo problem from the S4a smoke test is issue #351. It is not fixed in the refactor.
- S4c–S4g run on one branch and one PR (#352), one commit per step, as the user asked. Lint, CI, the review and the TV checks ran once, after S4g, not after each step; each commit got a compile and the unit tests.
- S4c–S4g keep the S4a pattern: `internal fun MainActivity.x()` extensions, with the row state (`lastApp`, `lastCard`, `lastTop`, `returnTo`, `openedFrom`, `editing`) still on `MainActivity` as `internal`. Moving that state into row classes would change many bodies at once, so it waits until S5 and S6 have moved the remaining callers. The coupling did shrink: the S4a helpers (`iconStyle`, `colourIcons`, `deepen`, `rowTileWidth`, `rowScale`, `appBanner`, `customIcon`, `launch`) left `MainActivity`. Cost if wrong: `MainActivity` exposes more `internal` members until the follow-up.
- S4c: the source and channel picker pages (`pickWatchSources`, `pickRowName`, `pickChannels`, `pickCardsRows`), `toggles` and the icon pack pages stay in `MainActivity`. They are settings pages and move in S5.
- S4e: `routeKey` and `navSound` stay in `MainActivity`. They route every key, not only Home navigation; they move with the remote keys in S6. The shared popup helpers (`menuSurface`, `popupMenu`, `holdMenu`) move with the hold menus, because Cue and settings call them through the extension.
- S4g: the theme and clock code had no S4 step; it became S4g, as the user asked.
- The perf gate for S4b–S4g compared against the S4a numbers measured on the same TV, not a new `main` build, to save TV time (the user asked for only the important checks).
- S5: plan updates go on this branch (`docs/refactor-plan`, #346), as in S1–S4, not on `refactor/s5-overlays`. Then `main` never gets a second copy of the plan. Cost if wrong: a later run must read the plan from #346, not from the S5 branch.
- S5a: the four components are classes, not `MainActivity` extensions (the agreed change). Each takes `MainActivity` because each uses many Activity helpers; `RecentWindows` also takes `open: () -> Boolean` for its late `post` checks. Their view lookups are `by lazy`, so a key press before the Direct Boot unlock (`dispatchKeyEvent` reads `recents.homePress`) touches no view.
- S5a: the shared frame (title, empty text, header row) belongs to `AllApps`, because the layout is `R.id.allApps`. `RecentApps` puts its Clear all in `AllApps.header`. Cost if wrong: a later change to the frame touches both classes.
- S5a: `recentsFocus` is now a parameter of `RecentWindows.show`, not a field: it was set and read in two adjacent lines.
- S5a: `pill` stays in `MainActivity` (now `internal`): All apps, Recent apps and the windows all use it.
- S5a: `SIDE_WINDOW` moves from the companion to `allapps/RecentWindows.kt`.
- S5a: the APK grows +1,276 B, from the three new classes. Within the 2 KB budget per PR; S5b and S5c add little.
- S5b, S5c: moved with a script, as in S4: functions become `internal fun MainActivity.x()` extensions with unchanged bodies (`this@MainActivity` becomes `this@x`); properties, `override`s and member extensions (`List<T>.step`, `TextView.panelShadow`) stay in `MainActivity`; members the moved code reads go `private` → `internal`; imports come from compile errors; unused imports are dropped. A check found no top-level name that exists both in `dev.plume` and in a destination package, so no call resolves to a different function after the move.
- S5b: `wallpaper/Wallpaper.kt` already holds pure folder-photo code that JVM tests load without Android. The Activity code goes to a new `wallpaper/WallpaperLoad.kt` (choices, glass look and apply, load, decode, folder photo tick) instead, so those tests never load `MainActivity` types. `wallpaper/Pickers.kt` holds the pickers, previews, shows/TMDB pages, folder pages and QR upload. Cost if wrong: one more file name than the plan lists.
- S5b: `toast` stays in `MainActivity` (S2 ruling). `Tile` and `PhotoPreview` (nested classes) move to `wallpaper/` as top-level `internal` classes.
- S5c: `settings/Lock.kt` already holds the pure PIN hash (JVM-tested), so the lock pages go to `settings/LockPages.kt`, for the same reason as S5b. `Spotlight` (an `inner` class) stays in `MainActivity`.
- S5c: the theme colour helpers (`ink(a)`, `restInk`, `valueInk`, `focusInk`, `iconInk`) and `RowStyle` stay in `MainActivity`. Moving them would clash with the `ink` and `iconInk` names already in `home/` and would break every `MainActivity.RowStyle` import. Cost if wrong: they move in S6 or later.
- S5c: `showNet`, `openSettings`, `toggles` and `checkIconPack` stay (top bar, Android settings and app data, not settings pages). `textField` goes to `settings/Rows.kt`, the city picker, clock format, icon pack and Continue Watching source/channel pages go to `home/HomePages.kt`.
- S5: lint reports 0 errors and 118 warnings; lint only fails on errors. The gate did not compare the warning count against `main`.
- S5 review fix: the device tests (`app/src/androidTest`) reach some moved code by name. CI and the unit tests do not compile them, so the gate missed it. 0d09bc1f makes `ActivityTest` read `recents.homePress` and calls `pickUploads`, `pickGames`, `openLauncherSettings` and `closeLauncherSettings` directly. It is a fourth commit, not folded into S5a–S5c, so the review can see it. Pre-existing, not fixed here: device tests still look up `startApp`, `appPictures` and `renderApps` by reflection on `MainActivity`; those moved in S4, so the lookups fail at run time. Later steps should run `compileDebugAndroidTestKotlin` and search the device tests for `getDeclared`.
- S6: plan updates stay on this branch (#346), as in S5.
- S6: moved with a script, as in S4 and S5. `setup/HomeSetup.kt` and `update/Updater.kt` already hold pure JVM-tested code, so the Activity code goes to new files beside them: `setup/HomeSetupFlow.kt` and `update/UpdateFlow.kt` (same reason as `WallpaperLoad.kt` and `LockPages.kt` in S5). Cost if wrong: two more file names than the plan lists.
- S6: `whatsNewCard` goes to `update/UpdateFlow.kt`, not `setup/`: it shows the release notes after an update. It sat between the setup popups in `MainActivity`.
- S6: `routeKey` and `navSound` stay in `MainActivity` (S4e ruling said they move with the remote keys). The folder structure keeps key dispatch in `MainActivity`, and `routeKey` routes every key, not only remapped ones. Cost if wrong: about 120 lines stay that a later step can move.
- S6: weather (`refreshWeather`, `showWeather`, `weatherWord`, `getJson`) stays. It is not in the S6 list, and `MainActivity.kt` is already under 1,500 lines.
- S6: state stays on `MainActivity` as before (`setupDialog`, `setupStep`, `homeTest`, `leftDuringTest`, `previewAt`, `restrictedTried`, `aerialDownload`, `checking`, `updating`, `badge`, `transferringSettings`); the ones the moved code reads went `private` → `internal`.
- S6: the lint baseline still named `MainActivity.kt` for the `RoleManager` `NewApi`/`InlinedApi` entries (now in `setup/HomeSetupFlow.kt`), the `getParcelableExtra` entry (now `update/UpdateFlow.kt`), and two entries that S4c/S5c had already moved (`home/AppRow.kt`, `settings/SettingsPanel.kt`). Their paths and lines follow the code, as in S1, so lint reports 0 errors again. One `KEYCODE_BACK` entry matches no line any more; it stays. Cost if wrong: none at run time.
- S6: the device tests (`ActivityTest`, `AppPicturesCheck`, `CueSettingsCheck`, `GalleryPreviewTest`) now call `startApp`, `appPictures`, `renderApps`, `cueGrantHere`, `pickCueTimer`, `pickTeams`, `pickLeagueGames` and `testScreensaver` directly. The remaining reflection (`returnTo`, `upload`, `iconPack`, `refreshApps`, `cueAdbEndpoint`, `cueAdbSocket`, `cueAdbDialog` on `MainActivity`; `HomePress.previous`; `CueSports.lastBoard`, `shown`, `app`) names members that still exist. The device tests were compiled, not run (no debug build on the TV, see Characterization tests).
- S6: mechanical moves ran as a script in the main session, not in Haiku agents. A script is exact, and an agent would have to load `MainActivity` again. Haiku ran the TV smoke test; Sonnet ran the review.
- S6: the final perf gate measured the S0 build (`3d702abb`) and the S6 build in the same session, installed over each other with `adb install -r`. A first attempt passed MSYS paths to `adb install`, so nothing was installed and both runs measured the build already on the TV; those numbers were thrown away.
- S6: smoke 4 (reorder, hide, pin), 5 (Continue Watching source pill and channel paging), 6 (glass and light/dark) and the wallpaper apply step were not run. S6 moves none of that code (S4 and S5 did); the user asked for lean TV checks. The wallpaper apply step still needs a wallpaper that can be restored, or the user's OK, because the current one ("Your photo") is not in My uploads.

## Final status

All steps are merged to `main`:

| Step | Commits on `main` |
|---|---|
| S0 | baseline numbers only (this PR) |
| S1 | 35f69023 |
| S2 | 533969a5 |
| S3 | 97317b79 |
| S4a | d3bdbf5e |
| S4b–S4g | 922a5fc8, ce1fe1b2, c40c7265, 3b952eb4, f4795cd5, e386657b |
| S5 | 583eb778, 7d3cd2d8, 5d35d0e9, b8419cfd |
| S6 | 0fa4b039, 1f01fcba, ca7e9058, f34436af, 024d3082, 5511aa7c |

Result against S0: `MainActivity.kt` 8,315 → 1,429 lines; unit tests 311 → 322 (all pass); lint 0 errors; release APK 576,754 → 579,286 B (+2,532 B, budget 6 KB); final perf gate against an S0 build in the same session: jank median 0.36 → 0.19 %, PSS median 53.4 → 54.8 MB (+1.4 MB, budget 2 MB), warm start median 131 → 129 ms; golden focus trace matches S0 by position. Preference keys, the `home` prefs file and `SettingsTransfer` v1 did not change; manifest classes stay in `dev.plume`.

**Tests not run during the refactor** (smoke list numbers from Verification):

- Smoke 4 (reorder the apps row, hide an app, pin an HDMI input, order after restart): never run. S4c moved this code.
- Smoke 5 (Continue Watching source pill, per-channel paging): never run. S4d moved this code.
- Smoke 6 (glass Off/Frosted/Clear and light/dark): run in S4a only, not after S4b (ink) or S4g (theme).
- Smoke 9: weather is off on this TV, so the weather line was never checked; the Cue pill (S1) and the screensaver preview (S6) passed.
- Wallpaper apply (preview, then OK): skipped by the user's decision, because the current wallpaper cannot be restored.
- Device tests (`app/src/androidTest`): compiled after S5 and S6, never run (they need a debug build, which cannot install over the release-signed Plume on the TV).
- Cold start: never measured (no safe method without force-stop).

## Activity coupling left for the next phase

`MainActivity.kt` is 1,373 lines after S8 (lifecycle, receivers, `dispatchKeyEvent`/`routeKey`, wiring, weather, shared view helpers, theme ink helpers, constants). The split is by file, not yet by dependency:

- 250 functions in 17 files are `internal fun MainActivity.x()` extensions (before S8: 347 in 20 files). They reach into `MainActivity` state directly, which architecture rule 6 says to avoid for new code. Each feature folder still depends on the whole Activity.
- `MainActivity` has 123 `internal` members (before S8: 152). The Home rows no longer hold state here: `AppRow`, `WatchRow` and `TopRow` own their views, focus memory, cards state and top-bar edit state. Settings, wallpaper, PIN, Cue, setup and update state remain.
- Next step for each folder: turn its extensions plus its state into a class that owns them (the S5a pattern: `AllApps`, `RecentApps`, `RecentWindows`), taking only what it uses. Suggested order, smallest coupling first: `remote/KeyPages`, `update/UpdateFlow`, `screensaver/ScreensaverSettings`, `setup/HomeSetupFlow`, then `settings/` and `wallpaper/`. The Home rows are done in S8.
- Still in `MainActivity` and used everywhere: `toast` (Activity state, S2 ruling), `pill`, `label`, `fittingLabel`, `TextView.secondary`, `TextView.panelShadow`, `List<T>.step`, the theme ink helpers (`ink(a)`, `restInk`, `valueInk`, `focusInk`, `iconInk`), `RowStyle`, `Spotlight`, and the companion constants. These are candidates for `ui/` once the name clashes with `home/Ink.kt` are settled.
- The Theme engine (Deferred) needs more than the row classes. S8 made the rows own their views and state. The audit lists the rest before a Level 1 theme: C2 (rows can be absent), N1/N2/N8 (navigation from an ordered list), L1/U1 (one source for look values), N6 (rebuild without `recreate()`), R1/R2 (theme in the cache key) and C5/C6 (position and areas from the layout).


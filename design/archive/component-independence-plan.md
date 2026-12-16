# S8: Component independence plan

> **Archived:** completed plan; kept for history in `design/archive/`.
> **Status:** merged in PR #357. Implemented on branch `refactor/s8-components` (S8a-S8f). Results in section 10, closeout verification in section 11.
> **Baseline:** `main` at `5511aa7c` (S6 complete). Line numbers refer to that commit.
> **Paths:** relative to `app/src/main/java/dev/plume/` unless a path starts with `app/`, `tools/` or `design/`.
> **Inputs:** `design/archive/refactor-plan.md` (PR #346, branch `docs/refactor-plan`), `design/archive/architecture-audit.md` (S7, PR #355, branch `docs/architecture-audit`).

## 1. Goal

Each Home component owns its views, state, lifecycle and focus memory. `MainActivity` creates the components and forwards lifecycle and keys. It also orchestrates refreshes between features (refactor plan rule 7).

Components in scope: **apps row**, **cards row** (with its title pill), **top bar**.

Out of scope: the "before the theme engine" items of S7 section 10. These are C2, N1, N2, N8, L1, U1, N6, R1, R2, C5 and C6. No theme engine. No new component.

## 2. Findings resolved

| Finding | What S8 does | Step |
|---|---|---|
| **T3** | Run smoke 4, 5, 6 on the TV before any code change. | S8a |
| **T1** | Correct the class name in `CueSettingsCheck.kt:165` to `dev.plume.cue.CueSports$Shown`. | S8a |
| **T2** | Device tests call members directly. Each step fixes the tests for the members it moves. | S8a–S8d |
| **C1** | `AppRow` and `WatchRow` become classes that own their views and state. | S8b, S8c |
| **C3** | The top bar becomes a class that owns its views and edit state. | S8d |
| **N3** | Focus memory moves into each row: `lastApp`, `lastCard`, `lastTop`. | S8b, S8c, S8d |
| **N4** | Each row finds its own view for a return key. `homeViewFor` asks the rows in turn. The return key stays at Home level. | S8a, S8b, S8e |
| **N5** | Restore callers use one fallback: the preferred view if attached, visible and focusable, else the first such row. Focus inside an open overlay does not move. | S8e |
| **C4** | Only the calls that the row classes change: one `MainActivity.refreshHome()` replaces the rebuild sequence in the wallpaper code. | S8f |

**N4 is a deliberate partial.** The audit asks for "row id + item key". The key format already tells the rows apart: a tile key is a package name, a card key starts with `card|` (`home/HomeNav.kt:69`). Each row resolves only its own keys, so S8 adds no row id. The navigation step (N1) can add one if a theme needs it.

## 3. Design rules for S8

These rules add to the refactor plan rules. They do not replace them.

1. **Move, do not rewrite.** Each `internal fun MainActivity.x()` in a row file becomes a method of the row class with the same body. A changed line needs a reason in the PR body.
2. **The class owns its state.** Fields that only one row uses move into that row. `MainActivity` keeps one field per row: `homeApps: AppRow`, `homeCards: WatchRow`, `homeTop: TopRow`.
3. **The classes take `MainActivity`.** This is the `CueView` and S5a pattern (audit C8). The row code reads shared Activity members: `prefs`, `apps`, `sources`, `iconPack`, `baked`, `glass`, `io`, `ui`, `posters`, `posterIo`, the ink fields, `label`, `fittingLabel`, `toast`, `startActivity`, `currentFocus`. To pass each one is a data-model refactor, and that is not S8. The PR body lists the members each class reads. The look helpers move once, in the L1/U1 step.
4. **No interface, no base class, no row registry.** Three concrete classes. `MainActivity` names each one.
5. **Direct Boot.** Constructors read no prefs and no files. `MainActivity` creates the rows in `onCreate` after the `ready` check (`MainActivity.kt:290-294`). Code that runs before `ready` must not touch a row field.
6. **Keep the late-callback guards** as they are (`isDestroyed`, `watchKey`, view tags, `appGeneration`). Do not add new guards in S8.
7. **Keep pure files pure.** `home/Apps.kt`, `home/Watch.kt` and `home/TopBar.kt` keep their JVM tests and do not change.
8. **No change to** preference keys, the `SettingsTransfer` format, manifest class names, layout XML, look values or key behaviour.

## 4. Shared utilities

| Utility | Where now | S8 decision |
|---|---|---|
| `openStream` | `home/WatchRow.kt:550`. Used by `screensaver/`, `wallpaper/Pickers.kt` and `MainActivity.kt:1223`. | **Extract** in S8c to a top-level function in `ui/Ui.kt`. It is not cards-row code. |
| `posters`, `posterIo` | `MainActivity.kt:191-194`. Used by `WatchRow`, `cue/CueView.kt:437-443` and `allapps/RecentWindows.kt:118`. | **Keep** in `MainActivity`. Cue and Recent apps must not depend on the cards row. `onTrimMemory` (`MainActivity.kt:527-530`) stays safe before `ready`. |
| `appsTitle`, `appScroll` | Lazy `findViewById` in `MainActivity.kt:225`, `:227`. Used by rows, `home/Ink.kt`, `home/Appearance.kt`, `settings/Rows.kt`. | **Keep.** They hold no state. |
| `appsInk`, `watchInk`, `iconInk` | `MainActivity.kt:626-630`. Written by `home/Ink.kt` and `home/Appearance.kt`. | **Keep.** They are look values and move with L1/U1. |
| `focusKey`, `cardKey` | `home/HomeNav.kt:69-71` | Keep. |
| `returnTo` (name clash), `openedFrom` | Property `MainActivity.kt:1110`, `:1107`. Extension `wallpaper/Pickers.kt:500`. | **Keep at Home level** in `MainActivity`. Tiles and cards both write them (`startApp`, HDMI inputs), and `onResume` and `onNewIntent` read them. S8a renames the property to `returnKey` to end the clash. The extension keeps its name. |
| `label`, `fittingLabel`, `pill`, `secondary`, `toast` | `MainActivity.kt:661`, `:1126`, `:1239-1250` | Keep. They need `fg`, `dark` and `glassActive()`. Move with L1/U1. |
| `ink`, `restInk`, `valueInk`, `focusInk`, `iconInk()`, `panelShadow` | `MainActivity.kt:849-858` | Keep. Move with L1/U1. |
| `holdFired` | `MainActivity.kt:215`, used by `home/HoldMenus.kt` | Keep. All rows share the hold state. |
| `dp` copies | `cue/CueViews.kt:29`, `cue/CueOverlay.kt:199` | Leave (U2, optional, not needed by S8). |
| `RowStyle`, `List.step` | `MainActivity.kt:842`, `:764` | Leave (U3). The rows do not use them. |

## 5. Steps

One branch `refactor/s8-components`, one PR, one commit per step (the S4b–S6 pattern). Each commit builds and passes the gates in section 6.

### S8a: Baseline and test debt

- **Findings:** T3, T1, T2 (members that stay in `MainActivity`).
- **Changes:**
  - `tools/focus-trace.sh` is already on `main`.
  - `CueSettingsCheck.kt:165`: use the class name `dev.plume.cue.CueSports$Shown`.
  - Device tests: change reflection to direct calls where the member stays in `MainActivity`. Make the member `internal` if it is `private`. Sites: `IconPacksCheck.kt:84-85`, `:104`, `:108` (`refreshApps`, `iconPack`); `AppPicturesCheck.kt:148` (`upload`); `CueSettingsCheck.kt:102` (`cueAdbEndpoint`, `cueAdbSocket`, `cueAdbDialog`).
  - Keep reflection for private members of other classes: `CueSports` (`CueSettingsCheck.kt:103`, `:165`) and `HomePress.previous` (`ActivityTest.kt:293`).
  - Rename property `returnTo` to `returnKey` (`MainActivity.kt:1110`, `:431`, `:592-593`; `home/AppRow.kt:321`, `:341`). `ActivityTest.kt:258-271` reads `returnKey` directly.
  - Find a device or emulator for device tests (see section 6). Run the affected device tests on `main` and record the result as the baseline.
- **Files:** `app/src/androidTest/java/dev/plume/*.kt`, `MainActivity.kt`, `home/AppRow.kt`, `tools/focus-trace.sh`.
- **Depends on:** nothing.
- **Acceptance:**
  - Smoke 4, 5 and 6 pass on the TV with the `main` build.
  - The S8 baseline is saved: perf numbers and the golden focus trace. The trace has personal titles, so it stays outside git.
  - `compileDebugAndroidTestKotlin` passes.

### S8b: Apps row as a class

- **Findings:** C1 (apps), N3 (`lastApp`), N4 (part), T2.
- **Changes:**
  - `home/AppRow.kt`: `class AppRow(a: MainActivity)` owns `appRow`, `lastApp`, `editing`, `grabbed` and `moveOnce`. `returnKey` and `openedFrom` stay in `MainActivity` (section 4). The 33 extensions become methods.
  - New methods: `viewFor(key): View?` (the tile lookup from `homeViewFor`) and `first(): View?`.
  - Callers change from `renderApps()` to `homeApps.render()`. This is about 70 call sites in `allapps/`, `home/HoldMenus.kt`, `home/Tiles.kt`, `home/TopBarEdit.kt`, `home/WatchRow.kt`, `remote/KeyPages.kt`, `settings/SettingsPanel.kt`, `wallpaper/` and `MainActivity.kt`.
  - `home/TopBarEdit.kt` reads `editing` and `moveOnce` through `homeApps` until S8d.
  - `settleRow` and `startApp` still read `a.watchRow` in this step. The step compiles, and S8c rewires them.
  - Device tests: `AppPicturesCheck.kt:180`, `:189` call `homeApps.render()`.
- **Depends on:** S8a.
- **Acceptance:**
  - No `MainActivity` field holds apps-row state.
  - `grep 'fun MainActivity\.' home/AppRow.kt` finds nothing.
  - Smoke 1, 2, 3 and 4 pass. The perf gate and the focus trace pass.

### S8c: Cards row as a class

- **Findings:** C1 (cards), N3 (`lastCard`), N4 (part), T2.
- **Changes:**
  - `home/WatchRow.kt`: `class WatchRow(a: MainActivity)` owns `watchRow`, `watchTitle`, `watchScroll`, `titleAlpha`, `rowOut`, `lastCard`, `cardSources`, `cardCurrent`, `watchList`, `watchKey`, `switching`, `switchX`, `switchY`, `cardsPage` and `loading`. The 31 extensions become methods.
  - New method `redraw()`: sets `watchKey = null`, then calls `showWatchNext(Cards(cardSources, cardCurrent, watchList))`. It replaces the two-line sequence at `settings/SettingsPanel.kt:278-279` and `wallpaper/WallpaperLoad.kt:167-168`.
  - New methods `viewFor(key)` and `first()`. `viewFor` keeps today's side effect: it calls `addCardsTo(at)` to build a card that is not yet built (`home/HomeNav.kt:77`).
  - `openStream` moves to `ui/Ui.kt`.
  - Readers outside the file change to `homeCards.x`:
    - `home/`: `HomeNav.kt`, `HomePages.kt`, `Ink.kt:61-62`, `Appearance.kt`, `HoldMenus.kt`, `AppRow.kt:350`.
    - Other folders: `settings/Rows.kt:61-62`, `settings/SettingsPanel.kt:267-279`, `:345-355`, `allapps/RecentWindows.kt:183`.
    - `MainActivity.kt:301-341` (view binds, focus and layout listeners), `:450`, `:484`, `:601`, `:1046-1056` (title pill, channel paging).
  - The two `cardsMode()` stay: the member at `home/Watch.kt:230`, and the extension at `home/WatchRow.kt:213`, which becomes a method.
- **Depends on:** S8b. `settleRow` reads `watchRow`, and cards call `startApp`.
- **Acceptance:**
  - No `MainActivity` field holds cards-row state.
  - `grep 'fun MainActivity\.' home/WatchRow.kt` finds nothing.
  - Smoke 2, 5 and 6 pass. The perf gate and the focus trace pass.

### S8d: Top bar as a class

- **Findings:** C3, N3 (`lastTop`), T2.
- **Changes:**
  - `git mv home/TopBarEdit.kt home/TopRow.kt`. `class TopRow(a: MainActivity)` owns `last` (was `lastTop`), `topTray`, `trayIcons`, `trayCount`, `trayName`, `trayHint`, `movingTop`, `topLive`, `topBefore`, `swapIn`, `swapOut`, `TOP_KEYS` and the `editing` getter (was `topEditing`, `MainActivity.kt:1090`). The extensions become methods.
  - `home/TopBar.kt` (pure) does not change.
  - New method `first(): View?`: `launcherSettings` if shown, else the first shown icon. This is today's fallback at `home/HomeNav.kt:25` and `home/TopBarEdit.kt:157`.
  - `last` is a public `var`. The focus listener at `MainActivity.kt:362` writes it.
  - `CueView` keeps its `MainActivity` constructor (C8). It writes `a.homeTop.last = cue` at `cue/CueView.kt:155`. It keeps the clear at `:308`: `if (a.homeTop.last === cue) a.homeTop.last = null`. The Cue pill keeps the top-bar focus slot (C7 is not in scope).
  - Callers of `shownTop()`, `topEditing` and other top-bar methods:
    - `MainActivity.kt:330`, `:347`, `:351`, `:470`, `:511`, `:595`, `:925`, `:1013`, `:1016`, `:1021`.
    - `home/HoldMenus.kt:68`; `home/HomeNav.kt:25`, `:31-34`.
    - `cue/CueView.kt:155`, `:307-308`, `:408`, `:604`, `:728`.
  - `editing` (apps-row edit) and `moveOnce` stay in `AppRow`. `TopRow` reads them through `a.homeApps`.
- **Depends on:** S8b. `pinnedInputs` and `togglePin` are `AppRow` methods.
- **Acceptance:**
  - No `MainActivity` field holds top-bar state.
  - Smoke 1, 3 and 9 pass.
  - Top bar edit mode works: move, add, remove, swap, undo.
  - The focus trace passes.

### S8e: Focus return and fallback

- **Findings:** N4, N5.
- **Changes:**
  - `homeViewFor(key)` = `homeApps.viewFor(key) ?: homeCards.viewFor(key)`. It no longer reads `appRow` or `watchList`. The key format does not change.
  - New function `homeFallback(preferred: View?): View?` in `home/HomeNav.kt`. It returns the preferred view if it is attached, shown (`isShown`) and focusable. Else it returns the first such view of `homeApps.first()`, `homeCards.first()` and `homeTop.first()`.
  - Overlays keep their focus. A restore caller does nothing while an overlay is open (settings panel, All apps, PIN, a hold menu, a picker). Each caller keeps today's overlay check, and the review checks each one.
  - Only the restore callers use `homeFallback`. Each caller passes today's target as `preferred`, so the default layout keeps today's focus:
    - `MainActivity.kt:602` (Home key, first tile).
    - `MainActivity.kt:1144` (close All apps, `allAppsButton`).
    - `settings/SettingsPanel.kt:207` (close settings, `launcherSettings`).
  - `homeNav` keeps its per-direction fallbacks (`home/HomeNav.kt:22-25`). Up goes to the top bar, Down goes to the title or the cards. A generic chain would change key behaviour. The only change: the top target is `homeTop.last ?: homeTop.first()`.
  - When the cards row is hidden, `homeNav` behaves as today: `cards` is null (`home/HomeNav.kt:23`), and Down from the apps row stays.
  - The apps-row wrap at `home/HomeNav.kt:41` stays. It is a row rule, not a fallback.
- **Depends on:** S8b, S8c, S8d.
- **Acceptance:**
  - The golden focus trace is identical to the S8a trace.
  - Smoke 1, 2, 7 and 8 pass: return to a tile, return to a card, close All apps, close settings.
  - Settings opened over All apps, closed with Back: focus stays in All apps.

### S8f: Cross-feature refreshes (C4, only where necessary)

- **Findings:** C4.
- **Changes:**
  - New `MainActivity.refreshHome()` holds the sequence at `wallpaper/WallpaperLoad.kt:163-169`: `applyTheme()`, clear `baked` and the glass tiles, `homeApps.render()`, `homeCards.redraw()`, `isl.style()`.
  - `wallpaper/WallpaperLoad.kt:163-169` calls `refreshHome()`.
  - `settings/SettingsPanel.kt` keeps its single-row calls, for example `homeApps.render()` after a row-size change. One row and one setting need no wrapper.
  - Update `design/archive/refactor-plan.md` ("Activity coupling left") and the status of `design/archive/architecture-audit.md` with the S8 result.
- **Depends on:** S8c.
- **Acceptance:**
  - Smoke 6 passes: glass Off, Frosted, Clear, and light/dark.
  - `wallpaper/` makes no call into row internals.

## 6. Verification gates

**Every step:**

- `./gradlew testDebugUnitTest lintDebug assembleRelease compileDebugAndroidTestKotlin` passes. Lint has 0 errors.
- `tools/pr-rules.sh` passes.
- APK size grows by no more than 2 KB for each step and 6 KB for S8 in total, against the S8a build.
- `git diff --color-moved` shows mostly moved blocks.
- Install the release APK on the TV and run the smoke tests that the step names (refactor plan smoke list).
- Use the `hid` remote for Home. Check the focused node before each OK.

**Perf gate** at S8b, S8c and S8d. Use the refactor plan method, in the same TV session as the S8a build:

| Metric | Pass |
|---|---|
| App-row jank (median of 3) | ≤ S8a + 1 point |
| TOTAL PSS after fresh start (median of 3) | ≤ S8a + 2 MB |
| Warm start, `am start -W` HOME (median of 5) | ≤ S8a + 10 ms |

**Golden focus trace** at S8b, S8c, S8d and S8e. The `tools/focus-trace.sh` output is identical to S8a. Lines for apps installed or removed since S8a are the only exception.

**Device tests:** compile is not enough, because reflection and view lookups fail only at run time. Run the affected device tests (`ActivityTest`, `AppPicturesCheck`, `IconPacksCheck`, `CueSettingsCheck`) on an emulator or a spare device at S8a, after S8d and at the final gate. Never install a debug build on the TV: it cannot install over the release-signed Plume without data loss. If no emulator or device is available, record that the device tests did not run.

**Review:** a Sonnet review of the branch before merge. A Codex review when the PR is marked ready.

## 7. Risks

| Risk | Control |
|---|---|
| A rebuild trigger stops reaching a row (package change, glass change, `recreate()`, icon pack). | Smoke 4 and 6 at S8b, S8c and S8f. Refactor plan review focus 3. |
| Focus memory is lost after a rebuild. | Rows keep their fields across `render()`. Focus trace at each step. |
| Code reads a row field before `ready`. | Design rule 5. The review checks each constructor and each lifecycle method. |
| Device tests fail only at run time. | `compileDebugAndroidTestKotlin` in each step. Direct calls in place of reflection. |
| About 70 call sites change in S8b. | Mechanical edit from compile errors (the S5/S6 mover pattern). No logic change. |

## 8. Not in S8

- Look values, ink fields and helpers, type scale (L1–L6, U1, U3).
- Navigation as an ordered list of rows, key hooks (N1, N2, N8).
- Layout XML, absent rows, row placement (C2, C5, C6).
- Rebuild without `recreate()` (N6). Cache keys (R1, R2).
- Settings, wallpaper, PIN, setup and update state (C9).
- `dp` copies (U2), the `SnapScrollView` bypass (U4).
- Clock independence. The clock stays fixed in `activity_main.xml`, and Cue (`cue/CueView.kt:399`) and settings read `R.id.clock`. Deferred to S9.

## 9. Review result

**External review (applied after approval):** `returnKey` and `openedFrom` stay at Home level. Focus restore checks attached, shown and focusable, and keeps overlay focus. Device tests run on an emulator or device, not compile only. Clock independence is deferred to S9.

**Sonnet review:** an independent Sonnet review checked about 30 references against the code. Verdict: ready with fixes. Applied:

- `posters` and `posterIo` stay in `MainActivity`. Cue (`cue/CueView.kt:437-443`) and Recent apps (`allapps/RecentWindows.kt:118`) use them. This also keeps `onTrimMemory` safe before `ready`.
- Wrong Cue references removed from S8c (`cue/CueView.kt:46` is an import, `:468` a local).
- `watchInk`, `appsInk`, `iconInk`, `appsTitle` and `appScroll` stay in `MainActivity`.
- Rule 3: the classes take `MainActivity`, with the shared members listed.
- `topEditing` and the `shownTop()` callers added to S8d. The `lastTop` clear in `CueView` kept.
- `redraw()` sets `watchKey = null`.
- S8e: `homeFallback` only for restore callers. `homeNav` keeps its per-direction fallbacks. `viewFor` keeps the lazy card build.
- The `returnTo` rename moved from S8a into the S8b move.
- T2: the full list of reflection sites.
- N4 marked as a deliberate partial.
- Long sentences split.

## 10. Results

All six steps are merged to `main` (PR #357, rebase). The step commits are `06333de4` (S8a), `708d45ca` (S8b), `decfde40` (S8c), `3f77e17f` (S8d), `47f13d8e` (S8e) and `060887ad` (S8f).

| Step | Commit | APK (B) |
|---|---|---|
| Baseline (`main` 5511aa7c) | — | 579,310 |
| S8a: device tests, `returnKey`, focus trace script | `06333de4` | 579,310 |
| S8b: `AppRow` class | `708d45ca` | 579,878 |
| S8c: `WatchRow` class | `decfde40` | 580,474 |
| S8d: `TopRow` class | `3f77e17f` | 580,586 |
| S8e: return keys, `homeFallback` | `47f13d8e` | 580,790 |
| S8f: `refreshHome()` | `060887ad` | 580,818 |

Total APK growth: +1,508 B (budget 6 KB). Each step is below +2 KB.

**Build gates (every step):** `compileDebugAndroidTestKotlin`, `testDebugUnitTest` and `assembleRelease` pass. Final: `lintDebug` has 0 errors. `tools/pr-rules.sh` has one warning: no `CHANGELOG.md` entry. Users see no change, so no entry is needed.

**TV gates** (same TV, same session as the baseline):

| Metric | Baseline | After S8d | Final (S8f) | Pass limit |
|---|---|---|---|---|
| App-row jank, median of 3 | 0.19 % | 0.19 % | 0.19 % | ≤ 1.19 % |
| TOTAL PSS, median of 3 | 49,181 KB | 49,532 KB | 47,306 KB | ≤ 51,229 KB |
| Warm start, median of 5 | 135 ms | 131 ms | 136 ms | ≤ 145 ms |
| Golden focus trace (41 lines) | saved | identical | identical | identical |

**Smoke tests (final build):**

- Smoke 1 (Home focus, Up/Down between rows): pass.
- Smoke 2, tile: open Alder, Home returns to the Alder tile. Pass.
- Smoke 2, card: open the second card, Home returns to that card. Pass.
- Smoke 7: All apps opens, Back closes it, focus returns to the All apps icon. Pass.
- No crash and no ANR in logcat.

**Not run:**

- Smoke 4 (reorder, hide, HDMI pin) and smoke 6 (glass Off/Frosted/Clear, light/dark). They change the user's settings. The glass value is on a sub-page, and the plan did not cover that path. Smoke 4 and 6 are still open from T3. Run them once by hand before merge.
- Smoke 3 (hold menus), 8 (settings pages), 9 (Cue timer), 10 (backup and restore).
- Smoke 5 is partial. The cards row is present, but the title pill did not take focus on this TV (source mode is not "by title"), so the source switch was not tested.
- Device tests (`ActivityTest`, `AppPicturesCheck`, `IconPacksCheck`, `CueSettingsCheck`): they compile, but did not run. No emulator or spare device is installed. A debug build must not go on the TV.
- Weather text was not in the screen dump. The baseline did not check it either.

**Final review (Sonnet):** merge-ready. Fixed in the step commits:

- `TopRow.barIcon()` used `first()!!`. It now falls back to `launcherSettings`, as before, so it cannot crash.
- Two comments in `refreshHome()` and `ui/Ui.kt` corrected.

Accepted behaviour notes (default layout unchanged):

- Home with an empty apps row now focuses the first card or top icon. Before, nothing was focused.
- If the All apps icon is removed from the bar, closing All apps focuses the first tile. Before, focus was not set.
- On the Home path, the cards scroll resets when focus does not return to the saved card. This is the same as before.

**Differences from the plan:**

- `decode` moved to `ui/Ui.kt` with `openStream`, because `decode` calls `openStream`, and Cue and Recent apps use `decode`.
- `homeFallback` is a top-level function that takes the three rows. It is not a `MainActivity` extension (refactor plan rule 6).
- `design/archive/refactor-plan.md` and `design/archive/architecture-audit.md` are merged on `main` (#346, #355) and archived in `design/archive/`. They are not updated here.

## 11. Closeout verification (2026-12-11)

The branch was rebased on `main` after #346 and #355 merged. The app code is byte-identical to the reviewed head. The step commits kept their order; their hashes changed.

**Gates, re-run on the rebased branch:** 322 unit tests pass, 0 failures. Lint 0 errors, 117 warnings. `compileDebugAndroidTestKotlin` passes. Release APK 580,818 B.

**TV, release build, `adb` only.** The app on the TV matched the built APK by SHA-256. Settings were saved with the app's own Backup page before the tests, and restored after them. A final save matched the "before" file in all 14 keys.

| Test | Result |
|---|---|
| Smoke 4: Move, Remove from row, HDMI pin, restart | **Pass.** The order, the hidden apps and the pin survived `am force-stop` and a new start. Unpinning works. |
| Smoke 6: glass Off/Frosted/Clear, Light and Dark | **Pass.** The rows rebuild and the text colour follows the theme. Issue #351 is unchanged. |
| Smoke 8 (part): Style, Shows row and Backup pages | **Pass.** They open, and Back returns to the opening row. |
| Smoke 5: source pill and channel paging | **Partial, open.** The cards row renders and takes D-pad focus. The title pill does not take focus in the current source mode. No card had two channels. |
| Device tests | **Not run.** No emulator exists, and a debug build cannot replace the release-signed app on the TV. |

**Findings from the closeout:**

- `Restore backup` does not restore the HDMI pin, because `SettingsTransfer` has no `inputs_pinned` key. This is pre-existing and not caused by S8. The pin was restored by hand.
- **Known verification gap:** after Move then Remove on the same tile with fast synthetic keys, the D-pad stopped until Home. Two attempts with normal key timing did not reproduce it. Logcat had no crash and no ANR. No automated test covers this path (T4), so the gap stays open.

**Review:** an independent review by a different model (DeepSeek high, read-only) checked the diff against the acceptance rules. Verdict: merge-ready, no findings.

# S7: Architecture and theme readiness audit

> **Archived:** completed audit; kept for history in `design/archive/`.
> **Status:** final. Reviewed and merged in PR #355. Audit only. No application code changed.
> **Baseline:** `main` at `5511aa7c` (S6 complete). All line numbers refer to that commit.
> **Paths:** relative to `app/src/main/java/dev/plume/` unless a path starts with `app/` or `.github/`.

## 1. Scope and method

- **Goal:** find what must change before two later phases:
  - **Component independence:** each Home component owns its views and state.
  - **Theme engine (Level 1):** a code-free theme (layout document, styles, assets) places native components and sets their look.
- **Inputs:** PR #346 and `design/archive/refactor-plan.md` (branch `docs/refactor-plan`), merged PRs #347–#354, the code on `main`.
- **Method:** four read-only audits ran in parallel (coupling, components and look values, D-pad and lifecycle, performance and debt). The main session checked the key lines again and set the severity. No build or TV test ran for this audit.

**Severity:**

| Level | Meaning |
|---|---|
| **P0** | Blocks component independence or the theme engine. Fix first. |
| **P1** | Fix before or early in theme work. High regression risk if left. |
| **P2** | Optional improvement, or a fact to keep in mind. |

**Type:** **Necessary** = theme work cannot be correct without it. **Optional** = it makes the work cleaner or cheaper.

## 2. Summary

- S0–S6 split `MainActivity.kt` by **file**, not by **dependency**. 347 `internal fun MainActivity.x()` extensions in 20 files still read and write Activity state.
- Only the All apps components (`AllApps`, `RecentApps`, `RecentWindows`) and `CueView` are classes that own state. No class owns the apps row, the cards row, the top bar or the clock.
- The Home layout is fixed in `activity_main.xml`. Navigation, focus memory, ink and row placement name each row directly.
- There is no single source for look values. Colours, sizes and glass values are in 5 places.
- Performance, memory and APK size are in good condition (S6 gate: jank median 0.19 %, PSS 54.8 MB, APK 579,286 B). The main risk for themes is cache keys that do not include the theme.
- 4 findings are P0 (C1, C2, L1, N1). All 4 are necessary. Section 10 gives the order.

## 3. Component dependencies, state ownership, coupling to `MainActivity`

| ID | Sev | Type | Finding | Evidence |
|---|---|---|---|---|
| C1 | **P0** | Necessary | No Home row owns its views or state. The row views are `lateinit` fields on `MainActivity`. Row state (focus memory, cards state, row offset) is also on `MainActivity`. A layout document can only place components that own their views. | `MainActivity.kt:207-229` (cards state, `appRow`, `watchRow`, `watchTitle`, `appScroll`, `watchScroll`, `rowOut`); `MainActivity.kt:210-214` (`lastTop`, `lastApp`, `lastCard`, `editing`, `grabbed`); extensions: `home/AppRow.kt` 33, `home/WatchRow.kt` 31, `home/TopBarEdit.kt` 33 |
| C2 | **P0** | Necessary | The Home layout is fixed XML, and many files find Home views by id. A row cannot be absent or appear twice. `onCreate` reads every row without a null check. | `res/layout/activity_main.xml` (one clock, one apps row, one cards row, 9 top-bar icons); `MainActivity.kt:301-308`; `R.id.clock` read in `home/Appearance.kt:58`, `home/Ink.kt:46`, `home/HomePages.kt:54`, `settings/SettingsPanel.kt:232`, `settings/Rows.kt:58`, `cue/CueView.kt:399` |
| C3 | P1 | Necessary | The top bar is a fixed set of ids. Its edit state lives on `MainActivity`. A theme cannot place the bar or its icons. Level 1 can start with a fixed bar and place only the rows, so this is not a P0. | `MainActivity.kt:1069` (`TOP_KEYS`); `MainActivity.kt:1079-1090` (`topTray` … `topEditing`); `home/TopBarEdit.kt:157` |
| C4 | P1 | Necessary | Features call each other's view code directly. The wallpaper code rebuilds Home rows. Settings code moves Home rows. Rule 7 of the refactor plan says `MainActivity` must make these calls. | `wallpaper/WallpaperLoad.kt:163-168` (`applyTheme`, `renderApps`, `showWatchNext`); `settings/SettingsPanel.kt:233`, `:268`, `:301` (`fitInk`, `placeRow`, `applyGlass`) |
| C5 | P1 | Necessary | The two rows are placed relative to each other in code. | `home/WatchRow.kt:267` (`placeRow` reads `watchScroll` and `appScroll` bottoms) |
| C6 | P1 | Necessary | Settings spotlight areas are fixed to clock, apps and shows. | `MainActivity.kt:1276` (`AREA_CLOCK`); `settings/Rows.kt:55-64` |
| C7 | P1 | Optional | The Cue pill uses the top-bar focus slot and the clock's parent. A moved clock moves the pill. | `cue/CueView.kt:155`, `:308` (`lastTop`); `cue/CueView.kt:399` |
| C8 | P2 | Optional | The S5a classes take the whole `MainActivity`. This is the agreed S5a pattern. It prevents JVM tests of the classes, but it does not block themes. | `allapps/AllApps.kt:27`, `allapps/RecentApps.kt:51`, `allapps/RecentWindows.kt:43`, `cue/CueView.kt:71` |
| C9 | P2 | Optional | Settings, PIN, setup and update state are still Activity fields. They are not Home components, so they do not block Level 1. | `MainActivity.kt:564-569`, `:752-775` |

## 4. Reusable components and shared UI utilities

**Use these as they are (no change needed):**

- `ui/Glass.kt`: `GlassLayer`, `GlassDrawable`, `GlassBox`, `GlassStyle`.
- `ui/SnapScrollView.kt`: the held-key glide for horizontal rows.
- `ui/FittingLabel.kt`, `ui/CrossfadeLabel.kt`, `ui/OptionArt.kt`, `ui/Qr.kt`.
- `home/Tiles.kt:274` `style()` and `:314` `rimCard()`: one tile look for tiles, pills and the Cue pill.
- `settings/Rows.kt`: one builder for settings rows.
- `home/Watch.kt:99` `Watch`, `home/Apps.kt`: data with no Views, covered by JVM tests.

| ID | Sev | Type | Finding | Evidence |
|---|---|---|---|---|
| U1 | P1 | Necessary | Shared view helpers are reachable only through `MainActivity`. Code in `cue/` and `ui/` cannot read the theme ink without the Activity. | `MainActivity.kt:849-858` (`ink`, `restInk`, `valueInk`, `focusInk`, `iconInk`, `panelShadow`); `:1126` `pill`; `:1239` `secondary`; `:1242` `fittingLabel`; `:1250` `label`; `:216-217` `dark`, `fg` |
| U2 | P1 | Necessary | Two private copies of `dp`. A theme scale change in `ui/Ui.kt` would not reach Cue. | `ui/Ui.kt:5`; copies at `cue/CueViews.kt:29`, `cue/CueOverlay.kt:199` |
| U3 | P2 | Optional | `RowStyle` is a settings row model nested in `MainActivity`. Five files import it from there. The name can be confused with theme styles. | `MainActivity.kt:842`; imports in `settings/Rows.kt:47`, `settings/SettingsPanel.kt:147` and 3 more |
| U4 | P2 | Optional | `SnapScrollView` is the standard for horizontal rows, but one call goes around its glide. | `home/WatchRow.kt:436` (`smoothScrollTo(0, 0)`) |

## 5. Hardcoded layouts, dimensions, colours and look values

**Counts** (`grep -o` occurrences over `app/src/main/java/dev/plume`, approximate). The patterns: `dp\(\d+\)`; `0x[0-9A-Fa-f]{8}` plus `Color\.[A-Z_]+`; `setDuration(` plus `duration =`.

| Kind | Count | Top files |
|---|---|---|
| `dp(<literal>)` | 428 | `wallpaper/Pickers.kt` 104, `settings/Rows.kt` 61, `home/TopBarEdit.kt` 29 |
| Colour literals (`0xAARRGGBB`, `Color.*`) | 134 | `MainActivity.kt` 25, `home/Tiles.kt` 18, `home/Ink.kt` 13 |
| Animation durations | 50 | `home/WatchRow.kt` 7, `cue/CueView.kt` 7 |
| Lines with literal dp/sp/#colour in layout XML | 140 | `activity_main.xml` 111, `cue_body.xml` 29 |
| `colors.xml` / `dimens.xml` | 0 | `res/values` has only `ids.xml` and strings |

| ID | Sev | Type | Finding | Evidence |
|---|---|---|---|---|
| L1 | **P0** | Necessary | No single source for look values. The dark palette is in the companion, the light palette is literal in `applyTheme`, the text alpha ladder is in `MainActivity`, and glass values are a compile-time enum. A theme has no one place to write to. | `MainActivity.kt:1351-1366` (`DARK_BG`, `DARK_CARD`, `RIM_*`, `BANNER_DIM`); `home/Appearance.kt:71`, `:78-80`; `MainActivity.kt:850-857`; `ui/Glass.kt:136-137` |
| L2 | P1 | Necessary | The light ground colour repeats outside `applyTheme`. | `res/layout/activity_main.xml:7` (`#F3F5F7`); `home/Appearance.kt:80` |
| L3 | P1 | Necessary | The Cue pill has its own palette. Rule "one alert, one design" needs it to follow the Home palette. | `cue/CueOverlay.kt:119`, `:122` |
| L4 | P1 | Necessary | The screen margin `dp(96)` repeats in the apps row and All apps. A theme margin would miss All apps. | `home/AppRow.kt:150`; `allapps/AllApps.kt:70-71` |
| L5 | P1 | Necessary | No type scale. Callers pass literal text sizes and repeat the font name. | `label(text, 13f…16f)` in `settings/Rows.kt:91`, `home/WatchRow.kt:330`, `cue/CueViews.kt:71`; `"sans-serif-medium"` in `settings/Rows.kt:92`, `wallpaper/Pickers.kt:110`, `allapps/AllApps.kt:103` |
| L6 | P1 | Optional | Corner radii are numbers at each call of `style()`. | `home/Tiles.kt:274`; callers `MainActivity.kt:1131`, `cue/CueView.kt:151` |
| L7 | P2 | Optional | Settings row sizes are literal in each builder. | `settings/Rows.kt:72-78`, `:188-189` |
| L8 | P2 | Optional | Animation durations are literal. Level 1 does not theme motion. | `home/Tiles.kt:94`; `cue/CueOverlay.kt:182` |
| L9 | P2 | Optional | Brand colours are app data, not theme data. Keep them. | `home/Tiles.kt:385-397` |

**Smallest fix for L1:** one plain holder of look values, filled by `applyTheme`, read by all callers. No new library, no token framework, no `colors.xml` rewrite. XML values (L2) can stay if `applyTheme` sets them in code.

## 6. D-pad navigation, focus management, lifecycle

| ID | Sev | Type | Finding | Evidence |
|---|---|---|---|---|
| N1 | **P0** | Necessary | `homeNav` is one `when` on view identity. The row order (Cue pill, top bar, apps, title, cards) is fixed. Each Up/Down target names a field. An added row gets no rule and falls to Android's geometric search. | `home/HomeNav.kt:20-61` (Cue pill `:29`; order at `:30`, `:37`, `:44`, `:49`; fallback `:59`) |
| N2 | P1 | Necessary | Home key hooks in `routeKey` name the title pill and the cards row. They fail if a theme moves or removes those rows. | `MainActivity.kt:1046` (title pill); `MainActivity.kt:1052-1056` (channel paging) |
| N3 | P1 | Necessary | Focus memory is one field per fixed row. The Cue pill shares the top-bar slot. | `MainActivity.kt:210-212`; written at `home/AppRow.kt:120`, `home/WatchRow.kt:345`, `cue/CueView.kt:155` |
| N4 | P1 | Necessary | The return-to-tile key has no row id. `homeViewFor` looks only in the apps row and the cards list. | `home/HomeNav.kt:69-80`; `MainActivity.kt:1107-1110` (`openedFrom`, `returnTo`) |
| N5 | P1 | Necessary | Focus restore falls back to fixed view ids. If a theme hides that view, focus is lost. | `home/HomeNav.kt:25`; `settings/SettingsPanel.kt:207`; `MainActivity.kt:1144` |
| N6 | P1 | Necessary | A dark/light flip and the theme setting call `recreate()`. `recreate()` drops all focus memory. A layout change must rebuild and keep a focus key, not recreate. | `MainActivity.kt:444`, `:479`; `settings/SettingsPanel.kt:249`; `home/Appearance.kt:69` |
| N7 | P1 | Optional | Overlay key routing is an ordered `if` chain on 8 modal flags. It works, but each new modal layer is added by hand. Keep the chain. Do not add a framework. | `MainActivity.kt:987-1061` |
| N8 | P1 | Necessary | The cards row show/hide rule (`always` / `down` / `never`) couples navigation, layout and an invisible stand-in card. | `home/HomeNav.kt:23`; `home/WatchRow.kt:255`, `:270-279` |
| N9 | P2 | Optional | `settleRow` names the cards row directly. | `home/AppRow.kt:348` |
| N10 | P2 | Optional | Settings Left/Right reads a lambda from `View.tag`. Tiles use `tag` as the focus key. Theme-built views must not use `tag` for other data. | `MainActivity.kt:1038-1049`; `home/HomeNav.kt:71` |

**Correct now (keep):**

- Direct Boot: `onCreate` returns before unlock, and `ready` gates keys and `onResume` (`MainActivity.kt:285-293`, `:988`). A theme loader must run only after `ready`.
- Receivers register and unregister in pairs (`MainActivity.kt:289`/`:535`, `:395`/`:539`).
- Late callbacks check `isDestroyed` or a generation (`MainActivity.kt:259-260`, `home/WatchRow.kt:86`). A layout rebuild needs the same generation check.

## 7. Architecture limits for Level 1 themes

Four limits block Level 1. The first three are P0. The fourth (N6) is P1, but every theme switch meets it.

1. **Rows are not components** (C1, C2; the top bar C3 later). A layout document has nothing to place.
2. **Navigation is fixed to one order** (N1). Reorder or hide breaks D-pad.
3. **Look values have no single source** (L1). A theme has nothing to write to.
4. **The only rebuild path is `recreate()`** (N6, P1). A theme switch loses focus.

Not limits (no change needed for Level 1):

- Zero dependencies. `org.json` is in the platform, so a JSON layout costs 0 B of libraries.
- Overlays (All apps, settings) are outside the Level 1 Home scope.
- Singletons (`Cue*`, `IconPacks`, `TopBar`) are fine while each component exists once.

## 8. Performance, memory, APK size, regression risk

| ID | Sev | Type | Finding | Evidence |
|---|---|---|---|---|
| R1 | P1 | Necessary | The `baked` tile bitmap cache has no limit. Only a glass-look change (or `recreate()`) clears it. The card keys hold radius and tint, but the sheen key holds only the radius. A theme with a new sheen colour shows old sheen, and each theme adds entries that stay in memory. | `MainActivity.kt:1236`; cleared only at `wallpaper/WallpaperLoad.kt:164`; keys at `home/Tiles.kt:280-282` |
| R2 | P1 | Necessary | The rebuild test checks only the glass look. A theme change with the same glass look does not rebuild tiles. | `wallpaper/WallpaperLoad.kt:162` (`was?.first != look`) |
| R3 | P2 | Optional | `GLYPHS` and `ACCENTS` are static maps keyed by package. They hold only the app's own icon (icon pack art does not use them), and a package event clears the entry. Correct today. A theme must not put theme-dependent bitmaps in them. | `MainActivity.kt:1425`, `:1427`, `:248`; `home/Tiles.kt:239` |
| R4 | P2 | Optional | `applyGlass` blurs and rebuilds both rows on the UI thread. A theme switch must apply all values first, then rebuild once. | `wallpaper/WallpaperLoad.kt:141-170` |
| R5 | P2 | Optional | Five bitmap caches with own budgets (about 28 MB), no `onTrimMemory`. Add a hook only if the layout editor preview needs more memory. | `MainActivity.kt:187`, `:194`; `allapps/RecentPreviews.kt:22`; `allapps/RecentWindows.kt:48` |
| R6 | P2 | Optional | Three `.commit()` calls on the main thread. A theme file must be parsed once and kept in memory. | `settings/SettingsPanel.kt:394`; `settings/SettingsTransfer.kt:177`; `setup/HomeAlarm.kt:37` |
| R7 | P2 | Optional | The CI APK size check only warns above 10,240 B. The plan budget was 6 KB in total. Keep a budget in each theme PR body. | `.github/workflows/pr.yml:49-51` |

Release build has R8 and resource shrinking on (`app/build.gradle.kts:71-73`).

## 9. Tests and technical debt from S0–S6

| ID | Sev | Type | Finding | Evidence |
|---|---|---|---|---|
| T1 | P1 | Necessary | A device test loads a class by its old name. `CueSports` moved to package `dev.plume.cue` in S1, so this line throws `ClassNotFoundException` at run time. | `app/src/androidTest/java/dev/plume/CueSettingsCheck.kt:165` (`"dev.plume.CueSports\$Shown"`) |
| T2 | P1 | Necessary | Device tests still read fields by name. When rows become classes, these fields move and the tests fail only at run time. Device tests were never run after S4–S6. | `ActivityTest.kt:258` (`returnTo`), `:293`; `AppPicturesCheck.kt:148`; `CueSettingsCheck.kt:102-103`; `IconPacksCheck.kt:84-85`, `:104`, `:108` (all in `app/src/androidTest/java/dev/plume/`) |
| T3 | P1 | Necessary | Smoke tests 4 (reorder, hide, HDMI pin), 5 (Continue Watching source and paging) and 6 (glass and light/dark after S4b/S4g) never ran. The row-class work changes this code. Run them once before that work starts. | `design/archive/refactor-plan.md` "Tests not run" |
| T4 | P1 | Necessary | No test covers view code: rows, tiles, `Baked`, focus memory, rebuild triggers. Add JVM tests only for new pure code (layout parse, value resolve, navigation order). Keep the golden focus trace as the TV check. | 38 test files in `app/src/test`, all pure logic |
| T5 | P2 | Optional | Lint baseline entry points to `MainActivity.kt` line 2934. The code is now at `home/TopBarEdit.kt:346`. Lint matches by text, not line, so this is cosmetic. | `app/lint-baseline.xml:30-34` |
| T6 | P2 | Optional | Weather line, wallpaper apply and cold start were never checked during the refactor. | `design/archive/refactor-plan.md` "Tests not run" |
| T7 | P2 | Optional | No `TODO`, `FIXME` or `HACK` comments. Known limits use `ponytail:` notes. | `MainActivity.kt:1235` |

## 10. What to resolve, and in which order

### Before component independence (S8)

Necessary:

1. **T3** Run smoke 4, 5 and 6 on the TV. This gives a known-good start.
2. **T1** Fix the stale class name in `CueSettingsCheck.kt:165`.
3. **C1, C3** Turn the apps row, the cards row and then the top bar into classes that own their views and state (the S5a pattern). Move `lastApp`, `lastCard`, `lastTop`, `returnTo`, `openedFrom` and the cards state into them.
4. **N3, N4, N5** Focus memory per row; return key = row id + item key; restore falls back to the first visible row, not a fixed id.
5. **T2** Change the device tests to call the new classes directly. Run `compileDebugAndroidTestKotlin` after each step.

Optional: C4 (route cross-feature rebuilds through `MainActivity`), U2 (delete `dp` copies).

### Before the theme engine

Necessary:

1. **C2** Components create or receive their own views. `onCreate` accepts an absent row.
2. **N1, N2, N8** Navigation reads a plain ordered `List<View>` of visible rows. Left/Right edge rules and key hooks stay in the existing row code. No row interface. Start with no behaviour change: the list is top bar, apps, title, cards, and the Cue pill keeps its rule.
3. **L1, U1** One holder for look values (palette, ink ladder, glass numbers), filled by `applyTheme`. Move the ink helpers out of `MainActivity`.
4. **N6** A rebuild path that keeps a focus key, used for theme and layout changes in place of `recreate()`.
5. **R1, R2** Add a theme revision to the `baked` key and to the rebuild check.
6. **C5, C6** Row position and settings areas come from the layout, not from code.

Optional: L3–L6 (Cue palette, shared margin, type scale, radius roles), N7, R4–R7, T5.

### Do not do

- No interfaces, DI, event buses or manager layers (refactor plan rule).
- No token framework or style library. One holder of values is enough.
- No `colors.xml`/`dimens.xml` rewrite unless the theme must change XML values that code cannot set.
- No motion theming in Level 1 (L8).
- No unified executor or cache manager until a measurement shows a need (R5).

### Gates for each step

Keep the refactor-plan gates: unit tests, lint 0 errors, `pr-rules.sh`, APK budget, and the TV perf gate (jank, PSS, warm start) plus the golden focus trace at the row-class and navigation steps.

## 11. Review

- An independent review (Sonnet, read-only) checked each finding against the code before this file was final.

## 12. Review result

Verdict: ready with fixes. Applied:

- R1: key lines corrected to `home/Tiles.kt:280-282`. Finding narrowed: card keys hold radius and tint; the sheen key does not.
- R3: was "icon pack change keeps old glyphs". False: the caches hold only the app's own icon. Now P2, optional.
- Counts: method stated (`grep -o` occurrences). `dp(<literal>)` corrected from 279 to 428; colour literals to 134.
- C3: P0 to P1. Level 1 can place the rows first and keep the top bar fixed. P0 count is now 4.
- Section 7: N6 marked P1.
- N1: the Cue pill rule added.
- Section 10: navigation uses a plain list, no row interface.
- T5: baseline lines corrected; lint matches by text, so cosmetic.

Confirmed by the review: T1 (`ClassNotFoundException`, correct name `dev.plume.cue.CueSports$Shown`), T2, all other line references.

**Closeout corrections** (checked again against `5511aa7c` before merge):

- Section 2: extension count corrected from "about 390 in 21 files" to 347 in 20 files.
- Section 5: the per-file `dp` counts were wrong (Pickers 53 → 104, Rows 40 → 61, WatchRow 23 → TopBarEdit 29). The colour count was 138; it is 134 by the stated pattern, and the top files are `MainActivity.kt` 25, `home/Tiles.kt` 18, `home/Ink.kt` 13.
- Section 5: the XML count 140 reproduces exactly (`activity_main.xml` 111, `cue_body.xml` 29). The animation count 50 reproduces as 38 `setDuration(` plus 12 `duration =`.
- Section 3: the extension counts per row file reproduce (AppRow 33, WatchRow 31, TopBarEdit 33).

## 13. S8 result (2026-12-11)

PR #357 (`refactor/s8-components`, rebased on `main` before merge, one commit per step).

**Resolved:** C1 (rows own their views and state), C3 (top bar is `TopRow`), N3 (focus memory in the rows), N4 (partial, by design: each row resolves its own return keys), N5 (`homeFallback` for restore), T1 (device-test class name), T2 (device tests call members directly), C4 (the wallpaper path calls `MainActivity.refreshHome()` only).

**Measured after S8:** `MainActivity.kt` 1,373 lines; 250 `internal fun MainActivity.x()` extensions in 17 files (before: 347 in 20); 123 `internal` members (before: 152). Release APK +1,508 B.

**Still open before the theme engine**, checked on the rebased branch:

- **C2:** the layout is fixed XML. `R.id.clock` is read in 12 places. The row binds have no null check.
- **N1:** `home/HomeNav.kt:20-61` is one `when` on view identity.
- **N2:** `routeKey` names the title pill and the cards row.
- **N8:** the cards show/hide rule (`always` / `down` / `never`) is unchanged.
- **L1, U1:** the ink helpers and `pill` are still on `MainActivity`; the palettes are split between the companion, `applyTheme` and `ui/Glass.kt`.
- **N6:** `recreate()` at 7 sites (3 in `MainActivity`, 2 in `settings/SettingsPanel.kt`, 1 each in `settings/Backup.kt` and `wallpaper/WallpaperLoad.kt`).
- **R1:** the `Baked` sheen key holds the radius only. **R2:** the rebuild check compares the glass look only.
- **C5, C6:** row placement reads the other row's scroll view; the spotlight areas are fixed ids.

**Test status:**

- **T3:** partly open. Smoke 4 (reorder, hide, HDMI pin, restart) and smoke 6 (glass Off/Frosted/Clear × light/dark) ran on the S8 build and passed. Smoke 5 is partial: the title pill did not take focus in the current source mode, and no card had two channels.
- **T4:** open. No test covers view code.
- **Device tests:** compile, not run. No emulator exists and a debug build cannot replace the release-signed app.

# Theme engine v2: audit of S9 and a smaller plan

Status: **complete under the approved criteria (2026-12-15).** Decisions recorded in §12. T0–T5b implementation is complete on `main`; final stabilization and physical TV acceptance for PR #412 (merged as `db4a5203`) are recorded in `design/theme-engine-v2-baseline.md` §8.5–8.7. No release published.

Baseline: `main` at `08d0d9a4` (S0–S8, S9a, gate tools). PR #363 is read at its local tip `24a77c98`
(`.worktrees/intg`); `origin/refactor/s9-engine` is three commits behind it (`384bb45f`).

Line numbers are "main" (`08d0d9a4`) or "S9" (`24a77c98`). Each finding is marked
**Defect** (confirmed by code or by a TV measurement), **Risk** (possible, not shown) or
**Unverified** (a claim this plan relies on that T0 or a test must still prove).

**Revision 2 changes** (review of revision 1):

| # | Review point | Change |
|---|---|---|
| 1 | Do not assume `recreate()` fixes memory | §5 is now a measured decision in T0, with an ownership audit (§2.6) and an object-count method |
| 2 | Type vs identity | Nodes carry `id` (instance) and `component` (type); §4.3 |
| 3 | Navigation edge cases | §4.5 ports Android's `FocusFinder` candidate and beam rules and defines overlap, nesting, scroll, hidden and edge behaviour. One Classic difference found; it needs your decision (§12). |
| 4 | Defaults vs locks | Theme values are defaults; `lock` makes them fixed; §4.6 |
| 5 | Mandatory top bar | Dropped. Settings access is guaranteed by the engine; §4.7 |
| 6 | 30 KB budget | Now a tracked target; the gates on speed, memory and regressions stay strict; §9 |
| 7 | Crash guard | Redesigned for process death, repeated failure and a failing Classic; §4.8 |
| 8 | Parallel PRs | File map shows every code PR overlaps: all PRs are serial; §8.1 |
| 9 | Property combinations | A full rule table; invalid combinations are refused; §4.4 |

---

## 1. Recommendation

1. **Close PR #363 unmerged** after pushing its three local commits and tagging the tip. Recover its good
   parts through small serial PRs (§8).
2. **Choose the switch method by measurement in T0**, not by assumption. `recreate()` is preferred if both
   methods pass, because it is less code. `main` already reopens Settings after a `recreate()`.
3. **Four layout primitives**: `row`, `column`, `stack`, `spacer`. Each maps to `LinearLayout`,
   `FrameLayout` or a weighted `View`. Every property is either built or refused.
4. **Navigation**: inside a component, today's rules stay. Between components, Android's own `FocusFinder`
   rules run over at most five component boxes.
5. **Theme values are defaults.** A theme can `lock` a value when its design depends on it. Classic's theme
   file has no style block and no locks.
6. **No mandatory component.** The engine itself guarantees a way into Plume settings on every remote.
7. **No new interface, base class, registry or per-component `dispose()`.** The Activity owns every
   resource. If T0 shows a retained object, the fix goes where it is held.

---

## 2. Architecture audit

### 2.1 What is correct and reusable

| Part | Where | Why keep it |
|---|---|---|
| Nullable view lookup | `home/HomeLayout.kt` (main, S9a) | A component that is not placed does nothing. Merged, pixel-identical. |
| Row classes own views and state | `AppRow`, `WatchRow`, `TopRow` (main, S8) | The right unit for a component |
| `appStep(at, key, count, items, perRow)` | S9 `home/AppRow.kt:55-80` | Pure, JVM-tested moves in row, column and grid |
| `Look` + `lookOf` | S9 `ui/Look.kt:31-106` | One immutable style value. B3 was pixel-identical. |
| One `GlassSpec`, `BakedKey` | S9 `ui/Glass.kt`, `home/BakedKey.kt` | The baked-tile key carries every colour (correctness) |
| `loadThemePack` fallback | S9 `theme/ThemeStore.kt:30-52` | A bad pack never blocks Home and never throws |
| Parser limits | S9 `theme/ThemeFile.kt:23-64`, `ThemeRules.kt:10-31` | Size cap, depth scan before `org.json` recurses, node cap |
| `HomeRef` | S9 `home/HomeRef.kt`, `HomeNav.kt:75-90` | A focus target that survives a rebuild |
| Theme pack row | S9 `theme/ThemePicker.kt`, `a192fe56` | Small, TV-checked |
| Gate tools | S9 `tools/gate.sh`, `pixel-diff.py`, `trace-shape.py`, `theme-shots.sh` fixes | They replaced the false results that the S9 report lists |
| Tests | S9 `BundledPacksTest`, `ThemeStoreTest`, limit cases of `ThemeFileTest`, `AppStepTest`, `LookTest`, `BakedKeyTest` | They guard the parts above |

### 2.2 Confirmed defects in PR #363

**D1. Navigation order is fixed.** S9 `home/NavGroups.kt:21-22` always returns
`top, apps, title, cards`, and `homeNav` steps through it by index (`HomeNav.kt:32-37`). The approved S9
plan asked for geometry (§5.4 of `theme-engine-plan.md`).
*Effect in `rail`:* Right from an app in the column goes to `inside ?: v` (`HomeNav.kt:51`).
`appStep` returns -1 for Right in a column (`AppRow.kt:64-67`), so focus stays. This is found by reading the
code. The 41-step trace covered `classic` only.

**D2. The cards row moves the apps row.** S9 `WatchRow.kt:419-420` (main `WatchRow.kt:357-358`) sets
`translationY` on `appsTitle` and `appScroll`. This is why `wall` shipped with apps only.

**D3. Classic-only builder path.** S9 `HomeBuilder.kt:94-100` builds a hidden header row only when a
`dock` holds `clock` (start) then `topBar` (end).

**D4. Two style models.** S9 `Theme.kt:163-194` and `Look.kt:11-24` define the same fields.
`lookOf` copies one into the other (`Look.kt:100-104`).

**D5. 59 required style values, 4 never read.** S9 `ThemeFile.kt:106-131`. `rowGap`, `pillRadius`,
`panelRadius` and `sheenAlpha` have no reader outside `theme/` and `Look.kt`.

**D6. Properties parsed but not built.**
- `sidebar.edge`: parsed (`ThemeFile.kt:254`), never read.
- The `grid` container: no pack uses it, and nav does not know its cells.
- `size`: works on the main axis only (`HomeBuilder.kt:127-132`).
- `show: "down"`: keeps the row's space.

**D7. Style set twice.** S9 `HomeBuilder.kt:169-181, 216, 222, 231` hard-code type sizes, and then
`Appearance.kt` sets the same views from `look.type`.

**D8. Memory after switching, gate 2 FAIL.**
- Fresh `classic`: 39 MB.
- `classic` after switches: settles at 63–67 MB.
- `rail` peaks over 10 switches: 75.7 → 80.7 MB.

The cause is **not found**; no heap dump or object count was taken.

**D9. Switch time, gate 1 FAIL.** Swap 267–454 ms on all 18 switches against 120 ms.

**D10. Unpushed commits.** `7bfbfc1e`, `86eff7c8` and `24a77c98` are not on
`origin/refactor/s9-engine`.

### 2.3 Over-engineered

| Item | Where | Simpler |
|---|---|---|
| In-place swap with rollback | S9 `MainActivity.kt:1128-1246`, `Pending`/drain `:1249-1283`, 7 drain sites | `recreate()`, if T0 passes it (§5) |
| `Option`, `options`, `pref:`, `checkPref`, `option()` | S9 `Theme.kt:119-135`, `ThemeRules.kt:77-81`, `Appearance.kt:44` | Defaults and `lock` (§4.6) |
| `dock`, `sidebar`, `anchor`, `edge`, 9-name `Gravity` enum | S9 `Theme.kt:196-254` | `stack`, `column`, Android gravity names |
| Empty schema migration chain | S9 `ThemeFile.kt:21, 85-94` | No schema has shipped, so v2 is schema 1 |
| 60 hand-written path literals | S9 `ThemeFile.kt` | The reader builds the path |
| `Look` custom `equals` for two `IntArray`s | S9 `Look.kt:63-70` | Two `Int` fields per gradient |
| `NavGroups` allocated per key | S9 `HomeNav.kt:19, 78` | Five boxes per key, no list of lambdas |

### 2.4 Component dependencies left on main

| From | To | Where (main) |
|---|---|---|
| `WatchRow.placeRow` | apps title and scroller | `WatchRow.kt:349-358` |
| `WatchRow` | `homeApps.host` (focus fallback) | `WatchRow.kt:312` |
| `WatchRow` | `homeApps.startApp` | `WatchRow.kt:560-562` |
| `AppRow.settleRow` | `homeCards.host` | `AppRow.kt:408` |
| `AppRow.renderApps` | `layout.topBar` ("first fill") | `AppRow.kt:121` |
| `TopRow` | `homeApps.pinnedInputs`, `togglePin` | `TopRow.kt:462, 472` |
| `homeNav` | all rows, fixed order | `HomeNav.kt:19-60` |

### 2.5 Classic-specific assumptions on main

- `activity_main.xml:31-340`: one fixed Home tree.
- `HomeNav.kt:19-60`: three rows, top to bottom.
- `WatchRow.placeRow`: the cards sit under the apps and may take their place.
- `TopRow.kt:170-193`: the bar's edit panel opens under the bar (**Risk** for a bar at the bottom).
- **The only way into Plume settings on main is the top bar's Plume icon.** It cannot be removed from the
  bar (`TopRow.kt:70, 78, 242`). `KEYCODE_MENU` and `KEYCODE_SETTINGS` are not handled on main (grep: 0
  hits). Hold-OK menus have no settings entry (`HoldMenus.kt:71-91, 173-176`). The Cue menu has one
  (`CueView.kt:698`), but only while the pill shows.

### 2.6 Resource ownership audit (main)

Read from the code. T0 must still prove it by measurement.

| Holder | What it holds | Lifetime | Released on teardown? |
|---|---|---|---|
| `MainActivity` companion `APPS`, `SOURCES`, `CVTE_SOURCE_PANEL` (`MainActivity.kt:1364-1366`) | App and source lists, an `Intent` | Process | Kept on purpose (shows apps at once after a rebuild). No `Context` held. |
| Companion `GLYPHS`, `ACCENTS` (`:1368-1370`) | One bitmap and one colour per package, **no cap** | Process | Kept. **Risk**: grows with installed apps; not theme-related. |
| `io`, `posterIo` executors (`:167, :173`) | Worker threads | Activity | `shutdownNow()` in `onDestroy` (`:514`). A running task finishes and posts to `ui`; the posts check `isDestroyed`. |
| `ui` handler | Clocks, delayed posts | Activity | `removeCallbacksAndMessages(null)` in `onDestroy` |
| Receivers, network callback, TV input callback, photo observer | Callbacks into the Activity | Activity | Unregistered in `onDestroy` |
| `Bing.onChanged` | Lambda into the Activity | Set in `onStart` (`:424`) | Cleared in `onDestroy` (`:501`) |
| `Cue.listener`, media session listener | Lambda into the Activity | `onResume` → `onPause` (`CueView.kt:163-180`, `MainActivity.kt:381, 465`) | Cleared in `onPause` |
| `CueOverlay`, `CueWeather`, `CueTimers`, `CueSports` objects | `applicationContext` only (`CueOverlay.kt:55`, `CueWeather.kt:52`, `CueSports.kt:289`) | Process | Not an Activity leak |
| `RecentPreviews` object | 8 MB `LruCache`, one executor | Process | Shared with the `HomeOverride` service, by design |
| `Remap.learn` | Lambda into the Activity | Key page | Cleared in `onStop` (`:484`) and on page exit |
| `posters` (6 MB), `thumbCache` (8 MB), `baked` (1 MB) | Bitmaps | Activity | Freed with the Activity; refilled after a rebuild |
| `GlassLayer` tiles | `WeakReference` to views (S9 `Glass.kt:540-552`) | Activity | Yes |

**Conclusion.** No static field on `main` holds an Activity, a View or an Activity-bound lambda past
`onDestroy`. That makes `recreate()` *likely* to release the old Activity. It is **Unverified** until T0 counts
the Activity objects after a forced GC.

Two more facts from Android itself:
- `recreate()` saves and restores state. The new instance's `onCreate` gets the Bundle from
  `onSaveInstanceState` (Activity reference).
- **New Risk, found in AOSP.** The default restore calls `PhoneWindow.restoreHierarchyState`. It restores
  every view's saved state by id, then calls `requestFocus()` on the saved focused view id.
  `ScrollView.onRestoreInstanceState` casts the state straight to its own `SavedState`, with no type check
  (AOSP `ScrollView.java`; `HorizontalScrollView.java` does the same).
  - PR #363 gives `R.id.appScroll` to a `SnapScrollView` (a `HorizontalScrollView`) in `classic` and to a
    `ScrollView` in `rail` (S9 `HomeBuilder.kt:203-205`). A `recreate()` from `classic` to `rail` would
    therefore throw `ClassCastException` in the new instance.
  - Today's dark flip is safe only because the tree does not change.
  - Mitigation (T4): call `setSaveFromParentEnabled(false)` on the built `content`, so Android neither saves
    nor restores Home's subtree. Plume restores Home focus and scroll itself, in `onPostCreate`. That runs
    after `onRestoreInstanceState`, so it overrides the window's focus restore.
  - A device test switches `classic` → `rail` → `wall` → `classic`.

### 2.7 The eight original concerns

| Concern | Finding | v2 answer |
|---|---|---|
| Fixed navigation order | D1 | §4.5 |
| Cross-component dependencies | D2, §2.4 | T1a, T1b |
| Incomplete independence | §2.4 | T1a |
| Duplicate style models | D4, D7 | T1c |
| Excessive configuration | D5, `Option` | §4.6 defaults, everything optional |
| Properties not implemented | D3, D6 | §4.4 rule table, enforced by test |
| Switching and lifecycle | §2.3, D8 | §5, measured |
| Memory and performance | D8, D9 | §5, §9 |

---

## 3. Evaluation of the proposed direction

| Proposal | Verdict | Reason |
|---|---|---|
| Native Views | **Accept** | No dependency |
| Row, Column, Stack, Spacer | **Accept** | They cover `classic`, `rail` and `wall` (§7) |
| Independent width and height | **Accept, with rules** | Not every combination is valid in `LinearLayout`; §4.4 lists them |
| Stable identity | **Accept** | `id` separate from `component` (§4.3) |
| Layout-aware navigation | **Accept, between components** | Inside, the existing rules (§4.5) |
| Component factory | **Accept as one `when`** | Five types |
| One layout model | **Accept, model only** | No writer until the editor |
| Optional styles with defaults | **Accept** | Constructor defaults are Classic |
| Theme vs user customisation | **Accept** | Theme default < user value < theme lock (§4.6) |
| Explicit resource ownership | **Accept the audit, reject `dispose()`** | §2.6 found one owner. If T0 shows retention, fix the holder. |

---

## 4. Architecture

### 4.1 Runtime picture

```mermaid
flowchart TD
    A[assets/themes/id/theme.json] -->|loadThemePack| B[Theme: Node tree + style]
    P[(prefs: user values)] --> R
    B --> R["value(): lock, else user, else theme default, else Classic"]
    R --> L[Look]
    R --> H[buildHome: row / column / stack / spacer]
    H --> F{component when}
    F --> C1[clock] & C2[topBar] & C3[apps] & C4[cards] & C5[cue]
    C2 & C3 & C4 --> N[homeNav: inside step, then FocusFinder rules over boxes, then edge rule]
    S[Settings: Theme row] -->|validate, write pref| X[switch: method chosen in T0]
    X --> A
```

`MainActivity` owns the tree, the rows, the caches, the executors and the receivers. Components do not
reference each other. Shared services (launch, app list, pinned inputs) live on the Activity or in the
`home/` data files.

### 4.2 Layout primitives

| Type | Android | Children |
|---|---|---|
| `row` | `LinearLayout` horizontal | 1–16 |
| `column` | `LinearLayout` vertical | 1–16 |
| `stack` | `FrameLayout` | 1–16; children overlap |
| `spacer` | `View` | none |

### 4.3 Identity and components

```json
{ "id": "apps", "component": "apps", "items": "row" }
```

- `component` is the **type**: `clock`, `topBar`, `apps`, `cards`, `cue`.
- `id` is the **instance**. It is optional and defaults to the type name, and it must match
  `[a-z][a-zA-Z0-9-]{0,31}`. It is what `HomeRef`, the nav boxes and test traces name. A future
  per-theme override file would use it as its key.
- **Now:** at most one instance per type, and ids are unique (both validated). Settings stay per type.
- **Later, without redesign:** allow a second instance when it has an explicit `id`, and key per-instance
  settings by `id`. Containers may get an optional `id` when the editor needs one. Both changes add
  optional fields.

### 4.4 Properties and combinations

A property is either built as below or the theme is refused with its JSON path. Unknown keys are refused,
not dropped, so an author never sees a property silently do nothing.

**Every node:**

| Property | Values | Default | Rule |
|---|---|---|---|
| `margin` | dp 0–960, or `[top, start, bottom, end]` | 0 | `LayoutParams` margins |
| `width`, `height` | `"wrap"`, `"fill"`, dp 0–960 | `wrap` | See the parent rules |
| `weight` | 1–100 | none | Parent `row` or `column` only |
| `gravity` | `start`, `end`, `center_horizontal`, `top`, `bottom`, `center_vertical`, `center`, joined with `\|` | none | See the parent rules |

**Parent rules** (from `LinearLayout`'s and `FrameLayout`'s `LayoutParams`):

| Parent | Main-axis size | Cross-axis size | `weight` | `gravity` |
|---|---|---|---|---|
| `row` | `wrap` or dp. With `weight`, the size must be omitted; the engine sets 0, as Android's guide asks. `fill` is refused: use `weight`. | `wrap`, `fill` or dp | allowed | Vertical values only. `LinearLayout` places children along the main axis by order and ignores main-axis gravity (AOSP `LinearLayout.layoutHorizontal`; **Unverified** in the docs, covered by the T2b test). |
| `column` | as `row`, on height | as `row`, on width | allowed | Horizontal values only (same source, `layoutVertical`) |
| `stack` | — | — | refused | any |
| root node | must be a container; `width`/`height`/`margin`/`weight`/`gravity` refused | — | — | — |

**Containers** (`row`, `column`, `stack`) also take `padding` (same form as `margin`). Components and
spacers do not.

**Spacer:** needs a `weight`, or a dp size on its parent's main axis. It is refused in a `stack`.

**Components:**

| Component | Property | Values (= the stored pref values) | User setting | Valid when |
|---|---|---|---|---|
| `clock` | `size` | `38`, `48`, `60` (`CLOCK_SIZES`) | `clock_size` | always |
| | `face` | `light`, `bold`, `serif` (`CLOCK_STYLES`) | `clock_style` | always |
| `topBar` | `order` | list of icon keys (`TopRow.TOP_KEYS`), with `plume` kept | `top_bar` | always |
| `apps` | `items` | `row`, `column`, `grid` | none | always |
| | `columns` | 1–8 | none | required when `items` = `grid`, refused otherwise |
| | `rowSize` | `standard`, `large`, `largest` (`ROW_SIZES`) | `row_size` | `items` = `row` |
| | `align` | keys of `ROW_ALIGN` | `row_align` | `items` = `row` |
| | `names` | values of the Names setting | `names` | always |
| `cards` | `show` | `always`, `down`, `never` (`ROW_SHOW`) | `row_show` | always; at most one `down` per theme |
| | `rows` | `mixed`, `title`, `stack` (`CARDS_ROWS`) | `cards_rows` | always |
| | `drop` | `true`, `false` | `row_drop` | parent is `row` or `column`. In a `stack` the cards take no space, so there is nothing to drop. |
| | `title` | `true`, `false` | none | always |
| `cue` | — | — | — | parent must be a `stack`; it appears and disappears without moving anything |

**Size rules for scrolling components** (each prevents a defect seen in S9):
- `apps` with `items` `row`, and `cards`: the width must be `fill` or dp. With `wrap`, a horizontal
  scroller grows to its content and never scrolls.
- `apps` with `items` `column` or `grid`: the height must be bounded: a dp size, a `weight`, cross-axis
  `fill`, or a `stack` parent. This is the S9 `wall` overflow.

**Whole theme:**
- At least one of `apps`, `cards` and `topBar`.
- At most one instance per type.
- Ids are unique.
- At most 64 nodes, depth 8, 64 KB.

The T2b test table lists every accepted (property, parent) pair with its expected `LayoutParams` or
`Gravity`. A pair the parser accepts but the table lacks fails the test.

### 4.5 Navigation

```
key ─> 1. component.step(v, key) ───────────── view ─> focus it      (inside: today's rules)
          │ null (at the component's edge)
       2. revealed show:"down" component, key Up ── revealedFrom.entry(), hide it
          │ no
       3. nextBox(boxes, rect(v), dir) ─────────── box ─> box.entry()
          │ none
       4. Down, and a show:"down" component is hidden ── reveal it, focus its entry
          │ no
       5. component.edge(key): apps row Right wraps to first; top-bar Left on first icon goes to Cue when shown;
          otherwise stay
```

**Boxes.** One per component that has something to focus:
- The box is the component's visible viewport. For a scroller it is the scroller, not its content.
- It is read on each key with `getLocationInWindow`. At most five reads; nothing is cached, so nothing goes
  stale during an animation.
- The focused view's rect is read the same way and clipped to its own component's box, because a tile in a
  scrolled row can lie partly off screen.
- **Unverified:** whether `getLocationInWindow` includes `translationY`. The docs do not say. It matters
  only during a slide, because a hidden row is `INVISIBLE` (T1b). The T2a device test presses a key during a
  slide.

**Excluded:** the Cue pill, which keeps its own keys and is entered by rule 5. Also excluded:
- a component that is `GONE`, `INVISIBLE`, `isShown() == false` or 0 px;
- an empty component (no tiles; cards held by a spacer);
- `show: "never"`.

**`nextBox`** is a pure function with its own `Box` class, because `android.graphics.Rect` is a stub in JVM
unit tests. It ports these AOSP `FocusFinder` rules exactly, with a comment naming the source:
- `isCandidate`, for example Down: `(src.top < dest.top || src.bottom <= dest.top) && src.bottom < dest.bottom`.
  This accepts overlapping boxes (a box that starts inside the source and ends past it).
- `beamBeats`: a box in the source's beam wins over one outside it.
- `getWeightedDistanceFor`: `13 * major² + minor²`. A large box far away does not beat a small box nearby.

Using Android's own rule gives authors the behaviour they know from every Android TV app.

**Cases:**

| Case | Behaviour |
|---|---|
| Overlapping boxes (an overlay in a `stack`) | `isCandidate` decides. A revealed `show:"down"` overlay covers part of what it was revealed from, so Up from its top edge returns to `revealedFrom` (rule 2). Otherwise Up could find no candidate. |
| Unequal sizes | Beam first, then the weighted distance |
| Nested containers | Window coordinates, so the nesting depth is irrelevant |
| Scrolling | Rule 1 moves inside the component, and the scroller brings the tile into view (as today). Boxes use viewports. |
| Hidden or empty | Excluded; `show:"down"` uses rule 4 |
| Edges | Geometry first, then the component's own edge rule (rule 5). In Classic nothing lies beside the apps row, so Right still wraps. In a layout with a box to the right, Right moves there instead of trapping focus. |
| Entry | The component's last-focused view, else its first. **`cards` entry rule (Q4, keeps Classic):** entered from `apps`, it lands on its title when the title can take focus (By title) and the apps lie above the cards, else on a card (apps beside the cards, a column left of them, as Rail: a card); entered from any other component, it lands on a card. This is a rule of the `cards` component, written once in `WatchRow.stop()`, not a rule of any theme. In `rail` and `wall` it gives the same result for the same pair of components. |

**Classic, checked case by case against main `HomeNav.kt:19-60`:**

| From | Key | main | v2 | Same? |
|---|---|---|---|---|
| app tile | Up | last top icon | geometry → top bar box → its entry | yes |
| app tile | Down | title, else cards | geometry → cards → title, else card | yes |
| first or last app | Left / Right | stay / wrap | no box beside → rule 5 | yes |
| top icon | Down | apps, else cards | geometry → apps | yes |
| top icon, apps empty | Down | cards (skips the title) | geometry → cards → card (entered from `topBar`, so no title) | yes (Q4 rule) |
| first top icon | Left | Cue if shown, else stay | apps is not a Left candidate (its right edge is past the icon's) → rule 5 | yes, **Unverified** until T0's measured boxes |
| card | Up | title, else apps, else top | step to title, else geometry | yes |
| card ends | Left / Right / Down | stay | no box → stay | yes |
| Per channel cards | Up / Down | rows of the cards (`WatchRow.kt:155-163`) | rule 1, the cards' own step | yes |

### 4.6 Theme defaults, locks and user values

```json
{ "component": "cards", "show": "down", "rows": "title", "lock": ["show"] }
```

```
value(id, property) = theme value,   if the property is in "lock"
                    ?: user value,   if the pref is stored
                    ?: theme value   (the theme's default)
                    ?: Classic default
```

- **The pref is stored only after a user choice.** On main the nine keys are written only by their
  Settings rows, `TopRow.kt:105`, `HomePages.kt:250` and a settings import, which writes only exported keys.
  So "stored" means "chosen".
- **Choosing the theme's default value removes the pref**, so the value keeps following the theme. This is
  one helper, `setValue()`, used by the nine Settings write sites.
- **Settings shows a row** when the component is placed, the property is valid for it (§4.4) and the
  property is not locked. Otherwise the row is hidden.
- **`lock`** may name only properties that have a user setting. The theme must set a value for each locked
  property, and Classic locks nothing.
- **Values are global, not per theme**, as today. A user who picks Large in `classic` gets Large in `rail`
  unless `rail` locks it. That is a design decision; per-theme user values are deferred.
- **Style keys** (unchanged from revision 1) are all optional and read into the `ui` types. `clockSize`
  and `clockFace` leave the style block, because they are the `clock` component's `size` and `face`. That
  removes the last style value that was defined twice.

### 4.7 Access to Plume settings and recovery

No component is mandatory. The engine guarantees access with existing controls:

1. **Hold OK on any app tile or card** shows "Plume settings" as the last item of its hold menu
   (`HoldMenus.kt` `appMenu`, `watchMenu`). Every remote has OK, and hold OK is Plume's existing
   gesture. A held top-bar icon already opens bar editing, and the bar always keeps the Plume icon.
2. **Home with nothing to focus** (`homeFallback` returns null: no top bar, no apps shown, no cards):
   OK opens Plume settings. This is about four lines in `dispatchKeyEvent`.
3. **The settings panel is not part of a theme.** It is an XML overlay, so it works in every theme, and
   its Theme row returns to Classic.
4. **A crash at start** is handled by the guard in §4.8.

`KEYCODE_MENU` long press and `KEYCODE_SETTINGS` (added in S9) are **not** carried over:
- Many remotes have no MENU key.
- S9 gate 8 showed that the system takes `KEYCODE_SETTINGS`.

They would add code without adding a guarantee.

Validator: at least one of `apps`, `cards`, `topBar`. The TV test for each pack opens settings by rule 1,
and by rule 2 with every app hidden and no cards.

### 4.8 Crash guard

Covers a theme that kills the process while Home is being built, so Home would die on every start.

```
onCreate, after unlock, stored pack ≠ classic:
    fails = prefs.int("theme_fails"); if fails >= 2 → use classic, store classic, show a toast once, fails = 0
    prefs.commit(theme_fails = fails + 1)           // synchronous: it must survive a crash
    build; on Exception or StackOverflowError → build classic in the same onCreate (no crash)
first frame drawn (decorView.post after first draw):
    prefs.apply(theme_fails = 0)
```

| Case | Behaviour |
|---|---|
| Exception while parsing or building | Caught. Classic is built in the same `onCreate`, the stored id is kept, the counter is cleared at the first frame. A later start retries. |
| Native crash, OOM kill or uncaught error during the build | The counter stays at 1. A second consecutive death → Classic is stored, plus a toast. |
| The process is killed for an unrelated reason during the build | One kill alone changes nothing. A false switch needs two consecutive kills inside the build window (about 30 ms each). |
| The user re-picks the failed theme | The counter starts at 0. At most two more failed starts, then Classic again. There is no loop and no extra "failed" flag. |
| Crash after the first frame (for example on a key) | Not covered. Home is on screen, and settings is reachable by §4.7. |
| **Classic fails** | No fallback exists, and the guard does nothing for Classic: no counter, no write. A Classic failure is a release bug, the same as on main today. It is prevented by `BundledPacksTest` (parse) and the T2b+ device smoke test (build). The guard must not hide it. |
| Direct Boot (locked user) | Guard skipped; prefs are not readable. Main shows its black view. |
| Cost | One synchronous pref write per cold start, for non-Classic users only. It is counted in the warm/cold start gates. |

---

## 5. Switching: chosen by measurement in T0

**Candidates.**
- **R**: `recreate()` with a saved `HomeRef`, `setSaveFromParentEnabled(false)` on `content` (§2.6),
  and restore in `onPostCreate`.
- **I**: the S9 in-place swap.

**Method (T0, same TV, same session, release builds):**

| Run | Build | Action |
|---|---|---|
| R | `main` `08d0d9a4` | 3 dark ↔ light flips from Settings (10 at T4; reduced from 10 on 2026-12-12). This is main's existing `recreate()` on the same tree, so it measures Activity teardown and rebuild. A theme switch adds parse (3–6 ms) and build (14–29 ms), as S9 measured. |
| I | PR #363 `24a77c98` | 3 `classic` ↔ `rail` switches (10 at T4) |

Per switch:
- the time from the key press to the first frame with focus restored (debug `Log.i`, not committed);
- `dumpsys meminfo dev.plume` TOTAL PSS.

After the 10th switch, force a GC, then record the values below.

The GC is forced with `adb shell kill -10 <pid>`: ART's signal catcher runs a collection on SIGUSR1.
**Measured in T0: refused.** The shell user cannot signal an app's process (`Operation not permitted`),
and `am dumpheap` fails because the release build is not debuggable, so T0 recorded the counts after a
settle and says so. A forced collection needs a debuggable build; T4 decides whether that or the
10-switch trend serves the gate.

Record:
- `dumpsys meminfo` Objects: `Activities`, `Views`, `ViewRootImpl`, `AppContexts`;
- `Threads` from `/proc/<pid>/status`;
- a 60 fps recording of one switch.

**A method passes when:**

| Measure | Limit |
|---|---|
| Time per switch, every switch | ≤ 500 ms |
| `Activities` after GC | 1 |
| `Views` after GC | ≤ fresh + 5 % |
| `Threads` after GC | = fresh |
| PSS after 10 switches | ≤ fresh + 2 MB (S9 gate 2) |
| Blank or partial frame | none longer than 100 ms (6 frames) |

**Testing policy (decided 2026-12-13, T5a):** these limits apply to release builds on the physical TV.
The CI emulator runs a debug build on a software GPU (`swiftshader_indirect`), so its timings are not
comparable. There, the functional assertions block: the switch completes, focus is restored, and the
layout, navigation and recovery checks pass. Parse, build and switch times are logged as advisory metrics only. Production
code is not profiled or optimized on emulator timing alone. The TV measurements are taken in T5b.

**Decision:**
- Both pass → **R**: about 30 lines against 119 lines plus rollback and drain.
- Only one passes → that one.
- Neither passes → no switching PR. Take a heap dump (`am dumpheap`), find the holder, fix it in its own
  PR, then measure again.

D8 says I fails the PSS line today, unless its cause turns out to be trivial.

| | R `recreate()` | I in-place (S9) |
|---|---|---|
| Code | Write the pref, save a `HomeRef`, `recreate()`. The settings reopen exists (`SettingsPanel.kt:230-231`, `MainActivity.kt:342`). | `applyPack` 119 lines, rollback `:1216-1238`, `Pending`/drain at 7 sites |
| Memory | Platform frees the old Activity, if §2.6 holds (**Unverified**) | Hand-managed; fails gate 2 (D8) |
| Time | Unmeasured; the T0 dark-flip run is the proxy | 267–454 ms (D9) |
| View-state hazard | `ClassCastException` unless `setSaveFromParentEnabled(false)` (§2.6) | none |
| Visible cost | Wallpaper decode, video restart, posters refetched (as on main's dark flip) | none |
| Precedent in Plume | 6 call sites on main | none |

---

## 6. Rejected alternatives

| Alternative | Why |
|---|---|
| Fix PR #363 in place | D1–D9 need fixing, and the fixes delete about half of it |
| Android `FocusFinder` itself across Home | It searches every focusable view, so it cannot leave out the Cue pill or enter a component at its last-focused view. It cannot run in the JUnit-only tests (`app/build.gradle.kts:80`). Its *rules* are ported instead (§4.5). |
| Navigation graph in the theme | A burden on authors, and it breaks when a component is hidden |
| `grid`, `dock`, `sidebar` containers | `apps.items`, a `stack`, and a `column` with a width cover them |
| `KEYCODE_MENU` / `KEYCODE_SETTINGS` as the settings guarantee | Not on every remote; the system takes SETTINGS (§4.7) |
| A mandatory `topBar` | Replaced by the engine guarantee (§4.7) |
| Per-theme user values | Not asked for; values stay global (§4.6) |
| A component interface, registry or `dispose()` | One owner (§2.6); five types |
| A static cache of the parsed theme | Parse is 3–6 ms; add only if a gate fails on it |
| Schema migrations | Nothing has shipped |
| Fragments, Compose, Leanback, ConstraintLayout | Dependencies (CONTRIBUTING: no libraries) |
| `LayoutTransition` across the whole Home | Android warns it "may not work" at several levels of nesting and during scrolling. T1b enables `CHANGING` on one container, only around a visibility change. |

---

## 7. Theme files

### 7.1 `classic` (the whole file)

```json
{
  "schema": 1, "id": "classic", "name": "Plume Classic",
  "layout": {
    "type": "column", "padding": [27, 48, 32, 48],
    "children": [
      { "type": "stack", "width": "fill", "children": [
        { "type": "row", "width": "fill", "children": [
          { "component": "clock", "weight": 1 },
          { "component": "topBar" } ]},
        { "component": "cue", "gravity": "top|center_horizontal" } ]},
      { "type": "spacer", "weight": 1 },
      { "component": "apps", "width": "fill" },
      { "component": "cards", "width": "fill" }
    ]
  }
}
```

There is no style, no default and no lock, so every Settings row shows as it does today.

### 7.2 `rail`

```json
{
  "schema": 1, "id": "rail", "name": "Rail",
  "style": {
    "type":  { "dateSize": 13, "tileLabelSize": 12 },
    "space": { "gridGap": 12 },
    "shape": { "tileRadius": 10, "cardRadius": 12 },
    "focus": { "lift": 1.06, "rise": 3 }
  },
  "layout": {
    "type": "row", "padding": [24, 28, 28, 28],
    "children": [
      { "type": "column", "width": 300, "height": "fill", "children": [
        { "component": "clock", "size": 38 },
        { "component": "apps", "items": "column", "width": "fill", "weight": 1 } ]},
      { "type": "stack", "weight": 1, "height": "fill", "children": [
        { "type": "column", "width": "fill", "height": "fill", "children": [
          { "component": "topBar", "gravity": "end" },
          { "type": "spacer", "weight": 1 },
          { "component": "cards", "width": "fill", "rows": "title" } ]},
        { "component": "cue", "gravity": "bottom|end" } ]}
    ]
  }
}
```

- `size: 38` and `rows: "title"` are defaults. The user can change both.
- Row size and Align are hidden, because the apps are a column (§4.4).

### 7.3 `wall`

```json
{
  "schema": 1, "id": "wall", "name": "Wall",
  "style": {
    "type":  { "tileLabelSize": 12 },
    "space": { "gridGap": 14 },
    "shape": { "tileRadius": 12, "cardRadius": 12 },
    "focus": { "lift": 1.1, "rise": 2 }
  },
  "layout": {
    "type": "stack",
    "children": [
      { "type": "column", "width": "fill", "height": "fill", "padding": [24, 40, 24, 40], "children": [
        { "type": "stack", "width": "fill", "children": [
          { "type": "row", "width": "fill", "children": [
            { "component": "clock", "weight": 1, "size": 38, "face": "bold" },
            { "component": "topBar" } ]},
          { "component": "cue", "gravity": "top|center_horizontal" } ]},
        { "component": "apps", "items": "grid", "columns": 6, "width": "fill", "weight": 1 } ]},
      { "component": "cards", "show": "down", "lock": ["show"], "gravity": "bottom",
        "width": "fill", "margin": [0, 40, 24, 40] }
    ]
  }
}
```

- `show` is locked, because the overlay design needs it.
- Drop is hidden, because the cards' parent is a `stack` (§4.4).

### 7.4 At a glance

```
classic                          rail                              wall
┌──────────────────────────┐    ┌───────┬──────────────────┐     ┌──────────────────────────┐
│ clock        ·cue· [bar] │    │ clock │            [bar] │     │ clock        ·cue· [bar] │
│                          │    │ app   │                  │     │ ▢ ▢ ▢ ▢ ▢ ▢              │
│ ▢ ▢ ▢ ▢ ▢ ▢ ▢  (apps)    │    │ app   │ ▭ ▭ ▭  (cards)   │     │ ▢ ▢ ▢ ▢ ▢ ▢              │
│ ▭ ▭ ▭ ▭        (cards)   │    │ app   │           ·cue·  │     │ [▭ ▭ ▭ ▭ on Down, over]  │
└──────────────────────────┘    └───────┴──────────────────┘     └──────────────────────────┘
```

---

## 8. Implementation plan

### 8.1 Dependencies and file overlap

Revision 1 proposed T1a, T1b and T1c in parallel. The file map shows they overlap:

| PR | Main files touched (main paths) |
|---|---|
| T0b | `tools/*`, `design/theme-engine-v2-baseline.md` |
| T1a | `home/WatchRow.kt`, `home/AppRow.kt`, `home/TopRow.kt`, `home/Apps.kt`, `MainActivity.kt` |
| T1b | `home/WatchRow.kt`, `home/ShowRows.kt`, `MainActivity.kt` |
| T2a | `home/HomeNav.kt`, `home/AppRow.kt`, `home/WatchRow.kt`, `home/TopRow.kt`, `home/HoldMenus.kt`, `MainActivity.kt` |
| T2b | new `home/HomeBuilder.kt`, `theme/Node.kt`, `theme/ThemeFile.kt`, `assets/themes/classic/theme.json`, `res/layout/home_top_icons.xml`, `res/values/ids.xml`; changes `activity_main.xml`, `home/HomeLayout.kt`, `MainActivity.kt` |
| T1c | the 26 files of S9 `16b61354` and the 9 files of `c1439c1d`, including `AppRow.kt`, `WatchRow.kt`, `Tiles.kt`, `Appearance.kt`, `MainActivity.kt`, `settings/*`, `allapps/*`, `wallpaper/*` |
| T3 | `theme/*`, `ui/Look.kt`, `home/Props.kt`, `settings/SettingsPanel.kt`, `settings/Rows.kt`, `home/TopRow.kt`, `home/HomePages.kt` |
| T4 | `MainActivity.kt`, `settings/SettingsPanel.kt`, `theme/ThemePicker.kt`, `theme/ThemeStore.kt` |
| T5a | `assets/themes/rail`, `assets/themes/wall`, tests |

Every code PR touches `MainActivity.kt`, and most touch `AppRow.kt` or `WatchRow.kt`. So **all PRs are
serial**: each branches from `main` after the previous one merges. Only T0a (git operations) and T0b
(tools) touch no app code, and T0b's baseline must precede T1a anyway.

```mermaid
flowchart LR
    T0a --> T0b --> T1a --> T1b --> T2a --> T2b --> T1c --> T3 --> T4 --> T5a --> T5b
```

T1c moves after T2b because it touches 26 files: one wide rebase late beats two early. Nothing before T3
needs it.

**Every PR:**
- One branch off `main`, one squash commit.
- Classic is pixel-identical and passes §9 before merge.
- TV checks run on a Haiku agent with a short gate list.
- Jank uses the "Janky frames:" line, with keys sent 0.15 s apart in one `adb shell` loop.
- Home is pressed with the `hid` remote, and the focused node is checked before OK.
- A focus trace starts from a fresh process.

**Testing policy (2026-12-12, user decision): risk-based.** Every PR runs unit tests, lint, the build,
an independent code review and targeted device tests for the changed functionality only. Comprehensive
benchmarks and regression sweeps (pixel sweeps, the full start/jank/PSS suite, long navigation traces)
run only at major architecture milestones and at final validation (T5b). A gate that cannot produce
honest evidence on this setup (for example a pixel hash that cannot reproduce across sessions) is
recorded as deferred with its reason, not faked with reasoning.

### T0a — Preserve S9 (no PR)

1. Push `24a77c98` to `origin/refactor/s9-engine` (D10).
2. Push the tag `s9-engine-final` at `24a77c98`.
3. After approval, close #363 with a link to this plan and the tag. Keep the branch.

- **Exit:** `git ls-remote` shows the branch and the tag at `24a77c98`.
- **Rollback:** nothing changes on `main`.

### T0b — Tools, baseline and the switch decision (PR: `tools/`, `design/` only)

- **Tools:**
  - Bring over `gate.sh`, `pixel-diff.py`, `trace-shape.py` and the `theme-shots.sh` fixes (`86eff7c8`).
  - `theme-shots.sh` sets each state by writing prefs with `run-as` on a debug build. This replaces the pill
    taps that miss. Afterwards it turns the `HomeOverride` accessibility service back on, because
    `force-stop` turns it off.
  - Add `tools/mem-objects.sh`: `meminfo` Objects, Threads and PSS after a SIGUSR1 GC.
- **Measure on main:**
  - dex and APK bytes;
  - fresh PSS, one stable measurement;
  - cold and warm start, median of 3 (3 runs each);
  - jank, median of 3 short runs;
  - the 41-step trace (**deferred to before T2a**, approved 2026-12-12);
  - six masked states (the reference);
  - the measured boxes of Classic's components (for `NextBoxTest`);
  - §5 run R, 3 switches (10 at T4).
- **Measure on #363:** §5 run I, 3 switches (10 at T4).
- **Deferred to T4 (approved 2026-12-12):** the 10-switch stress runs, the heap-dump analysis and the
  60 fps switch recording.
- **Output:** `design/theme-engine-v2-baseline.md`, which records the numbers and the §5 decision.
- **Exit:** every number is recorded, gate 6 completes, and §5 names a method or says neither passed.
- **Rollback:** revert. It touches tools only.

### T1a — Rows stop referencing each other

- **Changes:**
  - `WatchRow.kt:312`: the fallback goes through `homeFallback`.
  - `WatchRow.kt:560-562` and `AppRow`: launch through `MainActivity.startApp`.
  - `AppRow.settleRow` (`:408`) takes its row as a parameter.
  - `AppRow.kt:121`: "first fill" becomes `!layout.content.hasFocus()`.
  - `pinnedInputs` and `togglePin` move to `home/Apps.kt`.
- **Unit tests:** the existing suite. Add a pure test only if moved code gains a branch.
- **TV:**
  - launch from a card;
  - pin an input from Sources;
  - return from an app to the tile;
  - first focus after a cold start (backlog item).
- **Exit:** a grep shows that `WatchRow.kt` and `TopRow.kt` have no `homeApps.`/`homeTop.`, and `AppRow.kt` has
  no `homeCards.`, `homeTop.` or `layout.topBar`. §9 passes.
- **Risk:** low.
- **Rollback:** revert.

### T1b — Cards show and drop by themselves

- **Changes:**
  - `WatchRow.placeRow` (main `:330-360`) sets `GONE` (drop), `INVISIBLE` (stays put) or `VISIBLE`.
  - Main's lift stays on the row's own views.
  - The rows' parent gets a `LayoutTransition`. `CHANGING` is off by default (LayoutTransition reference),
    so it is enabled only around the visibility change: 250 ms, `DECELERATE`.
  - Visibility changes between `GONE` and `VISIBLE` trigger the sibling animations (same reference).
  - `ShowRows.drop()` loses the apps span.
- **Reuse:** `ShowRows.placement`, plus `RowDropTest` and `RowPlacementTest` from S9.
- **Unit tests:** the truth table of show × has-cards × drop × out → visibility.
- **TV:**
  - all six Show × Drop states pixel-equal to T0;
  - a 60 fps recording of the On Down + Drop slide: 250 ms ± 1 frame, no jump at either end;
  - jank over 20 Down/Up pairs.
- **Exit:** a grep shows that `WatchRow.kt` has no `appsTitle` or `appScroll`. §9 passes.
- **Risk:** medium–high.
  - Android warns that `LayoutTransition` misbehaves during scrolling and across nested levels.
  - **Fallback:** the parent column animates its children's `translationY`. That code belongs to the
    container, so components still do not reference each other.
- **Rollback:** revert.
- **Revision (2026-12-12, approved): the fallback shipped, not the `LayoutTransition`.** The
  `GONE↔VISIBLE` flips a `LayoutTransition` animates are snap paths on main (cold start, settings
  changes), so animating them would change behaviour; and the animated drop keeps the row `VISIBLE` at
  alpha 0, because focus must be able to enter it — that is how "Show row: On Down" reveals the row.
  So `placeRow` keeps its own visibility, spacer, lift and fade, and the app row's drop moved to the
  container: `HomeLayout.settleAppsRow`/`dropSpan` move the app row, and the row asks the layout for the
  span instead of naming `appsTitle`/`appScroll`. `ShowRows.placement`/`drop()` are recovered from S9
  with the span as a parameter the layout supplies. **Deferred (risk-based testing, 2026-12-12):** the
  six-state pixel compare (the T0 hashes do not reproduce across sessions — the wallpaper rotates
  daily; the honest compare needs both builds in one session), the 60 fps slide recording (the TV's
  `screenrecord` caps below 60 fps) and the 20-pair Down/Up jank run. Kept: the drop/reveal/conceal
  cycle, launch-from-card, return-from-app, pin-from-Sources and first focus on the TV, the 12-id
  geometry check against the T0 table, and the §9 start/jank/PSS gates. The pixel sweep returns at the
  next milestone and at T5b.

### T2a — Navigation

- **Changes:**
  - `homeNav` follows §4.5.
  - Add `Box`, `nextBox()` (the AOSP rules, with attribution) and a `Stop` data class (`id`, `entry`,
    `owns`, `step`, `edge`), plus `stop()` on each row.
  - Hold menus get "Plume settings" (§4.7 rule 1), and `dispatchKeyEvent` gets rule 2.
- **Reuse:** `appStep`, `AppStepTest`, `HomeRef`, `focusRef`, `homeViewFor`.
- **Remove:** main's `when` ladder `HomeNav.kt:19-60`. S9's `NavOrder` and `NavGroups` are not brought over.
- **Unit tests — `NextBoxTest`:**
  - Classic boxes measured in T0 reproduce every row of the §4.5 table;
  - rail and wall fixtures;
  - overlapping boxes, a large box far away against a small one near, beam ties;
  - no candidates, and an empty box list.
- **Unit tests — `NavFlowTest`:** the five rules in order, on fake stops.
- **TV:**
  - the 41-step trace equals T0;
  - a key during the On Down slide;
  - settings by hold OK on a tile and on a card;
  - settings with every app hidden and no cards.
- **Exit:** §9 passes and the trace is identical. `NavFlowTest` covers the Q4 entry rule: from `apps` → title, from `topBar` → card, both in By title mode.
- **Risk:** medium.
- **Rollback:** revert.

### T2b — Renderer and `classic.json`

- **Changes:**
  - Add `HomeBuilder.kt` (four primitives, the component `when`), `theme/Node.kt` and
    `theme/ThemeFile.kt` (layout part and limits).
  - Add `classic/theme.json` (§7.1).
  - Remove the content subtree `activity_main.xml:31-340`. `HomeLayout` takes the built `content`.
- **Reuse:** S9's builder helpers without their hard-coded styles (D7), and S9's limits.
- **Not brought over:** D3's special case, `dock`/`sidebar`/`grid`, axis inference, dropped-unknown nodes.
- **Unit tests:**
  - the parser: every rule of §4.4 accepted or refused with its path;
  - the S9 mutation cases that still apply;
  - **the (property, parent) → `LayoutParams` table** (D6 guard);
  - a `LinearLayout` gravity case for each axis, run on the device as an instrumented test. `LinearLayout`
    is a stub in JVM tests.
- **TV:** six states 0 px, 12-id geometry identical, trace identical, warm start, PSS.
- **Exit:** §9 passes. Parse ≤ 10 ms and build ≤ 30 ms on each of 5 cold starts.
- **Risk:** medium. Views built in code have different default attributes from inflated XML. S9 left a
  1,908 px anti-aliasing delta; here it must be 0.
- **Rollback:** revert. The XML returns.

### T1c — One Look

- **Changes:**
  - Recover S9 B3/B4 (`16b61354`, `c1439c1d`): `Look`, `lookOf(dark, glass)`, `BakedKey`, one `GlassSpec`.
  - Gradients become two `Int`s; drop the custom `equals`.
  - No `theme.*` copies; no `rowGap`/`pillRadius`/`panelRadius`/`sheenAlpha`.
  - Clock size and face stay where main keeps them (`clock_size`, `clock_style`), not in `Look`.
- **Unit tests:** `LookTest` and `BakedKeyTest`, trimmed.
- **TV:** six states 0 px.
- **Exit:** §9 passes.
- **Risk:** low; S9 proved B3 pixel-identical.
- **Rollback:** revert.

### T3 — Style, defaults, locks, store

- **Changes:**
  - `ThemeFile` reads an optional `style` into the `ui` types, and the component properties, `lock` and
    `id` (§4.3, §4.4).
  - Add `home/Props.kt` with `value()` and `setValue()` (§4.6).
  - `settings/Rows.kt` hides rows per §4.6, and the nine write sites use `setValue()`.
  - Recover `ThemeStore`.
- **Remove or do not bring:** `Option`, `options`, `pref:`, `checkPref`, `option()`, the `theme.*` types,
  the migrations map.
- **Unit tests:**
  - each style key over the defaults;
  - clamping and wrong types;
  - `value()` over all four precedence levels;
  - `setValue()` removes the pref at the theme default;
  - row visibility for every (component, property, parent, lock) combination;
  - an empty style equals Classic's `Look`.
- **TV:**
  - Classic 0 px;
  - a debug test pack with a default and a lock: the defaulted row shows and follows the theme, and the
    locked row is hidden.
- **Exit:** §9 passes.
- **Risk:** medium. A setting could silently stop applying; the visibility test makes each such case
  visible.
- **Rollback:** revert. Prefs are untouched.

### T4 — Picker and switch

- **Precondition:** T0b chose a method (§5).
- **Changes (if R):**
  - Recover `ThemePicker` and the Theme row (`a192fe56`). The row runs `readPack(id)`; if valid, it commits
    `theme_pack` and `reopen_settings`, then calls `recreate()`.
  - `onSaveInstanceState` stores the `HomeRef` and the scroll positions; `onPostCreate` restores them
    through `homeViewFor`/`homeFallback`.
  - `content.setSaveFromParentEnabled(false)` (§2.6). Every existing `recreate()` site gains focus restore,
    which closes S9's N6.
  - The crash guard (§4.8).
  - **Conditional:** if T0's recording shows cards without posters after a recreate, move `posters` to the
    companion with the same 6 MB cap.
- **If I:** recover `applyPack` with the D8 holder fixed first, and re-measure. The rest of this section
  does not apply.
- **Unit tests:**
  - `HomeRef` survives a save/restore round trip;
  - the crash-guard table of §4.8, one test per row;
  - an invalid pack never writes the pref.
- **TV:**
  - **an instrumented test switching `classic` → `rail` → `wall` → `classic` with a scrolled apps row (the
    `ClassCastException` case);**
  - 10 switches against the §5 limits;
  - focus on the same tile or the fallback;
  - the panel reopens on the Theme row;
  - a forced kill during the build, twice → Classic and the toast.
- **Exit:** §9 and §5 limits on every switch.
- **Risk:** medium. The video wallpaper restarts, as on main's dark flip.
- **Rollback:** revert. An older build ignores `theme_pack` and `theme_fails`.

### T5a — `rail` and `wall`

- **Changes:** two JSON files only. A Kotlin change means an engine gap: stop and fix it in its own PR.
- **Unit tests:** `BundledPacksTest` (all three), `NextBoxTest` fixtures measured from each pack.
- **TV, per pack:**
  - every component reachable from every other within 6 keys;
  - no dead key;
  - settings by §4.7 rules 1 and 2;
  - the wall cards reveal on Down and return on Up;
  - no overlaps (geometry tool);
  - jank and PSS.
- **Exit:** §9 for each pack. Assets ≤ 4 KB.
- **Rollback:** delete a pack folder. A missing id falls back to Classic.

### T5b — Release validation (docs PR)

- **Changes:** `CHANGELOG.md`, and add `design/theme-format.md` (the §4.3–§4.6 tables and the three files)
  as the author reference.
- **Steps:**
  1. Run every gate on the release APK.
     This includes the §5 limits on the physical TV for Classic, Rail and Wall (switch ≤ 500 ms, memory,
     blank frames), and settled PSS and jank per pack. T5a measured these only on the CI emulator, where
     they are advisory (§5 testing policy).
  2. Fill in the final size table.
  3. Record the open items.
- **Exit:** all gates pass on the release APK, or the release waits.

---

## 9. Acceptance criteria

Measured on the release build, on the same TV and in the same session as the build compared to. The limits
do not move to fit a result.

**Blocking gates (every PR):**

| Gate | Limit |
|---|---|
| Unit tests | all pass, count does not drop |
| Lint | 0 errors, baseline untouched |
| Classic pixels, six states | 0 differing pixels vs T0 |
| Classic geometry | 12 ids identical |
| Focus trace, 41 steps | identical to T0, no exception |
| Jank, median of 3 | ≤ T0 + 0.10 pp |
| Warm start, median of 5 | ≤ T0 + 10 ms |
| Cold start, median of 5 | ≤ T0 + 30 ms (parse, build and the guard write) |
| PSS, fresh Home | ≤ T0 + 1 MB |
| No new dependency, interface, base class, DI, event bus or reflection | grep of the diff |

**Blocking theme gates (from T2b):**

| Gate | Limit |
|---|---|
| Parse, every cold start | ≤ 10 ms |
| Build, every cold start | ≤ 30 ms |
| Switch (T4) | §5 table, every switch |
| Reachability per pack (T5a) | every component in ≤ 6 keys; no dead key; settings reachable |
| Bundled assets | ≤ 8 KB |

**Size: tracked target, not a merge gate.** Each PR reports its dex and APK delta in the PR body.

| T1a | T1b | T2a | T2b | T1c | T3 | T4 | T5a | Total |
|---|---|---|---|---|---|---|---|---|
| 0.5 KB | 1 KB | 3 KB | 8 KB | 4 KB | 10 KB | 3 KB | 0 | 29.5 KB |

The targets are estimates; only T1c has a measured precedent (S9 B3, +3,976 B). A PR more than 50 % over its
target lists what it contains and the smallest change that would bring it down. Merging anyway is the
user's call. After T2b, the targets for T3–T5 are re-based on measured numbers.

---

## 10. Later features

These are not built. They are listed only to show the design does not block them.

- **Editor**: it rewrites the `Node` tree. A per-theme override file keyed by `id` (`width`, `height`,
  `hidden`, order) is applied after the theme. It needs optional container ids and a JSON writer.
- **Native widgets**: one more case in the component `when`.
- **Android widget hosting**: an `appWidget` type with explicit ids (several instances, §4.3). One
  `AppWidgetHost` on the Activity, with `startListening`/`stopListening` in `onStart`/`onStop`. Widget ids
  are stored by node `id`.
- **Third-party themes**: the parser already treats every file as untrusted. Importing a `.plume.theme`
  file is one PR: copy into `files/themes/<id>/`, and `readPack` reads there after the assets. The crash
  guard (§4.8) already covers a hostile layout.

---

## 11. Critical review

| Abstraction | Requirement | Kept? |
|---|---|---|
| `Node` with `id` and `component` | Layouts; editor; widgets later | yes |
| Four primitives with a rule table | Layouts; no silent properties | yes |
| Component `when` | Five types | yes |
| `Stop` + `Box` + `nextBox` | D-pad in any layout | yes; the rules are Android's, not new |
| Five-rule nav flow | Overlap, reveal, edges | yes; each rule has a case in §4.5 |
| `value()`, `setValue()`, `lock` | Defaults without blocking users | yes |
| Hold-OK settings entry + empty-Home OK | Settings on every remote | yes, about 6 lines |
| Crash guard | A launcher must not loop | yes; Classic deliberately not guarded |
| `setSaveFromParentEnabled(false)` | AOSP `ScrollView` cast on `recreate()` | yes, 1 line (only with R) |
| `mem-objects.sh` | Prove release of the Activity | yes, tooling |
| In-place swap, rollback, drain | — | only if T0 picks I |
| MENU / SETTINGS key handling | — | **cut**: no guarantee |
| Per-theme user values | — | **deferred** |
| `dispose()`, registry, interface | — | **cut** |
| Static theme cache | — | **deferred** |

---

## 12. Remaining risks and decisions

**Risks:**
1. **Memory under R is unproven.** §2.6 is code reading. T0's object count decides. If `Activities` > 1
   after GC, a holder was missed and must be found by heap dump before T4.
2. **`getLocationInWindow` and transforms.** **Unverified** in the docs. The T2a device test covers a key
   pressed during a slide.
3. **`LayoutTransition` fidelity** (T1b). It is the highest visual risk. The container-owned fallback is
   defined.
4. **LinearLayout main-axis gravity is ignored.** From AOSP, not from the docs. The T2b instrumented test
   proves it.
5. **Classic's first top-icon Left** depends on measured boxes. `NextBoxTest` with T0's boxes proves it.
6. **The `recreate()` visible cost** (wallpaper decode, video restart, posters). Accepted on main today;
   T0's recording bounds it to 100 ms of blank.
7. **Global user values** mean a theme's default stops applying once the user picks another value for that
   property, in every theme. Picking the theme's own default again restores following.

**Decisions (user, 2026-12-12):**
1. **Q1 approved.** The switch method is chosen by the §5 measurement in T0, with the limits as written.
2. **Q2 approved.** Close #363 only after every local S9 commit and the `s9-engine-final` tag are verified on
   the remote (T0a).
3. **Q3 approved.** The top bar is optional. Settings access is guaranteed by §4.7. The S9 MENU and SETTINGS
   keys are not carried over.
4. **Q4: keep Classic exactly.** Top bar Down with no app shown, in By title mode, lands on a card as on
   main. This is implemented by the `cards` entry rule in §4.5, so the 41-step trace has no exception.

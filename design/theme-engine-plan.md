# S9: Level 1 theme engine plan

> **Status:** draft, revision 6. Architecture direction approved. Six review findings applied as targeted corrections (section 13). No application code exists for this plan.
> **Baseline:** `main` at `c1b803fa` (S8 merged).
> **Paths:** relative to `app/src/main/java/dev/plume/` unless a path starts with `app/`, `design/` or `tools/`.
> **Inputs:** `design/architecture-audit.md` (S7), `design/refactor-plan.md`, `design/component-independence-plan.md` (S8).

## 1. Goal

A developer must change the Home layout and the Home look with a configuration file. The developer must not change Kotlin code or compile a new APK.

A Level 1 theme contains configuration and assets. It contains no executable code.

Scope: Home screen only. S10 (component expansion), S11 (theme development and import), S12 (SDK) and S13 (monetization) stay out of scope.

## 2. Non-goals

- No theme editor and no live preview.
- No import of third-party theme files. Level 1 reads bundled themes only.
- No motion theming. Durations and curves stay in code (audit L8).
- No theme support for the internal layout of All apps, settings, Cue settings, setup or update pages. Those pages follow the Home palette. Their layout stays as it is.
- No second instance of one component. A theme has zero or one apps row, zero or one cards row, zero or one top bar, zero or one clock and zero or one Cue pill.
- No vertical card list in Level 1. The cards component renders a row.

## 3. Constraints that bind

| Constraint | Source | Effect on S9 |
|---|---|---|
| Zero runtime dependencies | refactor plan, `tools/pr-rules.sh` | `org.json` only. No schema library, no layout library. |
| No interfaces, base classes, DI, event buses or manager layers | refactor plan global constraints, audit section 10 | The engine uses plain data classes and functions. |
| Classes own their state; `MainActivity` orchestrates | refactor plan rules 4 and 7 | Rows keep their fields. `MainActivity` builds the tree and calls each row. |
| Manifest class names and preference keys do not change | refactor plan global constraints | New preferences use new keys. Existing keys keep their meaning. |
| Canvas is 960 × 540 dp | `activity_main.xml:2` | Theme sizes use dp. No percent units. |
| minSdk 26, targetSdk 36 | refactor plan | `LruCache`, `FocusFinder` and `Typeface.create` are available. |
| Code growth: 2 KB per PR (one batch), 12 KB in total | refactor plan (6 KB), S9 decision (section 12) | 1,936 B of the 6 KB remained. S9 raises the total to 12 KB. Code and assets are measured apart: code ≤ 2 KB per batch and ≤ 12 KB cumulative, assets ≤ 32 KB. |
| Behaviour, look and timing stay identical per step | refactor plan | The default theme must reproduce today's Home. Every step has a pixel and focus gate. |
| JVM tests cover pure code only | audit T4 | Parsing, resolution, order, placement and keys are pure and unit-tested. Views stay device-verified. |

Budget arithmetic: S6 reported +2,532 B and S8 +1,508 B against S0, so 1,960 B remained. The S8 commit table (579,310 → 580,818) implies 4,064 B in total, so 1,936 B remain. The 24 B difference comes from the two measurements, not from rounding. Use the S8 figure: 1,936 B remain.

## 4. What the engine must do

1. Place components with rows, columns, grids, docks and sidebars.
2. Set one source of look values: palettes, typography, spacing, dimensions, radii, focus and glass.
3. Derive D-pad navigation from the placed and visible components.
4. Load a versioned JSON document with assets, defaults and validation.
5. Reuse the existing components. The clock must become independent.
6. Load, switch and persist a theme, invalidate caches, and fall back safely.
7. Reproduce today's design as the default theme without a preference migration.
8. Stay light and never let a bad theme break Home.

## 5. Proposed architecture

### 5.1 Five parts

```
assets/themes/<id>/theme.json  +  assets
        │
        ▼
ThemeFile      parse, migrate, validate            (pure Kotlin, org.json)
        │
        ▼
Theme          immutable model: styles + layout tree + assets   (pure data)
        │
        ├──► Look        resolved values for this mode and glass      (pure data)
        │
        └──► HomeBuilder builds views from the layout tree            (Android)
                    │
                    ├── AppRow, WatchRow, TopRow, Clock, CueView
                    └── NavGroups   ordered focus groups + edges      (pure list)
```

The engine adds no process-wide state. `MainActivity` owns one `Theme`, one `Look`, one `HomeLayout` and one `NavGroups`.

Direct Boot does not change. `onCreate` sets a plain black `View` and returns before unlock (`MainActivity.kt:256-259`). The engine runs only after `ready` is true.

### 5.2 Layout model

A layout is a tree of five container types, one spacer, and named component slots.

| Type | Behaviour | Android view |
|---|---|---|
| `column` | Children stack vertically. | `LinearLayout` vertical |
| `row` | Children stack horizontally. | `LinearLayout` horizontal |
| `grid` | Fixed column count, children fill cells. | `GridLayout` |
| `dock` | Children overlay one area and align to an edge or the centre. `anchor` = `top`, `bottom`, `start`, `end` or `center`. | `FrameLayout` |
| `sidebar` | Children stack vertically inside a rail of fixed width on `edge` = `start` or `end`. The rail is one navigation area. | `LinearLayout` vertical, fixed width |
| `spacer` | Empty leaf. Takes `size` or `weight`. | `Space` |

**Field set.** This list is closed. Any other key is ignored.

| Field | Applies to | Values |
|---|---|---|
| `type` | container, spacer | one of the six names above |
| `children` | container | array of 1–16 nodes |
| `component` | leaf | `clock`, `topBar`, `apps`, `cards`, `cue` |
| `size` | any child | integer 0–960 (dp), `"wrap"` or `"fill"` |
| `weight` | child of `column`, `row`, `grid`, `sidebar` | number 0–100 |
| `padding` | container, component | `[top, start, bottom, end]` in dp |
| `margin` | any child | `[top, start, bottom, end]` in dp |
| `gravity` | child of `dock`, or a component in a `row`/`column` | `start`, `end`, `center`, `top|start`, `top|center`, `top|end`, `bottom|start`, `bottom|center`, `bottom|end` |
| `anchor` | `dock` | `top`, `bottom`, `start`, `end`, `center` |
| `edge` | `sidebar` | `start`, `end` |
| `columns` | `grid` | integer 1–8 |
| `items` | `apps`, `cards` | `apps`: `row`, `column` or `grid`. `cards`: `row` only. |
| `perRow` | `apps`, `cards` | integer 1–8, or `"pref:row_size"` |
| `title` | `cards` | boolean, default `true` |
| `show` | `cards` | `always`, `down`, `never`, `"pref:row_show"`; default `always` |

Defaults: `size` = `wrap`, `weight` = 0, `padding` = 0, `margin` = 0, `gravity` = `start`, `columns` = 1, `items` = `row`, `perRow` = 4, `title` = true, `show` = `always`, `anchor` = `top`, `edge` = `start`.

A `pref:` value names a **preference key** from the options map (for example `row_size` or `row_show`). The theme must also list the matching option name (`rowSize`, `rowShow`). Any other `pref:` value is a validation error. `pref:row_size` resolves to 8, 6 or 4 tiles through `ROW_SIZES`.

Rules:

- A node has exactly one of `type` or `component`. A node with both, or with neither, is a validation error.
- No absolute x/y. The tree alone decides position. This keeps focus derivable and validation possible.
- A component measures its **host**, not the screen. Today `AppRow.rowTileWidth()` uses `displayMetrics.widthPixels - dp(96)` and `WatchRow.watchCard()` uses the screen width (`AppRow.kt:171`, `WatchRow.kt:379`). S9a changes both to the host width. For `classic` the host is the screen minus the 48 dp padding on each side, so the result is identical.
- `apps` with `items: row` uses `AppRow` inside a `SnapScrollView`. `items: column` stacks the same tiles in a vertical host. `items: grid` uses a `GridLayout` with `perRow` columns and a 2-D focus rule (Left/Right in a row, Up/Down to the same column, clamped).
- `cards` with `items: row` keeps `WatchRow`, its title and its scroll. `perRow` sets the card width from the host width.
- One component slot appears at most once. Duplicate = validation error. Absent = every reader uses a nullable accessor.
- The component name is the layout id: `clock`, `topBar`, `apps`, `cards`, `cue`. The same name is used in navigation, focus keys and settings areas.
- `cue` must sit in a `dock`. The validator rejects `cue` in a `column`, `row`, `grid` or `sidebar`.

### 5.3 Appearance model

One `Look` object holds every value that changes with the theme.

```kotlin
internal class Look(
    val dark: Boolean,
    val glass: GlassSpec?,
    val fg: Int, val ground: Int,
    val cardRest: IntArray, val cardLit: IntArray,
    val rimTop: Int, val rimSide: Int, val rimTopLit: Int, val rimSideLit: Int,
    val sheenTop: Int, val sheenBottom: Int,
    val type: Face, val space: Space, val shape: Shape,
    val focus: Focus, val bannerDim: Float,
)
```

- `Look` is immutable. `equals` compares every field, including array contents. Section 8.2 (R2) depends on it.
- `dark`, `fg`, `ground`, `cardRest` and `cardLit` become computed getters that read `look`. `look` starts as `lookOf(defaultTheme, false, GlassLook(null, false, Backdrop.PLAIN))`, so a read before the first pack applies is defined. `applyTheme` calls `lookOf(activeTheme, wantDark(), glassLook())` and assigns the result once. The pack's type, space, shape and focus values therefore survive a dark flip or a glass change.
- The ink ladder, `label`, `fittingLabel`, `secondary`, `pill` and `panelShadow` move to `ui/Look.kt` and `ui/Ui.kt`. They take `Look` or `Context` (U1).
- `Face` holds: `clockSize`, `clockFace`, `dateSize`, `weatherSize`, `featuredSize`, `appsTitleSize`, `appsTitleFace`, `rowTitleSize`, `tileLabelSize`.
- `Space` holds: `gridGap`, `rowGap`.
- `Shape` holds: `tileRadius`, `cardRadius`, `pillRadius`, `panelRadius`.
- `Focus` holds: `lift`, `rise`, `duration`, `sheenAlpha`.
- Typography uses the three clock faces and three title faces that the code already resolves: `light`, `bold`, `serif` for the clock, `light`, `medium`, `bold` for titles. `serif` maps to the bundled `R.font.clock_serif` (`Appearance.kt:47`). A theme cannot ship a font file in Level 1.
- `GlassSpec` takes the numbers that the `GlassStyle` enum carries today (`ui/Glass.kt:126-138`): `tintRest`, `tintLit`, `dim`, `scrim`, `radius`, `lens`, `grain`, `edge`, `shade`. The enum is removed, and its two entries become the `FROSTED` and `CLEAR` `GlassSpec` constants, with today's numbers. `GlassLook` keeps `style` as the stored choice and gains the `GlassSpec`, so `Look.equals` sees every number that changes the glass and a Clear pane no longer carries the Frosted numbers.

### 5.4 Navigation model

Navigation stays a small ordered list. It does not become a graph document.

- The builder emits `NavGroups`: one group per focusable component. A group has `id`, `entry()`, `first()` and `viewFor(key)`. The list order is the geometric reading order defined below, not the declaration order.
- The cards group has two stops: its title (when shown) and its card row. The row code keeps the title-to-card move. The outer list moves between groups.
- Up/Down move between groups. Left/Right stay inside a group, with the edge rules that already exist. The apps row still wraps on Right; the cards row still stops at the edges.
- A hidden or empty group is absent from the list.
- **One exception, and it is today's behaviour:** a cards group with `show = "down"` is absent from the list while hidden, but the group directly above it keeps a Down target for it. That target first shows the group, then focuses its entry. This replaces the invisible stand-in card. A `show = "never"` group has no Down target.
- `sidebar` inserts its groups into the list and marks the side edge. Left/Right crosses between the rail and the main area.
- The Cue pill stays outside the vertical chain. It keeps its own key handling.
- Focus restore uses `HomeRef(group, key)`. The key is the tile package or `card|…`. The group id is the component name. This resolves N4 without a preference format change.

**Algorithm across nested containers.** Group order is not the declaration order. After the first layout, the builder records each group's `Rect` and sorts the groups by geometry: top ascending, then start ascending. The sort is the reading order of the tree, whatever the nesting. `NavMap` holds the ordered groups with their rects and is rebuilt on every layout change.

- `Up` / `Down`: keep the groups that lie fully above or below the focused item and overlap it horizontally by at least 1 dp. Of those, take the smallest vertical gap, then the smallest |centre x| difference. If no group overlaps, take the group with the smallest distance between centres in that direction. Empty candidates = no move.
- `Left` / `Right`: move inside the group first, with the edge rules that exist today. At a group edge, look for a group that overlaps the focused item's vertical span in that direction, nearest first, and focus its nearest entry. This is the rule that crosses a `sidebar` and a main column, and that crosses between two children of a `dock`.
- `grid` inside `apps`: Left/Right move one cell, Up/Down move one grid row and keep the column index. At an edge the index clamps. No wrap.
- `sidebar`: one vertical band. Its child groups keep their own order inside the band. Left/Right leave the band only at its outer edge; the inner edge points into the main area.
- Hidden or empty groups are absent from `NavMap`, so no rule can reach them.
- The whole rule is a pure function, `navTarget(map: NavMap, current: Rect, key: Int): String?`, tested on rect fixtures without a device. Views are asked only to focus the returned key.

A group whose items are not all visible (a scrolling row or grid) keeps the item-level edge rule: the row scrolls before the edge crosses.

### 5.5 Theme document

`assets/themes/<id>/theme.json`. The default pack is in section 7.1.

**Top-level keys.** All are required. An unknown key is ignored.

| Key | Type | Rule |
|---|---|---|
| `schema` | int | Document schema. Missing = validation error. Value < current = run the migrator chain in memory. Value > current = reject with "theme needs a newer Plume". Current value: `1`. |
| `engine` | int | Minimum engine. Missing or > `1` = reject. |
| `id` | string | `[a-z0-9-]{1,32}`. Must equal the folder name. |
| `name` | string | Display name, 1–64 chars. |
| `options` | array | Subset of the names in the options map. Empty array is legal. |
| `styles` | object | Section below. |
| `layout` | object | One root container or component. |

**Options map.** A theme that omits an option ignores that preference.

| Option | Preference key | Values | What it changes |
|---|---|---|---|
| `rowSize` | `row_size` | `standard`, `large`, `largest` | Tiles per app row: 8, 6 or 4 |
| `rowAlign` | `row_align` | `left`, `centre`, `right` | Where a row of few tiles sits in its host |
| `appNames` | `names` | `focus`, `always`, `never` | Tile label visibility |
| `rowShow` | `row_show` | `always`, `down`, `never` | Cards row visibility |
| `cardsRows` | `cards_rows` | the `ShowRows` modes | How `WatchRow` fills its cards |
| `rowDrop` | `row_drop` | boolean | Cards row drops below the app row when the space is tight |
| `topBarOrder` | `top_bar` | comma list of icon keys | Left-to-right order of the top-bar icons |
| `clockSize` | `clock_size` | 38, 48, 60 | Clock size in sp |
| `clockFace` | `clock_style` | `light`, `bold`, `serif` | Clock typeface |

**Styles.**

| Key | Fields |
|---|---|
| `palette.light`, `palette.dark` | `ground`, `text`, `cardRest[2]`, `cardLit[2]`, `rimTop`, `rimTopLit`, `rimSide`, `rimSideLit`, `sheenTop`, `sheenBottom`, `bannerDim` |
| `type` | `clockSize`, `clockFace`, `dateSize`, `weatherSize`, `featuredSize`, `appsTitleSize`, `appsTitleFace`, `rowTitleSize`, `tileLabelSize` (sizes in sp). `clockFace` ∈ `light`, `bold`, `serif`; `appsTitleFace` ∈ `light`, `medium`, `bold` |
| `space` | `gridGap`, `rowGap` (dp) |
| `shape` | `tileRadius`, `cardRadius`, `pillRadius`, `panelRadius` |
| `focus` | `lift`, `rise`, `duration`, `sheenAlpha` |
| `glass.frosted`, `glass.clear` | each: `tintRest`, `tintLit`, `dim`, `scrim`, `radius`, `lens`, `grain`, `edge`, `shade`. Two blocks, because Frosted and Clear carry different numbers today (`ui/Glass.kt:136-137`) |

`wallpaper` and `auto` modes change `dark`, not the palette structure. The two `glass` blocks resolve into two `GlassSpec` values. `glass_style` still selects Off, Frosted or Clear: Off gives a null spec, and Frosted or Clear picks the matching block. The numbers in the packs equal the enum constants at `ui/Glass.kt:136-137`, so `classic` looks the same.

**Validation.** Unknown fields are ignored (forward compatibility). Unknown values are errors, except an unknown container `type`, which drops that subtree and increments `dropped`; the picker shows "N parts unsupported". An unknown component name is always an error.

**Limits.** File ≤ 64 KB, JSON depth ≤ 8, nodes ≤ 64, assets ≤ 32 files, image ≤ 1024 px per side (decoded with `inSampleSize` to the display size), name ≤ 64 chars. The three bundled packs carry JSON only, ≤ 32 KB in total. The 2 MB asset limit applies from S11, when users can import a pack.

### 5.6 Component integration

| Component | Today | After S9 |
|---|---|---|
| Clock (+ date, weather, featured) | `TextClock` and three `TextView`s in XML, read by id in 12 places | `home/Clock.kt` owns the four views; `layout.clock`, `layout.date`, `layout.weather`, `layout.featured` are nullable |
| Top bar | `TopRow(a)` reads `wifi.parent` and 9 ids | `TopRow(a: MainActivity, bar: LinearLayout?, icons: Map<Int, ImageView>)`; the class keeps `MainActivity` (audit C8) |
| Apps row | `AppRow` binds `R.id.appRow` | `AppRow(a, host: LinearLayout?)`, axis from `items`; tiles sized from the host |
| Cards row + title | `WatchRow` binds three ids | `WatchRow(a, host, title, scroll)`; title is a stop in the cards group |
| Cue pill | `CueView` finds the clock's parent | `cue` in a `dock`; `CueView` receives its anchor view |
| Future component | — | Add the slot to the whitelist, a class with `host`, `first()`, `viewFor(key)`, `key(e)`, and one builder branch. No engine change. |

### 5.7 Lifecycle

1. **Load.** After `ready`, read `theme_pack` (default `classic`). Open `assets/themes/<id>/theme.json`. Parse and validate.
2. **Resolve.** Build `Theme`, then `Look` for the current mode and glass. Keep both in memory. Do not parse again until the theme id changes.
3. **Snapshot.** Record `Look`, the focused `HomeRef`, the scroll offsets of every scrollable group, the apps package list and its generation, the cards list and its mode, the edit state (`editing` flag and the held key), and `pendingRebuild`.
4. **Build detached.** Build the tree into a new root that is not attached. Measure it against the host size. Check: at least one focusable component, non-zero root size, `cue` only in a dock, no component outside its host.
5. **Commit.** One call swaps the subtree: `homeHost.removeAllViews(); homeHost.addView(newRoot)`. Then apply `Look`, re-point the row hosts at the new views, apply glass, fit ink, restore focus and scroll.
6. **Persist.** Write `theme_pack` only after the commit returns without an exception.
7. **Rollback.** If any step from 3 to 5 throws, `homeHost.removeAllViews(); homeHost.addView(oldRoot)`, then restore the snapshot field by field. Old views were never detached from their row objects, so their bindings are still valid. `theme_pack` keeps the previous value, which is the working one.
8. **Isolation.** A swap never registers or unregisters a receiver, a sensor, a key handler or an observer. Those hang off `MainActivity` and the row objects, and they survive both a commit and a rollback. Only `host` references and views change.
9. **Failure signal.** A rejected pack keeps the current theme and shows one message: "Theme failed, previous one kept". A rejected pack at boot renders the last known good pack.
10. **Cache.** Baked tile bitmaps carry `lookRev` and every colour. A theme change evicts them.
11. **Refresh.** A dark flip, a glass change or a wallpaper change rebuilds in place. `recreate()` stays only for the Direct Boot unlock, where no focus exists and prefs were unreadable.

### 5.8 Backward compatibility

- `classic` reproduces today's Home pixels. The values come from `activity_main.xml` and the companion constants.
- Existing preferences keep their keys and meaning. `classic` reads them through `options`.
- No migration runs.
- `SettingsTransfer` version stays `1`. `theme_pack` joins the transfer whitelist (`settings/SettingsTransfer.kt:33`) in S9p.
- The theme id is separate from the `theme` key (light/dark/wallpaper/auto). The document and the UI call the pack a **theme pack** to avoid the clash.

### 5.9 Performance and security

Performance:

- Parse and validate once per pack. Target ≤ 10 ms for a 64 KB document.
- Build ≤ 30 ms. Swap ≤ 120 ms.
- The engine adds ≤ 0.5 MB of idle memory. The baked cache is capped at 1 MB and is evicted on every pack change, so a flip does not add a second cache. The PSS gate measures after eviction.
- Navigation uses a precomputed group list: O(groups) per key, no allocation on the key path.
- No reflection, no regex on the key path, no new threads.

Security:

- A theme has no code, no network access, no file writes and no intents.
- Asset paths are relative, contain no `..` and start with `themes/<id>/`.
- Limits: section 5.5. Images decode with `inJustDecodeBounds` then `inSampleSize`.
- Colours must match `#RRGGBB` or `#AARRGGBB`. Numbers outside the declared range are errors, not clamps.
- `org.json` has no depth limit. The validator checks depth before it walks the tree and treats `StackOverflowError` as a validation failure.

### 5.10 Access and recovery

A theme must never be able to lock the user out.

- `topBar` is optional. A pack without it is legal.
- Two paths to Settings live outside the layout tree and cannot be themed away: `KEYCODE_SETTINGS`, and a long press of `KEYCODE_MENU`. `onKeyDown` handles both before `routeKey`.
- The settings scrim, All apps, the screensaver and the setup flow are not children of the theme tree, so a broken layout cannot hide them.
- The Theme page in Settings opens on the current pack, lists `classic` first, and has one action: "Reset to Classic". `openLauncherSettings(R.string.theme)` already exists as a route (`MainActivity.kt:345`).
- The stored pack is written only after a successful commit (section 5.7). A fault keeps the previous value, so boot renders the last known good pack. If that pack fails too, boot renders `classic`.
- The validator requires at least one of `clock`, `topBar`, `apps`, `cards`. A Home with nothing to focus cannot be stored, so a pack cannot ship without an exit.
- Recovery is thus three layers: key path, Settings picker, and the last-known-good value on disk.

### 5.11 Apps modes: scroll, labels, editing and focus

| Mode | Host | Scroll | Focus | Labels | Editing |
|---|---|---|---|---|---|
| `row` | `SnapScrollView` horizontal | page = host width, wraps at both ends (today) | Left/Right, step 1 | per `appNames` | on, today's `editKey` |
| `column` | `SnapScrollView` vertical | page = host height, stops at the ends | Up/Down, step 1 | always shown, band always reserved | off in Level 1; the settings row says "Reorder needs a row or grid layout" |
| `grid` | `SnapScrollView` vertical + rows of `perRow` | page = host height | 2-D: Left/Right one cell, Up/Down one row with column memory, clamp at edges | per `appNames` | on, reorder by key inside the grid |

- `perRow` applies to `row` and `grid`. In `column` it is ignored; the validator warns, it does not reject.
- Label band: height = `tileLabelSize` + 4 dp, reserved even when `appNames = focus`, so a focus lift never clips a label. With `never` the band collapses and the tile takes the space.
- Scroll on focus: after a move, `requestChildRectangleOnScreen` with an 8 dp margin, both axes.
- `viewFor(key)` and `HomeRef` work in all three modes, so focus restore returns to the item and its scroll offset.
- `AppRow` keeps one instance. `axis` is a field, not a second class. S9p adds `column` and `grid`; S9a must keep `row` pixel-identical.

### 5.12 Visual regression method

A screenshot gate is only useful if two runs of the same build produce the same image. The Home clock, the weather text and the card art are live, so the gate masks them instead of freezing them.

- Fixed conditions: release APK built from the branch, the test TV, `window_animation_scale`, `transition_animation_scale` and `animator_duration_scale` set to 0, one fixed wallpaper, airplane mode off but no provider changes during the run.
- Mask rects come from `HomeLayout`: the clock, the date, the weather line, the featured strip, and each card's art rect. The mask is the union of those rects, with a 2 dp margin.
- Stability check: capture two frames 1 s apart. The masked area must be byte-identical, which proves the clock moved only inside the mask.
- Comparison: `sha256` per region (four quadrants and the full frame after masking). Pass = every region hash equals the baseline. A difference names the region, not just "differs".
- Tooling: `tools/theme-shots.sh` takes the six shots, writes the masks, and prints the region hashes. It is a shell plus `adb` script, like `tools/focus-trace.sh`.
- Growth is measured, not inferred: `unzip -l` on the release APK gives the `classes*.dex` total (code) and the `assets/themes/**` plus new `res` files total (assets). Both are printed per PR, with the total APK delta.

## 6. Alternative approaches

### 6.1 Layout model

| Option | Pros | Cons | Verdict |
|---|---|---|---|
| **Container tree (chosen)** | Focus derives from child order; structurally validatable; maps to platform views; rows, columns, grids, docks and sidebars | Needs a recursive builder and a container whitelist | Use |
| Absolute slots (Launcher3 style) | Highest freedom; simple renderer | Overlap and off-screen states are legal; focus needs hit-testing; no reflow for a rail | Reject |
| Kodi-style absolute + conditions | Proven for skins; very expressive | Effectively a UI language; unvalidatable by hand; far over budget | Reject |
| Constraint solver | Arbitrary relations | A dependency; focus non-deterministic; validation needs solving; cost exceeds the budget | Reject |

### 6.2 Navigation

| Option | Pros | Cons | Verdict |
|---|---|---|---|
| **Ordered groups from the tree (chosen)** | Small; JVM-testable; matches today's behaviour; hidden groups disappear | One declared exception for `show = down` | Use |
| Explicit `nextFocus*` graph | Arbitrary topology; platform search | Dangling ids throw; must regenerate per build; duplicates the platform | Later, per component only |
| Per-row `NavRule` interface | Clean contract | An interface, which the rules forbid | Reject |

### 6.3 Look values

| Option | Pros | Cons | Verdict |
|---|---|---|---|
| **One per-Activity `Look`** | No global state; testable; `equals` drives the rebuild check | One more field on `MainActivity` | Use |
| Global `object Look` | Least plumbing | Mutable global state; breaks Direct Boot gating and previews | Reject |
| Token framework or `colors.xml`/`dimens.xml` rewrite | Familiar | A framework; cannot set values XML already baked | Reject |

### 6.4 Theme source

| Option | Pros | Cons | Verdict |
|---|---|---|---|
| **Bundled assets only** | No trust problem; no Zip Slip; no storage permission | A new theme needs a release | Use for Level 1 |
| Import from storage or a zip | Users can add themes | Trust, size, traversal, migration, support cost; belongs to S11 | Defer |

## 7. Example theme configurations

These are the three packs that S9 ships. All three parse as JSON (checked with `jq`).

### 7.1 `classic` (default, equals today's Home)

```json
{
  "schema": 1, "engine": 1, "id": "classic", "name": "Plume Classic",
  "options": ["rowSize", "rowAlign", "appNames", "rowShow", "cardsRows", "rowDrop",
              "topBarOrder", "clockSize", "clockFace"],
  "styles": {
    "palette": {
      "light": { "ground": "#F3F5F7", "text": "#111214",
                 "cardRest": ["#F0E2E5E9", "#F0D8DCE1"], "cardLit": ["#FFFFFFFF", "#FFFFFFFF"],
                 "rimTop": "#17FFFFFF", "rimTopLit": "#38FFFFFF",
                 "rimSide": "#0AFFFFFF", "rimSideLit": "#17FFFFFF",
                 "sheenTop": "#40FFFFFF", "sheenBottom": "#00FFFFFF", "bannerDim": 0.3 },
      "dark":  { "ground": "#000000", "text": "#F5F5F5",
                 "cardRest": ["#E60B0B0B", "#E6040404"], "cardLit": ["#F2141414", "#F2070707"],
                 "rimTop": "#17FFFFFF", "rimTopLit": "#38FFFFFF",
                 "rimSide": "#0AFFFFFF", "rimSideLit": "#17FFFFFF",
                 "sheenTop": "#40FFFFFF", "sheenBottom": "#00FFFFFF", "bannerDim": 0.3 }
    },
    "type":  { "clockSize": 48, "clockFace": "light", "dateSize": 15,
               "weatherSize": 15, "featuredSize": 15, "appsTitleSize": 15,
               "appsTitleFace": "medium", "rowTitleSize": 14, "tileLabelSize": 13 },
    "space": { "gridGap": 16, "rowGap": 10 },
    "shape": { "tileRadius": 8, "cardRadius": 8, "pillRadius": 24, "panelRadius": 22 },
    "focus": { "lift": 1.08, "rise": 4, "duration": 160, "sheenAlpha": 0.25 },
    "glass": {
      "frosted": { "tintRest": 56, "tintLit": 107, "dim": 0.35, "scrim": 85,
                   "radius": 5, "lens": 1.0, "grain": true, "edge": 51, "shade": 26 },
      "clear":   { "tintRest": 13, "tintLit": 32, "dim": 0.25, "scrim": 64,
                   "radius": 2, "lens": 1.1, "grain": false, "edge": 89, "shade": 38 }
    }
  },
  "layout": {
    "type": "column", "padding": [27, 48, 32, 48],
    "children": [
      { "type": "dock", "anchor": "top", "size": "wrap", "children": [
        { "component": "clock", "gravity": "start" },
        { "component": "topBar", "gravity": "end" },
        { "component": "cue", "gravity": "top|center" }
      ]},
      { "type": "spacer", "weight": 1 },
      { "component": "apps", "items": "row", "perRow": "pref:row_size" },
      { "component": "cards", "items": "row", "perRow": 4,
        "show": "pref:row_show", "title": true }
    ]
  }
}
```

The four numbers are top, start, bottom, end. The `classic` values are today's `activity_main.xml` padding.

### 7.2 `rail` (left sidebar, cards on the right)

```json
{
  "schema": 1, "engine": 1, "id": "rail", "name": "Rail",
  "options": ["appNames"],
  "styles": {
    "palette": {
      "light": { "ground": "#F3F5F7", "text": "#111214",
                 "cardRest": ["#F0E2E5E9", "#F0D8DCE1"], "cardLit": ["#FFFFFFFF", "#FFFFFFFF"],
                 "rimTop": "#17FFFFFF", "rimTopLit": "#38FFFFFF",
                 "rimSide": "#0AFFFFFF", "rimSideLit": "#17FFFFFF",
                 "sheenTop": "#40FFFFFF", "sheenBottom": "#00FFFFFF", "bannerDim": 0.3 },
      "dark":  { "ground": "#000000", "text": "#F5F5F5",
                 "cardRest": ["#E60B0B0B", "#E6040404"], "cardLit": ["#F2141414", "#F2070707"],
                 "rimTop": "#17FFFFFF", "rimTopLit": "#38FFFFFF",
                 "rimSide": "#0AFFFFFF", "rimSideLit": "#17FFFFFF",
                 "sheenTop": "#40FFFFFF", "sheenBottom": "#00FFFFFF", "bannerDim": 0.3 }
    },
    "type":  { "clockSize": 38, "clockFace": "light", "dateSize": 13,
               "weatherSize": 13, "featuredSize": 13, "appsTitleSize": 13,
               "appsTitleFace": "medium", "rowTitleSize": 14, "tileLabelSize": 12 },
    "space": { "gridGap": 12, "rowGap": 12 },
    "shape": { "tileRadius": 10, "cardRadius": 12, "pillRadius": 24, "panelRadius": 22 },
    "focus": { "lift": 1.06, "rise": 3, "duration": 160, "sheenAlpha": 0.25 },
    "glass": {
      "frosted": { "tintRest": 56, "tintLit": 107, "dim": 0.35, "scrim": 85,
                   "radius": 5, "lens": 1.0, "grain": true, "edge": 51, "shade": 26 },
      "clear":   { "tintRest": 13, "tintLit": 32, "dim": 0.25, "scrim": 64,
                   "radius": 2, "lens": 1.1, "grain": false, "edge": 89, "shade": 38 }
    }
  },
  "layout": {
    "type": "row", "padding": [24, 28, 28, 28],
    "children": [
      { "type": "sidebar", "edge": "start", "size": 300, "children": [
        { "component": "clock", "size": "wrap" },
        { "component": "apps", "items": "column", "weight": 1 }
      ]},
      { "type": "column", "weight": 1, "children": [
        { "type": "dock", "anchor": "top", "size": "wrap", "children": [
          { "component": "topBar", "gravity": "start" }
        ]},
        { "type": "spacer", "weight": 1 },
        { "component": "cards", "items": "row", "perRow": 3, "title": true },
        { "type": "spacer", "size": 12 },
        { "type": "dock", "anchor": "bottom", "size": "wrap", "children": [
          { "component": "cue", "gravity": "end" }
        ]}
      ]}
    ]
  }
}
```

### 7.3 `wall` (full-screen app grid, cards only on Down)

```json
{
  "schema": 1, "engine": 1, "id": "wall", "name": "Wall",
  "options": ["appNames"],
  "styles": {
    "palette": {
      "light": { "ground": "#F3F5F7", "text": "#111214",
                 "cardRest": ["#F0E2E5E9", "#F0D8DCE1"], "cardLit": ["#FFFFFFFF", "#FFFFFFFF"],
                 "rimTop": "#17FFFFFF", "rimTopLit": "#38FFFFFF",
                 "rimSide": "#0AFFFFFF", "rimSideLit": "#17FFFFFF",
                 "sheenTop": "#40FFFFFF", "sheenBottom": "#00FFFFFF", "bannerDim": 0.3 },
      "dark":  { "ground": "#000000", "text": "#F5F5F5",
                 "cardRest": ["#E60B0B0B", "#E6040404"], "cardLit": ["#F2141414", "#F2070707"],
                 "rimTop": "#17FFFFFF", "rimTopLit": "#38FFFFFF",
                 "rimSide": "#0AFFFFFF", "rimSideLit": "#17FFFFFF",
                 "sheenTop": "#40FFFFFF", "sheenBottom": "#00FFFFFF", "bannerDim": 0.3 }
    },
    "type":  { "clockSize": 38, "clockFace": "bold", "dateSize": 13,
               "weatherSize": 13, "featuredSize": 13, "appsTitleSize": 13,
               "appsTitleFace": "medium", "rowTitleSize": 13, "tileLabelSize": 12 },
    "space": { "gridGap": 14, "rowGap": 14 },
    "shape": { "tileRadius": 12, "cardRadius": 12, "pillRadius": 24, "panelRadius": 22 },
    "focus": { "lift": 1.1, "rise": 2, "duration": 160, "sheenAlpha": 0.25 },
    "glass": {
      "frosted": { "tintRest": 56, "tintLit": 107, "dim": 0.35, "scrim": 85,
                   "radius": 5, "lens": 1.0, "grain": true, "edge": 51, "shade": 26 },
      "clear":   { "tintRest": 13, "tintLit": 32, "dim": 0.25, "scrim": 64,
                   "radius": 2, "lens": 1.1, "grain": false, "edge": 89, "shade": 38 }
    }
  },
  "layout": {
    "type": "column", "padding": [24, 40, 24, 40],
    "children": [
      { "type": "dock", "anchor": "top", "size": "wrap", "children": [
        { "component": "clock", "gravity": "start" },
        { "component": "topBar", "gravity": "end" },
        { "component": "cue", "gravity": "top|center" }
      ]},
      { "component": "apps", "items": "grid", "perRow": 6, "weight": 1 },
      { "component": "cards", "items": "row", "perRow": 6, "title": true, "show": "down" }
    ]
  }
}
```

`show = "down"` means the cards row appears when focus moves down from the app grid, and hides when focus returns. The apps group keeps a Down target for it (section 5.4).

## 8. Implementation steps

Each step is one commit. Steps group into ten batches (section 8.2). Each batch is one branch, one PR, one build, one CI run and one approval cycle. Each step keeps the default Home identical, except where the step says so.

| Step | Work | Findings | Main files |
|---|---|---|---|
| **S9a** | Add `HomeLayout`: resolve every Home view once, with nullable fields and a top-icon map. Give `AppRow`, `WatchRow` and `TopRow` a nullable host and internal guards. Size tiles from the host width. Add `home/Clock.kt` and remove every read of `clock`, `date`, `weather` and `featured` by id. | C2 | `MainActivity.kt`, `home/HomeLayout.kt`, `home/Clock.kt`, `home/AppRow.kt`, `home/WatchRow.kt`, `home/TopRow.kt`, `home/Appearance.kt`, `home/Ink.kt`, `home/HomePages.kt`, `cue/CueView.kt`, `settings/Rows.kt`, `settings/SettingsPanel.kt`, `wallpaper/Pickers.kt` |
| **S9b** | Replace the invisible stand-in card with a measured spacer and a pure `placement()` function. Update `first()`, `cardsShown` and the restore fallback. | N8 | `home/WatchRow.kt`, `home/ShowRows.kt`, `home/HomeNav.kt` |
| **S9c** | Replace the `when (v)` navigation with `NavGroups` built in layout order. Keep the Cue branch and every Left/Right edge rule. | N1 | `home/HomeNav.kt`, `home/NavGroups.kt` |
| **S9d** | Move the title-pill and per-channel key hooks into `WatchRow.key(...)`. `routeKey` calls one method. | N2 | `MainActivity.kt`, `home/WatchRow.kt` |
| **S9e** | Add `Look` and `lookOf`. Default `Look` before the first apply. `applyTheme` assigns once. `dark`, `fg`, `ground`, `cardRest` and `cardLit` become getters. Tiles read `Look`. | L1 | `ui/Look.kt`, `home/Appearance.kt`, `home/Tiles.kt`, `MainActivity.kt` |
| **S9f** | Move the ink ladder, `label`, `fittingLabel`, `secondary`, `panelShadow` and `pill` off `MainActivity`. Callers use `Look` and `Context`. | U1 | `ui/Look.kt`, `ui/Ui.kt`, `home/Ink.kt`, `home/Tiles.kt`, `settings/*`, `cue/*` |
| **S9g** | Give the baked cache a 1 MB byte budget. Build every key from `lookRev`, radius and all colours, including the sheen colour. | R1 | `home/Tiles.kt`, `MainActivity.kt`, `home/BakedKey.kt` |
| **S9h** | Add `GlassSpec`: replace the `GlassStyle` enum numbers with a data class, keep `FROSTED` and `CLEAR` as two constants with today's numbers, and put the selected spec in `Look`. Compare the full `Look` in `applyGlass`, not the glass style only. Rebuild the rows when `Look` changes. | R2, L1 | `wallpaper/WallpaperLoad.kt`, `MainActivity.kt` |
| **S9i** | Compute the cards drop from the cards block's own span, not from `watchScroll.bottom - appScroll.bottom`. | C5 | `home/WatchRow.kt`, `home/ShowRows.kt` |
| **S9j** | Replace `AREA_*` ints with an `Area` enum and `HomeLayout.viewsFor(area)`. | C6 | `MainActivity.kt`, `home/HomeLayout.kt`, `settings/Rows.kt`, `settings/SettingsPanel.kt` |
| **S9k** | Add `HomeRef` (group id + item key). Save and restore focus and return targets through it. | N4 | `home/HomeRef.kt`, `home/HomeNav.kt`, `MainActivity.kt`, `allapps/RecentApps.kt` |
| **S9l** | Add `rebuildHome()` (spec in section 8.1). Convert six `recreate()` sites. Keep the Direct Boot unlock site. | N6 | `MainActivity.kt`, `settings/SettingsPanel.kt`, `settings/Backup.kt`, `wallpaper/WallpaperLoad.kt` |
| **S9m** | Add `theme/`: model, parser, migrator, validator, limits and unit tests. Add `themes/classic/theme.json`. Do not apply it yet. | schema | `theme/Theme.kt`, `theme/ThemeFile.kt`, `theme/ThemeRules.kt`, `assets/themes/classic/theme.json` |
| **S9n** | Add `HomeBuilder`. Build the default Home from `themes/classic`. Delete the fixed Home tree from `activity_main.xml`; keep the wallpaper, overlays and settings views. | layout engine | `theme/HomeBuilder.kt`, `home/HomeLayout.kt`, `MainActivity.kt`, `res/layout/activity_main.xml` |
| **S9o** | Add `theme/ThemeStore.kt`: `theme_pack` persistence, load on start and the fallback path. | lifecycle | `theme/ThemeStore.kt`, `MainActivity.kt` |
| **S9p** | Add the settings picker and the transfer whitelist entry. | lifecycle | `settings/SettingsPanel.kt`, `settings/SettingsTransfer.kt` |
| **S9q** | Add the `column` and `grid` app layouts (`AppRow` axis), then the `rail` and `wall` packs. Add docs, the final performance report and the closeout. | examples | `home/AppRow.kt`, `home/NavGroups.kt`, `assets/themes/rail/*`, `assets/themes/wall/*`, `CHANGELOG.md` |

### 8.1 `rebuildHome()`

```kotlin
internal data class Pending(val ref: HomeRef?, val seq: Int)

internal fun MainActivity.rebuildHome(ref: HomeRef? = null) {
    if (!ready || recreating || isFinishing || isDestroyed) return
    if (settingsScrim.visibility == View.VISIBLE || allApps.visibility == View.VISIBLE ||
        !hasWindowFocus()) {
        pendingRebuild = Pending(ref, ++rebuildSeq); return   // latest wins, none lost
    }
    val target = ref ?: focusRef(currentFocus)
    val appX = layout.appScroll?.scrollX ?: 0
    val cardX = layout.watchScroll?.scrollX ?: 0
    look = lookOf(activeTheme, wantDark(), glassLook())   // one assignment
    applyLookToViews()                          // colours, type, radii, padding
    baked.evictAll()
    homeApps.rebuildAll(); homeCards.redraw(); homeTop.applyTopBar(); isl.style()
    applyGlass(); fitInk(); showWeather()
    homeFallback(homeViewFor(target), homeApps, homeCards, homeTop)?.requestFocus()
    layout.appScroll?.scrollTo(appX, 0)
    layout.watchScroll?.scrollTo(cardX, 0)
    pendingHomeRebuild = null
}
```

`rebuildHome` must not: register or unregister receivers, run the pref migrations at `MainActivity.kt:273-293`, call `loadWallpaper()` or recreate the video surface, or reopen the settings panel. Those stay in `onCreate` and are covered by the Direct Boot `recreate()`.

**Deferral never loses a request.** The request is `Pending(ref, seq)`, not a bare nullable reference, because `ref = null` is a legal request ("keep the current item") and a nullable field cannot tell it from "no request".

- `pendingRebuild` is cleared only when `pendingRebuild.seq` still equals the `seq` captured at the start of the drain. A request raised during a drain therefore survives.
- Drain points: `closeLauncherSettings()`, `closeAllApps()`, the back handler, `onResume()` once the scrim is gone, `onWindowFocusChanged(true)`, and the end of `onCreate` when `ready` is true.
- A drain calls `rebuildHome(pending.ref)`. If the overlay is still open it re-defers with a new `seq`, so the request survives again.
- Coalescing is intended: the rebuild is state-based, not event-based, so the latest request is the correct one. A request is lost only if the Activity dies, and then the state it would render is rebuilt on the next start.

### 8.2 Batches

One batch = one PR = one build = one approval. A step stays its own commit, so the S9a–S9q trace survives in `git log` even when four steps share a PR.

| Batch | Steps (one commit each) | Findings | Est. code | Deciding gate |
|---|---|---|---|---|
| **B1** | S9a | C2 | 1.5 KB | Gate 6, gate 8, the `R.id` grep |
| **B2** | S9b, S9c, S9d | N8, N1, N2 | 1.2 KB | `NavOrderTest`, golden focus trace, smoke 5 |
| **B3** | S9e, S9f | L1, U1 | 1.0 KB | `LookTest`, the U1 grep |
| **B4** | S9g, S9h | R1, R2 | 0.9 KB | `BakedKeyTest`, PSS after 10 flips |
| **B5** | S9i, S9j | C5, C6 | 0.6 KB | Gate 7 bounds, Settings shots |
| **B6** | S9k, S9l | N4, N6 | 1.0 KB | Focus and scroll restore, gate 14 |
| **B7** | S9m | schema | 1.5 KB | Parse and fuzz tests, gate 10 |
| **B8** | S9n | layout engine | 1.5 KB | Gate 8 `classic` hashes |
| **B9** | S9o, S9p | lifecycle | 1.0 KB | Gate 10 fallback, gate 13 recovery |
| **B10** | S9q | examples | 1.5 KB | Gate 9 D-pad reach, asset count |

Rules:

- The 2 KB limit applies to the batch, not to the step. If CI shows a batch above 2 KB, split it at a commit boundary before review. No step exceeds 2 KB on its own.
- S9a is alone because it touches the most files and sets the baseline for every later screenshot.
- B8 is alone because it is the only step that changes the view tree.
- A later batch may start before an earlier one merges only when it touches no shared file. B7 does not depend on B1–B6 at the source level, so it can run in parallel with B3–B6 if the reviewer allows it.
- Ten approval cycles replace seventeen. Code growth stays bounded at 12 KB by section 12.

## 9. Findings map

| Finding | Severity | Step | Verification |
|---|---|---|---|
| C2 fixed XML, 12 clock reads | P0 | S9a reads; S9n deletes the fixed tree | `grep -R "R.id.\(clock\|date\|weather\|featured\)" app/src/main/java` = 0 after S9a; screenshot hash after S9n |
| C5 rows placed from each other | P1 | S9i | `uiautomator` bounds equal to baseline for 6 show/drop states |
| C6 fixed spotlight areas | P1 | S9j | Settings screenshots per section, pixel-identical |
| L1 no single look source | P0 | S9e | `LookTest`; six screenshot hashes |
| U1 helpers only on `MainActivity` | P1 | S9f | `grep -cE "fun (label|fittingLabel|secondary|panelShadow|pill)\(" app/src/main/java/dev/plume/MainActivity.kt` = 0; compile |
| N1 fixed navigation order | P0 | S9c | `NavOrderTest`; golden focus trace |
| N2 key hooks name fixed views | P1 | S9d | Smoke 5: source pill and channel paging |
| N4 return key has no row | P1 | S9k | Open from tile and from card; Home twice |
| N6 `recreate()` loses focus | P1 | S9l | Theme and dark switch keep focus and scroll x |
| N8 cards stand-in card | P1 | S9b | `RowPlacementTest`; bounds; smoke 5 |
| R1 unbounded baked cache, sheen key | P1 | S9g | `BakedKeyTest`; PSS after 10 flips |
| R2 rebuild checks glass only | P1 | S9h | Theme switch recolours with the same glass style |

N3 and N5 are resolved by S8 (audit section 13). C7 (Cue pill anchor) closes in S9a, when `CueView` receives its anchor from `HomeLayout`; it has no separate row because the audit marks it optional. The dock placement that `cue` needs arrives in S9n, so S9n re-checks C7.

## 10. Acceptance criteria and verification gates

Each PR:

1. `./gradlew testDebugUnitTest` passes. The count only grows.
2. `./gradlew lintDebug` has 0 errors.
3. `sh tools/pr-rules.sh <base>` passes. No new library and no new permission.
4. `./gradlew assembleRelease` builds. Report three numbers against `main`: code growth (`classes*.dex` total), asset growth (`assets/themes/**` plus new `res` files), and the total APK delta. Code: ≤ 2 KB per batch, ≤ 12 KB cumulative against S0. Assets: ≤ 32 KB total (section 12). The total APK delta is reported, never gated, because it is the sum of the two.
5. The default Home passes the golden focus trace (`tools/focus-trace.sh`).
6. Six masked Home shots (light and dark × glass Off/Frosted/Clear) pass `tools/theme-shots.sh`: the two-frame stability check holds and every region hash equals the baseline, unless the step changes a visible value by design. Method: section 5.12.

Geometry steps (S9b, S9i):

7. `uiautomator dump` bounds for `appScroll`, `watchTitle` and `watchScroll` equal the baseline, ±0 px, for 6 states (`row_show` × `row_drop`). This gate applies to S9b and S9i, where those ids still exist. S9n uses the six screenshot hashes instead.

Theme steps (S9m–S9q):

8. `classic` built from JSON matches the S9a baseline hashes (S9n–S9q).
9. `rail` and `wall` render; every declared component is reachable with the D-pad at least once; no focus target is lost.
10. **Fallback and security:** an invalid pack (bad colour, missing key, `..` path, 65 KB file, depth 9, duplicate component, `cue` in a column) is rejected with a message, and `classic` still renders. Twenty fuzz documents, seeded from the three packs with one mutation each, must not crash.
11. **Backward compatibility:** restore a `version: 1` settings backup; `row_size`, `names`, `row_show`, `order`, `row_hidden` still apply, and `theme_pack` survives the round trip.
12. Ten `classic → rail → wall → classic` switches: no stale art or colour, no leak. PSS ≤ +2 MB after the last switch, with the baked cache evicted first, so the bound covers the engine and one `Look`, not tile bitmaps.

Recovery and rollback gates (B6, B9, B10):

13. **Recovery without a top bar:** a pack with no `topBar` renders. Settings opens from `KEYCODE_SETTINGS` and from a long press of `KEYCODE_MENU` in that pack. "Reset to Classic" restores the default Home, and the stored value changes only then.
14. **Rollback:** with an injected throw at the build stage, at the commit stage and at the restore stage, the previous Home stays on screen each time, focus and both scroll offsets return, the row objects still answer keys, `theme_pack` is unchanged, and the next start renders the previous pack.

Performance gate: use the S8 pass limits, measured the same way.

| Metric | Method | Pass |
|---|---|---|
| App-row jank | `dumpsys gfxinfo`, as in S8 | median ≤ 1.19 % |
| TOTAL PSS | fresh start, 3 runs | ≤ 51,229 KB |
| Warm start | `am start -W`, 5 runs | median ≤ 145 ms |
| Theme switch | `adb logcat -d -s plume-theme`, one line per stage | parse ≤ 10 ms, build ≤ 30 ms, swap ≤ 120 ms |

The switch timing uses `SystemClock.uptimeMillis` around each stage and one `Log.i("plume-theme", …)`. This works on the release-signed build and needs no benchmark library.

## 11. Risks and limitations

| Risk | Impact | Mitigation |
|---|---|---|
| `rebuildHome()` misses an `onCreate` side effect | A stale screen after a switch | Section 8.1 lists what it must not do; convert one site first (S9l); TV test every site |
| The default theme drifts by 1 px or 1 alpha digit | Visible regression | Six screenshot hashes at every step; `classic` values copied from XML and the companion constants |
| Code growth | The engine needs more than the 1,936 B that remained | Accepted: 12 KB cumulative (section 12). The 2 KB per-PR limit keeps each step small. |
| A theme with no usable component | A broken Home | Validator requires at least one of `clock`, `topBar`, `apps`, `cards`; build check needs one focusable |
| `org.json` depth or a huge file | `StackOverflowError` or a slow parse | Depth ≤ 8, file ≤ 64 KB, checked before the walk |
| Two rows in one theme | State and focus keys collide | Validator rejects duplicates. Level 1 supports 0/1. |
| User preference conflict | A row setting does not apply in a new pack | `options` is explicit; the picker lists them |
| Switch while an overlay is open | Focus behind the overlay | `rebuildHome` defers to overlay close (section 8.1) |

Known limitations:

- Level 1 cannot place overlays (All apps, settings) or the screensaver.
- Level 1 cannot change the set of top-bar icons.
- A theme cannot be imported until S11.
- The row classes still take `MainActivity` (audit C8).
- `cards` supports only a horizontal row.

## 12. Decision: APK budget (accepted)

The refactor plan allowed +6 KB in total against S0. S6 used +2,532 B and S8 +1,508 B. 1,936 B remained (section 3 explains the 24 B difference between the two reports).

The engine estimate is +3,500 to +5,500 B of release-APK growth, plus about 6 KB of packed theme JSON for three packs. That exceeded the remaining budget.

Considered:

1. **Raise the total to 12 KB for S9.** Recommended and accepted.
2. Cut the engine to `classic` only. Saves about 2 KB. Fails the objective "substantially different layouts". Rejected.
3. Drop the in-place rebuild (S9l). Saves about 600 B. Keeps N6 open and loses focus on every switch. Rejected.

**Decision, 2026-12-11, accepted:**

- The cumulative code growth budget rises from 6 KB to **12 KB** against S0, measured on the release APK as S6 and S8 measured it.
- The **2 KB per-PR** growth limit stays. One PR carries one batch (section 8.2), so the limit applies to a batch.
- The theme asset budget stays separate at **32 KB**.
- Every PR reports **three numbers**: code growth, asset growth and the total APK delta. Code and assets are gated apart.
- All three layouts ship: `classic`, `rail`, `wall`.
- The memory, startup and rendering gates do not change. No relaxation.

This decision applies to S9 only. It changes no earlier gate on `main`.

S9a–S9l are estimated at about 1 KB of release-APK growth. The 12 KB ceiling covers S9m–S9q.

## 13. Review

First independent review: **reject**, 18 must-fix items, 9 non-blocking corrections. Reviewer: DeepSeek, read-only, against `c1b803fa`. Sol and Luna were not used.

Revision 2 applied M1–M10 and M12–M18. M11 was checked and refuted with evidence: the pre-unlock path already sets a plain black `View` and returns (`MainActivity.kt:256-259`), so deleting the XML Home tree at S9n cannot leave a blank pre-unlock screen.

Second review, same reviewer, revision 2: **reject**. It found 10 open items:

| Item | Fix in revision 3 |
|---|---|
| M7 open: gate 4 compared a per-PR delta to a cumulative total | Gate 4 now separates the 2 KB per-PR limit, the cumulative limit and the 32 KB asset limit |
| M9 open: 2 MB cache plus 0.5 MB idle exceeded the +2 MB PSS gate | Cache is 1 MB; the PSS gate measures after eviction |
| M16 open: S9o and S9q were too large | S9o/S9p/S9q split by concern |
| Field set had no `children`, so every container was "empty" | `children` added, 1–16 nodes |
| `space` duplicated `padding` and could name a scalar | `space` removed; packs use `padding` arrays |
| `pref:` rule said "option" while packs write `pref:row_size` | Rule now names the preference key and the matching option |
| `rail` broke the field set and put a 388 dp top bar in a 300 dp rail | `weight` allowed in `sidebar`; `gravity` values completed; top bar moved to the main column |
| `show` had no default, so a pack without it was invalid | Default `always` |
| `row_drop` had no option, so `classic` was not today's Home | `rowDrop` option added; `classic` lists it |
| `lookOf(dark, glass)` dropped the pack's type and radii; the nine `glass` values never reached `Look` | `lookOf(theme, dark, glass)`; the `glass` block resolves into `GlassLook` |

Also fixed: gate 7 now names the steps where the ids exist, the U1 gate names the identifiers, `pendingHomeRebuild` has a drain point, the "S9a–S9l fit" claim is now an estimate, and the 24 B difference is stated as a measurement difference.

Third review, same reviewer, revision 3: **reject**, 14 defects. Nine of the ten revision-3 fixes held. The four that changed design, and their fixes:

| Defect | Fix in revision 4 |
|---|---|
| `styles.glass` was one block, but Frosted and Clear carry different numbers (`ui/Glass.kt:136-137`), so Clear would draw with Frosted numbers and gate 6 could not match | Two blocks, `glass.frosted` and `glass.clear`, with today's numbers |
| `GlassLook` (`ui/Glass.kt:179`) has no tint, edge, shade, radius, lens, grain, dim or scrim, so the numbers never entered `Look` and R2's `equals` could not see them | `GlassSpec` added in S9h. `GlassStyle` becomes two constant specs |
| The 1,936 B residue is release-APK size, but gate 4 applied the 12 KB limit to DEX | All growth numbers are release-APK bytes, as S6 and S8 measured them |
| `clock_style=serif` maps to `R.font.clock_serif`, which §5.3 deferred, yet `classic` listed the option | Faces are the three the code resolves: `light`, `bold`, `serif`. A pack cannot ship a font file |

Also fixed: the stale `space` paragraph in §7.1, the "decision required" row in §11, the status line, missing field defaults, the padding order (`top, start, bottom, end`), gate 7's header, gate 8's scope, the §5.8 reference to S9p, the options table now says what each option changes, and C7's credit.

Fourth review, cheaper model, revision 4: **reject with two failed items and four contradictions**. All six were small:

| Defect | Fix in revision 5 |
|---|---|
| Gate 4 asked for "classes or DEX bytes" as the second number, but §12 asks for the cumulative release-APK delta | Gate 4 reports the per-PR delta and the cumulative delta, both release-APK bytes |
| The status line still said "third revision" while §13 described a fourth pass | Status line says revision 5 and four rounds |
| §5.3 said `GlassStyle` is removed; §13 said it becomes two constant specs | §5.3 says the enum is removed and its two entries become the `FROSTED` and `CLEAR` `GlassSpec` constants |
| §5.3 said "two title faces" and then listed three | "three title faces" |
| §12 gave 1,936 B without the section 3 reconciliation | §12 points to section 3 |
| No further item | — |

The same pass confirmed all three packs parse, obey the field set, whitelist, duplicate rule and cue-in-dock rule, and that the glass numbers equal `ui/Glass.kt:136-137`.

Fifth review, same cheaper model, revision 5: **approve**. All six revision-5 items passed. The pass also confirmed, with `json.loads`, that the three packs parse, carry all seven top-level keys, have `glass.frosted` and `glass.clear` with nine keys each, and use no layout key outside the closed field set. It found no remaining contradiction.

Review status: **approved** on revision 5. No item from any round is open.

## Architecture review

Direction approved. Six findings were applied as targeted corrections. No new audit and no new review round were run.

| Finding | Correction |
|---|---|
| Access to Settings and Classic recovery must not depend on the top bar | Section 5.10: key path outside the tree, `topBar` optional, "Reset to Classic", three recovery layers. Gate 13 |
| Directional navigation across nested containers, grids and sidebars was undefined | Section 5.4: geometry-sorted `NavMap`, gap-and-overlap rule for Up/Down, group-edge crossing for Left/Right, grid column memory, pure `navTarget` |
| A failed switch needs complete rollback of views, state, listeners and focus | Section 5.7: snapshot, detached build, single commit call, rollback to the old root, isolation rule, persist after commit. Gate 14 |
| Vertical and grid app scrolling, editing, labels and focus were unspecified | Section 5.11: mode table, label band, scroll-on-focus, editing on for `row` and `grid`, off for `column` |
| A nullable `pendingHomeRebuild` can drop a request | Section 8.1: `Pending(ref, seq)`, drain points, clear only when `seq` matches |
| Visual regression must be deterministic, and code growth must be separated from asset growth | Sections 5.12 and 10: masked regions, two-frame stability check, region hashes, three reported numbers, code and assets gated apart |

Steps now group into ten batches (section 8.2), each a single PR with one commit per step.

## 14. References

- `design/architecture-audit.md` sections 3, 5, 6, 8, 10, 13.
- `design/refactor-plan.md` global constraints and architecture rules.
- `design/component-independence-plan.md` design rules and results.
- Prior art checked: AOSP Launcher3 workspace XML, Kodi skin XML and `addon.xml`, Home Assistant dashboard view types, Grafana `schemaVersion` migrator, JSON Schema 2020-12 unknown-keyword rule, AOSP `FocusFinder`, Android TV navigation guidance.

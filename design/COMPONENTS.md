# Plume Component Catalogue

Status: reflects `main` after the Rail Playbill PR, 2026-12-16.
Companion documents: [DESIGN-SYSTEM.md](DESIGN-SYSTEM.md) and
[theme-format.md](theme-format.md).

This is the source of truth for what Plume can build today. Where this file and
the code disagree, the code wins. Update this file when a component capability
changes. Kotlin source paths omit `app/src/main/java/dev/plume/`; `res/` means
`app/src/main/res/`.

**Labels:** **Existing** = implemented and theme-placeable now; **Limited** =
implemented with a known constraint; **Proposal (not built)** = a direction,
not a parser key and not usable in themes yet.

## 1. Theme model

| Item | Existing capability | Key limits / source |
|---|---|---|
| Components | `clock`, `topBar`, `apps`, `cards`, `cue`; at most one of each | `ThemeFile.kt:58,207` |
| Required | At least one thing that takes focus: `apps`, `cards`, `topBar`, an `action` or a `list` | `ThemeFile.kt` |
| Layout primitives | `row`, `column`, `stack`, `spacer`; parts `text`, `image`, `shape`, `progress`, `list` (§7.1) | `HomeBuilder.kt:77-145`, `home/Parts.kt` |
| `show:"down"` | At most one component per theme | `ThemeFile.kt:120-122` |
| Theme file | UTF-8 JSON object ≤64 KB; depth ≤24; ≤200 nodes outside items after components are expanded, ≤12 in one item, ≤16 nested Views; 1–16 children | `ThemeFile.kt:40-49,61-125,367-377` |
| Node sizing | `wrap`, `fill`, 0–960 dp; `weight` 1–100; `gap` 0–64 dp on row/column | `ThemeFile.kt:48,216-244,411-429` |
| Unknown keys / duplicates | Refused with JSON path; duplicate keys refused in tests | `ThemeFile.kt:30-37,397-401` |
| Colours/glass/fonts | Code/user settings (`lookOf`), not theme keys; a part's own `color` and `fill` are theme keys (§7.1); `style.font` can name `.ttf` files for text faces | `Look.kt:24-31,74-104`, `Appearance.kt:64-82`, `ThemeFile.kt` |

Live style tokens (all optional; out-of-range numbers clamp):

| Group | Keys | Range | Defaults |
|---|---|---|---|
| `type` | `dateSize`, `weatherSize`, `featuredSize`, `appsTitleSize`, `rowTitleSize`, `tileLabelSize` (sp) | 8–48 | 15, 15, 15, 15, 14, 13 |
| `space` | `gridGap` (tile/card gap), `titleGap` (row title→cards) (dp) | 0–32, 8–32 | 16, 16 |
| `shape` | `tileRadius`, `cardRadius` (dp) | 0–32 | 8, 8 |
| `focus` | `lift` (scale), `rise` (dp), `duration` (ms) | 1.0–1.25, 0–16, 0–500 | 1.08, 4, 160 |

`space`, `shape` and `focus` groups take a setting `when` like a node (`theme-format.md` §6).

Bundled pack reference geometry at 960×540 dp:

| Pack | Layout | Geometry |
|---|---|---|
| **Classic** | Stack: column `[27,48,32,48]` (header stack; body layout branch), four panels (`control`, `music`, `timer`, `inputs`; 228 high, `y` -32, radius 32), then Cue stack last (`margin [27,48,0,48]`, height 78, Cue at top centre; moved to the music bar while `cue.state` is `alert`) | 864 dp content; 8 × 94 × 76 dp tiles; 4 × 204 dp cards. Header row: clock (weight 1) and a top cluster (top bar + 36 dp control centre button). Theme settings: Home layout, App rows, Tile shape, Tile spacing, Focus, Clock look, Clock position, Control centre tiles |
| **Rail** | Row `[28,36,28,36]`, gap 16; fixed 212 dp left column, gap 8 (clock 324 × 90 dp; apps column `iconSize: 64`, names always); right column (header row: Cue in its own weight-1 stack at top-end, then top bar; spacer; cards `rows: title`) | 960 dp: five 212 × 72 dp app lines from y 126 dp (64 dp tiles, 17 sp names); banners follow Size: Standard 94 × 53 dp, Large 130 × 73 dp, Largest 204 × 115 dp; right box 660 dp; 3 cards 210/209/209 dp (4 at 1280). Sidebar width derives from content, clearance, and available space ([DESIGN-SYSTEM.md](DESIGN-SYSTEM.md) §9) |
| **Reel** | Rail's layout; cards `view:"carousel"`, `title:false`, weight 1 under the top bar; `gridGap` 8 | 960 dp: right box about 660 dp; panels 77 dp narrow, 318 dp wide, 227 dp tall |
| **Wall** | Stack; full column `[24,40,24,40]` (clock + top bar, Cue, 6-col grid); cards `show:"down"` bottom overlay | 880 dp box; 6 × 135 × 76 dp tiles (gap 14); 4 cards 210/209 dp |

## 2. `clock`

- **Purpose:** shows time, date, weather, and an optional featured line. Not
  focusable.
- **Supported presentations (existing):** time `38|48|60` sp; faces `light`,
  `bold`, `serif` (digits only; date stays system sans); date + weather on one
  line; optional featured line; weather/featured are `GONE` without data.
- **Implementation and source:** `home/HomeBuilder.kt:200-242`,
  `home/Clock.kt:12-31`, `home/Appearance.kt:43-82`. Vertical `LinearLayout`:
  time → date row → featured line; no background, click, or focus.
- **Preferred/supported dimensions:**

| Part | Supported / preferred |
|---|---|
| Time | 38, 48, or 60 sp (default 48; Classic and Rail 48; Wall 38); `tnum`, no font padding. Rail gives the clock a fixed 324 × 90 dp slot that overhangs its 212 dp column |
| Date / weather | `style.type.dateSize` / `weatherSize` default 15 sp; weather 16 dp start margin, 6 dp compound gap |
| Featured | `style.type.featuredSize` default 15 sp; alpha 0.7; max width 560 dp |
| Gaps / block | 2 dp time→date; 4 dp date→featured; wrap-content by default, or weighted in header row |

- **Placement and alignment:** any container; commonly left of top bar (row) or
  top of a sidebar column. Theme can omit it.
- **Resize and overflow:** single-line; date takes remaining row width
  (`weight:1`); weather wrap; featured ellipsizes and is capped at 560 dp or
  parent width. No scroll.
- **Focus and navigation:** none; not a stop and never traps focus.
- **Theme configuration:** `clock.size` (38/48/60, pref `clock_size`, lockable);
  `clock.face` (`light`/`bold`/`serif`, pref `clock_style`, lockable); `style.type`
  date/weather/featured sizes; layout node props. Precedence is
  `lock > user > theme > Classic`.
- **Dependencies and limitations:** **Limited** — time formats are user prefs;
  internal gaps and 560 dp featured width are constants; no per-component
  colour; fixed-height/one-line layout has no large-font-scale reflow.
- **Proposals (not built):** theme keys for clock gaps/featured width; measured
  truncation checks for long localized strings.

## 3. `topBar`

- **Purpose:** focusable utility icons: wifi, sources, apps, system settings,
  Plume settings, timer, power, recents, screensaver.
- **Supported presentations (existing):** horizontal row inflated from
  `res/layout/home_top_icons.xml`; 36×36 dp icon cells, 8 dp inner padding
  (apps uses 9 dp), 8 dp gaps, first shown icon margin 0; hold OK enters
  in-place edit mode with a tray panel; icons have localized
  `contentDescription`.
- **VPN status (existing):** a small non-focusable `ic_vpn` indicator
  (`vpnIndicator`, 16×36 dp view, 12 dp glyph, 2 dp side padding) sits
  immediately after the Wi-Fi/Ethernet icon when the default network reports
  `TRANSPORT_VPN`; it is `GONE` otherwise and when the network icon is not on
  the bar. It follows the bar's adaptive ink and wallpaper shadow
  (no shadow with `topBar.focus: "solid"`), is not a
  top-bar key, and is not focusable or editable.
- **Implementation and source:** `HomeBuilder.kt:170-176`,
  `home/TopRow.kt:39-561`, `home/TopBar.kt:7-44`,
  `res/layout/home_top_icons.xml`, `res/drawable/ic_vpn.xml`.
- **Preferred/supported dimensions:**

| Part | Value |
|---|---|
| Icon cell | 36 × 36 dp; ≈20 dp glyph; 8 dp gap |
| VPN indicator | 16 × 36 dp beside the network icon; 12 dp glyph; shown only with active VPN |
| Shown count | Max 5; first five kept; `plume` forced into last slot if displaced |
| Focus | Hardcoded 1.15× (`focus: "solid"`: 1.22×), 160 ms decelerate |
| Edit tray | Min width 360 dp; padding 20/14 dp; 40 × 40 dp tray icons with 8 dp gaps; top at icon bottom + 8 dp, end-aligned |

- **Placement and alignment:** usually in a header row with clock, or end-aligned
  above a column; wraps content horizontally; node gravity controls placement.
  Edit tray is added to the root, not theme tree.
- **Resize and overflow:** order filters unknown/repeated keys, appends `plume`;
  hides `sources` when no TV sources exist; caps at 5 shown; bar does not scroll.
- **Focus and navigation:** entry = last focused icon while attached, else Plume
  settings/plume, else first shown. Left/Right steps shown icons; at either end the
  visible Cue takes the key when it lies that way, before any box search; otherwise focus stays. Up/Down rely on
  geometry. Hold OK edits: Left/Right moves lifted icon (6 dp up, `GRAB_RISE`, animated), OK places, Down removes
  (not Plume), tray OK adds/swaps, Back undoes/ends. Locked `order` refuses edit.
- **Theme configuration:**

| Property | Values | Default | Pref | Lockable |
|---|---|---|---|---|
| `topBar.order` | Array of `wifi`, `sources`, `apps`, `system`, `plume`, `timer`, `power`, `recents`, `screensaver`; must include `plume`; no repeats | `wifi,sources,apps,system,plume,timer` (power/recents/screensaver opt-in) | `top_bar` | Yes |
| `topBar.focus` | `glass`, `solid`: a plain disc in the bar's ink, 1.22×, the icon in the opposite colour; icons at rest have no shadow, so the theme must put a shape behind the bar | `glass` | — | — |

- **Dependencies and limitations:** **Limited** — 36 dp cells are below the
  48 dp new-component target; focus scale/duration hardcoded; max 5 icons; no
  vertical/text bar; icons are bundled drawables; edit tray fixed code; state is
  brightness/scale, not shape.
- **Proposals (not built):** 48 dp hit cells with unchanged glyph size; route
  focus through `style.focus`; theme keys for icon size/spacing.

## 4. `apps`

- **Purpose:** app and input tiles; primary Home focus surface.
- **Supported presentations (existing):**

| `items` | Layout | Across | Height | Label modes |
|---|---|---|---:|---|
| `row` (default) | Horizontal `SnapScrollView` | 8 / 6 / 4 for standard / large / largest | `76 dp × rowScale`; banner 16:9 | `focus` (shared label), `always`, `never` |
| `column` | Vertical `ScrollView` + 1-col `GridLayout` | 1 | 76 dp; with `iconSize`, `iconSize + 8` dp per line | Per-tile when `names != never`; with `iconSize`, see below |
| `grid` | Vertical `ScrollView` + `GridLayout` | fixed 1–10 or `"auto"` (at most 8) | 76 dp | Per-tile when `names != never` |

`apps` also takes `item` (§7.1): the author's look of one app. Without it nothing changes; with it the tile is the
theme's own tree, one control, and OK opens the app. `item` is refused with `iconSize`.

Icon styles are user settings: `mono`, `colour`, `banner`, `bannermono`
(`Tiles.kt:41-49,96-197`). Banner styles use 16:9 app/uploaded/icon-pack art,
center-cropped; missing/too-small system banners fall back to the normal tile.

**App groups (`apps.groups`).** A row of 2–6 named groups (`{id,title}`) shows apps in the theme's order, then apps
without a group. Hold OK on a Home app and select **Group** to pick a group or **No group**; the choice is saved by id
in `app_groups` (`package=id,package=id`). An unknown id counts as no group and stays saved; inputs get no menu entry.
Each later non-empty group starts with a 44 dp margin in place of `gridGap`; names above the tiles use
`tileLabelSize`, `appsInk`, align with the group, ellipsize to it, clear a lifted tile by the 24 dp bleed, and scroll
with the row. No grouped app on Home leaves the row unchanged. A held app moves only inside its own group. Backup
saves, checks and restores `app_groups`.

**Home membership.** An app is on Home unless it was removed with **Choose apps**
(`row_hidden`); extra apps start out of the row. **Add new apps to Home**
(`auto_add_apps`, default on) applies only to newly discovered packages: when
off, newly installed non-extra apps are added to `row_hidden` and appear only in
All apps. Existing apps keep their shown/hidden state, including apps that are
temporarily missing from the launcher list.

**Icon column (`items: "column"` with `iconSize`).** Each app is one full-width
line: an `iconSize` dp square tile, 8 dp start inset, 4 dp above and below (line
height `iconSize + 8`), and the name 16 dp after the tile, ellipsized, marquee
while focused, at `style.type.tileLabelSize`. `names: "always"` and `"focus"` keep
the name beside the tile (`focus` shows only the focused line's name, space kept);
`names: "never"` hides the name and keeps the tile at the same 8 dp start inset, so
icons stay aligned with labelled lines. Lines (and banners) are 6 dp apart, and the
scroller has no top/bottom focus bleed: lines start at the box's top, and the clip
reaches only the block's own room above it.
Focus uses the theme's lift and rise and brightens the tile to the lit card/glass
fill (no row plate, shadow, outline or glow); the name and mono mark stay in the
adaptive ink. In `banner` and `bannermono` styles the names are ignored and each
line uses the existing Size setting (Standard/Large/Largest) for its 16:9 banner
width, capped to the column, and rasterizes at that size with the usual banner
scale (no upward rise in the icon column, so a focused banner clears the gap).
Artwork precedence and fallbacks are unchanged, and edit, scroll and navigation are
the existing column behaviour.
- **Implementation and source:** `HomeBuilder.kt:268-354`,
  `home/AppRow.kt:53-595`, `home/Tiles.kt:52-359`,
  `ui/SnapScrollView.kt:20-83`.
- **Preferred/supported dimensions:**
  - Row width: `shareWidth(box, across, gridGap, index)`; leftover px spread so
    a run fills the box exactly and widths differ by ≤1 px.
  - Classic 864 dp / gap 16: Standard 8 × 94 × 76 dp; Large 6 × ≈131 dp; Largest
    4 × 204 dp. Large/Largest height scales from Standard width.
    Icon cards give up height, never width, where the clock block above leaves
    too little room for the card, its lift while moved and 8 dp
    (`AppRow.fitCards`, at least 76 dp). The mark scales with the card. With
    Continue Watching below, a Largest card is 141 dp high instead of 164 dp
    (128 dp with the Large clock). Banners keep 16:9 and are not fitted.
  - Column/grid tile cap: `(864 − 3 × gridGap) / 4` dp (204 dp at gap 16, 207 dp
    at gap 12); capped tiles start at box start and leave spare width after.
  - `columns:"auto"`: `fitAcross(box, refTile(currentRowSize), gridGap, 8)`.
  - Banner height: `width × 9 / 16`.
  - Scroller padding/bleed: 16 dp sides (row uses `min(16, gridGap)`), 24 dp
    top/bottom; row focus label 200 × 20 dp, 4 dp top margin; label text
    `tileLabelSize` (default 13 sp; Rail/Wall 12 sp).
  - Tile glyph padding: unlabeled 20 dp vertical / 16 dp horizontal × row scale
    (banner fallback 8 dp vertical); labeled tile image height 26 dp.
- **Placement and alignment:** row needs width `fill`/dp/weight in a row (wrap
  refused); column/grid need bounded height (dp, weight in column, fill in row,
  or stack parent). Row `align` (`left`/`centre`/`right`) applies only when tile
  count ≤ row size; longer rows force left. Column/grid always start at box
  start. `gravity` positions the block, not tile order.
- **Resize and overflow:** on width change, row rebuilds if base tile width
  changes (row scale baked), else resizes in place; auto grid rebuilds only if
  column count changes; fixed column/grid resizes in place. Horizontal rows
  snap-scroll by whole items. Vertical lists scroll and clip to block room:
  reaches screen edge at root padding, stops at gaps. Labels
  ellipsize; focused long labels marquee/fit. Fixed columns can shrink to 1 px
  when the box is too narrow.
- **Focus and navigation:** entry = last focused tile while attached, else
  first. Row: Left/Right steps, stops at both ends;
  Up/Down leave via geometry. Column: Up/Down steps, stops at ends; Left/Right
  leave. Grid: Left/Right in row, Up/Down same column, clamps at edges then
  geometry; Right on the last tile leaves from the grid's right edge, however
  short its row, and stays when nothing is there. Editing traps focus in the group, swaps grabbed tile with its
  LayoutParams, OK places/grabs, Back ends/saves order. With `groups`, a held app moves only inside its own
  group and stops at the group edge. The grabbed tile stays
  opaque and rises 6 dp more than a focused one (`GRAB_RISE`), less where the
  room above it ends (a Rail banner rises about 3 dp). Its name below the row
  hides while it moves. The hint lies over Home, outside the theme tree, so no
  part of Home moves for it. It sits above the apps where it fits, else under the
  top bar at the bar's end, 10 dp (`HINT_GAP`) from everything, with or without
  Cue. Its arrows are the keys that move an app in this layout (`moveArrows`):
  ◀ ▶ in a row, ▲ ▼ in a column, both in a grid of more than one line. Focus uses theme
  `lift`/`rise`/`duration`, 14 dp translationZ; early focus lift applies after
  first layout.
- **Theme configuration:**

| Property / token | Values | Default | Pref | Lockable |
|---|---|---|---|---|
| `apps.items` | `row`, `column`, `grid` | `row` | — | — |
| `apps.columns` | 1–10 or `"auto"` (at most 8); required with `grid`, refused otherwise | — | — | — |
| `apps.all` | `true`, `false`: also the apps not kept on Home, by name, after those that are; they cannot be moved or taken out | `false` | — | — |
| `apps.iconSize` | Whole number 32–128 dp; `column` only, refused otherwise | none (76 dp tiles) | — | No |
| `apps.rowSize` | `standard`, `large`, `largest`; row or icon-size column banners | `standard` | `row_size` | Yes |
| `apps.align` | `left`, `centre`, `right`; only row | `left` | `row_align` | Yes |
| `apps.names` | `focus`, `always`, `never` | `focus` | `names` | Yes |
| `apps.groups` | 2–6 `{id,title}`; `row` only, without `paged` or `all` | none | — | — |
| `style.*` for apps | `gridGap`, `tileRadius`, `tileLabelSize`, `appsTitleSize`, `focus.*` | See §1 | — | — |

- **Dependencies and limitations:** **Limited** — only gap/radius/label
  sizes/focus tokens are themeable; 8/6/4 row counts, 76 dp base height, 864 dp
  reference row, bleed/label box/glyph padding are constants; no min/max tile
  width keys; fixed columns can become very narrow; vertical label height is
  reserved even while hidden; empty row has no focusable view.
- **Proposals (not built):** theme keys for max/min tile width or bleed;
  per-theme icon style or label box; standard empty/loading state; screen-reader
  row/column position announcements.

## 5. `cards`

- **Purpose:** Continue Watching / Watch Next cards row with posters, progress,
  titles, metadata, and source switching.
- **Opening a card:** the link opens in the app that published the card when that app takes it. Any other link goes to
  the app Android picks. If nothing starts, the publisher's own home screen opens.
- **Supported presentations (existing):**

| Property | Values | Behaviour |
|---|---|---|
| `show` | `always`, `down`, `never` | `down` in a stack reveals on Down; otherwise rows slide/fade by focus |
| `rows` | `mixed`, `title`, `stack` | Mixed = one list; By title = focusable title chip cycles sources in place; Per channel = rows switch Up/Down |
| `drop` | `true`, `false` | Row/column parent only; hidden bottom row lets apps drop into its place |
| `title` | `true`, `false` | Hides heading, except when By title needs the switcher and the theme has no `showLists` list of its own |
| `view` | `row`, `carousel` | Row = cards below; Carousel = expanding panels (below) |
| `axis` | `horizontal`, `vertical` | Layers only; vertical steps Up/Down and leaves Left/Right to the boxes. Per-channel rows and Down reveal use the horizontal axis |

Card art: 2:1 centre-cropped poster; 3 dp progress bar (always built, invisible
when absent); 14 sp single-line title (marquee while focused); 12 sp metadata
(alpha 0.8, leading 12 dp source mark when available). Cards are built lazily:
first 4, then 8; more as focus reaches them.
Carousel (`view: "carousel"`): one wide panel (1.4 × height, the selection) and narrow panels (0.34 × height, dimmed
art, white source mark at the bottom), all one height, filling the box's width exactly. The space decides count and
size: the panels are as tall as the cards block's height allows while at least three fit across; a box that is wide
for its height takes more narrow panels instead of stretching any panel (give the cards a weight so the layout hands
them the space beside the apps and under the top bar). The shapes never change; the wide panel only absorbs rounding. Sizes
come from the block's laid-out width and height, never the screen. The wide panel shows the source logo top-start,
title (20 sp, marquee while focused), details (14 sp) and the progress bar over a subtle dark fade inside the art,
white text with shadow; the text stays hidden until a panel is half open, then fades in to full as it widens. Selection changes over 270 ms (`0.2,0,0,1`; 160 ms when a press lands mid-motion), one
interruptible animator, no layout while moving: the panels on the way are laid out wide once, then moved and
clipped; at rest each panel is laid out at the width it shows. The selection stays wide when focus leaves and is centred where the row allows.
Up to five dots below with a sliding indicator; none for one show. Posters use the same cache and loader, decoded
once at the wide panel's art width (RGB_565) and centre-cropped for both shapes.
- **Implementation and source:** `HomeBuilder.kt:356-379`,
  `home/WatchRow.kt:93-789`, `home/ShowRows.kt:7-75`, carousel `home/Carousel.kt`.
- **Preferred/supported dimensions:**
  - Across = `fitAcross(boxWidth, 180 dp, gridGap, 4)`, clamped 1–4; narrow boxes
    show fewer, larger cards.
  - Width = `shareWidth(boxWidth, across, gridGap, index)`, exact fill, ≤1 px
    spread; poster height = `baseCardWidth / 2` (2:1).
  - Classic: 4 × 204 dp (poster 102 dp); Rail: 3 × 210/209/209 dp at 960 dp (4 at 1280 dp); Wall: 4 × 210/209 dp.
  - Poster→progress 8 dp; progress 3 dp high, radius 2 dp; title top padding
    6 dp; meta top padding 2 dp; source mark 12 dp + 6 dp gap.
  - Title: 14 sp medium, alpha 0.7, top margin 10 dp; title→cards visible gap =
    `titleGap` (8–32 dp, default 16). By-title chip padding 12/4 dp; 16 dp
    chevrons with 4 dp gap; title text max 2/3 box width.
- **Placement and alignment:** width `fill`/dp/weight in row; overlay mode
  requires direct `stack` parent + `show:"down"` (Wall locks `show`); `drop`
  refused in stack. Gravity/margin position in stack. Title and first card align
  at start.
- **Resize and overflow:** on width change, cards resize in place (no rebuild;
  focus/scroll retained). Horizontal overflow scrolls by whole cards; Right at
  last stays. Narrow boxes reduce count to 1. Empty: with no shows, non-`always`
  + no drop holds height with invisible stand-in card; otherwise `GONE`.
  `show:"never"` is `INVISIBLE` (no drop) or `GONE` (drop). Stack overlay adds
  bottom padding to vertical apps equal to covered height and scrolls to end;
  restores on hide (horizontal apps not covered).
- **Focus and navigation:** (Carousel: the same rules; entry lands on the selected panel, and no scroll follows
  focus: the selection places the row.) Down from apps lands on focusable title else last
  card/first; Left or Right from apps, or entry from other rows, lands on last card/first. Title Down → first card; card Up →
  focusable title else geometry; Left/Right steps cards; Left at first falls to
  geometry/edge; Right at last stays; Down stays. With `axis: "vertical"`, Down steps to the next show
  (following `loop`), Up to the previous show, and Up on the first show leaves upward; Down on the last show
  without `loop` leaves downward. Left/Right leave to boxes that way; with no box there, focus stays.
  Per-channel rows (`rows: "stack"`) keep Up/Down for source switching and step cards horizontally.
  `axis: "vertical"` is refused with `show: "down"`; when Show row is On Down, cards keep the horizontal axis.
  Hold OK: hide from CW, open app, Plume settings (locked variant limits). In stack overlay, Down reveals;
  Up hides and returns to reveal origin. By-title title chip is focusable and
  cycles sources.
- **Theme configuration:**

| Property / token | Values | Default | Pref | Lockable |
|---|---|---|---|---|
| `cards.show` | `always`, `down`, `never` | `always` | `row_show` | Yes |
| `cards.rows` | `mixed`, `title`, `stack` | `mixed` | `cards_rows` | Yes |
| `cards.drop` | `true`, `false`; row/column only | `false` | `row_drop` | Yes |
| `cards.title` | `true`, `false` | `true` | — | — |
| `cards.view` | `row`, `carousel` | `row` | — | — |
| `cards.axis` | `horizontal`, `vertical`; layers only, refused with `show:"down"` | `horizontal` | — | — |
| `style.*` for cards | `gridGap`, `titleGap`, `cardRadius`, `rowTitleSize`, `focus.*` | See §1 | — | — |

- **Dependencies and limitations:** **Limited** — 2:1 ratio, 180 dp min, 4 max,
  progress/title/meta sizes are constants. Height is content-driven; cards in a
  stack can cover most of the screen (parser does not bound card height like
  apps). `show:"down"` reveal is implemented for stack overlay; row/column `down`
  relies on focus slide/fade. Lock `show` when layout depends on overlay.
  Per-channel mode relies on separate Home key handling; test it in every theme
  walkthrough. The vertical axis is only for layered cards and uses the
  conventional horizontal axis in per-channel mode or with Show row set to On
  Down. Data comes from TV listings/Watch Next/app channels. Text sits
  below art except progress.
- **Proposals (not built):** theme keys for aspect ratio/min width/card count;
  fixed-size loading placeholder.

## 6. `cue`

- **Purpose:** contextual now/alert tile for music, timers, alerts, live sports,
  weather, updates, network notices.
- **Supported presentations (existing):** one solid surface in dark and light,
  Home and over apps: cover colour for music, slate for alerts/weather/updates,
  game surface for scores, orange with a draining fill for timers. Rest pill
  36 dp high (radius 18 dp) with 15–17 sp text; open card when focused
  (300–420 dp wide, 144 high, radius 26 dp) with 20 sp title (40 sp scores, 28 sp under 396 dp,
  62 sp timer), 15 sp detail, marks, seek bar, action buttons; peek without
  focus for alerts; `GONE` when empty or disabled.
- **Implementation and source:** `HomeBuilder.kt:183-191`,
  `res/layout/cue_body.xml`, `cue/CueView.kt`, `cue/CueViews.kt`, `cue/Cue.kt`,
  `cue/CueSports.kt` (two-team score fields). Solid `GradientDrawable`,
  `ClipDrawable` timer fill and elevation shadow; ignores Glass, theme ink and
  focus lift/rise.
- **Preferred/supported dimensions:**

| Part | Value |
|---|---|
| Rest / open | Height 36 / 144 dp; cover 36 / min(144 dp, width − 214 dp) |
| Open width | Min 300 dp; measured fit up to 420 dp avoiding clock text and first top-bar icon; opens below bar if fit < 300 dp |
| Art | Music cover full height; note tile 28/72 dp; alert icon 28/64 dp; game logos 28/80 dp (56 dp under 396 dp, 52 dp without a simple score); timer icon 20 dp rest |
| Text | Rest 15–17 sp; open 20 sp title (40 sp scores, 28 sp under 396 dp, 62/50 sp timer), 15 sp detail; ellipsizes in one line |
| Buttons / marks | 40 dp high (timer 38), radius 20/19; icon buttons 48 wide (play/pause 64); white selected pill; marks 24 dp with white-alpha active disc; gap 8 dp |
| Progress / timer fill | White 4 dp bar (8 dp selected); timer fill `#ad5a00`/`#c46a00` over `#7a4000`/`#8a4b00` |

- **Placement and alignment:** parent must be a `stack`; usually top-center in
  header stack, top-start in right column, or (Rail) top-end in its own stack
  before the top bar in a header row. Open width measures against clock
  column and first top-bar icon; unusual placements can clamp or open below.
- **Resize and overflow:** rest wraps width/height; open clamps 300–420 dp and
  keeps 144 dp height (wraps taller with marks or a camera photo); opens by
  hanging over rows via negative bottom margin so rows below do not move; long
  text ellipsizes; if Cue empties while focused, focus moves to first shown
  top-bar icon.
- **Focus and navigation:** not a geometric target while the layout has a top bar: reached only by Left from
  first shown top-bar icon; with no top bar it is a stop like the others and the box that lies that way (Up from the apps) reaches it (returns to first icon with Right from last cell).
  While focused, Up/Down moves rows (marks, seek bar, actions); Down from last
  row leaves to the apps/cards box under the Cue (`navFlow` rules 3–4, never
  the bar), else apps entry → cards → hidden overlay reveal; Left/Right moves
  cells/seeks; OK activates; Back returns focus to where it was before Cue
  (`homeFallback` when that is gone) and closes the tile. No scale. The selected
  button is a white pill with a near-black mark, the others a dark translucent
  pill with a white mark.
- **Stable selection:** while open, Cue keeps its item, row and button by
  identity (`CueItem.key`, `CueAction.id`), on Home and over apps. New items only
  get a mark. If the item or button goes away, no button is selected and the next
  key only selects one.
  Automatic peeks are announced for accessibility.
- **Theme configuration:** **No component properties.** Only node layout
  props/gravity/margin. Cannot be locked or shown in Settings rows.
- **Dependencies and limitations:** **Limited** — radius, rest height,
  300–420 dp width, padding, type, and gaps are constants; Cue does not follow
  Glass or theme colours; data depends on user settings/notification/media
  permissions; Home Cue and over-app Cue overlay are separate surfaces; long
  titles can truncate; placement away from header weakens width calculation.
  Only a theme that places `cue` gets the `media.` live values and music actions.
- **Proposals (not built):** theme keys for surface/layout; overlay-safe
  placement contract; narrow-sidebar variant.

## 7. Layout containers and spacer

- **Purpose:** place and size components; not focus stops themselves.
- **Supported presentations (existing):**

| Type | Android view | Children | Sizing |
|---|---|---:|---|
| `row` | Horizontal `LinearLayout` | 1–16 | `wrap`/dp main axis; weight children omit width |
| `column` | Vertical `LinearLayout` | 1–16 | `wrap`/dp main axis; weight children omit height |
| `stack` | `FrameLayout` (overlap) | 1–16 | Any; child gravity applies |
| `spacer` | Plain `View` | None | Weight or main-axis dp, not both; no stack |

- **Implementation and source:** `HomeBuilder.kt:77-145`, `Node.kt:16-110`,
  `ThemeFile.kt:171-264`. Containers never clip; scrollers clip themselves.
  `gap` uses a middle divider so GONE children leave no extra gap.
- **Preferred/supported dimensions:** root fills screen with id `content`;
  margin/padding scalar or `[top,start,bottom,end]` 0–960 dp; `gap` 0–64 dp;
  `weight` 1–100; gravity tokens validated by parent axis (row vertical only,
  column horizontal only, stack any, root none).
- **Placement and alignment:** use weight for flexible main-axis fill; fill only
  on cross axis/stack; main-axis gravity refused. Use `gap` between component
  boxes so hidden children leave no gap. Stack children need explicit sizes and
  margins; the engine does not bound them.
- **Resize and overflow:** containers reflow by native weights/fixed boxes;
  scrollers/components refit from their boxes. Containers do not clip, so
  careless stack dimensions can overlap or leave the viewport. JSON margins are
  0–960 dp; negative margins are code-only internals for scroller bleed.
- **Focus and navigation:** none of their own; they affect navigation through
  component geometry/order. Do not cover a focusable child with another
  focusable layer without an overlay rule.
- **Theme configuration:** all node props in `design/theme-format.md` §3; no
  style tokens apply directly.
- **Dependencies and limitations:** **Limited** — no min/max constraints,
  percentages, breakpoints, or multiple component instances; only one of each
  component per theme.
- **Proposals (not built):** min/max bounds on weighted children; multiple
  component instances if performance/navigation support them.

### 7.1 Parts, `use`, states and settings

A theme file can define its own components from five parts and reuse them. The Home of Classic, Rail, Reel and Wall
builds none of this (`MainActivity.parts` stays null). Keys and rules: `design/theme-format.md` §10–§16.

| Part | Shows | Takes focus |
|---|---|---|
| `text` | Text with live values; sp 8–240; faces from `style.font` (`regular`/`medium`/`bold`, `light` stays system); `spacing` em -0.1 to 0.2; `fit: scroll` moves a long text while its control has focus | No |
| `image` | An icon (`icon:<name>`), a file of the theme's folder, or one live picture (`weather.icon`, `network.icon`, and inside an item `item.icon`/`item.banner`); icons take the node's colour | No |
| `shape` | A fill (`glass`, `ink`, a colour or 2–3 colour gradient), radius, shadow | No |
| `progress` | A bar or a ring from one live number 0–1 | No |
| `list` | Inputs or a set of Plume's controls as items of the author's look (row, column or grid) | Each item |

- **Controls.** A node with `action` (row, column, stack or any part except `list`) is a control: it takes focus, OK
  runs the action, hold OK opens the menu with Plume settings (also Theme settings when the theme has them, and Clock & weather on a clock; a control with `open:` opens its panel instead), and it gets Plume's focus lift. A node's `action` also takes `startTimer:<minutes>`, `addTimer:<minutes>`, `toggleTimer`, `stopTimer`, `customTimer`, `toggleMedia`, `previousMedia` and `nextMedia`; a control list does not. While a theme's panel is open, a started timer does not move focus out of it. No control inside a
  control; a control holds no component or `list`. Its spoken name is `label`, else the first text inside.
- **Items.** `apps.item` and `list.item` are one node each, at most 13 nodes; `apps.item` is refused with `iconSize`.
  The item itself is the control; OK opens the app or runs the input or control. An item holds no component or `list`.
  Inside it `item.name`, `item.icon` and (apps) `item.banner` are live values.
- **Live values.** Clock, weather, timer (`timer.left`, `timer.progress`, `timer.running`, `timer.state`: `none`, `running`, `paused`, `done`), music when the theme places `cue` (`media.title`, `media.artist`, `media.state`: `none`, `playing`, `paused`; `media.cover`; `media.progress`), network, whether a small menu is open, names of inputs that are on, list counts, and a show item's progress and started state; a node whose value is missing is gone. Sibling
  unowned `ink` texts in one parent container share one wallpaper measurement; separate parents can still differ. A
  tick changes the text of the view without laying Home out again when the new text keeps the same width (tnum
  clock/timer digits); width-changing updates still lay out.
- **Conditions (`when`).** A setting is decided while the file is read and may change any size or leave a node out
  (so a setting swaps whole parts, components too). Focus, selection, `empty`, dark, glass, a plain state or a live
  value change only `text`, `src`, `value`, `color`, `fill`, `visible`, `alpha`, `scale`, `x`, `y`, `clip` of the built view.
- **States and settings.** A state with `setting` is a user setting: saved per theme, one row in Plume settings, building
  Home again; a change that would leave the file unreadable is not stored. A setting the current layout does not use is
  hidden from Theme settings. A setting with `only` counts only while another
  setting has its named value. A state with `from` reads one of Plume's own
  settings (`iconStyle`, `rowSize`, `clockSize`, `clockFace`, `wallpaper`, `screen`) instead of declaring its own copy; it is not a
  theme setting. A theme never blocks a Plume setting: Home is read again with stored settings and current values, else
  start values and current values, else start values with the `from` defaults; wallpaper changes apply when settings
  close. Settings hides rows that do nothing in the theme (App animations without `apps`; App names when the custom apps
  item draws `item.name`), except a row whose source the theme reads with `from`; an app-row heading names only rows it
  shows. A plain state changes through the actions `set:<state>=<value>` and `next:<state>`.
- **Components and `use`.** A definition with `params` is used with values; the file is expanded before it is read, a
  cycle is refused, and an error names both the use and the definition. Every definition is structurally checked, used
  or not, without expanding it or counting its nodes against layout limits.
- **Motion.** `motion` (duration, ease, delay, or a spring) moves a node's look changes and fades its plain colours;
  `motions` names some for reuse. `enter` and `exit` play when a node appears or goes; a node on its way out takes no
  focus. Everything runs on one frame callback that stops when nothing moves; a new end takes over from where the node
  is. Off with the system's animator setting, and with App animations off except Plume's own focus lift. Colour
  changes make small objects per frame; `alpha` on a container costs an offscreen buffer.
- **Show cards of the theme.** `cards.item` draws each show; `items: "layers"` puts them one over the other, each at the
  look its number of steps from the selected one has in `layers`, with or without `loop`. Cards can add
  `axis: "vertical"` to step shows with Up/Down; lists keep horizontal stepping. Only items near the selected one
  are built. `list` takes `layers` too, and the sources `shows` (follows the cards, takes no focus) and `showLists`.
  `cards.cover` lets the selected show's picture stand in for the wallpaper, sharp, blurred or (`coverCrop: "fit"`)
  whole over its own blur, or blurs the wallpaper itself; text colours and frost follow. A `when` on `cards` may switch it live.
- **Pictures.** `blur`, `fade` and `mask` are drawn into the picture once, off the UI thread; a mask cuts by its
  alpha and multiplies by its colour, so white leaves the picture's colours as they are; `accent` is the strongest
  colour of the show's picture or the app's icon, kept readable, else ink. Theme files, show pictures and baked
  banners share a 4–12 MB image cache. A memory trim clears the cache and keeps visible images on screen.
- **Foreground.** Put a cut-out picture over a node in a `stack`, or set `behindWallpaper` on a stack: its content ends at
  the skyline of a still wallpaper. Plume looks for dark land under a calmer sky, all across the picture. If there is none,
  it looks for land of any brightness in the middle half of the width; a stack that reaches outside that half stays in front.
  When the line is in doubt, nothing is cut. A line cannot follow a person, or sky under the branches of a tree.
  With `scale` and `rise` the stack also takes the size and height at which it still reads there. That is drawn, not laid
  out: focus, glass and the measured text colour inside keep the place of the layout.
- **Panels.** A `stack` child with `panel` opens with `open:<name>` and closes with `close`, Back or Home. Focus stays inside,
  TalkBack skips the rest, and focus goes back to where it was.
- **Paged apps, first focus, wide settings.** `apps.paged` shows one row of the apps at a time; a row that is not full
  follows the user's Row position, and Up and Down go to the nearest app; `apps.maxRows` (the user's **App rows**
  setting wins) caps the rows Home has, and moving apps shows all rows; `start` names where focus
  starts; `style.settings.view: "wide"` shows Home small beside Plume settings (without frost while small),
  on the plain ground or, with `ground: "blur"`, on the blurred wallpaper; `settings.area` says what the focused setting changes.
- **Strings.** `@name` texts in `en` and any other language; the lookup is language tag, language, `en`.
- **Limits.** At most 6 `fill: glass` outside items and 1 in one item; 2 images that fill width and height with a file;
  a picture file is at most 1920 x 1080.
- **Source.** `home/Parts.kt`, `home/HomeData.kt`, `home/HomeActions.kt`, `home/ItemList.kt`, `theme/Values.kt`,
  `theme/Node.kt` (`Part`).
- **Limitations.** Fonts are at most 3 static TrueType files named in `style.font`, at most 256 KB each; no shaders, no blur of what is behind a node other than Plume's glass, no motion that runs
  without a cause. The frost of a glass shape inside a `behindWallpaper` stack is not cut. A theme that has `apps.item` is as safe as the item's own contrast:
  the item must read on any wallpaper by `ink`, `onGlass` on a `glass` shape, or a solid fill.
- **Samples.** `board` and `desk` in `app/src/debug/assets/themes/` (debug builds only) use every part;
  `ThemePartsCheck` walks them on an emulator.

## 8. Shared non-theme surfaces

These reuse the look/glass system but are not placed or sized by the theme.

| Surface | Source | Sizing / behaviour | Limits |
|---|---|---|---|
| **All Apps** | `allapps/AllApps.kt`, `allapps/EdgeScroll.kt`, `activity_main.xml` | Overlay ScrollView padding 48/28 dp; 20 sp title; columns `fitAcross(box,130 dp,gridGap,8)` (6 at 960 dp/gap16; 8 at 1280 dp); 76 dp labeled tiles; gap from `gridGap`; header actions with a **Recent apps** shortcut (opens Recent apps) and optional mobile-apps switch; transparent with glass else ground. With `style.allApps.view: "sheet"` (read by the sheet background, the parent's margins and outline): floating sheet radius 34 dp, margins 48/27/48/27 dp, padding 24/18/24/24 dp, transparent background, title sans-serif-medium, scroller edge 14 dp; `style.allApps.item` draws each app like an app item (tag = package, banner at the cell's width, height own dp else 76 dp); `style.allApps.columns` 1–8 gives the grid that many columns in a sheet or with an item, works without an item in a sheet; without it the grid fits to the item's own width when fixed, else 130 dp, up to 8; Back closes and restores Home; opening from Home raises the sheet 32 dp over 220 ms after its first draw, and closing settles Home from 20 dp over 180 ms, with animations on. `style.allApps.open: "down"` opens All apps in the same column only after app navigation declines Down on the last line, returns to the source app on Back or Up at the top, and consumes held-key repeats across the boundary until release | Padding, 130 dp min column, 20 sp title are fixed; grid only, no dedicated empty copy; Back from Recent apps opened by the shortcut returns to All Apps with that shortcut focused; sheet has fixed radius/margins/title face; drawer items are released when the grid is emptied or All apps closes |
| **Recent Apps** | `allapps/RecentApps.kt`, `RecentWindows.kt` | Window width `min(45% container, 80% height)`; height 44 dp bar + `(width−16) × 9/16` + inset; side scale 0.78; gap `gridGap`; 300 ms glide; Clear all pill | Fixed formulas/scale; bare-wallpaper title; no theme keys; Back returns to All Apps when opened from its shortcut, else to the previous screen |
| **Launcher Settings** | `activity_main.xml:100-167`, `settings/` | Fixed 440 dp panel over `#99000000` scrim; padding 28/32/40/24; one text edge 44 dp in and one arrow column; 24 sp title; rows 56/68 dp min, title 16 sp, value 15 sp, icon 24 dp; help max 3 lines; focus plate fade 140 ms. The list (`ui/PanelScrollView.kt`) has no scrollbar: rows dissolve over 28 dp where they leave it, and going up a group title stays with its row. The focused row's plate (`panelPlate()`) is 2.4–3.1:1 against a dark panel and 1.3–2:1 against a light one; menus and dialogs keep `plate()` | Fixed width/type/padding; `style.settings.focus`: `solid` gives a named focused row a white plate with dark ink in dark mode and a `#1D1F23` plate with light ink in light mode; `white` gives a white plate with dark ink in both modes; both remove the text shadow, lift 1.03× in the list, and apply to named rows in menus and dialogs too. A row can be dimmed and made non-actionable with `RowStyle(enabled = false)` (used by Keep-one while shuffle runs) |
| **Themes page** | `settings/ThemeGallery.kt` | Full-screen dialog opened by **Style → Themes**: 4 pictures across (16:9, `preview.webp` of the theme, read at the size of its place; at most 8 KB each for bundled ones) with the name below; 32 sp title; names 16 sp. Focus starts on the theme in use; the focused picture grows 1.14× and lifts, with no ring; a check marks the theme in use. OK uses a theme (Home is built again on the same screen, with focus where it was; a new Activity only when that fails); OK on the one in use and Back only close it. A build with a Premium server has a **Premium** button at the end of the heading line; Up from the first row reaches it. Pictures decode off the UI thread and are released on close; the dialog closes when its Activity is destroyed | Valid packs only, bundled and installed; the list is read off the UI thread before the page opens. An installed theme that is not in use is read from its newest release, the one in use stays on its release until Home starts again; a release that does not read gives way to the older one (theme-format.md §8). A theme that no longer reads when it is chosen changes nothing. A missing picture leaves the empty card with its name. Home closes the page with the panel |
| **Premium page** | `settings/PremiumPage.kt`, `PremiumClient.kt`, `TvSecret.kt` | Same full-screen page as Themes (`fullPage()`), its content centred in height: 32 sp title, 18 sp lines, 48 dp buttons (`pageButton()`, a plate that fills on focus). To connect it shows a QR code of up to 300 dp beside the address and the 8 letters (44 sp), and asks the server every 5 s until the code runs out (15 minutes). Then it installs the themes of the account one by one and says how many went in, with **Choose a theme** and **Check for new themes** or **Try again**. Every other state is one sentence and one button. Back and Home close it | Only in a build with `-PpremiumUrl` (https in a release) and `-PpremiumKeys`; a debug build asks the emulator's host. All work is on one thread that starts with the page and ends with it: Home does nothing for Premium. The TV's secret is encrypted with an Android Keystore key, or lies plain in the app's private folder where the Keystore is broken; it is not in backups. An account that no longer has this TV (401) makes it a new TV. What is installed stays, whatever the server says |
| **Menus / popup / hold** | `home/HoldMenus.kt` (`popupMenu`, `holdMenu`, `menuBeside`), `settings/Rows.kt` | Glass radius 14 dp or solid radius 12 dp; padding 6 dp; row min height 40 dp; width `[anchor, max(anchor, 360)]` (with `style.menus: beside`, the rows up to 360 dp); `beside` puts it above a small item, beside a wider or blocked one, or under/over/at its foot, mirroring the side order in RTL (`menuBeside`); in themes built from parts, app, show and control menu rows have icons (themes without parts keep plain rows); first row focused; anchored 8 dp above/below; Back/outside dismisses | 40 dp rows below 48 dp target; top-bar edit tray separate (min 360 dp); not layout nodes |
| **Column actions** | `home/ColumnActions.kt` | Hold OK on an app in an icon-size column (Rail, Reel): the app goes to the top of its column (160 ms), the others fade out, and its actions take their place on glass (radius 22 dp). Rows 44 dp with a 22 dp icon under the tile and a 14 sp name, solid ink while focused. Up and Down stop at the ends; Back, Left and Right close it. Ends 8 dp before the shows. No motion when Plume's animations (**Open from tile**) or the system's are off | Apps only: a show keeps the menu above it. Same actions as the menu in the other layouts |
| **Onboarding overlay** | `setup/SetupView.kt`, `setup/SetupController.kt`, `setup/SetupFlow.kt` | First-run setup drawn in one `FrameLayout` over the live Home tree (one Home, no second Activity): transparent over the chosen `pack:` photo on Welcome, over live Home and apps on the setup stages, full-bleed flat `#040E1C` for Notice and ADB. Shared words at x 48 dp / y 316 dp, 36 sp title, 20 sp body; 48 dp pills at y 444 dp, radius 24 dp, white selected pill with `#111111` text else `#FFFFFF29` with white text, no focus scale. Welcome Left/Right cycles three bundled photos; Notice body scrolls at large font scale; ADB shows both commands from `SetupCommands.kt` and the setup-guide QR. Back pauses to usable Home and keeps the photo; Settings first row **Finish setup** resumes the saved stage. A stock TV uses the system Home-role chooser (`RoleManager`); Google TV and Play installs use the Accessibility notice, Settings switch, App info and ADB paths; a Home press during Press tests the real button. A done install offers Continue Watching after two app returns with Home focus on the first app, Down to focus the buttons, and no repeat after Not now or deny | No theme keys, no layout nodes, no Glass or theme ink: fixed geometry, copy and colours in code; custom theme layouts are covered by the same overlay position. System chooser, Accessibility, App info and permission dialogs are Android screens, not drawn by Plume (a Toast gives the switch hint). Photo choice saves to `setup_photo` and the wallpaper prefs; setup ignores existing installs with `setup_shown` and no saved stage |
| **Dialogs** | `homePopup()` in `setup/HomeSetupFlow.kt` | Cue access, What's new, Recent previews; solid radius 16 dp or glass radius 20 dp over a dimmed Home; 480/600 dp wide | While one is open the focused view behind it is drawn at rest (`showsFocus()`), keeps the real focus, and lifts again when the dialog closes. Hold menus keep their tile lifted |
| **Cue overlay** | `cue/CueOverlay.kt` | Solid-tint alert card over apps; opened with Up while visible; idle/Back closes; not focusable at rest | Separate styling from Home Cue; not theme-layout controlled |
| **Text fields and PIN boxes** | `settings/Rows.kt` (`textField`, `inputFill`, `inputInk`), `settings/LockPages.kt` | Text field 44 dp high, PIN box 48 × 56 dp, 8 dp corners. In use: solid white (dark mode) or black (light mode) with contrasting text. At rest: a veil of the ink, 12 % for a field; for a PIN box as strong as 3:1 against the panel needs, with a black or white dot, whichever reads better. No rim, and no size change | Not themable; the settings panel only. On glass over a very bright (dark mode) or black (light mode) wallpaper an empty PIN box gets about 2.4–2.8:1 |
| **Shared primitives** | `style()`, `tile()`, `appTile()`, `SnapScrollView`, `FittingLabel`, `GlassLayer`, `pill()` | Focus lift/rise, translationZ 14 dp; scroll glide 150 ms; marquee 28 dp/s with 1000 ms pauses, min 900 ms; glass frost 320×180 / clear 960×540; pill padding 18/8 or 14/6 | Fixed internals; new cache-affecting tokens must enter cache keys |

## 9. Future components

Follow [DESIGN-SYSTEM.md](DESIGN-SYSTEM.md) before adding a component.

1. **Justify it.** Layout primitives/existing components must be unable to meet
   a real user need. Define purpose, presentations, non-goals, rest/focus
   footprint, hit target, overflow, states, focus entry/step/edge, overlay/Back,
   and accessibility labels before code.
2. **Use the native stack.** `row`/`column`/`stack`/`spacer`, existing helpers
   and native Views. No new dependencies, per-frame layout/blur/shadow, or
   custom layout framework unless the contract proves native Views cannot do it.
3. **Keep theme keys minimal.** Every key needs a Classic-compatible default,
   parser range/validation, pref/lock handling if applicable, and a
   `design/theme-format.md` update. Unknown keys still fail with paths.
4. **Preserve invariants.** Focused items stay inside viewport/clip, clear
   neighbours, show a non-colour cue, refit from their box, and preserve
   focus/scroll on resize where possible.
5. **Define all states.** Rest, focused, pressed/selected, disabled/unavailable,
   empty, loading, and hidden. Never claim a state that code does not implement.
6. **Update this catalogue.** Add source references and a separate **Proposals
   (not built)** list. Add blueprint/mockup for new theme use if the workflow
   applies.
7. **Test and measure.** Parser/JVM tests, Classic preservation where relevant,
   LayoutFitCheck matrix, D-pad walk, focus restore, and TV check for
   focus/motion/rendering. Report APK, memory, and jank risk; add new tokens to
   cache keys.

### Proposals (not built)

Ideas for future themes from a review of Material Carousel, Compose for TV,
JetStream and the TV Material Catalog (2026-12). None of these exists. Each
reuses code that does exist and must still pass the steps above before it is built.

| Idea | Builds on | Smallest version | Open questions |
|---|---|---|---|
| Cinematic showcase (hero) | `Carousel.kt` sizing and motion | The carousel with one panel across: one full-width wide panel, same clip-and-move motion. Advance every 5 s only while the row is not focused; stop when focused, when animations are off, and for one show. | Needs art wide enough for a big panel (Watch Next posters are often small); auto-advance must never move focus. |
| Floating dock | `apps` (`items: "row"`), `Glass.kt`, Cue pill shape | The existing apps row inside a container with the glass surface. Select on focus, return focus to the last focused app on re-entry. No scrim. | One container key (a surface) versus a new component; auto-hide only if a theme needs it. |
| Poster rows (2:3) | `WatchRow` card row, `fitAcross`, poster cache | Portrait cards when a source gives portrait art (`poster_art_aspect_ratio`). Widths from cards across; a cut-off card at the edge shows at most 85 % of its width so it reads as more. | Most Watch Next art is landscape: needs a portrait source or the row stays landscape. |
| Pinned focus position | `SnapScrollView` | One pivot setting: edge-flush (today), centred (the carousel), or a fixed start offset, so the focused item lands at the same place on every step. | Which rows want it; vertical Rail columns likely not. |
| Immersive list | Wallpaper layer, poster loader | Background follows the focused show with a debounced cross-fade (about 300–500 ms), text readable by colour and shadow only. | Conflicts with "wallpaper shown as-is, no fades over it" (DESIGN-SYSTEM §13); full-screen art costs about 4 MB per image at 1080p. Needs a design decision first. |

Not worth porting: Material's keyline engine (the carousel's count-from-space
rule does the same job in a few lines), focus rings on the clip (Plume uses lift,
not rings), and one-slide-per-press key handling (Plume keeps held-key glide).

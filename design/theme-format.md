# Plume theme format (schema 1)

The author reference for a Plume theme pack. It describes what the parser in
`app/src/main/java/dev/plume/theme/ThemeFile.kt` accepts today. The design reasons are in
`design/theme-engine-v2-plan.md` §4; where this file and the code disagree, the code wins and this file
is the bug.

## Capability index

Look here first: what you need may exist. Details and limits are in the section named.

| I need | Use | Section |
|---|---|---|
| Place, size, overlap or space nodes | `row`, `column`, `stack`, `spacer`, `weight`, `gap`, `margin`, `gravity` | §3 |
| Plume's clock, top bar, apps, shows or Cue | `component`: `clock`, `topBar`, `apps`, `cards`, `cue` | §4 |
| Apps as a row, column, grid, icon column, pages or named groups | `apps` `items`, `columns`, `iconSize`, `paged`, `maxRows`, `groups` | §4 |
| Every app on Home, after the user's own | `apps.all` | §4 |
| Shows as a row, carousel or stacked layers | `cards` `view`, `items: "layers"`, `loop`, `axis` | §4, §19 |
| Shows that appear on Down | `cards.show: "down"` | §4, §7 |
| The show's picture as wallpaper | `cards.cover`, `coverCrop` | §4 |
| My own look for an app or a show | `apps.item`, `cards.item`; for All apps `style.allApps.item` | §13.4, §13.5, §6 |
| My own text, picture, shape, bar or ring | parts `text`, `image`, `shape`, `progress` | §13 |
| A list of inputs, controls, shows or show lists | part `list` with `source` | §13 |
| A button | `action` on a part, row, column or stack; spoken name in `label` | §13.1, §16 |
| Time, weather, timer, music, network, counts, selected show | live values, `{clock.time}` | §14 |
| Start a timer, control music, open a Plume page | actions | §16 |
| Blur, fade or mask a picture | `blur`, `fade`, `mask` | §13.2 |
| Text that reads on any wallpaper, one colour for a group | `ink`, `onInk`, `onGlass`, `accent`, `inkFrom` | §13.3, §13 |
| Content behind a skyline | `behindWallpaper` | §13.1 |
| A pop-up area on Home | `panel`, `open:<name>`, `close` | §20 |
| Animate a change, an entry or an exit | `motion`, `motions`, `enter`, `exit` | §18 |
| Change the look on focus, selection, dark mode or a live value | `when` | §15 |
| A theme setting the user can change | `states` with `setting` | §11 |
| React to a Plume setting | `states` with `from` | §11 |
| Follow where focus is | `states` with `focus: true` | §11 |
| Stop the user from changing a property | `lock` | §5 |
| Choose where focus starts | `start` | §2 |
| Reuse a block | `components`, `use`, `params` | §12 |
| Translated texts | `strings`, `@name` | §10 |
| Sizes, gaps, corners, focus lift, fonts | `style.type`, `space`, `shape`, `focus`, `font` | §6 |
| Look of settings, hold menus and All apps | `style.settings`, `style.menus`, `style.allApps` | §6 |
| Limits on size and count | the limits table | §2 |

What the engine cannot do is under Limitations in [COMPONENTS.md](COMPONENTS.md) §7. If nothing fits, follow its §9.

## 1. Where a theme lives

- One folder per theme: `app/src/main/assets/themes/<id>/theme.json`. An installed theme has the same files in one signed package (`theme/ThemePackage.kt`), installed by the Premium page from the configured server. Bundled packs are always read from the APK.
- The file is UTF-8 JSON, one object, at most 64 KB.
- The `id` inside the file must equal the folder name.
- Pictures a theme uses sit in the same folder (§13). A theme may also bring font files named in `style.font` (§6).
  Debug builds also carry sample themes (`board`, `desk`, `atlas`, `harbor`),
  in `app/src/debug/assets/themes/` (§17).
- Package files: a signed package holds `manifest.json`, `theme.json`, picture files
  (`[a-z0-9_-]{1,64}\.(webp|png)`, at most 1920 x 1080) and at most 3 static TrueType font files
  (`[a-z0-9_-]{1,64}\.ttf`, at most 256 KB, first four bytes `00 01 00 00`, a valid table directory
  with its tables inside the file and no `fvar` table, each named in `style.font`). A `theme.json` that
  names a font the package lacks is refused, and a font file `style.font` does not name is refused.
  Pictures are still checked as before; `src` and `mask` accept pictures only. An installed release's
  fonts are extracted beside its ZIP as `<release>.fonts/` during install, so an update, fallback or
  removal keeps each release's fonts with it and no font is unpacked on the UI thread. Plume keeps the
  release in use and one older release, with their fonts, for rollback.
- The user picks a pack in **Plume settings → Style → Themes**, a page with one picture per pack (`themes/<id>/preview.webp`, at most 8 KB; optional, the name shows alone without it). The choice is stored as `theme_pack`.
  A missing or invalid pack falls back to Classic (§8).

## 2. The file

```json
{ "schema": 1, "id": "rail", "name": "Rail", "style": { ... }, "layout": { ... } }
{ "schema": 1, "id": "desk", "name": "Desk", "strings": { ... }, "states": { ... }, "components": { ... }, "layout": { ... } }
```

| Key | Required | Rule |
|---|---|---|
| `schema` | yes | Integer, must be `1`. A higher number is refused as "needs a newer Plume". |
| `id` | yes | `[a-z][a-zA-Z0-9-]{0,31}`, equal to the folder name |
| `name` | yes | 1–64 characters. Shown in Settings. |
| `layout` | yes | The root node. It must be a container (§3). |
| `style` | no | Look values (§6). Every key is optional. |
| `strings` | no | Texts by language (§10). |
| `states` | no | Values a theme switches between, and the user settings among them (§11). |
| `components` | no | Definitions a layout reuses with `use` (§12). |
| `motions` | no | Named motions, for the key `motion` (§18). |
| `start` | no | The id of the component, control or list focus starts on. It must take focus and not be in a panel. |

Any other key is refused. **Unknown keys are refused everywhere, never dropped**, so a property cannot
silently do nothing. Every refusal names the JSON path, for example `layout.children[2].width`.

Whole-file limits:

| Limit | Value |
|---|---|
| File | 64 KB |
| Object nesting depth | ≤ 24 |
| Nodes outside items, after components are expanded | ≤ 200, counted while reading |
| Nodes in one item | ≤ 13 |
| Nested Views after expansion | ≤ 16 |
| Children per container | 1–16 |
| Something that takes focus | at least one of `apps`, `cards`, `topBar`, an `action`, a `list`; not counting what is in a panel, nor a list of `shows` |
| Components | at most one instance of each type; a node left out by a setting does not count as placed |
| Component definitions, params of one | 64, 16 |
| States, settings, values of a state | 24, 12, 2–12 |
| `when` entries on a node, tests in one | 16, 1–4 |
| `fill: glass` outside items, inside one item | 6, 1 |
| Images that fill the width and the height with a file or `{show.picture}` | 2 |
| Images with a `blur`, `fade` or `mask` outside items, inside one item | 6, 2 |
| `motions`, panels | 16, 8 |
| Places in `layers` | 1–9 |
| Stacks with `behindWallpaper` | 1 |
| One picture file | 1920 x 1080, checked when it is loaded |
| `show: "down"` | at most one component per theme |
| Duplicate JSON keys | do not use them. Android keeps the last value; the unit tests refuse them. |

## 3. Layout nodes

A node is a container, a spacer or a part (`"type"`), a component (`"component"`) or the use of a definition
(`"use"`, §12); one of the three.

| `type` | Android view | Children |
|---|---|---|
| `row` | horizontal `LinearLayout` | 1–16 |
| `column` | vertical `LinearLayout` | 1–16 |
| `stack` | `FrameLayout`; children overlap | 1–16 |
| `spacer` | `View` | none |
| `text`, `image`, `shape`, `progress`, `list` | the theme's own parts (§13) | none |

### 3.1 Properties on every node

| Property | Values | Default | Notes |
|---|---|---|---|
| `id` | `[a-z][a-zA-Z0-9-]{0,31}` | the node's type name | Names the node in focus restore and test traces. Only explicit ids and component ids (default or resolved) are unique-checked; unnamed containers and parts may share their default type name. |
| `width`, `height` | `"wrap"`, `"fill"`, dp 0–960 | `wrap` | See the parent rules |
| `weight` | 1–100 | none | Parent `row` or `column` only |
| `margin` | dp 0–960, or `[top, start, bottom, end]` | 0 | |
| `gravity` | `start`, `end`, `center_horizontal`, `top`, `bottom`, `center_vertical`, `center`, joined with `\|` | none | See the parent rules |
| `padding` | as `margin` | 0 | Containers only |
| `gap` | dp 0–64 | 0 | `row` and `column` only. Space between child boxes, added on top of each child's own `margin`. A hidden child leaves no extra gap. It is space between component boxes, not between visible tiles: scrollers use negative bleed margins, so the visible distance can differ. |

### 3.2 Parent rules

| Parent | Main-axis size | Cross-axis size | `weight` | `gravity` |
|---|---|---|---|---|
| `row` | `wrap` or dp. With `weight`, omit `width`: the engine sets 0. `fill` is refused; use `weight`. | `wrap`, `fill` or dp | allowed | vertical values only |
| `column` | as `row`, on `height` | as `row`, on `width` | allowed | horizontal values only |
| `stack` | any | any | refused | any |
| (root) | `width`, `height`, `margin`, `weight`, `gravity` refused | | | |

`LinearLayout` places children along its main axis by order, so main-axis gravity has no effect and is
refused.

**Spacer:** needs a `weight`, or a dp size on its parent's main axis. Refused in a `stack`.

## 4. Components

| Component | Property | Values | User setting (pref key) | Valid when |
|---|---|---|---|---|
| `clock` | `size` | `38`, `48`, `60` | `clock_size` | always |
| | `face` | `light`, `bold`, `serif` | `clock_style` | always |
| `topBar` | `order` | list of top-bar icon keys; must keep `"plume"`; no repeats | `top_bar` | always |
| | `focus` | `glass` (default), `solid` | none | always |
| `apps` | `items` | `row` (default), `column`, `grid` | none | always |
| | `columns` | 1–10, or `"auto"` (at most 8) | none | required with `grid`, refused otherwise |
| | `iconSize` | whole number 32–128 (dp); `column` only | none | `items` = `column` |
| | `rowSize` | `standard`, `large`, `largest` | `row_size` | `items` = `row` or icon-size `column` |
| | `align` | keys of `ROW_ALIGN` | `row_align` | `items` = `row` |
| | `names` | values of App names | `names` | always |
| | `paged` | `true`, `false` | none | `items` = `row` |
| | `maxRows` | `all` (default), `1`-`4` | `app_rows` | `paged` is `true` |
| | `all` | `true`, `false` | none | always |
| | `groups` | 2–6 `{ "id", "title" }`; ids match `id` and are unique; `title` may be `@name` | none | `items` = `row`, without `paged` or `all` |
| `cards` | `show` | `always`, `down`, `never` | `row_show` | always |
| | `rows` | `mixed`, `title`, `stack` | `cards_rows` | always |
| | `drop` | `true`, `false` | `row_drop` | parent is `row` or `column` |
| | `title` | `true`, `false` | none | always |
| | `view` | `row` (default), `carousel` | none (theme-only: no pref, not lockable) | `carousel`: without `item` |
| | `items` | `row` (default), `layers` (§19) | none | `layers`: with `item` |
| | `layers`, `loop`, `motion` | §19 | none | `items` = `layers` |
| | `axis` | `horizontal` (default), `vertical` | none | `items` = `layers`; `vertical` is refused with `show: "down"` |
| | `cover` | `none` (default), `picture`, `blur`, `wallpaperBlur` | none | always |
| | `coverCrop` | `fill` (default), `fit` | none | always |
| `cue` | none | | | parent must be a `stack` |

Components take no `padding` and no `children`. `apps` and `cards` also take `item` (§13.4, §13.5).

- `focus`: how the selected icon looks. `glass` is Plume's own disc. `solid` is a plain disc in the bar's text colour
  (white or near-black, by the wallpaper) with the icon in the opposite one, without frost or a shadow, on every Glass style.
  Its icons at rest have no shadow either, so put a shape behind the bar.
- `paged`: the box shows one row of apps. Left and Right run on; Up and Down turn to the row before or after, in one
  motion. A row that is not full follows the user's Row position, and Up and Down go to the nearest app. `maxRows`
  caps how many rows Home draws; the user's **App rows** setting wins. The live value `apps.row` is the row on show,
  from 0; with `items: "grid"` it is the row of the app that has focus or had it last, and otherwise 0.
- `all`: after the apps the user keeps on Home come the others that All apps lists, by name (mobile apps only while
  All apps shows them). The user moves and takes out
  only the first ones. With `false`, the default, Home shows only those.
- `groups`: named groups for a row of apps. Hold OK on a Home app, select **Group**, then a group or **No group**.
  Groups are saved by id in `app_groups` as `package=id,package=id`; an id the theme lacks counts as no group and is
  kept. Inputs cannot have a group. Home places groups in the theme's order, then apps without a group. The first tile
  of each later group has a 44 dp start margin in place of `gridGap`, and a group name stands above its first tile,
  aligned with the group and scrolling with the row. Without a grouped app on Home the row is as without `groups`.
  A held app moves only inside its own group. Groups work inside a settings `when` like other keys of `apps`.
- `cover`: once the selection rests (300 ms) the selected show's picture, as it is or blurred, stands in for the wallpaper,
  and text colours and glass follow it. Without a show or a picture the wallpaper stays. `wallpaperBlur` is the wallpaper
  itself, blurred (a video's first frame). `when` on `cards` may change `cover`, and only that, while the theme runs, by
  any state or live value: the new cover comes at once, with a fade.
- `coverCrop`: with `fit` a `picture` cover stands whole in the middle, over its own blur, when it has not the shape of the
  screen (an upright poster); `fill` cuts it to the screen. A `blur` always
  fills it.

**Size rules for scrolling components:**
- `apps` with `items: "row"`, and `cards`: `width` must be `fill` or dp. A `wrap` scroller never scrolls.
- `apps` with `items: "column"` or `"grid"`: the height must be bounded: dp, `weight`, cross-axis `fill`,
  or a `stack` parent.
- `apps` with `items: "grid"` and `columns: "auto"`: the grid shows as many columns as fit its box, at the
  size home row tiles have at the user's Row size (Standard, Large or Largest), up to 8. A fixed number keeps
  the same count on every screen.
- `cards` show up to 4 cards across. When the box is too narrow for 4 at 180 dp each, they show fewer,
  bigger cards.
- `cards` `view: "carousel"`: expanding panels: the selected show is a wide panel, the rest narrow portrait panels; same shows, actions and navigation as the row.

Settings hides a row whose property does not apply to the placed component (for example the apps Size and
Position rows when the apps are a column or grid, and the cards drop switch when the cards sit in a `stack`).

## 5. Defaults, locks and user values

A component property in the theme is a **default**, not an order:

```
value = theme value   if the property is in the node's "lock" list
     ?: user value    if the user chose one in Settings
     ?: theme value
     ?: Classic default
```

- A user value is stored only when the user picks one. Picking the theme's own default removes it, so the
  value follows the theme again.
- User values are global, not per theme.
- `lock` is an array of property names on the component node, for example
  `{ "component": "cards", "show": "down", "lock": ["show"] }`.
  - Only properties with a linked user setting can be locked.
  - The node must set a value for each locked property.
  - A locked property's Settings row is hidden. Exception: when a theme state reads that Plume setting with `from` (§11), the row stays visible and editable, and its choice goes to that state even if the component property is locked or the component is absent; the lock still keeps the component itself on its theme value.

## 6. Style

All keys optional. Numbers outside the range are clamped, not refused. Unknown keys are refused.

| Group | Key | Unit | Range | Classic |
|---|---|---|---|---|
| `type` | `dateSize`, `weatherSize`, `featuredSize`, `appsTitleSize` | sp | 8–48 | 15 |
| | `rowTitleSize` | sp | 8–48 | 14 |
| | `tileLabelSize` | sp | 8–48 | 13 |
| `space` | `gridGap` | dp | 0–32 | 16 |
| | `titleGap` | dp | 8–32 | 16 |
| `shape` | `tileRadius`, `cardRadius` | dp | 0–32 | 8 |
| `focus` | `lift` | scale | 1.0–1.25 | 1.08 |
| | `rise` | dp | 0–16 | 4 |
| | `duration` | ms | 0–500 | 160 |
| `font` | `regular`, `medium`, `bold` | | `[a-z0-9_-]{1,64}\.ttf` | none |
| `settings` | `view` | | `side`, `wide` | `side` |
| | `ground` | | `plain`, `blur` (only with `view: "wide"`) | `plain` |
| | `panel` | | `edge`, `float` (only with `view: "wide"`) | `edge` |
| | `focus` | | `glass`, `solid`, `white` | `glass` |
| `menus` | | | `above`, `beside` | `above` |

`space`, `shape` and `focus` each accept a `when` list like a node. Its tests may only be settings and states with `from`, and
its `set` may hold only keys of that group. It is decided while the file is read; other tests are refused.

`titleGap` is the visible space from the Continue watching title to its cards, not the gap between tiles.

`lift` is how much a focused icon tile grows. Banners grow 1.5 times as much and Continue watching cards 1.25 times
(Classic's 1.08 gives 1.12 and 1.1), so `1.0` means nothing grows. Growth always stops short of the gap, so a focused
tile never covers its neighbour. `rise` is how far a focused standard tile moves up; taller tiles and cards move up
in proportion, and `0` means nothing rises. `duration` also times the fades that follow focus (row and card titles).

`settings.view`: with `wide`, Plume settings stand beside a small live Home, not over its side. Another value is refused.
`settings.ground`: what stands behind the small Home: the plain ground, or with `blur` the wallpaper, blurred. A plain
wallpaper keeps the plain ground.
`settings.panel`: with `float`, the settings are a rounded glass pane with space on all sides, the small Home has round
corners, and the name and the help of the focused row stand under it. Each row is one line with its value, and
**Theme settings** and **Themes** are on the first page. The pane follows the user's **Glass** setting.
`settings.focus`: with `solid`, the focused row is a white plate with dark text and a shadow in dark mode, and a
`#1D1F23` plate with light text and a shadow in light mode. With `white`, the focused row is a white plate with dark
text and a shadow in both modes. Wallpaper
pictures keep the glass focus.
`menus`: where a hold menu stands. `above` (default) puts it over the start edge of what is held. With `beside` it is centred above a
small item; at the end side (or the other side) of an item that is wider than the menu or has no room above; under one as wide as
the screen, or at its foot when there is no room. Right-to-left layouts mirror the side order. In themes built from parts, app,
show and control menu rows have icons; themes without parts keep plain rows.

`font`: an optional object with one or more of `regular`, `medium` and `bold`. Each value is a static `.ttf` file
(no `fvar` table) of the theme folder matching `[a-z0-9_-]{1,64}\.ttf`. An empty object, another key or another name is refused. A text with
`face: "normal"` uses `regular`, `face: "medium"` uses `medium`, and `face: "bold"` uses `bold`; a face without a file
stays Plume's system face, and `light` always stays the system face. A glyph the font lacks falls back to the system
font. A missing or unreadable font never stops the screen: the text falls back to the system face. In a signed
package a font file must be named in `style.font`, and a named font must be in the package (§1).

`allApps`: keys `view`, `item`, `columns` and `open`. `view` is `full` (default) or `sheet`: with `sheet`, All apps is
a floating sheet with 34 dp round corners and 48 dp sides, 27 dp top and 27 dp bottom. `item` is one item of an app, by
the same rules as `apps.item` (§13.4): each app in All apps draws with it, 76 dp high when it gives no height, and its
tag is the app's package. `item` is read with the same limits and `use`/`when` checks as an item of `apps`, and an app
item anywhere makes the theme use parts. `columns` is 1–8 and gives the grid that many columns; it works with or
without `item`. Without `columns`, the grid fits columns to the item's own width when it has one, else 130 dp, up to
8. `columns` is refused without `item` or `view: "sheet"`. `open: "down"` puts All apps under the apps: Down on their
last line opens it after the apps do not use the key, in the same column. Up at its top or Back closes it and returns
to that app. The default `action` opens it only from a button or the remote.

Clock size and face are not style keys: they are the `clock` component's `size` and `face`.

## 7. Navigation

Authors do not write focus rules. On each D-pad key:

1. The focused component moves inside itself (today's row, column, grid and card rules).
2. At its edge, Up from a revealed `show: "down"` component returns to where it was revealed from.
3. Otherwise the nearest component in that direction gets focus. Android's own `FocusFinder` rules pick
   it, measured on the components' on-screen boxes.
4. Down with a hidden `show: "down"` component reveals it.
5. Otherwise the component's own edge rule applies (top bar Left reaches the Cue
   pill) or focus stays.

Hidden, empty and `show: "never"` components are skipped. The Cue pill is not a target of rule 3.

A D-pad key is judged on the boxes views have when their motion is done, not where a motion has got to. Keys pressed while a page slides go where the end positions send them.

## 8. Settings access and recovery

No component is mandatory beyond §2's "one of `apps`, `cards`, `topBar`", so the engine keeps Settings
reachable:

1. Hold **OK** on any app tile, card or theme control: the last hold-menu item is **Plume settings**. A control that opens a panel (`open:`) opens it directly and has no menu (§13.1).
2. With nothing on Home to focus, **OK** opens Plume settings.
3. The Settings panel is not part of a theme. Its Themes row returns to Classic.
4. A pack that fails to parse or build falls back to Classic in the same start. Two consecutive deaths
   while a non-Classic pack builds, or two crashes within ten minutes, store Classic and show a toast. Classic itself is not guarded.
5. Reading a theme tries its stored settings with Plume's current values, then its start values with Plume's current
   values, then its start values with the default of every `from` state (§11). Only when all three fail does an installed
   theme go back to its older release before Classic: at once when the newer one does not parse or build, at the
   next start after two deaths or crashes. With no older release, one that does not build is still tried with its start
   values. The failed release is marked for this version of Plume (`<release>.bad`), is refused
   when it is installed again, and is tried again by another version of Plume. Crashes count for one release only. The only
   release of a theme is never marked, so the theme can always be chosen again.
6. When none of an installed theme's files read, for example on a new TV after a restored backup, Classic is shown with one
   message. The stored choice and settings stay, and are used when the theme is installed.

The top bar always keeps its Plume icon, so the bundled packs never reach rule 2; it exists for
packs without a `topBar`.

## 9. The bundled packs

These are the shipped files. They are the working examples of §1 to §8. The two samples that use parts are in §17.

### `classic`

Plume's Classic pack uses parts, components, strings in seven languages and eight Theme settings: Home layout (Classic, Shows first, Split, Wallpaper, Centred, Apps only), App rows (One, Two; Classic layout only), Tile shape (Classic, Square, Round, Wide), Tile spacing (Normal, Tight, Airy), Focus (Lift, White), Clock look (Standard, One line, Huge), Clock position (Left, Centre, Right) and Control centre tiles (All, Few, None). Theme settings that do not apply to the selected layout are hidden. Its default Home is the same as before: a column with padding `[27, 48, 32, 48]`, a standard clock and top bar, the apps row and Continue Watching, with a new control centre button at the end of the top bar. The root is a stack: the Home column, one background for the panels, the four panels (`control`, `music`, `timer`, `inputs`; height 228, `y: -32`), and a Cue stack last at margin `[27, 48, 0, 48]`, height 78. `style.shape` sets `tileRadius` and `cardRadius` 12; `style.space` sets `gridGap` 16 and `space.when` sets 6 for `tight` and 32 for `airy`. `states.icons` reads `iconStyle` with `from`. Its `appItem` draws one tile with one `glass` shape inside an item. The shipped `theme.json` is the complete example of the format; keep it inside 60 KB. Its settings, live music values and actions work in other themes too.

### `rail`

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
      { "type": "column", "weight": 1, "height": "fill", "children": [
        { "type": "stack", "width": "fill", "children": [
          { "component": "topBar", "gravity": "end" },
          { "component": "cue", "gravity": "top|start" } ]},
        { "type": "spacer", "weight": 1 },
        { "component": "cards", "width": "fill", "rows": "title" } ]}
    ]
  }
}
```

The apps are a column, so the apps Size and Position rows are hidden. `size: 38` and `rows: "title"` are defaults the
user can change. The shipped file differs from plan §7.2: the Cue pill shares a `stack` with the top bar
at `top|start`, not `bottom|end` over the cards.

### `wall`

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

The cards overlay the grid and appear on Down. `show` is locked because the overlay needs it. The drop switch is
hidden because the cards' parent is a `stack`.

## 10. Strings

```json
"strings": { "en": { "timer": "Timer" }, "fr": { "timer": "Minuteur" } }
```

- Keys match `id` (§3.1). A text is 1–200 characters. `en` is required when `strings` is given; a key in another
  language must exist in `en`.
- A text property that starts with `@` names a string: `"text": "@timer"`, `"label": "@timer"`, a state's `title` and
  `labels`. An unknown name is refused.
- Lookup: the exact language tag (`fr-CA`), then the language alone (`fr`), then `en`.
- A text without `@` is shown as written, in every language.

## 11. States and settings

```json
"states": {
  "size": { "values": ["big", "small"], "setting": { "title": "@size", "labels": ["@big", "@small"] } },
  "note": { "values": ["day", "net"] }
}
```

- A state holds one of its 2–12 `values` (each matches `id`, no repeats). The first is the start value.
- The names `focused`, `selected`, `empty`, `dark`, `glass`, `place` and `panel` belong to the engine and are refused.
- With `setting`, the state is a user setting: it is saved per theme (`theme_set.<theme>.<state>`) and has a row in Plume
  settings with one label per value. Optional: `help`, a sentence on what the setting does, and `icon`, one of the icon
  names of §13, before the title. A setting the current layout does not use is hidden from Theme settings. Without `setting`, the state starts
  at its first value each time Home is built (a new start of Plume, a theme or a setting change) and changes only
  through the actions `set:` and `next:` (§16). So a plain state does not last; a choice the user must keep is a setting.
- With `only` in a setting, it counts only while another setting has one value: `"only": { "state": "shape", "value": "round", "label": "@roundOnly" }`. Otherwise its row is dim, cannot be changed and shows `label`; the stored choice stays and comes back. All three keys are required. `state` is another setting, also a later one, that has no `only` of its own. The theme's own `when` must leave the setting out of the layout then.
- Settings belong to one theme. Two themes with a state of the same name do not share its value.
- A setting is decided while the file is read, so it can change any size or swap whole parts (§15). A plain state
  changes the built views.
- An unknown stored value falls back to the start value.
- Stored values that read alone and not together leave the theme at its start values. They are deleted for a theme in the APK
  and kept for an installed one, until the user changes a setting: its next release may read with them.
- With `"focus": true` the state follows focus: `"area": { "values": ["content", "sidebar"], "focus": true }`. Each value is the id of a node outside items (a component, a `list`, a control, a row, a column or a stack), also one that a setting leaves out. The state is the first value that has focus inside it, and keeps its last value when none has, so it holds while Settings or a hold menu is open. It starts at the first value. It is refused with `setting`, and `set:` and `next:` on it are refused (§16). A node that tests this state is never hidden while focus is inside it; it hides once focus has left. So two nodes that hide each other on focus do not loop.
- With `from`, a state reads one of Plume's own settings instead of listing `values`: `"style": { "from": "iconStyle" }`. The sources and their values, with the first as the default, are: `iconStyle` (`mono`, `colour`, `banner`, `bannermono`), `rowSize` (`standard`, `large`, `largest`), `clockSize` (`medium`, `small`, `large`), `clockFace` (`light`, `bold`, `serif`), `wallpaper` (`other`, `shows`) and `screen` (`normal`, `large`). `shows` is the Shows wallpaper; `other` is any other wallpaper. `screen` is not a setting but the width of the window: `large` from 1280 dp. `from` is refused with `values`, `setting` or `focus`; an unknown source and two states with the same source are refused. Such a state is not a theme setting: it is not on the Theme settings page, is not stored, Reset does not touch it, and `set:` and `next:` on it are refused (§16). Its value is read while the file is read. A missing or unknown source value takes the default; stored Plume values keep their own form (for example `38` for the small clock, or the old Colour switch). A theme never blocks a Plume setting: a change is always stored, and Home is read again once when a value the theme reads changes. Reading a theme always ends in a valid Home: stored settings with Plume's current values, else start values with Plume's current values, else start values with the default of every `from` state. Stored settings are cleared for a bundled theme only when they fail with those defaults too. Choosing a Plume setting's default while the theme reads it removes the stored preference, so another theme keeps its own default; when this theme's own component has another value, the default is stored. A wallpaper picked in Settings is applied when Settings closes. The package checker reads the file with its defaults, then once for each other value of each setting and each `from` state alone; its cost is linear, not a product.

## 12. Components and `use`

```json
"components": {
  "control": { "params": ["icon", "label", "action"], "type": "stack", "width": 200, "height": 48,
    "action": "{param.action}", "label": "{param.label}",
    "children": [ { "type": "image", "src": "icon:{param.icon}", "width": 24, "height": 24, "gravity": "center" } ] }
}
```
used as `{ "use": "control", "icon": "timer", "label": "@timer", "action": "openTimer" }`.

- `params` is a list of names (match `id`; not `id`, `width`, `height`, `weight`, `margin`, `gravity`, `use`). A use gives
  every one of them, no more and no fewer.
- `"{param.icon}"` is replaced in the JSON before a node is read. A string that is only this takes the raw value
  (number, boolean or string); inside a longer string it is inserted as text.
- A use may also give `id`, `width`, `height`, `weight`, `margin`, `gravity`; they replace the definition's own.
  A definition does not carry an `id` (it would repeat).
- A definition may use others. A cycle is refused and the message shows it: `components: a > b > a`.
  Every definition, used or not, is structurally checked: unknown keys, unknown type/component/use names, missing referenced
  components, unknown or missing use parameters and cycles. This does not expand the definition or count its nodes against
  layout limits; parameter-dependent values and node-specific rules are checked at each concrete use.
- An error inside an expanded definition names both places:
  `layout.children[2] (component "control").children[0].size ...`.
- The nodes of a definition count at every use.

## 13. Parts

Parts are the `type` values `text`, `image`, `shape`, `progress` and `list`. They have no children.

| `type` | Keys (default) |
|---|---|
| `text` | `text` (required), `size` sp 8–240, or `[large, small]` (15), `face` light / normal / medium / bold (normal), `spacing` em -0.1 to 0.2 (0), `color` (ink), `lines` 1–6 (1), `align` start / center / end (start), `fit` ellipsis / scroll (ellipsis; scroll moves a long text while its control has focus) |
| `image` | `src` (required), `crop` fill / fit (fill; an icon is always fit), `color`, `radius` dp 0–480, `blur`, `fade`, `mask` (§13.2) |
| `shape` | `fill` (glass), `radius` dp 0–480 (style `tileRadius`), `shadow` dp 0–24 (0). Without a `width` or `height` it has none: give it dp, or `fill` for a card behind its siblings |
| `progress` | `value` (required), `shape` bar / ring (bar), `thickness` dp 1–32 (4), `color` (ink), `track` (color at 25%) |
| `list` | `source` inputs / controls / shows / showLists (required), `controls` (1–12 action names, no repeats, no `set`, `next`, `open` or `close`; required with `controls`, refused otherwise), `items` row / column / grid / layers (row), `columns` 1–8 (required with `grid`, refused otherwise), `gap` dp 0–64 (0; refused with `layers`), `layers` and `loop` (§19), `item` (required: one node, usually a `use`) |

A text's `face` is how thick its letters are; `weight` is always the layout weight of §3.1. A text uses the theme's
font for its `face` when `style.font` names one (§6), else Plume's system text. `spacing` adds space to each letter, in
em; `0` keeps the default. It applies to plain, two-size and scrolling text.

- `fit: scroll` is ignored on a text that ticks (a `clock.` or `timer.` value): it ends with an ellipsis, so a tick stays
  free of a layout pass.
- `size: [large, small]` gives two sizes: the text is set at `large` when the whole text fits on one line, and at `small`, with up to `lines` lines, when it does not; a line break in the text always gives `small`. It is refused with `fit: "scroll"`, and only a `when` whose tests are all settings may set it.
- A `list` shows at most its first 12 items.
- A `progress` bar with a `track` colour of its own needs a buffer to fade.
- `source: shows` is the shows of `cards`, at most 12 around the selected one: it follows their selection and takes no
  focus and no OK, for dots and the like. `source: showLists` is the user's show lists: OK switches, and `selected` is the
  list on show. Both need the `cards` component. With `title: false` on `cards`, a `showLists` list also takes the place
  of the title that switches the lists: the title never shows, and moving along the list switches, without OK.
- Every text with `color: ink` outside a control or an item shares one wallpaper measurement with its siblings in the same
  parent container, so on a busy wallpaper clock, date and weather texts in one row, column or stack get the same white
  or near-black colour. Separate parent containers can still measure differently. For one colour across them, use one
  text (`clock.time`), or put the texts on a shape filled with `ink` and give them `onInk`, or use `inkFrom`.
- `inkFrom: "<id>"` on a row, column or stack: every `ink` node in it, however deep, takes the colour measured behind the node
  with that id. Use it where two parents belong together, as a date over a big clock that covers both sky and land. While the
  named node is not on screen, each parent measures for itself. An unknown id is refused, and so is `inkFrom` in an item.

### 13.1 Keys of every part, and of row, column and stack

`visible` (true), `alpha` 0–1 (1), `scale` 0.5–2 (1), `x` and `y` dp −960..960 (0), `clip`, `motion`, `enter`, `exit` (§18),
`action`, `label`, `when` (§15). A stack also takes `behindWallpaper`, and a row, column or stack `panel` (§20), `inkFrom` (above) and
`radius` dp 0–480: it cuts everything in it to its rounded corners, also what moves past its edge. It cuts shadows too, and the
outermost node of an `item` takes none.
`visible` and `when` are also allowed on a spacer and on the five components; there `when` may test settings only, except for `cards.cover` (§4).
Parts also take the layout keys of §3.1 (`id`, `width`, `height`, `margin`, `gravity`, `weight`).

- `action` makes the node a control: it takes focus and OK runs it (§16). There is no control inside a control, and none
  inside an `item`: the item itself is the control and OK opens it. A control cannot contain a component or a `list`,
  and an `item` cannot contain a component or a `list`.
- `label` is the spoken name. Without it the first `text` inside the control gives it. An action with neither is refused.
- `clip` is `[top, start, bottom, end]`, each 0–1: the part of the node cut from that side. Top and bottom together, and
  start and end together, are at most 1.
- `behindWallpaper: true` draws the stack behind the wallpaper's foreground (a ridge, a skyline), when a still wallpaper
  has a clear one that covers at most a third of the stack; else in front. Not at the root and not in an item. Land that is
  not darker than its sky is found only in the middle half of the width: give the stack a place there.
  `{ "scale": [smallest, largest], "rise": dp }` does the same and fits the stack to the land: it takes the largest scale
  (each 0.5–2, default 1) at which the land hides at most a sixth of it and two fifths of any quarter of its width, and if
  there is none it moves up, by half of `rise` (0–240, default 0) or all of it. It grows from the middle of its top, or
  from the side its `gravity` names. It stays as laid out when the land does not reach it or is not clear, and
  in front when the land hides too much at any size. The fit is for the place the layout gives it, before `x`, `y` and `scale`; give the stack a fixed width, or
  it is fitted again when a text in it changes its width.
- A control gets Plume's focus lift and a hold-OK menu with Plume settings, like an app tile. The menu also has **Theme settings** when the
  theme has settings, and **Clock & weather** when the control's `label` has a `clock.` value. A control that opens a panel (`open:`) has
  no menu: holding OK opens the panel too.

### 13.2 Pictures

`src` is `"icon:<name>"` (a name of the table below), a file in the theme's own folder
(`[a-z0-9_-]{1,64}\.(webp|png)`, at most 1920 x 1080), or one live picture (`"{weather.icon}"`, `"{network.icon}"`,
`"{show.picture}"`, `"{show.icon}"`, and inside an `item` `"{item.icon}"`, `"{item.banner}"` and `"{item.picture}"`; §14).
An icon takes the node's colour. A picture keeps its own colours. Icon names:
`apps, history, hdmi, inputs, timer, wifi, ethernet, settings, tune, moon, sun, home, play, pause, movie, tv, check, left,
right, palette, cloud, globe, music, volume, grid, carousel, landscape, previous, next, stop`.

A picture can be changed once, before it is shown, so it costs nothing while Home moves:

| Key | Value |
|---|---|
| `blur` | 1–25, the strength |
| `fade` | `[top, start, bottom, end]`, each 0–1: how far each side fades to nothing |
| `mask` | a file of the theme: its alpha, stretched over the node, cuts the picture, and its colour multiplies it (white changes nothing, grey darkens) |

They need a picture (a file, `item.picture`, `show.picture` or `item.banner`) in every `src` the node can have; an icon
is refused.

`item.icon` and `show.icon` take the node's colour like an icon. An icon fits its node whole, and most are square; the mark of an app whose logo is a word is three times as wide as high, so a node wider than high shows it wider. With `"color": "none"` on an apps, cards or show-list item the node draws the user's own picture for the app, then the icon pack's, then the app's icon, in its own colours, also when the icon style is set to greyscale. It does not apply to inputs and controls. Pictures with `blur`, `fade` or `mask` stay in full colour.

Live pictures that are narrower than the screen are decoded as RGB_565 (16 bits a pixel), unless they are baked.

### 13.3 Colours

`color` and `track`: `ink` (white or near-black, whichever reads on the wallpaper behind it), `onInk` (its opposite, for
text on an ink shape), `onGlass` (Plume's text colour on its tiles), `accent` (the strongest colour of the show's picture,
in an apps item the app's colour, made to read at 3:1 on a dark ground, or on a pale one where the ink is dark; ink when
there is none; a `progress` with a `track` of its own keeps it at 3:1 on that track where the ground allows, else as light as white can, and a see-through pale track lies on dark, a see-through dark one on pale), `none` (an image only: the picture's own colours, or for `item.icon` and `show.icon` the app's icon in its own colours),
`#RRGGBB`, `#AARRGGBB`. `fill`: any of these except `none`, `glass` (Plume's tile surface: it follows the user's Glass
setting, and is a solid card when that is off), or an array of 2–3 hex colours from top to bottom.

### 13.4 The apps item

`apps` takes `item`, the author's look of one app: one node, usually a `use`. `item` is refused with `iconSize`. Inside
it the live values `item.name`, `item.icon` and `item.banner` (missing when the app has none) are available. Without
`item` the component is as before.

An item without a `width` is as wide as a tile of the apps row, grid or column, and without a `height` as high as what is
in it. The row or list owns the place of an item's outermost node: it lifts that node with focus. So a fixed `scale`, `x` or `y`
there is lost, unless a `when` of the item tests `focused`. Put it on a child instead.

### 13.5 The cards item

`cards` takes `item`, the author's look of one show, by the same rules. The show is the control and OK opens it. Its live
values are `item.name` (the title), `item.episode`, `item.left` (time left), `item.started` true / false (progress above
zero), `item.progress` (0–1, missing when there is none), `item.picture` and `item.icon` (the app's mark). The item of a `shows` list has the same ones.

### 13.6 Defaults

| Key | Default |
|---|---|
| `text.size` | 15 |
| `text.face` | normal |
| `text.spacing` | 0 |
| `text.color` | ink |
| `text.lines` | 1 |
| `text.align` | start |
| `text.fit` | ellipsis |
| `image.crop` | fill |
| `image.color` | ink for icons, none for pictures |
| `image.radius` | style `tileRadius` for pictures, 0 for icons |
| `shape.fill` | glass |
| `shape.radius` | style `tileRadius` |
| `shape.shadow` | 0 |
| `progress.shape` | bar |
| `progress.thickness` | 4 |
| `progress.color` | ink |
| `progress.track` | color at 25% |
| `list.items` | row |
| `list.gap` | 0 |
| `visible` | true |
| `alpha`, `scale` | 1 |
| `x`, `y` | 0 |
| `clip` | nothing cut |
| `motion.duration` | style `focus.duration` |
| `motion.ease` | out |
| `motion.delay` | 0 |
| `exit` | the same as `enter` |
| `cards.items` | row |
| `loop`, `paged`, `all`, `behindWallpaper` | false |
| `maxRows` | `all` |

The values of the parts are those of `Defaults` in `theme/Values.kt`.

## 14. Live values

In `text`, `label`, `src` and `value`, as `{name}`:

| Group | Names |
|---|---|
| clock | `clock.time`, `clock.date` (the user's formats), `clock.hour1`, `clock.hour2`, `clock.minute1`, `clock.minute2` (one digit each; `hour1` is missing at 9:41 in 12-hour) |
| weather | `weather.temp`, `weather.text`, `weather.icon` (missing when weather is off or unknown) |
| timer | `timer.left` (missing without a timer), `timer.progress` (share gone, 0–1; missing without a timer), `timer.running` true / false, `timer.state` (`none`, `running`, `paused`, `done`) |
| media (need the `cue` component) | `media.title`, `media.artist` (missing without music), `media.state` (`none`, `playing`, `paused`), `media.cover` (a live picture of the cover; missing without art), `media.progress` (share played, 0–1; missing without a length) |
| network | `network.connected` true / false, `network.icon` |
| lists | `apps.count` (the apps that are drawn), `apps.selected`, `inputs.count`, `inputs.selected`, `inputs.names` (the inputs that are on, also ones a theme hides from its list, with commas; missing without one), `controls.count`, `controls.selected` (selected counts from 1; missing before the first focus or while that item is hidden; items a theme hides count in none of them, nor in `empty`, except in layers, where all count), `apps.row` (from 0: the row on show of `paged` apps, or in a grid the row of the last app) |
| shows (need the `cards` component) | about the selected show: `show.name`, `show.episode`, `show.left`, `show.progress` (0–1), `show.picture`, `show.icon`; `shows.count`, `shows.selected`, `lists.count`, `lists.selected` (the user's show lists) |
| top bar | `topBar.focused` (the key of the icon that has focus, as in `order`; `none` when none has, or under a dialog), `topBar.name` (its name in the user's language; missing when none has focus) |
| Cue | `cue.state`: `none` (not on screen), `rest`, `alert` (it shows something new by itself, for a moment), `open` (selected) |
| hold menu | `menu.open` true / false: a hold menu or another small menu is open |
| Plume settings | `settings.area`: `none` (closed, or while a wallpaper is previewed), or what the focused setting changes: `all`, `clock`, `apps`, `shows`, `other` (no part of Home) |
| item (inside an `item` only) | `item.name`, `item.icon`; for apps `item.banner`; for shows `item.episode`, `item.left`, `item.started` true / false, `item.progress`, `item.picture` |

A node whose live value is missing is gone and takes no space. Pictures go only in `src`; text only in `text` and
`label`; a number only in `value`. A tick or an update changes the text of the view that shows it without a layout pass
when the new text keeps the same measured width, as tnum clock and timer digits do; width-changing updates still lay out.

## 15. Conditions

```json
"when": [ { "if": { "focused": true }, "set": { "fill": "ink" } } ]
```

- At most 16 entries per node; `if` has 1–4 tests, all must hold; later entries win.
- A test name is a state, an engine state, or a live text value (`timer.running`, `inputs.count`). A value is a string or
  a boolean (for `place` also a number); a state's value must be one of its values.
- Engine states: `focused` (this node's control has focus: the node itself or the nearest control or item above it),
  `selected` (this item is the one its list enters on), `empty` (on a `list`: its source has no items), `dark`, `glass`
  (`off`, `frosted`, `clear`), `place` (inside an item of `layers`: its place, a whole number −8..8 or a string of one),
  `panel` (the name of the open panel, or `none`). `focused` and `selected` never hide the control or item that has focus; they can hide
  what is inside it.

| The tests in `if` are | When it is decided | `set` may hold |
|---|---|---|
| only settings | while the file is read | any key of the node, sizes too, except `id`, `use`, `type`, `component`, `children`, `item`, `lock`, `when`, `params` |
| settings and other tests | the settings while reading (a false one drops the entry), the rest on the built view | the live keys below |
| anything else (plain state, engine state, live value) | on the built view | `text`, `src`, `value`, `color`, `fill`, `visible`, `alpha`, `scale`, `x`, `y`, `clip`, each only where the node type has it |

A node that is `visible: false` after reading, with no live entry that sets `visible`, is left out of the tree
completely. So a setting can swap whole parts, components too; a left-out component does not count as placed.
A node that has a live entry that sets `visible` is built and shown or hidden.

## 16. Actions

`openAllApps`, `openRecentApps`, `openInputs`, `openTimer`, `openNetwork`, `openPlumeSettings`, `openTvSettings`,
`startScreensaver`, `openPower` (the TV's power menu, or an offer to turn on the Home button; it opens from the pressed control, so a theme with no top bar can use it), `nextShowList` (needs the `cards` component), `set:<state>=<value>`, `next:<state>` (the next value,
round to the first), `open:<panel>` and `close` (§20). `openInputs` is usable only with inputs and `nextShowList` only with the `cards` component.
`startTimer:<minutes>` (1–600), `addTimer:<minutes>` (1–60), `toggleTimer` (pauses a running timer, resumes a paused one,
else does nothing), `stopTimer`, `customTimer` (Plume's page for a timer of any length), `toggleMedia` (pauses or plays
the music), `previousMedia` and `nextMedia` (skip the song) are for a node's `action` only; a control list does not take
them. The music actions do nothing without music. The `media.` values and actions work only in a theme that places `cue`:
the cue component follows the music, and its Music setting and idle time decide when music shows.
A `set` or `next` on a setting saves it and builds Home again on the same screen, with focus where it was; on a plain state it updates the views.

## 17. The samples

Themes in `app/src/debug/assets/themes/`, in debug builds only. They are examples: JSON and a few pictures.

- **`board`** has `apps`, `cue` and a column of controls, no cards. The apps are a grid with the author's own item (an icon
  in a glass square, its name under it, the banner when the setting asks for it and the app has one). The controls are
  five uses of one component (`control`). The settings are tile size, controls side, app names and app pictures; the
  clock is a text, the network icon a control.
- **`desk`** has no `apps`, `cards`, `topBar` or `cue`. A large clock, a timer card with a progress ring that shows
  the time left while it runs, a `list` of inputs (with a text when there are none), a `list` of controls, and a note
  card that `next:note` switches between the weather and the network. The settings are clock size and alignment.
  Strings in English, French and Arabic. `felt.webp` is a texture used inside the note card.
- **`atlas`** has layered shows on a diagonal, a panel, masked and blurred pictures, paged apps and a cut-out in front of the clock (§18, §19, §20).
- **`harbor`** has a sidebar of five controls that expands while one of them has focus (one is `openPower`), two pages side by side that slide by `x` (a state that follows focus, §11), large layered show cards with a sharp and a blurred picture, a two-size title, the app's own icon and a progress bar, and a row of apps. It is made for 960 x 540 dp and works at 1280 x 720 dp.

One small component, as in `board`:

```json
"control": {
  "params": ["icon", "label", "action"],
  "type": "stack", "width": 200, "height": 48, "action": "{param.action}", "label": "{param.label}",
  "children": [
    { "type": "shape", "width": "fill", "height": "fill", "radius": 14, "fill": "glass",
      "when": [ { "if": { "focused": true }, "set": { "fill": "ink" } } ] },
    { "type": "row", "width": "fill", "height": "fill", "gap": 12, "padding": [0, 14, 0, 14], "children": [
      { "type": "image", "src": "icon:{param.icon}", "width": 24, "height": 24, "gravity": "center_vertical",
        "color": "onGlass", "when": [ { "if": { "focused": true }, "set": { "color": "onInk" } } ] },
      { "type": "text", "text": "{param.label}", "size": 16, "face": "medium", "weight": 1, "gravity": "center_vertical",
        "color": "onGlass", "when": [ { "if": { "focused": true }, "set": { "color": "onInk" } } ] } ] }
  ]
}
```

What there is not: no motion that runs by itself or repeats, no glass or blur of what is behind a node other than
Plume's glass, no component in an item or a panel. Do not use a gradient or a dark layer over the wallpaper; text and glass adapt to it.

## 18. Motion

```json
"motions": { "soft": { "spring": 14 }, "slow": { "duration": 400, "ease": "inOut", "delay": 60 } }
```
used as `"motion": "soft"`, or written out on the node: `"motion": { "duration": 200 }`.

| Key | Value | Default |
|---|---|---|
| `duration` | ms 0–2000 | style `focus.duration` |
| `ease` | `linear`, `in`, `out`, `inOut` or a curve `[x1, y1, x2, y2]` (x 0–1, y −1..2) | `out` |
| `delay` | ms 0–2000 | 0 |
| `spring` | 2–40: how fast it settles, in about 6 / `spring` seconds. It never swings past its end. Not with `duration` or `ease` | none |

- `motion` goes on parts, rows, columns and stacks. On a `list` or `cards` with `items: "layers"` it moves the items.
- What moves: `alpha`, `scale`, `x`, `y` and `clip`. With a `motion` of its own a node also moves between plain colours
  (`color`, `fill`) and fades from one picture to the next. Text changes at once.
- Without `motion`, a change of the first five by focus or a state takes the style's focus time.
- The first build, a rebuild, a restyle and a change while Home is hidden are at once. With animations off in Android,
  or App animations off in Plume settings, everything is.
- A change during a motion starts from where the node is; a spring keeps its speed.
- A D-pad move uses the box a view has when its motion is done (§7).

`enter` and `exit` are the look a node comes from and goes to:

```json
{ "type": "text", "text": "{timer.left}", "enter": { "alpha": 0, "y": 12 }, "exit": { "alpha": 0 } }
```

- Each holds at least one of `alpha`, `scale`, `x`, `y`, `clip`, laid over the node's own look. When the node becomes
  visible it starts there and moves to its look; when it hides it moves there and is gone. Without `exit`, `enter` serves both
  ways; with neither it comes and goes at once.
- Refused on an item's outermost node, a spacer and a component.
- A node on its way out takes no focus.

## 19. Layers

`items: "layers"`, on `cards` or a `list`, puts the items over each other, each by its place: 0 is the selected one, 1 the
next, −1 the one before. Left and Right step. On `cards`, `axis: "vertical"` steps with Up and Down instead: Down goes to
the next show, following `loop`; Up goes to the previous show. Up on the first show leaves the cards upward, and Down on
the last show without `loop` leaves downward; with no box there, focus stays. Left and Right leave to the boxes.
`axis: "vertical"` is refused with `show: "down"`. Per-channel rows (`rows: "stack"`) and Show row On Down keep the
conventional horizontal axes.

```json
{ "component": "cards", "width": "fill", "height": 260, "items": "layers", "loop": true, "motion": "soft",
  "layers": {
    "-1": { "x": -240, "alpha": 0, "visible": false },
    "1": { "x": 240, "scale": 0.8 },
    "2": { "x": 420, "scale": 0.65, "alpha": 0.5 } },
  "item": { "use": "show" } }
```

- `layers` has 1–9 places from −8 to 8, without a hole between the first, 0 and the last. 0 may be left out: the selected
  item then has its plain look.
- A place takes `x` and `y` (dp from the selected place), `scale`, `alpha`, `clip`, `visible`, and `z` −16..16, the drawing
  order (default: the nearer to 0, the higher).
- `visible: false`: the item only passes through that place on its way in or out. Not on 0.
- An item whose place is not given is not shown. It leaves by the nearest place on its side.
- `loop: true`: the first comes after the last.
- In a loop, an item that changes sides leaves by the outermost place and comes in on the other side as soon as it is out of
  sight. Put that place off the screen, or the item is seen to jump.
- The item needs a `width` and a `height`, in dp or `fill` (the box of the list). Its `gravity` places the selected item
  in the box.
- Inside the item, `when` can test `place`, and its nodes move by their own `motion`.

## 20. Panels

A row, column or stack with `panel: "<name>"` is hidden until the action `open:<name>`; `close` or Back closes it.

```json
{ "type": "stack", "children": [
  { "type": "text", "text": "More", "action": "open:more" },
  { "type": "column", "panel": "more", "gravity": "end", "enter": { "alpha": 0, "x": 40 }, "children": [
    { "type": "text", "text": "Timer", "action": "openTimer" },
    { "type": "text", "text": "Back", "action": "close" } ] } ] }
```

- It is a direct child of a stack, not inside an item, a control or another panel. Names match `id`, are unique, and
  `none` is taken.
- It holds at least one control or a list that takes focus, and no component. `visible` is refused on it; `enter`, `exit` and
  `motion` work.
- Focus stays inside while it is open and goes back where it was when it closes.
- `open:` and a test of `panel` need a panel of that name; it may come later in the file.

## 21. Checking a pack

- `BundledPacksTest` parses every bundled pack; add the new pack's expectations there.
- `SamplePacksTest` runs `ThemeFile.check` on the samples: the file is read once with the start values, once
  for each other value of each setting and once for each other value of each `from` state alone, and the first fault stops it. A theme with settings or `from` states should pass the same call.
- `ThemePartsCheck` (emulator) builds both samples on a real Home, light and dark: the D-pad reaches every control in six
  presses with no dead end, hold OK opens the Plume settings menu on a control, a list item and an app, each setting
  changes the layout and survives a recreate, text changes on a tick without a layout pass, font scale 1.3 and a mirrored
  layout keep every control on screen.
- `EmulatorUiCheck.checkPackNav` checks geometry, reachability within 6 keys, no dead key and the hold-menu
  Settings entry for each bundled non-Classic pack.
- `ThemeFocusCheck` (emulator) builds Harbor: states that follow focus, two nodes that hide each other, the apps built again, rapid keys during a page slide, the two-size title (also at font scale 1.3), `openPower`, the app's own icon in greyscale style, an idle Home, five recreations, and every control reached with no overlap at 960 x 540 dp and 1280 x 720 dp.
- Bundled theme files: Classic stays under 60 KB, the others under 8 KB in total.

# Plume theme format (schema 1)

The author reference for a Plume theme pack. It describes what the parser in
`app/src/main/java/dev/plume/theme/ThemeFile.kt` accepts today. The design reasons are in
`design/theme-engine-v2-plan.md` §4; where this file and the code disagree, the code wins and this file
is the bug.

## 1. Where a theme lives

- One folder per theme: `app/src/main/assets/themes/<id>/theme.json`. Only bundled packs are read.
- The file is UTF-8 JSON, one object, at most 64 KB.
- The `id` inside the file must equal the folder name.
- The user picks a pack in **Plume settings → Style → Themes**, a page with one picture per pack (`themes/<id>/preview.webp`, at most 8 KB; optional, the name shows alone without it). The choice is stored as `theme_pack`.
  A missing or invalid pack falls back to Classic (§8).

## 2. The file

```json
{ "schema": 1, "id": "rail", "name": "Rail", "style": { ... }, "layout": { ... } }
```

| Key | Required | Rule |
|---|---|---|
| `schema` | yes | Integer, must be `1`. A higher number is refused as "needs a newer Plume". |
| `id` | yes | `[a-z][a-zA-Z0-9-]{0,31}`, equal to the folder name |
| `name` | yes | 1–64 characters. Shown in Settings. |
| `layout` | yes | The root node. It must be a container (§3). |
| `style` | no | Look values (§6). Every key is optional. |

Any other key is refused. **Unknown keys are refused everywhere, never dropped**, so a property cannot
silently do nothing. Every refusal names the JSON path, for example `layout.children[2].width`.

Whole-file limits:

| Limit | Value |
|---|---|
| Layout nodes | ≤ 64 |
| Object nesting depth | ≤ 8 |
| Children per container | 1–16 |
| Components | at least one of `apps`, `cards`, `topBar`; at most one instance of each type |
| `show: "down"` | at most one component per theme |
| Duplicate JSON keys | do not use them. Android keeps the last value; the unit tests refuse them. |

## 3. Layout nodes

A node is either a container or spacer (`"type"`) or a component (`"component"`), never both.

| `type` | Android view | Children |
|---|---|---|
| `row` | horizontal `LinearLayout` | 1–16 |
| `column` | vertical `LinearLayout` | 1–16 |
| `stack` | `FrameLayout`; children overlap | 1–16 |
| `spacer` | `View` | none |

### 3.1 Properties on every node

| Property | Values | Default | Notes |
|---|---|---|---|
| `id` | `[a-z][a-zA-Z0-9-]{0,31}` | the component type | Unique in the file. Names the node in focus restore and test traces. |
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
| `apps` | `items` | `row` (default), `column`, `grid` | none | always |
| | `columns` | 1–8, or `"auto"` | none | required with `grid`, refused otherwise |
| | `iconSize` | whole number 32–128 (dp); `column` only | none | `items` = `column` |
| | `rowSize` | `standard`, `large`, `largest` | `row_size` | `items` = `row` or icon-size `column` |
| | `align` | keys of `ROW_ALIGN` | `row_align` | `items` = `row` |
| | `names` | values of App names | `names` | always |
| `cards` | `show` | `always`, `down`, `never` | `row_show` | always |
| | `rows` | `mixed`, `title`, `stack` | `cards_rows` | always |
| | `drop` | `true`, `false` | `row_drop` | parent is `row` or `column` |
| | `title` | `true`, `false` | none | always |
| | `view` | `row` (default), `carousel` | none (theme-only: no pref, not lockable) | always |
| `cue` | none | | | parent must be a `stack` |

Components take no `padding` and no `children`.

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
  - A locked property's Settings row is hidden.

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

`titleGap` is the visible space from the Continue watching title to its cards, not the gap between tiles.

`lift` is how much a focused icon tile grows. Banners grow 1.5 times as much and Continue watching cards 1.25 times
(Classic's 1.08 gives 1.12 and 1.1), so `1.0` means nothing grows. Growth always stops short of the gap, so a focused
tile never covers its neighbour. `rise` is how far a focused standard tile moves up; taller tiles and cards move up
in proportion, and `0` means nothing rises. `duration` also times the fades that follow focus (row and card titles).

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

## 8. Settings access and recovery

No component is mandatory beyond §2's "one of `apps`, `cards`, `topBar`", so the engine keeps Settings
reachable:

1. Hold **OK** on any app tile or card: the last hold-menu item is **Plume settings**.
2. With nothing on Home to focus, **OK** opens Plume settings.
3. The Settings panel is not part of a theme. Its Themes row returns to Classic.
4. A pack that fails to parse or build falls back to Classic in the same start. Two consecutive deaths
   while a non-Classic pack builds store Classic and show a toast. Classic itself is not guarded.

The top bar always keeps its Plume icon, so the three bundled packs never reach rule 2; it exists for
packs without a `topBar`.

## 9. The bundled packs

These are the shipped files. They are the working examples of everything above.

### `classic`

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

No style, no defaults, no locks: every Settings row behaves as before themes existed.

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

## 10. Checking a pack

- `BundledPacksTest` parses every bundled pack; add the new pack's expectations there.
- `EmulatorUiCheck.checkPackNav` checks geometry, reachability within 6 keys, no dead key and the hold-menu
  Settings entry for each bundled non-Classic pack.
- Bundled assets stay under 8 KB in total.

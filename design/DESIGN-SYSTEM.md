# Plume TV Design System

Status: active design standard, 2026-12-15.
Companion documents: [COMPONENTS.md](COMPONENTS.md) and
[theme-format.md](theme-format.md).

This defines Plume's standards for Home, themes, components, and shared TV
surfaces. The parser contract stays in `design/theme-format.md`.

**Rule labels:** **Mandatory** = usability/engine invariant; breaking it is not
Plume-compliant. Some mandatory rules are enforced by current code/tests; others
are review rules, with gaps listed in [COMPONENTS.md](COMPONENTS.md).
**Recommended** = default choice; themes can depart with clear intent.
**Official reference** = Google Android TV or Apple tvOS guidance; it informs
Plume but is not copied as visual law.

Android TV and Apple tvOS are references, not templates. Plume keeps its own
calm, wallpaper-led, lightweight identity.

## 1. Design principles and visual identity

| Principle | Meaning in Plume |
|---|---|
| **Calm by default** | One Home with apps, Continue Watching, and Cue. No ads, sponsored rows, feeds, or autoplay. One primary action per surface. |
| **Wallpaper is part of the UI** | Wallpaper is full-bleed and not darkened by a global fade. Text and glass adapt to the picture. Controls stay readable over bright, dark, and busy scenes. |
| **Focus is the main input** | One focused item. Focus is obvious from across the room via lift, rise, light/rim, or alpha—not colour alone. D-pad movement is predictable. |
| **Consistent, not uniform** | The engine owns safe framing, focus clearance, scrolling, and navigation. Themes own layout, density, shape, type scale, and focus feel within the ranges below. |
| **Lean by design** | Native Views, no new third-party libraries, cached bitmaps, local-first content. Motion uses transform/alpha/colour only; no per-frame layout, blur, or shadow work. |
| **Quiet motion** | Motion explains focus or state change. It is short, interruptible, and respects animation settings. No decorative loops or motion-only information. |

A distinctive theme can change layout pattern, density, gaps, corners, type
sizes, clock face, focus lift/rise/duration, and wallpaper behaviour. It cannot
remove focus visibility, safe framing, readable text, reachable controls, or
working Back navigation.

## 2. Reference canvas and resolution independence

| Item | Standard |
|---|---|
| Design canvas | **960 × 540 dp**, 16:9 (Android TV MDPI; 1 px = 1 dp at MDPI) |
| Common TV mapping | 1920×1080 px @ 320 dpi = 1280×720 px @ 213 dpi = 960×540 dp |
| Wide box | 1920×1080 px @ 240 dpi = 1280×720 dp; components must refit from actual box |
| Mockup export | 1920×1080 PNG (2× reference) or larger 16:9 |
| Units | **dp** for layout, **sp** for text; no raw px/percentages in themes |
| Layout source | Component's measured box; never assume screen width |

**Mandatory:** layouts use dp/sp and refit from their own box; full-bleed
backgrounds can reach every edge, but content/focus stays inside the viewport;
validate both **960×540 dp** and **1280×720 dp** boxes; no density-specific
theme variants or global scale factors.

**Recommended:** design at 960×540 dp; target 1080p or higher assets; use vector
or 2× bitmaps; test 720p, 1080p, and 4K on a TV.

## 3. Safe areas and screen margins

Official Android TV gives two 5% title-safe figures: **48 dp sides / 27 dp
top-bottom** and **58 dp sides / 28 dp top-bottom**. Treat 58/28 as the safer
reference and 48/27 as the minimum reference
([Android TV layouts](https://developer.android.com/design/ui/tv/guides/styles/layouts)).
Apple tvOS uses 80 pt sides / 60 pt top-bottom; that is a cross-check, not an
Android dp value ([Apple layout](https://developer.apple.com/design/human-interface-guidelines/layout)).

| Area | Recommended at 960×540 | Mandatory invariant | Current examples |
|---|---|---|---|
| Content frame | 48–58 dp sides; 27–28 dp top; 28–32 dp bottom | Root padding ≥24 dp all sides | Classic `[27,48,32,48]`; Rail `[24,28,28,28]`; Wall `[24,40,24,40]` (order top, start, bottom, end) |
| Focus side room | Reserve 16 dp | Focus reach ≤ `min(0.6 × gridGap, 16 dp)` per side | Horizontal rows; vertical apps |
| Focus top room | Reserve 24 dp; cards also respect `titleGap` | Focus top reach ≤ room; cards stay below row title | `BLEED_TOP = 24 dp` |
| Background | Full-bleed | Full-bleed; never pad/clip wallpaper to content frame | Wallpaper, glass |
| Text/controls | Inside content frame | Never cut off at screen edge; no unreachable control | All components |

Rail and Wall use compact 24–40 dp margins and are valid because focused items
stay inside their clip and the viewport. New themes can use compact margins for
a distinctive layout if validation shows the same clearance.

## 4. Layout grids and alignment

Official Android TV reference grid: **12 columns × 52 dp, 20 dp gutters,
58 dp side margins, 4 dp vertical rhythm**, 844 dp usable width
(`12×52 + 11×20 + 2×58 = 960`). Published card widths for 1–5 across are 844,
412, 268, 196, and 124 dp
([layouts](https://developer.android.com/design/ui/tv/guides/styles/layouts),
[cards](https://developer.android.com/design/ui/tv/guides/components/cards)).
The runtime gutter is `style.space.gridGap` (0–32 dp, default 16); 20 dp is the
recommended reference value when a theme has no stronger reason.

Plume primitives: `row`, `column`, `stack`, `spacer`; root must be a container;
max 64 nodes, depth 8, 16 children per container. `fill` is refused on a
row/column main axis (use `weight` 1–100). Main-axis gravity is refused; use
weights/spacers. A scroller needs a bounded scroll box.

**Mandatory:** rows/cards fill their run exactly (spread whole-pixel
remainders among first items; ≤1 px difference; no next-item sliver); capped
column/grid tiles never stretch (cap at Largest tile; spare space stays after);
scrollers have bounded boxes; section titles align with their first item; a
row that overflows starts at start so all items stay reachable.

**Recommended:** use the 12-column / 20 dp reference for new themes; start-align
most TV content, centre only short headers/Cue/single short row; use 4–8 tile
columns or a sidebar derived from content and available space (§9); keep related
items on one content edge.

## 5. Spacing scale

Use a 4 dp primary rhythm. Existing internals also use 2, 6, 10, 14, and 20 dp
optical steps; new tokens prefer the main scale.

| Step | Typical use | Mapping / examples |
|---:|---|---|
| **2 dp** | Optical/hairline | Date row gap, meta top padding, pill radius |
| **4 dp** | Base rhythm | Focus rise default; grid vertical rhythm; label gaps |
| **8 dp** | Compact grouping | Top-bar icon gap; Cue gaps; detail spacing |
| **12 dp** | Tight grouping | Rail `gridGap`; compact card gap |
| **16 dp** | Default grouping | Classic `gridGap` / `titleGap`; side bleed |
| **20 dp** | Reference gutter | Android TV grid; valid `gridGap` |
| **24 dp** | Section / focus room | Top bleed; compact root margin |
| **32 dp** | Large section | Max container `gap` |
| **40–48 dp** | Screen margin / panel | Classic side 48; Wall/Settings 40; Settings top 28 |
| **64 dp** | Max container gap | `gap` maximum |

**Mandatory:** use `gridGap` for tile/card gaps and `titleGap` for the visible
row-title→cards gap; focus growth must clear the same gap; use container `gap`
(0–64 dp) between component boxes so hidden children leave no double gap; never
cover a neighbour—with `gridGap:0`, focus lift growth is effectively disabled;
`titleGap` must hold the card focus rise.

**Recommended:** `gridGap` 12–20 dp (Classic 16, Rail 12, Wall 14);
`titleGap` 12–24 dp; container `gap` 16–32 dp; root side padding 28–58 dp;
compact themes 24–40 dp only with a verified focus path.

## 6. Typography hierarchy

Android TV defaults to Roboto and readable, substantial weights; viewers sit
about 3 m away
([Android TV typography](https://developer.android.com/design/ui/tv/guides/styles/typography)).
Apple tvOS defaults to 29 pt body with 23 pt minimum; points are not Android sp
([Apple typography](https://developer.apple.com/design/human-interface-guidelines/typography)).
Plume calibrates from existing components and the 960×540 dp canvas.

| Role | Size | Weight / face | Current use |
|---|---|---|---|
| Clock time | **38, 48, or 60 sp** (default 48) | `light`, `bold`, `serif` | Classic 48; Rail/Wall 38 |
| Clock meta | **13–15 sp** (style range 8–48) | Regular; featured alpha 0.7 | Date/weather 15 default; Rail date 13 |
| Screen title | **20–24 sp** | Regular/medium | All Apps 20; Settings 24 |
| Row / section title | **13–15 sp** | Medium; optional alpha 0.7 | Continue Watching 14; settings group 13 |
| Card title / meta | **14 sp / 12 sp** | Meta alpha 0.8 | Source mark 12 dp |
| Tile label | **12–13 sp** | Regular/medium, centred | `tileLabelSize` default 13; Rail/Wall 12 |
| Control / menu / settings | **15–16 sp** title; 13–15 sp value; 12–14 sp helper | Regular/medium | Settings 16/15/13; menu 15; Cue 13 |
| Cue | **13 sp** base; **16 sp** open title; 12 sp times | Medium title | Sports open title 22 |

**Mandatory:** meaningful text ≥**12 sp** (Plume guardrail, not an Android TV
prose minimum); light weight only for large display text (clock time); single
line titles/labels ellipsize, not hard-clip; long focused tile/card labels can
marquee/fit only while focused and visible; meet §13 contrast; remain readable
at increased font scale; never make artwork text the sole label.

**Recommended:** keep 3–4 visible roles per screen; clock 38 sp in compact
sidebars, 48 sp in full headers, 60 sp only with room; two lines only for menus,
Cue detail, or settings help (existing max 3); sentence case; one-line button
labels; test font scale 1.2+ (fixed-height labels currently can clip).

## 7. App icons and rectangular banners

Android TV banners are **16:9**, minimum **320×180 px** at xhdpi (ladder
160×90 to 640×360). Launcher icons are **1:1**, adaptive safe zone **72×72**
inside 108×108 ([TV app icon guidelines](https://developer.android.com/design/ui/tv/guides/system/tv-app-icon-guidelines),
[TV quality](https://developer.android.com/docs/quality-guidelines/tv-app-quality)).

| Plume style | Artwork | Shape | Rest → focus |
|---|---|---|---|
| `mono` | Monochrome mark/glyph or bundled brand mark | 1:1 tile | Theme ink; dark mark alpha 0.8→1; focus lift/rise |
| `colour` | App icon or brand-coloured mark | 1:1 tile | Colour mark card; focus lift/rise; dark brightness change |
| `banner` | 16:9 app/uploaded/icon-pack banner, centre-cropped | 16:9 tile | Black overlay alpha 0.3→0; lift = 1.5× icon's growth excess |
| `bannermono` | Same banner, greyscale at rest | 16:9 tile | Greyscale removed, alpha 0.8→1 on focus; same banner lift |

Tile widths (`shareWidth(box, across, gridGap, index)`; heights and examples):

| Row size | Across | Width on Classic 864 dp, gap 16 | Icon height | Banner height |
|---|---:|---|---:|---|
| Standard | 8 | 94 dp | 76 dp | `width × 9/16` |
| Large | 6 | ≈131 dp | `76 × width / standardWidth` | `width × 9/16` |
| Largest | 4 | 204 dp | `76 × width / standardWidth` | `width × 9/16` |

In a row, an icon card gives up height where the clock block above leaves too
little room for its lift; see COMPONENTS.md §4.

Column/grid tiles cap at Largest: `(864 − 3 × gridGap) / 4` dp (204 at gap 16,
207 at gap 12). Grid `columns:"auto"` fits up to 8 columns at the current row
size's tile width. Icon glyph padding: 20/16 dp × row scale, or 26 dp image
height when labelled.

**Mandatory:** keep 1:1 icons square and 16:9 banners at 16:9; never stretch;
centre-crop banners with the subject in the central safe area; no critical tiny
text baked into art; supply ≥320×180 px banners (640×360+ preferred for
Large/Largest); every tile has the app label as `contentDescription`; focus
growth clears the gap/clip; uploaded light art needs a contrasting backing.

**Recommended:** clean text-free banners; one icon style per row except
fallbacks; simple mono glyphs readable at 20–24 dp; adaptive foregrounds with
the symbol inside the central safe zone; no app name baked into icons.

## 8. Media cards and artwork

Android TV card images use 16:9, 1:1, or 2:3 and keep subjects inside safe
areas; text over images needs a scrim
([Android TV cards](https://developer.android.com/design/ui/tv/guides/components/cards)).

| Role | Ratio | Use | Status |
|---|---|---|---|
| Continue Watching poster | **2:1** | Current cards; keeps provider logos baked into 16:9 art | Existing |
| Video / banner still | **16:9** | App banners; future video thumbnails | Existing for banners |
| Poster / key art | **2:3** | Future library/collections | Proposal |
| Channel / avatar / icon | **1:1** | Future channels/profiles; icon role | Existing icon role |

Current Continue Watching anatomy: across =
`fitAcross(boxWidth, 180 dp, gridGap, 4)` (1–4; narrow boxes get fewer, bigger
cards); width = `shareWidth(...)` (exact fill, ≤1 px spread); poster height =
base width / 2 (2:1, centre-crop); 3 dp progress bar 8 dp below poster
(invisible bar still reserves height); 14 sp single-line title 6 dp below
progress (marquee while focused); 12 sp meta 2 dp below title, alpha 0.8, 12 dp
source mark + 6 dp gap. Reference at 960×540 dp: Classic 4×204 dp (poster 102),
Rail 3×≈193 dp (poster ≈96), Wall 4×210/209 dp (poster ≈104). Official four-up
reference is 196 dp on 844 dp content with 20 dp gutters.

**Mandatory:** one aspect ratio per card type, one size per run, centre-crop
only; text below poster (progress is the only current poster overlay); reserve
progress height; ellipsize/marquee text; focus clears gap and row title; loading
card reserves final size (no layout jump).

**Recommended:** export art at ≥2× final pixels and supply 16:9 source for 2:1
crop; use 2:3 only for a separate poster/library card; keep meta to title,
source/episode, time left; use quiet placeholder surface and ~220 ms fade, not a
blocking spinner.

## 9. Sidebars, docks and navigation

Android TV has no TV dock spec. Its navigation drawer reference: 56 dp collapsed
/ 256 dp expanded, 3–7 destinations (usage says 5–6), icons required, labels
truncated, 48 dp one-line items ([navigation drawer](https://developer.android.com/design/ui/tv/guides/components/navigation-drawer)).
TV navigation guidance prefers navigation left/right or top, keeps content
height, one focus scheme, and every control D-pad reachable
([navigation on TV](https://developer.android.com/design/ui/tv/guides/foundations/navigation-on-tv)).

Plume has no dedicated sidebar/dock component; a sidebar is a layout
composition. Existing patterns:

| Pattern | Theme structure | Alignment / overlay note |
|---|---|---|
| Header + rows (Classic) | Header stack (clock weight 1 + topBar), spacer, apps row, cards | Shared horizontal content edges |
| Fixed sidebar (Rail) | Row: fixed left column (clock + vertical apps); right column `weight:1` (topBar/Cue, spacer, cards) | Width is derived below |
| Grid wall (Wall) | Stack: full column (header + apps grid); bottom cards overlay `show:"down"` | Lock `show`; apps scroll adds bottom padding while overlay is shown |
| Top bar | Utility icons in header | Max 5 shown; `plume` always present; first icon Left reaches Cue |
| Future dock/side rail | Not built | Must define focus entry/exit, max items, overflow, content safe area |

### Sidebar width is content-driven

A sidebar width is a result, not a fixed step. **280–320 dp is an example
range, not a rule.** Rail uses 300 dp; another theme can be narrower or wider if
the derivation below holds.

**Mandatory constraints**

- Derive sidebar width from its content, spacing, focus clearance, and the
  available space left for the main content. Do not pick a width first and
  squeeze the main content afterward.
- Express sidebar width as a dp value and give the remaining content `weight`.
  The schema has no breakpoint keys, so components inside refit from the
  changed box.
- Focused items must clear adjacent content. For side clearance
  `F = min(0.6 × gridGap, 16 dp)`, keep the widest focusable sidebar item at
  least `F` away from the next component. Use trailing sidebar padding or the
  parent row `gap`; do not count the same space twice. Root padding (≥24 dp)
  covers the leading side.
- The main content box must remain bounded and usable: its scroller must fit at
  least one card/item without clipping, and every visible control must still
  pass D-pad reachability and focus restore.
- If Cue is placed inside the sidebar, allow for its 300 dp minimum open width
  or move Cue to the main column.

**Design preferences**

- For a 960×540 sidebar layout, target 3 cards at ≥180 dp in the main column;
  target up to 4 cards when the box has room (for example 1280×720 dp). One card
  is the mandatory minimum; 3–4 is the comfort target.
- Choose the sidebar content width from the clock, apps, and optional top bar:
  clock block width (measured or bounded by the sidebar so text ellipsizes);
  apps column inner width `Wa` (its cell), where tile width is
  `min(Wa, (864 − 3 × gridGap) / 4)` and spare width stays after the tiles;
  top bar width `count × 36 + (count − 1) × 8` (five icons = 212 dp). Narrower
  sidebar means smaller tiles; wider than the cap only adds spare space.
- Use a stable navigation region (left/top), 3–6 future sidebar destinations,
  no mixed icon-only/text-only items, reading-order focus, and the top-bar/hit
  target preferences in §14.

### Width check

Let `V` be the viewport width, `P` root side padding, `Ws` sidebar outer width,
`Wc` the widest focusable sidebar item (apps/top bar; clock text is bounded by
the sidebar and ellipsizes), `G` the parent row `gap`, `g` the `gridGap`, and
`N` the preferred card count in the main column:

```text
F = min(0.6 × g, 16 dp)                    focus clearance per side
Ws - columnStartPadding - Wc + G >= F      clearance to main content
Wmain = V - Pstart - Pend - Ws - G         available main width
Wmain >= N × 180 + (N - 1) × g             preferred N cards at 180 dp minimum
```

With recommended parent gap `G = 16–32 dp`, clearance is automatic because
`F ≤ 16 dp`; if `G` is smaller (for example Rail has no parent gap), the
sidebar's spare width must cover the difference: `Ws - Wc + G >= F`. A sidebar
can be narrower than the example range when its content and clock fit; it can
be wider only while the main-column check passes.

Worked checks for a 960×540 box with recommended parent gap `G = 16 dp` and the
3-card preference at ≥180 dp
(`Ws_max = 960 - 2 × rootSide - 16 - (3×180 + 2×g)`):

| Root side padding | `g = 12 dp` | `g = 16 dp` | `g = 20 dp` |
|---:|---:|---:|---:|
| 28 dp (Rail compact) | 324 | 316 | 308 |
| 40 dp | 300 | 292 | 284 |
| 48 dp | 284 | 276 | 268 |

Reading: the 300 dp example fits 3 cards at all gaps with 28 dp root sides and
only at `g = 12` with 40 dp sides; with 48 dp sides it misses the 3-card
preference at every recommended gap. The 320 dp example fits only at `g = 12`
with 28 dp sides. With 48 dp sides, even a 280 dp sidebar misses the 3-card
preference at `g = 16/20` (maximum 276/268 dp); derive a narrower sidebar or
accept 2 cards.

Example (Rail): root sides 28 dp, no parent gap, `Ws = 300 dp`, `g = 12 dp`.
Main width `960 - 56 - 300 = 604 dp`; 3 cards at 180 dp need 564 dp, so 300 dp
works. The widest expected app tile is the Largest cap, 207 dp; spare
`300 - 207 = 93 dp` clears `F = 7.2 dp`. The clock wraps within 300 dp and long
lines ellipsize. At 1280×720 dp the same sidebar leaves 924 dp, enough for 4
cards (minimum 756 dp at gap 12). Rail's 300 dp is one worked example; the
formula and table give the width for each theme.

### D-pad flow

Existing `HomeNav.kt:63-93` rules: 1) focused component moves inside itself;
2) Up from a revealed stack overlay returns to origin and hides it; 3) nearest
component box in the pressed direction gets focus; 4) Down with a hidden stack
overlay reveals it; 5) component edge rule (top-bar Left
reaches Cue) or focus stays. Themes cannot write focus rules; placement, order,
and visibility change the geometry. Remote, focus, Back, and accessibility
requirements are in §14.

Each theme walkthrough must cover initial focus, every component/item end,
Down/Up reveal, Cue, hold menus, and Back.

## 10. Component sizing and overflow

Components size from their parent box; full contracts are in
[COMPONENTS.md](COMPONENTS.md).

| Component | Width source | Height / count | Overflow |
|---|---|---|---|
| `apps` row | Box / 8, 6, or 4 across | 76 dp × row scale; banner 16:9 | Snap-scroll; focus stops at both ends; labels ellipsize/marquee |
| `apps` column | Box, capped at Largest tile | 76 dp; labels reserve height | Vertical scroll; clip reaches block room/screen edge, stops at gaps/hints |
| `apps` grid | Box / columns (1–8 or auto), capped | 76 dp rows + gap | Vertical scroll; spare space after capped run |
| `cards` | Box / `fitAcross(box,180,gap,4)` | Poster 2:1 + progress + text | Snap-scroll; fewer when narrow; empty held or GONE |
| `topBar` | Wrap | 36 dp icons; max 5 | Hidden skipped; edit tray handles overflow |
| `clock` | Wrap / weighted share | Content wrap | Date/featured ellipsize; no focus |
| `cue` | Rest wrap; open 300–400 dp | Wrap height; hangs over rows | Text ellipsizes; opens below bar if cramped |
| Containers | wrap/fill/dp/weight | `gap` 0–64 dp | No clipping; stack overlap is theme responsibility |

**Mandatory:** no silent clipping—use end ellipsis, focus marquee/fitting, or
wrapping where supported; focused item and clip stay fully visible; no
next-item sliver at rest; disappearing components leave no double gap/dead
focus; never put an unbounded component in a stack and assume the engine
constrains it.

## 11. Focus states and clearance

Android TV focus uses scale **1.025×, 1.05×, or 1.1×**, glow elevation **2–32 dp**,
and one consistent focused element
([focus system](https://developer.android.com/design/ui/tv/guides/styles/focus-system)).
Apple tvOS defines up to five states (unfocused, focused, highlighted,
selected/activated, unavailable) and uses scale/elevation/light, not colour
alone ([focus and selection](https://developer.apple.com/design/human-interface-guidelines/focus-and-selection)).
Plume uses themed scale/rise plus glass/card rim, sheen, brightness, and shadow.

| State | Existing Plume treatment | Requirement |
|---|---|---|
| Rest | Card/glass surface, optional dim banner/icon, no lift | Visible but quiet |
| Focused | Scale lift, optional rise, brighter rim/sheen/glass, 14 dp `translationZ`, themed duration | Obvious at TV distance; never clipped/covered |
| Pressed / selected | Click/launch; source/selection states vary | Immediate feedback; not colour-only |
| Disabled/unavailable | Often omitted; lower alpha where supported | Not focusable; explain when usable |
| Hidden/empty | GONE/INVISIBLE or skipped | No dead focus stop |

Focus tokens: `style.focus.lift` 1.0–1.25 (default 1.08; banners
`1+(lift−1)×1.5`; cards `1+(lift−1)×1.25`; 1.0 = no growth);
`style.focus.rise` 0–16 dp (default 4; Classic rise `max(6% height,4 dp)` scaled
by `rise/4`; 0 = none); `style.focus.duration` 0–500 ms (default 160; also
title fades). Classic = icon 1.08/banner 1.12/card 1.10, rise 4; Rail 1.06,
rise 3; Wall 1.10, rise 2; duration 160 for all.

Clearance for rest size `w×h`, growth `grow`, gap `gap`:
- Side reach = `w×(grow−1)/2` ≤ `min(0.6×gap, 16 dp)`.
- Top reach = `h×(grow−1)/2 + rise` ≤ 24 dp or room above (cards use
  `titleGap`).
- `gridGap:0` makes side cap zero (tiles do not grow).

**Mandatory:** one focus; visible, never clipped/covered; at least two cues
(e.g. scale + rim/sheen or rise + brightness) and visible on bright/dark/busy
wallpapers; clear neighbours/titles; never silently lower lift—fix layout/gap/
lift/rise; restore focus after rebuild/theme change/resize/app or overlay
return; focus lift works after first layout; animate transform/alpha/colour only.

**Recommended:** lift 1.04–1.10, rise 2–4 dp, duration 140–180 ms; gap 12–20 dp
when lift >1.0; one focus language per surface (current top bar 1.15×/160 ms,
settings 140 ms fade, and Cue no-lift are documented exceptions; new components
use shared `style()` tokens where possible).

## 12. Animation duration and easing

Google TV design pages give no normative duration table; Compose for TV
defaults are 300 ms focus, 500 ms unfocus, 120 ms press, 300 ms release with an
ease-in-out curve—framework defaults, not a Plume mandate. Plume values are
shorter.

| Motion | Current Plume value | Recommended | Easing |
|---|---|---|---|
| Focus lift/rise/colour | `style.focus.duration` default 160 ms (0–500) | 120–180; default 160 | `DecelerateInterpolator(1.5f)` |
| Row snap-scroll | 150 ms | 120–180 | Decelerate |
| Row slide/opacity | 250 ms | 200–280 | Decelerate |
| Settings/overlay enter, exit | 200–220; exit 150–180 | 150–250 | Ease-out / path `0.2,0,0,1` |
| Poster/image fade | 220 ms | 180–240 | Fade |
| Card source swap | 320 ms total (110 out, 210 in), 30 ms stagger | 240–360; stagger 20–40 | Out accelerate, in ease-out |
| Cue shape | 70 ms out, 240 ms bounds, 150 ms in | 70–240 | Cubic bezier `0.2,0,0,1` |
| Row return from app | 420 ms after 90 ms delay | 350–450 | Decelerate |
| Wallpaper ink crossfade | 800 ms | Wallpaper/mode change only | Linear crossfade |
| Glass glint | Wait 120 ms, 350 ms band | Optional; never on rapid focus | Ease |

**Mandatory:** animate transform/alpha/colour only (no per-frame layout, blur,
or bitmap baking); cancel/retarget on new keys; respect system animation scale
and Plume animation preference (animations off = immediate end state); no
motion-only essential info, autoplay, or decorative loops; marquee only while
focused/visible and stops off-window; no bounce/overshoot on focus.

**Recommended:** focus is fastest (160 ms default); content/overlay stays under
~320 ms; only app return/wallpaper crossfade is longer; fast start/soft landing
(`DecelerateInterpolator(1.5f)` or `0.2,0,0,1`), linear only for marquee/scroll;
cache glass and keep it subtle; glint waits for focus to rest.

## 13. Wallpaper readability and contrast

Plume never dims the wallpaper by default. Existing mechanisms (`home/Ink.kt`,
`ui/Glass.kt`, `ui/Look.kt`):

- **Adaptive ink:** sample wallpaper behind text/icons; choose near-white or
  near-black from luminance distribution (80th/20th percentiles). White wins
  unless dark has 1.5× better contrast. Add tight shadow (2 dp radius, 1 dp
  offset, ~45% dark / 40% light) only over picture/video wallpaper; none on
  plain wallpaper.
- **Glass:** Off, Frosted (320×180 frost field; evens luminance toward middle;
  saturation +35%; lifts light mode), Clear (sharper lens, minimal tint). Video
  wallpapers fall back to Frosted. Settings scrim `#99000000`; glass panels use
  a stronger wash than tiles.
- **Palette:** dark primary `#F5F5F5`, secondary `#7A7A7A`, ground `#000000`;
  light primary `#111214`, ground `#F3F5F7`; glass supporting text `#CCCCCC`.
  Wallpaper theme derives an accent from wallpaper mean colour.

| Content | Target |
|---|---|
| Normal text ≤17 pt | **4.5:1** against effective background (WCAG AA, cited by Apple HIG) |
| Large text ≥18 pt or bold | **3:1** |
| Focus / essential non-text UI | **3:1** against adjacent colours (Plume target; not a TV-specific platform number) |
| Disabled/secondary text | Still readable; low alpha alone is not enough for essential meaning |

**Mandatory:** readable on worst-case bright, dark, and busy wallpaper and
sampled video frames via adaptive ink+shadow or glass/solid surface; focus
visible over every wallpaper/mode (shape/scale/rim plus brightness/colour); no
global dark fade over wallpaper; no small essential text on Clear glass or raw
busy art without wash/scrim/solid; video wallpaper uses Frosted not Clear;
status/progress not colour-only; localise readability—never darken whole scene
for one label.

**Recommended:** text in quiet regions, centre for artwork; support Off/Frosted/
Clear and test all with light/dark/auto/wallpaper modes; Frosted or solid for
multi-line card text; test bright, dark, and high-frequency busy wallpapers.

## 14. Accessibility and remote navigation

References: [Android TV accessibility](https://developer.android.com/training/tv/accessibility),
[Apple accessibility](https://developer.apple.com/design/human-interface-guidelines/accessibility).

| Area | Requirement | Current status |
|---|---|---|
| D-pad | Initial focus; every visible control reachable; no dead end except declared wrap/edge; one job per direction | Bundled packs checked ≤6 moves; themes cannot write focus rules |
| Focus | One focus; non-colour cue; never clipped/covered | Home yes; top bar/settings/Cue separate treatments |
| Labels | Meaningful `contentDescription` on focusable tile/card/icon; decorative art ignored | Tiles, cards, top-bar icons, Cue have labels |
| Hit target | New focusable controls: **≥48×48 dp** recommended minimum | **Limited**: top bar 36 dp, menu rows 40 dp; settings rows 56/68 dp |
| Text | ≥12 sp; contrast targets; ellipsis/marquee; font-scale adaptation | Fixed-height labels do not fully reflow at large scale |
| Motion | Respect animation settings; no essential motion-only info; no autoplay | Some existing animation hardcoded; check new work |
| Overlays | Background focus blocked; focus moves in; Back closes and restores origin | All Apps/Settings/Cue overlays and hold menus exist |
| Back / Settings | Back returns to previous screen; no exit-confirmation loop; Settings always reachable | Hold OK on app/card or OK with empty Home |
| Locale / RTL | Start/end insets; localized strings; readable in longer languages | Some physical padding remains; test RTL/long locales |
| TalkBack | Parent or child focusable, not both; custom Canvas views expose nodes; D-pad routes through accessibility when active | Basic labels/peek announcement exist |

**Mandatory:** full D-pad walk (initial focus, every component/item end, overlay
reveal/hide, hold OK, Back restore); overlays make background focus inert and
return focus to anchor; every interactive element focusable and labelled;
decorative images ignored; no colour-only information; support text scaling
(test ≥1.2×); never cut essential labels.

**Recommended:** ≥48 dp hit area even with 20–24 dp glyph (enlarge container,
not glyph); short sentence-case action labels, one primary action first, no
wrapped button labels ([Android TV buttons](https://developer.android.com/design/ui/tv/guides/components/buttons));
announce automatic Cue peeks; avoid time-limited choices.

## 15. Empty, loading and hidden states

Android TV design pages define no TV empty/loading component; Apple HIG gives
general loading/feedback principles. Plume defines its own.

| Situation | Current behaviour | Rule |
|---|---|---|
| Apps empty/all hidden | No focusable tile; scroller has no navigation box | Keep another focus target; no fake tiles |
| Cards empty (`always` or `drop`) | Row `GONE`; apps stay put | Collapse cleanly, skip navigation |
| Cards empty (not `always`, no drop) | Row `HELD` with invisible stand-in card; height kept | Hold space only for intentional stability |
| Cards `never` | `INVISIBLE` (holds space) or `GONE` with drop | Skip navigation; keep layout stable if held |
| Cards `down` in stack | Hidden until Down; Up hides and returns to origin | Only one `show:"down"` per theme; lock `show` when layout depends on it |
| Cue empty/disabled | `GONE`; if focused, moves to first shown top-bar icon | No empty pill or dead focus |
| Top bar hidden/no Sources | `GONE`, skipped; order filtered; max 5 shown | Keep Plume settings reachable; edit tray shows hidden icons |
| Clock weather/featured missing | `GONE`; no blank reserved space | Clock stays compact |
| All Apps / Recent empty | Recent shows focusable info text; All Apps has no dedicated empty copy | Recent existing; All Apps empty state is a proposal |
| Poster/image loading | Final size reserved; placeholder then ~220 ms fade; failed posters retry | Loading must not shift layout |
| App list/Cue | Apps render locally; cards/pictures async; Cue appears when it has an item | Never block Home behind a full-screen spinner |

**Mandatory:** hidden/empty components leave no focus target or dead key path;
move focus when a focused item disappears; hidden children leave no double gap;
`HELD` only for intentional stable layout; loading placeholders reserve final
size; no blocking spinner over Home; arrived content fades without moving focus/
layout; no fake cards/apps presented as real content.

**Recommended:** quiet placeholder surface; avoid shimmer unless extremely cheap
and motion settings allow; make empty text focusable only when it is the sole
target with a meaningful action (Recent Apps); short, specific, actionable empty
copy. Proposed shared patterns (not built): reusable empty-state contract,
loading skeleton tokens, retry/error surface.

## 16. Theme workflow and blueprint template

Convention for new themes (proposed; existing Classic/Rail/Wall are unchanged):

```text
design/themes/<theme-id>/blueprint.md
design/themes/<theme-id>/mockup.png
```

Runtime JSON stays at:

```text
app/src/main/assets/themes/<theme-id>/theme.json
```

- `<theme-id>` matches the id regex `[a-z][a-zA-Z0-9-]{0,31}` and the folder/id.
- `blueprint.md` records intent, placement, dimensions, states, navigation,
  edge cases, and validation. `mockup.png` is a 1920×1080 PNG (16:9, 2×
  reference) showing the fully loaded 960×540 dp Home, default focused item
  visible, no debug chrome. Extra states go in the blueprint state table.
- These are design artifacts only, never loaded at runtime. Do not add theme
  folders before a real design exists; do not put JSON/code here. A blueprint can
  request a new capability, but mark it proposed until parser/builder support
  exists.

Workflow: copy template → draw mockup → implement schema 1 JSON using
`theme-format.md` → add bundled-pack tests and run parser/unit tests → run device
layout matrix (packs × mono/banner × 1280×720@213, 1920×1080@320,
1920×1080@240) → walk D-pad/Back/hold OK/empty/long-text/overlay states and
bright/dark/busy wallpapers on emulator and TV if available → review mockup,
blueprint, and implementation together. New components/capabilities need a
parser/builder change first; never add unknown JSON keys.

### Blueprint template

```markdown
# <Theme name> — Theme blueprint

- **Theme id:** `<theme-id>`
- **Status:** proposed | implemented
- **Runtime theme:** `app/src/main/assets/themes/<theme-id>/theme.json`
- **Mockup:** `design/themes/<theme-id>/mockup.png` (1920×1080 PNG)

## 1. Intent and visual direction
- Design idea:
- Distinctive choices (layout, density, shape, type, focus, wallpaper):
- Non-goals:
- Reference: 960×540 dp; validated boxes 960×540 and 1280×720 dp
- Wallpaper / light-dark / glass assumptions:
- Accessibility and remote goals:

## 2. Component placement
| Region / slot | Component | Parent / placement | Size (dp / fill / weight) | Alignment / gravity | Notes |
|---|---|---|---|---|---|
|  |  |  |  |  |  |

## 3. Dimensions and tokens
| Item | Value | Reason / rule |
|---|---|---|
| Root padding [top,start,bottom,end] |  |  |
| `style.space.gridGap` / `titleGap` |  |  |
| `style.shape.tileRadius` / `cardRadius` |  |  |
| `style.type.*` |  |  |
| `style.focus.lift` / `rise` / `duration` |  |  |
| Container gaps / sidebar width derivation / tile or card formulas |  |  |

## 4. States and behaviour
| Component / item | Rest | Focused | Pressed / selected / open | Empty / hidden / disabled | Loading |
|---|---|---|---|---|---|
|  |  |  |  |  |  |

## 5. Navigation and remote
| From → to | Keys | Entry / exit / wrap / edge | Back / overlay rule |
|---|---|---|---|
|  |  |  |  |

- Initial focus:
- Hold OK menus:
- Settings route:

## 6. Overflow and edge cases
- 0 apps / 1 app / many apps:
- 0 cards / many cards / `show:"down"` hidden and shown:
- Cue empty and open:
- Long labels, long localized text, font scale 1.2+:
- Narrow/wide boxes; portrait/ultrawide if relevant:
- RTL:

## 7. Validation and limitations
- Parser/unit tests:
- Layout matrix result:
- D-pad walk result (<=6 moves per visible stop):
- Wallpaper fixtures checked (bright / dark / busy):
- Known limitations accepted:
- Proposals requiring engine changes (not in this theme):
```

## 17. References and evidence

Official platform references (checked 2026-12-15):

- Android TV: [layouts](https://developer.android.com/design/ui/tv/guides/styles/layouts),
  [focus system](https://developer.android.com/design/ui/tv/guides/styles/focus-system),
  [cards](https://developer.android.com/design/ui/tv/guides/components/cards),
  [buttons](https://developer.android.com/design/ui/tv/guides/components/buttons),
  [typography](https://developer.android.com/design/ui/tv/guides/styles/typography),
  [navigation drawer](https://developer.android.com/design/ui/tv/guides/components/navigation-drawer),
  [navigation on TV](https://developer.android.com/design/ui/tv/guides/foundations/navigation-on-tv),
  [design for TV](https://developer.android.com/design/ui/tv/guides/foundations/design-for-tv),
  [TV app icon guidelines](https://developer.android.com/design/ui/tv/guides/system/tv-app-icon-guidelines),
  [TV quality](https://developer.android.com/docs/quality-guidelines/tv-app-quality),
  [accessibility](https://developer.android.com/training/tv/accessibility).
- Apple tvOS HIG: [designing for tvOS](https://developer.apple.com/design/human-interface-guidelines/designing-for-tvos),
  [layout](https://developer.apple.com/design/human-interface-guidelines/layout),
  [typography](https://developer.apple.com/design/human-interface-guidelines/typography),
  [color](https://developer.apple.com/design/human-interface-guidelines/color),
  [focus and selection](https://developer.apple.com/design/human-interface-guidelines/focus-and-selection),
  [motion](https://developer.apple.com/design/human-interface-guidelines/motion),
  [accessibility](https://developer.apple.com/design/human-interface-guidelines/accessibility),
  [loading](https://developer.apple.com/design/human-interface-guidelines/loading).
- Industry patterns: [Projectivy](https://projectivylauncher.com/),
  [Projectivy plugins](https://projectivylauncher.com/plugins.html),
  [AT4K help](https://at4klauncher.com/help),
  [Apple TV Home screen](https://support.apple.com/guide/tv/rearrange-apps-on-the-home-screen-atvbad14dc6a/tvos),
  [Dispatch developer notes](https://medium.com/@dispatchtvdev/dispatch-launcher-a-new-interface-for-android-and-google-tv-a7681946b372).

Platform values are marked above. Plume's mandatory choices (focus clearance,
exact row fill, capped vertical tiles, 2:1 Continue Watching poster, minimal
glass, local-first loading) are Plume decisions, not claims about Android TV or
tvOS.

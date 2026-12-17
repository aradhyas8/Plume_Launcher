# Reel — Theme blueprint

- **Theme id:** `reel`
- **Status:** implemented
- **Runtime theme:** `app/src/main/assets/themes/reel/theme.json`
- **Mockup:** `mockup.png` (the approved sidebar mockup)

## 1. Intent and visual direction
- Design idea: Rail's left app column, with Continue Watching as an expanding carousel on the right.
- Distinctive choices: the selected show is a wide panel with its source logo, title, time left and progress over
  the art; the other shows are narrow portrait panels with their logo; up to five dots below; no row title.
- Non-goals: no new layout engine, no separate image cache; Classic, Rail and Wall are unchanged.
- Reference: 960×540 dp; validated at 1920×1080 @ 320 dpi on the emulator.

## 2. Component placement
| Region / slot | Component | Parent / placement | Size | Alignment / gravity | Notes |
|---|---|---|---|---|---|
| Left column | `clock`, `apps` | column, 212 dp wide | clock 324×90; apps fill, weight 1 | start | Same as Rail |
| Top right | `cue`, `topBar` | row: stack weight 1, then bar | fill | cue `top\|end` | Same as Rail |
| Centre right | `cards` | column, weight 1 under the top bar | fill width, fill the rest of the height | panels centred in it | `view: carousel`, `title: false`, `show: always` |

## 3. Dimensions and tokens
| Item | Value | Reason / rule |
|---|---|---|
| Root padding [top,start,bottom,end] | 28, 36, 28, 36 | Rail |
| Sidebar width | 212 dp | Rail |
| Panels | 1 wide + narrow panels fill the box's width; as tall as the cards block allows with at least 3 across, more narrow panels when the box is wide for its height | Mockup shapes kept; count and size come from the box the theme allocates, never the screen |
| At 960 dp | about 660 dp box: 77 dp narrow, 318 dp wide, 227 dp tall | Computed from the formula |
| `style.space.gridGap` | 8 | Tight panel gaps |
| `shape` / `focus` | 16, 14 / 1.03, 2 | Rail |

## 4. States and behaviour
| Item | Rest | Focused | Selected | Empty / hidden | Loading |
|---|---|---|---|---|---|
| Panel | narrow, dimmed art, white logo at bottom | becomes the wide panel | stays wide when focus leaves the row | row hidden as Rail's cards | dark surface until the poster fades in |
| Dots | one per show, max 5 | indicator slides with the selection | — | nothing drawn for one show | — |

- Expansion: 270 ms, `0.2,0,0,1`, interruptible: a press during the motion turns it from where it is over 160 ms.
- No layout while it moves: panels on the way are laid out wide once at the press, then moved and clipped
  (translation and outline only); at rest every panel is laid out at the width it shows.
- Readability: a subtle dark fade inside the art; white text with a soft shadow. Nothing over the wallpaper.

## 5. Navigation and remote
| From → to | Keys | Rule |
|---|---|---|
| Panel → panel | Left / Right | one step, no wrap; Right at the last stays |
| First panel → app column | Left | geometry, as Rail |
| Carousel → top bar | Up | geometry, as Rail |
| Apps / top bar → carousel | Right / Down | lands on the selected (wide) panel |

- The selected panel is centred when there are shows on both sides; the row's ends stay at the box edges.
- Hold OK: the existing card menu. OK: opens the show.

## 6. Overflow and edge cases
- 0 shows: as the cards row (hidden or held). 1 show: one wide panel, no dots. Shows that fit across: no scrolling.
- More shows than fit across: the row scrolls to keep the selection centred; the indicator moves across five dots.
- Long titles: one line, marquee while focused.

## 7. Validation and limitations
- `BundledPacksTest`, `ThemeFileTest` (key), `CarouselTest` (geometry).
- `LayoutFitCheck` runs every pack, Reel included, with carousel fill rules.
- Emulator smoke: rapid presses, focus restore, rebuild, ends, single show.
- Not yet checked on a TV: animation smoothness and memory on low-end hardware.

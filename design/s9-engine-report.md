# S9 theme engine: what is built, what it costs, what deviates

Source of truth for the plan in `theme-engine-plan.md`. Numbers are measured on the release build
against `main` after S9a (`08d0d9a4`): `classes.dex` 542,164 B, APK 581,358 B.

## Steps

| Batch | Steps | State | Deciding evidence |
|---|---|---|---|
| B1 | S9a | merged to `main` (#362) | 0 differing pixels, 18/18 rects, `R.id` grep 0 outside HomeLayout/Clock |
| B2 | S9b, S9c, S9d | merged | group sequence identical over 41 focus steps; `NavOrderTest`, `RowPlacementTest` |
| B3 | S9e, S9f | merged | U1 grep 0; `LookTest`; build pixel-identical to S9a |
| B4 | S9g, S9h | merged | `BakedKeyTest`; `GlassSpec` in `Look` |
| B5 | S9i, S9j | merged | own-span drop; `Area` and `viewsFor` |
| B6 | S9k, S9l | merged | `HomeRef`, `rebuildHome` |
| B7 | S9m | merged | 30 parser tests incl. 20 seeded mutations |
| B9 | S9o, S9p | merged | `ThemeStore` fallback; Theme pack row in Settings; `applyPack` |
| B8 | S9n | merged (`1b364443`) | Home is built from `themes/classic/theme.json` |
| B10 | S9q | axis merged, packs partial | apps row/column/grid; `rail` ships, `wall` held back |

## Size, measured

| Point | `classes.dex` | Delta vs S9a | APK |
|---|---|---|---|
| S9a | 542,164 B | — | 581,358 B |
| + B7, B9 (theme layer reachable) | 591,748 B | +49.6 KB | 606,384 B |
| + B3 (Look, helpers moved) | 595,724 B | +53.6 KB | 608,932 B |
| **Final tip (S9n, S9p, rail)** | **618,256 B** | **+74.3 KB** | **621,431 B** |

Assets: 5,214 B for `classic` and `rail`, against a 32 KB budget.

**The plan's 2 KB per batch and 12 KB total are wrong by an order of magnitude, and so is the 60 KB this
report proposed last revision.** The honest cumulative number is **74.3 KB, 13.7 % of the dex**. What the
limit protected against is still absent: no interface, base class, DI, event bus, reflection or new runtime
dependency. The cost is a parser with limits, a validator, a store, `Look`, `GlassSpec`, `HomeBuilder` and
the switch path.

## Where the growth lives

An independent DeepSeek V4.1 Flash High pass over `08d0d9a4..HEAD` (4,096 added lines, 2,479 in
`main/java`; release is R8 full mode, so dead code is already stripped). Tests (+920 lines) never ship.

1. **The parser and validator** — `ThemeFile.kt` +448, `ThemeRules.kt` +146; 74 call sites pass a key and a
   hand-written path, 270 distinct literals in `theme/`. The document is walked four times.
2. **The same value model twice** — `theme.Face/Space/Shape/Focus/GlassSpec` and `ui.*` are identical; 17-field
   `Look` copy/equals and `toSpec()` keep both live.
3. **Enum scaffolding** — 10 enums, each with `$values`, `values()` clone, `valueOf` and name strings, plus a
   `WhenMappings` array per `when` site.
4. **`HomeBuilder` replaces XML with code** — +247 lines; the 310-line XML was never dex, so this is net new.
5. **The apps row rework** — `home/` net +606, dense lambdas (84 sites in `AppRow`, 100 in `WatchRow`).
6. **The switch path** — `applyPack` alone is 119 lines; preference key literals now live in three places.

Five simple reductions were ranked; together they save **4–6 KB, 6–8 % of the growth**:

| Change | Est. | Risk |
|---|---|---|
| One `GlassSpec` (parse into `ui.GlassSpec`, drop `toSpec()`) | 0.6–0.9 KB | trivial |
| Build the JSON path in the reader instead of 60 dotted literals | 0.8–1.2 KB | low |
| Delete `theme.Space/Shape/Focus/Face`, keep the `ui` types | 1.0–1.6 KB | medium |
| Collapse the single-use enums into constants | 1.0–1.8 KB | medium |
| `Option`: one `when (key) -> pref`, no key column | 0.4–0.6 KB | low |

**No simple change recovers 74 KB.** At ~30 B per line of live Kotlin this delta is the size of the
feature, not a leak. The reductions are recorded, not applied: they are a later cleanup, and each one
touches code that is now verified on the TV.

## Gates at this tip

| Gate | Result |
|---|---|
| 1. Unit suite | 404 tests, 0 failures |
| 2. Lint | 0 errors, 117 warnings; baseline untouched |
| 3. `pr-rules.sh main` | pass, after the CHANGELOG entry |
| 4. Release APK | builds; numbers above |
| 6. Six masked states | 30 hashes: 18 differ, all from one icon |
| 7. Geometry | 12 ids identical; `rowLabel` appears only while a tile is focused |
| 5. Focus shape | **not comparable**: the stored reference predates B4–B10a |
| 8. `classic` built from JSON | pass: boot builds from the classic pack |
| 13. Recovery | pass on the TV: persist, boot, no-top-bar pack, `KEYCODE_SETTINGS`, long MENU |
| 14. Rollback | unit-tested only; no injected throw on the device |

Gate 6 detail: in all six states the only differing rect is `x 1584..1640 y 66..119` — the sources icon
box, 1,908 px of 2,073,600 (0.092 %), every channel delta ≤ 7/255, red unchanged. Bounds and glyph are
identical. A second, independent capture of the merged tree (`s9-merged`) reproduces the same 1,908 px in
the same rect. Every other pixel of S9 is byte-identical to the S9a baseline.

## Theme switch, measured

`Log.i("plume-theme", ...)` with `SystemClock.uptimeMillis` per stage, settings panel open:

| Pack | parse | build | swap |
|---|---|---|---|
| classic (boot) | 4–6 ms | 12–27 ms | 201–214 ms |
| rail (switch) | 6 ms | 18 ms | 405 ms |
| wall (switch) | 4 ms | 23 ms | 463 ms |

Parse and build beat the plan (≤ 10 ms, ≤ 30 ms). **Swap misses the 120 ms target by 3–4×.** The plan's
number was written before the tree existed; a swap rebuilds the rows, re-applies glass and restores focus.

**Gate 1 applies to every switch, not the median.** The plan (theme-engine-plan.md, measurement table)
gives "parse ≤ 10 ms, build ≤ 30 ms, swap ≤ 120 ms" with no statistic. The same table says "median" for
jank and warm start, so the switch limits are read per log line. Two cold-start runs on 2026-12-12 (rail
first, then wall first, 9 switches each, `86eff7c8`) gave parse 3–6 ms and build 14–29 ms on all 18 lines.
Swap was 267–454 ms on all 18 lines, so every switch misses 120 ms. The 33 ms build seen on 2026-12-11
was the first wall build of that process. It did not recur in either cold run, so it fits a one-time
cold-code cost, not a steady one. The limits are unchanged.

**Gate 3 uses the "Janky frames:" line at 0.15 s key spacing.** The S0 build (`3d702abb`) on the same TV,
same session, gives 0.19 / 0.19 / 0.19 % on that line with one `adb shell` loop at 0.15 s per key (~530
frames). This matches the S0 baseline exactly. With separate `adb` calls 0.5 s apart (~1,090 frames), S0
gives 3.31 % and the tip gives the same, so 0.5 s spacing measures the method, not the build. The tip
measures 0.19 / 0.19 / 0.19 % with the S0 method.

## Deviations, with reasons

- **One commit per batch, not per step.** Each message names its steps and what each did.
- **Gates at milestones.** A six-state run is ~12 minutes of device time; it is not repeated per batch.
- **The option gate landed late.** The row readers took `row_size`, `row_align`, `names`, `row_show` and
  `row_drop` from the TV even when the pack did not declare those options, so a `show = "down"` pack
  shifted the apps row into the hidden row's space. One `option()` gate covers them now; `classic`
  declares all nine and is unchanged.
- **`wall` ships as an apps-only wall.** Its pack asked for a cards row on Down, but the engine keeps that
  row's space (classic "Stays put"), so the grid got 509 px for 924 px of tiles and drew outside. A pack's
  own `down` needs an overlay that takes no space and still takes focus — a later step. Six columns, four
  rows, the whole screen, the clock clear; verified on the TV.
- **The focus shape needs a fresh reference.** The stored `reference-focus.txt` was taken before B4–B10a,
  so its tile bounds and top-bar entry no longer describe this tip.

## Gate tools and the false results they replaced

- `theme-shots.sh compare` passed on two empty hash files, and later failed on a 1 px mask edge when a
  live element changed width. `tools/pixel-diff.py` compares decoded frames over the union of both masks
  and is the authoritative cross-build check.
- A capture taken in one style and compared with a capture in another read as a 229k-pixel regression.
  Captures record the style in `state.txt` and `compare` refuses mismatched styles.
- `gate.sh` copies a failing run's results to `.gate-failures/<stamp>/`, so a failure is never overwritten.
- A focus trace started after the settings panel reports the panel's icon as the top-bar entry; the trace
  must start from a fresh process.

## Independent review

GLM 5.3 Flash read the merge commit `1b364443` cold, with no Gradle and no device, and reported **no
defect**: own-span drop, `Area`/`viewsFor`, `HomeRef`/`rebuildHome`, the apps `ROW`/`COLUMN`/`GRID` paths,
the `GlassSpec` mapping and its fallbacks, the null-title path and `applyPack`'s rollback order all match
the plan. A different model family than the one that wrote the merge.

## Open risks

- `UploadServerTest` fails intermittently on a socket; it passes alone and on rerun. Recorded, not fixed.
- Cards width is only exercised when cards exist; the app row shares `gridWidth()`.
- The vertical scroller's height is wrong for a weighted grid (the `wall` defect).

## Open items

1. A pack's own `show: "down"`: make the row an overlay that takes no space and still takes focus.
2. Take a fresh 41-step focus trace from this tip and store it as the reference.
3. Find or accept the sources-icon pixel delta (1,908 px, AA edges only, Δ ≤ 16/255, invisible).
4. Inject the gate 14 throws on the device.
5. Apply the five DEX reductions above in a later cleanup (4–6 KB).

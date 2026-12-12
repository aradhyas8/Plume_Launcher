# S9 handoff

State on 2026-12-11, end of the S9 session. The engine is built, merged and verified on one
integration branch. A PR to `main` is open. Nothing is shipped.

## Where the work lives

- **`refactor/s9-engine`** — the integration branch, tip `41226e81`. Everything below is merged.
- `main` holds S9a only, through `08d0d9a4`.
- Batch worktrees under `.worktrees/` are safe to delete once their branch is in the integration branch.

## Merged, in order

| Batch | Steps | Commit | What it did |
|---|---|---|---|
| B1 | S9a | `08d0d9a4` (on `main`) | `HomeLayout`, `Clock`, nullable hosts (#362) |
| B2 | S9b–S9d | `aec98bee` | placement, nav groups, the cards' own keys |
| B3 | S9e, S9f | `16b61354` | one `Look` per style; helpers off `MainActivity` |
| B4 | S9g, S9h | `c1439c1d` | cache keys + 1 MiB budget; `GlassSpec` in `Look` |
| B5 | S9i, S9j | `f216e026` | cards measure their own span; `Area` + `viewsFor` |
| B6 | S9k, S9l | `7df47961` | `HomeRef`; `rebuildHome` |
| B7 | S9m | `43209667` | theme model, parser with limits, validator |
| B9 | S9o | `29abb4f1` | `ThemeStore`, fallback |
| B10a | S9q axis | `091e7db8` | apps as row, column or grid |
| B8 | S9n | `1b364443` | Home built from the pack; `applyPack` with rollback |
| — | S9p | `a192fe56` | Theme pack row in Settings, wired to `applyPack` |
| — | fix | `60dbddb4` | pack options gate the row preferences; `wall` held back |
| — | docs | `41226e81` | report and CHANGELOG at the measured state |

## Measured at the tip (`41226e81`)

- Unit suite: **404 tests, 0 failures**. Lint: **0 errors**. `pr-rules.sh main`: pass.
- `classes.dex` 542,164 → **618,256 B (+74.3 KB)**; APK 581,358 → **621,431 B (+40.1 KB)**;
  packs 5,214 B.
- Six masked states: **18 of 30 hashes differ, all inside one 1,908 px icon rect** (sources icon,
  Δ ≤ 7/255). Every other pixel equals the S9a baseline.
- Geometry: 12 ids identical; `rowLabel` appears only while a tile is focused.
- Switch on the TV: parse 6 ms, build 18 ms, **swap 405 ms** (plan target 120 ms).
- Recovery: persist, boot, no-top-bar pack, `KEYCODE_SETTINGS`, long MENU all pass.
- `rail` renders and switches. `classic` is built from JSON at boot.

## Open

1. **`wall` is held back**: its grid viewport measures 506 px while its content is 924 px and the content
   paints outside. The pack is at `design/theme-packs/wall.json`; a test keeps it parsing.
2. **Focus shape (gate 5)** needs a fresh 41-step reference from this tip; the stored one predates B4–B10a.
3. **Gate 14** rollback throws are unit-tested only.
4. The sources-icon pixel delta is unexplained and invisible.

## Decisions for the user

- **Accept +74.3 KB of dex growth** (13.7 %) or ask for a cheaper theme layer. Recorded in
  `design/s9-engine-report.md`, which also records that the plan's 12 KB and the report's own 60 KB were
  both wrong.
- **Ship `classic` + `rail` now, `wall` later** — or hold the whole PR until `wall` renders.

## Resuming

```
cd C:/Users/aradhya/tv-launcher/.worktrees/intg   # refactor/s9-engine, tip 41226e81
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
sh tools/theme-shots.sh capture <dir> && python3 tools/pixel-diff.py s9a-base6 <dir>
```

Read `design/theme-engine-plan.md` for the steps and `design/s9-engine-report.md` for every deviation.

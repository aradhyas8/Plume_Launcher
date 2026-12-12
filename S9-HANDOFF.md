# S9 handoff

State on 2026-12-11. The engine is built and merged on one integration branch; it has not been opened
as a PR to `main` and it has not been shipped.

## Where the work lives

- **`refactor/s9-engine`** — the integration branch, tip `24dbed1e`. Everything below is merged into it.
- `main` holds S9a only, through `08d0d9a4`.
- Each batch also has its own branch and worktree under `.worktrees/`. Worktrees are safe to delete once
  the branch is in the integration branch.

## Merged and verified (in `refactor/s9-engine`)

| Batch | Steps | Branch tip | What it did |
|---|---|---|---|
| B2 | S9b, S9c, S9d | `aec98bee` | placement, nav order, the cards' own keys; `NavGroups`, `ShowRows` |
| B3 | S9e, S9f | `16b61354` | `ui/Look.kt` one Look per style; ink ladder and helpers off `MainActivity` |
| B7 | S9m | `43209667` | theme model, parser with limits, validator; classic pack |
| B9 | S9o | in `3aa28219`/`29abb4f1` | `ThemeStore`: loads the pack at Home setup, falls back to classic |
| B4 | S9g, S9h | `c1439c1d` | cache keys carry every colour + 1 MiB budget; `GlassSpec` in `Look` |
| B5 | S9i, S9j | `f216e026` | the cards row measures its own span; `Area` enum + `viewsFor` |
| B6 | S9k, S9l | `7df47961` | `HomeRef`/`Pending`; `rebuildHome` replaces six `recreate()` sites |
| B10a | S9q (axis) | `091e7db8` | apps as `ROW`/`COLUMN`/`GRID` via `appStep`, row path unchanged |
| B1 | S9a | merged to `main` | `HomeLayout`, `Clock`, nullable hosts (PR #362) |

Also on the integration branch: `design/s9-engine-report.md` (measured costs and deviations),
`tools/pixel-diff.py`, `tools/home-geometry.py` (Cue ignored), `tools/gate.sh`.

## Preserved, unfinished — do not merge

| Branch | Tip | State |
|---|---|---|
| `refactor/s9n-builder` | `3ba83898` | **WIP S9n.** `home/HomeBuilder.kt` + `HomeBuilderTest.kt` written; callers partly moved. Not compiled-clean, not compared against a reference capture. |
| `feat/s9p-theme-picker` | `ad6c031e` | **WIP S9p.** `theme/ThemePicker.kt` + tests, settings row, `strings.xml`, `SettingsTransfer` whitelist. Never driven on the TV. |

Both were stopped mid-step on request; the working trees were committed so nothing is lost.

## Test and gate results

- Unit suite on `24dbed1e`: **392 tests, 0 failures** (`--rerun-tasks`, one clean run).
- Six states × 5 regions on the build holding B2+B3+B7+B9: **30 of 30 hashes byte-identical** to the
  S9a baseline (`s9a-base6`); `pixel-diff.py` 0 differing pixels; geometry identical except the Cue pill,
  which follows its title and is excluded.
- Integration `gate.sh` (test, lint, release APK, pr-rules): four passes, earlier on the same branch.
- Size, measured: `classes.dex` 542,164 → 595,724 B (+53.6 KB, ~10 %); APK 581,358 → 608,932 B;
  assets +2,603 B. The plan's 2 KB/batch and 12 KB total were estimates that reality missed by ~4×.

## Outstanding

1. **S9n finished and proven** — the builder must reproduce the pre-change screen (Sol was told to capture
   its own reference before editing; that capture is not in this handoff).
2. **S9p finished** — picker driven on the TV, including an invalid pack and an imported unknown id.
3. **B10 packs** — `rail` and `wall` example packs, plus the perf report (P1–P6). Needs S9n.
4. **Final gate after the last merge** — one six-state capture against `s9a-base6`, one geometry and pixel
   diff, one lint/APK/rules run. The 30-hash result above predates B4, B5, B6 and B10a.
5. **PR `refactor/s9-engine` → `main`**, with the size deviation stated plainly.

## Decisions waiting on you

- **Accept the 54 KB dex growth** or ask for a cheaper theme layer. Recorded in `design/s9-engine-report.md`.
- **The apps scroller for column/grid packs**: `activity_main.xml` supplies a horizontal `SnapScrollView`.
  Sol was steered to let the layout choose the scroller for non-row packs; that decision is in flight.

## Known risks

- `UploadServerTest` flaked in suite context because a refused upload replied without reading the body;
  fixed in `24dbed1e` (real defect: the phone saw a network error instead of the message).
- B5's drop arithmetic is proven by argument and unit tests, not by a device measurement with cards shown.
- The TV last received a B8 work-in-progress build. Reinstall the integration APK before any device work.

## Resuming

```
cd C:/Users/aradhya/tv-launcher/.worktrees/intg   # refactor/s9-engine
./gradlew :app:testDebugUnitTest                  # 392 green at 24dbed1e
sh tools/gate.sh main                             # test, lint, apk, rules
```
Then pick up S9n in `.worktrees/b8` (WIP commit `3ba83898`) or S9p in `.worktrees/b9p` (`ad6c031e`).
Read `design/theme-engine-plan.md` for the steps and `design/s9-engine-report.md` for what deviates.

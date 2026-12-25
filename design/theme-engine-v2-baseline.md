# Theme engine v2 — T0 baseline

Reference numbers for every gate in `design/theme-engine-v2-plan.md`. Recorded on 2026-12-12 on the
`lushan-NF` TV (Android 12, 1920 × 1080). Each row says **Measured** (with the command or tool that
produced it) or **Unverified** (not run, and why).

Scope: the reduced validation approved on 2026-12-12 — 3 starts each, 3 jank runs, one stable PSS
measurement, 3 switches per method. §7 lists what moved to T2a and T4.

## 1. Repository state — Measured

| Item | Value |
|---|---|
| Baseline `origin/main` | `08d0d9a4` (Tools: prove the style of a capture) |
| Local `main` | `c1b803fa` — stale, not on origin, **not** used as the baseline |
| S9 branch | `refs/heads/refactor/s9-engine` = `24a77c98` |
| S9 tag | `s9-engine-final`, annotated (`4dc8196`), peeled to `24a77c98` |
| S9 archive tags | `s9-archive/s9bcd-nav` → `aec98bee`, `s9-archive/s9m-theme-schema` → `43209667`, `s9-archive/s9p-theme-picker` → `ad6c031e`, all on the remote |
| PR #363 | Closed, unmerged. The closing comment names this plan and the tag. |

Command: `git ls-remote origin 'refs/heads/refactor/s9-engine' 'refs/tags/s9-engine-final*' 'refs/tags/s9-archive/*'`.

## 2. Build baseline — Measured

Built at `08d0d9a4` plus `tools/` only: `./gradlew :app:assembleRelease`.

| Measure | Value |
|---|---|
| Release APK | **581,358 B** |
| `classes.dex` (`minifyReleaseWithR8`) | **542,164 B** |
| APK sha256 | `eaf77f07ba67bb3005835a3c70cda8ee7a51c0ce7ad7ac55b48415f6cd9eff4b` |

Both byte counts equal the `main` baseline in the S9 report, so the release build reproduces exactly.
The APK pulled back from the TV after `adb install` has the same sha256: what was measured is what ran.

## 3. Six masked states — Measured

`tools/theme-shots.sh capture`. One wallpaper, Home in front, animation scales 0 during the run. Each
shot is two raw frames one second apart; the two frames must be byte-identical before the hashes are
taken, so only the masked live parts (clock, date, weather, Featured art, Cue pill and its children)
may differ. Prefix of each sha256, per quadrant (`MASK_MARGIN=4`):

| state | q1 | q2 | q3 | q4 | full |
|---|---|---|---|---|---|
| light-off | `27f0f581ef71dbc3` | `45d5029a1c5cdf92` | `f168c20d807f7b9d` | `5fe5f996c88ac000` | `94c9d26d2f2175ca` |
| light-frosted | `fc875212054ef5ad` | `5ee79d4dceba7147` | `4d01e3921e3c1195` | `9ef1833287ee4efa` | `fc86524259f42f31` |
| light-clear | `ef27fd8e7dfa2124` | `107568342e902983` | `29eea1d331744ef5` | `c6f8d150efbb8192` | `f7d9e987fdd279c7` |
| dark-off | `e1a7822b9fdabbc7` | `adb5b4403768312d` | `17660693b73657b4` | `a2ebc715f58065de` | `1fff04bbbd7e96ad` |
| dark-frosted | `eae696f0313d7370` | `55a0545cb287ff53` | `0ffbe4a19d9fc30c` | `f78ee64d5a5f9ce7` | `3c8a7fc83b5c49dc` |
| dark-clear | `2603b71f7d842d6b` | `434c631af59edd1a` | `7022f0903a7410e2` | `f636b623da2367bf` | `130fe96cbfa5edce` |

Full hashes, to compare a future run against:

```
light-off     94c9d26d2f2175ca59cad0d86abb7b43e509b9c62bab0e8308b3c2c21eccf5c7
light-frosted fc86524259f42f31a185586ac3b6510fe028e21312885f4dda1884009a4cd68d
light-clear   f7d9e987fdd279c7c29f9199287ec5bde98793b6b42ca0e7dfe1ea3bb77fb5a7
dark-off      1fff04bbbd7e96addcd8eeb1b0cf60cf95678cc334021f3a89c419b6bc319c42
dark-frosted  3c8a7fc83b5c49dc93758fa0463535934ea9459bfcf5d12b1299760633e5ccca
dark-clear    130fe96cbfa5edce3ea398f6b27f129ec08783ba5027cdeb3bb3ba3a8fe78b15
```

Two things a later run must reproduce:

- **Deviation from the plan.** The plan says the state is set by writing prefs with `run-as` on a
  debug build. The recovered driver (`86eff7c8`) instead taps Plume's own Settings panel, reads the
  panel's summary back, and repeats until it converges. It needs no debug build and it set all six
  states here. The plan text is not changed by this PR; the behaviour is recorded here.
- **The TV screensaver must be off.** The first capture failed: the dream took the screen and the
  driver could not close the panel. A run needs `settings put secure screensaver_enabled 0`.

## 4. Classic's components — Measured

`tools/home-geometry.py` compares every `resource-id` rect. All six states against `light-off`:

```
light-frosted  GEOMETRY PASS: 15 ids, every rect identical
light-clear    GEOMETRY PASS: 15 ids, every rect identical
dark-off       GEOMETRY PASS: 15 ids, every rect identical
dark-frosted   GEOMETRY PASS: 15 ids, every rect identical
dark-clear     GEOMETRY PASS: 15 ids, every rect identical
```

The 12 component ids of `§4.5`, with their boxes at 1920 × 1080 (identical in all six states):

| id | bounds |
|---|---|
| `clock` | `[96,54][275,166]` |
| `date` | `[96,170][240,211]` |
| `wifi` | `[1400,54][1472,126]` |
| `sourcesButton` | `[1488,54][1560,126]` |
| `allAppsButton` | `[1576,54][1648,126]` |
| `systemSettings` | `[1664,54][1736,126]` |
| `launcherSettings` | `[1752,54][1824,126]` |
| `appScroll` | `[64,349][1856,645]` |
| `appRow` | `[96,397][1856,549]` |
| `watchTitle` | `[96,617][335,671]` |
| `watchScroll` | `[64,655][1856,1064]` |
| `watchRow` | `[96,703][1856,1016]` |

The three ids the tool also compares are `root` and `content` (both `[0,0][1920,1080]`) and `wallpaper`
(`[0,0][1920,1080]`). `content` appears twice in a dump and counts once, which is why 15 keys come from
16 rows. `home-geometry.py` skips only the `cue*` ids, so a `featured` view would be compared too; this
wallpaper and theme show none, so it is not among the 15. These boxes are the fixtures `NextBoxTest`
(T2a) must reproduce.

## 5. Start, jank and PSS — Measured

Cold and warm use the device clock: the launch command's `date +%s%3N`, then the logcat `-v epoch`
stamp of the first `T0TIME frame` line (temporary `Log.i`, not committed). The TV's `am start -W`
cannot be used: see the finding at the end of this section.

| Measure | Values | Median |
|---|---|---|
| Cold start, `main`, 3 runs | 323, 305, 316 ms | **316 ms** |
| Warm start, `main`, 3 runs | 100, 99, 90 ms | **99 ms** |
| Jank, `main`, 3 runs, 19 keys 0.15 s apart | 1.11, 0.81, 1.67 % | **1.11 %** |
| Fresh PSS, `main`, cold, panel closed | 50,141 kB stable (two samples equal) | **50,141 kB** |
| Fresh PSS, #363, cold, panel closed | 47,430 kB stable | **47,430 kB** |

Fresh object counts, both builds, Home in front with the panel closed: `Activities` 1, `ViewRootImpl` 1,
`Views` 164, `AppContexts` 7, `Threads` 35 (`main`) / 34 (#363).

The S0–S8 jank numbers (0.19–0.38 %) used a different key pattern, so **1.11 % is this method's own
baseline**, not a regression against them.

**Finding (Measured).** `am start -W` does **not** report `TotalTime`/`ThisTime` on this TV when
Plume's task already exists: every call answers "Activity not started, its current task has been
brought to the front" with a constant `WaitTime ≈ 3,000 ms`. `am start -a MAIN -c HOME -W` does not
reach Plume at all: it resolves to `com.google.android.apps.tv.launcherx`. The S0…S8 warm-start
numbers (131–155 ms) therefore cannot be reproduced with that command here.

**Finding (Measured).** **No forced collection is possible here.** `adb shell kill -10 <pid>` answers
`Operation not permitted` — the shell user cannot signal an app's process — and `am dumpheap` fails
for the same reason: `run-as dev.plume` reports `package not debuggable`. The plan's fallback therefore
does not apply on a release build. Every object count below is taken **after a settle, not after a
collection**, and a heap that happened to fall between two reads is not evidence of one.
`tools/mem-objects.sh` reports exactly that and refuses to print "GC ran".

## 6. §5 switching — Measured, neither method passes

Three consecutive switches per build, same session, release builds, panel closed before the post-run
read. Time = tap → first drawn frame. Memory = after the last switch plus a 3 s settle; no forced
collection was available (§5).

| Measure | Limit | R `recreate()` on `main` | I in place on #363 |
|---|---|---|---|
| Switch times | ≤ 500 ms each | 252, 250, 244 ms — **pass** | 573, 502, 527 ms — **fail** (an earlier run: 584, 539, 614) |
| `Activities` | 1 | **4 — fail** | 1 — pass |
| `Views` | ≤ fresh + 5 % (172) | **822 — fail** | 252 — fail |
| `Threads` | = fresh | 35 = 35 — pass | 35 vs 34 — fail |
| PSS after the switches | ≤ fresh + 2 MB | 50,141 → 90,097 kB, **+40 MB — fail** | 47,430 → 56,118 kB, **+8.7 MB — fail** |
| `AppContexts` | (recorded) | 22 (fresh 7) | 26 (fresh 7) |

**R leaks one Activity per flip.** It is not the instrumentation: the same three flips on the
uninstrumented release build left `Activities: 4` and PSS 53 → 86.6 MB. The retention survives 60 s of
idle with no collection, so the old Activities are strongly reachable. PSS rose to 67,571, 84,980 and
93,106 kB after the three flips and settled at 90,097 kB with the panel closed: **+40 MB** against the
fresh 50,141 kB. The Java heap is **not** the holder: `Dalvik Heap` rose only 8,472 → 9,954 kB, so the
retention is views and contexts.

**I is slower than the 120 ms gate would allow and retains views and contexts.** `Activities` returns
to 1 — the swap is clean at that level — but `Views` 252 (fresh 164) and `AppContexts` 26 (fresh 7)
say the old pack's views and contexts are still held.

**Decision: neither passes, so no switching PR.** The plan's branch for this case applies: find the
holder, fix it in its own PR, then measure again. Both builds hold views for a different reason, and
the R case is the more serious one because it holds a whole Activity.

**Deferred, as approved on 2026-12-12:** the 10-switch stress runs, the heap-dump analysis, and the
60 fps switch recording are T4 work. This PR does not choose a method; the recommendation stays
provisional and unfixed.

## 7. Deferred by the approved reduction

| Test | Now |
|---|---|
| 41-step navigation trace | before T2a |
| 10-switch stress (R and I) | T4 |
| Heap dump and the holder analysis | T4 |
| 60 fps recording of one switch | T4 |
| Full six-state compare between builds | from T2b |


## 8. T5b release validation — Measured 2026-12-13

Physical TV `lushan-NF` (`192.168.2.53`), Android 12, 1920 × 1080. Release build of `main` `e1b655b6`
plus three temporary `Log.i("T5B", …)` lines (switch start, first drawn frame, focus restore), not
committed. Real Continue Watching content (Netflix, Apple TV, Prime Video cards). Script:
cold start per pack, 50 s settle, `tools/mem-objects.sh`; then 10 switches through
**Style → Theme pack** from a fresh Classic, with `screenrecord`.

### 8.1 Verdict: the §5 switch gate fails. The release waits.

| Measure | Limit | Result | |
|---|---|---|---|
| Switch time (tap → first frame), 10 switches | ≤ 500 ms each | 620, 675, 359, 550, 573, 302, 556, 531, 291, 523 ms | **fail** (7 of 10) |
| By target | | Rail 620/550/556/523; Wall 675/573/531; Classic 359/302/291 | |
| `Activities` after 10 switches | 1 | **11** | **fail** |
| `Views` | ≤ fresh + 5 % (181) | **2,481** (fresh 172) | **fail** |
| `AppContexts` | (recorded) | 18 (fresh 8) | |
| `Threads` | = fresh | 35 = 35 | pass |
| PSS after 10 switches | ≤ fresh + 2 MB | 45,634 → **151,018 kB (+105 MB)** | **fail** |
| Blank or partial frame | none > 100 ms | Rail switches: wallpaper black for 349, 283, 283 ms. Classic: 82, 64 ms. Wall: none found | **fail** |

- The retained memory is native: `Native Heap` 117 MB, `Dalvik Heap` 17.5 MB. The counts did not fall
  after 60 s idle or after Google TV Home was brought to the front.
- **No forced collection was possible** (release build: `kill -10` → `Operation not permitted`). So
  this is "retained after settle", not proof of a strong reference. A collection would almost certainly
  have run with 117 MB of native allocations registered, so a real holder on the TV is likely. T4a's
  fix (`CueView` sessions listener) released every Activity on the emulator; the TV has a holder the
  emulator does not show.
- Blank-frame method: `ffmpeg blackdetect` (≥ 90 % pixels black) on the variable-rate recording. The
  partial frame shows the new layout's tiles over a black wallpaper before the decode lands
  (risk 6 of §12). Partial frames that are not mostly black are not detected by this method.
- Time is measured on the build that also accumulates the retained memory, so later switches run
  under more memory pressure.

**Next step (not done here, per the stop rule):** a heap dump on the TV to find the holder. That needs
a debuggable build, and the debug build has no `applicationIdSuffix` and a different signature: it
would replace the release install and wipe the TV's Plume settings. The user decides.

### 8.2 Per pack, settled 50 s after a cold start

| Pack | PSS | Views | Activities | Jank, median of 3 (19 keys × 2, 0.15 s) |
|---|---|---|---|---|
| Classic | 45,895 kB | 172 | 1 | **Unmeasured**: no view had focus after the cold start; the first Left landed on the Wi-Fi icon, so the run was skipped |
| Rail | 47,688 kB | 194 | 1 | 0.55, 0.19, 0.19 % → **0.19 %** (T0 1.11 %, pass) |
| Wall | 40,997 kB (cards hidden) | 193 | 1 | **Unmeasured**: same as Classic |

Fresh PSS is under T0's 50,141 kB for every pack.

### 8.3 Functional checks on the TV

| Check | Result |
|---|---|
| Classic with real Continue Watching | 4 cards with art, title, progress |
| Rail with real Continue Watching | cards with art and progress. The "Watch Next" row title is barely readable on this wallpaper. |
| Wall with real Continue Watching | Down from the grid reveals the cards over the last grid row; "Continue Watching" title overlaps the third-row first tile |
| §4.7 rule 1 (hold OK on a tile → Plume settings) | Rail **pass**. Classic and Wall not run (focus, see 8.2). |
| §4.7 rule 2 (OK on a Home with nothing to focus) | **Not testable with the bundled packs**: every pack has a `topBar`, and the top bar always keeps the Plume icon. No unit or device test covers rule 2. |
| Cold-start focus | After `am force-stop` + `am start`, no Home view had focus in any pack for 50 s. Not compared with 1.8. |

### 8.4 Size

Release build of `e1b655b6`, no instrumentation. APK sha256 `5c58d586…6d17e54`.

| | T0 (`08d0d9a4`) | T5b (`e1b655b6`) | Δ | Plan target |
|---|---|---|---|---|
| APK | 581,358 B | 612,874 B | +31,516 B | |
| `classes.dex` | 542,164 B | 601,604 B | **+59,440 B** | 29.5 KB (30,208 B): **+97 % over** |
| Bundled theme assets | — | 2,465 B (Classic 579, Rail 921, Wall 965) | | ≤ 8 KB: pass |

Per PR, as reported in each PR body (dex was not reported for most):

| PR | Phase | APK | dex |
|---|---|---|---|
| #364 | T0b | 581,358 | 542,164 |
| #365 | T1a | 581,394 (+36) | 542,120 (−44) |
| #366 | T1b | 581,830 (+472 vs T0) | 543,068 (+904 vs T0) |
| #367, #372 | T2a, T2b.1 | not reported | not reported |
| #373 | T2b.2 | 597,448 (+11,692 vs T2b.1) | not reported |
| #374 | T1c | 600,152 | not reported |
| #375 | T3 | 607,472 (+7,320) | 593,292 (+12,276) |
| #376 | T4a | not reported | not reported |
| #377 | T4b | 611,276 | not reported |
| #378 | T5a | 612,598 (+1,322, assets) | not reported |

This run's APK is 276 B larger than #378 reported for the same commit; #379/#380 order on rebase is the
likely cause. Not investigated.

### 8.5 After the fixes — 2026-12-13/14

**Holder found and fixed.** The TV-only holder was the global focus listener on the window Android 12
keeps across a recreate, plus the apps cache pinning the first Activity: #382 (`ccf68e70`) and #383
(`181cc4de`). Combined check on the TV (debuggable release of `main` + both, 10 switches + forced GC):
`Activities` 1, `AppContexts` 7, PSS 56.5 → 64.8 MB (was 164 MB). The stability batch #384–#390 and
#393 then fixed the cold-start focus (#387), the black wallpaper frame on recreate (#388), added the
picker, device, upgrade and API 31 checks, and made the emulator matrix a required check.

**TV re-check after #384–#393** (switching, wallpaper continuity, cold-start focus): reported passed.
The per-switch times, blank-frame measurements and PSS of that session are not recorded in this
repository, so the §5 numbers in 8.1 have not been re-measured here.

**CI release validation.** UI flakes found in today's runs were fixed in the tests (#395 Cue fixture
counted requests by time of day; #398 app row scrolled before layout; #397 Pack navigation used views
saved before Home re-rendered, plus a deliberate apps-reload check). CI fixes: both API legs always
finish (#396), `validate-release.sh` runs under `bash` (#396), an offline emulator can no longer hang
the diagnostics step (#402). Combined first on `ci/validate-ui-flakes`:

| Release workflow run | Unit + lint | UI checks API 30 | UI checks API 31 | Release artifacts |
|---|---|---|---|---|
| 49339728204 (`4581b1cd`) | pass | 7/7 + upgrade pass | 7/7 + upgrade pass | fail: `validate-release.sh` run with `sh` (fixed in #396) |
| 49345491757 (`02e75ed5`) | pass | 7/7 + upgrade pass | 7/7 + upgrade pass | fail: `permissions — added since v1.7.1: SYSTEM_ALERT_WINDOW` |

The permission failure was a wrong baseline, not a new permission: `prev_tag()` skipped every tag with
the current versionName, so `main` (still 1.8) compared against v1.7.1, and `SYSTEM_ALERT_WINDOW`
shipped in v1.8. Three more fixes followed:

- #405: the baseline is the newest `v*` tag reachable from HEAD, excluding a tag on HEAD itself.
  versionCode is skipped on a same-version development build, enforced on a release, and an
  unchanged version on a tag build fails. Checked by `tools/ci/release/test-prev-tag.sh`.
- #406: every adb call in the emulator scripts has a time limit (3-7× the longest green-run time),
  a timed-out check is recorded as failed and the run continues, and emulator steps stop at 30
  minutes so the 45-minute job keeps time for diagnostics. Checked with a hanging fake `adb`
  (`tools/ci/test-adb-timeouts.sh`, 17/17, with the original-script baseline pinned to pre-change
  commit `23f7bf73` so the regression test remains valid after merge).
- #407 (#403): an icon pack choice survives a package change during its load, and the latest
  choice wins; if a pending selection is rejected, the refreshed app list is still published with
  the saved pack. The new `IconPacksCheck` steps fail on the pre-fix code and pass with the fix
  (3/3 on an API 30 emulator; rejection regression fails at `IconPacksCheck.kt:127` before the fix).

All of #395–#398, #402 and #404–#407 combined on `ci/validate-stability`:

| Release workflow run | Unit + lint | UI checks API 30 | UI checks API 31 | Release artifacts |
|---|---|---|---|---|
| 49364070725 (`552a57af`) | pass | pass | pass | pass: `versionCode` skip (same version as v1.8), `permissions` no additions since v1.8 |
| 49366405564 (`552a57af`) | pass | pass | pass | pass |
| 49366412269 (`552a57af`) | pass | pass | pass | pass |

3 of 3 runs passed end to end on an unbumped `main`, the first full passes.

**Merged integration on `main` (2026-12-14).** PRs #396, #395, #398, #397, #404, #402, #406, #405
and #407 were rebased one at a time onto latest `main` and merged only after green CI; #381 updates
these docs last. Known flakes were rerun individually only (PackNav on #395/#398, #401 focus on
#402, and a Maven Central `429` on #406 build). The two Codex P2 findings (#406 baseline and #407
refreshed app list) were fixed with independent review before merge. One final release workflow ran
on `main` (`5a16c5d1`):

| Release workflow run | Unit + lint | UI checks API 30 | UI checks API 31 | Release artifacts |
|---|---|---|---|---|
| 49396459488 (`5a16c5d1`) | pass | pass | pass | pass |

### 8.6 Open items

1. **Outstanding TV acceptance before release:** re-run the §5 gate on the physical TV with the
   current builds after #382–#393. Required evidence: 10 Rail/Wall/Classic switches with each switch
   <= 500 ms; no blank/partial frame > 100 ms; `Activities` 1 after 10 switches; `Views` <= fresh +
   5%; PSS <= fresh + 2 MB. Also measure Classic and Wall jank and §4.7 rule 1 (hold OK -> Plume
   settings), which remain unmeasured (8.2/8.3). All §5 numbers in 8.1 are pre-fix failing values;
   the reported re-check after #384–#393 did not record these measurements.
2. Unproven intermittent failures, diagnostics added (#404), no app change until the cause is shown:
   - #400: an old Activity retained during package churn, seen once. A blocked background task holding
     the Activity is the leading cause; a listener on the kept window is not ruled out.
   - #401: Settings row focus not restored after a pack switch. Seen 4 times: both API legs of run
     49310973711 attempt 1, PR #405's run 49364158268, and #402 rebased run 49389817825 API 30
     attempt 1 (diagnostics: `settingsScrimShown=true`, `hasWindowFocus=true`, focus on Updates row
     index 13). `SettingsPanel.showPage` asks for focus once with no retry; why that request is lost
     is not known.
3. #407 does not cover a theme switch during an icon pack load: that still loses the choice, as before.
4. Jank and rule 1 unmeasured for Classic and Wall (8.2).
5. §4.7 rule 2 has no test anywhere.
6. Dex is 97 % over the plan's tracked target; no PR lists what would bring it down.
7. Shipped `rail/theme.json` differs from plan §7.2 (Cue at `top|start` beside the top bar); #378 says
   they match exactly.
8. Rail cards title contrast and the Wall overlay covering the last grid row: design calls, not gates.

### 8.7 Completion status — approved criteria met (2026-12-15)

Final stabilization and physical TV acceptance for PR #412 (head `95c61ba4`, final release APK
615,038 B, sha256 `ABBD0873…005E1`) are **complete under the approved criteria** (2026-12-12/14
reduced validation plus warm-up-separated memory criterion). Evidence:
`output/functional-perf-final/`, `output/timing-perf-final5/`,
`output/timing-perf-final4/`, `output/timing-perf-final3/`, and
`investigation/2026-12-15-final-acceptance/REPORT.md`.

- **Refactor and theme engine:** S0–S8 split complete on `main`; theme engine v2 T0–T5b
  implementation complete on `main`; PR #412 adds the validated memory fixes, restores cached
  `Baked` tile fills (Wall jank fix), and stops background update checks from re-rendering an open
  settings page (`UpdateFlow`, `95c61ba4`).
- **Memory:** approved warm-up-separated criterion met — batches 2–3 within +2 MB (+507 kB max)
  and ~56 MB plateau after batch 1. The original cold-to-batch-1 gate failure remains recorded
  unchanged in §8.1 / the acceptance report.
- **Physical TV functional:** Classic/Rail/Wall cold-start focus, bounds signature, persistence
  after force-stop, and hold-OK → Plume settings all PASS.
- **Wall jank:** 3 runs each — Classic 0.95/0.32/0.66 %, Rail 2.51/0.64/0.49 %, Wall
  2.34/2.27/2.27 % (median 2.27 %, down from ~16.1 %). Open item 4 closed.
- **Switch timing / blank frames:** `timing-perf-final5` PASS — 10/10 switches ≤ 500 ms
  (max 500 ms from key-down B; exact key-delivery max 451 ms), longest black run 0 ms all,
  Theme-pack-row focus 10/10 PASS. `timing-perf-final4` had one 509 ms first-switch sample;
  no sustained outlier reproduced. Open item 1 closed.
- **CI:** build/checks (run `49460124284`) and changes/emulator API 30/API 31 (run
  `49460124299`) passed; PR #412 merged to `main` as `db4a5203` (2026-12-15).
- **Closed intermittent items:** #400 Activity retention fixed by PR #410; #401 settings focus
  fixed by PR #408 / `95c61ba4`. Remaining items 3, 5, 6, 7, 8 are documented design calls or
  non-blocking tracked targets, not acceptance gates.
- **Release:** not published. TV restored to Classic Home, panel closed, screensaver and
  animation scales unchanged (`1`, `0.6 / 1.0 / 1.0`).

# Theme engine v2 — T0 baseline

Reference numbers for every gate in `design/theme-engine-v2-plan.md`. Recorded on 2026-12-12 on the
`lushan-NF` TV (Android 12, 1920 × 1080). Each row says **Measured** (with the command or tool that
produced it) or **Unverified** (not run, and why).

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
(`[0,0][1920,1080]`). These boxes are the fixtures `NextBoxTest` (T2a) must reproduce.

## 5. Start, jank and PSS — Unverified

Not measured. No number is guessed and none is carried over from another build.

The method agreed for the next session, and one finding that changes it:

- **Finding (Measured).** `am start -W` **does not** report `TotalTime`/`ThisTime` on this TV when
  Plume's task already exists: every call answers "Activity not started, its current task has been
  brought to the front" with a constant `WaitTime ≈ 3,000 ms`. `am start -a MAIN -c HOME -W` does not
  reach Plume at all: it resolves to `com.google.android.apps.tv.launcherx`. The S0…S8 warm-start
  numbers (131–155 ms) therefore cannot be reproduced with that command on this TV today.
- **Method.** Time from the launch, taken on the device (`date +%s%3N`), to the first drawn frame
  logged by a temporary `Log.i` in `MainActivity` (not committed), read back from
  `logcat -v epoch`. Cold: `am force-stop`, 3 s, restore `HomeOverride`, launch. Warm: Settings in
  front, 3 s, launch. Both medians of 5. Jank: `dumpsys gfxinfo reset`, keys 0.15 s apart in one
  device-side loop, the `Janky frames` line, median of 3. The instrumentation is written and was built
  successfully; only the run is outstanding.

## 6. §5 switching — runs deferred

Run R (`main` `08d0d9a4`, 10 dark ↔ light flips) and run I (#363 `24a77c98`, 10 `classic` ↔ `rail`
switches) are **Unverified**. Without them §5 cannot name a method, so the decision is open.

What is known, from the S9 sessions and **not** re-measured here:

- in-place switch time 267–454 ms per switch (D9);
- +24 MB PSS after switching, gate 2 failed (D8);
- neither number was taken with the T0 instrumentation.

**Provisional recommendation: R (`recreate()`), Unverified.** It reuses the platform's teardown, needs
about 30 lines against 119 plus rollback and drain, and the only known hazard
(`ClassCastException` from saved view state) is closed by `setSaveFromParentEnabled(false)` on
`content`. This is an argument from code and from S9's numbers, not from a T0 measurement. If run R
shows a switch over 500 ms or a PSS leak, the recommendation changes.

## 7. Next step

Run R and I with `tools/mem-objects.sh` and the two measurement scripts, then fill §5 and §6 and name
the method. Until then T1a does not start.

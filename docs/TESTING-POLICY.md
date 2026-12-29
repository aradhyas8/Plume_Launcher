# Plume testing policy
CI is tiered so most changes never need the physical TV.

| Tier | Workflow | When | Blocking? |
|---|---|---|---|
| 1 Core | pr.yml | every PR, drafts included | yes: rules, unit tests, lint, release build; APK-size delta is reported and warns above 10 KB |
| 2 UI integration | ui-integration.yml | every PR; drafts and documentation-only changes skip the emulator. Ready PRs touching only non-default translation strings run the API 31 smoke test; all others, including unknown or shared files, run all checks on API 30 in two parallel jobs plus the API 31 smoke test | yes: required check; reports skipped (green, never pending) when no leg runs |
| 3 Performance | performance.yml | weekly schedule + manual | advisory report; APK size hard regression fails |
| 4 Release | release.yml | nightly on main + manual before a release + v* tags | yes: full regression, all UI checks on API 30 and 31, APK/AAB, manifest, artifact checks |

The UI integration classifier is `tools/ci/ui/pr-mode.sh`. It reads the pull request's event payload for draft state and the diff against the base branch, so making a draft ready (`ready_for_review`) and later pushes reclassify the PR.

Before a release, run release.yml by hand on the release commit and tag only when it is green. CI cannot test HDMI and tuner inputs, the Home button or mute from the remote. Check those on a TV with `ActivityTest`, once without a class name and once with `-e class dev.plume.ActivityTest#homePopupHomeSequence`.

Before a push, run the unit tests (`./gradlew testDebugUnitTest`). Leave the device checks that `tools/ci/ui/run-checks.sh` lists to CI, and mark the pull request ready so they start. Run a check locally only while you write it, when CI does not list it, or when CI shows a failure (see [Local emulator checks](#local-emulator-checks)). After a green run, read the emulator logs for `ADVISORY failures`: an advisory check does not turn the run red. `sh tools/gate.sh` (unit tests, lint, release build, pr-rules) is optional: the required CI jobs `checks` and `build` run the same four and block the merge when one fails.

Physical TV testing is required only when a change touches: D-pad/focus remapping behaviour, HDMI/tuner inputs, screensaver, app launch intents, boot/home intent handling, or anything the emulator cannot exercise (Fire OS quirks, real TvInputManager). Also spot-check on the TV before a release when tier 2 or 3 flagged anything. Pixel-perfect visual comparison stays manual and only for wallpaper/glass rendering changes. Never weaken a CI check to make a PR pass; discuss the check in an issue instead.

## Local emulator checks

`sh tools/tv-check.sh <Check> ["test name"]` runs one device check on the `plume-tv1080` emulator. With a test name it runs only the tests whose name contains that text; no match is a failure. It stops at the first failure and `--reset` removes Plume and its data first.

| Change | Check that covers it |
|---|---|
| Focus, D-pad, Home, theme switch | `EmulatorUiCheck` (with `--reset`) |
| Back | `BackCheck` |
| Ends of rows and lists | `ListEndsCheck` |
| Hold OK menus | `HoldSettingsCheck` |
| App actions in Rail and Reel | `ColumnActionsCheck` |
| Focus look, dialogs over Home, moving apps | `FocusStateCheck` |
| Theme parts, theme settings | `ThemePartsCheck` |
| Theme motion, layers, panels | `ThemeMotionCheck` |
| Theme states that follow focus | `ThemeFocusCheck` |
| Theme packages | `InstalledThemeCheck` |
| Premium page | `PremiumCheck` |
| Sizes, rows, layout | `LayoutFitCheck` |
| Cue settings and requests | `CueSettingsCheck` |
| Cue focus, keys, alerts over apps | `CueFocusCheck` |
| Settings text fields, PIN | `InputFocusCheck` |
| Screens kept in memory by background work | `BackgroundTaskRetentionCheck` |
| Icon packs, app pictures | `IconPacksCheck`, `AppPicturesCheck` |
| Wallpaper uploads, a covered video wallpaper, wallpaper preview | `WallpaperUploadsCheck`, `GalleryPreviewTest` |
| Card links, settings backup | `CardLinksCheck`, `SettingsTransferCheck` |
| What's new card | `WhatsNewCheck` |
| Mute from the remote | `MuteCheck` |

`tools/ci/ui/run-checks.sh` lists the checks that CI runs.

Setup, once per PC: create an AVD named `plume-tv1080` with the API 30 Android TV x86 image and the `tv_1080p` device, start it, and run `adb emu avd snapshot save plume-ready` so later starts are fast.

## Manual regression checks

These helper scripts test CI scripts that the workflows call, but no workflow runs the tests themselves. They are not part of the automatic PR tiers above. Run them by hand when changing the code they cover, and before merging such a change.

### Adb timeout regression test

Command: `bash tools/ci/test-adb-timeouts.sh` (`KEEP_WORK=1` keeps the temporary directory).

- Guards the per-call adb timeouts in `tools/ci/ui/run-checks.sh`, `tools/ci/upgrade/upgrade-check.sh` and `tools/ci/perf/measure.sh`. It uses a stub `adb` that hangs on instrument, pull and dumpsys, then checks that the patched scripts finish in bounded time, mark a timed-out check as failed, keep running later checks, and collect diagnostics. It also runs the original scripts from pinned pre-change commit `23f7bf73b04fe19a92c0dfb49f1c56084df0d581` and asserts that they still block until an outer 20s `timeout` kills them (exit code 124). For `measure.sh` it also checks the median, the worst, failed readings and that the frames of the launch are not counted.
- Prerequisites: GNU userland (`bash`, GNU `timeout`, GNU `sed` for `sed -i` without a backup suffix) plus `git` and standard Unix tools (`grep`, `mktemp`, `sleep`, `cmp`, `date`). BSD/macOS `sed` is not supported. No Android SDK, adb, emulator or device is needed. The pinned commit `23f7bf73b04fe19a92c0dfb49f1c56084df0d581` must exist in the local git history; a shallow clone must fetch it first (for example `git fetch --unshallow`), or the script exits with `FAIL: pinned baseline commit ... is not available`.
- Run when changing adb calls, timeout values or `ADB_*_TIMEOUT` overrides in those scripts, the figures of `measure.sh`, or `tools/ci/ui/collect-diag.sh`. Expect 30 PASS lines, `SUMMARY pass=30 fail=0`, and about 90s (three 20s outer timeouts are most of it; slower on Windows).

### Release baseline-tag regression test

Command: `bash tools/ci/release/test-prev-tag.sh`.

- Guards the baseline-tag, versionCode and permission logic (`prev_tag`, `version_code_check`, `permissions` and `gradle_field`) extracted from `tools/ci/release/validate-release.sh`, which `release.yml` uses to validate release artifacts. It builds a throwaway git repository and asserts that: the baseline is the newest `v*` tag excluding a tag on HEAD (the fixture tags are all reachable from HEAD); versionCode is skipped on a same-version development build and must increase for a release; an unchanged version on a tag build fails; permissions already present in the baseline tag are not reported as additions; and no tags skips the version check. It needs no host git history or tags of its own.
- Prerequisites: `bash` (the script uses bash features such as `local`, `declare -F` and process substitution; run it with `bash`, not `sh`), `git` (with `git init -b` support) and standard Unix tools (`sed`, `mktemp`, `comm`). It reads the sibling `tools/ci/release/validate-release.sh` unless `VALIDATE_RELEASE_SH` points elsewhere. No Android SDK, adb, emulator, device or network is needed.
- Run when changing `tools/ci/release/validate-release.sh` or its tag, versionCode or permission comparison logic. Expect 20 PASS lines, `RESULT: PASS (all assertions passed)`, and a runtime of a few seconds (~40–50 s on Windows Git Bash).

# Performance and compatibility CI

`.github/workflows/performance.yml` runs weekly (Mondays 06:00 UTC) and on
demand via `workflow_dispatch`.

## Jobs

- **report** — cheap, no emulator. `lintRelease`, release APK built at HEAD and
  at the default branch tip (git worktree, same as `pr.yml`). The **only hard
  gate** in this workflow: release APK growth over **100 KB** fails the job.
- **device-metrics** — Android TV API 30 emulator (KVM, x86). Installs the
  debug APK and measures with adb (`tools/ci/perf/measure.sh`):
  - cold start: `am start -W` TotalTime, 3 runs (`RUNS` changes it): every
    reading, the median and the worst
  - frames: `dumpsys gfxinfo` over a scripted KEYCODE_DPAD_* navigation, counted
    from after the launch
  - memory: `dumpsys meminfo` TOTAL PSS after navigation

A reading that adb did not give is `failed` and stays out of the median. Do not
compare with reports that still have `cold_start_ms_total`: they show the average
as the median, count a missing reading as 0, and their theme-switch figure never
switched a theme.

All thresholds are **report-only** except the APK size gate. A markdown table
goes to the step summary; raw key=value metrics upload as the
`device-metrics` artifact.

## Emulator limitations — read before comparing numbers

The emulator numbers are for **trend comparison between commits on the same
runner image, not absolutes**.

- **SwiftShader GPU.** Frame timings come from a software renderer; they are
  not comparable to real TV panels or GPUs. Jank percentages are only
  meaningful relative to other runs on the same setup.
- **Boot and first-run inflation.** Cold-start numbers include emulator
  warm-up effects; first runs after boot are slower than steady state. Do not
  compare a single number against a physical device.
- **No real decoder or panel pipeline.** Video decode, display pipeline, and
  refresh behaviour differ entirely from hardware.
- **TV input manager absent.** The emulator's D-pad handling is not the TV
  input framework; navigation timing here exercises app code only.

The **physical TV remains the authority** for launch feel and rendering. CI
numbers catch regressions in trend, not user-perceived quality.

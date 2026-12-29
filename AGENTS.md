# Agent instructions

Before changing a theme, a Home component, or shared TV UI:

1. Read `design/DESIGN-SYSTEM.md` for mandatory constraints and recommended standards.
2. Read `design/COMPONENTS.md` for existing component capabilities and limitations.

Keep runtime theme JSON at `app/src/main/assets/themes/<theme-id>/theme.json`. For a new theme, also follow the blueprint workflow in `design/DESIGN-SYSTEM.md`. Do not document proposals as existing capabilities; update `design/COMPONENTS.md` when a component capability changes.

## Pull requests

- Use draft PRs during development. A draft runs no emulator job, so mark the PR ready as soon as you need the emulator checks.
- Run targeted local testing before pushing: the unit tests, and what CI cannot cover.
- Batch review corrections; do not wait for CI after every intermediate push.

## Tests

- While fixing a failure, run only the failing test: `sh tools/tv-check.sh <Check> "<test name>"`.
- Before a push, run the unit tests (`./gradlew testDebugUnitTest`). Do not run a device check locally that `tools/ci/ui/run-checks.sh` lists: CI runs it on a clean emulator. This applies to `EmulatorUiCheck` and `InstalledThemeCheck` too.
- Run locally only what CI cannot cover: a new check while you write it, a test against a real local server, screenshots.
- Investigate a failure locally only when CI shows it, or when there is clear evidence of a regression. Do not repeat a failing check until it passes.
- Add a new device check to `tools/ci/ui/run-checks.sh` in the same PR. It starts as advisory.
- A green CI run can hide an advisory failure. Read the emulator logs of each run: look for `ADVISORY failures`, and for the result of each check in `advisory_checks`.
- Do not weaken or remove an existing test to make a PR pass.
- Never run the full emulator suite (`tools/ci/ui/run-checks.sh`) locally unless the user asks; CI runs it.
- A check that `tools/ci/ui/run-checks.sh` does not list has no cover in CI, so run it when you change what it covers.
- `tools/gate.sh` is optional; CI runs the same checks.
- Emulators render with `-gpu host`, also with `-no-window`. Leave `plume-tv1080` on, do not create another Android TV emulator, and never stop an emulator you did not start. Do not uninstall Plume, clear its data or run `gradlew --stop` between runs; when a check needs a fresh app (`EmulatorUiCheck`), use `--reset`.

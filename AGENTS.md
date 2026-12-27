# Agent instructions

Before changing a theme, a Home component, or shared TV UI:

1. Read `design/DESIGN-SYSTEM.md` for mandatory constraints and recommended standards.
2. Read `design/COMPONENTS.md` for existing component capabilities and limitations.

Keep runtime theme JSON at `app/src/main/assets/themes/<theme-id>/theme.json`. For a new theme, also follow the blueprint workflow in `design/DESIGN-SYSTEM.md`. Do not document proposals as existing capabilities; update `design/COMPONENTS.md` when a component capability changes.

## Pull requests

- Use draft PRs during development.
- Run targeted local testing before pushing: the failing test or affected checks, and the unit tests.
- Batch review corrections; do not wait for CI after every intermediate push.

## Tests

- While fixing a failure, run only the failing test: `sh tools/tv-check.sh <Check> "<test name>"`.
- Before a push, run the unit tests (`./gradlew testDebugUnitTest`) and each affected device check once: `sh tools/tv-check.sh <Check>`. The table in `docs/TESTING-POLICY.md` says which.
- Never run the full emulator suite (`tools/ci/ui/run-checks.sh`) locally unless the user asks; CI runs it.
- A check that `tools/ci/ui/run-checks.sh` does not list has no cover in CI, so run it when you change what it covers.
- `tools/gate.sh` is optional; CI runs the same checks.
- Emulators render with `-gpu host`, also with `-no-window`. Leave `plume-tv1080` on, do not create another Android TV emulator, and never stop an emulator you did not start. Do not uninstall Plume, clear its data or run `gradlew --stop` between runs; when a check needs a fresh app (`EmulatorUiCheck`), use `--reset`.

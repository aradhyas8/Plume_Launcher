# Agent instructions

## What to read

Read only what the task needs. List a document's headings first (`grep -n '^##' <file>`), then read the matching sections, not the whole file.

| Task | Read |
|---|---|
| Simple fix, file known | Nothing more: search for the symbol and read the code around it |
| Bug or change, file not known | The matching row of `design/CODE-MAP.md` |
| Theme JSON | The Capability index of `design/theme-format.md`, then the sections it names |
| Home component or shared TV UI | Its section in `design/COMPONENTS.md`; for a visible change also the matching sections of `design/DESIGN-SYSTEM.md`, always §11 (focus) and §14 (remote) |
| New component, theme key or other engine capability | The Capability index, `design/COMPONENTS.md` §7 and §9, `design/DESIGN-SYSTEM.md` §1 |
| New theme | The Capability index, `design/DESIGN-SYSTEM.md` §1 to §5, §11, §13, §14 and §16 (blueprint workflow) |
| CI or test rules | `docs/TESTING-POLICY.md` |

- **Mandatory** rules in `design/DESIGN-SYSTEM.md` apply even when the task does not need the whole document.
- Do not read `design/archive/`, `design/theme-engine-v2-*.md` or `docs/superpowers/` unless the task is about them. They are history.
- Do not read a large Kotlin file from start to end. Search first.
- Check that the checkout is current (`git fetch`, then compare with `origin/main`) before you trust its documents.

## Engine changes

- Before you propose engine code, check that the capability does not exist: the Capability index, then `design/COMPONENTS.md`, then a search for the key in `theme/ThemeSchema.kt`. Name what you checked in the proposal. Prefer a theme JSON solution.
- A PR that changes a capability updates its document in the same PR: theme keys, values and limits in `design/theme-format.md` (and its Capability index), component behaviour in `design/COMPONENTS.md`, moved or new entry points in `design/CODE-MAP.md`.
- Write each fact in one document and link to it. Name symbols, not line numbers.
- Do not document proposals as existing capabilities.
- Keep runtime theme JSON at `app/src/main/assets/themes/<theme-id>/theme.json`.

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

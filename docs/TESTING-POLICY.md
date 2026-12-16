# Plume testing policy
CI is tiered so most changes never need the physical TV.

| Tier | Workflow | When | Blocking? |
|---|---|---|---|
| 1 Core | pr.yml | every PR | yes: rules, unit tests, lint, release build; APK-size delta is reported and warns above 10 KB |
| 2 UI integration | ui-integration.yml | every PR; the emulator runs only when the app changed | yes: required check for app changes; reports skipped (green, never pending) otherwise |
| 3 Performance | performance.yml | weekly schedule + manual | advisory report; APK size hard regression fails |
| 4 Release | release.yml | v* tags + manual | yes: full regression, UI regression, APK/AAB, manifest, artifact checks |

Mandatory before asking for review: `sh tools/gate.sh` locally (unit tests, lint, release build, pr-rules).

Physical TV testing is required only when a change touches: D-pad/focus remapping behaviour, HDMI/tuner inputs, screensaver, app launch intents, boot/home intent handling, or anything the emulator cannot exercise (Fire OS quirks, real TvInputManager). Also spot-check on the TV before a release when tier 2 or 3 flagged anything. Pixel-perfect visual comparison stays manual and only for wallpaper/glass rendering changes. Never weaken a CI check to make a PR pass; discuss the check in an issue instead.

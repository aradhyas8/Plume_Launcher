# Contributing to Plume

Thanks for wanting to help. Plume is a small project with one maintainer, so this page explains what fits, what doesn't, and how to send a change that can be merged quickly.

## What Plume is

Plume is a minimal home screen for Android TV and Google TV. Every change is weighed against these principles:

- **Small and light.** A 0.6 MB APK, about 50–70 MB of RAM, no third-party libraries, no extra background services unless this guide lists them.
- **Simple home screen.** One calm screen with your apps and what you watch. Nothing competes for attention.
- **Yours, not ours.** No ads, no sponsored content, no analytics, no account.
- **Quiet on the network.** Plume only goes online for the things listed under [Privacy](README.md#privacy). Anything new that connects to the internet must be optional and off until the user turns it on.

## What's out of scope

These will be declined, however well they're built:

- Ads, analytics, crash reporting services, or accounts
- New third-party libraries or SDKs (AndroidX included)
- Services, workers or alarms that run while Plume isn't on screen. One exception: on a Fire TV, the Home button service sets a single alarm for "now" after each Home press, to skip Android's 5-second hold on app starts (see `HomeAlarm`). It fires once, and nothing repeats or waits in the background.
- Cue uses Android's notification listener only with permission for media sessions and alerts. A running countdown uses a one-shot alarm. Android can delay the alarm if Plume's process no longer runs.
- Online metadata services that need an API key, apart from the existing optional TMDB artwork lookup (off unless you add a key)
- Rows, widgets or sections that copy the scrolling layouts of other launchers

More of your own content on the home screen, such as Up next or more of Continue Watching, is welcome as a design first. Open a feature request that shows how it keeps the screen calm. A clear description is enough; sketches and mockups help.

Not sure if an idea fits? Open a feature request first and ask. That's much cheaper than finding out after the code is written.

## Before you start

- **Bug fixes:** go ahead and open a pull request. Link the issue if there is one.
- **Features:** open a [feature request](../../issues/new/choose) first and wait for a reply. Pull requests for features that weren't discussed may be closed.
- **Translations:** see [Translations](#translations) below.

## Pull requests

Every pull request runs the CI tiers described in [docs/TESTING-POLICY.md](docs/TESTING-POLICY.md); before a push, run `./gradlew testDebugUnitTest` and the device checks your change affects, and check the policy before scheduling physical TV testing.

- **One change per pull request.** A translation, a bug fix and a new menu are three pull requests. Mixed pull requests are hard to review and will be asked to split.
- **Keep the diff small.** Match the style of the code around your change. Don't reformat or reorganise code you aren't changing.
- **Test on a real TV** (or an Android TV emulator if you have no TV) and say which device and Android version you used.
- **Mention size and memory changes.** If your change adds resources or keeps things in memory, give the APK size before and after.
- **No new permissions** without discussing them in an issue first.

### Licence of your contribution

Plume itself is published under [GPL-3.0](LICENSE). By sending a pull request, you agree to these terms for your change:

- You wrote the change, or you have the right to submit it. If a part comes from another project, name that project and its licence in the pull request.
- You keep your copyright, and you license your change to everyone under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).
- Plume includes your change as part of a GPL-3.0 app. The project can also use it under other terms that Apache 2.0 allows.

These terms apply to code, translations, documentation, and artwork. Tick the box in the pull request form to accept them. A check on the pull request fails until you do. Contributions merged before these terms stay under GPL-3.0.

## Translations

Translations are welcome. Shipping every language costs very little: each language adds a few KB to the APK and no memory, because Android only loads the strings for the language the TV is set to.

- A translation pull request adds or edits **only** `app/src/main/res/values-<code>/strings.xml`, for example `values-it/strings.xml`. No code changes, no new features. The [licence terms](#licence-of-your-contribution) are the same as for code.
- Translate every string in `app/src/main/res/values/strings.xml`. Keep placeholders such as `%1$s` and `%d` exactly as they are.
- Keep text short. TV screens are read from across the room, and long labels get cut off.
- Run `python3 tools/lang.py check` before you send it: it lists the keys your language lacks, the keys it has that English does not, and the texts whose `%s` or `%d` markers differ from English. If your pull request adds a string to `values/strings.xml`, run it too and say in the description which languages were not translated.
- If you add a language, please say whether you're happy to be asked about new strings later. Languages that fall far behind may be removed.

Some of Plume's text still lives in the Kotlin code instead of `strings.xml`. Please don't move strings into `strings.xml` inside a translation pull request; open an issue instead, so the move happens once for every language.

## Reporting bugs

Use the [bug report form](../../issues/new/choose). The TV model, Android version and Plume version matter most, because many problems only happen on one manufacturer's TVs. A photo or video of the screen helps a lot.

## Diagnostic tools

The `tools/` directory contains helper scripts for testing:

- `tools/plume-install.sh`: sets Plume up over adb for the kind of TV it finds (Fire TV, Google TV, Android TV), asks before it changes anything, checks each change, and puts back what it changed with `--undo` (not the APK). See [Automated setup from a computer](https://plumelauncher.xyz/setup/#adb-script). `tools/plume-install-test/run.sh` tests it against a fake `adb`.
- `tools/tv-check.sh`: builds, installs and runs one device check, or one test of it, on an Android TV emulator. See [Local emulator checks](docs/TESTING-POLICY.md#local-emulator-checks).
- `tools/plume-firetv-probe.sh`: collects Home button events and logs on Fire TV without changing settings. See [#87](../../issues/87).
- `tools/ci/test-adb-timeouts.sh`: manual regression check for the adb timeouts in the emulator CI scripts. Run `bash tools/ci/test-adb-timeouts.sh`; needs GNU userland (`bash`, GNU `timeout`, GNU `sed`), standard Unix tools, `git`, and pinned commit `23f7bf73b04fe19a92c0dfb49f1c56084df0d581` in local history (a shallow clone must fetch it). Uses a stub `adb`, so no device is needed. See [Manual regression checks](docs/TESTING-POLICY.md#manual-regression-checks).
- `tools/ci/release/test-prev-tag.sh`: manual regression check for the baseline-tag, versionCode and permission logic in `tools/ci/release/validate-release.sh`. Run `bash tools/ci/release/test-prev-tag.sh`; needs `bash` (not `sh`), `git` and standard Unix tools, uses a throwaway repo, and needs no device, host tags or full history. See [Manual regression checks](docs/TESTING-POLICY.md#manual-regression-checks).

Neither CI regression helper is invoked by a workflow; they are manual checks, not part of the automatic PR tiers in [docs/TESTING-POLICY.md](docs/TESTING-POLICY.md).

## Building

See [Building from source](README.md#building-from-source) in the README.

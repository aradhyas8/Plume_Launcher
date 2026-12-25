<p align="center">
  <img src=".github/readme/readme-plume-icon.png" alt="Plume logo" width="112">
</p>

<h1 align="center">Plume Launcher</h1>

<p align="center">
  <strong>A calm, ad-free home screen for Android TV and Google TV.</strong>
</p>

<p align="center">
  <a href="https://plumelauncher.xyz/"><strong>Website</strong></a>&nbsp;&nbsp;&nbsp;
  <a href="https://play.google.com/store/apps/details?id=dev.plume"><strong>Google Play</strong></a>&nbsp;&nbsp;&nbsp;
  <a href="https://github.com/aradhyas8/Plume_Launcher/releases/latest/download/Plume.apk">Download APK</a>&nbsp;&nbsp;&nbsp;
  <a href="https://plumelauncher.xyz/setup/">Setup guide</a>&nbsp;&nbsp;&nbsp;
  <a href="https://plumelauncher.xyz/using-plume/">User guide</a>&nbsp;&nbsp;&nbsp;
  <a href="CHANGELOG.md">Changelog</a>
</p>

<p align="center">
  <a href="https://play.google.com/store/apps/details?id=dev.plume"><img alt="Get it on Google Play" src="https://img.shields.io/badge/Google%20Play-Install-3ddc84?logo=googleplay&logoColor=white"></a>
  <a href="https://github.com/aradhyas8/Plume_Launcher/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/aradhyas8/Plume_Launcher?label=release"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3ddc84">
  <img alt="APK size" src="https://img.shields.io/badge/APK-0.6%20MB-blue">
  <a href="https://github.com/aradhyas8/Plume_Launcher/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/aradhyas8/Plume_Launcher/total"></a>
  <a href="LICENSE"><img alt="GPL-3.0 License" src="https://img.shields.io/github/license/aradhyas8/Plume_Launcher"></a>
</p>

<p align="center">
  <a href="https://plumelauncher.xyz/"><img src=".github/readme/home-dunes-dark-frosted.webp" alt="Plume home screen with Sossusvlei Dunes wallpaper, dark theme and frosted glass tiles" width="100%"></a>
</p>

<p align="center"><em>Sossusvlei Dunes wallpaper with frosted glass</em></p>

Plume keeps the useful parts of TV — your apps and Continue Watching — without sponsored rows, accounts, or tracking.

## Features

- **Glass design.** Tiles, cards, and settings in Clear, Frosted, or solid finishes. The selected tile rises, and text and icons adapt to any wallpaper.
- **Wallpapers and screensavers.** 250+ Apple, Amazon, and NASA scenes for wallpaper or screensaver, Bing's daily photo, your own photos or video, and a Gallery screensaver. Scenes download only when chosen.
- **Continue Watching.** Watch Next plus app channels such as Stremio and Nuvio, shown mixed, by title, or per channel.
- **Cue and Recent apps.** Music, timers, alerts, rain, live scores, and optional alerts over other apps, plus up to 12 recent apps with optional previews on Android 11+.
- **Apps, your way.** Three tile sizes, monochrome, colour, or banner styles, icon packs, custom pictures, reorder/hide/sort, and PIN lock.
- **Home and remote.** Home button support where available, remappable keys, HDMI inputs from the top bar, and hold Home for the Google TV dashboard.
- **Small and easy to update.** About 0.6 MB, no third-party libraries, and updates from Google Play or, in the GitHub version, from inside Plume.

## Install

Plume requires Android TV or Google TV on **Android 8.0 or newer**. On Fire TV, only Android-based Fire OS 7 or later is supported; Fire OS 5, Fire OS 6, and Vega OS are not. Check [Amazon's device list](https://developer.amazon.com/docs/device-specs/identify-fire-tv-devices.html) for your model.

- **Google Play:** search for **Plume Launcher** on your TV, or open the [listing](https://play.google.com/store/apps/details?id=dev.plume) on a phone or computer and choose your TV.
- **Fire TV, or no Google Play:** in the Downloader app, enter **`2125356`**. It always points to the latest GitHub release.
- **USB or adb:** get the [latest APK](https://github.com/aradhyas8/Plume_Launcher/releases/latest/download/Plume.apk) from [GitHub Releases](https://github.com/aradhyas8/Plume_Launcher/releases). Copy it to a USB drive, or run `adb install Plume.apk`. Scripted setup: [adb setup](https://plumelauncher.xyz/setup/#adb-script).

Open Plume from your apps, allow **TV listings** for Continue Watching, then follow the [setup guide](https://plumelauncher.xyz/setup/) to configure Home. It covers Android 13+ restrictions, Xiaomi TV, Fire TV limits, and returning to the stock launcher.

Both versions are the same app with a few differences: the Google Play version updates through Google Play, and cannot show photos stored on the TV or app window previews. See [Google Play or GitHub version](https://plumelauncher.xyz/setup/#versions).

> [!WARNING]
> **Keep the stock launcher enabled.** Disabling it can break setup screens, input switching, or startup. Use the Home app choice or Plume's Home button service instead. The Accessibility service covers the stock Home screen; it does not replace or remove it.

## Documentation

Detailed instructions live on the [Plume website](https://plumelauncher.xyz/).

| Topic | Guide |
|---|---|
| Install and Home button | [Setup guide](https://plumelauncher.xyz/setup/) |
| Apps, Continue Watching, remote keys, Recent apps | [Using Plume](https://plumelauncher.xyz/using-plume/) |
| Wallpapers and screensavers | [Wallpapers and screensavers](https://plumelauncher.xyz/wallpapers-and-screensavers/) |
| App icon packs | [Icon packs](https://plumelauncher.xyz/icon-packs/) |
| Move settings to another TV | [Backup and restore](https://plumelauncher.xyz/backup-and-restore/) |

## Privacy

Plume has no account, ads, or analytics and no server of its own. Settings, recent apps, and previews stay on the TV. Online requests support features in use, including update checks in the GitHub version and Bing's daily wallpaper, plus optional Continue Watching posters, weather, Cue scores, and wallpaper downloads; the [privacy policy](https://plumelauncher.xyz/privacy.html) lists services, permissions, and on-device data.

## Contributing

Plume is maintained by [@aradhyas8](https://github.com/aradhyas8), with help from [contributors](https://github.com/aradhyas8/Plume_Launcher/graphs/contributors). Bug reports, translations, design ideas, and pull requests are welcome.

Read [CONTRIBUTING.md](CONTRIBUTING.md) first: new features need an issue, new dependencies are out of scope, and one change per pull request keeps review simple. Bug fixes and translations can go straight to a pull request; say which TV and Android version you tested on. [Open issues](https://github.com/aradhyas8/Plume_Launcher/issues).

## Building from source

```sh
git clone https://github.com/aradhyas8/Plume_Launcher.git
cd Plume_Launcher
./gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/release/`. Without a `keystore.properties` file, release builds use your local debug key, which is fine for installing your own build.

## Credits

Full attribution for screensaver paintings, the wallpaper pack, Aerial Views/NASA scenes, app logos, icons, and the clock font is in [CREDITS.md](CREDITS.md).

## License

Copyright (C) 2026 aradhyas8

Plume Launcher is free software, released under the [GNU General Public License v3.0](LICENSE). Any distributed version, modified or not, must also be released under GPL-3.0 with its full source code.

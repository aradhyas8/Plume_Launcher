<p align="center">
  <img src=".github/readme/readme-plume-icon.png" alt="Plume logo" width="112">
</p>

<h1 align="center">Plume Launcher</h1>

<p align="center">
  <strong>A calm, ad-free home screen for Android TV and Google TV.</strong><br>
  Your apps, your shows, and the picture you like — without sponsored rows or an account.
</p>

<p align="center">
  <a href="https://plumelauncher.xyz/"><strong>Website</strong></a> ·
  <a href="https://plumelauncher.xyz/setup/">Setup guide</a> ·
  <a href="https://plumelauncher.xyz/using-plume/">User guide</a> ·
  <a href="https://plumelauncher.xyz/privacy.html">Privacy</a> ·
  <a href="https://github.com/aradhyas8/Plume_Launcher/releases">Releases</a>
</p>

<p align="center">
  <a href="https://github.com/aradhyas8/Plume_Launcher/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/aradhyas8/Plume_Launcher?label=release"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3ddc84">
  <img alt="APK size" src="https://img.shields.io/badge/APK-0.6%20MB-blue">
  <a href="https://github.com/aradhyas8/Plume_Launcher/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/aradhyas8/Plume_Launcher/total"></a>
  <a href="LICENSE"><img alt="GPL-3.0 License" src="https://img.shields.io/github/license/aradhyas8/Plume_Launcher"></a>
</p>

<p align="center">
  <a href="https://plumelauncher.xyz/"><img src=".github/readme/home-dunes-dark-frosted.webp" alt="Plume home screen with Sossusvlei Dunes wallpaper, dark theme and frosted glass tiles" width="100%"></a>
</p>

<p align="center"><em>Sossusvlei Dunes · Dark theme · Frosted glass</em></p>

Plume replaces the stock TV home screen with the parts people actually use: a clean app row and Continue Watching. No ads, no sponsored rows, no account, and no tracking.

## Features

- **Glass design.** Clear, Frosted, or solid tiles and cards. The selected tile rises out of its row, and text and icons adapt to stay readable on any wallpaper.
- **Wallpapers and screensavers.** 250+ Apple, Amazon, and NASA scenes, Bing's photo of the day, your own photos or live video, and a public-domain gallery screensaver. [Browse the options](https://plumelauncher.xyz/wallpapers-and-screensavers/).
- **Continue Watching.** Android TV's Watch Next list plus app channels such as Stremio and Nuvio. Show all sources in one row, or switch by title or per channel.
- **Cue at a glance.** Music, timers, alerts, rain, and live scores in a compact glass tile, with optional alerts over other apps.
- **Apps, your way.** Monochrome, colour, or banner tiles in three sizes; icon packs; custom app pictures; reorder, hide, or sort by use; PIN-locked layout.
- **Home button and remote.** Open Plume from Home where supported — hold Home for the Google TV dashboard — remap remote keys, and switch HDMI inputs from the top bar.
- **Recent apps.** Press Home twice, or use the All apps icon, to switch between up to 12 recent apps, with optional app window previews on Android 11+.
- **Small and self-updating.** About 0.6 MB, no third-party libraries, and updates from GitHub.

## Install

Plume requires Android TV or Google TV on **Android 8.0 or newer**. Fire TV support requires Android-based Fire OS 7 or later; Fire OS 5, Fire OS 6, and Vega OS are not supported. Check [Amazon's device and OS list](https://developer.amazon.com/docs/device-specs/identify-fire-tv-devices.html) for your model.

- **Download:** get the [latest APK](https://github.com/aradhyas8/Plume_Launcher/releases/latest/download/Plume.apk) from [GitHub Releases](https://github.com/aradhyas8/Plume_Launcher/releases).
- **On your TV:** in Downloader, enter **`2125356`**. It always points to the latest release.
- **USB or adb:** copy the APK to a USB drive, or run `adb install Plume.apk`. For scripted setup from a computer, see [adb setup](https://plumelauncher.xyz/setup/#adb-script).

Open Plume, allow **TV listings** when asked (Continue Watching needs it), then follow the [setup guide](https://plumelauncher.xyz/setup/) to make Home open Plume. The guide covers Google TV, Android 13+ restrictions, Xiaomi TV, Fire TV limits, and returning to the stock home screen. Plume is in Google Play testing; GitHub is the official download source for now.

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
| Privacy and permissions | [Privacy policy](https://plumelauncher.xyz/privacy.html) |

## Privacy

Plume has no account, no ads, and no analytics. Settings, recent apps, and preview images stay on the TV; online requests only serve features you choose. The [privacy policy](https://plumelauncher.xyz/privacy.html) lists every service, permission, and on-device item.

## Contributing

Plume is maintained by [@aradhyas8](https://github.com/aradhyas8) and shaped by its [contributors](https://github.com/aradhyas8/Plume_Launcher/graphs/contributors). Bug reports, translations, design ideas, and pull requests are welcome.

Read [CONTRIBUTING.md](CONTRIBUTING.md) before opening an issue or pull request. Plume stays small on purpose: new features need an issue first, and new dependencies are out of scope. See also [open issues](https://github.com/aradhyas8/Plume_Launcher/issues), [translation guidance](CONTRIBUTING.md#translations), and the [contributors graph](https://github.com/aradhyas8/Plume_Launcher/graphs/contributors).

## Building from source

```sh
git clone https://github.com/aradhyas8/Plume_Launcher.git
cd Plume_Launcher
./gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/release/`. Without a `keystore.properties` file, release builds are signed with your local debug key, which is fine for installing your own build.

## Credits

- **Screensaver paintings** (public domain, scans via Wikimedia Commons; files in [`screensaver/`](screensaver)): Frederic Edwin Church (*The Heart of the Andes*, *The Icebergs*, *Chimborazo*, *Cotopaxi*); Ivan Shishkin (*Rye*); Jasper Francis Cropsey (*Autumn on the Hudson River*); Martin Johnson Heade (*Thunder Storm on Narragansett Bay*).
- **Wallpaper pack:** ten 3840 × 2160 WebP images in [`wallpapers/`](wallpapers), available as an optional 14.9 MB download: Alpine Dawn, Forest Mist, Coastal Dusk, Autumn Canopy, Arctic Aurora, Sand Dunes, Aerial River, Ocean Reef, Cherry Blossom, and Moonlit Ridge.
- **Aerial Views:** the Apple Aerial scene list comes from the [Aerial Views](https://github.com/theothernt/AerialViews) project (GPL-3.0). Plume's Aerial Views screensaver is not part of that app. NASA scenes: NASA Goddard Space Flight Center Scientific Visualization Studio and Earth Observatory.
- **App logos:** [Simple Icons](https://simpleicons.org) (CC0). All trademarks belong to their respective owners.
- **HDMI input and settings icons:** [Material Symbols](https://fonts.google.com/icons) by Google (Apache 2.0).
- **Clock font:** Fraunces subset (SIL Open Font License 1.1).

## License

Copyright (C) 2026 aradhyas8

Plume Launcher is free software, released under the [GNU General Public License v3.0](LICENSE). You may use, modify and redistribute it, but any distributed version, modified or not, must also be released under the GPL-3.0 with its full source code.

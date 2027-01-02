# Plume code map

Where each feature lives and where to start reading. Use it to pick a file, then search for the symbol; do not read
whole files. What a feature can do is in [COMPONENTS.md](COMPONENTS.md), theme keys are in [theme-format.md](theme-format.md).

Paths are under `app/src/main/java/dev/plume/`. Unit tests are in `app/src/test/`, device checks in `app/src/androidTest/`.
No line numbers here: they go stale.

## Architecture

- Plume is one Activity, `MainActivity`, with native Views built in code. There is no Compose and no dependency injection.
- Most feature code is an extension function on `MainActivity` (`internal fun MainActivity.loadWallpaper`) in the
  feature's package. Objects that hold state (`AppRow`, `TopRow`, `WatchRow`, `CueView`, `Parts`) get the Activity.
- Settings are `SharedPreferences`. `home/Props.kt` decides between a theme's value, its lock and the user's value.
- A theme is data: `theme/` parses it into a `Pack` of `Node`s and `home/` draws it. Kotlin does not test for a theme's id,
  except for Classic as the fallback.

| Package | Owns |
|---|---|
| (root) | `MainActivity`: lifecycle, key routing, theme swap. Also services, receivers and the crash guard |
| `theme/` | Theme file model, parser, schema, packages, storage |
| `home/` | Home building, components, parts, focus movement, menus, app and show data |
| `cue/` | Music, timers, alerts, sports, weather pill; the overlay over other apps |
| `settings/` | Settings panel and pages, PIN, backup, theme gallery, Premium page |
| `wallpaper/` | Wallpaper sources, loading, pickers, uploads, video |
| `ui/` | Shared look: `Look`, glass, baked pictures, labels, scrollers |
| `allapps/` | All apps and Recent apps |
| `setup/`, `remote/`, `screensaver/`, `update/` | Home button setup, key remapping, screensaver, updates |

## Runtime flow

**Start and theme.** `MainActivity.onCreate` → `themeGuard` (crash fallback) → `loadHome` → `readTheme` →
`readThemeFallback` → `ThemeFile.parse` → `Pack`. Then `buildHome` → `HomeBuilder.buildHome` → `buildNode` for each node:
`componentBlock` draws a component and `Parts.leaf` draws a part. `Parts` exists only when `Pack.custom` is true.
`setUpRows` and `wireRows` connect the components, `applyTheme` sets the colours, `loadWallpaper` the picture.

**Theme or theme setting changes.** `showPack` → `swapHome` replaces Home in place; if it cannot, `recreate()`.
`refreshShared` does this when a theme reads a Plume setting that changed.

**Key press.** `MainActivity.dispatchKeyEvent` → `routeKey` → `homeNav` → `navFlow` → `nextBox` picks the nearest box.
Inside a component, its own step function decides first (`appStep`, `watchStep`, `layerStep`).

**Action.** A theme control or top-bar icon → `runAction`. Hold OK → `fireHold` → `onHold`.

## Features

| To change | Start at | Tests |
|---|---|---|
| Position and size of any Home node | `home/HomeBuilder.kt` `layoutParams`, `gravityBits`; the values are in the theme's `theme.json` | `ChildRoomTest`, `LayoutFitCheck` |
| Clock, date | `HomeBuilder.clockBlock`, `home/Clock.kt`, `home/Appearance.kt` `clockFace`, `clockSize` | `ClockFormatTest`, `PropsTest` |
| App tile size, columns | `home/AppRow.kt` `renderApps`, `rowTileWidth`, `itemWidth`, `fitColumns` | `ItemWidthTest`, `FitAcrossTest` |
| App tile look, icons, banners | `home/Tiles.kt` `appTile`, `style`; `home/IconPacks.kt`, `home/AppPictures.kt` | `IconStyleTest`, `IconPacksTest` |
| Which apps are on Home, order | `home/Apps.kt` `rowApps`, `inRow` | `AppsTest`, `LauncherAppsTest` |
| Show cards | `home/WatchRow.kt` `showWatchNext`, `cardWidth`; `home/Carousel.kt`; layers in `home/Layers.kt`; the theme's own cards in `home/CardsView.kt` `ThemeCards` | `CarouselTest`, `LayersTest`, `CardsFitCheck` |
| Show data, sources | `home/Watch.kt`, `home/ShowRows.kt` | `WatchTest`, `ContinueWatchingTest`, `ShowRowsTest` |
| Top bar | `home/TopRow.kt`, order in `home/TopBar.kt` | `TopBarTest` |
| Hold menus | `home/HoldMenus.kt` `onHold`, `popupMenu`, `holdMenu`; `home/ColumnActions.kt` | `HoldMenuGeometryTest`, `HoldSettingsCheck`, `ColumnActionsCheck` |
| Focus movement | `home/HomeNav.kt`, `home/NextBox.kt` | `NavFlowTest`, `NextBoxTest` |
| Focus after a rebuild | `home/HomeRef.kt` `restoreHomeRef` | `HomeRefTest`, `FocusStateCheck` |
| Focus lift, glass plate | `home/Tiles.kt` `style`, `ui/Look.kt` `Focus`, `ui/Glass.kt` | `FocusClearanceTest`, `GlassTest` |
| Colours, text over the wallpaper | `ui/Look.kt` `lookOf`, `home/Appearance.kt` `applyTheme`, `home/Ink.kt` | `LookTest`, `InkTest` |
| Theme keys, limits, errors | `theme/ThemeSchema.kt`, `theme/ThemeFile.kt`, model in `theme/Node.kt` and `theme/Values.kt` | `ThemeFileTest`, `BundledPacksTest`, `SamplePacksTest` |
| Theme parts, lists, panels | `home/Parts.kt`, `home/ItemList.kt`, `home/Panels.kt` | `PartsTest`, `ItemListTest`, `ThemePartsCheck` |
| Live values, actions | `home/HomeData.kt`, `home/HomeActions.kt` | `HomeDataTest`, `ValuesTest` |
| Theme motion | `home/Motion.kt` | `MotionTest`, `ThemeMotionCheck` |
| Theme install, fallback | `theme/ThemePackage.kt`, `theme/ThemeAssets.kt`, `theme/ThemeStore.kt`, `ThemeCrashGuard.kt` | `ThemePackageTest`, `ThemeInstallTest`, `ThemeStoreTest` |
| Theme gallery, theme settings | `settings/ThemeGallery.kt` `openThemes`, `settings/ThemeSettings.kt` `showThemeSettings` | `ThemeSettingsTest`, `ThemePickerTest` |
| Settings panel, rows | `settings/SettingsPanel.kt` `renderSettings`, `settings/Rows.kt` `settingsRow`; wide view in `settings/WideSettings.kt` | `EmulatorUiCheck` |
| PIN, text fields | `settings/LockPages.kt` `unlock`, `settings/Rows.kt` `textField` | `PinTest`, `InputFocusCheck` |
| Backup | `settings/SettingsTransfer.kt`, `settings/Backup.kt` | `SettingsTransferTest` |
| Cue pill and card | `cue/CueView.kt`, `cue/CueViews.kt`, model in `cue/Cue.kt` | `CuePickTest`, `CueFocusCheck` |
| Cue sources | `cue/CueTimers.kt`, `cue/CueSports.kt`, `cue/CueWeather.kt`, `cue/CueAlerts.kt`, `MediaListener.kt` | the matching `Cue…Test` |
| Cue over other apps | `cue/CueOverlay.kt` | `CueOverlayTest` |
| Wallpaper | `wallpaper/WallpaperLoad.kt` `loadWallpaper`, `wallpaper/Pickers.kt` `pickWallpaper`, `wallpaper/VideoWallpaper.kt` | `WallpaperPackTest`, `VideoScenesTest` |
| Show picture as wallpaper, content behind a skyline | `wallpaper/Cover.kt`, `wallpaper/Skyline.kt` | `CoverTest`, `SkylineTest` |
| All apps, Recent apps | `allapps/AllApps.kt`, `allapps/RecentApps.kt` | `DrawerTileTest`, `RecentAppsTest` |
| Home button and setup | `HomeOverride.kt`, `setup/HomeSetupFlow.kt` `startHomeSetup`, `setup/HomeWatch.kt` | `HomeWatchTest` |
| Remote keys | `remote/Remap.kt`, `remote/KeyPages.kt` | `RemapTest` |
| Screensaver | `Gallery.kt` `GalleryDream`, `screensaver/` | `ScreensaverTimingTest` |
| Updates | `update/UpdateFlow.kt` `checkUpdate` | `VersionTest`, `WhatsNewCheck` |

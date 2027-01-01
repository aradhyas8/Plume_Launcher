# Changelog

Plume shows the section for its own version in **Plume settings → Updates** after an update.
After an update, a card on the home screen shows the first 6 entries. Put the 6 most interesting changes first. Put small fixes last, as plain lines.
The build stops if `versionName` has no section here.

Write every entry in ASD-STE100 Simplified Technical English:

- Write one idea in each sentence. Use 20 words or fewer in each sentence.
- Use the active voice and the present tense.
- Write instructions as commands: "Select **Updates**", not "**Updates** can be selected".
- Use one word for one thing. Use the names that Plume shows on the screen.
- Start each entry with "- ". Plume shows each entry as one item. It removes `**` marks.

Put changes that are not released under `## Unreleased`. Rename that heading to the version number when you release.

## Unreleased

- A new setup shows you how to make Home open Plume. Your apps stay on the screen during setup.
- Choose from three photos for Home: **Arctic Aurora**, **Moonlit Ridge** and **Coastal Dusk**.
- A new install starts with the dark look, colour icons and **Frosted** glass.
- Plume offers **Continue Watching** after you use two apps. Select **Show it** or **Not now**.
- Select **Finish setup** in **Plume settings** to continue setup after **Not now**.
- Fixed: the setup ADB commands now include the line that Android 14 needs.
- In themes that show one row of apps at a time, select how many rows Home has with **App rows**. A short last row follows **Row position**.
- **Cue** has a new solid look. Each item has its own colour, and the selected button is white.
- A theme can read if a small menu is open and the names of the inputs that are on. It can read if a show has started.
- A theme can change its space, shape and focus values with a setting.
- A theme can start, add to, pause, resume and stop a timer from a control.
- A theme can read if a timer is `none`, `running`, `paused` or `done`.
- A theme can read the song title and artist, its progress and its cover, and can play or pause and skip songs in themes that show Cue.
- **Plume Classic** has new **Theme settings**: Home layout, App rows, Tile shape, Tile spacing, Focus, Clock look, Clock position and Control centre tiles.
- Select **Home layout** to select Classic, Shows first, Split, Wallpaper, Centred or Apps only.
- The top bar has a **Control centre** button. It opens Timer, Inputs, Network and music controls.
- In the Classic layout, hold **OK** on an app and select **Group**. Select Watch, Music or Games.
- A theme can show named app groups in one row, with a name above each group and a wide gap between groups.
- In those themes, hold **OK** on an app and select **Group**. Select a group or **No group**.
- A backup keeps app groups.
- A theme can read Plume's icon style, row size, clock size, clock face and wallpaper settings; changing them is never blocked.
- A theme can change its layout on large screens, and can turn one of its settings off while another has a certain value.
- A theme can put layered show cards on a vertical axis and move them with Up and Down.
- A small VPN icon shows beside the network icon while a VPN is active.
- Select **Recent apps** in **All apps** to open **Recent apps**. **Back** returns to **All apps**.
- **All apps** lists apps in alphabetical order.
- A theme can draw **All apps** as a floating sheet with its own app item and columns. **Down** opens **All apps** on the last line of apps only in themes that choose it.
- **Theme packs.** Give your home screen a new layout. Select **Style → Themes**, then select **Rail** or **Wall**.
- **Rail** puts your apps in a column on the left. **Continue Watching** sits on the right.
- **Wall** shows your apps in a grid. Press Down to see **Continue Watching**.
- A theme can add its own choices to **Plume settings**.
- A theme pack can bring up to three TrueType fonts for its text.
- A theme can change the space between letters in its text.
- A theme can set the focused settings row to `solid` or `white`.
- `solid` uses a white plate in dark mode, and a dark plate with light text in light mode.
- `white` uses a white plate with dark text in light mode and dark mode.
- Light and dark now change without a restart of the home screen. Your place in **Plume settings** stays.
- Hold **OK** on any item on the home screen to open **Plume settings**.
- Hold **OK** on a control in a theme: the menu has **Theme settings** and **Clock & weather** when they apply. A control that opens a panel opens it.
- In themes built from parts, holding **OK** on an app, a show or a control gives each menu item an icon.
- A theme can place a hold menu beside the held item with `style.menus: "beside"`.
- The help QR code on the Home setup screen opens the setup guide on the Plume website.
- Fixed: layered show cards moved to the wrong side in a right-to-left language.
- Fixed: an icon pack you selected could be lost when an app updated at the same moment.
- Fixed: a photo you selected as wallpaper could be missing after the TV restarted.
- The selected button in **Cue** is now a solid shape. You can see it from the sofa.
- The PIN box and the text box that you use are now solid. You can always see where you type.
- The timer page tells you when the number of minutes is not correct.
- Fixed: **Back** did not close **Cue** on the home screen.
- Fixed: a new alert could replace the item you had open in **Cue**, and **OK** could press the wrong button.
- Fixed: a show in **Continue Watching** could open in the browser. It now opens in its own app.
- Fixed: an app that you turned off in **From apps** also lost its channels. **From apps** now changes Watch Next only. To hide a channel, select **Channels**.
- **From apps** now tells you to select **Channels** to turn on app channels like Recommended.
- Fixed: the upload page on your phone did not always say why the TV refused a file.
- Focus now stops at the last app in the row, and at the top and bottom of a **Plume settings** page. It does not jump to the other end.
- Fixed: on Android 16, **Back** left Plume. It now closes the menu that is open, and does nothing on the home screen.
- Fixed: 4K wallpapers were black on some Hisense TVs.
- Fixed: the **New in Plume** card could disappear just after an update. It now stays until you close it.
- Fixed: on Fire TV, the Amazon home screen sometimes stayed open after the TV woke up.
- Fixed: the **Apps** button on the remote did nothing on some TVs. It now opens **All apps** in Plume. To change it, select **Remote keys**.
- Fixed: custom remote shortcuts could wait 30–40 seconds after startup. They now work as soon as Home opens.
- Only the message card looks selected while it is open. The app behind it stays quiet.
- An app that you move keeps its full colour and rises above the other apps.
- Fixed: the selected app covered the date when **Size** was **Largest**.
- Hold **OK** on an app in **Rail** or **Reel**: its actions take the place of the app column, and your shows stay in view.
- The selected row in **Plume settings** is easier to see. Rows fade out at the edge of the list.
- Fixed: **Clear all** in **Recent apps** now clears every app in the history, including apps past the 12 windows on screen.
- An app that you remove from **Recent apps** starts a fresh task the next time Plume opens it, where Android allows.
- Fixed: on Fire TV, **All apps** and **Recent apps** no longer show Home or Quick Parameters. **All apps** now shows Amazon Silk.
- **Add new apps to Home** is on by default. Turn it off to show new apps only in **All apps**.
- Select **Licences** in **Plume settings** to read the licences and find the source code.
- A theme pack that crashes twice in 10 minutes is replaced by **Classic** at the next start.
- Shows no longer stop for a moment when you move between them and an app has a very large icon.
- With **Frosted** glass, app tiles are smoother and have no outline. **Plume Classic** has rounder corners.

## 1.8

### New
- **Meet Cue.** A live glass tile at the top of your home screen. See your music, timers, alerts, rain and live scores at a glance. Pin a game, or follow your teams.
- **Alerts over any app.** Calls, doorbells and finished timers show over your movie. Press Up to open one. Select **Cue → Alerts over apps**.
- **Recent apps.** Press Home two times to see your open apps. Press Left or Right to jump between them.
- **Icon packs.** Give every app a new look with an icon pack that you install. Select **Apps row → Icon pack**.
- **Wallpaper gallery.** Browse every wallpaper source in one place. Preview a slideshow of your own photos before you apply it.
- **Silky scrolling.** Hold a direction button and the rows glide. Soft sounds follow your every move.
- **Your app, your picture.** Hold **OK** on an app and select **Change picture**. Upload a new icon or banner from your phone.
- **Settings backup.** Save your home screen setup. Restore it on another TV in seconds.
- **Edit the top bar in place.** Hold **OK** on an icon, then move, add or remove icons right on the bar.
- **Hola.** Plume now speaks Spanish.

### More to like
- Plume has a new app icon and TV launcher banner.
- **App window previews.** Recent apps show the last screen of each app, on Android 11 and later.
- **Timers.** Start a timer or a stopwatch from the top bar. Your last 4 lengths are one press away.
- **Your clock, your format.** Pick a date and time format in **Clock & weather**, or type your own.
- **More remote buttons.** Assign **Mute**, **Plume All apps** or **Plume recent apps** to any button.
- **Screensaver control.** Select **Start after** to choose when it starts, or **Never**. Preview every screensaver in Plume.
- **Sharper show art.** **Your shows** uses pictures that fill the screen, in 4K on supported TVs. Add a TMDB key from your phone for even better art.
- **A cleaner home.** **All apps** hides the mobile apps that came with your TV. Press Right on the last app to go back to the first.
- A fresh **Bing picture of the day** greets you on a new install.
- **Shows row sources.** Select **Plume settings → Shows row → Rows**, then **Mixed**, **By title** or **Per channel**.
- The Shows row slides in the direction that you press, with dots that show where you are.
- Plume settings shows more on each screen, and the home screen rows sit closer together.
- On some TVs, the **Apps** button on your remote opens **All apps**.
- Press **OK** one time to apply a photo that you uploaded from your phone.

### Fixes
- **Faster Home on Fire TV.** Plume opens sooner after you press Home.
- HDMI plays inside Plume on Fire TVs with DroidLogic inputs.
- Plume shows a message when the TV blocks an app, and no longer closes.
- Plus 10 more fixes for Fire TV, Shield, Google TV, Xiaomi, CVTE, Hisense and Philips TVs.

## 1.7.1

- **Photo of the day fix.** Plume no longer closes when you select **Photo of the day** before the photo downloads.

## 1.7

- **A new Plume settings.** Clear sections with new icons. Select **Plume settings → Style → Theme → Wallpaper**, and Plume takes its colours from your wallpaper.
- **Clear glass.** See more of your wallpaper through tiles and menus. Select **Plume settings → Style → Glass → Clear**. The edges catch the light when you select a tile.
- **Aerial Views.** Apple, NASA and Amazon scenes play as your wallpaper or your screensaver. Select **Plume settings → Wallpaper → Live wallpapers**. You can also upload your own MP4.
- **Bigger apps.** Select **Plume settings → Apps row → Size**, then **Large** or **Largest**. Banners and icon tiles both grow.
- **New clock.** Date and weather show on one line, with a weather icon. Select **Plume settings → Clock & weather → Clock style** or **Clock size**.
- **New 4K wallpapers.** Select **Plume settings → Wallpaper → Built-in → More photos** to download ten 4K photos. New photos appear without an app update.
- **Aerial Views screensaver.** Select **Plume settings → Screensaver → Screensaver → Aerial Views**. It uses the scenes that you downloaded for the wallpaper, so each scene downloads only once.
- **Shows wallpaper.** The pictures of the shows in your apps become your wallpaper. Select **Plume settings → Wallpaper → Shows from** to choose the apps. Plume fetches nothing until you select it.
- **Edit the top bar.** Hold **OK** on an icon at the top of the home screen. Select **Move**, **Hide** or **Add icon**. **Plume settings** stays on the bar.
- **Power menu icon.** Hold **OK** on a top-bar icon and select **Add icon**, then **Power menu**. The icon opens the Android power menu.
- **More apps.** Plume shows installed apps that do not have a TV launcher entry. Some apps need touch or a mouse.
- **Italian.** Plume is now available in Italian.
- **The selected tile rises.** The selected tile or card moves up out of its row, so you can find it from across the room.
- **Wallpapers show as they are.** Plume no longer adds dark fades over a picture or a video. The text and the glass change to suit the picture.
- **Home returns to your app.** Press Home in an app that you opened from a tile or a card. That tile or card is selected.
- **Open from tile.** An app opens out of the tile that you press, and the row settles when you come back. Select **Plume settings → Style → Open from tile** to turn it off.
- **Remote keys.** Plume can tell apart two buttons that send the same key. To separate them, remove the old key and learn the button again.
- The top icons, the text and the progress bars change colour to match the wallpaper.
- The Glass setting changes tiles, cards and the settings panel without a restart.
- A tile is selected when Home first opens.
- A video wallpaper shows its own first frame while it starts.
- With **Large** or **Largest** apps, the apps row no longer covers the Continue watching title.
- Glass rows no longer show a grey edge after the last tile.
- Continue watching shows the show you watched last first in apps such as Nuvio.
- On Fire TV, Plume comes back when you press Home on the Plume home screen or in the Plume settings.
- On Google TV, a notice or a sign-in screen no longer brings Plume to the front.
- On some CVTE TVs, the Home button returns to Plume from HDMI or Live TV.
- On Xiaomi TVs, **Plume settings → Updates → Install** opens the TV's installer. Before, Plume closed.
- On debloated Google TVs, the **Finish setup** card does not come back after a restart. Folder wallpapers load after a restart.
- Plume no longer closes when the theme changes while a picture loads, or when the screensaver ends.
- Old wallpapers no longer ship in the app. An old selection shows a plain colour until you select another wallpaper.
- Plume is now available in Brazilian Portuguese.
- Continue watching no longer shows a season or an episode that is not a number.

## 1.6

### Design
- **Glass.** A frosted-glass blur behind the tiles and menus. Plume blurs the wallpaper behind the tiles, menus, cards and the settings panel. Glass is on after the update. To turn it off, select **Plume settings → Appearance → Glass**.
- **A new Plume settings.** Each section has an icon and a live preview. Under its name, each section shows its settings. While you change a setting, the part of the home screen it changes stays bright.
- **Banner icons.** Each app shows its own picture, as on Apple TV. An app with no banner gets its own colour behind a white mark. Select **Plume settings → Apps row → Icon style**.
- **Hide the Shows row.** Show only your apps and wallpaper, and press Down for your shows. Press Up to hide the row again. Select **Plume settings → Shows row → Show row**.
- **Auto follows the sun.** With **Theme** set to **Auto**, Plume changes to dark at sunset and to light at sunrise.
- **Text that fits the wallpaper.** The clock, the weather and the Continue watching text change to white or dark to match your photo.
- **Set how strong the fades are.** Select **Plume settings → Appearance → Top fade** or **Bottom fade**. Choose from 0% to 100%.
- **Colour icons on the Shows row.** Each card can show the app's logo in its own colour. Select **Plume settings → Shows row → Icons**.
- **Monochrome banner.** A fourth icon style. The pictures are grey until you select one.

### New
- **Sources.** A new icon in the top bar lists your TV inputs. A device such as a PS5 shows with its logo.
- **Remote keys.** Choose what a button on your remote does when you press it or hold it. Select **Plume settings → Remote & Home button → Remote keys**.
- **Uninstall an app.** Hold **OK** on an app in the row and select **Uninstall**.

### Easier to use
- **Setup fits your TV.** The Home button setup starts with the step that works on your TV.
- **Settings in home screen order.** The sections follow the home screen from top to bottom. Your settings do not change.
- A long app name scrolls slowly while the app is selected. It no longer runs past its tile.
- Plume shows in the app list on Xiaomi TVs.

### Fixes
- **Less memory.** Plume no longer runs twice after an update. It also keeps each picture only once.
- On a Fire TV, an HDMI tile switches to its input. Before, it opened Live TV.

## 1.5

### New
- **Pick your bottom row.** Show any channel from your apps, such as a Stremio library. Select **Plume settings → Bottom row → Channels**. The row takes the channel's name, or a name you set in **Row name**.
- **Bing wallpaper.** Use the Bing picture of the day as your wallpaper. Select **Plume settings → Appearance → Light mode wallpaper** or **Dark mode wallpaper**, then select **Bing picture of the day**.
- **New languages.** Plume is now available in English, French, Turkish and Arabic. It uses the language of your TV.
- **PIN for Wi-Fi and Android settings.** If you set a PIN, Plume asks for it before it opens Wi-Fi or Android settings from the top bar.

### Design
- **See-through tiles.** The wallpaper shows through the tiles. Menus and dialogs stay solid.
- **Smooth gradients.** The dark tiles and the wallpaper fade no longer show bands.
- **Smoother scrolling.** The app row moves more smoothly.

### Easier to use
- **Continue Watching order.** What you are watching comes before the next-episode suggestions. Plume also reads the time correctly from apps that give it in seconds.
- **App names.** When you move quickly along the app row, Plume shows an app's name only when you reach that app.

### Fixes
- Plume opens on Android 8.0 and 8.1. Before, it closed immediately after it opened.
- If your wallpaper is too big for the memory of your TV, Plume shows the default wallpaper. Before, Plume closed.
- In **All apps**, the tile in the first or last column is no longer cut off when you select it.

## 1.4

### Smaller
- **12% smaller.** Plume is now 365 KB, down from 413 KB.

### New
- **Consoles on your home screen.** Your PS5, Xbox or Nintendo Switch gets a tile with its logo. Select it to switch to that input.
- **More Continue Watching.** The limit of 3 shows for each app is gone. Each app keeps 3 places at the front.
- **Every HDMI input as a tile.** Other HDMI devices get a tile while they are on. All of them are in **All apps**.
- **What's new card.** After an update, a card shows the highlights. Select **See all changes** to read everything.

### Design
- **New dark mode.** True black, with lit edges on the selected item.
- **Plume settings, organised.** Settings are in sections. Each section shows its current settings.
- **App row position.** Put a short app row on the left, in the centre or on the right. Select **Plume settings → App row → App row position**.

### Easier to use
- **Faster settings.** Push Left or Right to change a value. Settings opens where you left it. At the top of a list, push Up to go to the bottom.
- **Weather location.** Set it by hand in **Plume settings → Weather → Weather location**.
- **Home button setup.** A guided setup makes the Home button open Plume. Select **Plume settings → Home button → Set up Home button**. **Home button** is now an on/off switch.
- **Update dot.** A red dot on the Plume settings icon tells you about an update. **Plume settings → Updates** shows what is new.

### Fixes
- After the TV starts, the first app is selected, not the network icon.
- The hold OK menu is only as wide as its items.

## 1.3

- You can use a folder of photos as your wallpaper. The folder can be on the TV or on a USB drive. Select **Plume settings → Folder photo changes** to set how often the photo changes.
- **Photo fade** removes the dark area at the bottom of your photos.
- You can use your photos as the screensaver. Select **Plume settings → Screensaver → Your photos**.
- **Lock layout** keeps the home screen safe from changes. Set a 4-digit PIN in **Plume settings → Lock layout**. Apps still open without the PIN.
- Hold OK on an app to show **Move**, **Remove from row** and **App info**.
- Hold OK on a Continue Watching card to show **Remove** and **Open app**.
- Continue Watching shows a maximum of three shows from each app.
- **Launcher settings** is now **Plume settings**. Back goes up one page.
- **Remove a photo…** deletes wallpapers that you uploaded.
- The Home button switch opens the correct settings screen on more TVs.

## 1.2.1

- Fix: with **Icon style → Colour**, some app icons stayed grey until Plume started again.

## 1.2

- Plume updates itself. It looks for a new version one time each day. Select **Plume settings → Updates** to install it.
- You can hide apps from the home row. Select **Plume settings → Apps in row**. Hidden apps stay in All apps.
- **App names** shows app names below the tiles: on focus, always or never.
- **Icon style → Colour** shows each logo in the colour of its brand.
- You can add wallpapers from your phone. Select **Add from phone…** in a wallpaper list, then scan the QR code.
- Fix: green areas no longer show in the sky of wallpapers.

## 1.1

- The APK is now 0.4 MB. It was 5.1 MB.
- The Gallery screensaver paintings are now a 4.7 MB download. Select **Plume settings → Screensaver → Gallery** to get them.
- Plume deletes the paintings when you select a different screensaver.
- Fix: Plume did not always find its Home button service.

## 1.0

- First release.

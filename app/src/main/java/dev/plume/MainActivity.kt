package dev.plume

import dev.plume.home.applyTheme
import dev.plume.home.wantDark
import dev.plume.home.applyTopBar
import dev.plume.home.endTopEdit
import dev.plume.home.keys
import dev.plume.home.openCvteSources
import dev.plume.home.powerDialog
import dev.plume.home.showSources
import dev.plume.home.topEditKey
import dev.plume.home.fireHold
import dev.plume.home.uninstall
import dev.plume.home.cardKey
import dev.plume.home.homeFocusable
import dev.plume.home.homeNav
import dev.plume.home.homeViewFor
import dev.plume.home.addCardsTo
import dev.plume.home.cardsMode
import dev.plume.home.cycleSource
import dev.plume.home.open
import dev.plume.home.openStream
import dev.plume.home.pageSource
import dev.plume.home.placeRow
import dev.plume.home.refreshWatchNext
import dev.plume.home.retryPosters
import dev.plume.home.rowShow
import dev.plume.home.setUpTitle
import dev.plume.home.animationsOn
import dev.plume.home.editKey
import dev.plume.home.endEdit
import dev.plume.home.launch
import dev.plume.home.listed
import dev.plume.home.moveInputsToSources
import dev.plume.home.renderApps
import dev.plume.home.rowHiddenSet
import dev.plume.home.settleRow
import dev.plume.home.sortedApps
import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.app.PendingIntent
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.content.pm.PackageInstaller
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.PixelFormat
import android.graphics.Path
import android.graphics.RectF
import android.graphics.ColorMatrixColorFilter
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.media.tv.TvInputManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.UserManager
import android.provider.Settings
import android.text.SpannableString
import android.text.TextUtils
import android.text.style.BulletSpan
import android.text.style.StyleSpan
import android.util.LruCache
import android.view.Gravity
import android.view.KeyEvent
import android.view.SoundEffectConstants
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import android.widget.Toast
import android.view.SurfaceView
import dev.plume.allapps.AllApps
import dev.plume.allapps.RecentApps
import dev.plume.allapps.RecentWindows
import dev.plume.cue.CueOverlay
import dev.plume.cue.CueView
import dev.plume.cue.weatherIcon
import dev.plume.home.IconPacks
import dev.plume.home.ShowRows
import dev.plume.remote.Remap
import dev.plume.screensaver.AERIAL_SCREENSAVER
import dev.plume.screensaver.SCREENSAVER_DELAYS
import dev.plume.screensaver.aerialFiles
import dev.plume.screensaver.aerialScenes
import dev.plume.screensaver.saveScreensaverDelay
import dev.plume.settings.SettingsTransfer
import dev.plume.setup.HomeAlarm
import dev.plume.setup.HomeWatch
import dev.plume.ui.Backdrop
import dev.plume.ui.CrossfadeLabel
import dev.plume.ui.FittingLabel
import dev.plume.ui.GlassDrawable
import dev.plume.ui.GlassLayer
import dev.plume.ui.GlassLook
import dev.plume.ui.GlassStyle
import dev.plume.ui.OptionArt
import dev.plume.ui.glassScreen
import dev.plume.ui.glassSharp
import dev.plume.wallpaper.Bing
import dev.plume.wallpaper.PackPhoto
import dev.plume.wallpaper.PhotoWallpaperSurface
import dev.plume.wallpaper.ShowsWall
import dev.plume.wallpaper.UploadServer
import dev.plume.wallpaper.VideoScene
import dev.plume.wallpaper.VideoWallpaper
import dev.plume.wallpaper.downloadVideoScene
import dev.plume.wallpaper.wallpaperAfterAuroraRemoval
import dev.plume.home.ICON_STYLE_KEYS
import dev.plume.home.App
import dev.plume.home.fitInk
import dev.plume.home.iconShadow
import dev.plume.home.ink
import dev.plume.home.rimCard
import dev.plume.home.style
import dev.plume.home.tile
import dev.plume.home.Watch
import dev.plume.home.fetchWeather
import dev.plume.home.hdmiInputs
import dev.plume.home.loadApps
import dev.plume.home.CardSource
import dev.plume.home.Prog
import dev.plume.setup.isGoogleTvLauncher
import dev.plume.ui.dp
import dev.plume.update.dropSessions
import dev.plume.update.newerVersion
import dev.plume.wallpaper.PHOTOS
import java.io.File
import java.lang.ref.WeakReference
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.Executors
import org.json.JSONObject
import dev.plume.wallpaper.packDir
import dev.plume.wallpaper.glassLook
import dev.plume.wallpaper.loadWallpaper
import dev.plume.wallpaper.glassActive
import dev.plume.wallpaper.currentWallpaper
import dev.plume.wallpaper.updateFeatured
import dev.plume.wallpaper.wallpaperPickerOpen
import dev.plume.wallpaper.returnTo
import dev.plume.wallpaper.lanAddress
import dev.plume.wallpaper.qrBitmap
import dev.plume.wallpaper.glassSurface
import dev.plume.wallpaper.frostedBlur
import dev.plume.wallpaper.finishPhotoPreview
import dev.plume.wallpaper.PhotoPreview
import dev.plume.wallpaper.photoEvery
import dev.plume.wallpaper.photoAtKey
import dev.plume.wallpaper.refreshShows
import dev.plume.wallpaper.nextPhoto
import dev.plume.wallpaper.applyGlass
import dev.plume.wallpaper.wallpaperName
import dev.plume.wallpaper.wallpaperDir
import dev.plume.wallpaper.showPhotoPreview
import dev.plume.wallpaper.endWallPreview
import dev.plume.wallpaper.pickFolder
import dev.plume.wallpaper.text2
import dev.plume.settings.unlock
import dev.plume.settings.openLauncherSettings
import dev.plume.cue.overlayOn
import dev.plume.settings.renderSettings
import dev.plume.settings.closeLauncherSettings
import dev.plume.cue.cancelCueAdb
import dev.plume.settings.settingsRow
import dev.plume.settings.showPage
import dev.plume.settings.page
import dev.plume.home.updateIconPackSetting
import dev.plume.settings.showPanel

class MainActivity : Activity() {

    internal val isl by lazy { CueView(this) }
    internal val prefs by lazy { getSharedPreferences("home", MODE_PRIVATE) }
    internal val watchData by lazy { Watch(this, prefs) }
    internal val io = Executors.newSingleThreadExecutor()
    /** Small wallpaper pictures for the settings grids, by choice and size; 8 MB holds every built-in twice over. */
    internal val thumbCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    // Posters get their own threads: one slow image server must not hold up the rest (or the row data).
    internal val posterIo = Executors.newFixedThreadPool(3)
    internal val loading = java.util.Collections.synchronizedSet(HashSet<String>())
    internal val ui = Handler(Looper.getMainLooper())
    internal val posters = object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    // Kept across activity rebuilds (theme switch), so the new home screen shows its apps at once.
    internal var apps = APPS ?: emptyList()
    internal var sources = SOURCES ?: emptyList() // HDMI ports and the devices on them: the Sources list, not the apps
    internal var cvteSourcePanel = CVTE_SOURCE_PANEL
    internal var appsDirty = APPS == null
    private var appGeneration = 0
    internal var iconPack: IconPacks.Pack? = null
    private var iconPackStamp = ""
    internal var watchKey: String? = null
    internal var cardSources = emptyList<CardSource>() // By title and Per channel: the sources the shows row is split in
    internal var cardCurrent: CardSource? = null
    internal var switching = false // the next list is another source of the same row: its cards are swapped in place
    internal var lastTop: View? = null // last focused view in each home row, so Up/Down return to it
    internal var lastApp: View? = null
    internal var lastCard: View? = null
    internal var editing = false
    internal var grabbed: View? = null
    internal var holdFired = false
    internal var dark = false
    internal var fg = Color.BLACK
    internal var ground = Color.WHITE
    internal var cardRest = intArrayOf(Color.WHITE, Color.WHITE)
    internal var cardLit = cardRest

    internal lateinit var appRow: LinearLayout
    internal lateinit var watchRow: LinearLayout
    internal lateinit var watchTitle: CrossfadeLabel
    internal val appsTitle by lazy { findViewById<TextView>(R.id.appsTitle) }
    internal lateinit var watchScroll: View
    internal val appScroll by lazy { findViewById<View>(R.id.appScroll) }
    internal var titleAlpha = 1f // the row title's own alpha from the layout, read before placeRow fades it
    internal var rowOut = false // "Show row: On Down": the bottom row has focus, so it's slid in
    internal lateinit var allApps: View
    internal lateinit var wifi: ImageView
    internal lateinit var glass: GlassLayer // paints the blurred wallpaper under glass tiles
    internal fun glassReady() = ::glass.isInitialized // false until the screen is built
    internal lateinit var videoWallpaper: VideoWallpaper

    internal var resumed = false
    private var ready = false // false while the user is still locked: no prefs, files or cache yet
    private var recreating = false
    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = rebuildWhenUnlocked()
    }
    private val refreshIfDirty = Runnable { if (appsDirty && !editing) refreshApps() } // not while a tile is being moved: onResume catches up

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            appsDirty = true
            appGeneration++ // discard work that started before this package changed
            i.data?.schemeSpecificPart?.let { GLYPHS.remove(it); ACCENTS.remove(it) } // an update may bring a new icon
            // The system can tell us after we are back in front, for example after an uninstall: onResume has run already.
            if (resumed) {
                ui.removeCallbacks(refreshIfDirty)
                ui.postDelayed(refreshIfDirty, 300L)
            }
        }
    }

    private val net = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(n: Network, caps: NetworkCapabilities) {
            ui.post {
                if (isDestroyed) return@post
                showNet(caps)
                // Online again (e.g. Wi-Fi coming up after boot): fetch any posters that failed meanwhile.
                if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) retryPosters()
            }
        }

        override fun onLost(n: Network) {
            ui.post { showNet(null) }
        }
    }

    /** The user is unlocked now: rebuild the home screen, so it reads the now-available saved data. */
    private fun rebuildWhenUnlocked() {
        if (ready || recreating || isFinishing || isDestroyed) return
        recreating = true
        recreate()
    }

    // Every launch from the home screen goes through here, so Fire TV's Home watch knows Amazon's home may show first.
    override fun startActivity(intent: Intent?, options: Bundle?) {
        HomeOverride.running?.launched()
        super.startActivity(intent, options)
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        // The system starts Home before the user unlocks (Direct Boot). Register first, so a missed
        // broadcast cannot leave the home screen empty. Do not read prefs, files or the cache yet.
        registerReceiver(unlockReceiver, IntentFilter(Intent.ACTION_USER_UNLOCKED))
        if (!getSystemService(UserManager::class.java).isUserUnlocked) {
            setContentView(View(this).apply { setBackgroundColor(Color.BLACK) })
            return
        }
        ready = true
        setContentView(R.layout.activity_main)
        glass = GlassLayer(this)
        findViewById<ViewGroup>(R.id.root).addView(glass, 3, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        videoWallpaper = VideoWallpaper(findViewById<SurfaceView>(R.id.videoWallpaper),
            { findViewById<ImageView>(R.id.wallpaper).alpha = 0f },
            { findViewById<ImageView>(R.id.wallpaper).alpha = 1f; if (resumed) toast(getString(R.string.video_cannot_play), long = true) })
        for (id in intArrayOf(R.id.appScroll, R.id.watchScroll, R.id.allApps)) findViewById<View>(id).setOnScrollChangeListener { _, _, _, _, _ -> glass.kick(150) }
        appRow = findViewById(R.id.appRow)
        watchRow = findViewById(R.id.watchRow)
        watchTitle = findViewById(R.id.watchTitle)
        titleAlpha = watchTitle.alpha
        watchScroll = findViewById(R.id.watchScroll)
        allApps = findViewById(R.id.allApps)
        wifi = findViewById(R.id.wifi)
        // A new install starts with the light theme and Frosted glass.
        val info = packageManager.getPackageInfo(packageName, 0)
        if (info.firstInstallTime == info.lastUpdateTime && !prefs.contains("wp_light") && !prefs.contains("wp_dark"))
            prefs.edit().putString("theme", "light").putString("glass_style", GlassStyle.FROSTED.key).apply()
        prefs.edit().apply {
            for (key in listOf("wp_light", "wp_dark")) {
                val saved = prefs.getString(key, null)
                val choice = wallpaperAfterAuroraRemoval(saved, packDir())
                if (choice != saved) putString(key, choice)
            }
        }.apply()
        if (!prefs.getBoolean("wp_shared", false)) {
            val wasDark = wantDark()
            val choice = prefs.getString(if (wasDark) "wp_dark" else "wp_light", null)
                ?: Bing.CHOICE
            val photo = prefs.getLong(if (wasDark) "wp_photo_dark" else "wp_photo_light", -1)
            val at = prefs.getLong(if (wasDark) "wp_photo_at_dark" else "wp_photo_at_light", System.currentTimeMillis())
            prefs.edit().putString("wp_light", choice).putString("wp_dark", choice)
                .putLong("wp_photo_light", photo).putLong("wp_photo_at_light", at)
                .putBoolean("wp_shared", true).apply()
        }
        applyTopBar()
        applyTheme()
        setUpTitle() // after the theme: the pill is styled with the theme's card colours
        glassShown = glassLook() to null // the tiles are built for this look; only the blur is still to come
        loadWallpaper()
        // "Show row: On Down": the row slides in while one of its cards has focus, however focus got there.
        window.decorView.viewTreeObserver.addOnGlobalFocusChangeListener { _, now ->
            val out = ShowRows.slidesIn(rowShow(), onCard = now?.getTag(R.id.watchRow) is Prog, onTitle = now === watchTitle)
            if (out != rowOut) { rowOut = out; placeRow(animate = true) }
        }
        watchScroll.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (top != oldTop || bottom != oldBottom) placeRow(animate = false) // the drop is measured from the layout
        }

        // Top bar: network, All apps, Android settings, launcher settings. Round, lit on focus.
        for ((id, action) in listOf<Pair<Int, () -> Unit>>(
            R.id.wifi to { unlock { openSettings(Settings.ACTION_WIFI_SETTINGS) } },
            R.id.sourcesButton to { showSources(findViewById(R.id.sourcesButton)) },
            R.id.allAppsButton to { openAllApps() },
            R.id.systemSettings to { unlock { openSettings(Settings.ACTION_SETTINGS) } },
            R.id.launcherSettings to { unlock { openLauncherSettings() } },
            R.id.powerButton to { powerDialog() },
            R.id.timerButton to { isl.menu(findViewById(R.id.timerButton)) },
            R.id.recentsButton to { openAllApps(recent = true) },
            R.id.screensaverButton to { startScreensaver() },
        )) findViewById<ImageView>(id).apply {
            setColorFilter(fg)
            val ring = GradientDrawable().apply { shape = GradientDrawable.OVAL }
            // Lit, the icon sits on its ring, so it takes the theme colour; otherwise it's on the wallpaper (see fitInk).
            // Under the ring, the icon's shadow (see iconShadow); empty until fitInk.
            background = LayerDrawable(arrayOf(ColorDrawable(Color.TRANSPARENT), ring))
            setOnFocusChangeListener { v, focused ->
                if (focused) lastTop = v
                (background as LayerDrawable).getDrawable(0).alpha = if (focused) 0 else 255 // on its disc it needs none
                // With glass a lit icon sits on a glass disc: the frost, its light and the wallpaper's tint.
                val disc = glassActive()
                ring.setColor(if (!focused) 0 else if (disc) glassLook().tile(lit = true) else if (dark) DARK_CARD_LIT[0] else Color.WHITE)
                if (focused && disc) glass.add(v, v.width / 2f) else glass.remove(v)
                if (disc) glass.kick(260) // the disc grows with the icon
                setColorFilter(if (focused) fg else iconInk)
                animate().scaleX(if (focused) 1.15f else 1f).scaleY(if (focused) 1.15f else 1f)
                    .setDuration(160).setInterpolator(DECELERATE).start()
            }
            setOnClickListener { action() }
            setOnLongClickListener { if (!holdFired) fireHold(this); true } // hold OK: edit the bar
        }
        isl.setUp()
        if (allAppsIntent(intent) || intent.getBooleanExtra(Remap.OPEN_RECENT_APPS, false) || fakeSetup(intent)) {
            // An explicit drawer request takes priority over setup and update cards.
        } else if (prefs.getBoolean("reopen_settings", false)) {
            prefs.edit().remove("reopen_settings").apply()
            ui.post { openLauncherSettings(R.string.theme) }
        } else if (!homeSetUp() && !prefs.getBoolean("setup_shown", false)) {
            // Fresh install: walk through making Home land on Plume, the one step that has to happen by hand.
            prefs.edit().putBoolean("setup_shown", true).apply()
            ui.post { startHomeSetup() }
        } else if (notesUnseen()) {
            ui.post { whatsNewCard() } // after an update; the self-updater reopens Plume, so it's seen right away
        }

        try {
            contentResolver.registerContentObserver(PHOTOS, true, photoObserver)
        } catch (e: Exception) {
        }

        registerReceiver(packageReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        })
        // Application context: ConnectivityManager keeps its first instance (and that instance's context) in a
        // static callback handler forever, so an Activity context here leaks the whole first home screen.
        applicationContext.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(net)
        getSystemService(TvInputManager::class.java)?.registerCallback(inputCallback, ui)

        if (checkSelfPermission(TV_LISTINGS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(TV_LISTINGS), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        if (!ready) {
            if (getSystemService(UserManager::class.java).isUserUnlocked) rebuildWhenUnlocked()
            return
        }
        resumed = true
        isl.start()
        CueOverlay.home(true)
        // Back from the TV's overlay screen without allowing it: the switch goes off, and says why. Some TVs (Hisense,
        // Android 12) list an app that was never asked as Allowed while Android still refuses it, so the toast says
        // how to get past that.
        val refused = overlayAsked && !overlayOn()
        overlayAsked = false
        if (isl.on("isl_overlay", false) && !overlayOn()) prefs.edit().putBoolean("isl_overlay", false).apply()
        if (refused) toast(getString(R.string.isl_overlay_denied), long = true)
        ui.postDelayed({ if (resumed && settingsScrim.visibility != View.VISIBLE) isl.askAccess() }, 1500)
        val recentAppsRequested = intent.getBooleanExtra(Remap.OPEN_RECENT_APPS, false)
        val allAppsRequested = allAppsIntent(intent) || recentAppsRequested
        if (currentWallpaper().startsWith("video:")) videoWallpaper.resume()
        returnTo = null // back by another way than Home: the next Home starts again at the first tile
        openedFrom?.get()?.let { tile -> ui.post { if (tile.isAttachedToWindow) settleRow(tile) } }
        openedFrom = null
        ensureHomeService()
        if (!recentAppsRequested) homeSetupResumed()
        // Back from a screen that settings opened: settings again, on the same row (and the Home switch as it is now).
        val back = if (allAppsRequested) 0 else prefs.getInt("return_settings", 0)
        if (back != 0 && hidden) {
            prefs.edit().remove("return_settings").remove("return_dream").apply()
            if (settingsScrim.visibility == View.VISIBLE) renderSettings(back) else openLauncherSettings(back)
        }
        hidden = false
        if (wantDark() != dark) {
            recreate()
            return
        }
        // Only rebuild what changed, so focus stays where it was when returning from an app.
        if (appsDirty) refreshApps() else if (appRow.childCount == 0) renderApps()
        checkIconPack()
        refreshWatchNext()
        showWeather()
        ui.removeCallbacks(weatherTick)
        ui.post(weatherTick)
        ui.postDelayed(themeTick, 60_000L)
        ui.removeCallbacks(wallpaperTick)
        ui.post(wallpaperTick)
        updateFeatured()
        // Gallery chosen but its paintings missing (updated from a version that bundled them): fetch them.
        if (galleryOn() && photoScreensaver() == null && !aerialScreensaverOn() && !paintingsReady(this)) downloadPaintings {}
        checkUpdate(force = false)
        Bing.onChanged = bingChanged
        Bing.refresh(applicationContext, prefs)
        ui.post { updateBadge() } // after layout, so the icon has its size
        if (allAppsRequested) {
            if (intent.action == Intent.ACTION_ALL_APPS) intent.action = null
            intent.removeExtra(Remap.OPEN_ALL_APPS) // consume only after initialization and any theme recreation
            intent.removeExtra(Remap.OPEN_RECENT_APPS)
            prefs.edit().remove("return_settings").remove("return_dream").remove("reopen_settings").apply()
            if (editing) endEdit()
            endTopEdit()
            if (settingsScrim.visibility == View.VISIBLE) closeLauncherSettings()
            if (recentAppsRequested || allApps.visibility != View.VISIBLE || recents.isOpen) openAllApps(recentAppsRequested)
        }
    }

    /** Auto theme flips at sunrise and sunset (or 7:00 and 19:00) even while the home screen just sits there. */
    private val themeTick = object : Runnable {
        override fun run() {
            if (wantDark() != dark && !wallpaperPickerOpen()) recreate() else ui.postDelayed(this, 60_000L)
        }
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        if (code != MEDIA_REQUEST) return refreshWatchNext()
        if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) afterPhotoAccess?.invoke()
        else toast(getString(R.string.photos_permission), long = true)
    }

    @Deprecated("Only used for the default-home role request and the TV's own installer")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        if (code == INSTALL_REQUEST) installerClosed()
        if (code == ROLE_REQUEST && settingsScrim.visibility == View.VISIBLE) renderSettings(R.string.default_launcher)
        if (code == ROLE_REQUEST && setupStep == 1) {
            setupStep = 0
            afterHomeRole()
        }
    }

    override fun onPause() {
        if (ready) {
            resumed = false
            isl.stop()
            CueOverlay.home(false)
            videoWallpaper.pause()
            findViewById<ImageView>(R.id.wallpaper).alpha = 1f
            ui.removeCallbacks(refreshIfDirty)
            ui.removeCallbacks(weatherTick)
            ui.removeCallbacks(themeTick)
            ui.removeCallbacks(wallpaperTick)
            if (editing) endEdit()
            endTopEdit() // Home or an app opened in the middle of an edit: a lifted icon goes back
        }
        super.onPause()
    }

    override fun onStop() {
        if (ready) {
            if (upload != null) closeLauncherSettings()
            hidden = true
            unlockedUntil = 0L // leaving the home screen locks it again (onPause would also fire for permission dialogs)
            Remap.learn = null // never keep swallowing keys for a page that's no longer on screen
            if (homeTest != 0) leftDuringTest = true
        }
        super.onStop()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        posters.evictAll()
    }

    override fun onDestroy() {
        cueAdbDialog?.dismiss()
        cancelCueAdb()
        unregisterReceiver(unlockReceiver)
        if (ready) {
            videoWallpaper.clear()
            if (Bing.onChanged === bingChanged) Bing.onChanged = null
            unregisterReceiver(packageReceiver)
            applicationContext.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(net)
            getSystemService(TvInputManager::class.java)?.unregisterCallback(inputCallback)
            pageExit?.invoke()
            pageExit = null
            upload?.stop()
            try {
                contentResolver.unregisterContentObserver(photoObserver)
            } catch (e: Exception) {
            }
            ui.removeCallbacks(folderRetryTask)
            ui.removeCallbacksAndMessages(null) // the clocks and the posts still queued must not use the pools below
            io.shutdownNow()
            posterIo.shutdownNow()
        }
        super.onDestroy()
    }

    /**
     * Android drops our Home service from the enabled accessibility services whenever the app is
     * force-stopped, and then Home lands on Google TV. Put it back (needs the adb-granted permission),
     * unless the user turned it off.
     */
    private fun ensureHomeService() {
        if (homeServiceOn()) return prefs.edit().remove("home_off").apply() // what Android says wins
        HomeAlarm.release(this) // the service died without telling us: its alarm setting must not stay
        if (prefs.getBoolean("home_off", false) || checkSelfPermission(WRITE_SECURE) != PackageManager.PERMISSION_GRANTED) return
        val me = ComponentName(this, HomeOverride::class.java).flattenToString()
        val on = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        Settings.Secure.putString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, if (on.isEmpty()) me else "$on:$me")
        Settings.Secure.putInt(contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
    }

    /** Compared as components: Settings may store us in short form (dev.plume/.HomeOverride). */
    internal fun homeServiceOn(): Boolean {
        val me = ComponentName(this, HomeOverride::class.java)
        return Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            .split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    internal fun toggleHomeButton() = if (homeServiceOn()) turnOffHomeButton() else turnOnHomeButton()

    /** Off hands Home back to the TV's own launcher, and Plume leaves it off until switched on again. */
    private fun turnOffHomeButton() {
        prefs.edit().putBoolean("home_off", true).apply()
        HomeOverride.running?.disableSelf()
        if (homeServiceOn() && checkSelfPermission(WRITE_SECURE) == PackageManager.PERMISSION_GRANTED) {
            val me = ComponentName(this, HomeOverride::class.java)
            val on = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            Settings.Secure.putString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                on.split(':').filter { ComponentName.unflattenFromString(it) != me }.joinToString(":"))
        }
        // disableSelf takes a moment: only send the user to Accessibility if the service is still on after it.
        ui.postDelayed({
            if (homeServiceOn()) {
                toast(getString(R.string.home_off_hint), long = true, system = true)
                returnTo(R.string.home_button)
                openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            } else if (settingsScrim.visibility == View.VISIBLE && lastSettings == R.string.section_remote_home) renderSettings(R.string.home_button)
        }, 800)
        renderSettings(R.string.home_button)
    }

    /** The Home key service is an accessibility service, which Android only lets the user switch on. */
    internal fun turnOnHomeButton() {
        prefs.edit().remove("home_off").apply()
        ensureHomeService() // works where the adb permission was granted
        if (homeServiceOn()) {
            // A switch-off just before (disableSelf) can land after this write: check again, and write again if it did.
            ui.postDelayed({ ensureHomeService(); if (settingsScrim.visibility == View.VISIBLE && lastSettings == R.string.section_remote_home) renderSettings(R.string.home_button) }, 800)
            return renderSettings(R.string.home_button)
        }
        // The written path is the safety net: some Google TVs (a Xiaomi stick) answer the Accessibility link
        // with "You don't have an app that can do this", which we can't detect from here.
        toast(getString(R.string.home_on_hint), long = true, system = true)
        returnTo(R.string.home_button)
        openHomeServiceSettings()
    }

    /** False when no Settings screen opened at all. */
    private fun openHomeServiceSettings(): Boolean {
        val service = ComponentName(this, HomeOverride::class.java).flattenToString()
        val tries = listOf(
            // Straight to our own toggle (Android 12+, where the TV supports it), then the list, then Settings.
            Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS").putExtra(Intent.EXTRA_COMPONENT_NAME, service),
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (intent in tries) {
            try {
                startActivity(intent) // not resolveActivity(): Android 11+ hides other apps from that
                return true
            } catch (e: Exception) {
            }
        }
        return false
    }

    /** Whether Android resolves the Home intent to Plume. Xiaomi can grant the Home role without routing Home to Plume. */
    internal fun isDefaultHome(): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == packageName
    }

    /**
     * Asks Android to make us the default home app (its own confirmation dialog). On Google TV the system
     * launcher still wins Home intents, which is why the Home button service exists; on other Android TVs
     * this alone is enough.
     */
    internal fun makeDefaultHome() {
        returnTo(R.string.default_launcher)
        val roles = if (Build.VERSION.SDK_INT >= 29) getSystemService(RoleManager::class.java) else null
        if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME) && !roles.isRoleHeld(RoleManager.ROLE_HOME)) {
            @Suppress("DEPRECATION")
            startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), ROLE_REQUEST)
        } else {
            openSettings(Settings.ACTION_HOME_SETTINGS) // Android lets apps ask for Home, not give it back
        }
    }

    // ---------- Home setup ----------
    // Popups that try each way of making Home land on Plume, stopping at the first that works: the default-home
    // role (skipped on Google TV and Fire TV, which ignore it), then the Home button service, then on Android 13+
    // App info's "Allow restricted settings" for sideloaded apps, then adb help for TVs that still grey it out.
    // Each way is checked by asking for a Home press: one that reaches us arrives as a Home intent; one that
    // doesn't sends us to the background.

    internal var setupDialog: Dialog? = null
    private var setupStep = 0 // 1 role dialog open, 2 Accessibility settings open, 3 App info open
    private var homeTest = 0 // the way being checked (1 role, 2 service) while waiting for a Home press
    private var leftDuringTest = false
    private var previewAt = -1 // debug builds: which popup the preview is on, -1 when not previewing
    private var restrictedTried = false // App info's "Allow restricted settings" already offered this round

    /** Google TV takes the home role but its own launcher still gets Home, so only the service works there. */
    internal fun googleTv() = fakeDevice?.let { it == "google" } ?: try {
        val app = packageManager.getApplicationInfo(HomeWatch.GOOGLE_TV, 0)
        val setting = packageManager.getApplicationEnabledSetting(HomeWatch.GOOGLE_TV)
        isGoogleTvLauncher(app.enabled, setting)
    } catch (e: Exception) {
        false
    }

    internal fun fireTv() = fakeDevice?.let { it == "fire" } ?: HomeOverride.fireTv(this)
    private fun sdk() = if (fakeSdk > 0) fakeSdk else Build.VERSION.SDK_INT

    /**
     * Debug builds: act as another TV and start setup as on a first launch, to walk each device's popups here.
     * adb shell am start -n dev.plume/.MainActivity --es fake_device fire|google|stock|real --ei fake_sdk 33
     * Only the setup's choices change; the TV's own screens and Home key stay what they are.
     */
    private fun fakeSetup(intent: Intent?): Boolean {
        val device = intent?.getStringExtra("fake_device") ?: return false
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) return false
        fakeDevice = device.takeIf { it != "real" }
        fakeSdk = intent.getIntExtra("fake_sdk", 0)
        ui.post { startHomeSetup() }
        return true
    }

    /** Home opens Plume one way or the other: the service anywhere, the role only where the TV honours it. */
    internal fun homeSetUp() = homeServiceOn() || (isDefaultHome() && !googleTv() && !fireTv())

    internal fun startHomeSetup() {
        restrictedTried = false
        // Fire OS takes the role request and ignores it; Google TV grants it and still opens its own launcher.
        if (fireTv() || googleTv()) return tryHomeService()
        val roles = if (Build.VERSION.SDK_INT >= 29) getSystemService(RoleManager::class.java) else null
        if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME) && !roles.isRoleHeld(RoleManager.ROLE_HOME)) rolePopup()
        else afterHomeRole()
    }

    private fun afterHomeRole() = if (isDefaultHome() || homeServiceOn()) testPopup(1) else tryHomeService()

    /** Service still off after Accessibility: on Android 13+ a sideloaded app's toggle is greyed until App info allows it. */
    private fun serviceStillOff() = if (sdk() >= 33 && !restrictedTried) restrictedPopup() else adbPopup()

    private fun tryHomeService() {
        prefs.edit().remove("home_off").apply()
        ensureHomeService() // works where the adb permission was granted
        if (homeServiceOn()) testPopup(2) else servicePopup()
    }

    /** Back from the role dialog, Accessibility settings, or another home screen after a Home press. */
    private fun homeSetupResumed() {
        if (setupStep == 2) {
            setupStep = 0
            if (homeServiceOn()) testPopup(2) else serviceStillOff()
        } else if (setupStep == 3) {
            setupStep = 0
            servicePopup()
        } else if (homeTest != 0 && leftDuringTest) {
            val failed = homeTest
            homeTest = 0
            if (failed == 1) tryHomeService() else adbPopup()
        }
    }

    private fun rolePopup() = homePopup(1, getString(R.string.setup_role_title), getString(R.string.setup_role_body), null,
        getString(R.string.setup_continue) to {
            setupStep = 1
            @Suppress("DEPRECATION")
            startActivityForResult(getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_HOME), ROLE_REQUEST)
        },
        getString(R.string.setup_not_now) to { setupDialog?.dismiss() })

    private fun testPopup(way: Int) {
        if (previewAt < 0) {
            homeTest = way
            leftDuringTest = false
        }
        homePopup(way, getString(R.string.setup_test_title), getString(R.string.setup_test_body), null,
            getString(R.string.setup_skip_check) to { homeTest = 0; if (way == 1) tryHomeService() else adbPopup() })
    }

    private fun servicePopup() = homePopup(2, getString(R.string.setup_service_title), getString(R.string.setup_service_body), null,
        getString(R.string.setup_open_accessibility) to {
            setupStep = 2
            if (!openHomeServiceSettings()) {
                setupStep = 0
                adbPopup()
            }
        },
        getString(R.string.setup_not_now) to { setupDialog?.dismiss() })

    /** Android 13+ "restricted settings": App info has "Allow restricted settings", as a row or under ⋮, on TVs that show it. */
    private fun restrictedPopup() {
        if (previewAt < 0) restrictedTried = true
        homePopup(2, getString(R.string.setup_restricted_title), getString(R.string.setup_restricted_body), null,
            getString(R.string.setup_open_app_info) to {
                setupStep = 3
                try {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
                } catch (e: Exception) {
                    setupStep = 0
                    adbPopup()
                }
            },
            getString(R.string.setup_no_menu) to { adbPopup() })
    }

    /** The one-time grant lets Plume switch the service on itself, past the greyed-out toggle. */
    private fun adbPopup() {
        val mono = Typeface.MONOSPACE
        val code = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(if (dark) DARK_BG else 0xFFE9EBEF.toInt())
            }
            listOfNotNull(lanAddress()?.let { "adb connect $it:5555" }, "adb shell pm grant $packageName $WRITE_SECURE").forEach {
                addView(label(it, 12f).apply { typeface = mono; maxLines = 2; ellipsize = null; setPadding(0, dp(2), 0, dp(2)) })
            }
        }
        val qr = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(ImageView(context).apply { setImageBitmap(qrBitmap(HELP_URL, dp(108))) }, LinearLayout.LayoutParams(dp(108), dp(108)))
            addView(label(getString(R.string.setup_scan_help), 11f).apply { alpha = 0.6f; setPadding(0, dp(6), 0, 0) })
        }
        val extra = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, 0)
            addView(code, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(qr, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(20) })
        }
        homePopup(3, getString(R.string.setup_adb_title), getString(R.string.setup_adb_body), extra,
            getString(R.string.setup_try_again) to { tryHomeService() },
            getString(R.string.setup_close) to { setupDialog?.dismiss() })
    }

    /**
     * Once after an update: the first six CHANGELOG.md entries of this version, so put the best ones first.
     * The card shows each entry's bold headline and the sentence after it; See all changes shows the rest.
     * Closing it counts as reading the notes, which clears the dot on the Plume settings icon.
     */
    private fun whatsNewCard() {
        prefs.edit().putString("seen_notes", myVersion()).apply()
        updateBadge()
        val notes = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            getString(R.string.whats_new).split('\n').filter { !it.startsWith("#") }.take(6).forEach {
                val head = it.indexOf("**", 2)
                val cut = if (head < 0) -1 else it.indexOf(". ", head + 2)
                addView(label("", 15f).apply {
                    text = noteText(if (cut < 0) it else it.substring(0, cut + 1))
                    maxLines = Int.MAX_VALUE
                    ellipsize = null
                    setLineSpacing(0f, 1.15f)
                    setPadding(0, dp(12), 0, 0)
                })
            }
        }
        homePopup(0, getString(R.string.whats_new_card_title, myVersion()), null, notes,
            getString(R.string.done) to { setupDialog?.dismiss() },
            getString(R.string.see_all_changes) to {
                setupDialog?.dismiss()
                unlock { openLauncherSettings(R.string.updates); showUpdates() }
            }, frosted = true)
    }

    private fun donePopup(): Unit {
        prefs.edit().putBoolean("setup_shown", true).apply()
        homePopup(0, getString(R.string.setup_done_title),
            getString(if (homeServiceOn() && !fireTv()) R.string.setup_done_body_service else R.string.setup_done_body), null,
            getString(R.string.setup_done) to { setupDialog?.dismiss() })
    }

    /**
     * A card in the middle of the screen over the dimmed home screen, in the hold menus' colours.
     * [frosted] makes it Frosted glass whatever the Glass setting is, when there is a picture to blur.
     */
    internal fun homePopup(step: Int, title: String, body: String?, extra: View?, vararg buttons: Pair<String, () -> Unit>, frosted: Boolean = false) {
        setupDialog?.let { setupDialog = null; it.dismiss() } // replaced, not closed: the dismiss listener leaves the flow alone
        val frost = frosted && Backdrop.of(currentWallpaper()) != Backdrop.PLAIN
        val card: LinearLayout = if (frost || glassActive()) glassSurface(dp(20).toFloat()).also { box ->
            if (frost) {
                // Its own blur, not the setting's: applyGlass sets it, also when the wallpaper loads after the card opens.
                glassSurfaces.removeAll { it.get() === box.glass }
                frostedCard = java.lang.ref.WeakReference(box.glass)
                box.glass.setBlur(frostedBlur())
            }
        } else LinearLayout(this).apply {
            background = if (dark) rimCard(dp(16), false, solid = true) else GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(0xFFF7F8FA.toInt())
            }
        }
        card.apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(28), dp(24), dp(28), dp(20))
            // Google TV and Fire TV skip the role step, so their count starts at the service.
            val skip = if (fireTv() || googleTv()) 1 else 0
            if (step > 0) addView(label(getString(R.string.setup_step, step - skip, 3 - skip), 12f).apply { secondary(0.6f) })
            addView(label(title, 22f).apply { setTypeface(typeface, Typeface.BOLD); setPadding(0, dp(4), 0, 0) })
            body?.let { addView(label(it, 14f).apply { maxLines = 6; secondary(0.8f); setLineSpacing(0f, 1.15f); setPadding(0, dp(10), 0, 0) }) }
            extra?.let { addView(it) }
            buttons.forEachIndexed { i, (name, action) ->
                addView(settingsRow(name, "") { if (previewAt >= 0) previewHomeSetup(previewAt + 1) else action() },
                    LinearLayout.LayoutParams(MATCH_PARENT, dp(44)).apply { topMargin = if (i == 0) dp(20) else dp(4) })
            }
        }
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(card)
        dialog.setOnKeyListener { _, code, event ->
            if (event.action == KeyEvent.ACTION_DOWN) recents.homePress.interruptedBy(code)
            false
        }
        dialog.window?.run {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(dp(if (extra != null) 600 else 480), ViewGroup.LayoutParams.WRAP_CONTENT)
            setDimAmount((if (frost) GlassStyle.FROSTED else glassLook().active)?.dim ?: 0.6f) // glass shows what is behind, so it needs less dimming
        }
        dialog.setOnDismissListener {
            if (cueAdbDialog === dialog) cancelCueAdb()
            if (setupDialog !== dialog) return@setOnDismissListener
            setupDialog = null // closed with Back or a button: setup stops here, and Settings can start it again
            setupStep = 0
            homeTest = 0
            previewAt = -1
        }
        setupDialog = dialog
        dialog.show()
        card.getChildAt(card.childCount - buttons.size).requestFocus()
    }

    /** Debug builds: every popup in turn, with buttons that only move on, to check the look on a TV. */
    internal fun previewHomeSetup(at: Int = 0) {
        previewAt = at
        when (at) {
            0 -> rolePopup()
            1 -> testPopup(1)
            2 -> servicePopup()
            3 -> restrictedPopup()
            4 -> adbPopup()
            5 -> donePopup()
            else -> setupDialog?.dismiss()
        }
    }

    private fun allAppsIntent(i: Intent?) =
        i?.action == Intent.ACTION_ALL_APPS || i?.getBooleanExtra(Remap.OPEN_ALL_APPS, false) == true

    /** Home pressed while already home: close whatever is open and go back to the start of the apps row. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent) // keep requests received before unlock or a theme recreation
        if (!ready) return
        // Home pressed in Android's settings means home, not settings; the screensaver's end comes in as Home too.
        if (intent.hasCategory(Intent.CATEGORY_HOME) && !prefs.getBoolean("return_dream", false)) prefs.edit().remove("return_settings").apply()
        if (intent.action == UPDATE_STATUS) return installStatus(intent)
        if (allAppsIntent(intent) || intent.getBooleanExtra(Remap.OPEN_RECENT_APPS, false)) return // onResume handles new and existing activities
        if (fakeSetup(intent)) return
        if (homeTest != 0 && intent.hasCategory(Intent.CATEGORY_HOME)) { // the Home press reached us: setup works
            homeTest = 0
            return donePopup()
        }
        // Plume as Android TV's home app, without the Home service: the system sends each Home press here as an intent.
        // The service counts presses itself and sends Recent apps as an extra (handled above), so skip it when it is on.
        if (intent.hasCategory(Intent.CATEGORY_HOME) && !prefs.getBoolean("return_dream", false) && HomeOverride.running == null &&
            recents.homePress.released(SystemClock.uptimeMillis())) return openAllApps(recent = true)
        val back = returnTo // set when Plume started the app that Home leaves
        returnTo = null
        if (editing) endEdit()
        endTopEdit()
        if (settingsScrim.visibility == View.VISIBLE) closeLauncherSettings()
        if (allApps.visibility == View.VISIBLE) closeAllApps()
        // Home from an app goes back to the tile or card it was started from, wherever focus is now. If Plume did not start the app,
        // or the tile or card is gone, Home starts again at the first tile.
        if (back?.let { homeViewFor(it) }?.requestFocus() == true) return
        watchScroll.scrollTo(0, 0)
        appRow.getChildAt(0)?.requestFocus()
    }

    @Deprecated("Home screen: Back only closes overlays")
    override fun onBackPressed() {
        if (!ready) return
        when {
            photoPreview != null -> finishPhotoPreview(false)
            settingsScrim.visibility == View.VISIBLE -> pageBack?.invoke() ?: closeLauncherSettings()
            allApps.visibility == View.VISIBLE && recents.isOpen && animationsOn() && ValueAnimator.areAnimatorsEnabled() ->
                recentWindows.leave { if (recents.isOpen) closeAllApps() }
            allApps.visibility == View.VISIBLE -> closeAllApps()
        }
    }

    // ---------- theme ----------

    // ---------- text over the wallpaper ----------
    // The wallpaper can be any photo, so the theme's text colour can vanish into it. A tiny copy of the wallpaper is
    // kept, and the clock block and the Continue watching text each take white or near-black, whichever stands out
    // more from the pixels right behind them. Plain wallpapers keep the theme's colour.

    internal var wpThumb: Bitmap? = null
    internal var wpFrames: List<Bitmap> = emptyList() // what the text is measured on: the still's thumb, or a video's frames
    internal var watchInk = Color.BLACK
    internal var iconInk = Color.BLACK
    internal var appsInk = Color.BLACK

    internal fun topIcons() = TOP_KEYS.keys.toList()
        .map { findViewById<ImageView>(it) }

    /** The glass surfaces that are on screen, so that a wallpaper change (or a blur that arrives late) reaches them. */
    internal val glassSurfaces = ArrayList<java.lang.ref.WeakReference<GlassDrawable>>()

    /** The shown picture, sharp, for Clear's lens ([glassSharp]); null unless Clear was the style when it loaded. */
    internal var sharpPixels: Bitmap? = null

    /** The shown picture (a video's first frame) as [glassScreen] pixels, not blurred; null for a plain background. */
    internal var glassPixels: IntArray? = null

    /** A card that is Frosted whatever the Glass setting is (see [homePopup]). */
    internal var frostedCard: java.lang.ref.WeakReference<GlassDrawable>? = null

    /**
     * The blur for menus, dialogs and the panel: softer than tiles so text stays readable.
     */
    internal var surfaceBlur: Bitmap? = null

    /** The look and the pixels that glass was last drawn for. */
    internal var glassShown: Pair<GlassLook, IntArray?>? = null

    internal var noteView: View? = null
    internal var noteHide: Runnable? = null

    /**
     * A short message at the bottom of the screen. With Glass it is a frosted pill, which fades in and out;
     * otherwise it is the system's toast. A message shown just before another screen opens keeps the system's toast
     * ([system]): the pill would stay behind that screen and nobody would see it.
     */
    internal fun toast(text: CharSequence, long: Boolean = false, system: Boolean = false) {
        if (system || !glassActive()) return Toast.makeText(this, text, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
        val root = findViewById<FrameLayout>(R.id.root)
        noteHide?.let { ui.removeCallbacks(it) }
        noteView?.let { root.removeView(it) }
        val pill = glassSurface(dp(24).toFloat()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(26), dp(13), dp(26), dp(13))
            alpha = 0f
            translationY = dp(14).toFloat()
            addView(label(text.toString(), 15f).apply {
                maxLines = 3
                ellipsize = null
                maxWidth = dp(640)
            })
        }
        root.addView(pill, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(34) })
        noteView = pill
        pill.animate().alpha(1f).translationY(0f).setDuration(200).setInterpolator(DECELERATE).start()
        noteHide = Runnable {
            pill.animate().alpha(0f).translationY(dp(8).toFloat()).setDuration(220).withEndAction { root.removeView(pill) }.start()
        }.also { ui.postDelayed(it, if (long) 3500L else 2000L) }
    }

    internal val photoWallpaper by lazy { PhotoWallpaperSurface(findViewById(R.id.photoWallpaper)) { ground } }

    internal var wallpaperLoad = 0
    internal var wallpaperFadeRunning = false
    internal var pendingWallpaperLoad: Pair<String, Bitmap?>? = null
    internal var folderPending = false
    internal var folderRetries = 0

    internal val folderRetryTask = Runnable {
        if (!isDestroyed && folderPending && currentWallpaper().startsWith("folder:")) {
            loadWallpaper()
        }
    }

    internal val photoObserver by lazy {
        object : ContentObserver(ui) {
            override fun onChange(selfChange: Boolean) {
                if (!isDestroyed && folderPending && currentWallpaper().startsWith("folder:")) {
                    loadWallpaper()
                }
            }
        }
    }

    internal var packCatalog = emptyList<PackPhoto>()
    internal var packBusy = false
    /** When Built-in last asked GitHub for new photos; once a day is enough, and each check hashes every photo. */
    internal var packCheckedAt = 0L
    internal var refreshPackPage: (() -> Unit)? = null

    internal var wallPreview: String? = null
    internal var hidden = false // stopped since settings opened another screen (a trampoline only pauses us)

    /** A picked wallpaper, shown whole: the panel and the dimming step aside until any button. */
    internal var previewBack: (() -> Unit)? = null

    internal var photoPreview: PhotoPreview? = null

    internal val bingChanged: () -> Unit = { if (currentWallpaper() == Bing.CHOICE) loadWallpaper() }

    /** Pictures that could not be used, until when they are left alone: a dead address or a picture that is not wide for hours, a failed network for minutes. */
    internal val showFailed = HashMap<String, Long>() // the io thread only

    internal var afterPhotoAccess: (() -> Unit)? = null // what asked, while Android's permission prompt is up
    internal val deck = ArrayDeque<Long>() // photos not shown yet this round; io thread only

    // ---------- remote keys ----------
    // Settings > Remote keys: press a key on the remote to pick it, then choose what it does. The work is done by
    // the Home key service (see Remap), which is why the page asks for it to be on.

    internal fun keysSummary() = Remap.all(this).size.let { if (it == 0) getString(R.string.key_unset) else resources.getQuantityString(R.plurals.n_keys, it, it) }

    internal fun pickKeys(focus: Int = 0) {
        val keys = Remap.all(this).entries.toList()
        showPage(getString(R.string.section_keys),
            listOf(page(getString(R.string.key_add)) { learnKey() }) + keys.map { (id, e) ->
                page(Remap.name(this, id), Remap.describe(this, e.short.ifEmpty { e.long })) { keyPage(id) }
            }, focus) { renderSettings(R.string.section_keys) }
    }

    /** Waits for the next key press (Back and the arrows are left alone so the page can always be left). */
    private fun learnKey() {
        if (HomeOverride.running == null) return Toast.makeText(this, getString(R.string.home_on_hint), Toast.LENGTH_LONG).show()
        val hint = label(getString(R.string.key_press_prompt), 15f).apply {
            maxLines = 5
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        Remap.learn = { e ->
            val id = Remap.id(e) // read now: the framework recycles the event as soon as the service returns
            ui.post { Remap.learn = null; keyPage(id) }
        }
        showPage(getString(R.string.key_add), emptyList(), top = hint) { Remap.learn = null; pickKeys() }
        pageExit = { Remap.learn = null }
    }

    private fun keyPage(id: String, focus: Int = 0) {
        val e = Remap.all(this)[id] ?: Remap.Entry("", "")
        showPage(Remap.name(this, id), listOf(
            page(getString(R.string.key_short), Remap.describe(this, e.short)) { pickAction(id, false) },
            page(getString(R.string.key_long), Remap.describe(this, e.long)) { pickAction(id, true) },
            page(getString(R.string.key_remove)) { Remap.put(this, id, "", ""); pickKeys() },
        ), focus) { pickKeys() }
    }

    /** Saves [action] as what [id] does on a press (or a hold) and returns to the key's page. */
    private fun setAction(id: String, hold: Boolean, action: String) {
        val e = Remap.all(this)[id] ?: Remap.Entry("", "")
        if (hold) Remap.put(this, id, e.short, action) else Remap.put(this, id, action, e.long)
        keyPage(id, if (hold) 1 else 0)
    }

    private fun pickAction(id: String, hold: Boolean) {
        val e = Remap.all(this)[id] ?: Remap.Entry("", "")
        val now = if (hold) e.long else e.short
        fun row(action: String, name: String) = page(name, if (action == now) CHOSEN else "") { setAction(id, hold, action) }
        val rows = listOf(
            row("", getString(R.string.key_unset)),
            row("none", getString(R.string.key_block)),
            page(getString(R.string.key_open_app), if (now.startsWith("app:") || now.startsWith("hdmi:")) Remap.describe(this, now) else "") {
                pickApp(id, hold, now)
            },
        ) + Remap.MEDIA.map { (k, v) -> row("media:$k", getString(v.second)) } +
            Remap.SYS.map { (k, v) -> row("sys:$k", getString(v.second)) } +
            Remap.OPEN.map { (k, v) -> row("open:$k", getString(v.second)) }
        showPage(getString(if (hold) R.string.key_long else R.string.key_short), rows) { keyPage(id, if (hold) 1 else 0) }
    }

    private fun pickApp(id: String, hold: Boolean, now: String) {
        // Every input counts, with or without a signal: sortedApps() has only the ones pinned to the row.
        showPage(getString(R.string.key_open_app), (sources + sortedApps().filter { !it.pkg.startsWith(HDMI) }).map { a ->
            val action = if (a.pkg.startsWith(HDMI)) "hdmi:" + a.pkg.removePrefix(HDMI) else "app:" + a.pkg
            page(a.label, if (action == now) CHOSEN else "") { setAction(id, hold, action) }
        }) { pickAction(id, hold) }
    }

    /** While the home screen shows, a folder wallpaper moves on to its next photo when its time is up. */
    internal val wallpaperTick = object : Runnable {
        override fun run() {
            if (currentWallpaper() == Bing.CHOICE) {
                Bing.refresh(applicationContext, prefs)
                ui.postDelayed(this, 60_000L)
                return
            }
            val every = photoEvery() * 60_000L
            val shows = currentWallpaper() == ShowsWall.CHOICE
            if (!shows && !currentWallpaper().startsWith("folder:")) return
            val wait = prefs.getLong(if (shows) "wp_show_at" else photoAtKey(), 0) + every - System.currentTimeMillis()
            if (wait <= 0) { if (shows) refreshShows() else nextPhoto() }
            ui.postDelayed(this, if (wait <= 0) every else wait)
        }
    }

    internal var upload: UploadServer? = null

    internal val settingsScrim by lazy { findViewById<View>(R.id.settingsScrim) }
    internal val settingsList by lazy { findViewById<LinearLayout>(R.id.settingsList) }

    internal var panelFrom: View? = null // focus to go back to when the panel closes

    internal var lastSettings = 0 // section used last, focused when settings open again

    internal var cueAdbSocket: Socket? = null
    internal var cueAdbDialog: Dialog? = null
    internal var cueAdbEndpoint = InetSocketAddress("127.0.0.1", 5555)
    internal var overlayAsked = false // the TV's overlay screen is open from Cue's rows

    internal fun <T> List<T>.step(current: T, dir: Int) = this[((indexOf(current) + dir) % size + size) % size]

    internal var pageBack: (() -> Unit)? = null
    internal var pageExit: (() -> Unit)? = null // cleanup when the page goes away (stops the upload server)

    internal var unlockedUntil = 0L // one PIN covers a few minutes of changes, until the home screen is left
    internal var pinFails = 0
    internal var pinWaitUntil = 0L // ponytail: in memory, so restarting Plume resets the wait; fine for kids at a remote
    internal var pinBox: View? = null

    /** A settings row; with [step], Left and Right change its value in place, and ‹ › show that while focused. */
    internal val pages = ArrayList<String>() // crumb and title of the settings pages open, from the main list down
    internal val spotlight by lazy { Spotlight() }

    /**
     * The settings panel's dim over the home screen, with a soft window over [area]'s part of it: the part the
     * selected section changes. It glides from part to part; null dims evenly. Animators follow the TV's animation scale.
     */
    internal inner class Spotlight : Drawable() {
        private val hole = RectF()
        private var open = 0f // 0: even dim, 1: the window fully clear
        private var anim: ValueAnimator? = null
        private val path = Path()

        fun reset() {
            anim?.cancel()
            open = 0f
            invalidateSelf()
        }

        fun show(target: RectF?) {
            anim?.cancel()
            val from = RectF(hole)
            val fromOpen = open
            // Coming from an even dim, the window opens in place rather than flying in from the last spot.
            if (target != null && open == 0f) from.set(target)
            anim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 260
                interpolator = DECELERATE
                addUpdateListener { a ->
                    val t = a.animatedValue as Float
                    if (target != null) hole.set(from.left + (target.left - from.left) * t, from.top + (target.top - from.top) * t,
                        from.right + (target.right - from.right) * t, from.bottom + (target.bottom - from.bottom) * t)
                    open = fromOpen + ((if (target == null) 0f else 1f) - fromOpen) * t
                    invalidateSelf()
                }
                start()
            }
        }

        private val scrimAlpha get() = glassLook().active?.scrim ?: SCRIM_ALPHA

        override fun draw(c: Canvas) {
            val dim = scrimAlpha shl 24
            if (open == 0f) return c.drawColor(dim)
            path.reset()
            path.addRoundRect(hole, dp(16).toFloat(), dp(16).toFloat(), Path.Direction.CW)
            c.save()
            c.clipOutPath(path)
            c.drawColor(dim)
            c.restore()
            c.save()
            c.clipPath(path)
            c.drawColor((scrimAlpha * (1 - open)).toInt() shl 24) // the window clears as it opens
            c.restore()
        }

        override fun setAlpha(a: Int) {}
        override fun setColorFilter(f: ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    /**
     * Extras for a settings row: an [icon] in front (outlined, filled while focused), a second line ([sub]), [choices]
     * side by side or drawn as small pictures ([art]), a wallpaper picture ([thumb]), a [help] line and the home [area]
     * it changes. [ext] marks a row that opens Android's settings, [header] a group's title and [hero] the big
     * wallpaper card at the top of the main list.
     */
    internal class RowStyle(val icon: Int? = null, val sub: String? = null, val choices: List<Pair<String, Int?>>? = null,
                           val thumb: Pair<String, Boolean>? = null, val help: String? = null, val area: Int? = null,
                           val art: String? = null, val ext: Boolean = false, val header: Boolean = false, val hero: Boolean = false,
                           val dim: String? = null, val logo: String? = null)

    // Settings colours, one set for each surface (dark or light, solid or glass). Over glass the text is a little
    // stronger and has a soft shadow, as the wallpaper's colour shows through the panel. Focus is always the brightest.
    internal fun ink(a: Float) = (fg and 0xFFFFFF) or ((a * 255).toInt() shl 24)
    internal fun restInk() = ink(if (dark) (if (glassActive()) .9f else .82f) else (if (glassActive()) .86f else .8f))
    internal fun valueInk(focused: Boolean = false) =
        if (focused) ink(if (dark) .85f else .8f) else ink(if (glassActive()) (if (dark) .68f else .64f) else .56f)
    internal fun focusInk() = if (dark) Color.WHITE else fg
    internal fun iconInk(focused: Boolean) = if (focused) focusInk() else ink(if (dark) (if (glassActive()) .8f else .7f) else .65f)

    internal fun TextView.panelShadow() {
        if (glassActive()) setShadowLayer(dp(3).toFloat(), 0f, dp(1).toFloat(), if (dark) 0x73000000 else 0x59FFFFFF)
    }

    private fun showNet(caps: NetworkCapabilities?) {
        val ethernet = caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        wifi.setImageResource(if (ethernet) R.drawable.ic_ethernet else R.drawable.ic_wifi)
        iconShadow(wifi) // the shadow takes the new picture's shape
        // Dim only the icon: the focus ring is the background and should stay full strength.
        wifi.imageAlpha = if (caps == null) 90 else 255
    }

    internal fun openSettings(action: String, data: Uri? = null) {
        try {
            startActivity(Intent(action, data))
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    // ---------- apps row ----------

    /** Labels and icons come from each app's resources, ~200 ms on this TV: done off the UI thread. */
    internal fun refreshApps(pack: String? = prefs.getString("icon_pack", null), selectPack: Boolean = false) {
        appsDirty = false
        val generation = ++appGeneration
        io.execute {
            val list = try {
                loadApps(packageManager, packageName)
            } catch (e: Exception) {
                ui.post { if (generation == appGeneration) {
                    appsDirty = true
                    if (selectPack) toast(getString(R.string.icon_pack_failed), long = true)
                } }
                return@execute
            }
            val stamp = IconPacks.stamp(this, pack)
            val artwork = if (pack == null) null else try {
                IconPacks.load(this, pack, list.mapNotNull { it.launch.component?.flattenToString() })
            } catch (e: Exception) {
                android.util.Log.w("Plume", "Icon pack unavailable: $pack", e)
                null
            }
            if (selectPack && pack != null && artwork == null) {
                ui.post { if (!isDestroyed && generation == appGeneration) {
                    toast(getString(R.string.icon_pack_failed), long = true)
                    updateIconPackSetting()
                } }
                return@execute
            }
            val inputs = hdmiInputs(this)
            val panel = Intent("com.cvte.intent.SHOW_INPUT").setPackage("com.cvte.tv.setting").takeIf {
                it.resolveActivityInfo(packageManager, PackageManager.MATCH_DEFAULT_ONLY)?.exported == true
            }
            ui.post {
                if (isDestroyed || generation != appGeneration) return@post
                if (selectPack) prefs.edit().putString("icon_pack", pack).apply()
                iconPack = artwork
                iconPackStamp = stamp
                if (inputs.isNotEmpty() && !prefs.getBoolean("inputs_moved", false)) moveInputsToSources(inputs)
                // Once: extra apps leave the home row. row_hidden lists the extras put back in from now on.
                if (!prefs.getBoolean("extras_moved", false)) prefs.edit().putBoolean("extras_moved", true)
                    .putStringSet("row_hidden", rowHiddenSet() - list.filter { it.extra }.map { it.pkg }.toSet()).apply()
                apps = list
                APPS = list
                sources = inputs
                SOURCES = inputs
                cvteSourcePanel = panel
                CVTE_SOURCE_PANEL = panel
                if (!topEditing) applyTopBar()
                renderApps()
                if (allApps.visibility == View.VISIBLE) {
                    val selected = currentFocus?.tag
                    openAllApps(recents.isOpen)
                    allAppsScreen.select(selected)
                }
                updateIconPackSetting()
            }
        }
    }

    private fun checkIconPack() {
        val pack = prefs.getString("icon_pack", null)
        val generation = appGeneration
        io.execute {
            val stamp = IconPacks.stamp(this, pack)
            ui.post {
                if (!isDestroyed && generation == appGeneration && stamp != iconPackStamp) refreshApps()
            }
        }
    }

    internal val inputCallback = object : TvInputManager.TvInputCallback() {
        override fun onInputAdded(id: String) = refreshApps()
        override fun onInputRemoved(id: String) = refreshApps()
        override fun onInputStateChanged(id: String, state: Int) = refreshApps()
    }

    // ---------- holding OK, and editing the apps row ----------

    /**
     * Hold detection lives here, not in View long-click: this TV's remote doesn't reliably trigger the
     * framework's long-press timer. We treat the first auto-repeat of OK as "held"; the long-click
     * listener in style() is a fallback for remotes that send no repeats. [holdFired] stops both firing.
     */
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_DOWN) recents.homePress.interruptedBy(e.keyCode)
        val before = currentFocus
        val used = routeKey(e)
        // Android plays the move sound only for keys nobody took. Our rows and homeNav take them, so play it
        // here when focus moved. A key nobody took gets Android's own sound, so never both.
        val after = currentFocus
        if (used && e.action == KeyEvent.ACTION_DOWN && after != null && after !== before) navSound(after, e)
        return used
    }

    /** The system's focus-move sound for a D-pad key; while held, its repeat sounds (Android 12+). */
    private fun navSound(v: View, e: KeyEvent) {
        val dir = when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> View.FOCUS_LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> View.FOCUS_RIGHT
            KeyEvent.KEYCODE_DPAD_UP -> View.FOCUS_UP
            KeyEvent.KEYCODE_DPAD_DOWN -> View.FOCUS_DOWN
            else -> return
        }
        v.playSoundEffect(
            if (Build.VERSION.SDK_INT >= 31) SoundEffectConstants.getConstantForFocusDirection(dir, e.repeatCount > 0)
            else SoundEffectConstants.getContantForFocusDirection(dir)
        )
    }

    private fun routeKey(e: KeyEvent): Boolean {
        if (!ready) return super.dispatchKeyEvent(e)
        photoPreview?.let { preview ->
            val released = e.action == KeyEvent.ACTION_UP && !e.isCanceled
            return when (e.keyCode) {
                KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                    if (released && preview.shown) finishPhotoPreview(true)
                    true
                }
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (released && preview.choices.size > 1) {
                        val step = if (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1
                        preview.index = (preview.index + step + preview.choices.size) % preview.choices.size
                        showPhotoPreview(preview)
                    }
                    true
                }
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> true
                else -> super.dispatchKeyEvent(e)
            }
        }
        if (wallPreview != null) { // a picked wallpaper shown whole: any button brings the panel back
            if (e.action == KeyEvent.ACTION_UP) endWallPreview()
            return true
        }
        val panel = cvteSourcePanel
        if (panel != null && !editing && !topEditing &&
            settingsScrim.visibility != View.VISIBLE && allApps.visibility != View.VISIBLE &&
            Remap.cvteSourceKey(e.keyCode, e.scanCode, Remap.all(this))) {
            if (e.action == KeyEvent.ACTION_UP && !e.isCanceled) openCvteSources(panel)
            return true
        }
        val confirm = e.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || e.keyCode == KeyEvent.KEYCODE_ENTER ||
            e.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
        if (topEditing && topEditKey(e, confirm)) return true
        if (confirm) {
            if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) holdFired = false
            if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount > 0) {
                if (!holdFired) currentFocus?.let { fireHold(it) }
                return true
            }
            if (e.action == KeyEvent.ACTION_UP && holdFired) {
                currentFocus?.isPressed = false
                return true
            }
        }
        // The settings panel is a vertical list: Left/Right step a row's value (its tag, see settingsRow) and
        // never leak focus to the home screen behind it. The PIN boxes and the city search box use them themselves.
        if (settingsScrim.visibility == View.VISIBLE && currentFocus !== pinBox && currentFocus !is EditText &&
            (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || e.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)
        ) {
            @Suppress("UNCHECKED_CAST")
            if (e.action == KeyEvent.ACTION_DOWN) (currentFocus?.tag as? (Int) -> Unit)?.let {
                it(if (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1)
                currentFocus?.let { v -> navSound(v, e) } // a value step sounds like a move
            }
            return true
        }
        // By title, the title is a pill you select: Left and Right (or OK) show another source.
        if (currentFocus === watchTitle && (confirm || e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || e.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)) {
            if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) cycleSource(if (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1)
            return true
        }
        if (editing && editKey(e, confirm)) return true
        // Per channel: Down on a card shows the next row, Up the one before (Up on the first goes to the apps).
        if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0 && cardsMode() == ShowRows.PER_CHANNEL && settingsScrim.visibility != View.VISIBLE &&
            allApps.visibility != View.VISIBLE && currentFocus?.getTag(R.id.watchRow) is Prog &&
            (e.keyCode == KeyEvent.KEYCODE_DPAD_DOWN || e.keyCode == KeyEvent.KEYCODE_DPAD_UP) &&
            pageSource(if (e.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) 1 else -1)
        ) return true
        if (e.action == KeyEvent.ACTION_DOWN && settingsScrim.visibility != View.VISIBLE && allApps.visibility != View.VISIBLE) {
            isl.cueRepeat = e.repeatCount
            currentFocus?.let { homeNav(it, e.keyCode) }?.let { it.requestFocus(); return true }
        }
        return super.dispatchKeyEvent(e)
    }

    internal var activeMenu: PopupWindow? = null

    // ---------- the top bar ----------

    /** The bar's icons in their default order, with the key each is saved under. */
    internal val TOP_KEYS = linkedMapOf(R.id.wifi to "wifi", R.id.sourcesButton to "sources", R.id.allAppsButton to "apps",
        R.id.systemSettings to "system", R.id.launcherSettings to "plume", R.id.timerButton to "timer", R.id.powerButton to "power",
        R.id.recentsButton to "recents", R.id.screensaverButton to "screensaver")

    // ---------- editing the top bar, right on the bar ----------
    // Hold OK on any icon: the bar goes into edit mode and a panel under it shows the icons that are not on it.
    // Everything is a key press on the bar itself: OK lifts an icon, Left and Right move it, OK places it, Down
    // takes it off. OK on an icon in the panel puts it on the bar; on a full bar it takes the place of one icon.
    // Every change is saved when it is placed, so Back only puts back a lifted icon, then ends editing.

    internal var topTray: LinearLayout? = null // the panel under the bar; null when the bar is not being edited
    internal var trayIcons: LinearLayout? = null
    internal var trayCount: TextView? = null
    internal var trayName: TextView? = null
    internal var trayHint: TextView? = null
    internal var movingTop: View? = null // the lifted icon: Left and Right move it, OK places it
    internal var topLive: List<Int> = emptyList() // the order on screen while editing
    internal var topBefore: List<Int> = emptyList() // the order when the icon was lifted, for Back
    internal var swapIn: Int? = null // a full bar: the icon being added
    internal var swapOut: Int? = null // and the one it takes the place of

    internal val topEditing get() = topTray != null

    internal var moveOnce = false // moving one app from the hold menu: OK places it and editing ends

    /** A page of on/off rows saved as the set of keys that are off; [done] runs on Back. */
    /** [pref] holds the keys switched from where they start: on, or off for the keys in [startsOff]. */
    internal fun toggles(title: String, items: List<Pair<String, String>>, pref: String, on: String, off: String, focus: Int = 0,
                        startsOff: Set<String> = emptySet(), done: () -> Unit) {
        val offSet = prefs.getStringSet(pref, emptySet())!!
        showPage(title, items.mapIndexed { i, (name, key) ->
            page(name, if ((key in offSet) != (key in startsOff)) off else on) {
                prefs.edit().putStringSet(pref, if (key in offSet) offSet - key else offSet + key).apply()
                toggles(title, items, pref, on, off, i, startsOff, done)
            }
        }, focus, back = done)
    }

    internal var openedFrom: WeakReference<View>? = null // the tile or card an app was opened from, until we come back

    /** What Home goes back to: the pressed tile's package or the pressed card's [cardKey], and null for an app that Plume did not start. */
    internal var returnTo: String? = null

    // ---------- all apps ----------

    internal val allAppsScreen: AllApps by lazy { AllApps(this) }
    internal val recentWindows: RecentWindows by lazy { RecentWindows(this) { recents.isOpen } }
    internal val recents: RecentApps by lazy { RecentApps(this, allAppsScreen, recentWindows) }

    /** All apps, or Recent apps ([recent]) with window [at] selected; both share one frame, so one hides the other. */
    internal fun openAllApps(recent: Boolean = false, at: Int = -1) {
        if (recent) return recents.open(at)
        recents.hide()
        allAppsScreen.open()
    }

    /** A button in the home row's tile style (glass or rim card, rise on focus); [small] for the quiet ones. */
    internal fun pill(text: String, small: Boolean = false, onClick: () -> Unit) = LinearLayout(this).apply {
        id = View.generateViewId()
        gravity = Gravity.CENTER
        if (small) setPadding(dp(14), dp(6), dp(14), dp(6)) else setPadding(dp(18), dp(8), dp(18), dp(8))
        addView(label(text, if (small) 13f else 15f))
        style(this, dp(8), card = true)
        elevation = 0f
        setOnClickListener { onClick() }
    }

    internal fun closeAllApps() {
        allApps.visibility = View.GONE
        val back = recents.close()
        findViewById<View>(R.id.content).visibility = View.VISIBLE
        homeFocusable(true)
        renderApps()
        // The row is rebuilt, so a tile is found again by its tag; the top icons stay the same views.
        val again = back?.second?.let { homeViewFor(it) } ?: back?.first?.get()?.takeIf { it.isAttachedToWindow }
        (again ?: findViewById(R.id.allAppsButton)).requestFocus() // back where it was opened from
    }

    // ---------- screensaver ----------
    // Gallery on: remember whatever screensaver was set (Aerial Views here) and switch to ours.
    // Gallery off: put that one back. Needs the adb-granted WRITE_SECURE_SETTINGS, like the Home service.

    private fun gallery() = ComponentName(this, GalleryDream::class.java).flattenToString()

    private fun currentScreensaver() = Settings.Secure.getString(contentResolver, "screensaver_components").orEmpty()

    internal fun galleryOn() = currentScreensaver() == gallery()

    internal fun screensaverName(component: String = currentScreensaver()): String {
        val pkg = ComponentName.unflattenFromString(component)?.packageName ?: return getString(R.string.off)
        return try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            getString(R.string.system_default)
        }
    }

    /** The folder the Gallery screensaver shows instead of paintings, or null for paintings. */
    internal fun photoScreensaver() = prefs.getString("ss_folder", null)?.takeIf { it != AERIAL_SCREENSAVER }

    internal fun aerialScreensaverOn() = galleryOn() && prefs.getString("ss_folder", null) == AERIAL_SCREENSAVER

    internal fun pickScreensaver(focus: Int = 0) {
        val paintings = galleryOn() && photoScreensaver() == null && !aerialScreensaverOn()
        val photos = galleryOn() && photoScreensaver() != null
        val other = if (galleryOn()) prefs.getString("prev_screensaver", "").orEmpty() else currentScreensaver()
        showPage(getString(R.string.screensaver), listOf(
            page(getString(R.string.gallery_paintings), if (paintings) CHOSEN else if (downloading) getString(R.string.downloading) else PAINTINGS_MB) {
                useGallery(null)
                pickScreensaver(0)
            },
            page(getString(R.string.aerial_views), if (aerialScreensaverOn()) CHOSEN else aerialFiles(this).size.let { resources.getQuantityString(R.plurals.n_scenes, it, it) }) {
                pickAerialScenes()
            },
            page(getString(R.string.your_photos), if (photos) "${wallpaperName(photoScreensaver()!!)} $CHOSEN" else "") {
                pickFolder({ pickScreensaver(2) }) { choice ->
                    useGallery(choice)
                    pickScreensaver(2)
                }
            },
            page(screensaverName(other), if (galleryOn()) "" else CHOSEN) {
                if (galleryOn()) stopGallery()
                pickScreensaver(3)
            },
        ), focus) { renderSettings(R.string.screensaver) }
    }

    @Volatile private var aerialDownload: String? = null // the scene file being fetched, one at a time

    /**
     * Aerial Views: turn it on, then the Apple scenes. A scene on disk (from here or from the video wallpaper)
     * plays at once; selecting it offers Remove. A scene not on disk downloads into the shared wallpaper folder.
     */
    private fun pickAerialScenes(focus: Int = 0) {
        val dir = wallpaperDir() ?: return
        val onDisk = aerialFiles(this)
        val mb = onDisk.sumOf { it.length() } / (1024 * 1024)
        val rows = listOf(
            page(getString(R.string.use_aerial_views), if (aerialScreensaverOn()) CHOSEN else resources.getQuantityString(R.plurals.aerial_on_disk, onDisk.size, onDisk.size, mb)) {
                if (onDisk.isEmpty()) toast(getString(R.string.aerial_download_first), long = true)
                else useGallery(AERIAL_SCREENSAVER)
                pickAerialScenes(0)
            },
        ) + aerialScenes(this).groupBy { it.category }.entries.sortedByDescending { it.value.size }.mapIndexed { i, (kind, list) ->
            val have = list.count { File(dir, it.file).isFile }
            page(kind, "${resources.getQuantityString(R.plurals.n_scenes, list.size, list.size)}${if (have > 0) " · $have ✓" else ""}  ›") {
                pickAerialKind(kind, list.sortedBy { it.name }) { pickAerialScenes(i + 1) }
            }
        }
        showPage(getString(R.string.aerial_views), rows, focus) { pickScreensaver(1) }
    }

    /** One kind of Apple scene for the screensaver: OK downloads a scene, or offers to remove one that is on the TV. */
    private fun pickAerialKind(kind: String, scenes: List<VideoScene>, focus: Int = 0, back: () -> Unit) {
        val dir = wallpaperDir() ?: return
        showPage(kind, scenes.mapIndexed { i, scene ->
            val file = File(dir, scene.file)
            val value = when {
                aerialDownload == scene.file -> getString(R.string.downloading)
                file.isFile -> "${file.length() / (1024 * 1024)} MB"
                else -> ""
            }
            page(scene.name, value) {
                if (file.isFile) removeAerialScene(scene, file) { pickAerialKind(kind, scenes, i, back) }
                else downloadAerialScene(scene, file) { pickAerialKind(kind, scenes, i, back) }
            }
        }, focus, crumb = getString(R.string.aerial_views)) { back() }
    }

    private fun removeAerialScene(scene: VideoScene, file: File, back: () -> Unit) {
        showPage(scene.name, listOf(page(getString(R.string.delete)) {
            val choice = "video:${file.name}"
            // The wallpaper still uses it: keep it, or Home would lose its picture.
            if (choice == prefs.getString("wp_light", null) || choice == prefs.getString("wp_dark", null)) {
                toast(getString(R.string.aerial_in_use), long = true)
            } else {
                file.delete()
                if (aerialScreensaverOn() && aerialFiles(this).isEmpty()) stopGallery()
            }
            back()
        })) { back() }
    }

    private fun downloadAerialScene(scene: VideoScene, file: File, back: () -> Unit) {
        if (aerialDownload != null) return toast(getString(R.string.downloading))
        aerialDownload = scene.file
        back()
        io.execute {
            val ok = downloadVideoScene(scene, file, AtomicBoolean(false)) {}
            ui.post {
                aerialDownload = null
                if (isDestroyed) return@post
                if (!ok) toast(getString(R.string.video_download_failed), long = true)
                if (settingsScrim.visibility == View.VISIBLE) back()
            }
        }
    }

    /** Gallery on, with paintings ([folder] null, downloaded first if needed) or a folder of photos. */
    private fun useGallery(folder: String?) {
        prefs.edit().putString("ss_folder", folder).apply()
        if (folder == null && !paintingsReady(this)) return downloadPaintings { useGallery(null) }
        if (folder != null) paintingsDir(this).deleteRecursively() // not needed for photos: give the space back
        if (galleryOn()) return
        if (checkSelfPermission(WRITE_SECURE) != PackageManager.PERMISSION_GRANTED) {
            // Without the adb permission Plume can't switch it itself; Android's own list has getString(R.string.gallery).
            toast(getString(R.string.choose_gallery_hint), long = true, system = true)
            return openScreensaverSettings()
        }
        prefs.edit().putString("prev_screensaver", currentScreensaver()).apply()
        Settings.Secure.putString(contentResolver, "screensaver_components", gallery())
        Settings.Secure.putInt(contentResolver, "screensaver_enabled", 1)
    }

    /** Back to whatever screensaver was set before Gallery. */
    private fun stopGallery() {
        if (checkSelfPermission(WRITE_SECURE) != PackageManager.PERMISSION_GRANTED) return openScreensaverSettings()
        Settings.Secure.putString(contentResolver, "screensaver_components", prefs.getString("prev_screensaver", "") ?: "")
        paintingsDir(this).deleteRecursively() // another screensaver is in charge: give the space back
    }

    private fun readDreamSetting(key: String): String? = if (key == Settings.System.SCREEN_OFF_TIMEOUT)
        Settings.System.getString(contentResolver, key) else Settings.Secure.getString(contentResolver, key)

    internal fun screensaverDelayName(): String {
        if (readDreamSetting("screensaver_enabled") == "0") return getString(R.string.never)
        val key = if (fireTv() && readDreamSetting("contextual_screen_off_timeout") != null)
            "contextual_screen_off_timeout" else Settings.System.SCREEN_OFF_TIMEOUT
        val ms = readDreamSetting(key)?.toLongOrNull() ?: return ""
        if (ms <= 0 || ms % 60_000 != 0L) return ""
        val minutes = (ms / 60_000).toInt()
        return resources.getQuantityString(R.plurals.screensaver_minutes, minutes, minutes)
    }

    internal fun pickScreensaverDelay() {
        if (checkSelfPermission(WRITE_SECURE) != PackageManager.PERMISSION_GRANTED) {
            val hint = label(getString(R.string.screensaver_delay_permission) + "\n\nadb shell pm grant $packageName $WRITE_SECURE", 14f)
                .apply { maxLines = 8; ellipsize = null }
            return showPage(getString(R.string.screensaver_timing),
                listOf(page(getString(R.string.act_settings), "") { openScreensaverSettings() }), top = hint) {
                renderSettings(R.string.screensaver_timing)
            }
        }
        val choices = SCREENSAVER_DELAYS
        val current = screensaverDelayName()
        showPage(getString(R.string.screensaver_timing), choices.map { minutes ->
            val name = if (minutes == 0) getString(R.string.never)
                else resources.getQuantityString(R.plurals.screensaver_minutes, minutes, minutes)
            page(name, if (name == current) CHOSEN else "") {
                try {
                    saveScreensaverDelay(minutes, fireTv(), { readDreamSetting(it) }) { key, value ->
                        if (key == Settings.System.SCREEN_OFF_TIMEOUT) Settings.System.putString(contentResolver, key, value)
                        else Settings.Secure.putString(contentResolver, key, value)
                    }
                } catch (e: Exception) {
                    android.util.Log.w("Plume", "Could not save screensaver timing", e)
                    toast(getString(R.string.screensaver_delay_failed), long = true)
                }
                pickScreensaverDelay()
            }
        } + page(getString(R.string.act_settings), "") { openScreensaverSettings() },
            maxOf(0, choices.indexOfFirst { minutes ->
                current == if (minutes == 0) getString(R.string.never)
                    else resources.getQuantityString(R.plurals.screensaver_minutes, minutes, minutes)
            })) { renderSettings(R.string.screensaver_timing) }
    }

    /** Android's screensaver settings (timing, sleep): plain Android TV and Google TV name them differently. */
    private fun openScreensaverSettings() {
        returnTo(R.string.screensaver_timing)
        for (action in listOf(Settings.ACTION_DREAM_SETTINGS, "com.google.android.tv.settings.ambient")) {
            try {
                return startActivity(Intent(action))
            } catch (e: Exception) {
            }
        }
        openSettings(Settings.ACTION_SETTINGS)
    }

    @Volatile internal var downloading = false

    /**
     * Fetches the Gallery paintings into a temporary folder and only swaps it in once every file arrived,
     * so a dropped connection never leaves a half-filled Gallery behind.
     */
    private fun downloadPaintings(then: () -> Unit) =
        download(PAINTINGS_URL, PAINTING_FILES, paintingsDir(this), getString(R.string.downloading_paintings, PAINTINGS_MB), R.string.paintings_failed) { ok ->
            if (ok) then()
            if (settingsScrim.visibility == View.VISIBLE) renderSettings(R.string.screensaver)
        }

    /** Fetches [files] from [url] into [dir], all or nothing; [done] runs on the UI thread with whether they all arrived. */
    private fun download(url: String, files: List<String>, dir: File, start: String, failed: Int, done: (Boolean) -> Unit) {
        if (downloading) return
        downloading = true
        toast(start)
        Thread {
            val part = File(dir.path + ".part").apply { deleteRecursively(); mkdirs() }
            val ok = try {
                for (f in files) openStream(url + f).use { input ->
                    File(part, f).outputStream().use { input.copyTo(it) }
                }
                dir.deleteRecursively()
                part.renameTo(dir)
            } catch (e: Exception) {
                android.util.Log.w("Plume", "download from $url failed ($e)")
                part.deleteRecursively()
                false
            }
            ui.post {
                if (isDestroyed) return@post
                downloading = false
                if (!ok) toast(getString(failed), long = true)
                done(ok)
            }
        }.start()
    }

    internal fun testScreensaver() {
        returnTo(R.string.test_screensaver, dream = !galleryOn())
        startScreensaver()
    }

    /** Plume previews its own content; other screensavers use the system entry point. */
    private fun startScreensaver() {
        if (galleryOn()) return startActivity(Intent(this, GalleryPreview::class.java))
        try {
            startActivity(Intent(Intent.ACTION_MAIN).setClassName("com.android.systemui", "com.android.systemui.Somnambulator"))
        } catch (e: Exception) {
            toast(getString(R.string.cant_dream))
        }
    }

    // ---------- updates (GitHub releases) ----------
    // Checked once a day from the home screen; a new version is announced once, then waits in settings.
    // The APK goes to a file in the cache, then into an install session. TVs without the confirm box open that file in
    // their own installer (see ApkProvider). The file is deleted when an update fails or is cancelled, and by the new
    // version when it starts (see Updated).

    @Volatile internal var checking = false
    @Volatile internal var updating = false

    internal fun myVersion() = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()

    /** The newer version a check found, if any (null again once it's installed). */
    internal fun availableUpdate() = prefs.getString("upd_ver", null)?.takeIf { newerVersion(it, myVersion()) }

    private fun checkUpdate(force: Boolean) {
        if (checking || !force && System.currentTimeMillis() - prefs.getLong("upd_time", 0) < 24 * 3600_000L) return
        checking = true
        if (force) renderSettings(R.string.updates)
        io.execute {
            val latest = try {
                getJson("https://api.github.com/repos/$REPO/releases/latest").getString("tag_name").removePrefix("v")
            } catch (e: Exception) {
                android.util.Log.w("Plume", "update check failed ($e)")
                null
            }
            if (latest != null) prefs.edit().putString("upd_ver", latest).putLong("upd_time", System.currentTimeMillis()).apply()
            ui.post {
                if (isDestroyed) return@post
                checking = false
                val ver = availableUpdate()
                if (ver != null && (force || prefs.getString("upd_told", null) != ver)) {
                    prefs.edit().putString("upd_told", ver).apply()
                    if (!force) toast(getString(R.string.update_available_toast, ver), long = true)
                } else if (force) {
                    toast(if (latest == null) getString(R.string.update_check_failed) else getString(R.string.up_to_date_toast))
                }
                updateBadge()
                if (settingsScrim.visibility == View.VISIBLE) renderSettings(R.string.updates)
            }
        }
    }

    private var transferringSettings = false

    internal fun showBackup() {
        showPage(getString(R.string.backup), listOf(
            page(getString(R.string.save_settings), "") {
                unlock(back = { showBackup() }) {
                    if (settingsScrim.visibility != View.VISIBLE) showPanel()
                    transferSettings(false)
                }
            },
            page(getString(R.string.load_settings), "") { confirmLoadSettings() },
        ), top = label(getString(R.string.help_settings_transfer), 14f).apply { maxLines = 6; ellipsize = null }) {
            renderSettings(R.string.backup)
        }
    }

    private fun confirmLoadSettings() = unlock(back = { showBackup() }) {
        if (settingsScrim.visibility != View.VISIBLE) showPanel()
        val path = try { SettingsTransfer.file(this).path } catch (e: Exception) {
            toast(getString(R.string.settings_transfer_failed), long = true)
            return@unlock
        }
        showPage(getString(R.string.load_settings), listOf(
            page(getString(R.string.load_settings), "") { transferSettings(true) },
            page(getString(R.string.cancel), "") { showBackup() },
        ), top = label(getString(R.string.settings_load_warning, path), 14f).apply { maxLines = 12; ellipsize = null }) {
            showBackup()
        }
    }

    private fun transferSettings(load: Boolean) {
        if (transferringSettings) return
        transferringSettings = true
        val snapshot = prefs.all
        io.execute {
            val result = runCatching {
                val file = SettingsTransfer.file(this)
                val list = loadApps(packageManager, packageName)
                val extras = list.filter { it.extra }.map { it.pkg }.toSet()
                if (load) SettingsTransfer.restore(prefs, SettingsTransfer.load(file), extras)
                else SettingsTransfer.save(file, snapshot + mapOf("row_extras" to extras, "row_apps" to list.map { it.pkg }.toSet()))
                file.path
            }
            ui.post {
                transferringSettings = false
                if (isDestroyed) return@post
                result.onSuccess { path ->
                    if (load) {
                        prefs.edit().remove("reopen_settings").remove("return_settings").remove("return_dream").apply()
                        recreate()
                    } else showPage(getString(R.string.save_settings), listOf(
                        page(getString(R.string.done), "") { showBackup() },
                    ), top = label(getString(R.string.settings_saved, path), 14f).apply { maxLines = 12; ellipsize = null }) {
                        showBackup()
                    }
                }.onFailure { e ->
                    android.util.Log.w("Plume", "Settings transfer failed", e)
                    toast(getString(R.string.settings_transfer_failed), long = true)
                }
            }
        }
    }

    /** What's new in this version (the CHANGELOG.md section the build put in), with check or install on top. */
    internal fun showUpdates() {
        prefs.edit().putString("seen_notes", myVersion()).apply()
        updateBadge()
        val ver = availableUpdate()
        showPage(getString(R.string.whats_new_title, myVersion()), listOf(
            if (ver != null) page(getString(R.string.install_update, ver)) { installUpdate(ver) }
            else page(getString(R.string.check_updates)) { checkUpdate(force = true) },
        ), back = { renderSettings(R.string.updates) })
        // Focusable, lit on focus, so Down walks through notes longer than the panel and it scrolls along.
        getString(R.string.whats_new).split('\n').forEach {
            if (it.startsWith("#")) {
                settingsList.addView(label(it.substring(1), 13f).apply {
                    setTypeface(typeface, Typeface.BOLD)
                    setPadding(dp(14), dp(18), dp(14), dp(2))
                })
                return@forEach
            }
            settingsList.addView(label("", 13f).apply {
                text = noteText(it)
                maxLines = Int.MAX_VALUE
                ellipsize = null
                alpha = 0.7f
                isFocusable = true
                setOnFocusChangeListener { v, focused -> v.alpha = if (focused) 1f else 0.7f }
                setPadding(dp(14), dp(10), dp(14), dp(2))
            })
        }
        settingsList.getChildAt(0).nextFocusDownId = View.NO_ID // showPage stops Down at its last row
        settingsList.getChildAt(settingsList.childCount - 1).let { it.id = View.generateViewId(); it.nextFocusDownId = it.id }
    }

    /** A What's new entry with a bullet, its **marked** words bold and the marks removed. */
    private fun noteText(entry: String): SpannableString {
        val parts = entry.split("**")
        val s = SpannableString(parts.joinToString(""))
        var at = 0
        parts.forEachIndexed { i, part ->
            if (i % 2 == 1) s.setSpan(StyleSpan(Typeface.BOLD), at, at + part.length, 0)
            at += part.length
        }
        s.setSpan(BulletSpan(dp(10), fg), 0, s.length, 0)
        return s
    }

    /** Notes the user hasn't opened since updating. A fresh install has nothing new to tell. */
    internal fun notesUnseen(): Boolean {
        val info = packageManager.getPackageInfo(packageName, 0)
        return info.firstInstallTime != info.lastUpdateTime && prefs.getString("seen_notes", null) != info.versionName
    }

    private val badge by lazy { GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(BADGE) } }

    /** A dot on the Plume settings icon while an update waits or its notes are unread. */
    private fun updateBadge() {
        val icon = findViewById<ImageView>(R.id.launcherSettings)
        icon.overlay.clear()
        if (availableUpdate() == null && !notesUnseen()) return
        val size = dp(9)
        badge.setBounds(icon.width - size - dp(3), dp(3), icon.width - dp(3), dp(3) + size)
        icon.overlay.add(badge)
    }

    private fun installUpdate(ver: String) {
        if (updating) return
        if (!packageManager.canRequestPackageInstalls()) {
            toast(getString(R.string.allow_installs), long = true, system = true)
            return openSettings(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
        }
        updating = true
        renderSettings(R.string.updates)
        val installer = packageManager.packageInstaller
        val apk = File(cacheDir, ApkProvider.NAME)
        io.execute {
            val ok = try {
                apk.delete()
                // Copied by hand, not copyTo, so Cue can show how far the download is.
                val conn = URL("https://github.com/$REPO/releases/download/v$ver/Plume.apk").openConnection() as HttpURLConnection
                conn.connectTimeout = 5000
                conn.readTimeout = 5000
                val total = conn.contentLengthLong
                ui.post { isl.updateDone = 0f; isl.show() }
                conn.inputStream.use { input ->
                    apk.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var got = 0L
                        var shown = 0
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            got += n
                            val pc = if (total > 0) (got * 100 / total).toInt() else 0
                            if (pc != shown) { shown = pc; ui.post { isl.updateDone = pc / 100f; isl.show() } }
                        }
                    }
                }
                ui.post { isl.updateDone = 1f; isl.show() }
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                params.setAppPackageName(packageName)
                // Android 12+ can skip the confirm box when we're the app's installer; otherwise Android asks.
                if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                val id = installer.createSession(params)
                installer.openSession(id).use { session ->
                    try {
                        apk.inputStream().use { input ->
                            session.openWrite("Plume.apk", 0, apk.length()).use { out ->
                                input.copyTo(out)
                                session.fsync(out)
                            }
                        }
                    } catch (e: Exception) {
                        session.abandon()
                        throw e
                    }
                    val done = PendingIntent.getActivity(this, 0,
                        Intent(this, MainActivity::class.java).setAction(UPDATE_STATUS),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
                    session.commit(done.intentSender)
                }
                true
            } catch (e: Exception) {
                android.util.Log.w("Plume", "update download failed ($e)")
                apk.delete()
                false
            }
            ui.post {
                if (isDestroyed) return@post
                if (!ok) {
                    isl.updateDone = -1f
                    isl.show()
                    updating = false
                    toast(getString(R.string.update_download_failed), long = true)
                }
                if (settingsScrim.visibility == View.VISIBLE) renderSettings(R.string.updates)
            }
        }
    }

    /** The install session reports back here: show Android's confirm box (or the TV's own installer), or say why it failed. */
    private fun installStatus(intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            try {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)?.let { startActivity(it) }
                return
            } catch (_: ActivityNotFoundException) {
                // Some TVs (Xiaomi HyperOS) have no confirm box: their own installer takes the file instead.
                return openApk()
            }
        }
        updating = false
        isl.updateDone = -1f
        isl.show()
        if (status != PackageInstaller.STATUS_SUCCESS) {
            File(cacheDir, ApkProvider.NAME).delete()
            val why = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
            android.util.Log.w("Plume", "update install failed: $status $why")
            if (status != PackageInstaller.STATUS_FAILURE_ABORTED) {
                toast(getString(R.string.update_install_failed), long = true)
            }
        }
        if (settingsScrim.visibility == View.VISIBLE) renderSettings(R.string.updates)
    }

    /** Opens the file in the TV's own installer, for a TV without the confirm box. */
    private fun openApk() {
        updating = false
        try {
            startActivityForResult(Intent(Intent.ACTION_VIEW)
                .setDataAndType(ApkProvider.uri(this), "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), INSTALL_REQUEST)
        } catch (_: Exception) {
            installerClosed()
            toast(getString(R.string.update_install_failed), long = true)
        }
        if (settingsScrim.visibility == View.VISIBLE) renderSettings(R.string.updates)
    }

    /**
     * Only now drops the waiting session: dropping it sends its result back to this activity, which would bring Plume
     * back over the installer. After a successful update Plume restarts instead, and Updated drops it.
     */
    private fun installerClosed() {
        dropSessions(this)
        File(cacheDir, ApkProvider.NAME).delete()
    }

    // ---------- weather (under the date) ----------
    // Location comes from the public IP (ipwho.is): a TV has no GPS and Android TV no location service.
    // Weather is Open-Meteo. Both are free and keyless. We always fetch Celsius and convert, so
    // switching units needs no refetch. The last reading is kept in prefs and shows instantly.

    internal val weatherTick = object : Runnable {
        override fun run() {
            refreshWeather()
            ui.postDelayed(this, 30 * 60_000L)
        }
    }

    internal fun refreshWeather() {
        if (prefs.getString("weather", "off") == "off") return
        if (System.currentTimeMillis() - prefs.getLong("wx_time", 0) < 25 * 60_000L) return
        io.execute {
            try {
                if (!fetchWeather(prefs, ::getJson)) return@execute
                ui.post { if (!isDestroyed) showWeather() }
            } catch (e: Exception) {
                android.util.Log.w("TvHome", "weather failed ($e)") // keep the last reading; next tick retries
            }
        }
    }

    internal fun showWeather() {
        val view = findViewById<TextView>(R.id.weather)
        val unit = prefs.getString("weather", "off")
        if (unit == "off" || !prefs.contains("wx_temp")) {
            view.visibility = View.GONE
            return
        }
        val c = prefs.getFloat("wx_temp", 0f)
        val temp = Math.round(if (unit == "f") c * 9 / 5 + 32 else c)
        // Sits after the date on the same line: an icon for the sky, then the temperature. The city stays in settings.
        val code = prefs.getInt("wx_code", 0)
        view.text = "$temp°"
        view.contentDescription = "$temp° ${weatherWord(code)}"
        val icon = getDrawable(weatherIcon(code, prefs.getBoolean("wx_day", true)))!!.mutate().apply { setBounds(0, 0, dp(18), dp(18)) }
        view.setCompoundDrawablesRelative(icon, null, null, null)
        view.compoundDrawableTintList = ColorStateList.valueOf(view.currentTextColor)
        view.visibility = View.VISIBLE
        view.post { fitInk() }
    }

    /** The same WMO codes as icons. Clear and partly cloudy have a night version. */
    /** WMO weather codes, as Open-Meteo reports them. */
    private fun weatherWord(code: Int) = when (code) {
        0 -> getString(R.string.wx_clear)
        1, 2 -> getString(R.string.wx_partly_cloudy)
        3 -> getString(R.string.wx_cloudy)
        45, 48 -> getString(R.string.wx_fog)
        in 51..57 -> getString(R.string.wx_drizzle)
        in 61..67, in 80..82 -> getString(R.string.wx_rain)
        in 71..77, 85, 86 -> getString(R.string.wx_snow)
        in 95..99 -> getString(R.string.wx_thunderstorm)
        else -> ""
    }

    internal fun getJson(url: String) = JSONObject(openStream(url).use { it.readBytes().decodeToString() })

    internal var cardsPage = false

    /** Where the new content of a source change comes from: +1 right or below, -1 left or above (the key's direction). */
    internal var switchX = 0
    internal var switchY = 0

    internal var watchList = emptyList<Prog>()

    // ---------- shared view bits ----------

    // ponytail: never evicted; only settled sizes are baked (see Baked.draw), so it holds a few per tile shape
    internal val baked = HashMap<String, Bitmap>()

    /** Supporting text: the secondary grey in dark mode, [lightAlpha] of the main colour in light mode. */
    internal fun TextView.secondary(lightAlpha: Float) = if (dark) setTextColor(text2()) else alpha = lightAlpha

    /** A name that stays inside its box: it scrolls slowly while its tile is selected if it is too wide (see FittingLabel). */
    internal fun fittingLabel(text: String, size: Float) = FittingLabel(this).apply {
        this.text = text
        textSize = size
        setTextColor(fg)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    internal fun label(text: String, size: Float) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(fg)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    internal companion object {
        val CUE_IDLE_NAMES = listOf(R.string.isl_idle_1, R.string.isl_idle_5, R.string.never)
        val CUE_PRIVACY = listOf("full", "app", "hidden")
        val CUE_PRIVACY_NAMES = listOf(R.string.isl_privacy_full, R.string.isl_privacy_app, R.string.isl_privacy_hidden)
        val CUE_WX_ROWS = setOf(R.string.isl_wx_rain_row)
        var fakeDevice: String? = null // debug builds: see fakeSetup()
        var fakeSdk = 0
        const val TV_LISTINGS = "android.permission.READ_TV_LISTINGS"
        const val WRITE_SECURE = "android.permission.WRITE_SECURE_SETTINGS"
        const val ROLE_REQUEST = 2
        const val INSTALL_REQUEST = 4
        val ROW_ALIGN = linkedMapOf( // setting -> its name, and the row's gravity in the scroller
            "left" to (R.string.align_left to Gravity.START),
            "centre" to (R.string.align_centre to Gravity.CENTER_HORIZONTAL),
            "right" to (R.string.align_right to Gravity.END),
        )
        const val SCRIM_ALPHA = 0x99 // the settings panel's dim over the home screen
        const val AREA_ALL = 0
        const val AREA_CLOCK = 1
        const val AREA_APPS = 2
        const val AREA_SHOWS = 3
        /** The part of the home screen each section changes, lit by the spotlight; other sections dim it all. */
        val SECTION_AREAS = mapOf(
            R.string.section_style to AREA_ALL, R.string.section_clock_weather to AREA_CLOCK,
            R.string.section_app_row to AREA_APPS, R.string.bottom_row to AREA_SHOWS,
        )
        /** Main-list key of the wallpaper card; the keys that open the wallpaper page. */
        const val WALLPAPER_CARD = -2
        val WALLPAPER_KEYS = setOf(R.string.wallpaper, R.string.folder_photo_changes, R.string.wp_sources)
        /** Rows whose choices are drawn as pictures (see OptionArt). */
        val ROW_ART = mapOf(R.string.row_size to "size", R.string.row_position to "position")
        val ROW_ICONS = mapOf(
            R.string.theme to R.drawable.ms_contrast, R.string.glass to R.drawable.ms_blur_on, R.string.app_animations to R.drawable.ms_open_in_full,
            R.string.edit_apps_row to R.drawable.ms_swap_horiz, R.string.apps_in_row to R.drawable.ms_checklist, R.string.sort_apps to R.drawable.ms_sort,
            R.string.icon_style to R.drawable.ms_apps, R.string.icon_pack to R.drawable.ms_apps, R.string.row_size to R.drawable.ms_format_size, R.string.app_names to R.drawable.ms_label,
            R.string.row_position to R.drawable.ms_format_align_left,
            R.string.show_row to R.drawable.ms_visibility, R.string.apps_when_hidden to R.drawable.ms_vertical_align_bottom, R.string.row_name to R.drawable.ms_edit,
            R.string.show_icons to R.drawable.ms_badge, R.string.cw_apps to R.drawable.ms_widgets, R.string.cw_channels to R.drawable.ms_podcasts,
            R.string.restore_hidden to R.drawable.ms_visibility_off,
            R.string.clock_style to R.drawable.ms_schedule, R.string.clock_size to R.drawable.ms_format_size,
            R.string.date_format to R.drawable.ms_schedule, R.string.time_format to R.drawable.ms_schedule,
            R.string.weather to R.drawable.ms_partly_cloudy_day, R.string.weather_units to R.drawable.ms_thermostat, R.string.weather_location to R.drawable.ms_location_on,
            R.string.screensaver to R.drawable.ms_bedtime, R.string.test_screensaver to R.drawable.ms_play_circle, R.string.screensaver_timing to R.drawable.ms_timer,
            R.string.home_button to R.drawable.ms_home, R.string.default_launcher to R.drawable.ms_home_app_logo, R.string.smooth_volume to R.drawable.ms_volume_up,
            R.string.recent_previews to R.drawable.ms_view_carousel,
            R.string.section_keys to R.drawable.ms_keyboard, R.string.setup_home to R.drawable.ms_restart_alt,
            R.string.isl_on to R.drawable.ms_widgets, R.string.isl_access to R.drawable.ms_lock, R.string.isl_overlay_access to R.drawable.ms_open_in_new, R.string.isl_overlay to R.drawable.ms_open_in_full, R.string.isl_alert_time to R.drawable.ms_timer, R.string.isl_timers to R.drawable.ms_timer,
            R.string.isl_music to R.drawable.ic_music_note, R.string.isl_idle to R.drawable.ms_schedule, R.string.isl_alerts to R.drawable.ms_badge,
            R.string.isl_privacy to R.drawable.ms_visibility_off, R.string.isl_alert_apps to R.drawable.ms_checklist, R.string.isl_sports to R.drawable.ms_public,
            R.string.isl_games to R.drawable.ms_play_circle, R.string.isl_wx_rain_row to R.drawable.ms_water,
            R.string.isl_update_row to R.drawable.ms_system_update,
        )
        val SECTION_ICONS = mapOf(
            R.string.section_style to R.drawable.ms_palette, R.string.section_clock_weather to R.drawable.ms_partly_cloudy_day,
            R.string.section_app_row to R.drawable.ms_view_carousel, R.string.bottom_row to R.drawable.ms_video_library,
            R.string.section_screensaver to R.drawable.ms_bedtime, R.string.section_remote_home to R.drawable.ms_settings_remote,
            R.string.isl_section to R.drawable.ms_widgets,
        )
        /** The help line shown at the bottom of Plume settings while a row is selected. */
        val ROW_HELP = mapOf(
            R.string.section_style to R.string.help_style, R.string.section_clock_weather to R.string.help_clock_weather,
            R.string.theme to R.string.help_theme, R.string.glass to R.string.help_glass, R.string.app_animations to R.string.help_app_animations,
            R.string.app_names to R.string.help_app_names, R.string.row_position to R.string.help_row_position, R.string.show_row to R.string.help_show_row,
            R.string.clock_style to R.string.help_clock_style, R.string.clock_size to R.string.help_clock_size, R.string.weather to R.string.help_weather, R.string.weather_units to R.string.help_units, R.string.screensaver to R.string.help_screensaver_pick,
            R.string.test_screensaver to R.string.help_preview, R.string.folder_photo_changes to R.string.help_photo_every,
            R.string.section_app_row to R.string.help_apps_row, R.string.bottom_row to R.string.help_shows_row,
            R.string.section_screensaver to R.string.help_screensaver, R.string.section_remote_home to R.string.help_remote_home,
            R.string.section_lock to R.string.help_lock,
            R.string.weather_location to R.string.help_location,
            R.string.edit_apps_row to R.string.help_rearrange, R.string.apps_in_row to R.string.help_choose_apps,
            R.string.sort_apps to R.string.help_order, R.string.icon_style to R.string.help_icon_style, R.string.icon_pack to R.string.help_icon_pack, R.string.row_size to R.string.help_row_size,
            R.string.apps_when_hidden to R.string.help_apps_when_hidden, R.string.row_name to R.string.help_row_name,
            R.string.show_icons to R.string.help_show_icons,
            R.string.cw_apps to R.string.help_from_apps, R.string.cw_channels to R.string.help_channels, R.string.cards_rows to R.string.help_cards_rows,
            R.string.wp_sources to R.string.help_wp_sources, R.string.restore_hidden to R.string.help_hidden_shows, R.string.screensaver_timing to R.string.help_screensaver_delay,
            R.string.home_button to R.string.help_home_button, R.string.smooth_volume to R.string.help_smooth_volume,
            R.string.recent_previews to R.string.help_recent_previews,
            R.string.default_launcher to R.string.help_default_launcher,
            R.string.setup_home to R.string.help_run_setup, R.string.section_keys to R.string.help_remote_keys,
            R.string.isl_section to R.string.help_isl_section, R.string.isl_on to R.string.help_isl_on, R.string.isl_access to R.string.help_isl_access, R.string.isl_overlay_access to R.string.help_isl_overlay_access, R.string.isl_overlay to R.string.help_isl_overlay, R.string.isl_alert_time to R.string.help_isl_alert_time,
            R.string.isl_music to R.string.help_isl_music, R.string.isl_idle to R.string.help_isl_idle, R.string.isl_timers to R.string.help_isl_timers,
            R.string.isl_alerts to R.string.help_isl_alerts, R.string.isl_privacy to R.string.help_isl_privacy, R.string.isl_alert_apps to R.string.help_isl_alert_apps,
            R.string.isl_sports to R.string.help_isl_sports, R.string.isl_games to R.string.help_isl_games,
            R.string.isl_wx_rain_row to R.string.help_isl_wx_rain,
            R.string.isl_update_row to R.string.help_isl_update,
        )
        val ROW_SHOW = linkedMapOf("always" to R.string.always, "down" to R.string.on_down, "never" to R.string.never) // "Show row"
        val CLOCK_SIZES = linkedMapOf(38 to R.string.clock_small, 48 to R.string.clock_medium, 60 to R.string.clock_large) // sp
        val CLOCK_STYLES = linkedMapOf("light" to R.string.clock_light, "bold" to R.string.clock_bold, "serif" to R.string.clock_serif)
        val CARDS_ROWS = linkedMapOf(ShowRows.MIXED to R.string.cards_mixed, ShowRows.BY_TITLE to R.string.cards_title, ShowRows.PER_CHANNEL to R.string.cards_each) // "Rows"
        const val BADGE = 0xFFFF453A.toInt()
        // Dark mode tokens, for AMOLED: true black, and near-black cards that read as cards because their edge
        // catches light (brightest along the top), the way light-mode cards use a soft shadow.
        const val DARK_BG = 0xFF000000.toInt() // home ground, settings panel, inset boxes
        const val DARK_SURFACE = 0xFF0B0B0B.toInt() // placeholders behind images
        // Translucent (70% at rest, 80% selected), so the wallpaper shows through the tiles like frosted glass.
        /** Android's own Watch Next list, listed with the channels so it can be turned off too. */
        const val WATCH_NEXT = "watchnext"
        val DARK_CARD = intArrayOf(0xE60B0B0B.toInt(), 0xE6040404.toInt())
        val DARK_CARD_LIT = intArrayOf(0xF2141414.toInt(), 0xF2070707.toInt())
        const val RIM_TOP = 0x17FFFFFF // white 9%
        const val RIM_SIDE = 0x0AFFFFFF // white 4%
        const val RIM_TOP_LIT = 0x38FFFFFF // white 22%
        const val RIM_SIDE_LIT = 0x17FFFFFF
        const val PANEL_EDGE = 0x0FFFFFFF // white 6%, the settings panel's left edge
        const val HELP_URL = "https://plumelauncher.xyz/setup/#android-13"
        const val TOGGLE_ON = "\u0000on" // row values drawn as a switch instead of text
        const val TOGGLE_OFF = "\u0000off"
        const val BANNER_DIM = 0.3f // black laid over a colour banner at rest, so the selected one stands out
        const val FETCH_OK = 0
        const val FETCH_DEAD = 1
        const val FETCH_NETWORK = 2
        const val SHOW_MAX = 12_000_000 // bytes: a bigger show picture is left out
        const val PIN_TRIES = 5 // wrong PINs before a 30 s wait
        const val UNLOCKED_MS = 5 * 60_000L
        const val MEDIA_REQUEST = 3
        const val SWAP_OUT_MS = 90L // another source with fewer shows: the extra cards fade out
        const val POSTER_FADE_MS = 220L // a poster that lands late fades in on its card
        const val TITLE_SLIDE_MS = 260L // a source change: the title slides first ...
        const val CARD_SLIDE_MS = 320L // ... then each card's content, about the time to see it move
        const val SLIDE_OUT_MS = 110L // the old poster leaves in this part of CARD_SLIDE_MS
        const val STAGGER_MS = 30L // each card starts this long after the one before it
        const val SLIDE = 24 // dp the content moves
        const val CHEVRON = 16 // dp, the arrows beside the shows row's title
        const val FADING = "fading" // the tag of a card that is fading out
        const val CARDS_AHEAD = 8 // Continue Watching cards built past the focused one (see addCardsTo)
        val READ_PHOTOS = if (Build.VERSION.SDK_INT >= 33) "android.permission.READ_MEDIA_IMAGES" else "android.permission.READ_EXTERNAL_STORAGE"
        /** Minutes between folder photos. */
        val PHOTO_EVERY = linkedMapOf(
            1 to R.string.every_1, 5 to R.string.every_5, 10 to R.string.every_10, 15 to R.string.every_15, 30 to R.string.every_30,
            60 to R.string.every_60, 1440 to R.string.every_1440, 10080 to R.string.wall_every_week, 43200 to R.string.wall_every_30_days,
        )
        const val CHOSEN = "✓"
        const val REPO = "aradhyas8/Plume_Launcher"
        const val UPDATE_STATUS = "dev.plume.UPDATE_STATUS"
        const val WRITE_EPG ="com.android.providers.tv.permission.WRITE_EPG_DATA"
        const val HDMI = "hdmi:" // App.pkg prefix for HDMI device tiles; the rest is the TV input id
        const val ROW_TILES = 8 // across at Standard size; the other sizes scale from it
        /** "Size" setting -> its name, and how many tiles fit across. 8 and 4 keep the columns over the four cards. */
        val ROW_SIZES = linkedMapOf("standard" to (R.string.size_standard to 8), "large" to (R.string.size_large to 6), "largest" to (R.string.size_largest to 4))
        /** Icon style setting -> its name. */
        val ICON_STYLES = linkedMapOf(ICON_STYLE_KEYS[0] to R.string.monochrome, ICON_STYLE_KEYS[1] to R.string.colour, ICON_STYLE_KEYS[2] to R.string.banner, ICON_STYLE_KEYS[3] to R.string.banner_mono)
        /** Glass setting -> its styles in cycling order; null is off. */
        val GLASS_STYLES: List<GlassStyle?> = listOf(null, GlassStyle.FROSTED, GlassStyle.CLEAR)
        val THEMES = listOf("light", "dark", "wallpaper", "auto")
        const val GRID_GAP = 16 // dp; shared by the apps row and the cards so their columns line up
        const val INK_MARK = "ink mark" // tag on a card's detail line whose source mark takes the text colour
        /** Shown names for the wallpaper keys saved in prefs (the keys stay English). */
        val WALLPAPER_NAMES = mapOf(
            "Mist (day)" to R.string.wp_mist_day, "Peak (dusk)" to R.string.wp_peak_dusk,
            "Pure black" to R.string.wp_pure_black, "Soft white" to R.string.wp_soft_white,
        )
        const val PACK_URL = "https://raw.githubusercontent.com/aradhyas8/Plume_Launcher/main/wallpapers/"
        val PIN_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
        )
        val EDIT_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
        )
        val GREYSCALE = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        val DECELERATE = android.view.animation.DecelerateInterpolator(1.5f)
        val EASE = android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f) // Material's emphasized decelerate
        @Volatile private var APPS: List<App>? = null
        @Volatile private var SOURCES: List<App>? = null
        private var CVTE_SOURCE_PANEL: Intent? = null
        /** Mono marks made by glyph(), by package; null = icon has no usable symbol. Main thread only. */
        val GLYPHS = HashMap<String, Bitmap?>()
        /** accent() colours by package; null = no clear colour. Main thread only. */
        val ACCENTS = HashMap<String, Int?>()
    }
}

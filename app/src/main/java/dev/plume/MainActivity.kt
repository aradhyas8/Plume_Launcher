package dev.plume

import dev.plume.home.applyClockFormats
import dev.plume.home.applyTheme
import dev.plume.home.clockFace
import dev.plume.home.clockPattern
import dev.plume.home.clockSize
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
import dev.plume.home.cwColour
import dev.plume.home.cycleSource
import dev.plume.home.open
import dev.plume.home.openStream
import dev.plume.home.pageSource
import dev.plume.home.placeRow
import dev.plume.home.refreshWatchNext
import dev.plume.home.retryPosters
import dev.plume.home.rowDrops
import dev.plume.home.rowName
import dev.plume.home.rowShow
import dev.plume.home.setUpTitle
import dev.plume.home.showTitle
import dev.plume.home.showWatchNext
import dev.plume.home.watchSources
import dev.plume.home.alignRow
import dev.plume.home.animationsOn
import dev.plume.home.editKey
import dev.plume.home.endEdit
import dev.plume.home.iconStyle
import dev.plume.home.launch
import dev.plume.home.listed
import dev.plume.home.moveInputsToSources
import dev.plume.home.pickRowApps
import dev.plume.home.renderApps
import dev.plume.home.rowAlign
import dev.plume.home.rowHiddenSet
import dev.plume.home.rowNames
import dev.plume.home.rowSize
import dev.plume.home.settleRow
import dev.plume.home.sortedApps
import dev.plume.home.startEdit
import android.animation.ObjectAnimator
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
import android.graphics.BitmapFactory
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
import android.text.InputType
import android.text.Editable
import android.text.InputFilter
import android.text.SpannableString
import android.text.TextUtils
import android.text.TextWatcher
import android.text.format.DateFormat
import android.text.style.BulletSpan
import android.text.style.StyleSpan
import android.util.LruCache
import android.view.Gravity
import android.view.KeyEvent
import android.view.SoundEffectConstants
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.ViewOutlineProvider
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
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
import dev.plume.allapps.RecentPreviews
import dev.plume.allapps.RecentWindows
import dev.plume.cue.CUE_ALERT_MS
import dev.plume.cue.CUE_ALERT_TIMES
import dev.plume.cue.CUE_IDLES
import dev.plume.cue.CUE_IDLE_MS
import dev.plume.cue.CUE_TIMERS
import dev.plume.cue.CueOverlay
import dev.plume.cue.CueSports
import dev.plume.cue.CueTimers
import dev.plume.cue.CueView
import dev.plume.cue.CueWeather
import dev.plume.cue.appLabel
import dev.plume.cue.cueGrant
import dev.plume.cue.weatherIcon
import dev.plume.home.ClockFormat
import dev.plume.home.IconPacks
import dev.plume.home.ShowRows
import dev.plume.home.Sun
import dev.plume.remote.Remap
import dev.plume.screensaver.AERIAL_SCREENSAVER
import dev.plume.screensaver.SCREENSAVER_DELAYS
import dev.plume.screensaver.aerialFiles
import dev.plume.screensaver.aerialScenes
import dev.plume.screensaver.saveScreensaverDelay
import dev.plume.settings.SettingsTransfer
import dev.plume.setup.HomeAlarm
import dev.plume.setup.HomeWatch
import dev.plume.setup.LocalAdb
import dev.plume.ui.Backdrop
import dev.plume.ui.CrossfadeLabel
import dev.plume.ui.FittingLabel
import dev.plume.ui.GlassBox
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
import dev.plume.home.channelOn
import dev.plume.home.inRow
import dev.plume.home.App
import dev.plume.home.fitInk
import dev.plume.home.iconShadow
import dev.plume.home.ink
import dev.plume.home.rimCard
import dev.plume.home.style
import dev.plume.home.tile
import dev.plume.home.Watch
import dev.plume.home.appName
import dev.plume.home.channelKey
import dev.plume.home.fetchWeather
import dev.plume.home.hdmiInputs
import dev.plume.home.loadApps
import dev.plume.home.manualCity
import dev.plume.home.CardSource
import dev.plume.home.Cards
import dev.plume.home.Prog
import dev.plume.home.sunPlace
import dev.plume.settings.hashPin
import dev.plume.settings.pinMatches
import dev.plume.setup.isGoogleTvLauncher
import dev.plume.ui.dp
import dev.plume.update.dropSessions
import dev.plume.update.newerVersion
import dev.plume.wallpaper.PHOTOS
import dev.plume.wallpaper.folderPhotos
import java.io.File
import java.lang.ref.WeakReference
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import java.net.URLEncoder
import java.util.Calendar
import java.util.Date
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
import dev.plume.wallpaper.styleGlass
import dev.plume.wallpaper.glassStyle
import dev.plume.wallpaper.applyGlass
import dev.plume.wallpaper.wallpaperName
import dev.plume.wallpaper.pickWallpaper
import dev.plume.wallpaper.glassName
import dev.plume.wallpaper.pickPhotoEvery
import dev.plume.wallpaper.wpSourceList
import dev.plume.wallpaper.wpSourceOn
import dev.plume.wallpaper.pickWpSources
import dev.plume.wallpaper.wallpaperDir
import dev.plume.wallpaper.videoPoster
import dev.plume.wallpaper.mediaPhotoThumb
import dev.plume.wallpaper.savedPhotoSelection
import dev.plume.wallpaper.photoKey
import dev.plume.wallpaper.showPhotoPreview
import dev.plume.wallpaper.endWallPreview
import dev.plume.wallpaper.pickFolder
import dev.plume.wallpaper.text2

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
    private fun homeServiceOn(): Boolean {
        val me = ComponentName(this, HomeOverride::class.java)
        return Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            .split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    private fun toggleHomeButton() = if (homeServiceOn()) turnOffHomeButton() else turnOnHomeButton()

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
    private fun isDefaultHome(): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == packageName
    }

    /**
     * Asks Android to make us the default home app (its own confirmation dialog). On Google TV the system
     * launcher still wins Home intents, which is why the Home button service exists; on other Android TVs
     * this alone is enough.
     */
    private fun makeDefaultHome() {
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
    private fun googleTv() = fakeDevice?.let { it == "google" } ?: try {
        val app = packageManager.getApplicationInfo(HomeWatch.GOOGLE_TV, 0)
        val setting = packageManager.getApplicationEnabledSetting(HomeWatch.GOOGLE_TV)
        isGoogleTvLauncher(app.enabled, setting)
    } catch (e: Exception) {
        false
    }

    private fun fireTv() = fakeDevice?.let { it == "fire" } ?: HomeOverride.fireTv(this)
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

    private fun startHomeSetup() {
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
    private fun previewHomeSetup(at: Int = 0) {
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

    private fun keysSummary() = Remap.all(this).size.let { if (it == 0) getString(R.string.key_unset) else resources.getQuantityString(R.plurals.n_keys, it, it) }

    private fun pickKeys(focus: Int = 0) {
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

    // ---------- launcher settings panel (top-bar button; the Settings tile is Android's) ----------

    internal val settingsScrim by lazy { findViewById<View>(R.id.settingsScrim) }
    internal val settingsList by lazy { findViewById<LinearLayout>(R.id.settingsList) }

    internal fun openLauncherSettings(at: Int = lastSettings) {
        showPanel()
        renderSettings(at)
    }

    internal fun showPanel() {
        panelFrom = currentFocus
        // Dark: true black, set apart from the home screen by a hairline on its left edge.
        showPanelGlass()
        findViewById<TextView>(R.id.settingsTitle).apply { setTextColor(focusInk()); panelShadow() }
        for (id in listOf(R.id.settingsCrumb, R.id.settingsHelp)) findViewById<TextView>(id).apply { setTextColor(valueInk()); panelShadow() }
        settingsScrim.background = spotlight.apply { reset() }
        pages.clear()
        settingsScrim.visibility = View.VISIBLE
        homeFocusable(false)
    }

    /** The panel is frosted glass over the wallpaper when Glass is on, and the plain surface otherwise. */
    internal fun showPanelGlass() {
        val panel = findViewById<GlassBox>(R.id.settingsPanel)
        if (glassActive()) {
            panel.background = null
            panel.setWillNotDraw(false)
            styleGlass(panel.glass, dp(22).toFloat(), flatRight = true)
        } else {
            panel.setWillNotDraw(true)
            panel.background = if (!dark) ColorDrawable(0xFFF7F8FA.toInt())
                else LayerDrawable(arrayOf(ColorDrawable(DARK_BG), ColorDrawable(PANEL_EDGE))).apply {
                    setLayerGravity(1, Gravity.START or Gravity.FILL_VERTICAL)
                    setLayerWidth(1, 1)
                }
        }
        panel.invalidate()
        if (settingsScrim.background === spotlight) spotlight.invalidateSelf()
        settingsScrim.invalidate()
    }

    internal fun closeLauncherSettings() {
        val updateTheme = wallpaperPickerOpen() && wantDark() != dark
        finishPhotoPreview(false, returnToPicker = false)
        wallPreview = null
        settingsScrim.animate().cancel()
        settingsScrim.alpha = 1f
        pageExit?.invoke()
        pageExit = null
        pageBack = null
        settingsScrim.visibility = View.GONE
        homeFocusable(allApps.visibility != View.VISIBLE) // the PIN can open over All apps
        (panelFrom?.takeIf { it.isAttachedToWindow } ?: findViewById(R.id.launcherSettings)).requestFocus()
        panelFrom = null
        if (updateTheme) recreate()
    }

    private var panelFrom: View? = null // focus to go back to when the panel closes

    /**
     * Plume settings, as a short list of sections that each open a page. [at] is the string id of the row to
     * focus: a row inside a section opens that section on it; a section or a top-level row focuses it in the
     * main list. Rows are found by name, so adding one never moves the others.
     */
    internal fun renderSettings(at: Int = 0) {
        val theme = prefs.getString("theme", "light")!!
        val sort = prefs.getString("sort", "manual")!!
        val hidden = prefs.getStringSet("hidden_watch", emptySet())!!.size
        val weather = prefs.getString("weather", "off")!!
        val unit = if (weather == "off") prefs.getString("wx_unit", "c")!! else weather
        val cwOff = prefs.getStringSet("cw_off", emptySet())!!.count { pkg -> apps.any { it.pkg == pkg } } // uninstalled ones don't count
        val rowHidden = rowHiddenSet().let { set -> apps.count { !inRow(it.pkg, set, it.extra) } }
        val chFlip = prefs.getStringSet("ch_flip", emptySet())!!
        val channelsOn = (if (WATCH_NEXT in chFlip) 0 else 1) + watchData.appChannels().distinctBy { (_, p, n) -> channelKey(p, n) }.count { (_, p, n) -> channelOn(n, channelKey(p, n), chFlip) }
        val names = rowNames()
        // Rows with more than two values also step back with Left; two-value rows flip either way.
        val steps = mutableMapOf<Int, (Int) -> Unit>(
            R.string.clock_size to { d ->
                prefs.edit().putString("clock_size", CLOCK_SIZES.keys.toList().step(clockSize(), d).toString()).apply()
                findViewById<TextView>(R.id.clock).textSize = clockSize().toFloat()
                findViewById<View>(R.id.clock).post { fitInk() } // the clock now covers other pixels
                renderSettings(R.string.clock_size)
            },
            R.string.clock_style to { d ->
                prefs.edit().putString("clock_style", CLOCK_STYLES.keys.toList().step(prefs.getString("clock_style", "light")!!, d)).apply()
                findViewById<TextView>(R.id.clock).typeface = clockFace()
                findViewById<View>(R.id.clock).post { fitInk() } // the clock now covers other pixels
                renderSettings(R.string.clock_style)
            },
            R.string.icon_style to { d ->
                prefs.edit().putString("icon_style", ICON_STYLES.keys.toList().step(iconStyle(), d)).apply()
                renderApps()
                renderSettings(R.string.icon_style)
            },
            R.string.theme to { d ->
                prefs.edit().putString("theme", THEMES.step(theme, d)).putBoolean("reopen_settings", true).apply()
                recreate() // colours are applied once per activity; reopen the panel after
            },
            R.string.row_size to { d ->
                prefs.edit().putString("row_size", ROW_SIZES.keys.toList().step(rowSize(), d)).apply()
                renderApps()
                renderSettings(R.string.row_size)
            },
            R.string.row_position to { d ->
                prefs.edit().putString("row_align", ROW_ALIGN.keys.toList().step(rowAlign(), d)).apply()
                alignRow()
                renderSettings(R.string.row_position)
            },
            R.string.app_names to { d ->
                prefs.edit().putString("names", listOf("focus", "always", "never").step(names, d)).apply()
                renderApps()
                renderSettings(R.string.app_names)
            },
            R.string.show_row to { d ->
                prefs.edit().putString("row_show", ROW_SHOW.keys.toList().step(rowShow(), d)).apply()
                placeRow(animate = false)
                renderSettings(R.string.show_row)
            },
            R.string.apps_when_hidden to { _ ->
                prefs.edit().putBoolean("row_drop", !rowDrops()).apply()
                placeRow(animate = false)
                renderSettings(R.string.apps_when_hidden)
            },
            R.string.show_icons to { _ ->
                prefs.edit().putBoolean("cw_colour", !cwColour()).apply()
                watchKey = null // rebuild the cards with the new source icons
                showWatchNext(Cards(cardSources, cardCurrent, watchList))
                renderSettings(R.string.show_icons)
            },
            R.string.isl_idle to { d ->
                prefs.edit().putLong("isl_idle", CUE_IDLES.step(prefs.getLong("isl_idle", CUE_IDLE_MS), d)).apply()
                isl.show()
                renderSettings(R.string.isl_idle)
            },
            R.string.isl_alert_time to { d ->
                prefs.edit().putLong("isl_alert_ms", CUE_ALERT_TIMES.step(prefs.getLong("isl_alert_ms", CUE_ALERT_MS), d)).apply()
                renderSettings(R.string.isl_alert_time)
            },
            R.string.isl_privacy to { d ->
                prefs.edit().putString("isl_alert_privacy", CUE_PRIVACY.step(prefs.getString("isl_alert_privacy", "app")!!, d)).apply()
                isl.show()
                renderSettings(R.string.isl_privacy)
            },
            R.string.glass to { d ->
                val styles = if (currentWallpaper().startsWith("video:")) GLASS_STYLES - GlassStyle.CLEAR else GLASS_STYLES
                prefs.edit().putString("glass_style", styles.step(glassStyle().let { if (it in styles) it else GlassStyle.FROSTED }, d)?.key ?: "off").apply()
                // Clear's sharp picture is made only while Clear is the style: load the wallpaper again to make it.
                if (glassStyle() == GlassStyle.CLEAR && sharpPixels == null && Backdrop.of(currentWallpaper()) == Backdrop.PICTURE) loadWallpaper()
                else applyGlass()
                renderSettings(R.string.glass)
            },
        )
        val rows = linkedMapOf<Int, Triple<String, String, () -> Unit>>(
            R.string.edit_apps_row to Triple(getString(R.string.edit_apps_row), "") { closeLauncherSettings(); startEdit(grab = null) },
            R.string.theme to Triple(getString(R.string.theme), getString(mapOf("light" to R.string.theme_light, "dark" to R.string.theme_dark, "wallpaper" to R.string.theme_wallpaper, "auto" to R.string.theme_auto)[theme] ?: R.string.theme_light)) {
                steps[R.string.theme]!!(1)
            },
            R.string.wallpaper to Triple(getString(R.string.wallpaper), wallpaperName(currentWallpaper())) { pickWallpaper(dark) },
            R.string.glass to Triple(getString(R.string.glass), getString(glassName())) {
                steps[R.string.glass]!!(1)
            },
            R.string.app_animations to Triple(getString(R.string.app_animations), toggle(animationsOn())) {
                prefs.edit().putBoolean("app_anim", !animationsOn()).apply()
                renderSettings(R.string.app_animations)
            },
            R.string.folder_photo_changes to Triple(getString(R.string.folder_photo_changes), getString(PHOTO_EVERY[photoEvery()]!!)) { pickPhotoEvery() },
            R.string.wp_sources to Triple(getString(R.string.wp_sources), // the count queries the channels: only when the Shows wallpaper is on, so the settings do not wait for it
                if (ShowsWall.CHOICE in listOf(currentWallpaper(false), currentWallpaper(true))) getString(R.string.n_on, wpSourceList().count { wpSourceOn(it.first) }) else "") { pickWpSources() },
            R.string.sort_apps to Triple(getString(R.string.sort_apps), if (sort == "manual") getString(R.string.manual) else getString(R.string.most_used)) {
                prefs.edit().putString("sort", if (sort == "manual") "usage" else "manual").apply()
                renderApps()
                renderSettings(R.string.sort_apps)
            },
            R.string.apps_in_row to Triple(getString(R.string.apps_in_row), if (rowHidden == 0) getString(R.string.all) else getString(R.string.n_of_m, apps.size - rowHidden, apps.size)) { pickRowApps() },
            R.string.row_position to Triple(getString(R.string.row_position), getString(ROW_ALIGN[rowAlign()]!!.first)) {
                steps[R.string.row_position]!!(1)
            },
            R.string.app_names to Triple(getString(R.string.app_names), mapOf("focus" to getString(R.string.on_focus), "always" to getString(R.string.always), "never" to getString(R.string.never))[names]!!) {
                steps[R.string.app_names]!!(1)
            },
            R.string.icon_style to Triple(getString(R.string.icon_style), getString(ICON_STYLES.getValue(iconStyle()))) {
                steps[R.string.icon_style]!!(1)
            },
            R.string.icon_pack to Triple(getString(R.string.icon_pack),
                if (prefs.getString("icon_pack", null) == null) getString(R.string.icon_pack_default)
                else iconPack?.label ?: getString(R.string.icon_pack_unavailable)) { pickIconPack() },
            R.string.row_size to Triple(getString(R.string.row_size), getString(ROW_SIZES.getValue(rowSize()).first)) {
                steps[R.string.row_size]!!(1)
            },
            R.string.restore_hidden to Triple(getString(R.string.restore_hidden), if (hidden == 0) getString(R.string.none_hidden) else resources.getQuantityString(R.plurals.show_again, hidden, hidden)) {
                prefs.edit().remove("hidden_watch").apply()
                watchKey = null
                refreshWatchNext()
                renderSettings(R.string.restore_hidden)
            },
            R.string.cw_apps to Triple(getString(R.string.cw_apps), if (cwOff == 0) getString(R.string.all_on) else getString(R.string.n_off, cwOff)) { pickWatchSources() },
            R.string.cw_channels to Triple(getString(R.string.cw_channels), getString(R.string.n_on, channelsOn)) { pickChannels() },
            R.string.row_name to Triple(getString(R.string.row_name), rowName()) { pickRowName() },
            R.string.show_icons to Triple(getString(R.string.show_icons), getString(if (cwColour()) R.string.colour else R.string.monochrome)) {
                steps[R.string.show_icons]!!(1)
            },
            R.string.show_row to Triple(getString(R.string.show_row), getString(ROW_SHOW.getValue(rowShow()))) { steps[R.string.show_row]!!(1) },
            R.string.cards_rows to Triple(getString(R.string.cards_rows), getString(CARDS_ROWS.getValue(cardsMode()))) { pickCardsRows() },
            R.string.apps_when_hidden to Triple(getString(R.string.apps_when_hidden), getString(if (rowDrops()) R.string.moves_down else R.string.stays_put)) {
                steps[R.string.apps_when_hidden]!!(1)
            },
            R.string.clock_size to Triple(getString(R.string.clock_size), getString(CLOCK_SIZES.getValue(clockSize()))) {
                steps[R.string.clock_size]!!(1)
            },
            R.string.clock_style to Triple(getString(R.string.clock_style), getString(CLOCK_STYLES.getValue(prefs.getString("clock_style", "light")!!))) {
                steps[R.string.clock_style]!!(1)
            },
            R.string.date_format to clockFormatRow(R.string.date_format, ClockFormat.DATE),
            R.string.time_format to clockFormatRow(R.string.time_format, ClockFormat.TIME),
            // "weather" is off/c/f as before; "wx_unit" keeps the unit while it's off.
            R.string.weather to Triple(getString(R.string.weather), toggle(weather != "off")) {
                if (weather == "off") prefs.edit().putString("weather", unit).apply()
                else prefs.edit().putString("wx_unit", weather).putString("weather", "off").apply()
                showWeather()
                ui.removeCallbacks(weatherTick)
                ui.post(weatherTick)
                renderSettings(R.string.weather)
            },
            R.string.weather_units to Triple(getString(R.string.weather_units), if (unit == "f") "°F" else "°C") {
                val next = if (unit == "f") "c" else "f"
                prefs.edit().putString("wx_unit", next).putString("weather", if (weather == "off") "off" else next).apply()
                showWeather()
                renderSettings(R.string.weather_units)
            },
            R.string.weather_location to Triple(getString(R.string.weather_location), if (manualCity(prefs)) prefs.getString("geo_city", null) ?: "" else "Automatic") { pickCity() },
            R.string.screensaver to Triple(getString(R.string.screensaver), when {
                downloading -> getString(R.string.downloading_gallery)
                !galleryOn() -> screensaverName()
                aerialScreensaverOn() -> getString(R.string.aerial_views)
                else -> photoScreensaver()?.let { wallpaperName(it) } ?: getString(R.string.gallery)
            }) { pickScreensaver() },
            R.string.test_screensaver to Triple(getString(R.string.test_screensaver), "") { testScreensaver() },
            R.string.screensaver_timing to Triple(getString(R.string.screensaver_timing), screensaverDelayName()) { pickScreensaverDelay() },
            R.string.setup_home to Triple(getString(R.string.setup_home), "") { closeLauncherSettings(); startHomeSetup() },
            R.string.home_button to Triple(getString(R.string.home_button), toggle(homeServiceOn())) { toggleHomeButton() },
            R.string.smooth_volume to Triple(getString(R.string.smooth_volume), toggle(prefs.getBoolean("smooth_volume", false))) {
                prefs.edit().putBoolean("smooth_volume", !prefs.getBoolean("smooth_volume", false)).commit()
                HomeOverride.running?.applyKeyFilter()
                renderSettings(R.string.smooth_volume)
            },
            R.string.recent_previews to Triple(getString(R.string.recent_previews), toggle(prefs.getBoolean(HomeOverride.RECENT_PREVIEWS, false))) {
                if (prefs.getBoolean(HomeOverride.RECENT_PREVIEWS, false)) {
                    prefs.edit().remove(HomeOverride.RECENT_PREVIEWS).apply()
                    HomeOverride.running?.applyKeyFilter()
                    RecentPreviews.clear(this)
                    renderSettings(R.string.recent_previews)
                } else {
                    homePopup(0, getString(R.string.recent_previews), getString(R.string.recent_previews_disclosure), null,
                        getString(R.string.recent_previews_enable) to {
                            prefs.edit().putBoolean(HomeOverride.RECENT_PREVIEWS, true).apply()
                            HomeOverride.running?.applyKeyFilter()
                            setupDialog?.dismiss()
                            renderSettings(R.string.recent_previews)
                        },
                        getString(R.string.cancel) to { setupDialog?.dismiss() })
                }
            },
            R.string.default_launcher to Triple(getString(R.string.default_launcher), if (isDefaultHome()) "Plume" else getString(R.string.press_to_set)) { makeDefaultHome() },
            R.string.updates to Triple(getString(R.string.updates), when {
                updating -> getString(R.string.updating)
                checking -> getString(R.string.checking)
                availableUpdate() != null -> getString(R.string.update_available_row, availableUpdate())
                notesUnseen() -> getString(R.string.whats_new_title, myVersion())
                else -> getString(R.string.up_to_date_row, myVersion())
            }) { showUpdates() },
            R.string.lock_layout to Triple(getString(R.string.lock_layout), toggle(lockOn())) {
                if (!lockOn()) return@Triple setLock()
                prefs.edit().remove("lock_pin").apply()
                renderSettings(R.string.lock_layout)
            },
        )
        // Cue's rows: most are switches that take effect at once.
        fun islRow(k: Int, pref: String, def: Boolean = true, after: () -> Unit = {}) = Triple(getString(k), toggle(isl.on(pref, def))) {
            prefs.edit().putBoolean(pref, !isl.on(pref, def)).apply()
            after()
            isl.show()
            renderSettings(k)
        }
        val wxAgain = { CueWeather.stop(); CueWeather.start(this) }
        rows[R.string.isl_on] = islRow(R.string.isl_on, "isl_on") {
            wxAgain()
            CueSports.start(this)
        }
        rows[R.string.isl_access] = Triple(getString(R.string.isl_access), accessValue(listenerOn(), listenerScreen())) {
            if (listenerOn() && !hasScreen(listenerScreen())) toast(getString(R.string.isl_access_on)) else openListenerAccess()
        }
        rows[R.string.isl_overlay_access] = Triple(getString(R.string.isl_overlay_access),
            if (overlayBlocked()) getString(R.string.isl_overlay_low) else accessValue(overlayOn(), overlayScreen())) {
            when {
                overlayBlocked() -> toast(getString(R.string.isl_overlay_low))
                overlayOn() && !hasScreen(overlayScreen()) -> toast(getString(R.string.isl_access_on))
                else -> openAccess(overlayScreen(), R.string.isl_overlay_access)
            }
        }
        // On only with the access too. Turning it on without access asks for it; onResume undoes a refusal.
        rows[R.string.isl_alert_time] = Triple(getString(R.string.isl_alert_time),
            getString(R.string.isl_seconds, prefs.getLong("isl_alert_ms", CUE_ALERT_MS) / 1000)) { steps[R.string.isl_alert_time]!!(1) }
        rows[R.string.isl_overlay] = Triple(getString(R.string.isl_overlay), toggle(isl.on("isl_overlay", false) && overlayOn())) {
            val on = isl.on("isl_overlay", false) && overlayOn()
            prefs.edit().putBoolean("isl_overlay", !on && !overlayBlocked()).apply()
            when {
                on || overlayOn() -> renderSettings(R.string.isl_overlay)
                overlayBlocked() -> toast(getString(R.string.isl_overlay_low))
                else -> openAccess(overlayScreen(), R.string.isl_overlay)
            }
        }
        rows[R.string.isl_music] = islRow(R.string.isl_music, "isl_music")
        rows[R.string.isl_idle] = Triple(getString(R.string.isl_idle), getString(CUE_IDLE_NAMES[CUE_IDLES.indexOf(prefs.getLong("isl_idle", CUE_IDLE_MS)).coerceAtLeast(0)])) {
            steps[R.string.isl_idle]!!(1)
        }
        rows[R.string.isl_timers] = Triple(getString(R.string.isl_timers), "›") { pickCueTimer() }
        rows[R.string.isl_alerts] = islRow(R.string.isl_alerts, "isl_alerts")
        rows[R.string.isl_privacy] = Triple(getString(R.string.isl_privacy),
            getString(CUE_PRIVACY_NAMES[CUE_PRIVACY.indexOf(prefs.getString("isl_alert_privacy", "app")).coerceAtLeast(0)])) { steps[R.string.isl_privacy]!!(1) }
        rows[R.string.isl_alert_apps] = Triple(getString(R.string.isl_alert_apps), prefs.getStringSet("isl_alert_seen", emptySet())!!.let { seen ->
            val off = prefs.getStringSet("isl_alert_off", emptySet())!!.count { it in seen }
            if (seen.isEmpty()) "" else if (off == 0) getString(R.string.all_on) else getString(R.string.n_off, off)
        }) { pickAlertApps() }
        rows[R.string.isl_sports] = islRow(R.string.isl_sports, "isl_sports") { CueSports.start(this) }
        // Everything about games on one page: the picks, where to pick them, your teams and how many fit.
        rows[R.string.isl_games] = Triple(getString(R.string.isl_games), CueSports.pinned(this).size.let { if (it == 0) "›" else getString(R.string.isl_n_pinned, it) }) { pickGames() }
        rows[R.string.isl_wx_rain_row] = islRow(R.string.isl_wx_rain_row, "isl_wx_rain", def = false, after = wxAgain)
        rows[R.string.isl_update_row] = islRow(R.string.isl_update_row, "isl_update")
        for (k in listOf(R.string.sort_apps, R.string.weather_units)) steps[k] = { rows[k]!!.third() }
        // Like the layout: behind the PIN. unlock() closes the panel after the PIN, so open it again.
        rows[R.string.section_keys] = page(getString(R.string.section_keys), "${keysSummary()}  ›") {
            unlock(back = { renderSettings(R.string.section_keys) }) {
                if (settingsScrim.visibility != View.VISIBLE) showPanel()
                pickKeys()
            }
        }
        val on = { b: Boolean -> getString(if (b) R.string.on else R.string.off) }
        // The wallpaper has its own page of pictures; the photo timer and the shows sources live there too.
        if (at in WALLPAPER_KEYS) return pickWallpaper(dark)
        // In the order things sit on the home screen, top to bottom, then the TV itself.
        val sections = listOf(
            Triple(R.string.section_style, "${rows[R.string.theme]!!.second} · ${getString(glassName())}",
                listOf(R.string.theme, R.string.glass, R.string.app_animations)),
            Triple(R.string.section_app_row, "${rows[R.string.apps_in_row]!!.second} · ${rows[R.string.row_position]!!.second}",
                listOf(R.string.edit_apps_row, R.string.apps_in_row, R.string.sort_apps, R.string.icon_style, R.string.icon_pack, R.string.row_size, R.string.app_names, R.string.row_position)),
            // "When hidden" only means something once the row can hide.
            Triple(R.string.bottom_row, "${rowName()} · ${rows[R.string.show_row]!!.second}", listOfNotNull(R.string.show_row, R.string.apps_when_hidden.takeIf { rowShow() != "always" },
                R.string.row_name, R.string.show_icons, R.string.cw_apps, R.string.cw_channels, R.string.cards_rows, R.string.restore_hidden)),
            Triple(R.string.section_clock_weather, if (weather == "off") on(false) else "${rows[R.string.weather_units]!!.second} · ${prefs.getString("geo_city", null) ?: rows[R.string.weather_location]!!.second}",
                listOf(R.string.clock_style, R.string.clock_size, R.string.date_format, R.string.time_format,
                    R.string.weather, R.string.weather_units, R.string.weather_location)),
            Triple(R.string.isl_section, on(isl.on("isl_on")), if (!isl.on("isl_on")) listOf(R.string.isl_on, R.string.isl_timers)
                else listOfNotNull(R.string.isl_access, R.string.isl_overlay_access, R.string.isl_on, R.string.isl_timers,
                    R.string.isl_music, R.string.isl_idle.takeIf { isl.on("isl_music") },
                    R.string.isl_alerts, R.string.isl_privacy.takeIf { isl.on("isl_alerts") }, R.string.isl_alert_apps.takeIf { isl.on("isl_alerts") },
                    R.string.isl_overlay.takeIf { isl.on("isl_alerts") },
                    R.string.isl_alert_time.takeIf { isl.on("isl_alerts") },
                    R.string.isl_sports, R.string.isl_games.takeIf { isl.on("isl_sports") },
                    R.string.isl_wx_rain_row,
                    R.string.isl_update_row)),
            Triple(R.string.section_screensaver, rows[R.string.screensaver]!!.second, listOf(R.string.screensaver, R.string.test_screensaver, R.string.screensaver_timing)),
            // Home app is Android TV's own way (Google TV and Fire OS keep their home); Fire OS never passes keys to us, so no smooth volume there.
            Triple(R.string.section_remote_home, if (homeSetUp()) getString(R.string.home_button) else on(false),
                listOfNotNull(R.string.home_button, R.string.default_launcher.takeIf { !googleTv() && !fireTv() }, R.string.smooth_volume.takeIf { !fireTv() },
                    R.string.recent_previews.takeIf { Build.VERSION.SDK_INT >= 30 && !fireTv() },
                    R.string.section_keys, R.string.setup_home)),
        )
        val section = sections.firstOrNull { at in it.third }
        if (section != null) {
            lastSettings = section.first
            val keys = section.third
            // What Auto does today, and that Clear needs a still picture (see GlassLook.active), go in those rows' help.
            val help = { k: Int ->
                when {
                    k == R.string.theme && theme == "auto" -> autoNote()
                    k == R.string.theme && theme == "wallpaper" -> getString(R.string.help_theme_wallpaper)
                    k == R.string.glass && glassStyle() == GlassStyle.CLEAR && currentWallpaper().startsWith("video:") -> getString(R.string.glass_clear_video)
                    // Fire OS never passes the Home key to Plume, so it can't see a double press there.
                    k == R.string.home_button && fireTv() -> getString(R.string.help_home_button_fire)
                    k in CUE_WX_ROWS && !prefs.contains("geo_lat") -> getString(R.string.isl_wx_needs_place)
                    else -> ROW_HELP[k]?.let { getString(it) }
                }
            }
            // Choices show side by side (or under the title when long); the row's value is the picked one's name.
            val choices = mapOf(
                R.string.theme to listOf(R.string.theme_light to R.drawable.ms_light_mode, R.string.theme_dark to R.drawable.ms_dark_mode,
                    R.string.theme_wallpaper to R.drawable.ms_wallpaper, R.string.theme_auto to R.drawable.ms_routine).map { (s, i) -> getString(s) to i },
                R.string.glass to listOf(R.string.off, R.string.glass_frosted, R.string.glass_clear).map { getString(it) to null },
                R.string.sort_apps to listOf(R.string.manual, R.string.most_used).map { getString(it) to null },
                R.string.app_names to listOf(R.string.on_focus, R.string.always, R.string.never).map { getString(it) to null },
                R.string.row_size to ROW_SIZES.values.map { getString(it.first) to null },
                R.string.row_position to ROW_ALIGN.values.map { getString(it.first) to null },
                R.string.show_row to ROW_SHOW.values.map { getString(it) to null },
                R.string.apps_when_hidden to listOf(R.string.stays_put, R.string.moves_down).map { getString(it) to null },
                R.string.show_icons to listOf(R.string.monochrome, R.string.colour).map { getString(it) to null },
                R.string.weather_units to listOf("°C" to null, "°F" to null),
                R.string.isl_idle to CUE_IDLE_NAMES.map { getString(it) to null },
                R.string.isl_alert_time to CUE_ALERT_TIMES.map { getString(R.string.isl_seconds, it / 1000) to null },
                R.string.isl_privacy to CUE_PRIVACY_NAMES.map { getString(it) to null },
                R.string.clock_style to CLOCK_STYLES.values.map { getString(it) to null },
                R.string.clock_size to CLOCK_SIZES.values.map { getString(it) to null },
            )
            val styles = keys.map { k ->
                val cost = k == R.string.smooth_volume && prefs.getBoolean("smooth_volume", false)
                val volumeNote = if (prefs.getBoolean(HomeOverride.RECENT_PREVIEWS, false) && Build.VERSION.SDK_INT >= 30)
                    R.string.smooth_volume_preview_pause else R.string.smooth_volume_cost
                RowStyle(ROW_ICONS[k], sub = if (cost) getString(volumeNote) else null, choices = choices[k],
                    help = help(k), area = SECTION_AREAS[section.first], art = ROW_ART[k],
                    dim = getString(R.string.glass_clear).takeIf { k == R.string.glass && currentWallpaper().startsWith("video:") },
                    // Without the adb permission, Home opens Plume is switched on in Android's Accessibility screen.
                    ext = k == R.string.home_button && !homeServiceOn() && checkSelfPermission(WRITE_SECURE) != PackageManager.PERMISSION_GRANTED)
            }
            return showPage(getString(section.first), keys.map { rows[it]!! }, keys.indexOf(at), steps = keys.map { steps[it] }, styles = styles,
                crumb = getString(R.string.plume_settings)) {
                renderSettings(section.first)
            }
        }
        val sectionRow = { key: Int ->
            val (k, value, keys) = sections.first { it.first == key }
            Triple(k, page(getString(k), "›") { renderSettings(keys[0]) }, RowStyle(SECTION_ICONS[k], value, help = ROW_HELP[k]?.let { getString(it) }, area = SECTION_AREAS[k]))
        }
        val group = { text: Int -> Triple(-1, page(getString(text)) {}, RowStyle(header = true)) }
        val wall = currentWallpaper()
        // Until Home opens Plume one way or the other, a card on top leads to the setup; not after Home was turned off on purpose.
        val top = listOfNotNull(if (homeSetUp() || prefs.getBoolean("home_off", false)) null
                else Triple(R.string.finish_setup, page(getString(R.string.finish_setup), "›") { closeLauncherSettings(); startHomeSetup() },
                    RowStyle(R.drawable.ms_home, getString(R.string.finish_setup_value), help = getString(R.string.help_finish_setup)))) +
            Triple(WALLPAPER_CARD, page(getString(R.string.wallpaper), wallpaperName(wall)) { pickWallpaper(dark) },
                RowStyle(thumb = wall to dark, help = getString(R.string.help_wallpaper), area = AREA_ALL, hero = true)) +
            group(R.string.group_home_screen) +
            listOf(R.string.section_style, R.string.section_app_row, R.string.bottom_row, R.string.section_clock_weather, R.string.isl_section, R.string.section_screensaver).map(sectionRow) +
            group(R.string.group_tv) +
            sectionRow(R.string.section_remote_home) +
            Triple(R.string.lock_layout, rows[R.string.lock_layout]!!, RowStyle(R.drawable.ms_lock, help = getString(R.string.lock_note))) +
            Triple(R.string.backup, page(getString(R.string.backup), "›") { showBackup() },
                RowStyle(R.drawable.ms_folder, help = getString(R.string.help_backup))) +
            Triple(R.string.updates, rows[R.string.updates]!!.let { (t, _, a) -> page(t, "›", a) },
                RowStyle(R.drawable.ms_system_update, rows[R.string.updates]!!.second, help = getString(R.string.help_updates))) +
            listOfNotNull(if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) null
                else Triple(R.string.preview_home_setup, page(getString(R.string.preview_home_setup)) { closeLauncherSettings(); previewHomeSetup() },
                    RowStyle(R.drawable.ms_code)))
        lastSettings = 0
        showPage(getString(R.string.plume_settings), top.map { it.second }, maxOf(0, top.indexOfFirst { it.first == at }), styles = top.map { it.third }, back = null)
    }

    internal var lastSettings = 0 // section used last, focused when settings open again

    // ---------- Cue's settings pages ----------

    internal fun listenerOn(): Boolean = if (Build.VERSION.SDK_INT >= 27) getSystemService(android.app.NotificationManager::class.java).isNotificationListenerAccessGranted(isl.mediaAccess)
        else Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(isl.mediaAccess.flattenToString()) == true

    // ---------- Cue's access: notification access and drawing over apps ----------
    // Plume asks Android whether the TV has each screen, never guesses from the brand. No screen: the ADB sheet.

    private fun listenerScreen() = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    private fun overlayScreen() = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
    private fun hasScreen(i: Intent) = i.resolveActivity(packageManager) != null
    /** Android refuses overlays on low-RAM TVs, whatever the user allows. */
    private fun overlayBlocked() = getSystemService(android.app.ActivityManager::class.java).isLowRamDevice
    internal fun overlayOn() = Settings.canDrawOverlays(this)

    /** A Cue access row's value: Allowed, Give access (the TV has the screen) or Needs ADB. */
    private fun accessValue(on: Boolean, screen: Intent) =
        getString(if (on) R.string.isl_access_on else if (hasScreen(screen)) R.string.isl_access_off else R.string.isl_access_adb)

    /** The TV's own Notification access screen; a TV without one gets the ADB sheet. */
    internal fun openListenerAccess() = openAccess(listenerScreen(), R.string.isl_access)

    private fun openAccess(screen: Intent, row: Int) {
        if (!hasScreen(screen)) return cueAdbSheet()
        overlayAsked = screen.action == Settings.ACTION_MANAGE_OVERLAY_PERMISSION
        returnTo(row) // back from the TV's screen: the Cue page again, with the new value
        try {
            startActivity(screen)
        } catch (e: Exception) {
            prefs.edit().remove("return_settings").apply()
            cueAdbSheet()
        }
    }

    private var cueAdbSocket: Socket? = null
    private var cueAdbDialog: Dialog? = null
    private var cueAdbEndpoint = InetSocketAddress("127.0.0.1", 5555)
    private var overlayAsked = false // the TV's overlay screen is open from Cue's rows

    /** One sheet for both accesses: the TV gives them to itself over its own ADB, or a computer does. */
    private fun cueAdbSheet(body: String? = null) {
        val adbOn = Settings.Global.getInt(contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
        val text = body ?: listOfNotNull(
            getString(if (fireTv()) R.string.isl_adb_fire else R.string.isl_adb_tv),
            if (adbOn) null else getString(if (fireTv()) R.string.isl_adb_off_fire else R.string.isl_adb_off_tv),
        ).joinToString("\n\n")
        val dev = getString(R.string.isl_adb_dev) to {
            setupDialog?.dismiss()
            openSettings(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        }
        val buttons = listOfNotNull(getString(R.string.isl_adb_here) to { cueGrantHere() }, dev.takeIf { !adbOn },
            getString(R.string.isl_adb_computer) to { cueAdbComputer() })
        homePopup(0, getString(R.string.isl_adb_title), text, null, *buttons.toTypedArray())
    }

    private fun cueGrantHere() {
        cancelCueAdb()
        homePopup(0, getString(R.string.isl_adb_title), getString(R.string.isl_adb_wait), null,
            getString(android.R.string.cancel) to { cancelCueAdb(); setupDialog?.dismiss() })
        val dialog = setupDialog!!
        val socket = Socket()
        cueAdbDialog = dialog
        cueAdbSocket = socket
        Thread({
            try {
                socket.use { LocalAdb.shell(it, cueGrant(packageName), cueAdbEndpoint) }
            } catch (e: java.io.IOException) { // the check below also covers a disconnect after the grant
            } catch (e: java.security.GeneralSecurityException) { // no usable RSA here: a computer still works
            }
            ui.post {
                if (cueAdbSocket !== socket || cueAdbDialog !== dialog || !dialog.isShowing || isDestroyed) return@post
                cueAdbSocket = null
                cueAdbDialog = null
                // Both accesses, or the sheet says it failed: a TV with notification access already came here for overlays.
                if (listenerOn() && (overlayOn() || overlayBlocked())) {
                    homePopup(0, getString(R.string.isl_adb_title), getString(R.string.isl_adb_done), null,
                        getString(R.string.done) to { setupDialog?.dismiss() })
                    if (settingsScrim.visibility == View.VISIBLE) renderSettings(R.string.isl_access)
                } else cueAdbSheet(getString(R.string.isl_adb_failed))
            }
        }, "cue-local-adb").start()
    }

    private fun cancelCueAdb() {
        cueAdbSocket?.let { runCatching { it.close() } }
        cueAdbSocket = null
        cueAdbDialog = null
    }

    private fun cueAdbComputer() {
        val code = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(if (dark) DARK_BG else 0xFFE9EBEF.toInt())
            }
            listOfNotNull(lanAddress()?.let { "adb connect $it:5555" }, "adb shell \"${cueGrant(packageName)}\"").forEach {
                addView(label(it, 12f).apply { typeface = Typeface.MONOSPACE; maxLines = 3; ellipsize = null; setPadding(0, dp(2), 0, dp(2)) })
            }
        }
        val extra = FrameLayout(this).apply { setPadding(0, dp(12), 0, 0); addView(code) }
        homePopup(0, getString(R.string.isl_adb_title), getString(R.string.isl_adb_computer_body), extra,
            getString(R.string.done) to {
                setupDialog?.dismiss()
                if (settingsScrim.visibility == View.VISIBLE) renderSettings(R.string.isl_access)
            })
    }

    /** Timer and stopwatch. Starting one closes the panel, so it shows on Cue at once. */
    private fun pickCueTimer() {
        val mins = { m: Int -> resources.getQuantityString(R.plurals.isl_minutes, m, m) }
        fun start(key: String, go: () -> Unit) { closeLauncherSettings(); go(); isl.started(key) }
        fun pickLength(focus: Int) {
            showPage(getString(R.string.isl_timer), CUE_TIMERS.map { m -> page(mins(m)) { closeLauncherSettings(); isl.startTimer(m) } } +
                page(getString(R.string.isl_custom), "›") { isl.customTimer { pickLength(CUE_TIMERS.size) } },
                focus, crumb = getString(R.string.isl_timers)) { pickCueTimer() }
        }
        showPage(getString(R.string.isl_timers), listOf(
            page(getString(R.string.isl_timer), "›") { pickLength(0) },
            page(getString(R.string.isl_stopwatch)) { start("stopwatch") { CueTimers.startStopwatch(this) } },
        ), crumb = getString(R.string.isl_section)) { renderSettings(R.string.isl_timers) }
    }

    /** The apps that sent alerts so far, each on or off. */
    private fun pickAlertApps() {
        val seen = prefs.getStringSet("isl_alert_seen", emptySet())!!
        if (seen.isEmpty()) return toast(getString(R.string.isl_alert_apps_none))
        toggles(getString(R.string.isl_alert_apps), seen.map { (appLabel(this, it) ?: it) to it }.sortedBy { it.first.lowercase() }, "isl_alert_off",
            getString(R.string.on), getString(R.string.off)) { isl.show(); renderSettings(R.string.isl_alert_apps) }
    }

    /**
     * Games: one page for all of it, like Apple's "Follow live" and "My Sports". First the games on Cue now (OK
     * takes one off), then Live now (a league with a game on, then its live games) to pick one, then Your teams (every game they
     * play shows by itself), then how many games fit. A pick when Cue is full takes the place of the oldest one.
     */
    internal fun pickGames(focus: Int = 0) {
        if (CueSports.trimPins(this)) gamesChanged()
        val pins = CueSports.pinned(this).sortedBy { it.at }
        val max = CueSports.max(this)
        val teams = CueSports.followed(this)
        val rows = pins.map { p ->
            page(CueSports.pinName(this, p) ?: getString(R.string.isl_game), getString(R.string.isl_pinned)) {
                CueSports.unpinGame(this, p.eventId)
                gamesChanged()
                pickGames()
            }
        } + listOf(
            page(getString(R.string.isl_games_now), "›") { pickLiveNow() },
            page(getString(R.string.isl_teams), teams.joinToString(", ") { it.abbreviation }.ifEmpty { "›" }) { pickSport() },
            page(getString(R.string.isl_games_max), resources.getQuantityString(R.plurals.isl_n_games, max, max)) {
                prefs.edit().putInt("isl_sports_max", max % 3 + 1).apply()
                gamesChanged()
                // Going from 3 back to 1 drops the oldest picks, so the focus stays on this row by its place from the end.
                pickGames(pins.size + 2 - (pins.size - minOf(pins.size, max % 3 + 1)))
            },
        )
        showPage(getString(R.string.isl_games), rows, focus.coerceIn(0, rows.size - 1), crumb = getString(R.string.isl_section)) { renderSettings(R.string.isl_games) }
    }

    private fun gamesChanged() {
        CueSports.start(this)
        isl.show()
    }

    /** OK on a game row: takes it off Cue, or puts it on (in place of the oldest pick when Cue is full). */
    private fun toggleGame(g: CueSports.NowGame) {
        if (CueSports.pinned(this).any { it.eventId == g.eventId }) CueSports.unpinGame(this, g.eventId)
        else CueSports.pinGame(this, g).firstOrNull()?.let { toast(getString(R.string.isl_game_replaced, CueSports.pinName(this, it) ?: getString(R.string.isl_game))) }
        gamesChanged()
    }

    /** A list of games to pick from: "On Cue" beside the picked ones, else the league or the start time. */
    private fun showGames(title: String, list: List<CueSports.NowGame>, focus: Int, crumb: String, again: (Int) -> Unit, back: () -> Unit,
                          note: (CueSports.NowGame) -> String? = { null }) {
        val pins = CueSports.pinned(this).map { it.eventId }.toSet()
        showPage(title, list.mapIndexed { i, g ->
            page(g.title, if (g.eventId in pins) getString(R.string.isl_pinned) else note(g) ?: g.leagueName) { toggleGame(g); again(i) }
        }, focus, styles = list.map { RowStyle(logo = it.awayLogo ?: it.homeLogo) }, crumb = crumb, back = back)
    }

    /** One league's games on now (Live now). [list]: the games Live now already has, else the league is asked again. */
    private fun pickLeagueGames(l: CueSports.League, focus: Int = 0, list: List<CueSports.NowGame>? = null, back: () -> Unit) {
        val crumb = getString(R.string.isl_games_now)
        if (list == null) {
            showPage(l.name, listOf(page(getString(R.string.isl_teams_loading)) {}), crumb = crumb, back = back)
            var active = true
            pageExit = { active = false }
            return CueSports.leagueGames(this, l) { games ->
                if (!active || isDestroyed || settingsScrim.visibility != View.VISIBLE) return@leagueGames
                when {
                    games == null -> showPage(l.name, listOf(page(getString(R.string.isl_games_failed)) { pickLeagueGames(l, back = back) }), crumb = crumb, back = back)
                    games.isEmpty() -> showPage(l.name, listOf(page(getString(R.string.isl_league_none)) {}), crumb = crumb, back = back)
                    else -> pickLeagueGames(l, 0, games, back)
                }
            }
        }
        showGames(l.name, list, focus, crumb, { pickLeagueGames(l, it, list, back) }, back)
    }

    /**
     * Live now: only the leagues with a game on now, then only their live games. Every league is asked when the page
     * opens; the answer is kept for a minute. With nothing on, one row leads to Your teams, whose games show by
     * themselves when they start.
     */
    internal fun pickLiveNow(focus: Int = 0, list: List<CueSports.LiveLeague>? = CueSports.liveNowKept()) {
        val title = getString(R.string.isl_games_now)
        val crumb = getString(R.string.isl_games)
        val back = { pickGames(CueSports.pinned(this).size) }
        if (list == null) {
            showPage(title, listOf(page(getString(R.string.isl_games_loading)) {}), crumb = crumb, back = back)
            var active = true
            pageExit = { active = false }
            return CueSports.liveNow(this) { leagues ->
                if (!active || isDestroyed || settingsScrim.visibility != View.VISIBLE) return@liveNow
                if (leagues == null) showPage(title, listOf(page(getString(R.string.isl_games_failed)) { pickLiveNow(list = null) }), crumb = crumb, back = back)
                else pickLiveNow(focus, leagues)
            }
        }
        if (list.isEmpty()) return showPage(title, listOf(page(getString(R.string.isl_live_none), "›") { pickSport() }), crumb = crumb, back = back)
        showPage(title, list.mapIndexed { i, ll ->
            page(ll.league.name, getString(R.string.isl_n_live, ll.games.size)) {
                pickLeagueGames(ll.league, 0, ll.games) { pickLiveNow(i) }
            }
        }, focus.coerceIn(0, list.size - 1), crumb = crumb, back = back)
    }

    /** Your teams: sport folders (Football, Basketball…), so no list is long. */
    internal fun pickSport(focus: Int = 0) {
        val groups = CueSports.LEAGUES.filter { it.teams }.groupBy { it.group }
        val mine = CueSports.followed(this).map { "${it.sport}/${it.league}" }
        val pins = CueSports.pinned(this).size
        showPage(getString(R.string.isl_teams), groups.entries.mapIndexed { i, (group, leagues) ->
            val n = mine.count { m -> leagues.any { it.key == m } }
            page(getString(group), if (n == 0) "›" else getString(R.string.n_on, n)) { pickSportLeagues(leagues, i) }
        }, focus, crumb = getString(R.string.isl_games)) { pickGames(pins + 1) }
    }

    /** One sport's leagues for Your teams: OK opens its teams. */
    private fun pickSportLeagues(leagues: List<CueSports.League>, groupAt: Int, focus: Int = 0) {
        val followed = CueSports.followed(this)
        showPage(getString(leagues.first().group), leagues.mapIndexed { i, l ->
            page(l.name, followed.filter { it.sport == l.sport && it.league == l.league }.joinToString(", ") { it.abbreviation }.ifEmpty { "›" }) {
                pickTeams(l) { pickSportLeagues(leagues, groupAt, i) }
            }
        }, focus, crumb = getString(R.string.isl_teams)) { pickSport(groupAt) }
    }

    /**
     * One league's teams, playing today first (marked Today), then A to Z. OK follows or unfollows; Left and Right
     * jump to the next or previous first letter, so a long list is a few presses.
     */
    private fun pickTeams(l: CueSports.League, focus: Int = 0, list: List<CueSports.Team>? = null, back: () -> Unit) {
        if (list == null) {
            showPage(l.name, listOf(page(getString(R.string.isl_teams_loading)) {}), crumb = getString(R.string.isl_teams), back = back)
            var active = true
            pageExit = { active = false }
            return CueSports.teams(l.sport, l.league) { teams ->
                if (!active || isDestroyed || settingsScrim.visibility != View.VISIBLE) return@teams
                if (teams.isEmpty()) showPage(l.name, listOf(page(getString(R.string.isl_teams_failed)) { pickTeams(l, back = back) }),
                    crumb = getString(R.string.isl_teams), back = back)
                else pickTeams(l, 0, teams, back)
            }
        }
        val ids = CueSports.followed(this).filter { it.sport == l.sport && it.league == l.league }.map { it.teamId }.toSet()
        val today = CueSports.playingToday(l.sport, l.league)
        val jump = { from: Int, d: Int ->
            val letter = list[from].name.first().uppercaseChar()
            val to = if (d > 0) list.indices.drop(from + 1).firstOrNull { list[it].name.first().uppercaseChar() != letter && list[it].id !in today }
                else list.indices.take(from).lastOrNull { list[it].name.first().uppercaseChar() != letter && list[it].id !in today }?.let { j ->
                    val l2 = list[j].name.first().uppercaseChar()
                    list.indices.first { list[it].name.first().uppercaseChar() == l2 && list[it].id !in today }
                }
            pickTeams(l, to ?: from, list, back)
        }
        showPage(l.name, list.mapIndexed { i, t ->
            page(t.name, when { t.id in ids -> getString(R.string.isl_following); t.id in today -> getString(R.string.isl_today); else -> "" }) {
                if (t.id in ids) CueSports.unfollow(this, l.sport, l.league, t.id) else CueSports.follow(this, l.sport, l.league, t)
                CueSports.start(this)
                pickTeams(l, i, list, back)
            }
        }, focus, steps = list.indices.map { i -> { d: Int -> jump(i, d) } }, styles = list.map { RowStyle(logo = it.logo) },
            crumb = getString(R.string.isl_teams), back = back)
    }

    private fun clockFormatRow(title: Int, format: ClockFormat) = page(getString(title),
        clockPattern(format)?.let { DateFormat.format(it, System.currentTimeMillis()).toString() }
            ?: getString(R.string.clock_format_default)) { pickClockFormat(title, format) }

    private fun saveClockFormat(title: Int, format: ClockFormat, pattern: String?) {
        prefs.edit().putString(format.key, pattern).apply()
        applyClockFormats()
        findViewById<View>(R.id.clock).post { fitInk() }
        renderSettings(title)
    }

    private fun pickClockFormat(title: Int, format: ClockFormat, focus: Int? = null) {
        val selected = clockPattern(format)
        val patterns = listOf(null) + format.presets
        val example = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 23, 17, 5, 9) }
        val rows = patterns.map { pattern ->
            page(pattern?.let { DateFormat.format(it, example).toString() } ?: getString(R.string.clock_format_default),
                if (pattern == selected) CHOSEN else "") { saveClockFormat(title, format, pattern) }
        } + page(getString(R.string.clock_format_custom), if (selected != null && selected !in format.presets) CHOSEN else "") {
            editClockFormat(title, format, selected ?: format.presets.first())
        }
        val selectedRow = patterns.indexOf(selected).takeIf { it >= 0 } ?: rows.lastIndex
        showPage(getString(title), rows, focus ?: selectedRow, crumb = getString(R.string.section_clock_weather)) {
            renderSettings(title)
        }
    }

    private fun editClockFormat(title: Int, format: ClockFormat, pattern: String) {
        fun save(value: String, field: EditText) {
            if (!format.accepts(value)) return
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(field.windowToken, 0)
            saveClockFormat(title, format, value)
        }
        val preview = label("", 14f).apply { maxLines = 3; setPadding(dp(14), dp(8), dp(14), dp(8)) }
        val hint = getString(if (format == ClockFormat.DATE) R.string.date_format_hint else R.string.time_format_hint)
        lateinit var field: EditText
        field = textField(pattern, hint, InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, EditorInfo.IME_ACTION_DONE) { save(it, field) }
        field.filters = arrayOf(InputFilter.LengthFilter(ClockFormat.MAX_LENGTH))
        fun updatePreview(value: String) {
            preview.text = if (format.accepts(value)) getString(R.string.clock_format_preview, DateFormat.format(value, System.currentTimeMillis()))
                else getString(R.string.clock_format_invalid, hint)
        }
        updatePreview(pattern)
        field.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = updatePreview(s.toString().trim())
            override fun afterTextChanged(s: Editable?) {}
        })
        val top = (field.parent as LinearLayout).apply {
            val help = if (format == ClockFormat.DATE) R.string.date_format_tokens else R.string.time_format_tokens
            addView(label(getString(help), 12f).apply { maxLines = 3; setPadding(dp(14), dp(8), dp(14), 0) })
            addView(preview)
        }
        showPage(getString(R.string.clock_format_custom), listOf(page(getString(R.string.done)) { save(field.text.toString().trim(), field) }),
            top = top, crumb = getString(title)) { pickClockFormat(title, format, format.presets.size + 1) }
        val done = settingsList.getChildAt(1)
        done.nextFocusUpId = field.id
        field.nextFocusDownId = done.id
        field.requestFocus()
    }

    /** What Auto does here today, under Wallpaper & theme. Times in the TV's 12- or 24-hour format. */
    private fun autoNote(): String {
        val time = DateFormat.getTimeFormat(this)
        val place = sunPlace(prefs) ?: return getString(R.string.auto_note_clock,
            time.format(Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 7); set(Calendar.MINUTE, 0) }.time),
            time.format(Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 19); set(Calendar.MINUTE, 0) }.time))
        val city = prefs.getString("geo_city", null).orEmpty().ifEmpty { getString(R.string.your_area) }
        // Today's noon, not now: just after midnight, now's nearest sun day is still yesterday's.
        val noon = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0) }.timeInMillis
        return when (val d = Sun.day(place.first, place.second, noon)) {
            Sun.Day.AlwaysUp -> getString(R.string.auto_note_up, city)
            Sun.Day.AlwaysDown -> getString(R.string.auto_note_down, city)
            is Sun.Day.Times -> getString(R.string.auto_note_sun, city, time.format(Date(d.rise)), time.format(Date(d.set)))
        }
    }

    private fun <T> List<T>.step(current: T, dir: Int) = this[((indexOf(current) + dir) % size + size) % size]

    // Pages inside the settings panel (wallpaper list, app toggles…) instead of system dialogs, so they
    // match Plume's look. Back goes up one page; from the main list it closes the panel.

    private var pageBack: (() -> Unit)? = null
    internal var pageExit: (() -> Unit)? = null // cleanup when the page goes away (stops the upload server)

    internal fun page(title: String, value: String = "", action: () -> Unit) = Triple(title, value, action)

    internal fun showPage(title: String, rows: List<Triple<String, String, () -> Unit>>, focus: Int = 0, top: View? = null,
                         steps: List<((Int) -> Unit)?> = emptyList(), styles: List<RowStyle?> = emptyList(), crumb: String? = null,
                         back: (() -> Unit)?) {
        pageExit?.invoke()
        pageExit = null
        pageBack = back
        // Deeper pages slide in from the right, ones already visited (Back) from the left; a redraw of the same page stays put.
        // With the crumb, so a section and a page inside it with the same name (Screensaver) count as two pages.
        val key = "$crumb › $title"
        val dir = when {
            pages.lastOrNull() == key -> 0
            key in pages -> -1.also { while (pages.last() != key) pages.removeAt(pages.size - 1) }
            else -> (if (pages.isEmpty()) 0 else 1).also { pages.add(key) }
        }
        if (dir != 0) for (v in listOf<View>(settingsList, findViewById(R.id.settingsTitle), findViewById(R.id.settingsCrumb))) {
            v.translationX = dp(32) * dir.toFloat()
            v.alpha = 0f
            v.animate().translationX(0f).alpha(1f).setDuration(200).setInterpolator(DECELERATE).start()
        }
        findViewById<TextView>(R.id.settingsTitle).text = title
        findViewById<TextView>(R.id.settingsCrumb).apply {
            text = crumb?.let { "$it  ›" }
            visibility = if (crumb == null) View.GONE else View.VISIBLE
        }
        findViewById<TextView>(R.id.settingsHelp).setLines(if (back == null) 2 else 3)
        showHelp(null)
        settingsList.removeAllViews()
        top?.let { settingsList.addView(it) }
        val first = settingsList.childCount
        rows.forEachIndexed { i, (name, value, action) ->
            val style = styles.getOrNull(i)
            settingsList.addView(settingsRow(name, value, steps.getOrNull(i), style, action),
                LinearLayout.LayoutParams(MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { if (style?.header != true) topMargin = dp(4) })
        }
        // Focus wraps: Up from the first row goes to the last, Down from the last to the first. Group titles are skipped.
        (settingsList.parent as View).scrollTo(0, 0)
        if (rows.isEmpty()) return // a page that's all [top], like the PIN boxes, focuses itself
        val added = (first until settingsList.childCount).map { settingsList.getChildAt(it) }
        val focusables = added.filter { it.isFocusable }
        if (focusables.isEmpty()) return
        focusables.first().nextFocusUpId = focusables.last().id
        focusables.last().nextFocusDownId = focusables.first().id
        (added.drop(focus.coerceIn(0, rows.size - 1)).firstOrNull { it.isFocusable } ?: focusables.first()).requestFocus()
    }

    // ---------- layout lock ----------
    // A PIN in front of Plume settings, the Wi-Fi and Android settings icons, and everything that changes the home
    // screen; apps still open as usual. It keeps the layout safe from small hands, it doesn't keep apps from kids:
    // voice search and the remote's Settings button get past it, so it's called a layout lock, not parental controls.

    private fun lockOn() = prefs.contains("lock_pin")

    private var unlockedUntil = 0L // one PIN covers a few minutes of changes, until the home screen is left
    private var pinFails = 0
    private var pinWaitUntil = 0L // ponytail: in memory, so restarting Plume resets the wait; fine for kids at a remote
    private var pinBox: View? = null

    internal fun locked() = lockOn() && SystemClock.elapsedRealtime() > unlockedUntil

    /** Runs [then] at once when unlocked, otherwise after the right PIN. [back] is where Back goes from the PIN page. */
    internal fun unlock(back: (() -> Unit)? = null, then: () -> Unit) {
        if (!locked()) return then()
        if (settingsScrim.visibility != View.VISIBLE) showPanel() // from inside the panel, keep where its focus returns to
        pinPage(getString(R.string.enter_pin), back = back) { pin ->
            val now = SystemClock.elapsedRealtime()
            if (now < pinWaitUntil) return@pinPage getString(R.string.too_many_tries, (pinWaitUntil - now) / 1000 + 1)
            if (!pinMatches(prefs.getString("lock_pin", null)!!, pin)) {
                if (++pinFails < PIN_TRIES) return@pinPage getString(R.string.wrong_pin)
                pinFails = 0
                pinWaitUntil = now + 30_000L
                return@pinPage getString(R.string.too_many_tries, 30)
            }
            pinFails = 0
            unlockedUntil = now + UNLOCKED_MS
            val under = pages.dropLast(1) // the pages below the PIN; if then() opens the panel again, Back still slides left
            closeLauncherSettings()
            then()
            if (settingsScrim.visibility == View.VISIBLE) pages.addAll(0, under)
            null
        }
    }

    private fun setLock(): Unit = pinPage(getString(R.string.choose_pin), { renderSettings(R.string.lock_layout) }) { first ->
        pinPage(getString(R.string.enter_again), { renderSettings(R.string.lock_layout) }) { again ->
            if (again != first) {
                toast(getString(R.string.pins_mismatch), long = true)
                setLock()
                return@pinPage null
            }
            prefs.edit().putString("lock_pin", hashPin(first)).apply()
            unlockedUntil = SystemClock.elapsedRealtime() + UNLOCKED_MS // no PIN straight away for the one who set it
            renderSettings(R.string.lock_layout)
            toast(getString(R.string.layout_locked), long = true)
            null
        }
        null
    }

    /**
     * Four digit boxes: ▲ ▼ change a digit, ◀ ▶ move between boxes, number keys type, OK enters.
     * [done] gets the PIN and returns null when it's accepted, or a message to show before trying again.
     */
    private fun pinPage(title: String, back: (() -> Unit)?, done: (String) -> String?) {
        val digits = arrayOfNulls<Int>(4)
        var at = 0
        val boxes = List(4) { label("", 24f).apply { gravity = Gravity.CENTER } }
        val status = label("", 13f).apply { gravity = Gravity.CENTER; alpha = 0.6f }
        val row = LinearLayout(this).apply {
            id = View.generateViewId()
            gravity = Gravity.CENTER
            isFocusable = true
            boxes.forEach { addView(it, LinearLayout.LayoutParams(dp(48), dp(56)).apply { marginStart = dp(6); marginEnd = dp(6) }) }
        }
        fun draw() = boxes.forEachIndexed { i, b ->
            // Only the box being changed shows its digit.
            b.text = if (digits[i] == null) "" else if (i == at) digits[i].toString() else "•"
            b.background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.WHITE)
                if (i == at) setStroke(dp(2), fg)
            }
            if (dark) b.background = rimCard(dp(8), i == at)
        }
        fun submit() {
            val error = done(digits.joinToString("")) ?: return
            digits.fill(null)
            at = 0
            draw()
            status.text = error
            ObjectAnimator.ofFloat(row, View.TRANSLATION_X, 0f, -dp(12).toFloat(), dp(12).toFloat(), -dp(8).toFloat(), dp(8).toFloat(), 0f).setDuration(300).start()
        }
        row.setOnKeyListener { _, code, e ->
            val digit = when (code) {
                in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> code - KeyEvent.KEYCODE_0
                in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> code - KeyEvent.KEYCODE_NUMPAD_0
                else -> null
            }
            if (digit == null && code !in PIN_KEYS) return@setOnKeyListener false // Back still leaves
            if (e.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener true
            when (code) {
                KeyEvent.KEYCODE_DPAD_UP -> digits[at] = ((digits[at] ?: 0) + 1) % 10
                KeyEvent.KEYCODE_DPAD_DOWN -> digits[at] = ((digits[at] ?: 0) + 9) % 10
                KeyEvent.KEYCODE_DPAD_LEFT -> at = maxOf(0, at - 1)
                KeyEvent.KEYCODE_DPAD_RIGHT -> if (digits[at] != null) at = minOf(3, at + 1)
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                    if (digits.all { it != null }) return@setOnKeyListener true.also { submit() }
                    else if (digits[at] != null) at = minOf(3, at + 1)
                else -> {
                    digits[at] = digit
                    if (at == 3) return@setOnKeyListener true.also { draw(); submit() }
                    at++
                }
            }
            draw()
            true
        }
        draw()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(16), 0, dp(8))
            addView(row)
            addView(status.apply { setPadding(0, dp(12), 0, 0) })
            addView(label(getString(R.string.pin_hint), 12f).apply {
                maxLines = 2
                gravity = Gravity.CENTER
                alpha = 0.6f
                setPadding(0, dp(8), 0, 0)
            })
            if (lockOn()) addView(label(getString(R.string.pin_forgot), 12f).apply {
                gravity = Gravity.CENTER
                alpha = 0.6f
                maxLines = 3
                setPadding(0, dp(24), 0, 0)
            })
        }
        showPage(title, emptyList(), top = box, back = back)
        pinBox = row
        row.requestFocus()
    }

    /** A settings row; with [step], Left and Right change its value in place, and ‹ › show that while focused. */
    private val pages = ArrayList<String>() // crumb and title of the settings pages open, from the main list down
    private val spotlight by lazy { Spotlight() }

    /**
     * The settings panel's dim over the home screen, with a soft window over [area]'s part of it: the part the
     * selected section changes. It glides from part to part; null dims evenly. Animators follow the TV's animation scale.
     */
    private inner class Spotlight : Drawable() {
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

    /** Where [area] sits on the screen, with some room around it; null when it has no part on screen. */
    private fun areaBounds(area: Int?): RectF? {
        val views = when (area) {
            // Past the edges by the window's corner radius, so the round corners fall off screen and no corner stays dim.
            AREA_ALL -> return RectF(0f, 0f, settingsScrim.width.toFloat(), settingsScrim.height.toFloat()).apply { inset(-dp(16).toFloat(), -dp(16).toFloat()) }
            AREA_CLOCK -> listOf(findViewById<View>(R.id.clock).parent as View)
            AREA_APPS -> listOf(findViewById(R.id.appScroll))
            // "On Down" hides the row by sliding it out, still VISIBLE, so isShown below can't tell.
            AREA_SHOWS -> if (rowShow() == "down" && !rowOut) return null
                else listOf(findViewById(R.id.watchTitle), findViewById<View>(R.id.watchScroll))
            else -> return null
        }.filter { it.isShown && it.height > 0 }
        if (views.isEmpty()) return null
        val at = IntArray(2)
        settingsScrim.getLocationInWindow(at)
        val (ox, oy) = at[0] to at[1]
        return views.map { v -> v.getLocationInWindow(at); RectF((at[0] - ox).toFloat(), (at[1] - oy).toFloat(), (at[0] - ox + v.width).toFloat(), (at[1] - oy + v.height).toFloat()) }
            .reduce { a, b -> a.apply { union(b) } }.apply { inset(-dp(14).toFloat(), -dp(10).toFloat()) }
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

    /** The plate under the focused row: a white veil in dark, a white card in light (its shadow is the view's elevation). */
    internal fun plate(radius: Int) = GradientDrawable().apply {
        cornerRadius = dp(radius).toFloat()
        setColor(if (dark) (if (glassActive()) 0x2EFFFFFF else 0x1FFFFFFF) else if (glassActive()) 0xC7FFFFFF.toInt() else Color.WHITE)
        if (dark) setStroke(1, 0x14FFFFFF) // 1px, a hairline that catches the light
    }

    internal fun TextView.panelShadow() {
        if (glassActive()) setShadowLayer(dp(3).toFloat(), 0f, dp(1).toFloat(), if (dark) 0x73000000 else 0x59FFFFFF)
    }

    /** The filled twin of an outlined Material Symbols icon (ms_x has ms_x_fill), or the icon itself. */
    private fun filled(res: Int) =
        resources.getIdentifier(resources.getResourceEntryName(res) + "_fill", "drawable", packageName).takeIf { it != 0 } ?: res

    internal fun icon(res: Int, size: Int, color: Int) = ImageView(this).apply {
        setImageResource(res)
        setColorFilter(color)
        layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
    }

    /** A settings group's title, like "Home screen". Not focusable. */
    internal fun groupTitle(text: String) = label(text, 13f).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(valueInk())
        panelShadow()
        setPadding(dp(16), dp(18), dp(16), dp(4))
    }

    /** Focus fades the plate in and lights the row; the row's own parts restyle themselves in [onFocus]. */
    internal fun panelFocus(v: View, radius: Int, help: String?, area: Int?, onFocus: (Boolean) -> Unit) {
        val lit = plate(radius)
        v.isFocusable = true
        v.isClickable = true
        v.setOnFocusChangeListener { _, focused ->
            v.background = if (focused) lit else null
            if (focused) ValueAnimator.ofInt(0, 255).apply {
                duration = 140
                interpolator = DECELERATE
                addUpdateListener { lit.alpha = it.animatedValue as Int }
            }.start()
            if (!dark) { // the white card needs a shadow to stand off the near-white panel
                v.outlineProvider = ViewOutlineProvider.BACKGROUND
                v.elevation = if (focused) dp(3).toFloat() else 0f
            }
            onFocus(focused)
            if (focused) {
                showHelp(help)
                // Posted: when the panel first opens, the scrim has no size yet in this frame.
                settingsScrim.post { if (v.hasFocus()) spotlight.show(areaBounds(area)) }
            }
        }
    }

    internal fun settingsRow(title: String, value: String, step: ((Int) -> Unit)? = null, style: RowStyle? = null, action: () -> Unit): View {
        if (style?.header == true) return groupTitle(title)
        if (style?.hero == true) return heroRow(title, value, style, action)
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val options = style?.choices
        // Choices that would squeeze the title go under it, across the row.
        val stacked = style?.art != null || options != null && (options.size > 2 || title.length + options.sumOf { it.first.length } > 26)
        val restyle = mutableListOf<(Boolean) -> Unit>()
        val name = label(title, 16f).apply { setTextColor(restInk()); panelShadow() }
        val sub = style?.sub?.let { label(it, 13f).apply { setTextColor(valueInk()); panelShadow() } }
        // A team's or an event's logo, fetched once and kept (see CueView.logo); else the row's icon.
        val iconView = style?.logo?.let { url -> ImageView(this).apply { isl.logo(url, this) } } ?: style?.icon?.let { icon(it, 24, iconInk(false)) }
        val line = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            iconView?.let { addView(it, LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(16) }) }
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(name)
                sub?.let { addView(it, LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = dp(2) }) }
            }, LinearLayout.LayoutParams(0, wrap, 1f))
        }
        val end = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        fun endIcon(res: Int, size: Int) = icon(res, size, valueInk()).also { v ->
            end.addView(v, LinearLayout.LayoutParams(dp(size), dp(size)).apply { marginStart = dp(6) })
            restyle += { f -> v.setColorFilter(valueInk(f)) }
        }
        style?.thumb?.let { (choice, forDark) ->
            end.addView(wallpaperThumb(choice, forDark), LinearLayout.LayoutParams(dp(80), dp(45)))
        }
        var below: View? = null
        when {
            options != null -> {
                val (view, paint) = if (style.art != null) artChoices(style.art, options, value) else choices(options, value, stacked, style.dim)
                restyle += paint
                if (stacked) below = view else end.addView(view)
            }
            value == TOGGLE_ON || value == TOGGLE_OFF -> {
                val (view, paint) = switch(value == TOGGLE_ON)
                restyle += paint
                end.addView(view, LinearLayout.LayoutParams(dp(44), dp(24)))
            }
            value == CHOSEN -> endIcon(R.drawable.ms_check, 22)
            else -> {
                val opens = value.endsWith("›") // a row that opens a page ends in a chevron, not the "›" character
                val text = value.removeSuffix("›").trim()
                if (text.isNotEmpty()) {
                    val shown = label(text, 15f).apply { setTextColor(valueInk()); panelShadow() }
                    end.addView(shown, LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = dp(16) })
                    restyle += { f ->
                        shown.setTextColor(valueInk(f))
                        // A row stepped with Left and Right shows its arrows while focused.
                        if (step != null) shown.setCompoundDrawablesRelative(if (f) arrow(R.drawable.ms_chevron_left, valueInk(f)) else null, null,
                            if (f) arrow(R.drawable.ms_chevron_right, valueInk(f)) else null, null)
                    }
                }
                if (opens) endIcon(R.drawable.ms_chevron_right, 22)
            }
        }
        if (style?.ext == true) endIcon(R.drawable.ms_open_in_new, 18)
        if (end.childCount > 0) line.addView(end, LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = dp(12) })
        return LinearLayout(this).apply {
            id = View.generateViewId()
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(if (stacked) 12 else 6), dp(16), dp(if (stacked) 14 else 6))
            minimumHeight = dp(if (sub != null) 68 else 56)
            addView(line, LinearLayout.LayoutParams(MATCH_PARENT, wrap))
            below?.let { addView(it, LinearLayout.LayoutParams(MATCH_PARENT, wrap).apply { topMargin = dp(10); marginStart = if (iconView != null) dp(40) else 0 }) }
            setOnClickListener { action() }
            panelFocus(this, 12, style?.help, style?.area) { focused ->
                // The title glides to bright rather than snapping, so moving through the list feels smooth.
                ValueAnimator.ofArgb(name.currentTextColor, if (focused) focusInk() else restInk()).apply {
                    duration = 160
                    interpolator = DECELERATE
                    addUpdateListener { a -> name.setTextColor(a.animatedValue as Int) }
                }.start()
                if (style?.logo == null) iconView?.let { v -> style?.icon?.let { v.setImageResource(if (focused) filled(it) else it) }; v.setColorFilter(iconInk(focused)) }
                sub?.setTextColor(valueInk(focused))
                restyle.forEach { it(focused) }
            }
            tag = step // dispatchKeyEvent calls it for Left (-1) and Right (+1)
        }
    }

    private fun arrow(res: Int, color: Int) = getDrawable(res)!!.mutate().apply { setBounds(0, 0, dp(18), dp(18)); setTint(color) }

    /** The wallpaper as a big picture at the top of the main list, its name under it: what people change most. */
    private fun heroRow(title: String, name: String, style: RowStyle, action: () -> Unit): View {
        val (choice, forDark) = style.thumb!!
        val t = label(title, 16f).apply { setTextColor(restInk()); panelShadow() }
        val n = label(name, 13f).apply { setTextColor(valueInk()); panelShadow() }
        val chevron = icon(R.drawable.ms_chevron_right, 22, valueInk())
        return LinearLayout(this).apply {
            id = View.generateViewId()
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(10))
            addView(wallpaperThumb(choice, forDark, big = true), LinearLayout.LayoutParams(MATCH_PARENT, dp(64)))
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(10), dp(4), 0)
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(t)
                    addView(n)
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(chevron)
            }, LinearLayout.LayoutParams(MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            setOnClickListener { action() }
            panelFocus(this, 18, style.help, style.area) { f ->
                t.setTextColor(if (f) focusInk() else restInk())
                n.setTextColor(valueInk(f))
                chevron.setColorFilter(valueInk(f))
            }
        }
    }

    /**
     * Every choice at once. The picked one has an outline and a light tint, never a solid fill, so the focused row stays
     * the brightest thing on the panel. Left and Right still step through them. Returns the view and its focus restyle.
     */
    private fun choices(options: List<Pair<String, Int?>>, picked: String, stacked: Boolean = false, dim: String? = null): Pair<View, (Boolean) -> Unit> {
        val pills = options.map { (text, iconRes) ->
            label(text, 14f).apply {
                if (text == dim) alpha = .35f // there but not available here (Clear on a video)
                gravity = Gravity.CENTER
                // Under the title the choices share the row's width, icon above name, so four of them still fit.
                if (stacked) { maxLines = 2; setPadding(dp(4), dp(6), dp(4), dp(6)) } else setPadding(dp(10), dp(5), dp(10), dp(5))
                panelShadow()
                if (text == picked) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                iconRes?.let { res ->
                    val d = getDrawable(if (text == picked) filled(res) else res)!!.mutate().apply { setBounds(0, 0, dp(if (stacked) 20 else 16), dp(if (stacked) 20 else 16)) }
                    if (stacked) setCompoundDrawablesRelative(null, d, null, null) else setCompoundDrawablesRelative(d, null, null, null)
                    compoundDrawablePadding = dp(if (stacked) 4 else 5)
                }
            }
        }
        val box = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            pills.forEachIndexed { i, p ->
                addView(p, LinearLayout.LayoutParams(if (stacked) 0 else LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, if (stacked) 1f else 0f)
                    .apply { if (i > 0) marginStart = dp(4) })
            }
        }
        val line = (resources.displayMetrics.density * 1.5f).toInt()
        val paint = { focused: Boolean ->
            pills.forEachIndexed { i, p ->
                val on = options[i].first == picked
                val c = if (on) (if (focused) focusInk() else restInk()) else valueInk(focused)
                p.setTextColor(c)
                p.compoundDrawablesRelative.filterNotNull().forEach { it.setTint(c) }
                val accent = glassLook().accent()
                p.background = if (!on) null else GradientDrawable().apply {
                    cornerRadius = dp(9).toFloat()
                    setColor(accent?.let { it and 0xFFFFFF or ((if (focused) 0x4D else 0x33) shl 24) } ?: ink(if (focused) .16f else .09f))
                    setStroke(line, accent ?: ink(if (focused) .85f else .45f))
                }
            }
        }
        paint(false)
        return box to paint
    }

    /** Choices drawn as small pictures of what they do ([OptionArt]), each with its name under it. */
    private fun artChoices(kind: String, options: List<Pair<String, Int?>>, picked: String): Pair<View, (Boolean) -> Unit> {
        val cells = options.mapIndexed { i, (text, _) ->
            Triple(OptionArt(kind, i, resources.displayMetrics.density), label(text, 13f).apply { gravity = Gravity.CENTER; panelShadow() }, text == picked)
        }
        val box = LinearLayout(this).apply {
            for ((art, name, _) in cells) addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                addView(View(context).apply { background = art }, LinearLayout.LayoutParams(dp(76), dp(42)))
                addView(name, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        val paint = { focused: Boolean ->
            for ((art, name, on) in cells) {
                art.ink = fg
                art.on = on
                art.focused = focused
                art.invalidateSelf()
                name.setTextColor(if (on) (if (focused) focusInk() else restInk()) else valueInk(focused))
                name.typeface = Typeface.create(if (on) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
            }
        }
        paint(false)
        return box to paint
    }

    /** A small picture of a wallpaper (plain ones are their colour), decoded small off the UI thread; [big] for the hero card. */
    internal fun wallpaperThumb(choice: String, forDark: Boolean, big: Boolean = false) = ImageView(this).apply {
        background = GradientDrawable().apply {
            cornerRadius = dp(if (big) 14 else 8).toFloat()
            setColor(if (choice.startsWith("plain:")) (if (forDark) DARK_BG else 0xFFF3F5F7.toInt()) else ink(.08f))
            setStroke(1, ink(.16f))
        }
        clipToOutline = true
        if (!choice.startsWith("plain:")) {
            // A picture icon while it loads, and if it can't (Bing not downloaded yet, file gone).
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setImageResource(R.drawable.ms_wallpaper)
            setColorFilter(ink(.4f))
        }
        // Fixed pictures keep their small copy, so a grid opened again shows them at once; Bing, shows and folders change.
        val key = "$choice|$big".takeIf { listOf("pack:", "file:", "video:", "photo:").any { choice.startsWith(it) } }
        val cached = key?.let { thumbCache.get(it) }
        if (cached != null) {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setPadding(0, 0, 0, 0)
            clearColorFilter()
            setImageBitmap(cached)
        } else if (!choice.startsWith("plain:")) io.execute {
            val bmp = key?.let { thumbCache.get(it) } ?: try {
                // 1920 px wide comes out 120 for a row, 480 for the hero card
                val small = BitmapFactory.Options().apply { inSampleSize = if (big) 4 else 16 }
                when {
                    choice == Bing.CHOICE -> BitmapFactory.decodeFile(Bing.file(this@MainActivity).path, small)
                    choice == ShowsWall.CHOICE -> BitmapFactory.decodeFile(ShowsWall.file(this@MainActivity).path, small)
                    choice.startsWith("file:") -> BitmapFactory.decodeFile(File(wallpaperDir(), choice.removePrefix("file:")).path, small)
                    choice.startsWith("pack:") -> BitmapFactory.decodeFile(File(packDir(), choice.removePrefix("pack:")).path, small)
                    choice.startsWith("video:") -> File(wallpaperDir(), choice.removePrefix("video:")).takeIf { it.isFile }?.let { videoPoster(it) }?.let { p ->
                        val w = if (big) 480 else 160
                        Bitmap.createScaledBitmap(p, w, maxOf(1, w * p.height / p.width), true).also { if (it !== p) p.recycle() }
                    }
                    choice.startsWith("photo:") -> choice.substringAfter(':').toLongOrNull()?.let { mediaPhotoThumb(it, big) }
                    choice.startsWith("folder:") -> {
                        val ids = folderPhotos(contentResolver, choice)
                        val active = choice == currentWallpaper(forDark)
                        val selected = if (active) savedPhotoSelection() else emptySet()
                        val id = prefs.getLong(photoKey(forDark), -1).takeIf { active && it in ids }
                            ?: ids.firstOrNull { selected.isEmpty() || it in selected }
                        id?.let { mediaPhotoThumb(it, big) }
                    }
                    else -> null
                }
            } catch (e: Exception) {
                null
            }
            if (bmp != null && key != null) thumbCache.put(key, bmp)
            if (bmp != null) ui.post {
                if (isDestroyed) return@post
                scaleType = ImageView.ScaleType.CENTER_CROP
                setPadding(0, 0, 0, 0)
                clearColorFilter()
                setImageBitmap(bmp)
            }
        }
    }

    private fun showHelp(text: String?) = findViewById<TextView>(R.id.settingsHelp).apply {
        this.text = text
    }

    internal fun toggle(on: Boolean) = if (on) TOGGLE_ON else TOGGLE_OFF

    /** On/off: a filled track with a big knob right when on, an outline with a small knob left when off. */
    private fun switch(on: Boolean): Pair<View, (Boolean) -> Unit> {
        val knob = View(this)
        val track = FrameLayout(this).apply {
            addView(knob, FrameLayout.LayoutParams(dp(if (on) 18 else 12), dp(if (on) 18 else 12), Gravity.CENTER_VERTICAL or if (on) Gravity.END else Gravity.START).apply {
                marginStart = dp(6)
                marginEnd = dp(3)
            })
        }
        val paint = { focused: Boolean ->
            val c = if (on) (if (focused) focusInk() else restInk()) else valueInk(focused)
            track.background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                if (on) setColor(glassLook().accent() ?: c) else setStroke(dp(2), c)
            }
            knob.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (!on) c else if (dark) Color.BLACK else Color.WHITE)
            }
        }
        paint(false)
        return track to paint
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
    private fun refreshApps(pack: String? = prefs.getString("icon_pack", null), selectPack: Boolean = false) {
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

    private fun updateIconPackSetting() {
        if (settingsScrim.visibility != View.VISIBLE || findViewById<TextView>(R.id.settingsTitle).text != getString(R.string.section_app_row)) return
        val focus = settingsList.indexOfChild(currentFocus)
        renderSettings(R.string.icon_pack)
        settingsList.getChildAt(focus)?.requestFocus()
    }

    private fun pickIconPack() {
        var active = true
        showPage(getString(R.string.icon_pack), emptyList(), top = label(getString(R.string.icon_pack_loading), 14f)) {
            renderSettings(R.string.icon_pack)
        }
        pageExit = { active = false }
        io.execute {
            val packs = try { IconPacks.discover(this) } catch (_: Exception) { emptyList() }
            ui.post {
                if (!active || isDestroyed) return@post
                val chosen = prefs.getString("icon_pack", null)
                val choices = listOf(IconPacks.Choice("", getString(R.string.icon_pack_default))) + packs
                showPage(getString(R.string.icon_pack), choices.map { choice ->
                    page(choice.label, if (choice.pkg == (chosen ?: "")) CHOSEN else "") {
                        refreshApps(choice.pkg.takeIf { it.isNotEmpty() }, selectPack = true)
                        renderSettings(R.string.icon_pack)
                    }
                }, focus = choices.indexOfFirst { it.pkg == (chosen ?: "") }.coerceAtLeast(0),
                    top = label(getString(if (packs.isEmpty()) R.string.icon_pack_empty else R.string.help_icon_pack), 14f)
                        .apply { maxLines = 6; ellipsize = null }) { renderSettings(R.string.icon_pack) }
            }
        }
    }

    private val inputCallback = object : TvInputManager.TvInputCallback() {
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

    private fun galleryOn() = currentScreensaver() == gallery()

    private fun screensaverName(component: String = currentScreensaver()): String {
        val pkg = ComponentName.unflattenFromString(component)?.packageName ?: return getString(R.string.off)
        return try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            getString(R.string.system_default)
        }
    }

    /** The folder the Gallery screensaver shows instead of paintings, or null for paintings. */
    private fun photoScreensaver() = prefs.getString("ss_folder", null)?.takeIf { it != AERIAL_SCREENSAVER }

    internal fun aerialScreensaverOn() = galleryOn() && prefs.getString("ss_folder", null) == AERIAL_SCREENSAVER

    private fun pickScreensaver(focus: Int = 0) {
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

    private fun screensaverDelayName(): String {
        if (readDreamSetting("screensaver_enabled") == "0") return getString(R.string.never)
        val key = if (fireTv() && readDreamSetting("contextual_screen_off_timeout") != null)
            "contextual_screen_off_timeout" else Settings.System.SCREEN_OFF_TIMEOUT
        val ms = readDreamSetting(key)?.toLongOrNull() ?: return ""
        if (ms <= 0 || ms % 60_000 != 0L) return ""
        val minutes = (ms / 60_000).toInt()
        return resources.getQuantityString(R.plurals.screensaver_minutes, minutes, minutes)
    }

    private fun pickScreensaverDelay() {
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

    @Volatile private var downloading = false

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

    private fun testScreensaver() {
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

    @Volatile private var checking = false
    @Volatile private var updating = false

    private fun myVersion() = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()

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

    private fun showBackup() {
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
    private fun showUpdates() {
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
    private fun notesUnseen(): Boolean {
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

    private val weatherTick = object : Runnable {
        override fun run() {
            refreshWeather()
            ui.postDelayed(this, 30 * 60_000L)
        }
    }

    private fun refreshWeather() {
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

    // An IP's location is wherever the provider routes it, sometimes a whole region off (Rome showing as
    // Sicily), so you can pick the city instead. Open-Meteo's geocoding, also free and keyless.

    /** A one-line text box for the top of a settings page, inside its own holder; [done] gets the trimmed text. */
    internal fun textField(text: String, hint: String, flags: Int, ime: Int, done: (String) -> Unit): EditText {
        val field = EditText(this).apply {
            id = View.generateViewId()
            setText(text)
            setSelection(text.length)
            this.hint = hint
            textSize = 14f
            setTextColor(fg)
            setHintTextColor(Color.argb(120, Color.red(fg), Color.green(fg), Color.blue(fg)))
            isSingleLine = true
            inputType = if (flags and InputType.TYPE_MASK_CLASS == 0) InputType.TYPE_CLASS_TEXT or flags else flags
            imeOptions = ime
            setPadding(dp(14), 0, dp(14), 0)
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setStroke(dp(1), Color.argb(80, Color.red(fg), Color.green(fg), Color.blue(fg)))
            }
            setOnEditorActionListener { v, _, _ -> done(v.text.toString().trim()); true }
        }
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, 0)
            addView(field, LinearLayout.LayoutParams(MATCH_PARENT, dp(44)))
        }
        return field
    }

    private class City(val name: String, val where: String, val lat: Float, val lon: Float)

    /** Automatic first, then the search box; a search lists what it found under them. */
    private fun pickCity(query: String = "", found: List<City>? = null, status: String = "") {
        val field = textField(query, getString(R.string.city_hint), InputType.TYPE_TEXT_FLAG_CAP_WORDS, EditorInfo.IME_ACTION_SEARCH) { searchCity(it) }
        val top = (field.parent as LinearLayout).apply {
            if (status.isNotEmpty()) addView(label(status, 12f).apply { alpha = 0.6f; setPadding(dp(14), dp(8), 0, 0) })
        }
        val rows = listOf(page(getString(R.string.automatic_ip), if (manualCity(prefs)) "" else CHOSEN) {
            prefs.edit().remove("geo_manual").remove("geo_time").remove("wx_time").apply()
            refreshWeather()
            renderSettings(R.string.weather_location)
        }) + found.orEmpty().map { c ->
            page(c.name, c.where) {
                prefs.edit().putBoolean("geo_manual", true).putString("geo_city", c.name)
                    .putFloat("geo_lat", c.lat).putFloat("geo_lon", c.lon).remove("wx_time").apply()
                CueWeather.start(this)
                isl.show()
                refreshWeather()
                renderSettings(R.string.weather_location)
            }
        }
        showPage(getString(R.string.weather_location), rows, if (found.isNullOrEmpty()) 0 else 1, top = top) { renderSettings(R.string.weather_location) }
        // showPage pins Up on the first row to itself; here Up goes to the search box.
        settingsList.getChildAt(1).nextFocusUpId = field.id
        if (found.isNullOrEmpty()) field.requestFocus()
        // Results in: put the keyboard away, it would cover them.
        else getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(field.windowToken, 0)
    }

    private fun searchCity(query: String) {
        if (query.isEmpty()) return
        pickCity(query, status = getString(R.string.searching))
        io.execute {
            val found = try {
                val r = getJson("https://geocoding-api.open-meteo.com/v1/search?count=8&format=json" +
                    "&language=${java.util.Locale.getDefault().language}&name=${URLEncoder.encode(query, "UTF-8")}")
                val list = r.optJSONArray("results")
                (0 until (list?.length() ?: 0)).map { i ->
                    val c = list!!.getJSONObject(i)
                    City(c.getString("name"), listOf(c.optString("admin1"), c.optString("country")).filter { it.isNotEmpty() }.joinToString(", "),
                        c.getDouble("latitude").toFloat(), c.getDouble("longitude").toFloat())
                }
            } catch (e: Exception) {
                null
            }
            ui.post {
                if (isDestroyed) return@post
                // Only if the page is still open: Back may have left it while the search ran.
                if (settingsScrim.visibility != View.VISIBLE || findViewById<TextView>(R.id.settingsTitle).text.toString() != getString(R.string.weather_location)) return@post
                when {
                    found == null -> pickCity(query, status = getString(R.string.search_failed))
                    found.isEmpty() -> pickCity(query, status = getString(R.string.no_places, query))
                    else -> pickCity(query, found)
                }
            }
        }
    }

    private fun showWeather() {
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

    private fun getJson(url: String) = JSONObject(openStream(url).use { it.readBytes().decodeToString() })

    // ---------- continue watching (Android TV Watch Next) ----------

    private fun pickWatchSources() {
        val sources = watchSources()
        if (sources.isEmpty()) {
            toast(getString(R.string.no_cw_apps))
            return
        }
        toggles(getString(R.string.cw_apps), sources.map { it.label to it.pkg }, "cw_off", getString(R.string.on), getString(R.string.off)) {
            watchKey = null
            refreshWatchNext()
            renderSettings(R.string.cw_apps)
        }
    }

    private fun pickRowName() {
        val field = textField(prefs.getString("row_name", null).orEmpty(), watchData.autoRowName ?: getString(R.string.continue_watching),
            InputType.TYPE_TEXT_FLAG_CAP_WORDS, EditorInfo.IME_ACTION_DONE) { name ->
            prefs.edit().putString("row_name", name).apply()
            showTitle()
            renderSettings(R.string.row_name)
        }
        val auto = page(getString(R.string.automatic), if (prefs.getString("row_name", null).isNullOrEmpty()) CHOSEN else "") {
            prefs.edit().remove("row_name").apply()
            showTitle()
            renderSettings(R.string.row_name)
        }
        // Opens on Automatic, so the keyboard only comes up when you go Up to the box to type.
        showPage(getString(R.string.row_name), listOf(auto), top = field.parent as View) { renderSettings(R.string.row_name) }
        settingsList.getChildAt(1).nextFocusUpId = field.id
    }

    /** Pick what fills the bottom row: Android TV Watch Next and any app channel on this TV now ("Plex · On Deck"). */
    private fun pickChannels() {
        val channels = watchData.appChannels().distinctBy { (_, p, n) -> channelKey(p, n) }
        val label = apps.associate { it.pkg to it.label }
        fun app(p: String) = appName(packageManager, label, p) ?: p
        val items = listOf(getString(R.string.watch_next) to WATCH_NEXT) +
            channels.map { (_, p, n) -> (if (n == app(p)) n else "${app(p)} · $n") to channelKey(p, n) }.sortedBy { it.first.lowercase() }
        val startsOff = channels.filter { (_, p, n) -> !channelOn(n, channelKey(p, n), emptySet()) }.map { (_, p, n) -> channelKey(p, n) }.toSet()
        toggles(getString(R.string.cw_channels), items, "ch_flip", getString(R.string.on), getString(R.string.off), startsOff = startsOff) {
            watchKey = null
            refreshWatchNext()
            renderSettings(R.string.cw_channels)
        }
    }

    /**
     * The Rows page: one line for each way to group the shows, to select (not a value to step through). The picked one has a
     * tick, and the help line under the list says what it does and which keys to press.
     */
    internal fun pickCardsRows(focusAt: Int = CARDS_ROWS.keys.indexOf(cardsMode())) {
        val current = cardsMode()
        val help = mapOf(ShowRows.MIXED to R.string.help_cards_mixed, ShowRows.BY_TITLE to R.string.help_cards_title, ShowRows.PER_CHANNEL to R.string.help_cards_each)
        val rows = CARDS_ROWS.map { (mode, name) ->
            page(getString(name), if (mode == current) CHOSEN else "") {
                prefs.edit().putString("cards_rows", mode).apply()
                watchKey = null
                refreshWatchNext()
                pickCardsRows()
            }
        }
        // Split by source with one source only, the row looks like Mixed: say so, or the choice seems to do nothing.
        val note = getString(R.string.cards_rows_note) + if (current != ShowRows.MIXED && cardSources.size == 1) " " + getString(R.string.cards_rows_one) else ""
        showPage(getString(R.string.cards_rows), rows, focusAt, styles = CARDS_ROWS.keys.map { RowStyle(help = getString(help.getValue(it))) },
            top = label(note, 15f).apply {
                maxLines = 5
                setPadding(dp(14), dp(4), dp(14), dp(10))
            }) {
            renderSettings(R.string.cards_rows)
        }
        cardsPage = true // the sources are known a moment after a choice: the note is drawn again then (see showWatchNext)
        pageExit = { cardsPage = false }
    }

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

package dev.plume

import dev.plume.update.whatsNewCard
import dev.plume.update.checkUpdate
import dev.plume.update.notesUnseen
import dev.plume.update.updateBadge
import dev.plume.update.installStatus
import dev.plume.update.installerClosed
import dev.plume.screensaver.downloadPaintings
import dev.plume.screensaver.galleryOn
import dev.plume.screensaver.photoScreensaver
import dev.plume.screensaver.aerialScreensaverOn
import dev.plume.setup.ensureHomeService
import dev.plume.setup.fakeSetup
import dev.plume.setup.homeSetUp
import dev.plume.setup.startHomeSetup
import dev.plume.setup.afterHomeRole
import dev.plume.setup.homeSetupResumed
import dev.plume.setup.donePopup
import dev.plume.setup.homePopup
import dev.plume.home.AppRow
import dev.plume.home.HomeBuilder
import dev.plume.home.HomeLayout
import dev.plume.home.Luminance
import dev.plume.home.ICONS
import dev.plume.home.Parts
import dev.plume.home.PictureCache
import dev.plume.home.TopRow
import dev.plume.home.WatchRow
import dev.plume.home.applyTheme
import dev.plume.home.followMode
import dev.plume.home.wantDark
import dev.plume.home.fireHold
import dev.plume.home.runAction
import dev.plume.home.PART_GROUP
import dev.plume.home.cardKey
import dev.plume.home.homeFallback
import dev.plume.home.homeFocusable
import dev.plume.home.homeNav
import dev.plume.home.focusKey
import dev.plume.home.focusRef
import dev.plume.home.startView
import dev.plume.home.homeViewFor
import dev.plume.home.restoreAppScroll
import dev.plume.home.restoreCardScroll
import dev.plume.home.restoreHomeRef
import dev.plume.theme.Act
import dev.plume.theme.Action
import dev.plume.theme.Pack
import dev.plume.theme.ThemeAssets
import dev.plume.theme.Prop
import dev.plume.theme.CLASSIC_PACK
import dev.plume.theme.THEME_CRASH
import dev.plume.theme.THEME_FAILS
import dev.plume.theme.themeCrashFor
import dev.plume.theme.THEME_PACK
import dev.plume.theme.THEME_RELEASE
import dev.plume.theme.ThemeLoad
import dev.plume.theme.Vocab
import dev.plume.theme.themeGuard
import dev.plume.ui.openStream
import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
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
import android.util.LruCache
import android.view.Gravity
import android.view.KeyEvent
import android.view.SoundEffectConstants
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.Toast
import android.view.SurfaceView
import dev.plume.allapps.AllApps
import dev.plume.allapps.RecentApps
import dev.plume.allapps.RecentWindows
import dev.plume.cue.CueOverlay
import dev.plume.cue.CueView
import dev.plume.home.IconPacks
import dev.plume.home.ShowRows
import dev.plume.remote.Remap
import dev.plume.ui.CLEAR
import dev.plume.ui.CrossfadeLabel
import dev.plume.ui.FROSTED
import dev.plume.ui.GlassDrawable
import dev.plume.ui.GlassLayer
import dev.plume.ui.GlassSpec
import dev.plume.home.value
import dev.plume.ui.Look
import dev.plume.ui.OptionArt
import dev.plume.ui.glassKey
import dev.plume.ui.label
import dev.plume.ui.lookOf
import dev.plume.ui.glassScreen
import dev.plume.ui.glassSharp
import dev.plume.wallpaper.Bing
import dev.plume.wallpaper.PackPhoto
import dev.plume.wallpaper.PhotoWallpaperSurface
import dev.plume.wallpaper.ShowsWall
import dev.plume.wallpaper.UploadServer
import dev.plume.wallpaper.VIDEO_SHUFFLE
import dev.plume.wallpaper.VideoWallpaper
import dev.plume.wallpaper.prepareVideoScene
import dev.plume.wallpaper.BehindStack
import dev.plume.wallpaper.Cover
import dev.plume.wallpaper.Frost
import dev.plume.wallpaper.shuffleCatalogFiles
import dev.plume.wallpaper.videoScenes
import dev.plume.wallpaper.wallpaperDir
import dev.plume.wallpaper.wallpaperAfterAuroraRemoval
import java.io.File
import dev.plume.home.BAKED_BUDGET
import dev.plume.home.BakedCache
import dev.plume.home.ICON_STYLE_KEYS
import dev.plume.home.App
import dev.plume.home.fitInk
import dev.plume.home.iconShadow
import dev.plume.home.paintTopIcon
import dev.plume.home.solidBar
import dev.plume.home.ink
import dev.plume.home.networkIcon
import dev.plume.home.showsFocus
import dev.plume.home.weatherNow
import dev.plume.home.style
import dev.plume.home.tile
import dev.plume.home.Watch
import dev.plume.home.fetchWeather
import dev.plume.home.hdmiInputs
import dev.plume.home.changesAppList
import dev.plume.home.addKnownApps
import dev.plume.home.autoAddApps
import dev.plume.home.hideNewApps
import dev.plume.home.hasLauncherEntry
import dev.plume.home.loadApps
import dev.plume.home.CardSource
import dev.plume.home.Prog
import dev.plume.ui.dp
import dev.plume.wallpaper.PHOTOS
import java.lang.ref.WeakReference
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONObject
import dev.plume.wallpaper.packDir
import dev.plume.wallpaper.glassLook
import dev.plume.wallpaper.RetainedWallpaper
import dev.plume.wallpaper.loadWallpaper
import dev.plume.wallpaper.glassActive
import dev.plume.wallpaper.currentWallpaper
import dev.plume.wallpaper.updateFeatured
import dev.plume.wallpaper.applyGlass
import dev.plume.wallpaper.returnTo
import dev.plume.wallpaper.glassSurface
import dev.plume.wallpaper.finishPhotoPreview
import dev.plume.wallpaper.fromMediaStore
import dev.plume.wallpaper.PhotoPreview
import dev.plume.wallpaper.photoEvery
import dev.plume.wallpaper.photoAtKey
import dev.plume.wallpaper.refreshShows
import dev.plume.wallpaper.nextPhoto
import dev.plume.wallpaper.showPhotoPreview
import dev.plume.wallpaper.endWallPreview
import dev.plume.settings.WideHome
import dev.plume.settings.keepFocusStates
import dev.plume.settings.unlock
import dev.plume.settings.themeLocale
import dev.plume.settings.themeSettings
import dev.plume.settings.sharedSettings
import dev.plume.settings.readTheme
import dev.plume.settings.openLauncherSettings
import dev.plume.cue.overlayOn
import dev.plume.settings.renderSettings
import dev.plume.settings.closeLauncherSettings
import dev.plume.settings.restoreSettingsFocus
import dev.plume.cue.cancelCueAdb
import dev.plume.settings.showPage
import dev.plume.settings.page
import dev.plume.home.updateIconPackSetting

class MainActivity : Activity() {

    private var cueView: CueView? = null
    internal val isl get() = cueView ?: CueView(this).also { cueView = it }
    private var homeLayout: HomeLayout? = null
    private inner class FailsDrawListener(private val decor: View) : ViewTreeObserver.OnDrawListener {
        var drawn = false
            private set
        override fun onDraw() {
            if (drawn) return
            drawn = true
            // onDraw fires before the tree draws, so the clear must not run here: a first-frame
            // onDraw throw would already have lost the count. The post runs after this
            // traversal's draw completes; if draw throws, the process dies before it runs.
            decor.post {
                if (failsDrawListener !== this) return@post
                // Not after a crash: the handler may have written a limit that must stay.
                if (!ThemeCrashGuard.crashed) {
                    prefs.edit().putInt(THEME_FAILS, 0).apply()
                    themeAssets.shown(homePack.id)
                }
                failsDrawListener = null
                decor.viewTreeObserver.removeOnDrawListener(this)
            }
        }
        fun cancel() = decor.viewTreeObserver.removeOnDrawListener(this)
    }
    private var failsDrawListener: FailsDrawListener? = null
    /** The Home tree, resolved once for each Home: a theme may place only some of its views (see [HomeLayout]). */
    internal val layout get() = homeLayout ?: HomeLayout(this).also { homeLayout = it }
    internal val prefs by lazy { getSharedPreferences("home", MODE_PRIVATE) }
    internal val watchData by lazy { Watch(applicationContext, prefs) }
    /** The single entry point for theme files, pictures and previews, bundled and installed. */
    internal val themeAssets by lazy { ThemeAssets(applicationContext) }
    internal lateinit var homePack: Pack
    /** Plume's values used when [homePack] was last read; refresh parses only when one of its `from` values changes. */
    internal var sharedUsed: Map<String, String> = emptyMap()
    /** The Themes page was asked for and its list is being read. */
    internal var readingThemes = false
    /** The theme's own parts; null unless the pack has some (Classic, Rail, Reel and Wall never do). */
    internal var parts: Parts? = null
        private set
    /** The small Home beside the settings; null unless the theme's settings are wide. */
    internal var wide: WideHome? = null
        private set
    /** The theme's `start` still has to get the first focus: until it does, or a key is pressed. */
    internal var startWaits = false
    internal val io = Executors.newSingleThreadExecutor()
    /** Small wallpaper pictures for the settings grids, by choice and size; 8 MB holds every built-in twice over. */
    internal val thumbCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    // Posters get their own threads: one slow image server must not hold up the rest (or the row data).
    internal val posterIo = Executors.newFixedThreadPool(3)
    internal val ui = Handler(Looper.getMainLooper())
    /** One bounded cache for theme pictures, posters and Cue art; views still own what they show. */
    internal val pictures by lazy { PictureCache(getSystemService(android.app.ActivityManager::class.java).memoryClass) }

    // Kept across activity rebuilds (theme switch), so the new home screen shows its apps at once.
    internal var apps = APPS ?: emptyList()
    internal var sources = SOURCES ?: emptyList() // HDMI ports and the devices on them: the Sources list, not the apps
    internal var cvteSourcePanel = CVTE_SOURCE_PANEL
    internal var appsDirty = APPS == null
    internal var appGeneration = 0
    internal var appsApplied = 0 // the appGeneration whose load was last shown: they differ while a load is in flight
    private var pendingPack: String? = null // chosen pack not yet applied; null also means the user chose Default
    private var hasPendingPack = false // distinguishes "user chose Default" from no pending selection
    internal var iconPack: IconPacks.Pack? = null
    private var iconPackStamp = ""
    internal var holdFired = false
    /** The applied style's values; every Home view reads them (see [Look], [lookOf]). Light with no glass until the first apply. */
    internal var look = lookOf(false)

    /** One more each time [look] takes a different value: every baked bitmap's key carries it. */
    internal var lookRev = 0
    internal val dark get() = look.dark
    internal val fg get() = look.fg
    internal val ground get() = look.ground

    internal lateinit var homeApps: AppRow
    internal lateinit var homeTop: TopRow
    internal lateinit var homeCards: WatchRow

    /** The theme's parts changed: another list may replace the card title, and another cover the wallpaper. */
    internal fun followCards() {
        if (!::homeCards.isInitialized) return
        homeCards.refreshTitle()
        homeCards.followCover()
    }
    internal lateinit var allApps: View
    internal lateinit var glass: GlassLayer // paints the blurred wallpaper under glass tiles
    internal fun glassReady() = ::glass.isInitialized // false until the screen is built
    internal lateinit var videoWallpaper: VideoWallpaper

    @Volatile internal var resumed = false
    private var ready = false // false while the user is still locked: no prefs, files or cache yet
    private var recreating = false
    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = rebuildWhenUnlocked()
    }
    private val refreshIfDirty = Runnable { if (appsDirty && !homeApps.editing) refreshApps() } // not while a tile is being moved: onResume catches up

    private val rowFocus = ViewTreeObserver.OnGlobalFocusChangeListener { was, now ->
        if (now === isl.cue) focusRef(was)?.let { isl.cueFrom = it }
        val out = ShowRows.slidesIn(homeCards.rowShow(), onCard = now?.getTag(R.id.watchRow) is Prog, onTitle = now != null && now === homeCards.title)
        if (out != homeCards.rowOut) { homeCards.rowOut = out; homeCards.placeRow(animate = true) }
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val pkg = i.data?.schemeSpecificPart
            val known = apps.any { it.pkg == pkg } || pkg == prefs.getString("icon_pack", null)
            val loading = appsApplied != appGeneration
            if (!changesAppList(i.action, pkg, known, loading) { hasLauncherEntry(packageManager, pkg!!) }) return
            appGeneration++ // discard work that started before this package changed
            i.data?.schemeSpecificPart?.let { GLYPHS.remove(it); ACCENTS.remove(it); FLAT_ICONS.remove(it); FLAT_ICONS.remove("$it own") } // an update may bring a new icon
            reloadSoon()
        }
    }

    /** The list is out of date. Hidden, onResume reloads it; in front, one reload follows a burst of events. */
    internal fun reloadSoon() {
        appsDirty = true
        // The system can tell us after we are back in front, for example after an uninstall: onResume has run already.
        if (resumed) {
            ui.removeCallbacks(refreshIfDirty)
            ui.postDelayed(refreshIfDirty, 300L)
        }
    }

    private val net = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(n: Network, caps: NetworkCapabilities) {
            ui.post {
                if (isDestroyed) return@post
                showNet(caps)
                // Online again (e.g. Wi-Fi coming up after boot): fetch any posters that failed meanwhile.
                if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) homeCards.retryPosters()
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

    /** The shown wallpaper, handed to the next screen across a recreate so its first frame is not bare ground. */
    override fun onRetainNonConfigurationInstance(): Any? = retainedWallpaper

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
        // Focus and scroll saved across a recreate (§2.6): strings and ints only, applied once attached.
        readPlace(state)
        // Crash guard (§4.8): a non-Classic pack counts this start synchronously, so dying during the
        // build leaves the count behind; two such deaths store Classic. Classic itself is never counted.
        val chosen = prefs.getString(THEME_PACK, null)
        val lastRelease = prefs.getString(THEME_RELEASE, null)
        var guard = themeGuard(chosen, prefs.getInt(THEME_FAILS, 0))
        // The count of an installed theme is about one release: another one starts at zero, and an older one is used before Classic.
        if (chosen != null && guard.fails != null) releaseOf(chosen)?.let {
            if (it != lastRelease || guard.fellBack && themeAssets.fallBack(chosen, themeVocab())) guard = themeGuard(chosen, 0)
        }
        if (guard.fellBack) {
            prefs.edit().putString(THEME_PACK, CLASSIC_PACK).putInt(THEME_FAILS, 0).remove(THEME_CRASH).commit()
            toast(getString(R.string.theme_pack_fallback), long = true, system = true)
        } else if (guard.fails != null) {
            countStart(guard.pack, guard.fails)
        }
        dropStaleCrash()
        ThemeCrashGuard.install(this)
        // A rejected selected pack falls back to Classic once, prefs untouched; Classic itself failing
        // is a release bug caught by tests, surfaced here instead of building a broken Home.
        val load = loadHome(guard.pack)
        if (load.reason != null) {
            android.util.Log.e("PlumeTheme", load.reason)
            // System toast: the pill path resolves the lazy HomeLayout, which would cache nulls for
            // the not-yet-inserted built Home.
            if (themeAssets.bundled(guard.pack)) toast(load.reason, long = true, system = true)
            else { // not on this TV, for example after a restored backup: the choice and the settings stay, and the user is told once
                if (lastRelease != "${guard.pack}/") toast(getString(R.string.theme_files_missing), long = true, system = true)
                prefs.edit().putString(THEME_RELEASE, "${guard.pack}/").apply()
            }
        }
        homePack = checkNotNull(load.theme) { load.reason.orEmpty() }
        ThemeCrashGuard.running = homePack.id
        // A pack that parses but throws while building is built again in this same onCreate, from its older release or as Classic;
        // the stored id is kept and the fail count clears at the first frame. Classic throwing propagates.
        val builtHome = buildHome()
        ThemeCrashGuard.running = homePack.id // Classic when it stood in for a pack that failed to build
        // No saved view state crosses layouts (§2.6): the same id is a horizontal scroller in one pack
        // and a vertical one in another, and Android's restore would cast and throw. Focus/scroll are ours.
        builtHome.setSaveFromParentEnabled(false)
        // Via findViewById, not layout.root: resolving HomeLayout first would cache nulls for the built tree.
        findViewById<ViewGroup>(R.id.root)?.addView(builtHome, 3,
            FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        // First frame drawn: this start survived its build, so the guard count resets. A draw listener,
        // not a post: a post runs before measure/layout/draw, so a first-frame throw there must still count.
        if (guard.fails != null) {
            clearFailsAtFirstFrame()
        }
        glass = GlassLayer(this) { showsFocus(it) || it.isActivated } // activated: a glass shape in a focused theme control
        layout.root?.addView(glass, 3, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        videoWallpaper = VideoWallpaper(findViewById<SurfaceView>(R.id.videoWallpaper),
            { layout.wallpaper?.alpha = 0f },
            {
                layout.wallpaper?.alpha = 1f
                if (resumed) {
                    val empty = currentWallpaper() == VIDEO_SHUFFLE &&
                        wallpaperDir()?.let { shuffleCatalogFiles(videoScenes(this), it) }.isNullOrEmpty()
                    toast(getString(if (empty) R.string.video_shuffle_empty else R.string.video_cannot_play), long = true)
                }
            },
            { file, done -> prepareVideoScene(file, done) })
        setUpRows()
        if (homePack.wideSettings) wide = WideHome(this)
        startWaits = homePack.start != null && pendingHomeRef == null
        allApps = layout.allApps ?: findViewById(R.id.allApps)
        // A new install starts with the light theme and Frosted glass.
        val info = packageManager.getPackageInfo(packageName, 0)
        if (info.firstInstallTime == info.lastUpdateTime && !prefs.contains("wp_light") && !prefs.contains("wp_dark"))
            prefs.edit().putString("theme", "light").putString("glass_style", glassKey(FROSTED)).apply()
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
        homeTop.applyTopBar()
        applyTheme()
        homeCards.setUpTitle() // after the theme: the pill is styled with the theme's card colours
        glassShown = look to null // the tiles are built for this look; only the blur is still to come
        retainedWallpaper = lastNonConfigurationInstance as? RetainedWallpaper
        loadWallpaper()
        // "Show row: On Down": the row slides in while one of its cards has focus, however focus got there.
        window.decorView.viewTreeObserver.addOnGlobalFocusChangeListener(rowFocus)
        wireRows()
        if (allAppsIntent(intent) || intent.getBooleanExtra(Remap.OPEN_RECENT_APPS, false) || fakeSetup(intent)) {
            // An explicit drawer request takes priority over setup and update cards.
        } else if (prefs.getBoolean("reopen_settings", false)) {
            val at = prefs.getInt("reopen_settings_at", R.string.theme)
            prefs.edit().remove("reopen_settings").remove("reopen_settings_at").apply()
            ui.post { openLauncherSettings(at) }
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

    /** The rows over the Home that is in the tree now, and what follows their scrolling. */
    private fun setUpRows() {
        for (v in listOfNotNull(layout.appScroll, layout.watchScroll, layout.allApps)) v.setOnScrollChangeListener { _, _, _, _, _ -> glass.kick(150) }
        homeApps = AppRow(this, layout.appRow, layout.appScroll)
        homeCards = WatchRow(this, layout.watchRow, layout.watchTitle, layout.watchScroll)
        homeTop = TopRow(this, layout.topBar, layout.topIcons)
    }

    /** What the views of this Home do. */
    private fun wireRows() {
        homeCards.scroll?.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (top != oldTop || bottom != oldBottom) homeCards.placeRow(animate = false) // the drop is measured from the layout
        }

        // Top bar: network, All apps, Android settings, launcher settings. Round, lit on focus.
        for ((id, action) in listOf<Pair<Int, (View) -> Unit>>(
            R.id.wifi to { runAction(Action(Act.NETWORK), it) },
            R.id.sourcesButton to { runAction(Action(Act.INPUTS), it) },
            R.id.allAppsButton to { runAction(Action(Act.ALL_APPS), it) },
            R.id.systemSettings to { runAction(Action(Act.TV_SETTINGS), it) },
            R.id.launcherSettings to { runAction(Action(Act.PLUME_SETTINGS), it) },
            R.id.powerButton to { homeTop.powerDialog() },
            R.id.timerButton to { runAction(Action(Act.TIMER), it) },
            R.id.recentsButton to { runAction(Action(Act.RECENTS), it) },
            R.id.screensaverButton to { runAction(Action(Act.SCREENSAVER), it) },
        )) layout.topIcons[id]?.apply {
            setColorFilter(fg)
            val ring = GradientDrawable().apply { shape = GradientDrawable.OVAL }
            // Lit, the icon sits on its ring, so it takes the theme colour; otherwise it's on the wallpaper (see fitInk).
            // Under the ring, the icon's shadow (see iconShadow); empty until fitInk.
            background = LayerDrawable(arrayOf(ColorDrawable(Color.TRANSPARENT), ring))
            setOnFocusChangeListener { v, _ ->
                val focused = showsFocus(v)
                if (focused) homeTop.last = v
                (background as LayerDrawable).getDrawable(0).alpha = if (focused) 0 else 255 // on its disc it needs none
                // With glass a lit icon sits on a glass disc: the frost, its light and the wallpaper's tint.
                val disc = glassActive() && !solidBar()
                if (focused && disc) glass.add(v, v.width / 2f) else glass.remove(v)
                if (disc) glass.kick(260) // the disc grows with the icon
                paintTopIcon(this)
                val grown = if (!focused) 1f else if (solidBar()) 1.22f else 1.15f // a solid disc has no light around it
                animate().scaleX(grown).scaleY(grown)
                    .setDuration(160).setInterpolator(DECELERATE).start()
            }
            setOnClickListener { action(it) }
            setOnLongClickListener { if (!holdFired) fireHold(this); true } // hold OK: edit the bar
        }
        layout.vpnIndicator?.apply {
            background = LayerDrawable(arrayOf(ColorDrawable(Color.TRANSPARENT)))
            setColorFilter(fg)
        }
        isl.setUp()
    }

    /** What [THEME_RELEASE] says for the release of [id] in use; null for a theme in the APK or without files. */
    private fun releaseOf(id: String) = themeAssets.release(id)?.let { "$id/${it.name}" }

    /** Commits that theme [id] is about to build. When it is another release than at the last start, a crash of that one no longer counts. */
    private fun countStart(id: String, fails: Int) {
        val release = releaseOf(id)
        prefs.edit().apply {
            putInt(THEME_FAILS, fails)
            if (release != null && release != prefs.getString(THEME_RELEASE, null)) putString(THEME_RELEASE, release).remove(THEME_CRASH)
        }.commit()
    }

    /** Crashes after the first frame: a record of another pack than the chosen one is stale. */
    private fun dropStaleCrash() {
        val crash = prefs.getString(THEME_CRASH, null)
        if (themeCrashFor(crash, prefs.getString(THEME_PACK, null)) != crash) prefs.edit().remove(THEME_CRASH).apply()
    }

    /** The first frame that is drawn clears the crash guard's count: this theme can be shown. */
    private fun clearFailsAtFirstFrame() {
        val current = failsDrawListener
        if (current != null && !current.drawn) return
        current?.cancel()
        val listener = FailsDrawListener(window.decorView)
        failsDrawListener = listener
        window.decorView.viewTreeObserver.addOnDrawListener(listener)
    }

    /** Drops a first-frame count clear that belongs to the Home being replaced. */
    private fun cancelFailsAtFirstFrame() {
        failsDrawListener?.cancel()
        failsDrawListener = null
    }

    /** Focus and scroll of Home, for the Home that is built next: strings and ints only (§2.6). */
    private fun savePlace(outState: Bundle) {
        // In Settings, the view behind the panel is where focus returns; on Home it is the focused view.
        val from = if (settingsScrim.visibility == View.VISIBLE) panelFrom else currentFocus
        (parts?.panelFrom ?: allAppsFrom ?: focusRef(from))?.let { ref -> // a theme's panel is closed after a recreate
            outState.putString("home_ref_group", ref.group)
            outState.putString("home_ref_key", ref.key)
        }
        outState.putInt("app_scroll_x", layout.appScroll?.scrollX ?: 0)
        outState.putInt("app_scroll_y", layout.appScroll?.scrollY ?: 0)
        outState.putBoolean("app_scroll_saved", true)
        outState.putInt("card_scroll_x", layout.watchScroll?.scrollX ?: 0)
        outState.putInt("card_scroll_y", layout.watchScroll?.scrollY ?: 0)
        outState.putBoolean("card_scroll_saved", true)
        outState.putBoolean("apps_dirty", appsDirty) // events while Home was hidden still count after a recreate
    }

    /** What [savePlace] wrote. It is applied once the new Home is attached, see [restoreHomeRef]. */
    private fun readPlace(state: Bundle?) {
        pendingHomeRef = state?.getString("home_ref_group")?.let { group ->
            dev.plume.home.HomeRef(group, state.getString("home_ref_key").orEmpty())
        }
        if (state?.getBoolean("apps_dirty") == true) appsDirty = true
        pendingAppScrollX = state?.getInt("app_scroll_x", 0) ?: 0
        pendingAppScrollY = state?.getInt("app_scroll_y", 0) ?: 0
        pendingAppScroll = state?.getBoolean("app_scroll_saved", false) ?: false
        pendingCardScrollX = state?.getInt("card_scroll_x", 0) ?: 0
        pendingCardScrollY = state?.getInt("card_scroll_y", 0) ?: 0
        pendingCardScroll = state?.getBoolean("card_scroll_saved", false) ?: false
    }

    // ---------- a theme change in place ----------

    /** Where Home was when a change in place broke off: the new Activity goes on from there. */
    private var brokenPlace: Bundle? = null

    /**
     * Shows [next], the stored theme as it was just read with its settings. Only the Home tree is built again: the wallpaper,
     * the glass and the panels stay as they are. [reopenAt]: the settings row to come back to; null closes the settings. When
     * that does not work, a new Activity reads the stored choice, as at any start.
     */
    internal fun showPack(next: Pack, reopenAt: Int? = null) {
        sharedUsed = sharedSettings()
        if (wantDark() != dark) applyGlass(wantDark()) // an open settings page is closed or drawn again below
        if (swapHome(next, reopenAt)) return
        if (reopenAt != null) prefs.edit().putBoolean("reopen_settings", true).putInt("reopen_settings_at", reopenAt).commit()
        recreate()
    }

    /** Builds Home again with [next]; false when a new Activity has to do it. The new tree is built before the old one goes. */
    private fun swapHome(next: Pack, reopenAt: Int?): Boolean {
        val root = layout.root ?: return false
        val old = layout.content ?: return false
        if (!resumed || !root.isLaidOut || wantDark() != dark || allAppsOpen() || homeApps.editing || homeTop.editing) return false
        if (settingsScrim.visibility == View.VISIBLE && reopenAt == null) return false
        val sameTheme = next.id == homePack.id
        val pack = if (sameTheme) next.keepFocusStates { parts?.state(it) } else next
        ThemeCrashGuard.running = pack.id // a crash while the new theme builds belongs to the one just chosen
        // The crash guard of onCreate. The count starts again: this theme has drawn before, or the user just chose it.
        val fails = themeGuard(pack.id, 0).fails
        if (fails != null) countStart(pack.id, fails)
        val (own, home) = orNull(pack) {
            val own = if (pack.custom) Parts(this, pack) else null
            own to HomeBuilder.buildHome(this, pack, own)
        } ?: run {
            if (fails != null) prefs.edit().putInt(THEME_FAILS, 0).commit()
            return false
        }
        val place = Bundle().also(::savePlace)
        orNull(pack) {
            activeMenu?.dismiss()
            settingsScrim.visibility = View.GONE // out of the way of focus; it is back before the next frame
            parts?.stop()
            isl.stop()
            openedFrom = null
            val row = homeCards
            val at = root.indexOfChild(old)
            cancelContentMotion()
            root.removeView(old)
            glass.clearTiles()
            // The settings beside a small Home have their own places on the screen: they stay while the next theme has the same.
            if (pack.wideSettings != homePack.wideSettings || pack.floatSettings != homePack.floatSettings) {
                wide?.leave()
                wide = null
            }
            if (!sameTheme) {
                dropStaleCrash()
                pictures.clearPictures() // posters are kept by address alone, and another theme can show them bigger
            }
            homePack = pack
            allAppsScreen.syncSheet()
            parts = own
            homeLayout = null
            cueView = null
            home.setSaveFromParentEnabled(false)
            home.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS // focus comes when all is in its place
            root.addView(home, at, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            if (fails != null) clearFailsAtFirstFrame()
            setUpRows()
            if (pack.wideSettings && wide == null) wide = WideHome(this)
            readPlace(place)
            startWaits = pack.start != null && pendingHomeRef == null
            homeTop.applyTopBar()
            applyTheme()
            allAppsScreen.restyleSheet() // in the colours of the new look
            glassShown = glassShown?.let { look to it.second } // a theme does not change the glass itself, and the tiles are built for this look
            homeCards.setUpTitle()
            wireRows()
            isl.start()
            homeApps.renderApps()
            homeCards.takeOver(row)
            showNet(netCaps)
            showWeather()
            updateFeatured()
            parts?.start() // last: what it shows at first has nothing to move from
            layOutNow(root) // not at the next frame: scroll, focus and text colours need the sizes
            fitInk(fade = false)
            homeFocusable(true)
            restoreHomeRef()
            if (currentFocus == null) homeFallback(null)?.requestFocus()
            homeCards.refreshWatchNext()
            ui.post { updateBadge() }
            if (reopenAt != null) {
                openLauncherSettings(reopenAt) // over a Home that has focus, so closing goes back there
                wide?.refresh() // the small Home beside the panel is this new tree
            }
            Unit
        } ?: run {
            brokenPlace = place
            cancelFailsAtFirstFrame()
            if (fails != null) prefs.edit().putInt(THEME_FAILS, 0).commit() // the new Activity counts its own start
            return false
        }
        brokenPlace = null
        return true
    }

    /**
     * Measures and places everything in [root] now. A row can build its tiles again for the width it gets: Android notes such a
     * request from inside a pass and makes another one, so this does too.
     */
    private fun layOutNow(root: View) {
        fun askAgain(v: View) {
            if (v.visibility == View.GONE) return
            if (v.isLayoutRequested) v.requestLayout()
            if (v is ViewGroup) for (i in 0 until v.childCount) askAgain(v.getChildAt(i))
        }
        for (pass in 1..3) {
            root.measure(View.MeasureSpec.makeMeasureSpec(root.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(root.height, View.MeasureSpec.EXACTLY))
            root.layout(root.left, root.top, root.right, root.bottom)
            askAgain(root)
            if (!root.isLayoutRequested) return
        }
    }

    /** Null when [act] failed on the theme [pack]: onCreate then builds it again, or Classic. */
    private inline fun <T : Any> orNull(pack: Pack, act: () -> T): T? {
        val e = try { return act() } catch (e: Exception) { e } catch (e: StackOverflowError) { e }
        android.util.Log.e("PlumeTheme", "Theme \"${pack.id}\" did not change in place, starting again", e)
        return null
    }

    override fun onResume() {
        super.onResume()
        if (!ready) {
            if (getSystemService(UserManager::class.java).isUserUnlocked) rebuildWhenUnlocked()
            return
        }
        resumed = true
        notesCard?.let { if (!notesUnseen()) it.dismiss() } // closed on another Home screen (see whatsNewCard)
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
        if (videoPreview != null) {
            val preview = videoPreview
            val file = videoPreviewFile
            val owner = videoPreviewOwner
            if (preview != null && file != null && owner != null) useVideoDecoder(owner) {
                if (!resumed || videoPreview !== preview) { releaseVideoDecoder(owner); return@useVideoDecoder }
                preview.setVideoPath(file.path)
                preview.start()
            }
        } else if (currentWallpaper().startsWith("video:")) videoWallpaper.resume()
        returnKey = null // back by another way than Home: the next Home starts again at the first tile
        openedFrom?.get()?.let { tile ->
            ui.post {
                // A Continue watching card sits in a column of its own: the row is the one that holds the columns.
                val row = (if (tile.getTag(R.id.watchRow) is Prog) homeCards.host else tile.parent) as? ViewGroup
                if (tile.isAttachedToWindow && row != null) homeApps.settleRow(tile, row)
            }
        }
        openedFrom = null
        ensureHomeService()
        if (!recentAppsRequested) homeSetupResumed()
        followMode() // before settings open again: their rows take the new colours
        // Back from a screen that settings opened: settings again, on the same row (and the Home switch as it is now).
        val back = if (allAppsRequested) 0 else prefs.getInt("return_settings", 0)
        if (back != 0 && hidden) {
            prefs.edit().remove("return_settings").remove("return_dream").apply()
            if (settingsScrim.visibility == View.VISIBLE) renderSettings(back) else openLauncherSettings(back)
        }
        hidden = false
        parts?.start()
        // Only rebuild what changed, so focus stays where it was when returning from an app.
        if (appsDirty) refreshApps() else if (homeApps.host?.childCount == 0) homeApps.renderApps()
        restoreHomeRef() // a recreate's saved focus/scroll lands now the window is attached (cards follow in WatchRow)
        checkIconPack()
        homeCards.refreshWatchNext()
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
            prefs.edit().remove("return_settings").remove("return_dream").remove("reopen_settings").remove("reopen_settings_at").apply()
            if (homeApps.editing) homeApps.endEdit()
            homeTop.endTopEdit()
            if (settingsScrim.visibility == View.VISIBLE) closeLauncherSettings()
            if (recentAppsRequested || !allAppsOpen() || recents.isOpen) openAllApps(recentAppsRequested)
        }
    }

    /** Auto theme flips at sunrise and sunset (or 7:00 and 19:00) even while the home screen just sits there. */
    internal val themeTick = object : Runnable {
        override fun run() {
            if (hasWindowFocus()) followMode() // not under a dialog, which keeps its colours: a minute later then
            ui.postDelayed(this, 60_000L)
        }
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        if (code != MEDIA_REQUEST) return homeCards.refreshWatchNext()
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
            parts?.stop()
            isl.stop()
            CueOverlay.home(false)
            videoSceneLoad++
            videoWallpaper.pause()
            videoPreview?.stopPlayback()
            videoPreviewOwner?.let { releaseVideoDecoder(it) }
            layout.wallpaper?.alpha = 1f
            cancelContentMotion()
            if (allAppsOpen() && homePack.sheetApps && !recents.isOpen) findViewById<View>(R.id.content).visibility = View.INVISIBLE
            heldKey = null
            ui.removeCallbacks(refreshIfDirty)
            ui.removeCallbacks(weatherTick)
            ui.removeCallbacks(themeTick)
            ui.removeCallbacks(wallpaperTick)
            if (homeApps.editing) homeApps.endEdit()
            homeTop.endTopEdit() // Home or an app opened in the middle of an edit: a lifted icon goes back
        }
        super.onPause()
    }

    override fun onStop() {
        if (ready) {
            if (upload != null) closeLauncherSettings()
            hidden = true
            // An app opened from a theme's panel: Home comes back without it, on what the panel was opened from.
            if (parts?.closePanel() == true && returnKey != null) returnKey = focusKey(currentFocus)
            unlockedUntil = 0L // leaving the home screen locks it again (onPause would also fire for permission dialogs)
            Remap.learn = null // never keep swallowing keys for a page that's no longer on screen
            if (homeTest != 0) leftDuringTest = true
        }
        super.onStop()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        pictures.clearPictures()
        cover?.trim()
    }

    override fun onDestroy() {
        cueAdbDialog?.dismiss()
        cancelCueAdb()
        unregisterReceiver(unlockReceiver)
        if (ready) {
            videoSceneLoad++
            videoWallpaper.clear()
            videoPreview?.stopPlayback()
            videoPreviewOwner?.let { releaseVideoDecoder(it) }
            videoPreview = null
            videoPreviewFile = null
            videoPreviewOwner = null
            if (Bing.onChanged === bingChanged) Bing.onChanged = null
            // recreate() can keep the window, so a listener left on its observer holds this screen.
            window.decorView.viewTreeObserver.removeOnGlobalFocusChangeListener(rowFocus)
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

    // ---------- Home setup ----------
    // Popups that try each way of making Home land on Plume, stopping at the first that works: the default-home
    // role (skipped on Google TV and Fire TV, which ignore it), then the Home button service, then on Android 13+
    // App info's "Allow restricted settings" for sideloaded apps, then adb help for TVs that still grey it out.
    // Each way is checked by asking for a Home press: one that reaches us arrives as a Home intent; one that
    // doesn't sends us to the background.

    internal var setupDialog: Dialog? = null
    internal var notesCard: Dialog? = null
    internal var setupStep = 0 // 1 role dialog open, 2 Accessibility settings open, 3 App info open
    internal var homeTest = 0 // the way being checked (1 role, 2 service) while waiting for a Home press
    internal var leftDuringTest = false
    internal var previewAt = -1 // debug builds: which popup the preview is on, -1 when not previewing
    internal var restrictedTried = false // App info's "Allow restricted settings" already offered this round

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
        val back = returnKey // set when Plume started the app that Home leaves
        returnKey = null
        if (homeApps.editing) homeApps.endEdit()
        homeTop.endTopEdit()
        if (settingsScrim.visibility == View.VISIBLE) closeLauncherSettings()
        if (allAppsOpen()) closeAllApps()
        parts?.closePanel()
        // Home from an app goes back to the tile or card it was started from, wherever focus is now. If Plume did not start the app,
        // or the tile or card is gone, Home starts again at the first tile, or at the theme's `start`.
        val target = back?.let { homeViewFor(it) }
        val focus = homeFallback(target ?: startView() ?: homeApps.first())
        if (focus == null || focus !== target) homeCards.scroll?.scrollTo(0, 0) // not back on the card: cards start at the left
        focus?.requestFocus()
    }

    @Deprecated("Home screen: Back only closes overlays")
    override fun onBackPressed() {
        if (!ready) return
        when {
            photoPreview != null -> finishPhotoPreview(false)
            settingsScrim.visibility == View.VISIBLE -> pageBack?.invoke() ?: closeLauncherSettings()
            allAppsOpen() && recents.isOpen && homeApps.animationsOn() && ValueAnimator.areAnimatorsEnabled() ->
                recentWindows.leave { if (recents.isOpen) leaveRecentApps() }
            allAppsOpen() -> if (recents.isOpen) leaveRecentApps() else closeAllApps()
            parts?.closePanel() == true -> Unit
            isl.cue.isFocused -> isl.back()
        }
    }

    // ---------- theme ----------

    /** The value sets a pack may use, single-sourced from this activity's settings constants. */
    internal fun themeVocab() = Vocab(
        topBarKeys = TopRow.TOP_KEYS.values.toSet(), rowSizes = ROW_SIZES.keys, rowAligns = ROW_ALIGN.keys,
        clockSizes = CLOCK_SIZES.keys, clockFaces = CLOCK_STYLES.keys, cardsRows = CARDS_ROWS.keys,
        names = setOf("focus", "always", "never"), icons = ICONS.keys)

    /**
     * The theme [id] by the fallback order: stored settings with Plume's values, start settings with Plume's values, start
     * settings with the `from` defaults; then its older release, then Classic. Settings are kept when Plume's values made
     * the combination fail, and cleared for a theme in the APK only when they fail with the defaults too.
     */
    internal fun loadHome(id: String, shared: Map<String, String> = sharedSettings()): ThemeLoad {
        sharedUsed = shared
        val read = readTheme(id, themeSettings(prefs.all, id), shared)
        read.pack?.let { return ThemeLoad(it, id) }
        if (olderRelease(id, read.reason)) return loadHome(id)
        val classic = readTheme(CLASSIC_PACK, themeSettings(prefs.all, CLASSIC_PACK), shared)
        return ThemeLoad(classic.pack, CLASSIC_PACK, if (classic.pack != null) read.reason else "${read.reason}; classic: ${classic.reason}")
    }

    /** True when an older release of the installed theme [id] takes over from the one that failed; it is counted as a new start. */
    private fun olderRelease(id: String, reason: String?): Boolean {
        val failed = releaseOf(id)
        if (!themeAssets.fallBack(id, themeVocab())) return false
        android.util.Log.e("PlumeTheme", "$failed failed, using ${releaseOf(id)}: $reason")
        countStart(id, 1)
        return true
    }

    /**
     * Builds [homePack]. An installed theme that throws gives way to its older release, then to its own [startValues], or a setting
     * that cannot be reached from Classic would keep the user out. Then Classic.
     */
    private fun buildHome(startValues: Boolean = false): ViewGroup {
        val e = try {
            parts = if (homePack.custom) Parts(this, homePack) else null
            return HomeBuilder.buildHome(this, homePack, parts)
        } catch (e: Exception) { e } catch (e: StackOverflowError) { e }
        val id = homePack.id
        if (olderRelease(id, e.toString())) {
            homePack = checkNotNull(loadHome(id).theme)
            return buildHome()
        }
        if (!startValues && !themeAssets.bundled(id) && themeSettings(prefs.all, id).isNotEmpty()) {
            android.util.Log.e("PlumeTheme", "Settings of \"$id\" ignored", e)
            homePack = checkNotNull(readTheme(id, emptyMap(), sharedSettings()).pack)
            return buildHome(startValues = true)
        }
        return buildClassicHome(e)
    }

    /** Builds Classic after the chosen pack threw while building (§4.8); a Classic failure itself propagates. */
    private fun buildClassicHome(e: Throwable): ViewGroup {
        if (homePack.id == CLASSIC_PACK) throw e
        android.util.Log.e("PlumeTheme", "Theme \"${homePack.id}\" failed to build, using Classic", e)
        toast(getString(R.string.theme_pack_fallback), long = true, system = true)
        homePack = checkNotNull(readTheme(CLASSIC_PACK, emptyMap(), sharedSettings()).pack)
        parts = null
        return HomeBuilder.buildHome(this, homePack)
    }

    override fun onPostCreate(state: Bundle?) {
        super.onPostCreate(state)
        if (!ready || pendingHomeRef == null) return
        // Tiles before focus lands on one; the focus itself is applied in onResume, once attached.
        if (homeApps.host?.childCount == 0) homeApps.renderApps()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && ready) {
            restoreHomeRef() // attached at last: a pending ref can land now
            restoreSettingsFocus()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (!ready || !::homeApps.isInitialized) return
        brokenPlace?.let { outState.putAll(it) } ?: savePlace(outState)
    }

    // ---------- text over the wallpaper ----------
    // The wallpaper can be any photo, so the theme's text colour can vanish into it. A tiny copy of the wallpaper is
    // kept, and the clock block and the Continue watching text each take white or near-black, whichever stands out
    // more from the pixels right behind them. Plain wallpapers keep the theme's colour.

    // While a cover stands in for the wallpaper these give the cover's; what is set stays the wallpaper's own, for after it.
    internal var wpThumb: Bitmap? = null
        get() = cover?.now?.thumb ?: field
    internal var wpLuminance: Luminance? = null // what the text is measured on: the still's thumb, or a video's frames
        get() = cover?.now?.luminance ?: field
    /** The layer of [coverWallpaper]; null until a theme covers the wallpaper. */
    internal var cover: Cover? = null
    /** The theme's stack behind the wallpaper's foreground, while it is on screen. */
    internal var behind: BehindStack? = null
    internal var videoSceneLoad = 0
    internal var watchInk = Color.BLACK
    internal var iconInk = Color.BLACK
    internal var appsInk = Color.BLACK

    internal fun topIcons() = layout.topIcons.values.toList()

    /** The glass surfaces that are on screen, so that a wallpaper change (or a blur that arrives late) reaches them. */
    internal val glassSurfaces = ArrayList<java.lang.ref.WeakReference<GlassDrawable>>()

    /** The shown picture, sharp, for Clear's lens ([glassSharp]); null unless Clear was the style when it loaded. */
    internal var sharpPixels: Bitmap? = null
        get() = cover?.now.let { if (it == null) field else it.sharp }

    /** The shown picture (a video's first frame) as [glassScreen] pixels, not blurred; null for a plain background. */
    internal var glassPixels: IntArray?
        get() = cover?.now?.screen ?: ownPixels
        set(v) { ownPixels = v; cover?.wallpaperChanged() }

    /** The wallpaper's own, also while a cover stands in for it. */
    internal var ownPixels: IntArray? = null
        private set

    /** The wallpaper's own blurs, kept while a cover stands in for it. */
    internal var wpFrost: Frost? = null

    /** A card that is Frosted whatever the Glass setting is (see [homePopup]). */
    internal var frostedCard: java.lang.ref.WeakReference<GlassDrawable>? = null

    /**
     * The blur for menus, dialogs and the panel: softer than tiles so text stays readable.
     */
    internal var surfaceBlur: Bitmap? = null

    /** The look and the pixels that glass was last drawn for. */
    internal var glassShown: Pair<Look, IntArray?>? = null

    internal var noteView: View? = null
    internal var noteHide: Runnable? = null

    /**
     * A short message at the bottom of the screen. With Glass it is a frosted pill, which fades in and out;
     * otherwise it is the system's toast. A message shown just before another screen opens keeps the system's toast
     * ([system]): the pill would stay behind that screen and nobody would see it.
     */
    internal fun toast(text: CharSequence, long: Boolean = false, system: Boolean = false) {
        if (system || !glassActive()) return Toast.makeText(this, text, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
        val root = layout.root ?: return
        noteHide?.let { ui.removeCallbacks(it) }
        noteView?.let { root.removeView(it) }
        val pill = glassSurface(dp(24).toFloat()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(26), dp(13), dp(26), dp(13))
            alpha = 0f
            translationY = dp(14).toFloat()
            addView(label(text.toString(), 15f, look).apply {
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
    internal var retainedWallpaper: RetainedWallpaper? = null
    internal var wallpaperFadeRunning = false
    internal var pendingWallpaperLoad: Pair<String, Bitmap?>? = null
    internal var folderPending = false
    internal var folderRetries = 0

    internal val folderRetryTask = Runnable {
        if (!isDestroyed && folderPending && fromMediaStore(currentWallpaper())) {
            loadWallpaper()
        }
    }

    internal val photoObserver by lazy {
        object : ContentObserver(ui) {
            override fun onChange(selfChange: Boolean) {
                if (!isDestroyed && folderPending && fromMediaStore(currentWallpaper())) {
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
        set(v) {
            val turns = (v == null) != (field == null)
            field = v
            if (turns) cover?.previewed() // a preview shows the wallpaper itself
            wide?.fit() // and the whole Home
            parts?.changed("settings")
        }
    internal var hidden = false // stopped since settings opened another screen (a trampoline only pauses us)

    /** A picked wallpaper, shown whole: the panel and the dimming step aside until any button. */
    internal var previewBack: (() -> Unit)? = null

    internal var photoPreview: PhotoPreview? = null
        set(v) { field = v; wide?.fit(); parts?.changed("settings") }

    internal val bingChanged: () -> Unit = { if (currentWallpaper() == Bing.CHOICE) loadWallpaper() }

    /** Pictures that could not be used, until when they are left alone: a dead address or a picture that is not wide for hours, a failed network for minutes. */
    internal val showFailed = HashMap<String, Long>() // the io thread only

    internal var afterPhotoAccess: (() -> Unit)? = null // what asked, while Android's permission prompt is up
    internal val deck = ArrayDeque<Long>() // photos not shown yet this round; io thread only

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
    internal var pendingSettingsFocus: View? = null // a settings row whose focus did not land yet

    /** Focus and scroll saved by onSaveInstanceState, restored after a recreate into the new layout. */
    internal var pendingHomeRef: dev.plume.home.HomeRef? = null
    internal var pendingAppScrollX = 0
    internal var pendingAppScrollY = 0
    internal var pendingAppScroll = false // apps scroll is pending on its own: it lands even with no focus ref
    internal var pendingCardScrollX = 0
    internal var pendingCardScrollY = 0
    internal var pendingCardScroll = false // cards scroll is pending on its own: it lands after the cards load

    internal var lastSettings = 0 // section used last, focused when settings open again

    internal var cueAdbSocket: Socket? = null
    internal var cueAdbDialog: Dialog? = null
    internal var cueAdbEndpoint = InetSocketAddress("127.0.0.1", 5555)
    internal var overlayAsked = false // the TV's overlay screen is open from Cue's rows

    internal fun <T> List<T>.step(current: T, dir: Int) = this[((indexOf(current) + dir) % size + size) % size]

    internal var pageBack: (() -> Unit)? = null
    internal var pageExit: (() -> Unit)? = null // cleanup when the page goes away (stops the upload server)
    internal var videoPreview: android.widget.VideoView? = null // picker preview, stops with Home
    internal var videoPreviewFile: File? = null
    internal var videoPreviewOwner: Any? = null

    // Main-thread queue: preview playback and scene extraction never own a decoder at the same time.
    private val videoDecoderGate = MainQueueGate()

    internal fun useVideoDecoder(owner: Any, task: () -> Unit) = videoDecoderGate.acquire(owner, task)

    internal fun releaseVideoDecoder(owner: Any) = videoDecoderGate.release(owner)

    internal var unlockedUntil = 0L // one PIN covers a few minutes of changes, until the home screen is left
    internal var pinFails = 0
    internal var pinWaitUntil = 0L // ponytail: in memory, so restarting Plume resets the wait; fine for kids at a remote
    internal var pinBox: View? = null

    /** A settings row; with [step], Left and Right change its value in place, and ‹ › show that while focused. */
    internal val pages = ArrayList<String>() // crumb and title of the settings pages open, from the main list down
    internal val spotlight by lazy { Spotlight() }
    /** The part of Home that the focused setting changes, one of AREA_*; null: none. */
    internal var settingsArea: Int? = null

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
                           val dim: String? = null, val logo: String? = null, val enabled: Boolean = true, val lead: Drawable? = null)

    // Settings colours, one set for each surface (dark or light, solid or glass), live on [Look] (see [Look.ink]).

    /** The network now, null without one. */
    internal var netCaps: NetworkCapabilities? = null
        private set

    private fun showNet(caps: NetworkCapabilities?) {
        netCaps = caps
        parts?.changed("network")
        val wifi = layout.topIcons[R.id.wifi] ?: return
        wifi.setImageResource(networkIcon(caps))
        iconShadow(wifi, force = true) // the shadow takes the new picture's shape
        // Dim only the icon: the focus ring is the background and should stay full strength.
        wifi.imageAlpha = if (caps == null) 90 else 255
        homeTop.showVpn(caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true)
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
        // A pending selection survives a generation bump, so a package change mid-load cannot drop it.
        if (selectPack) {
            pendingPack = pack
            hasPendingPack = true
        }
        val effectivePack = if (!selectPack && hasPendingPack) pendingPack else pack
        val effectiveSelect = selectPack || hasPendingPack
        val generation = ++appGeneration
        val appContext = applicationContext
        val pm = appContext.packageManager
        val self = packageName
        val handler = Handler(Looper.getMainLooper())
        val activityRef = WeakReference(this)
        io.execute {
            val list = try {
                loadApps(pm, self)
            } catch (e: Exception) {
                handler.post {
                    val activity = activityRef.get() ?: return@post
                    if (!activity.isDestroyed && generation == activity.appGeneration) {
                        activity.appsDirty = true
                        if (effectiveSelect) activity.toast(activity.getString(R.string.icon_pack_failed), long = true)
                        if (effectiveSelect && activity.hasPendingPack && activity.pendingPack == effectivePack) {
                            activity.pendingPack = null
                            activity.hasPendingPack = false
                        }
                    }
                }
                return@execute
            }
            val stamp = IconPacks.stamp(appContext, effectivePack)
            val artwork = if (effectivePack == null) null else try {
                IconPacks.load(appContext, effectivePack, list.mapNotNull { it.launch.component?.flattenToString() })
            } catch (e: Exception) {
                android.util.Log.w("Plume", "Icon pack unavailable: $effectivePack", e)
                null
            }
            if (effectiveSelect && effectivePack != null && artwork == null) {
                handler.post {
                    val activity = activityRef.get() ?: return@post
                    if (!activity.isDestroyed && generation == activity.appGeneration) {
                        activity.toast(activity.getString(R.string.icon_pack_failed), long = true)
                        activity.updateIconPackSetting()
                        if (activity.hasPendingPack && activity.pendingPack == effectivePack) {
                            activity.pendingPack = null
                            activity.hasPendingPack = false
                            activity.refreshApps()
                        }
                    }
                }
                return@execute
            }
            val inputs = hdmiInputs(appContext)
            val panel = Intent("com.cvte.intent.SHOW_INPUT").setPackage("com.cvte.tv.setting").takeIf {
                it.resolveActivityInfo(pm, PackageManager.MATCH_DEFAULT_ONLY)?.exported == true
            }
            handler.post {
                val activity = activityRef.get() ?: return@post
                if (activity.isDestroyed || generation != activity.appGeneration) return@post
                activity.appsApplied = generation
                if (effectiveSelect) activity.prefs.edit().putString("icon_pack", effectivePack).apply()
                if (effectiveSelect && activity.hasPendingPack && activity.pendingPack == effectivePack) {
                    activity.pendingPack = null
                    activity.hasPendingPack = false
                }
                activity.iconPack = artwork
                activity.iconPackStamp = stamp
                if (inputs.isNotEmpty() && !activity.prefs.getBoolean("inputs_moved", false)) activity.homeApps.moveInputsToSources(inputs)
                // Once: extra apps leave the home row. row_hidden lists the extras put back in from now on.
                if (!activity.prefs.getBoolean("extras_moved", false)) activity.prefs.edit().putBoolean("extras_moved", true)
                    .putStringSet("row_hidden", activity.homeApps.rowHiddenSet() - list.filter { it.extra }.map { it.pkg }.toSet()).apply()
                // New installs stay out of the row while Add new apps to Home is off, but known apps keep their state.
                val known = activity.prefs.getStringSet("apps_known", null)
                val current = list.map { it.pkg }.toSet()
                val nextKnown = addKnownApps(known, current)
                val hidden = activity.homeApps.rowHiddenSet()
                val nextHidden = hideNewApps(hidden, known, list.map { it.pkg to it.extra }, autoAddApps(activity.prefs))
                if (known != nextKnown || nextHidden != hidden) {
                    val edit = activity.prefs.edit()
                    if (known != nextKnown) edit.putStringSet("apps_known", nextKnown)
                    if (nextHidden != hidden) edit.putStringSet("row_hidden", nextHidden)
                    edit.apply()
                }
                activity.apps = list
                MainActivity.APPS = list
                activity.sources = inputs
                MainActivity.SOURCES = inputs
                activity.cvteSourcePanel = panel
                MainActivity.CVTE_SOURCE_PANEL = panel
                if (!activity.homeTop.editing) activity.homeTop.applyTopBar()
                activity.homeApps.renderApps()
                activity.parts?.let { p -> p.lists.forEach { it.render() }; p.changed("inputs") } // the theme's own lists
                if (activity.allAppsOpen()) {
                    val selected = activity.currentFocus?.tag
                    activity.openAllApps(activity.recents.isOpen)
                    activity.allAppsScreen.select(selected)
                }
                activity.updateIconPackSetting()
            }
        }
    }

    private fun checkIconPack() {
        val pack = prefs.getString("icon_pack", null)
        val generation = appGeneration
        val appContext = applicationContext
        val handler = Handler(Looper.getMainLooper())
        val activityRef = WeakReference(this)
        io.execute {
            val stamp = IconPacks.stamp(appContext, pack)
            handler.post {
                val activity = activityRef.get() ?: return@post
                if (!activity.isDestroyed && generation == activity.appGeneration && stamp != activity.iconPackStamp) activity.refreshApps()
            }
        }
    }

    internal val inputCallback = object : TvInputManager.TvInputCallback() {
        override fun onInputAdded(id: String) = reloadSoon()
        override fun onInputRemoved(id: String) = reloadSoon()
        override fun onInputUpdated(id: String) = reloadSoon()
        override fun onInputStateChanged(id: String, state: Int) = reloadSoon()
    }

    // ---------- holding OK, and editing the apps row ----------

    /**
     * Hold detection lives here, not in View long-click: this TV's remote doesn't reliably trigger the
     * framework's long-press timer. We treat the first auto-repeat of OK as "held"; the long-click
     * listener in style() is a fallback for remotes that send no repeats. [holdFired] stops both firing.
     */
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_DOWN) {
            startWaits = false
            recents.homePress.interruptedBy(e.keyCode)
            // The user is moving the settings focus themselves: stop any pending pull-back.
            if (pendingSettingsFocus != null && settingsScrim.visibility == View.VISIBLE &&
                e.keyCode in listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)
            ) pendingSettingsFocus = null
        }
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
        if (consumeHeldKey(e)) return true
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
        if (panel != null && !homeApps.editing && !homeTop.editing &&
            settingsScrim.visibility != View.VISIBLE && !allAppsOpen() &&
            Remap.cvteSourceKey(e.keyCode, e.scanCode, Remap.all(this))) {
            if (e.action == KeyEvent.ACTION_UP && !e.isCanceled) homeTop.openCvteSources(panel)
            return true
        }
        val confirm = e.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || e.keyCode == KeyEvent.KEYCODE_ENTER ||
            e.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
        if (homeTop.editing && homeTop.topEditKey(e, confirm)) return true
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
        // §4.7 rule 2: Home with nothing to focus at all. OK opens Plume settings, so a theme that leaves nothing out
        // there can still be changed back. A focused Cue pill is something to focus, so it keeps its own OK.
        if (confirm && e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0 && currentFocus == null &&
            settingsScrim.visibility != View.VISIBLE && !allAppsOpen() && homeFallback(null) == null
        ) {
            openLauncherSettings()
            return true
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
        // By title, the title is a pill you select: Left and Right show another source; OK does too, as a click (see showTitle).
        if (currentFocus === homeCards.title && (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || e.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)) {
            if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) homeCards.cycleSource(if (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1)
            return true
        }
        if (homeApps.editing && homeApps.editKey(e, confirm)) return true
        // Per channel: Down on a card shows the next row, Up the one before (Up on the first goes to the apps).
        if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0 && homeCards.cardsMode() == ShowRows.PER_CHANNEL && settingsScrim.visibility != View.VISIBLE &&
            !allAppsOpen() && currentFocus?.getTag(R.id.watchRow) is Prog &&
            (e.keyCode == KeyEvent.KEYCODE_DPAD_DOWN || e.keyCode == KeyEvent.KEYCODE_DPAD_UP) &&
            homeCards.pageSource(if (e.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) 1 else -1)
        ) return true
        // style.allApps.open "down": All apps lies under the last line of apps. A held key stops at the boundary until release.
        if (e.action == KeyEvent.ACTION_DOWN && homePack.downApps && settingsScrim.visibility != View.VISIBLE &&
            allAppsOpen() && !recents.isOpen && e.keyCode == KeyEvent.KEYCODE_DPAD_UP && allAppsScreen.atTop(currentFocus)) {
            if (e.repeatCount == 0) closeAllApps()
            heldKey = e.keyCode
            return true
        }
        if (e.action == KeyEvent.ACTION_DOWN && settingsScrim.visibility != View.VISIBLE && !allAppsOpen()) {
            isl.cueRepeat = e.repeatCount
            val from = currentFocus
            val to = from?.let { homeNav(it, e.keyCode) }
            if (to != null && to !== from) { to.requestFocus(); return true }
            // Down only opens All apps after app navigation declines to move focus, e.g. at the last line.
            if (homePack.downApps && e.keyCode == KeyEvent.KEYCODE_DPAD_DOWN && homeApps.onLastLine(from)) {
                if (e.repeatCount == 0) openAllApps(below = true)
                heldKey = e.keyCode
                return true
            }
            if (to != null) { to.requestFocus(); return true }
        }
        return super.dispatchKeyEvent(e)
    }

    internal var activeMenu: PopupWindow? = null
        set(v) {
            val old = field.also { field = v }
            if ((old == null) != (v == null) && !isDestroyed && parts?.data?.used?.contains("menu.open") == true) parts?.changed("menu")
        }

    // ---------- the top bar ----------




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

    private var allAppsFrom: dev.plume.home.HomeRef? = null // the theme's own part that opened All apps or Recent apps
    private var heldKey: Int? = null // a key that crossed the All apps boundary, swallowed until released
    internal var openedFrom: WeakReference<View>? = null // the tile or card an app was opened from, until we come back

    /** What Home goes back to: the pressed tile's package or the pressed card's [cardKey], and null for an app that Plume did not start. */
    internal var returnKey: String? = null

    // ---------- all apps ----------

    internal val allAppsScreen: AllApps by lazy { AllApps(this) }
    internal val recentWindows: RecentWindows by lazy { RecentWindows(this) { recents.isOpen } }
    internal val recents: RecentApps by lazy { RecentApps(this, allAppsScreen, recentWindows) }

    /** True while All apps is on screen and still taking focus and keys; false once its close fade has begun. */
    internal fun allAppsOpen() = allApps.visibility == View.VISIBLE && !allAppsScreen.closing

    /**
     * All apps, or Recent apps ([recent]) with window [at] selected; both share one frame, so one hides the other.
     * [fromAllApps] marks the All apps shortcut, so Back returns to All apps with that shortcut focused.
     * [below]: opened with Down from an app, so focus stays in its column and closing goes back to that app.
     */
    internal fun openAllApps(recent: Boolean = false, at: Int = -1, fromAllApps: Boolean = false, below: Boolean = false) {
        val x = currentFocus?.takeIf { below }?.let { v -> IntArray(2).also(v::getLocationInWindow)[0] + v.width / 2 }
        parts?.closePanel() // focus is back on what the panel was opened from: closing goes back there too
        // A theme's own control that opened it: it has no tile or tag to find again, so closing goes back by this.
        if (!allAppsOpen()) allAppsFrom = focusRef(currentFocus)?.takeIf { below || it.group == PART_GROUP }
        if (recent) return recents.open(at, fromAllApps)
        recents.hide()
        allAppsScreen.open(nearX = x)
    }

    /** Rebuilds every Home row with the current look. Other features call this, so they never reach into the rows. */
    internal fun refreshHome(mode: Boolean) {
        val from = focusRef(panelFrom)
        applyTheme(mode)
        baked.clear()
        glass.clearTiles()
        allAppsScreen.restyleSheet()
        parts?.restyle()
        homeApps.renderApps()
        homeCards.redraw()
        isl.style()
        if (panelFrom?.isAttachedToWindow == false) panelFrom = homeViewFor(from) // its tile or card was built again
    }

    private var contentMotion: View? = null

    /** Cancels the Home content's motion; [reset] puts it at rest, else it stays where it is for the next motion to carry on. */
    internal fun cancelContentMotion(reset: Boolean = true) {
        contentMotion?.let {
            it.animate().cancel()
            if (reset) {
                it.translationY = 0f
                it.alpha = 1f
            }
        }
        contentMotion = null
    }

    /** Fades Home out under the opening sheet, from where it is now; INVISIBLE with alpha 1 when done. */
    internal fun fadeHomeForSheet() {
        val content = findViewById<View>(R.id.content)
        cancelContentMotion(reset = false)
        content.visibility = View.VISIBLE
        contentMotion = content
        content.animate().alpha(0f).translationY(0f).setDuration(120).setInterpolator(HOME_OUT_EASE).withLayer()
            .withEndAction {
                content.visibility = View.INVISIBLE
                content.alpha = 1f
                content.translationY = 0f
                if (contentMotion === content) contentMotion = null
            }.start()
    }

    /** Fades Home back in as the sheet closes, from where it is now (or from -12 dp when it was hidden). */
    internal fun fadeHomeFromSheet() {
        val content = findViewById<View>(R.id.content)
        cancelContentMotion(reset = false)
        contentMotion = content
        content.animate().alpha(1f).translationY(0f).setDuration(200).setInterpolator(SHEET_EASE).withLayer()
            .withEndAction {
                content.alpha = 1f
                content.translationY = 0f
                if (contentMotion === content) contentMotion = null
            }.start()
    }

    /** Swallows the rest of a key that crossed the All apps boundary until its release. */
    private fun consumeHeldKey(e: KeyEvent): Boolean {
        val held = heldKey ?: return false
        if (e.keyCode == held) {
            if (e.action == KeyEvent.ACTION_UP) heldKey = null
            return true
        }
        if (e.action == KeyEvent.ACTION_DOWN) heldKey = null
        return false
    }

    internal fun closeAllApps() {
        val content = findViewById<View>(R.id.content)
        val recent = recents.isOpen
        val back = recents.close()
        val animated = homePack.sheetApps && !recent && allApps.visibility == View.VISIBLE && !allAppsScreen.closing &&
            homeApps.animationsOn() && ValueAnimator.areAnimatorsEnabled()
        if (animated) {
            // Home is visible before focus lands on it; the sheet and grid fade out together and are cleared after.
            if (content.visibility != View.VISIBLE) {
                content.alpha = 0f
                content.translationY = -dp(12).toFloat()
            }
            content.visibility = View.VISIBLE
        } else {
            allAppsScreen.closed()
            allApps.visibility = View.GONE
            content.visibility = View.VISIBLE
        }
        homeFocusable(true)
        homeApps.renderApps()
        // The row is rebuilt, so a tile is found again by its tag; the top icons stay the same views.
        val again = back?.second?.let { homeViewFor(it) } ?: back?.first?.get()?.takeIf { it.isAttachedToWindow } ?: homeViewFor(allAppsFrom)
        allAppsFrom = null
        homeFallback(again ?: layout.topIcons[R.id.allAppsButton])?.requestFocus() // back where it was opened from
        if (animated) {
            allAppsScreen.closeAnimated()
            fadeHomeFromSheet()
            glass.kick(220)
        } else {
            cancelContentMotion()
            content.translationY = 0f
            content.alpha = 1f
        }
        followMode()
    }

    /** Back closes Recent apps alone, or returns to All apps when its shortcut opened it. */
    private fun leaveRecentApps() {
        if (recents.openedFromAllApps) {
            recents.hide()
            allAppsScreen.open(restoreShortcut = true)
        } else closeAllApps()
    }

    @Volatile internal var aerialDownload: String? = null // the scene file being fetched, one at a time

    @Volatile internal var downloading = false

    // ---------- updates (GitHub releases) ----------
    // Checked once a day from the home screen; a new version is announced once, then waits in settings.
    // The APK goes to a file in the cache, then into an install session. TVs without the confirm box open that file in
    // their own installer (see ApkProvider). The file is deleted when an update fails or is cancelled, and by the new
    // version when it starts (see Updated).

    @Volatile internal var checking = false
    @Volatile internal var updating = false

    internal var transferringSettings = false

    internal val badge by lazy { GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(BADGE) } }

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
        val appContext = applicationContext
        val homePrefs = prefs
        val handler = ui
        val activityRef = WeakReference(this)
        io.execute {
            try {
                val fetch: (String) -> JSONObject = { url ->
                    JSONObject(appContext.openStream(url).use { it.readBytes().decodeToString() })
                }
                if (!fetchWeather(homePrefs, fetch)) return@execute
                handler.post {
                    val activity = activityRef.get() ?: return@post
                    if (!activity.isDestroyed) activity.showWeather()
                }
            } catch (e: Exception) {
                android.util.Log.w("TvHome", "weather failed ($e)") // keep the last reading; next tick retries
            }
        }
    }

    internal fun showWeather() {
        parts?.changed("weather")
        val view = layout.clock.weather ?: return
        val now = weatherNow()
        if (now == null) {
            view.visibility = View.GONE
            return
        }
        // Sits after the date on the same line: an icon for the sky, then the temperature. The city stays in settings.
        view.text = now.temp
        view.contentDescription = "${now.temp} ${now.word}"
        val icon = getDrawable(now.icon)!!.mutate().apply { setBounds(0, 0, dp(18), dp(18)) }
        view.setCompoundDrawablesRelative(icon, null, null, null)
        view.compoundDrawableTintList = ColorStateList.valueOf(view.currentTextColor)
        view.visibility = View.VISIBLE
        view.post { fitInk() }
    }

    internal fun getJson(url: String) = JSONObject(openStream(url).use { it.readBytes().decodeToString() })

    // ---------- shared view bits ----------

    /** Baked tile bitmaps: 1 MB, oldest out first, and cleared whenever the look changes (see [refreshHome]). */
    internal val baked = BakedCache(BAKED_BUDGET) { b: Bitmap -> b.byteCount }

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
            R.string.theme to R.drawable.ms_contrast, R.string.theme_pack to R.drawable.ms_palette, R.string.theme_settings to R.drawable.ic_tune, R.string.glass to R.drawable.ms_blur_on, R.string.app_animations to R.drawable.ms_open_in_full,
            R.string.edit_apps_row to R.drawable.ms_swap_horiz, R.string.apps_in_row to R.drawable.ms_checklist, R.string.sort_apps to R.drawable.ms_sort,
            R.string.auto_add_apps to R.drawable.ms_apps,
            R.string.icon_style to R.drawable.ms_apps, R.string.icon_pack to R.drawable.ms_apps, R.string.row_size to R.drawable.ms_format_size, R.string.app_rows to R.drawable.ms_view_carousel, R.string.app_names to R.drawable.ms_label,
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
            R.string.theme to R.string.help_theme, R.string.theme_settings to R.string.help_theme_settings, R.string.glass to R.string.help_glass, R.string.app_animations to R.string.help_app_animations,
            R.string.app_names to R.string.help_app_names, R.string.row_position to R.string.help_row_position, R.string.show_row to R.string.help_show_row,
            R.string.clock_style to R.string.help_clock_style, R.string.clock_size to R.string.help_clock_size, R.string.weather to R.string.help_weather, R.string.weather_units to R.string.help_units, R.string.screensaver to R.string.help_screensaver_pick,
            R.string.test_screensaver to R.string.help_preview, R.string.folder_photo_changes to R.string.help_photo_every,
            R.string.section_app_row to R.string.help_apps_row, R.string.bottom_row to R.string.help_shows_row,
            R.string.section_screensaver to R.string.help_screensaver, R.string.section_remote_home to R.string.help_remote_home,
            R.string.section_lock to R.string.help_lock,
            R.string.weather_location to R.string.help_location,
            R.string.edit_apps_row to R.string.help_rearrange, R.string.apps_in_row to R.string.help_choose_apps,
            R.string.sort_apps to R.string.help_order, R.string.auto_add_apps to R.string.help_auto_add_apps, R.string.icon_style to R.string.help_icon_style, R.string.icon_pack to R.string.help_icon_pack, R.string.row_size to R.string.help_row_size,
            R.string.app_rows to R.string.help_app_rows,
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
        const val DARK_SURFACE = 0xFF0B0B0B.toInt() // placeholders behind images
        /** Android's own Watch Next list, listed with the channels so it can be turned off too. */
        const val WATCH_NEXT = "watchnext"
        const val PANEL_EDGE = 0x0FFFFFFF // white 6%, the settings panel's left edge
        const val HELP_URL = "https://plumelauncher.xyz/setup/#android-13"
        const val TOGGLE_ON = "\u0000on" // row values drawn as a switch instead of text
        const val TOGGLE_OFF = "\u0000off"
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
        /** Random token in the update PendingIntent, so a forged UPDATE_STATUS intent cannot pass. */
        internal val updateToken = AtomicReference<String?>(null)
        const val WRITE_EPG ="com.android.providers.tv.permission.WRITE_EPG_DATA"
        const val HDMI = "hdmi:" // App.pkg prefix for HDMI device tiles; the rest is the TV input id
        const val ROW_TILES = 8 // across at Standard size; the other sizes scale from it
        /** "Size" setting -> its name, and how many tiles fit across. 8 and 4 keep the columns over the four cards. */
        val ROW_SIZES = linkedMapOf("standard" to (R.string.size_standard to 8), "large" to (R.string.size_large to 6), "largest" to (R.string.size_largest to dev.plume.home.LARGEST_TILES))
        /** Icon style setting -> its name. */
        val ICON_STYLES = linkedMapOf(ICON_STYLE_KEYS[0] to R.string.monochrome, ICON_STYLE_KEYS[1] to R.string.colour, ICON_STYLE_KEYS[2] to R.string.banner, ICON_STYLE_KEYS[3] to R.string.banner_mono)
        /** Glass setting -> its specs in cycling order; null is off. */
        val GLASS_SPECS: List<GlassSpec?> = listOf(null, FROSTED, CLEAR)
        val THEMES = listOf("light", "dark", "wallpaper", "auto")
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
        val SHEET_EASE = android.view.animation.PathInterpolator(0f, 0f, 0.2f, 1f) // decelerate for the sheet change of screens
        val HOME_OUT_EASE = android.view.animation.PathInterpolator(0.4f, 0f, 1f, 1f)
        @Volatile private var APPS: List<App>? = null
        @Volatile private var SOURCES: List<App>? = null
        private var CVTE_SOURCE_PANEL: Intent? = null
        /** Mono marks made by glyph(), by package; null = icon has no usable symbol. Main thread only. */
        val GLYPHS = HashMap<String, Bitmap?>()
        /** accent() colours by package; null = no clear colour. Main thread only. */
        val ACCENTS = HashMap<String, Int?>()
        /** App icons drawn once by flatIcon(), while a view shows them. Main thread only. */
        val FLAT_ICONS = HashMap<String, WeakReference<Bitmap>>()
    }
}

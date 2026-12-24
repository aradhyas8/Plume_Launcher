package dev.plume.setup

import android.app.Dialog
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.Window
import android.widget.ImageView
import android.widget.LinearLayout
import dev.plume.HomeOverride
import dev.plume.MainActivity
import dev.plume.ui.secondary
import dev.plume.ui.label
import dev.plume.ui.DARK_BG
import dev.plume.MainActivity.Companion.HELP_URL
import dev.plume.MainActivity.Companion.ROLE_REQUEST
import dev.plume.MainActivity.Companion.WRITE_SECURE
import dev.plume.MainActivity.Companion.fakeDevice
import dev.plume.MainActivity.Companion.fakeSdk
import dev.plume.R
import dev.plume.cue.cancelCueAdb
import dev.plume.home.App
import dev.plume.home.repaintFocus
import dev.plume.home.rimCard
import dev.plume.settings.renderSettings
import dev.plume.settings.settingsRow
import dev.plume.ui.Backdrop
import dev.plume.ui.FROSTED
import dev.plume.ui.dp
import dev.plume.wallpaper.applyGlass
import dev.plume.wallpaper.currentWallpaper
import dev.plume.wallpaper.frostedBlur
import dev.plume.wallpaper.glassActive
import dev.plume.wallpaper.glassLook
import dev.plume.wallpaper.glassSurface
import dev.plume.wallpaper.lanAddress
import dev.plume.wallpaper.qrBitmap
import dev.plume.wallpaper.returnTo
import java.lang.ref.WeakReference

/**
 * Android drops our Home service from the enabled accessibility services whenever the app is
 * force-stopped, and then Home lands on Google TV. Put it back (needs the adb-granted permission),
 * unless the user turned it off.
 */
internal fun MainActivity.ensureHomeService() {
    if (homeServiceOn()) return prefs.edit().remove("home_off").apply() // what Android says wins
    HomeAlarm.release(this) // the service died without telling us: its alarm setting must not stay
    if (prefs.getBoolean("home_off", false) || checkSelfPermission(WRITE_SECURE) != PackageManager.PERMISSION_GRANTED) return
    val me = ComponentName(this, HomeOverride::class.java).flattenToString()
    val on = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
    Settings.Secure.putString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, if (on.isEmpty()) me else "$on:$me")
    Settings.Secure.putInt(contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
}

/** Compared as components: Settings may store us in short form (dev.plume/.HomeOverride). */
internal fun MainActivity.homeServiceOn(): Boolean {
    val me = ComponentName(this, HomeOverride::class.java)
    return Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        .split(':').any { ComponentName.unflattenFromString(it) == me }
}

internal fun MainActivity.toggleHomeButton() = if (homeServiceOn()) turnOffHomeButton() else turnOnHomeButton()

/** Off hands Home back to the TV's own launcher, and Plume leaves it off until switched on again. */
internal fun MainActivity.turnOffHomeButton() {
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
internal fun MainActivity.turnOnHomeButton() {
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
internal fun MainActivity.openHomeServiceSettings(): Boolean {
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
internal fun MainActivity.isDefaultHome(): Boolean {
    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    return packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == packageName
}

/**
 * Asks Android to make us the default home app (its own confirmation dialog). On Google TV the system
 * launcher still wins Home intents, which is why the Home button service exists; on other Android TVs
 * this alone is enough.
 */
internal fun MainActivity.makeDefaultHome() {
    returnTo(R.string.default_launcher)
    val roles = if (Build.VERSION.SDK_INT >= 29) getSystemService(RoleManager::class.java) else null
    if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME) && !roles.isRoleHeld(RoleManager.ROLE_HOME)) {
        @Suppress("DEPRECATION")
        startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), ROLE_REQUEST)
    } else {
        openSettings(Settings.ACTION_HOME_SETTINGS) // Android lets apps ask for Home, not give it back
    }
}

/** Google TV takes the home role but its own launcher still gets Home, so only the service works there. */
internal fun MainActivity.googleTv() = fakeDevice?.let { it == "google" } ?: try {
    val app = packageManager.getApplicationInfo(HomeWatch.GOOGLE_TV, 0)
    val setting = packageManager.getApplicationEnabledSetting(HomeWatch.GOOGLE_TV)
    isGoogleTvLauncher(app.enabled, setting)
} catch (e: Exception) {
    false
}

internal fun MainActivity.fireTv() = fakeDevice?.let { it == "fire" } ?: HomeOverride.fireTv(this)

internal fun MainActivity.sdk() = if (fakeSdk > 0) fakeSdk else Build.VERSION.SDK_INT

/**
 * Debug builds: act as another TV and start setup as on a first launch, to walk each device's popups here.
 * adb shell am start -n dev.plume/.MainActivity --es fake_device fire|google|stock|real --ei fake_sdk 33
 * Only the setup's choices change; the TV's own screens and Home key stay what they are.
 */
internal fun MainActivity.fakeSetup(intent: Intent?): Boolean {
    val device = intent?.getStringExtra("fake_device") ?: return false
    if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) return false
    fakeDevice = device.takeIf { it != "real" }
    fakeSdk = intent.getIntExtra("fake_sdk", 0)
    ui.post { startHomeSetup() }
    return true
}

/** Home opens Plume one way or the other: the service anywhere, the role only where the TV honours it. */
internal fun MainActivity.homeSetUp() = homeServiceOn() || (isDefaultHome() && !googleTv() && !fireTv())

internal fun MainActivity.startHomeSetup() {
    restrictedTried = false
    // Fire OS takes the role request and ignores it; Google TV grants it and still opens its own launcher.
    if (fireTv() || googleTv()) return tryHomeService()
    val roles = if (Build.VERSION.SDK_INT >= 29) getSystemService(RoleManager::class.java) else null
    if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME) && !roles.isRoleHeld(RoleManager.ROLE_HOME)) rolePopup()
    else afterHomeRole()
}

internal fun MainActivity.afterHomeRole() = if (isDefaultHome() || homeServiceOn()) testPopup(1) else tryHomeService()

/** Service still off after Accessibility: on Android 13+ a sideloaded app's toggle is greyed until App info allows it. */
internal fun MainActivity.serviceStillOff() = if (sdk() >= 33 && !restrictedTried) restrictedPopup() else adbPopup()

internal fun MainActivity.tryHomeService() {
    prefs.edit().remove("home_off").apply()
    ensureHomeService() // works where the adb permission was granted
    if (homeServiceOn()) testPopup(2) else servicePopup()
}

/** Back from the role dialog, Accessibility settings, or another home screen after a Home press. */
internal fun MainActivity.homeSetupResumed() {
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

internal fun MainActivity.rolePopup() = homePopup(1, getString(R.string.setup_role_title), getString(R.string.setup_role_body), null,
    getString(R.string.setup_continue) to {
        setupStep = 1
        @Suppress("DEPRECATION")
        startActivityForResult(getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_HOME), ROLE_REQUEST)
    },
    getString(R.string.setup_not_now) to { setupDialog?.dismiss() })

internal fun MainActivity.testPopup(way: Int) {
    if (previewAt < 0) {
        homeTest = way
        leftDuringTest = false
    }
    homePopup(way, getString(R.string.setup_test_title), getString(R.string.setup_test_body), null,
        getString(R.string.setup_skip_check) to { homeTest = 0; if (way == 1) tryHomeService() else adbPopup() })
}

internal fun MainActivity.servicePopup() = homePopup(2, getString(R.string.setup_service_title), getString(R.string.setup_service_body), null,
    getString(R.string.setup_open_accessibility) to {
        setupStep = 2
        if (!openHomeServiceSettings()) {
            setupStep = 0
            adbPopup()
        }
    },
    getString(R.string.setup_not_now) to { setupDialog?.dismiss() })

/** Android 13+ "restricted settings": App info has "Allow restricted settings", as a row or under ⋮, on TVs that show it. */
internal fun MainActivity.restrictedPopup() {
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
internal fun MainActivity.adbPopup() {
    val mono = Typeface.MONOSPACE
    val code = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(10), dp(14), dp(10))
        background = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            setColor(if (dark) DARK_BG else 0xFFE9EBEF.toInt())
        }
        listOfNotNull(lanAddress()?.let { "adb connect $it:5555" }, "adb shell pm grant $packageName $WRITE_SECURE").forEach {
            addView(label(it, 12f, look).apply { typeface = mono; maxLines = 2; ellipsize = null; setPadding(0, dp(2), 0, dp(2)) })
        }
    }
    val qr = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        addView(ImageView(context).apply { setImageBitmap(qrBitmap(HELP_URL, dp(108))) }, LinearLayout.LayoutParams(dp(108), dp(108)))
        addView(label(getString(R.string.setup_scan_help), 11f, look).apply { alpha = 0.6f; setPadding(0, dp(6), 0, 0) })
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

internal fun MainActivity.donePopup(): Unit {
    prefs.edit().putBoolean("setup_shown", true).apply()
    homePopup(0, getString(R.string.setup_done_title),
        getString(if (homeServiceOn() && !fireTv()) R.string.setup_done_body_service else R.string.setup_done_body), null,
        getString(R.string.setup_done) to { setupDialog?.dismiss() })
}

/**
 * A card in the middle of the screen over the dimmed home screen, in the hold menus' colours.
 * [frosted] makes it Frosted glass whatever the Glass setting is, when there is a picture to blur.
 */
internal fun MainActivity.homePopup(step: Int, title: String, body: String?, extra: View?, vararg buttons: Pair<String, () -> Unit>, frosted: Boolean = false, onClose: () -> Unit = {}) {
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
        if (step > 0) addView(label(getString(R.string.setup_step, step - skip, 3 - skip), 12f, look).apply { secondary(0.6f, look) })
        addView(label(title, 22f, look).apply { setTypeface(typeface, Typeface.BOLD); setPadding(0, dp(4), 0, 0) })
        body?.let { addView(label(it, 14f, look).apply { maxLines = 6; secondary(0.8f, look); setLineSpacing(0f, 1.15f); setPadding(0, dp(10), 0, 0) }) }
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
        setDimAmount((if (frost) FROSTED else glassLook().active)?.dim ?: 0.6f) // glass shows what is behind, so it needs less dimming
    }
    dialog.setOnDismissListener {
        if (cueAdbDialog === dialog) cancelCueAdb()
        if (setupDialog !== dialog) return@setOnDismissListener
        setupDialog = null // closed with Back or a button: setup stops here, and Settings can start it again
        setupStep = 0
        homeTest = 0
        previewAt = -1
        onClose()
        if (!isDestroyed) repaintFocus()
    }
    setupDialog = dialog
    repaintFocus() // before the dialog shows, so the two never look selected together
    dialog.show()
    card.getChildAt(card.childCount - buttons.size).requestFocus()
}

/** Debug builds: every popup in turn, with buttons that only move on, to check the look on a TV. */
internal fun MainActivity.previewHomeSetup(at: Int = 0) {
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

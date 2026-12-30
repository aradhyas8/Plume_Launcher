package dev.plume

import dev.plume.setup.homePopup
import android.app.Activity
import android.app.Instrumentation
import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.accessibility.AccessibilityEvent
import android.widget.GridLayout
import android.widget.TextView
import dev.plume.allapps.HomePress
import dev.plume.home.fitAcross
import dev.plume.home.shareWidth
import dev.plume.home.startApp
import dev.plume.remote.Remap
import dev.plume.theme.ThemeFile
import dev.plume.ui.dp

/**
 * Framework-only device tests: run connectedDebugAndroidTest on an awake TV with HDMI and tuner inputs.
 * `-e only "<text>"` runs the tests whose name contains the text, and fails when none does. It is for local runs
 * (tools/tv-check.sh); CI passes nothing.
 */
class ActivityTest : Instrumentation() {
    private var current = 0
    private var failures = 0
    private var previewOnly = false
    private var transferOnly = false
    private var muteOnly = false
    private var picturesOnly = false
    private var homeOnly = false
    private var homeSequence = 0
    private var protectedLaunchOnly = false
    private var cueOnly = false
    private var cueFocusOnly = false
    private var inputOnly = false
    private var backOnly = false
    private var listEndsOnly = false
    private var whatsNewOnly = false
    private var focusStateOnly = false
    private var columnOnly = false
    private var holdSettingsOnly = false
    private var iconsOnly = false
    private var uploadsOnly = false
    private var cardLinksOnly = false
    private var uiOnly = false
    private var taskRetentionOnly = false
    private var layoutFitOnly = false
    private var partsOnly = false
    private var installedOnly = false
    private var premiumOnly = false
    private var motionOnly = false
    private var focusThemeOnly = false
    private var only: String? = null
    private var stopOnFailure = false

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        only = arguments?.getString("only")
        stopOnFailure = arguments?.getString("stop") == "true"
        previewOnly = arguments?.getString("class") == GalleryPreviewTest::class.java.name
        transferOnly = arguments?.getString("class") == SettingsTransferCheck::class.java.name
        muteOnly = arguments?.getString("class") == MuteCheck::class.java.name
        picturesOnly = arguments?.getString("class") == AppPicturesCheck::class.java.name
        homeOnly = arguments?.getString("class") == "dev.plume.ActivityTest#homePopupHomeSequence"
        protectedLaunchOnly = arguments?.getString("class") == "dev.plume.ActivityTest#protectedAppLaunch"
        cueOnly = arguments?.getString("class") == CueSettingsCheck::class.java.name
        cueFocusOnly = arguments?.getString("class") == CueFocusCheck::class.java.name
        inputOnly = arguments?.getString("class") == InputFocusCheck::class.java.name
        backOnly = arguments?.getString("class") == BackCheck::class.java.name
        listEndsOnly = arguments?.getString("class") == ListEndsCheck::class.java.name
        whatsNewOnly = arguments?.getString("class") == WhatsNewCheck::class.java.name
        focusStateOnly = arguments?.getString("class") == FocusStateCheck::class.java.name
        columnOnly = arguments?.getString("class") == ColumnActionsCheck::class.java.name
        holdSettingsOnly = arguments?.getString("class") == HoldSettingsCheck::class.java.name
        iconsOnly = arguments?.getString("class") == IconPacksCheck::class.java.name
        uploadsOnly = arguments?.getString("class") == WallpaperUploadsCheck::class.java.name
        cardLinksOnly = arguments?.getString("class") == CardLinksCheck::class.java.name
        uiOnly = arguments?.getString("class") == EmulatorUiCheck::class.java.name
        taskRetentionOnly = arguments?.getString("class") == BackgroundTaskRetentionCheck::class.java.name
        layoutFitOnly = arguments?.getString("class") == LayoutFitCheck::class.java.name
        partsOnly = arguments?.getString("class") == ThemePartsCheck::class.java.name
        installedOnly = arguments?.getString("class") == InstalledThemeCheck::class.java.name
        premiumOnly = arguments?.getString("class") == PremiumCheck::class.java.name
        motionOnly = arguments?.getString("class") == ThemeMotionCheck::class.java.name
        focusThemeOnly = arguments?.getString("class") == ThemeFocusCheck::class.java.name
        start()
    }

    override fun onStart() {
        if (uiOnly) {
            val uiCheck = EmulatorUiCheck(this)
            test("emulatorUiDpadThemeLayoutAndRestore") { uiCheck.run() }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n${uiCheck.timings}\n") })
            return
        }
        if (taskRetentionOnly) {
            test("backgroundFetchDoesNotRetainRecreatedActivity") { BackgroundTaskRetentionCheck(this).run() }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (layoutFitOnly) {
            test("layoutFitPacksStylesDisplays") { LayoutFitCheck(this).run() }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (uploadsOnly) {
            test("uploadedWallpaperValidationAndFade") { WallpaperUploadsCheck(this).run() }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (cardLinksOnly) {
            test("cardLinksOpenInTheAppThatPublishedThem") { CardLinksCheck(this).run() }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (iconsOnly) {
            test("sharedIconPackResourcesAndRejectedMappings") { IconPacksCheck(this).run() }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (cueFocusOnly) {
            CueFocusCheck(this).run { name, body -> test(name) { body() } }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (inputOnly) {
            InputFocusCheck(this).run { name, body -> test(name) { body() } }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (backOnly) {
            BackCheck(this).run { name, body -> test(name) { body() } }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (listEndsOnly) {
            ListEndsCheck(this).run { name, body -> test(name) { body() } }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (whatsNewOnly) {
            WhatsNewCheck(this).run { name, body -> test(name) { body() } }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (focusStateOnly) {
            FocusStateCheck(this).run { name, body -> test(name) { body() } }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (columnOnly) {
            ColumnActionsCheck(this).run { name, body -> test(name) { body() } }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (partsOnly) {
            ThemePartsCheck(this).run { name, body -> test(name) { body() } }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (installedOnly) {
            InstalledThemeCheck(this).run { name, body -> test(name) { body() } }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (premiumOnly) {
            PremiumCheck(this).run { name, body -> test(name) { body() } }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (motionOnly) {
            ThemeMotionCheck(this).run { name, body -> test(name) { body() } }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (focusThemeOnly) {
            ThemeFocusCheck(this).run { name, body -> test(name) { body() } }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (holdSettingsOnly) {
            HoldSettingsCheck(this).run { name, body -> test(name) { body() } }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (cueOnly) {
            test("cueSettingsRequestsNavigationAndExpiry") { CueSettingsCheck(this).run() }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (protectedLaunchOnly) {
            test("protectedAppLaunch") { checkProtectedLaunch() }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (picturesOnly) {
            test("appPictureUploadSizingTransparencyAndReset") { AppPicturesCheck(this).run() }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (muteOnly) {
            test("remoteMuteTogglesAndPreservesVolume") { MuteCheck(this).run() }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (transferOnly) {
            test("settingsTransferRoundTripAndRejectedFiles") { SettingsTransferCheck(this).run() }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (previewOnly) {
            test("galleryPreviewControlsAndReturn") { GalleryPreviewTest(this).run() }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        if (homeOnly) {
            var activity: MainActivity? = null
            try {
                test("normalDoubleHome") {
                    targetContext.getSharedPreferences("home", Context.MODE_PRIVATE).edit()
                        .putString("theme", "light").putBoolean("setup_shown", true)
                        .putString("seen_notes", targetContext.packageManager.getPackageInfo(targetContext.packageName, 0).versionName)
                        .putString("top_bar", "wifi,sources,apps,system,plume").remove("return_dream").commit()
                    val monitor = addMonitor(MainActivity::class.java.name, null, false)
                    try {
                        android.util.Log.i("HomeSequenceCheck", "STARTUP REQUEST")
                        targetContext.startActivity(homeIntent())
                        activity = monitor.waitForActivityWithTimeout(5_000) as? MainActivity
                        val started = checkNotNull(activity) { "Home Activity did not start within 5 seconds" }
                        await("Startup Home did not reach the Activity") {
                            started.intent.getIntExtra("test_home_sequence", 0) == homeSequence
                        }
                        android.util.Log.i("HomeSequenceCheck", "STARTUP DELIVERED activity=${System.identityHashCode(started)}")
                    } finally {
                        removeMonitor(monitor)
                    }
                    checkHomeSequence(checkNotNull(activity))
                }
                test("homeMainDpadHome") { checkHomeSequence(checkNotNull(activity), KeyEvent.KEYCODE_DPAD_RIGHT) }
                test("homePopupHomeSequence") { checkHomeSequence(checkNotNull(activity), KeyEvent.KEYCODE_DPAD_DOWN, popup = true) }
                test("homeOtherKeyHome") { checkHomeSequence(checkNotNull(activity), KeyEvent.KEYCODE_F1) }
            } finally {
                runOnMainSync { activity?.finish() }
            }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
            return
        }
        ParcelFileDescriptor.AutoCloseInputStream(uiAutomation.executeShellCommand(
            "pm grant ${targetContext.packageName} android.permission.READ_TV_LISTINGS")).use { it.readBytes() }
        test("protectedAppLaunch") { checkProtectedLaunch() }
        test("missingInputShowsError") { checkInput(null, R.string.input_failed) }
        test("unknownInputShowsError") { checkInput("invalid/.Input/HW5", R.string.input_failed) }
        test("tunerInputShowsError") {
            val tuner = targetContext.getSystemService(TvInputManager::class.java).tvInputList
                .first { it.type == TvInputInfo.TYPE_TUNER }
            checkInput(tuner.id, R.string.input_failed)
        }
        test("hdmiOpensAndBackClosesPlayer") {
            val hdmi = targetContext.getSystemService(TvInputManager::class.java).tvInputList
                .first { it.type == TvInputInfo.TYPE_HDMI }
            checkInput(hdmi.id, null)
        }
        test("remoteActionOpensAllAppsOnFreshLaunch") {
            withAllApps { activity ->
                check(!activity.intent.getBooleanExtra(Remap.OPEN_ALL_APPS, false)) { "Request was not consumed" }
                check(activity.currentFocus?.isDescendantOf(activity.findViewById(R.id.allApps)) == true)
                val live = activity as MainActivity
                waitForIdleSync()
                runOnMainSync {
                    val grid = live.findViewById<GridLayout>(R.id.allAppsGrid)
                    val all = live.findViewById<View>(R.id.allApps)
                    val box = all.width - all.paddingLeft - all.paddingRight
                    val gap = live.dp(live.look.space.gridGap)
                    check(box > 0) { "All apps box was not measured" }
                    if (grid.childCount >= grid.columnCount) {
                        check(grid.width == box) { "All apps grid width ${grid.width} != box $box" }
                    }
                    val widthDp = live.resources.configuration.screenWidthDp
                    val columns = fitAcross(box, live.dp(130), gap, ThemeFile.MAX_COLUMNS)
                    val expected = when (widthDp) {
                        960 -> 6
                        1280 -> 8
                        else -> columns
                    }
                    check(columns == expected) { "All apps columns at ${widthDp}dp: expected $expected, computed $columns" }
                    check(grid.columnCount == columns) { "All apps columns: expected $columns, actual ${grid.columnCount}" }
                    val firstRow = minOf(grid.childCount, grid.columnCount)
                    for (i in 0 until firstRow) {
                        val lp = grid.getChildAt(i).layoutParams as GridLayout.LayoutParams
                        check(lp.width == shareWidth(box, grid.columnCount, gap, i)) { "All apps tile $i width ${lp.width}" }
                        val end = if (i < firstRow - 1) gap else 0
                        check(lp.rightMargin == end) { "All apps tile $i end margin ${lp.rightMargin}, expected $end" }
                    }
                }
                val key = "t_${live.homeApps.sortedApps().first().pkg}"
                val old = live.prefs.all[key]
                live.prefs.edit().putLong(key, SystemClock.uptimeMillis()).commit()
                try {
                    runOnMainSync { live.openAllApps(recent = true) }
                    await("Recent apps did not show a window") {
                        live.findViewById<ViewGroup>(R.id.recentWindowRow).childCount > 0
                    }
                    waitForIdleSync()
                    runOnMainSync {
                        val all = live.findViewById<View>(R.id.allApps)
                        val row = live.findViewById<ViewGroup>(R.id.recentWindowRow)
                        val width = minOf(all.width * 45 / 100, all.height * 4 / 5)
                        check(row.getChildAt(0).layoutParams.width == width) {
                            "Recent window width ${row.getChildAt(0).layoutParams.width}, expected $width"
                        }
                        check(row.paddingLeft == (all.width - width) / 2) {
                            "Recent edge ${row.paddingLeft}, expected ${(all.width - width) / 2}"
                        }
                    }
                } finally {
                    live.prefs.edit().apply {
                        if (old == null) remove(key) else putLong(key, old as Long)
                    }.commit()
                }
            }
        }
        test("repeatedRemoteActionAndHomeAndBack") {
            withAllApps { activity ->
                sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                await("Back did not close All apps") { !activity.findViewById<View>(R.id.allApps).isShown }
                requestAllApps(activity)
                val focused = activity.currentFocus
                requestAllApps(activity)
                check(activity.currentFocus === focused) { "Repeated request moved focus" }
                val monitor = addMonitor(MainActivity::class.java.name, null, false)
                try {
                    runOnMainSync {
                        targetContext.startActivity(Intent(targetContext, MainActivity::class.java)
                            .setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    val home = checkNotNull(monitor.waitForActivityWithTimeout(3_000)) { "Home did not resume Plume" }
                    check(home === activity) { "Home opened a duplicate activity" }
                    await("Home did not close All apps") { !home.findViewById<View>(R.id.allApps).isShown }
                    if (home !== activity) runOnMainSync { home.finish() }
                } finally {
                    removeMonitor(monitor)
                }
            }
        }
        test("remoteActionClosesLauncherSettings") {
            withAllApps { activity ->
                sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                await("Back did not close All apps") { !activity.findViewById<View>(R.id.allApps).isShown }
                runOnMainSync { activity.findViewById<View>(R.id.launcherSettings).performClick() }
                await("Settings did not open") { activity.findViewById<View>(R.id.settingsScrim).isShown }
                requestAllApps(activity)
                check(!activity.findViewById<View>(R.id.settingsScrim).isShown) { "Settings covers All apps" }
            }
        }
        test("backgroundRequestKeepsAllAppsWhenTheModeChanges") {
            withAllApps { activity ->
                val home = activity as MainActivity
                val other = startActivitySync(Intent(targetContext, InputActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                try {
                    await("Other activity did not gain focus") { other.hasWindowFocus() }
                    targetContext.getSharedPreferences("home", Context.MODE_PRIVATE).edit()
                        .putString("theme", "dark").putInt("return_settings", R.string.theme).commit()
                    runOnMainSync { targetContext.startActivity(allAppsIntent()) }
                    await("All apps did not come back") { home.hasWindowFocus() && home.allApps.isShown }
                    check(!home.isDestroyed && !home.settingsScrim.isShown)
                    sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                    await("Home did not turn dark after All apps") { !home.allApps.isShown && home.dark }
                } finally {
                    runOnMainSync { other.finish() }
                }
            }
        }
        test("galleryPreviewControlsAndReturn") { GalleryPreviewTest(this).run() }
        test("settingsTransferRoundTripAndRejectedFiles") { SettingsTransferCheck(this).run() }
        test("remoteMuteTogglesAndPreservesVolume") { MuteCheck(this).run() }
        test("appPictureUploadSizingTransparencyAndReset") { AppPicturesCheck(this).run() }
        finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "\n$current tests, $failures failures\n") })
    }

    override fun finish(resultCode: Int, results: Bundle?) {
        if (only != null && current == 0) results?.putString("stream", "\nNo test name contains \"$only\"\n0 tests, 1 failures\n")
        super.finish(resultCode, results)
    }

    private fun test(name: String, action: () -> Unit) {
        if (only?.let { it !in name } == true || (stopOnFailure && failures > 0)) return
        val result = Bundle().apply {
            putString("class", this@ActivityTest.javaClass.name)
            putString("test", name)
            putInt("numtests", if (previewOnly || transferOnly || muteOnly || picturesOnly || protectedLaunchOnly || iconsOnly || uiOnly || layoutFitOnly) 1 else 13)
            putInt("current", ++current)
            if (homeOnly) putInt("numtests", 4)
        }
        if (cueOnly) result.putInt("numtests", 1)
        if (cueFocusOnly) result.putInt("numtests", 9)
        if (installedOnly) result.putInt("numtests", 10)
        if (premiumOnly) result.putInt("numtests", 6)
        if (inputOnly) result.putInt("numtests", 9)
        if (focusStateOnly) result.putInt("numtests", 11)
        sendStatus(1, result)
        try {
            action()
            sendStatus(0, result)
        } catch (e: AssumptionFailed) {
            result.putString("stack", "skipped: ${e.message}")
            android.util.Log.i("PlumeTest", "${result.getString("test")} skipped: ${e.message}")
            sendStatus(0, result)
        } catch (e: Throwable) {
            failures++
            result.putString("stack", e.stackTraceToString().take(6000)) // a StackOverflowError's own trace is too big for the status
            sendStatus(-2, result)
        }
    }

    private fun allAppsIntent(): Intent {
        val service = object : AccessibilityService() {
            var launched: Intent? = null
            init { attachBaseContext(targetContext) }
            override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
            override fun onInterrupt() {}
            override fun startActivity(intent: Intent) { launched = intent }
        }
        Remap.run(service, "open:allapps")
        return checkNotNull(service.launched).also {
            check(it.action == Intent.ACTION_MAIN && it.hasCategory(Intent.CATEGORY_HOME))
            check(it.getBooleanExtra(Remap.OPEN_ALL_APPS, false))
            check(it.component?.className == MainActivity::class.java.name)
        }
    }

    private fun checkProtectedLaunch() {
        targetContext.getSharedPreferences("home", Context.MODE_PRIVATE).edit()
            .putString("glass_style", "frosted").putString("theme", "light")
            .putBoolean("setup_shown", true).commit()
        val activity = startActivitySync(Intent(targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            waitForIdleSync()
            var attempts = 0
            val monitor = object : ActivityMonitor() {
                override fun onStartActivity(intent: Intent): ActivityResult? {
                    attempts++
                    throw SecurityException("Activity requires a permission that Plume does not have")
                }
            }
            addMonitor(monitor)
            try {
                runOnMainSync {
                    (activity as MainActivity).returnKey = "previous"
                    (activity as MainActivity).startApp(Intent("dev.plume.test.PROTECTED"), null)
                    check(activity.returnKey == "previous") { "Failed launch changed return focus" }
                    check(targetContext.getString(R.string.cant_open_app) in texts(activity.window.decorView)) {
                        "Missing app launch error"
                    }
                }
                check(attempts == 1) { "Denied launch was retried" }
                check(!activity.isFinishing && !activity.isDestroyed) { "Denied launch closed Plume" }
            } finally {
                removeMonitor(monitor)
            }
        } finally {
            runOnMainSync { activity.finish() }
            waitForIdleSync()
        }
    }

    private fun homeIntent() = Intent(targetContext, MainActivity::class.java)
        .setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("test_home_sequence", ++homeSequence)

    private fun checkHomeSequence(activity: MainActivity, keyCode: Int? = null, popup: Boolean = false) {
        android.util.Log.i("HomeSequenceCheck", "START popup=$popup key=$keyCode activity=${System.identityHashCode(activity)}")
        val previous = HomePress::class.java.getDeclaredField("previous").apply { isAccessible = true }
        fun armedAt(): Long? = previous.get(activity.recents.homePress) as Long?
        fun home() {
            val intent = homeIntent()
            val expected = intent.getIntExtra("test_home_sequence", 0)
            android.util.Log.i("HomeSequenceCheck", "REQUEST Home $expected")
            targetContext.startActivity(intent)
            await("Home $expected did not reach the existing Activity") {
                activity.intent.getIntExtra("test_home_sequence", 0) == expected && !activity.isDestroyed
            }
            android.util.Log.i("HomeSequenceCheck", "DELIVERED Home $expected")
        }
        check(HomeOverride.running == null) { "Home service bypasses the Activity Home pair" }
        runOnMainSync { activity.setupDialog?.dismiss() }
        await("Home screen did not gain focus") { activity.hasWindowFocus() }
        var drawerOpen = false
        runOnMainSync { drawerOpen = activity.findViewById<View>(R.id.allApps).isShown }
        if (drawerOpen) {
            sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            await("Back did not close Recent apps") { !activity.findViewById<View>(R.id.allApps).isShown }
        }
        sendKeyDownUpSync(KeyEvent.KEYCODE_F1)
        runOnMainSync {
            check(armedAt() == null) { "Case started with an armed Home pair" }
            if (popup) activity.homePopup(0, "Test", null, null, "First" to {}, "Second" to {})
        }
        val window = if (popup) checkNotNull(activity.setupDialog?.window) else activity.window
        val callback = window.callback
        try {
            await("Target window did not gain focus") { window.decorView.hasWindowFocus() }
            val delivered = mutableListOf<Int>()
            runOnMainSync {
                check(if (popup) callback === activity.setupDialog else callback === activity) { "Unexpected key route" }
                window.callback = object : Window.Callback by callback {
                    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                        val used = callback.dispatchKeyEvent(event)
                        if (event.keyCode == keyCode) delivered += event.action
                        return used
                    }
                }
            }
            home()
            var first = 0L
            runOnMainSync {
                first = checkNotNull(armedAt()) { "First Home did not arm the Activity pair" }
                check(!activity.findViewById<View>(R.id.allApps).isShown) { "First Home opened Recent apps" }
                if (!popup && keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)
                    check(activity.findViewById<View>(R.id.wifi).requestFocus())
            }
            if (keyCode != null) {
                await("Target window lost focus after Home") { window.decorView.hasWindowFocus() }
                var before: View? = null
                runOnMainSync { before = window.currentFocus }
                sendKeyDownUpSync(keyCode)
                runOnMainSync {
                    check(delivered == listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) { "Key did not reach the target window: $delivered" }
                    check(armedAt() == null) { "Delivered key did not reset the Activity Home pair" }
                    if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || keyCode == KeyEvent.KEYCODE_DPAD_DOWN)
                        check(window.currentFocus != null && window.currentFocus !== before) { "D-pad did not move focus" }
                }
            }
            home()
            runOnMainSync {
                val elapsed = SystemClock.uptimeMillis() - first
                // A slow negative test would pass without the key reset.
                check(elapsed <= 350) { "Delivered Home pair exceeded 350 ms: $elapsed ms" }
                val drawer = activity.findViewById<View>(R.id.allApps).isShown
                check(drawer == (keyCode == null)) { "Wrong Recent apps state after Home pair: $drawer" }
                if (keyCode == null) {
                    check(armedAt() == null)
                    check(activity.findViewById<TextView>(R.id.allAppsTitle).text == targetContext.getString(R.string.recent_apps))
                } else {
                    check(checkNotNull(armedAt()) > first) { "Second Home did not start a fresh pair" }
                    if (popup) check(activity.setupDialog?.isShowing == true) { "Home closed the popup" }
                }
                android.util.Log.i("HomeSequenceCheck", "PASS popup=$popup key=$keyCode delivered=$delivered pairMs=$elapsed")
            }
        } finally {
            runOnMainSync { window.callback = callback; activity.setupDialog?.dismiss() }
            android.util.Log.i("HomeSequenceCheck", "END popup=$popup key=$keyCode")
        }
    }

    private fun withAllApps(test: (Activity) -> Unit) {
        targetContext.getSharedPreferences("home", Context.MODE_PRIVATE).edit()
            .putString("theme", "light").putBoolean("setup_shown", true).commit()
        val monitor = addMonitor(MainActivity::class.java.name, null, false)
        val activity = startActivitySync(allAppsIntent())
        try {
            try {
                await("All apps did not open") {
                    activity.hasWindowFocus() && activity.findViewById<View>(R.id.allApps).isShown &&
                        activity.findViewById<ViewGroup>(R.id.allAppsGrid).childCount > 0
                }
            } catch (e: IllegalStateException) {
                var details = ""
                runOnMainSync {
                    details = "All apps state: action=${activity.intent.action}, focus=${activity.hasWindowFocus()}, " +
                        "drawer=${activity.findViewById<View>(R.id.allApps).visibility}, settings=${activity.findViewById<View>(R.id.settingsScrim).visibility}"
                }
                error(details)
            }
            test(activity)
        } finally {
            val last = monitor.lastActivity
            removeMonitor(monitor)
            runOnMainSync { last?.finish(); activity.finish() }
            waitForIdleSync()
        }
    }

    private fun requestAllApps(activity: Activity) {
        val previous = activity.intent
        runOnMainSync { targetContext.startActivity(allAppsIntent()) }
        await("Remote request did not show All apps") {
            activity.intent !== previous && !activity.intent.getBooleanExtra(Remap.OPEN_ALL_APPS, false) &&
                activity.findViewById<View>(R.id.allApps).isShown
        }
    }

    private fun View.isDescendantOf(parent: View): Boolean =
        this === parent || (this.parent as? View)?.isDescendantOf(parent) == true

    private fun checkInput(id: String?, error: Int?) {
        val activity = startActivitySync(Intent(targetContext, InputActivity::class.java)
            .putExtra("input", id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            waitForIdleSync()
            await("Player did not gain window focus") { activity.hasWindowFocus() }
            runOnMainSync {
                val texts = texts(activity.window.decorView)
                if (error != null) check(targetContext.getString(error) in texts) { "Missing input error: $texts" }
                else check(targetContext.getString(R.string.input_failed) !in texts) { "HDMI validation failed" }
            }
            sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            await("Back did not close the player") { activity.isFinishing || activity.isDestroyed }
        } finally {
            runOnMainSync { activity.finish() }
            waitForIdleSync()
        }
    }

    private fun await(message: String, condition: () -> Boolean) {
        val until = SystemClock.uptimeMillis() + 3_000
        do {
            var done = false
            runOnMainSync { done = condition() }
            if (done) return
            SystemClock.sleep(50)
        } while (SystemClock.uptimeMillis() < until)
        error(message)
    }

    private fun texts(view: View): List<String> = when (view) {
        is TextView -> listOf(view.text.toString())
        is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
        else -> emptyList()
    }
}

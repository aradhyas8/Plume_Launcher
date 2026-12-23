package dev.plume

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import dev.plume.home.holdMenu
import dev.plume.settings.closeLauncherSettings
import dev.plume.settings.renderSettings
import dev.plume.settings.showPanel
import dev.plume.setup.homePopup
import dev.plume.wallpaper.previewWallpaper
import org.xmlpull.v1.XmlPullParser

/**
 * The Back button in every place that uses it: it goes up one step and Home stays on screen. Apps that target Android 16
 * no longer get Back as a key or in onBackPressed there, unless the manifest asks for it, so run this on Android 16 too.
 * -e class dev.plume.BackCheck.
 */
class BackCheck(private val runner: Instrumentation) {
    private val context = runner.targetContext
    private val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)
    private lateinit var home: MainActivity

    /** Runs the checks by name through [test], with the preferences put back after. */
    fun run(test: (String, () -> Unit) -> Unit) {
        val saved = HashMap(prefs.all)
        try {
            val notes = context.packageManager.getPackageInfo(context.packageName, 0).versionName
            prefs.edit().putBoolean("setup_shown", true).putString("seen_notes", notes).putBoolean("isl_access_asked", true)
                .putString("theme_pack", "classic").putString("theme", "dark").remove("lock_pin").commit()
            test("manifestAsksForTheBackKey", ::manifest)
            for ((name, body) in listOf(
                "backOnHomeStays" to ::onHome,
                "backInSettings" to ::settings,
                "backInAllApps" to { overlay("All apps", { home.openAllApps() }) { home.allApps.isShown } },
                "backInRecentApps" to { overlay("Recent apps", { home.openAllApps(recent = true) }) { home.allApps.isShown } },
                "backWhileRearrangingApps" to { overlay("Rearranging apps", { home.homeApps.startEdit(null) }) { home.homeApps.editing } },
                "backWhileEditingTheTopBar" to {
                    overlay("Editing the top bar", { home.homeTop.startTopEdit(home.homeTop.first()!!) }) { home.homeTop.editing }
                },
                "backInAHoldMenu" to {
                    overlay("The hold menu", { home.holdMenu(home.homeApps.first()!!, listOf("One" to {}, "Two" to {})) }) { home.activeMenu != null }
                },
                "backInAPopup" to { overlay("The popup", { home.homePopup(0, "Test", null, null, "First" to {}) }) { home.setupDialog != null } },
                "backInTheWallpaperPreview" to ::wallpaperPreview,
                "backInTheScreensaverPreview" to ::screensaverPreview,
            )) test(name) { open(); body() }
        } finally {
            if (::home.isInitialized) runner.runOnMainSync { home.finish() }
            prefs.edit().clear().apply {
                saved.forEach { (k, v) ->
                    @Suppress("UNCHECKED_CAST")
                    when (v) {
                        is Boolean -> putBoolean(k, v)
                        is Int -> putInt(k, v)
                        is Long -> putLong(k, v)
                        is Float -> putFloat(k, v)
                        is String -> putString(k, v)
                        is Set<*> -> putStringSet(k, v as Set<String>)
                    }
                }
            }.commit()
        }
    }

    /** What makes the rest pass on Android 16, so that a run on an older Android misses it too. */
    private fun manifest() {
        context.assets.openXmlResourceParser("AndroidManifest.xml").use { xml ->
            while (xml.next() != XmlPullParser.END_DOCUMENT) if (xml.eventType == XmlPullParser.START_TAG && xml.name == "application") {
                check(!xml.getAttributeBooleanValue("http://schemas.android.com/apk/res/android", "enableOnBackInvokedCallback", true)) {
                    "The manifest does not turn enableOnBackInvokedCallback off: Back leaves Home on Android 16"
                }
                return
            }
        }
        error("No application in the manifest")
    }

    private fun onHome() {
        repeat(2) { back() }
        stays("Home")
    }

    private fun settings() {
        val title = { home.findViewById<android.widget.TextView>(R.id.settingsTitle).text.toString() }
        main { home.showPanel(); home.renderSettings(0); home.renderSettings(R.string.theme) }
        SystemClock.sleep(SETTLE)
        check(main(title) == context.getString(R.string.section_style)) { "The Style page did not open: ${main(title)}" }
        back()
        await("Back on a settings page did not go up to the main list") { home.settingsScrim.isShown && title() == context.getString(R.string.plume_settings) }
        back()
        await("Back on the main list did not close the settings") { !home.settingsScrim.isShown }
        stays("Settings")
    }

    /** [open]s something over Home that [shown] tells of; one Back closes it, and only it. */
    private fun overlay(what: String, open: () -> Unit, shown: () -> Boolean) {
        main(open)
        await("$what did not open", shown)
        SystemClock.sleep(SETTLE)
        back()
        await("Back did not close: $what") { !shown() }
        stays(what)
    }

    /** Any button ends it, Back too, and the settings behind it come back. */
    private fun wallpaperPreview() {
        var ended = false
        main { home.showPanel(); home.renderSettings(0); home.previewWallpaper("plain:dark") { ended = true } }
        SystemClock.sleep(SETTLE)
        back()
        await("Back did not end the wallpaper preview") { ended && home.wallPreview == null }
        check(main { home.settingsScrim.isShown }) { "Back in the wallpaper preview also closed the settings" }
        stays("The wallpaper preview")
        main { home.closeLauncherSettings() }
    }

    private fun screensaverPreview() {
        val preview = runner.startActivitySync(Intent(context, GalleryPreview::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        await("The screensaver preview has no focus") { preview.hasWindowFocus() }
        back()
        await("Back did not close the screensaver preview") { preview.isFinishing || preview.isDestroyed }
        stays("The screensaver preview")
    }

    /** Home is still there and in front a moment later: Back did not also leave it. */
    private fun stays(what: String) {
        SystemClock.sleep(SETTLE)
        await("$what: Back also left Home") { !home.isFinishing && !home.isDestroyed && home.hasWindowFocus() }
    }

    /** Home in front with nothing open on it: the one from the last check, or a new one when that is gone. */
    private fun open() {
        if (::home.isInitialized && !main { home.isFinishing || home.isDestroyed || !home.hasWindowFocus() || home.settingsScrim.isShown ||
                    home.allApps.isShown || home.homeApps.editing || home.homeTop.editing || home.setupDialog != null }) return
        if (::home.isInitialized) {
            main { home.setupDialog?.dismiss(); home.activeMenu?.dismiss(); home.finish() }
            await("The old Home stayed") { home.isDestroyed }
        }
        home = runner.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        await("Home has no focus") { home.hasWindowFocus() && home.homeApps.first() != null }
        SystemClock.sleep(SETTLE)
    }

    private fun back() {
        runner.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        runner.waitForIdleSync()
    }

    private fun <T> main(body: () -> T): T {
        var out: Result<T>? = null
        runner.runOnMainSync { out = runCatching(body) }
        return out!!.getOrThrow()
    }

    private fun await(what: String, condition: () -> Boolean) {
        val until = SystemClock.uptimeMillis() + 5_000
        while (!main(condition)) {
            check(SystemClock.uptimeMillis() < until) { what }
            SystemClock.sleep(30)
        }
    }

    private companion object {
        const val SETTLE = 600L
    }
}

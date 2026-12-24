package dev.plume

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent

/**
 * The What's new card stays until the user closes it, then never comes back. After an update two things open Home: whoever
 * starts Plume, and [Updated]. On Android 12 that made a second Home screen over the one that had the card.
 * The card needs an updated app, so install the APK two times first. -e class dev.plume.WhatsNewCheck.
 */
class WhatsNewCheck(private val runner: Instrumentation) {
    private val context = runner.targetContext
    private val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)
    private val screens = mutableListOf<MainActivity>()
    @Volatile private var front: MainActivity? = null

    private val watcher = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(a: Activity, state: Bundle?) { if (a is MainActivity) screens.add(a) }
        override fun onActivityResumed(a: Activity) { if (a is MainActivity) front = a }
        override fun onActivityPaused(a: Activity) { if (front === a) front = null }
        override fun onActivityDestroyed(a: Activity) { screens.remove(a) }
        override fun onActivityStarted(a: Activity) {}
        override fun onActivityStopped(a: Activity) {}
        override fun onActivitySaveInstanceState(a: Activity, out: Bundle) {}
    }

    /** Runs the checks by name through [test], with the preferences put back after. */
    fun run(test: (String, () -> Unit) -> Unit) {
        val app = context.applicationContext as Application
        val saved = HashMap(prefs.all)
        app.registerActivityLifecycleCallbacks(watcher)
        try {
            test("cardSurvivesTheUpdateLaunch") { survives("The launch after an update") { Updated().onReceive(context, Intent()) } }
            test("cardSurvivesANewScreen") { survives("A new Home screen") { front!!.recreate() } }
            test("cardReadOnAnotherScreenCloses", ::readElsewhere)
        } finally {
            closeAll()
            app.unregisterActivityLifecycleCallbacks(watcher)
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

    /** The card is open here, and the user closed it on another Home screen: it goes when this one comes back. */
    private fun readElsewhere() {
        updated()
        val home = main { front }!!
        main { home.moveTaskToBack(true) }
        await("Home did not go to the back") { front == null }
        check(main { home.setupDialog != null }) { "Leaving Home closed the card" }
        prefs.edit().putString("seen_notes", context.packageManager.getPackageInfo(context.packageName, 0).versionName).commit()
        open()
        await("The card read on another Home screen is still open") { !card() }
    }

    /** The card opens, [again] opens Home once more, the card is still there; closed once, it is closed everywhere. */
    private fun survives(what: String, again: () -> Unit) {
        updated()
        main(again)
        SystemClock.sleep(SETTLE)
        android.util.Log.i("WhatsNewCheck", "$what: ${main { screens.size }} Home screens")
        await("$what lost the card") { card() }
        runner.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        await("Back did not close the card") { front?.hasWindowFocus() == true && !card() }
        // A Home screen that stayed behind must not bring the card back.
        for (behind in main { screens.filter { it !== front } }) {
            main {
                context.getSystemService(ActivityManager::class.java).appTasks
                    .first { it.taskInfo.id == behind.taskId }.moveToFront()
            }
            await("The Home screen behind did not come back") { front === behind }
            SystemClock.sleep(SETTLE)
            check(!main { card() }) { "The Home screen behind still shows the closed card" }
        }
        closeAll()
        open()
        SystemClock.sleep(SETTLE)
        check(!main { card() }) { "The closed card came back" }
    }

    /** Home as the first launch after an update leaves it: with the card open. */
    private fun updated() {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        check(info.firstInstallTime != info.lastUpdateTime) { "Install the APK two times first: a fresh install has no card" }
        closeAll()
        prefs.edit().clear().putBoolean("setup_shown", true).putBoolean("isl_access_asked", true).putString("seen_notes", "1.7").commit()
        open()
        await("The card did not open after the update") { card() }
    }

    private fun card() = front?.setupDialog?.isShowing == true

    private fun open() {
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        await("Home did not open") { front != null }
    }

    private fun closeAll() {
        main { screens.toList().forEach { it.finish() } }
        await("Home did not close") { screens.isEmpty() }
    }

    private fun await(message: String, condition: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + 10_000
        while (SystemClock.uptimeMillis() < end) {
            if (main(condition)) return
            SystemClock.sleep(50)
        }
        error(message)
    }

    private fun <T> main(body: () -> T): T {
        var result: Result<T>? = null
        runner.runOnMainSync { result = runCatching(body) }
        return result!!.getOrThrow()
    }

    private companion object {
        const val SETTLE = 1_500L
    }
}

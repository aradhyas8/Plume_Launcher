package dev.plume

import android.app.Instrumentation
import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import dev.plume.cue.CueAlerts
import dev.plume.cue.CueOverlay
import dev.plume.cue.CueTimers
import java.util.concurrent.atomic.AtomicInteger

/**
 * Cue on Home and over apps: Back leaves it, and a key only ever acts on the item and the button that were selected, whatever
 * arrives or goes meanwhile. Isolated emulator check: -e class dev.plume.CueFocusCheck. Alerts are made here and handed
 * to [CueAlerts] the way the notification listener does; the timer and the stopwatch are Plume's own.
 */
class CueFocusCheck(private val runner: Instrumentation) {
    private val context = runner.targetContext
    private val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)
    private val opened = AtomicInteger() // how many times an alert's Open ran
    private lateinit var home: MainActivity
    private val cue get() = home.isl.cue

    /** Runs [checks] by name through [test], on one Home screen, with the preferences put back after. */
    fun run(test: (String, () -> Unit) -> Unit) {
        val saved = HashMap(prefs.all)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { opened.incrementAndGet() }
        }
        @Suppress("UnspecifiedRegisterReceiverFlag") // debug only, and the emulators run Android 11
        if (android.os.Build.VERSION.SDK_INT >= 33) context.registerReceiver(receiver, IntentFilter(OPEN), Context.RECEIVER_NOT_EXPORTED)
        else context.registerReceiver(receiver, IntentFilter(OPEN))
        try {
            val notes = context.packageManager.getPackageInfo(context.packageName, 0).versionName
            prefs.edit().putBoolean("setup_shown", true).putString("seen_notes", notes).putBoolean("isl_access_asked", true).putBoolean("isl_tip", true)
                .putBoolean("isl_on", true).putBoolean("isl_alerts", true).putBoolean("isl_sports", false).putLong("isl_alert_ms", 10_000L)
                .putBoolean("isl_overlay", true).putString("isl_alert_privacy", "full").commit()
            // Before Home starts: without this access Home turns "Alerts over apps" off.
            ParcelFileDescriptor.AutoCloseInputStream(runner.uiAutomation.executeShellCommand("appops set ${context.packageName} SYSTEM_ALERT_WINDOW allow"))
                .use { it.readBytes() }
            home = runner.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            await("Home has no focus") { home.hasWindowFocus() && home.homeApps.first() != null }
            for ((name, body) in listOf(
                "cueBackReturnsToTheIcon" to ::backToIcon,
                "cueBackFindsARebuiltTile" to ::backToRebuiltTile,
                "cueBackFallsBackWhenTheIconIsGone" to ::backWithoutIcon,
                "cueAlertKeepsTheSelectedButton" to ::alertWhileSelected,
                "cueOpensTheItemThePillShows" to ::opensShownItem,
                "cueRemovedItemRunsNothing" to ::removedItem,
                "cueButtonFollowsItsAction" to ::changedActions,
                "cueRapidKeysStayOnTheItem" to ::rapidKeys,
                "cueOverAppsKeepsTheSelectedButton" to ::overApps, // last: it leaves Home
            )) try {
                test(name) { body() }
            } finally {
                clear()
            }
        } finally {
            if (::home.isInitialized) runner.runOnMainSync { home.finish() }
            context.unregisterReceiver(receiver)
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

    // ---------- Back ----------

    private fun backToIcon() {
        val icon = main { home.homeTop.first()!! }
        openFrom(icon)
        key(KeyEvent.KEYCODE_BACK)
        await("Back left focus on ${main { home.currentFocus }}, not the icon") { home.currentFocus === icon }
        await("Cue stayed open after Back") { !home.isl.cueOpen }
        key(KeyEvent.KEYCODE_BACK)
        check(main { home.currentFocus === icon && !home.isFinishing }) { "A second Back is not Cue's" }
    }

    private fun backToRebuiltTile() {
        val tile = main { home.homeApps.host!!.getChildAt(1)!! }
        val tag = tile.tag
        openFrom(tile)
        main { home.homeApps.renderApps() }
        check(main { !tile.isAttachedToWindow }) { "The row was not rebuilt, so this proves nothing" }
        key(KeyEvent.KEYCODE_BACK)
        await("Back did not find the rebuilt tile") { home.currentFocus !== cue && home.currentFocus?.tag == tag }
    }

    private fun backWithoutIcon() {
        val icon = main { home.homeTop.first()!! }
        openFrom(icon)
        main { icon.visibility = View.GONE }
        try {
            key(KeyEvent.KEYCODE_BACK)
            await("Back had nowhere to go") { home.currentFocus.let { it != null && it !== cue && it !== icon && it.isShown } }
        } finally {
            main { icon.visibility = View.VISIBLE }
        }
    }

    // ---------- the selected item and button ----------

    private fun alertWhileSelected() {
        startBoth()
        pick("timer")
        toButton(1) // Pause
        post(1)
        await("The alert never reached Cue") { home.isl.cueList.any { it.key == alertKey(1) } }
        check(shownKey() == "timer") { "An alert took the open card from the timer: ${shownKey()}" }
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        await("OK did not pause the timer") { timerState() == PAUSED }
        check(opened.get() == 0 && main { home.isl.cueList.any { it.key == alertKey(1) } }) { "OK acted on the alert" }
        val before = main { home.isl.cueItem!!.sub }
        main { CueTimers.resumeTimer(context) }
        await("The selected item stopped updating") { home.isl.cueItem!!.sub != before }
    }

    private fun opensShownItem() {
        // A call is first in Cue's order, but a newer alert takes the pill: selecting the pill opens that alert.
        main { home.homeTop.first()!!.requestFocus() }
        post(1, call = true)
        SystemClock.sleep(20)
        post(2, pkg = "$PKG.two")
        await("The newest alert is not on the pill") { home.isl.cueItem?.key == alertKey(2, "$PKG.two") }
        main { cue.requestFocus() }
        await("Cue did not open") { home.isl.cueOpen }
        check(shownKey() == alertKey(2, "$PKG.two")) { "The pill showed the alert, but ${shownKey()} opened" }
    }

    private fun removedItem() {
        startBoth()
        post(1)
        pick(alertKey(1))
        toButton(0) // Open
        CueAlerts.removed(alertKey(1))
        await("The removed alert stayed") { home.isl.cueItem?.key.let { it != null && it != alertKey(1) } }
        val next = shownKey()
        val timers = timers()
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        SystemClock.sleep(400)
        check(timers() == timers && opened.get() == 0) { "OK meant for the removed alert acted on $next" }
        check(shownKey() == next && lit() >= 0) { "The first OK did not select a button of $next" }
    }

    private fun changedActions() {
        startBoth()
        pick("timer")
        toButton(2) // Stop, the third of three
        main { prefs.edit().putLong("isl_t_end", System.currentTimeMillis() - 1).commit(); CueTimers.init(context) } // the timer ends
        await("The timer did not end") { timerState() == DONE && home.isl.cueItem?.actions?.size == 2 }
        await("Stop is now the first of two buttons, and the cursor is on ${lit()}") { lit() == 0 }
        toButton(1) // +1 min
        main { CueTimers.addTimer(context, 60_000L) } // done, running again: +1 is first of three
        await("+1 is now the first of three buttons, and the cursor is on ${lit()}") { home.isl.cueItem?.actions?.size == 3 && lit() == 0 }
    }

    private fun rapidKeys() {
        startBoth()
        pick("stopwatch")
        val before = timers()
        val keys = intArrayOf(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_LEFT)
        repeat(40) { i ->
            when (i % 4) { 0 -> post(i % 3 + 1, pkg = "$PKG.p$i"); 2 -> CueAlerts.removed(alertKey((i - 2) % 3 + 1, "$PKG.p${i - 2}")) }
            key(keys[i % 4])
            check(main { !cue.isFocused || home.isl.cueItem in home.isl.cueList }) { "Cue shows an item that is gone" }
            check(main { lit() < (home.isl.cueItem?.actions?.size ?: 0) }) { "The cursor is past the last button" }
        }
        check(timers() == before && opened.get() == 0) { "Moving ran an action" }
    }

    // ---------- over apps ----------

    private fun overApps() {
        main { home.moveTaskToBack(true) }
        await("Home stayed in front") { !home.resumed }

        // Its first button goes away: the cursor stays on Open, and OK opens.
        openOverlay(1, PKG, "Snooze")
        key(KeyEvent.KEYCODE_DPAD_RIGHT) // Open
        check(main { overlayLit() } == 1) { "Right did not reach Open" }
        post(1)
        await({ "Open is now the first button, and the cursor is on ${overlayLit()}" }) { overlayLit() == 0 }
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        await("OK did not open the alert") { opened.get() == 1 }
        await("The card stayed after OK") { overlay() == null }

        // The selected button itself goes away: OK selects one and runs nothing.
        openOverlay(2, "$PKG.two", "Snooze") // another app: one app takes the pill once in ten seconds
        post(2, "$PKG.two")
        await({ "The button is gone, and the cursor is on ${overlayLit()}" }) { overlayLit() == -1 }
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        await("OK did not select a button") { overlayLit() == 0 }
        check(opened.get() == 1) { "OK meant for a button that is gone opened the alert" }

        key(KeyEvent.KEYCODE_BACK)
        await("Back did not close the card") { overlay() == null }
    }

    private fun openOverlay(id: Int, pkg: String, action: String) {
        post(id, pkg, action = action)
        await("The alert did not show over the app") { CueOverlay.peeking }
        main { for (a in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) CueOverlay.key(KeyEvent(a, KeyEvent.KEYCODE_DPAD_UP)) }
        await("Up did not open the card") { overlay()?.hasWindowFocus() == true && overlayLit() == 0 }
    }

    private fun overlay() = CueOverlay::class.java.getDeclaredField("root").apply { isAccessible = true }.get(CueOverlay) as View?
    private fun overlayLit() = overlay()?.findViewById<ViewGroup>(R.id.cueActions).lit()

    // ---------- helpers ----------

    private fun startBoth() {
        main {
            home.homeTop.first()!!.requestFocus()
            CueTimers.startStopwatch(context)
            CueTimers.startTimer(context, 10 * 60_000L)
        }
        await("The timers are not on Cue") { home.isl.cueList.size == 2 }
    }

    private fun openFrom(v: View) {
        main { CueTimers.startTimer(context, 10 * 60_000L) }
        await("Cue did not show") { cue.visibility == View.VISIBLE }
        main { check(v.requestFocus() && cue.requestFocus()) { "Focus did not reach Cue" } }
        await("Cue did not open") { home.isl.cueOpen && home.isl.cueWant == null }
    }

    /** Opens Cue and moves over its marks with the remote until [key] shows, then goes down to its buttons. */
    private fun pick(key: String) {
        main { cue.requestFocus() }
        await("Cue did not open") { home.isl.cueOpen && home.isl.cueWant == null }
        repeat(3) { key(KeyEvent.KEYCODE_DPAD_UP) }
        repeat(4) { if (shownKey() != key) key(KeyEvent.KEYCODE_DPAD_LEFT) }
        repeat(4) { if (shownKey() != key) key(KeyEvent.KEYCODE_DPAD_RIGHT) }
        check(shownKey() == key) { "The marks did not reach $key, but ${shownKey()}" }
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        check(main { lit() } == 0) { "Down did not reach the buttons" }
    }

    private fun toButton(at: Int) {
        repeat(4) { val now = main { lit() }; if (now < at) key(KeyEvent.KEYCODE_DPAD_RIGHT) else if (now > at) key(KeyEvent.KEYCODE_DPAD_LEFT) }
        check(main { lit() } == at) { "The cursor did not reach button $at" }
    }

    /** The button that looks selected, or -1. */
    private fun lit() = home.isl.cueActions.lit()
    private fun ViewGroup?.lit() = if (this == null || visibility != View.VISIBLE) -1 else (0 until childCount).indexOfFirst { getChildAt(it).background != null }

    private fun shownKey() = main { home.isl.cueItem?.key }
    private fun timerState() = prefs.getInt("isl_t_state", 0)
    private fun timers() = listOf("isl_t_state", "isl_t_end", "isl_t_total", "isl_w_state", "isl_w_base").map { prefs.all[it] }

    private fun alertKey(id: Int, pkg: String = PKG) = note(id, pkg, false).key

    private fun note(id: Int, pkg: String, call: Boolean, action: String? = null): StatusBarNotification {
        val open = PendingIntent.getBroadcast(context, 0, Intent(OPEN).setPackage(context.packageName), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(context, "none").setSmallIcon(R.drawable.ms_timer).setContentTitle("Alert $id").setContentText("Text")
            .setCategory(if (call) Notification.CATEGORY_CALL else Notification.CATEGORY_MESSAGE).setContentIntent(open)
            .apply { if (action != null) addAction(Notification.Action.Builder(null, action, open).build()) }.build()
        @Suppress("DEPRECATION")
        return StatusBarNotification(pkg, pkg, id, null, 10_000, 0, 0, n, Process.myUserHandle(), System.currentTimeMillis())
    }

    private fun post(id: Int, pkg: String = PKG, call: Boolean = false, action: String? = null) =
        CueAlerts.posted(context, note(id, pkg, call, action), null, NotificationListenerService.INTERRUPTION_FILTER_ALL)

    private fun clear() {
        main {
            home.homeApps.first()?.requestFocus()
            CueTimers.cancelTimer(context)
            CueTimers.resetStopwatch(context)
        }
        CueAlerts.disconnected()
        CueAlerts::class.java.getDeclaredField("lastPeek").apply { isAccessible = true }.let { (it.get(CueAlerts) as MutableMap<*, *>).clear() }
        opened.set(0)
        await("Cue did not empty") { !home.resumed || cue.visibility == View.GONE }
    }

    private fun key(code: Int) {
        runner.sendKeyDownUpSync(code)
        runner.waitForIdleSync()
    }

    private fun <T> main(body: () -> T): T {
        var out: Result<T>? = null
        runner.runOnMainSync { out = runCatching(body) }
        return out!!.getOrThrow()
    }

    private fun await(what: String, condition: () -> Boolean) = await({ what }, condition)

    private fun await(what: () -> String, condition: () -> Boolean) {
        val until = SystemClock.uptimeMillis() + 5_000
        while (!main(condition)) {
            check(SystemClock.uptimeMillis() < until) { what() }
            SystemClock.sleep(30)
        }
    }

    private companion object {
        const val PKG = "test.alerts"
        const val OPEN = "dev.plume.test.CUE_OPEN"
        const val PAUSED = 2
        const val DONE = 3
    }
}

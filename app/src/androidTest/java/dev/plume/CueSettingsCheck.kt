package dev.plume

import dev.plume.cue.CueTimers
import dev.plume.cue.cueGrantHere
import dev.plume.cue.pickCueTimer
import dev.plume.cue.pickLeagueGames
import dev.plume.cue.pickTeams
import dev.plume.setup.homePopup
import dev.plume.settings.closeLauncherSettings
import dev.plume.cue.pickGames
import dev.plume.cue.sportsDays
import android.app.Dialog
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import dev.plume.cue.CueSports
import dev.plume.cue.SPORTS_PIN
import dev.plume.cue.SPORTS_TEAM
import dev.plume.cue.SportsGame
import dev.plume.cue.SportsSide
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLConnection
import java.net.URLStreamHandler
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Isolated emulator check: -e class dev.plume.CueSettingsCheck. Uses a fake ESPN transport and local ADB peer. */
class CueSettingsCheck(private val runner: Instrumentation) {
    private class Response(val body: String?) {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        lateinit var worker: Thread
    }

    private val responses = LinkedBlockingQueue<Response>()

    fun run() = with(runner) {
        URL.setURLStreamHandlerFactory { protocol ->
            if (protocol != "https") null else object : URLStreamHandler() {
                override fun openConnection(url: URL): URLConnection {
                    if (url.host != "site.api.espn.com") throw IOException("Network disabled for Cue check")
                    val response = responses.poll() ?: throw IOException("Unexpected ESPN request")
                    return object : HttpURLConnection(url) {
                        override fun connect() {}
                        override fun disconnect() {}
                        override fun usingProxy() = false
                        override fun getInputStream(): java.io.InputStream {
                            response.worker = Thread.currentThread()
                            response.started.countDown()
                            check(response.release.await(5, TimeUnit.SECONDS)) { "Response was not released" }
                            return ByteArrayInputStream(response.body?.toByteArray() ?: throw IOException("Fixture failure"))
                        }
                    }
                }
            }
        }
        val prefs = targetContext.getSharedPreferences("home", Context.MODE_PRIVATE)
        val saved = listOf("setup_shown", "isl_on", "isl_sports_max", CueSports.PREF_GAMES).associateWith { prefs.all[it] }
        var home: MainActivity? = null
        try {
            prefs.edit().putBoolean("setup_shown", true).putBoolean("isl_on", false).putInt("isl_sports_max", 1)
                .putStringSet(CueSports.PREF_GAMES, emptySet()).commit()
            home = startActivitySync(Intent(targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            val activity = home
            await { activity.hasWindowFocus() }
            checkEmptyCueResets(activity, prefs)
            runOnMainSync { activity.findViewById<View>(R.id.launcherSettings).performClick() }
            checkTimerPage(activity)
            checkLetterJumps(activity)
            checkExpiredGame(activity)
            checkSportsPages(activity)
            checkAdbDismissal(activity)
        } finally {
            runOnMainSync {
                home?.takeUnless { it.isDestroyed }?.let { it.setupDialog?.dismiss(); it.finish() }
            }
            prefs.edit().apply {
                saved.forEach { (key, value) ->
                    when (value) {
                        is Boolean -> putBoolean(key, value)
                        is Int -> putInt(key, value)
                        is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
                        else -> remove(key)
                    }
                }
            }.commit()
        }
    }

    private fun sportsField(name: String) = CueSports::class.java.getDeclaredField(name).apply { isAccessible = true }

    private fun checkTimerPage(activity: MainActivity) = runner.runOnMainSync {
        val rows = activity.findViewById<ViewGroup>(R.id.settingsList)
        val title = activity.findViewById<TextView>(R.id.settingsTitle)
        activity.pickCueTimer()
        check(hasText(rows.getChildAt(0), activity.getString(R.string.isl_timer)))
        check(hasText(rows.getChildAt(1), activity.getString(R.string.isl_stopwatch)))
        check(rows.getChildAt(0).performClick())
        val customIndex = rows.childCount - 1
        check(rows.getChildAt(customIndex).performClick())
        check(title.text == activity.getString(R.string.isl_custom))
        val field = (rows.getChildAt(0) as ViewGroup).getChildAt(0) as EditText
        check(field.inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_NUMBER)
        @Suppress("DEPRECATION")
        activity.onBackPressed()
        check(title.text == activity.getString(R.string.isl_timer))
        check(rows.getChildAt(customIndex).hasFocus()) { "Back did not restore focus to Other length" }
    }

    private fun pick(activity: MainActivity, method: String, list: List<CueSports.Team>? = null, focus: Int = 0) {
        val league = CueSports.LEAGUES.first()
        when (method) {
            "pickTeams" -> activity.pickTeams(league, focus, list) { activity.pickGames() }
            "pickLeagueGames" -> activity.pickLeagueGames(league, focus, null) { activity.pickGames() }
            else -> error("unknown page $method")
        }
    }

    private fun checkLetterJumps(activity: MainActivity) = runner.runOnMainSync {
        @Suppress("UNCHECKED_CAST")
        val boards = sportsField("lastBoard").get(CueSports) as MutableMap<String, List<SportsGame>>
        val key = CueSports.LEAGUES.first().key
        val saved = boards[key]
        try {
            boards[key] = listOf(SportsGame("today", key, System.currentTimeMillis(), "in", false, "", "",
                SportsSide("a", "A", "Alpha", "0", null), SportsSide("b", "B", "Beta", "0", null)))
            val teams = listOf("Alpha", "Beta", "Charlie", "Delta").mapIndexed { i, name ->
                CueSports.Team(('a' + i).toString(), name, name.take(1), null)
            }
            fun jump(from: Int, keyCode: Int, expected: Int) {
                pick(activity, "pickTeams", teams, from)
                activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
                val rows = activity.findViewById<ViewGroup>(R.id.settingsList)
                check(rows.getChildAt(expected).hasFocus()) { "Team jump selected the wrong row" }
            }
            jump(2, KeyEvent.KEYCODE_DPAD_LEFT, 2) // Previous letters contain Today rows only.
            jump(3, KeyEvent.KEYCODE_DPAD_LEFT, 2)
            jump(0, KeyEvent.KEYCODE_DPAD_RIGHT, 2)
            boards[key] = emptyList()
            jump(2, KeyEvent.KEYCODE_DPAD_LEFT, 1)
        } finally {
            if (saved == null) boards.remove(key) else boards[key] = saved
        }
    }

    private fun checkExpiredGame(activity: MainActivity) = runner.runOnMainSync {
        val shown = sportsField("shown")
        val app = sportsField("app")
        val savedShown = shown.get(CueSports)
        val savedApp = app.get(CueSports)
        val now = System.currentTimeMillis()
        val constructor = Class.forName("dev.plume.cue.CueSports\$Shown").declaredConstructors.single().apply { isAccessible = true }
        fun game(id: String, state: String) = SportsGame(id, "football/nfl", now, state, state == "post", "", "",
            SportsSide("a", "A", "Alpha", "1", null), SportsSide("b", "B", "Beta", "0", null))
        try {
            app.set(CueSports, activity.applicationContext)
            shown.set(CueSports, listOf(
                constructor.newInstance(game("expired", "post"), SPORTS_PIN, now, 0L, now),
                constructor.newInstance(game("live", "in"), SPORTS_TEAM, now, 0L, Long.MAX_VALUE)))
            check(CueSports.items(now - 1).single().key == "sports:expired")
            check(CueSports.items(now).single().key == "sports:live") { "Expired game consumed the only slot" }
        } finally {
            shown.set(CueSports, savedShown)
            app.set(CueSports, savedApp)
        }
    }

    private fun checkSportsPages(activity: MainActivity) {
        val teams = """{"sports":[{"leagues":[{"teams":[{"team":{"id":"a","displayName":"Alpha","abbreviation":"A"}}]}]}]}"""
        val games = """{"events":[]}"""
        @Suppress("UNCHECKED_CAST")
        val boards = sportsField("lastBoard").get(CueSports) as MutableMap<String, List<SportsGame>>
        val key = CueSports.LEAGUES.first().key
        val saved = boards[key]
        try {
            boards[key] = emptyList() // Team requests do not need a second scoreboard fetch in this check.
            for (leave in 0..2) {
                for ((method, body) in listOf("pickTeams" to teams, "pickTeams" to null, "pickLeagueGames" to games, "pickLeagueGames" to null)) {
                    val response = Response(body)
                    // fetch() asks one scoreboard per sportsDays day (1 most of the day, 2 around ESPN midnight); a null body fails on the first, so counts as 1.
                    repeat(if (method == "pickLeagueGames" && body != null) sportsDays(System.currentTimeMillis()).size else 1) { responses.add(response) }
                    runner.runOnMainSync { pick(activity, method) }
                    check(response.started.await(3, TimeUnit.SECONDS)) { "Sports request did not start" }
                    runner.runOnMainSync {
                        val rows = activity.findViewById<ViewGroup>(R.id.settingsList)
                        check(rows.childCount == 1 && hasText(rows, activity.getString(R.string.isl_teams_loading))) {
                            "Sports page did not show its loading row"
                        }
                    }
                    when (leave) {
                        1 -> runner.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                        2 -> runner.runOnMainSync {
                            activity.pickGames()
                            activity.closeLauncherSettings()
                            activity.findViewById<View>(R.id.launcherSettings).performClick()
                            activity.pickGames()
                        }
                    }
                    if (leave == 1) runner.runOnMainSync {
                        check(activity.findViewById<TextView>(R.id.settingsTitle).text == activity.getString(R.string.isl_games)) {
                            "Back did not return to Games"
                        }
                    }
                    response.release.countDown()
                    response.worker.join(3_000)
                    check(!response.worker.isAlive) { "Sports request did not finish" }
                    check(responses.isEmpty()) { "Sports fixture did not serve every request" }
                    runner.waitForIdleSync()
                    runner.runOnMainSync {
                        val title = activity.findViewById<TextView>(R.id.settingsTitle).text
                        if (leave == 0) {
                            check(title == CueSports.LEAGUES.first().name)
                            val expected = when {
                                method == "pickTeams" && body != null -> "Alpha"
                                method == "pickTeams" -> activity.getString(R.string.isl_teams_failed)
                                body != null -> activity.getString(R.string.isl_league_none)
                                else -> activity.getString(R.string.isl_games_failed)
                            }
                            check(hasText(activity.findViewById(R.id.settingsList), expected)) { "Active sports response did not update its page" }
                        } else check(title == activity.getString(R.string.isl_games)) { "Abandoned sports callback reopened its page" }
                    }
                }
            }
        } finally {
            if (saved == null) boards.remove(key) else boards[key] = saved
        }
    }

    /** Cue opened, then emptied while open, must come back as a pill: no stale open width or margins. */
    private fun checkEmptyCueResets(activity: MainActivity, prefs: SharedPreferences) {
        val cue = activity.findViewById<View>(R.id.cue)
        val timerMs = 10 * 60_000L
        try {
            // A running timer is the only item: Cue has nothing else on, so emptying it is one cancel.
            runner.runOnMainSync {
                prefs.edit().putBoolean("isl_on", true).commit()
                CueTimers.startTimer(activity.applicationContext, timerMs)
            }
            await { cue.visibility == View.VISIBLE }
            lateinit var rest: IntArray
            runner.runOnMainSync {
                val lp = cue.layoutParams as FrameLayout.LayoutParams
                rest = intArrayOf(lp.width, lp.topMargin, lp.bottomMargin)
            }
            runner.runOnMainSync { cue.requestFocus() }
            await { activity.isl.cueOpen }
            runner.runOnMainSync {
                prefs.edit().putBoolean("isl_on", false).commit()
                CueTimers.cancelTimer(activity.applicationContext)
            }
            await { cue.visibility == View.GONE }
            runner.runOnMainSync {
                prefs.edit().putBoolean("isl_on", true).commit()
                CueTimers.startTimer(activity.applicationContext, timerMs)
            }
            await { cue.visibility == View.VISIBLE }
            runner.runOnMainSync {
                val lp = cue.layoutParams as FrameLayout.LayoutParams
                check(!activity.isl.cueOpen) { "Cue came back open" }
                check(lp.width == rest[0] && lp.topMargin == rest[1] && lp.bottomMargin == rest[2]) {
                    "Cue came back with width/top/bottom ${lp.width}/${lp.topMargin}/${lp.bottomMargin}, rest was ${rest.toList()}"
                }
            }
        } finally {
            runner.runOnMainSync {
                prefs.edit().putBoolean("isl_on", false).commit()
                CueTimers.cancelTimer(activity.applicationContext)
            }
        }
    }

    private fun hasText(view: View, text: String): Boolean = when (view) {
        is TextView -> view.text.toString() == text
        is ViewGroup -> (0 until view.childCount).any { hasText(view.getChildAt(it), text) }
        else -> false
    }

    private fun checkAdbDismissal(activity: MainActivity) {
        // The emulator uses its own transport; this peer never contacts the host or the user's TV.
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = 3_000
            val endpoint = activity::cueAdbEndpoint
            val saved = endpoint.get()
            try {
                runner.runOnMainSync {
                    check(saved == InetSocketAddress("127.0.0.1", 5555))
                    endpoint.set(server.localSocketAddress as InetSocketAddress)
                }
                for (mode in 0..3) {
                    runner.runOnMainSync { activity.cueGrantHere() }
                    server.accept().use { peer ->
                        peer.soTimeout = 3_000
                        lateinit var socket: Socket
                        lateinit var dialog: Dialog
                        runner.runOnMainSync {
                            socket = activity.cueAdbSocket as Socket
                            dialog = activity.setupDialog!!
                            when (mode) {
                                0 -> activity.setupDialog!!.cancel() // Back uses Dialog.cancel().
                                1 -> activity.setupDialog!!.dismiss()
                                2 -> activity.homePopup(0, "Replacement", null, null, "Done" to {})
                                else -> activity.finish()
                            }
                        }
                        await { socket.isClosed }
                        peer.getInputStream().readBytes() // Closing the request must release its blocked read.
                        val worker = Thread.getAllStackTraces().keys.firstOrNull { it.name == "cue-local-adb" }
                        worker?.join(3_000)
                        check(worker?.isAlive != true)
                        runner.waitForIdleSync()
                        runner.runOnMainSync {
                            check(activity.cueAdbSocket == null)
                            check(activity.cueAdbDialog == null)
                            when (mode) {
                                2 -> check(activity.setupDialog?.isShowing == true)
                                3 -> {
                                    check(activity.isDestroyed)
                                    check(!dialog.isShowing && dialog.window?.decorView?.isAttachedToWindow != true) {
                                        "Destroyed activity kept the ADB dialog window"
                                    }
                                }
                                else -> check(activity.setupDialog == null) { "Late ADB result reopened a dismissed sheet" }
                            }
                            if (!activity.isDestroyed) activity.setupDialog?.dismiss()
                        }
                    }
                }
            } finally {
                runner.runOnMainSync { endpoint.set(saved) }
            }
        }
    }

    private fun await(condition: () -> Boolean) {
        val until = SystemClock.uptimeMillis() + 5_000
        do {
            var done = false
            runner.runOnMainSync { done = condition() }
            if (done) return
            SystemClock.sleep(50)
        } while (SystemClock.uptimeMillis() < until)
        error("Cue did not reach the expected state")
    }
}

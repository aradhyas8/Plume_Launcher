package dev.plume.cue

import dev.plume.setup.fireTv
import dev.plume.setup.homePopup
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.cue.CUE_TIMERS
import dev.plume.cue.CueSports
import dev.plume.cue.CueTimers
import dev.plume.cue.appLabel
import dev.plume.cue.cueGrant
import dev.plume.setup.LocalAdb
import dev.plume.ui.dp
import dev.plume.ui.label
import dev.plume.wallpaper.lanAddress
import dev.plume.wallpaper.returnTo
import java.io.IOException
import java.net.Socket
import dev.plume.settings.renderSettings
import dev.plume.ui.DARK_BG
import dev.plume.settings.closeLauncherSettings
import dev.plume.settings.showPage
import dev.plume.settings.page
import dev.plume.MainActivity.RowStyle

// ---------- Cue's settings pages ----------

internal fun MainActivity.listenerOn(): Boolean = if (Build.VERSION.SDK_INT >= 27) getSystemService(android.app.NotificationManager::class.java).isNotificationListenerAccessGranted(isl.mediaAccess)
    else Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(isl.mediaAccess.flattenToString()) == true

// ---------- Cue's access: notification access and drawing over apps ----------
// Plume asks Android whether the TV has each screen, never guesses from the brand. No screen: the ADB sheet.

internal fun MainActivity.listenerScreen() = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
internal fun MainActivity.overlayScreen() = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
internal fun MainActivity.hasScreen(i: Intent) = i.resolveActivity(packageManager) != null
/** Android refuses overlays on low-RAM TVs, whatever the user allows. */
internal fun MainActivity.overlayBlocked() = getSystemService(android.app.ActivityManager::class.java).isLowRamDevice
internal fun MainActivity.overlayOn() = Settings.canDrawOverlays(this)

/** A Cue access row's value: Allowed, Give access (the TV has the screen) or Needs ADB. */
internal fun MainActivity.accessValue(on: Boolean, screen: Intent) =
    getString(if (on) R.string.isl_access_on else if (hasScreen(screen)) R.string.isl_access_off else R.string.isl_access_adb)

/** The TV's own Notification access screen; a TV without one gets the ADB sheet. */
internal fun MainActivity.openListenerAccess() = openAccess(listenerScreen(), R.string.isl_access)

internal fun MainActivity.openAccess(screen: Intent, row: Int) {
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

/** One sheet for both accesses: the TV gives them to itself over its own ADB, or a computer does. */
internal fun MainActivity.cueAdbSheet(body: String? = null) {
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

internal fun MainActivity.cueGrantHere() {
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

internal fun MainActivity.cancelCueAdb() {
    cueAdbSocket?.let { runCatching { it.close() } }
    cueAdbSocket = null
    cueAdbDialog = null
}

internal fun MainActivity.cueAdbComputer() {
    val code = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(10), dp(14), dp(10))
        background = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            setColor(if (dark) DARK_BG else 0xFFE9EBEF.toInt())
        }
        listOfNotNull(lanAddress()?.let { "adb connect $it:5555" }, "adb shell \"${cueGrant(packageName)}\"").forEach {
            addView(label(it, 12f, look).apply { typeface = Typeface.MONOSPACE; maxLines = 3; ellipsize = null; setPadding(0, dp(2), 0, dp(2)) })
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
internal fun MainActivity.pickCueTimer() {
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
internal fun MainActivity.pickAlertApps() {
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
internal fun MainActivity.pickGames(focus: Int = 0) {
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

internal fun MainActivity.gamesChanged() {
    CueSports.start(this)
    isl.show()
}

/** OK on a game row: takes it off Cue, or puts it on (in place of the oldest pick when Cue is full). */
internal fun MainActivity.toggleGame(g: CueSports.NowGame) {
    if (CueSports.pinned(this).any { it.eventId == g.eventId }) CueSports.unpinGame(this, g.eventId)
    else CueSports.pinGame(this, g).firstOrNull()?.let { toast(getString(R.string.isl_game_replaced, CueSports.pinName(this, it) ?: getString(R.string.isl_game))) }
    gamesChanged()
}

/** A list of games to pick from: "On Cue" beside the picked ones, else the league or the start time. */
internal fun MainActivity.showGames(title: String, list: List<CueSports.NowGame>, focus: Int, crumb: String, again: (Int) -> Unit, back: () -> Unit,
                      note: (CueSports.NowGame) -> String? = { null }) {
    val pins = CueSports.pinned(this).map { it.eventId }.toSet()
    showPage(title, list.mapIndexed { i, g ->
        page(g.title, if (g.eventId in pins) getString(R.string.isl_pinned) else note(g) ?: g.leagueName) { toggleGame(g); again(i) }
    }, focus, styles = list.map { RowStyle(logo = it.awayLogo ?: it.homeLogo) }, crumb = crumb, back = back)
}

/** One league's games on now (Live now). [list]: the games Live now already has, else the league is asked again. */
internal fun MainActivity.pickLeagueGames(l: CueSports.League, focus: Int = 0, list: List<CueSports.NowGame>? = null, back: () -> Unit) {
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
internal fun MainActivity.pickLiveNow(focus: Int = 0, list: List<CueSports.LiveLeague>? = CueSports.liveNowKept()) {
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
internal fun MainActivity.pickSport(focus: Int = 0) {
    val groups = CueSports.LEAGUES.filter { it.teams }.groupBy { it.group }
    val mine = CueSports.followed(this).map { "${it.sport}/${it.league}" }
    val pins = CueSports.pinned(this).size
    showPage(getString(R.string.isl_teams), groups.entries.mapIndexed { i, (group, leagues) ->
        val n = mine.count { m -> leagues.any { it.key == m } }
        page(getString(group), if (n == 0) "›" else getString(R.string.n_on, n)) { pickSportLeagues(leagues, i) }
    }, focus, crumb = getString(R.string.isl_games)) { pickGames(pins + 1) }
}

/** One sport's leagues for Your teams: OK opens its teams. */
internal fun MainActivity.pickSportLeagues(leagues: List<CueSports.League>, groupAt: Int, focus: Int = 0) {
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
internal fun MainActivity.pickTeams(l: CueSports.League, focus: Int = 0, list: List<CueSports.Team>? = null, back: () -> Unit) {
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

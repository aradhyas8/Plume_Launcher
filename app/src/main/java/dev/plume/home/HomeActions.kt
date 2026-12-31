package dev.plume.home

import android.provider.Settings
import android.view.View
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.cue.CueTimers
import dev.plume.screensaver.startScreensaver
import dev.plume.settings.closeLauncherSettings
import dev.plume.settings.openLauncherSettings
import dev.plume.settings.showPanel
import dev.plume.settings.unlock
import dev.plume.theme.Act
import dev.plume.theme.Action
import dev.plume.theme.Component

/** Runs [action] as the top bar's icon does; menus open on [from], so a theme needs no top bar. */
internal fun MainActivity.runAction(action: Action, from: View) {
    when (action.act) {
        Act.ALL_APPS -> openAllApps()
        Act.RECENTS -> openAllApps(recent = true)
        Act.INPUTS -> homeTop.showSources(from)
        Act.TIMER -> isl.menu(from)
        Act.NETWORK -> unlock { openSettings(Settings.ACTION_WIFI_SETTINGS) }
        Act.PLUME_SETTINGS -> unlock { openLauncherSettings() }
        Act.TV_SETTINGS -> unlock { openSettings(Settings.ACTION_SETTINGS) }
        Act.SCREENSAVER -> startScreensaver()
        Act.POWER -> homeTop.powerDialog(from)
        Act.NEXT_SHOWS -> homeCards.cycleSource(1, round = true) // one button has no way back
        Act.SET -> parts?.setState(action.state ?: return, action.value ?: return)
        Act.NEXT -> parts?.let { p ->
            val state = p.pack.states.firstOrNull { it.name == action.state } ?: return
            p.setState(state.name, state.values[(state.values.indexOf(p.state(state.name)) + 1) % state.values.size])
        }
        Act.OPEN -> parts?.openPanel(action.state ?: return)
        Act.CLOSE -> parts?.closePanel()
        Act.START_TIMER -> action.value?.toIntOrNull()?.let { isl.startTimer(it) }
        Act.ADD_TIMER -> action.value?.toIntOrNull()?.let { CueTimers.addTimer(this, it * 60_000L) }
        Act.TOGGLE_TIMER -> when (CueTimers.timer(prefs, System.currentTimeMillis())?.state) {
            "running" -> CueTimers.pauseTimer(this)
            "paused" -> CueTimers.resumeTimer(this)
            else -> {}
        }
        Act.STOP_TIMER -> CueTimers.cancelTimer(this)
        Act.CUSTOM_TIMER -> {
            showPanel()
            isl.customTimer(::closeLauncherSettings)
        }
    }
}

/** An action's translated name (null: a theme's own state, named by its control), icon and when it is usable. */
private class ActionMeta(val label: Int?, val icon: Int, val usable: (MainActivity) -> Boolean = { true })

private fun MainActivity.actionMeta(act: Act): ActionMeta = when (act) {
    Act.ALL_APPS -> ActionMeta(R.string.all_apps, R.drawable.ic_apps)
    Act.RECENTS -> ActionMeta(R.string.recent_apps, R.drawable.ic_history)
    Act.INPUTS -> ActionMeta(R.string.sources, R.drawable.ic_sources) { it.homeTop.hasSources() }
    Act.TIMER -> ActionMeta(R.string.isl_timers, R.drawable.ms_timer)
    Act.NETWORK -> ActionMeta(R.string.network_settings, R.drawable.ic_wifi)
    Act.PLUME_SETTINGS -> ActionMeta(R.string.plume_settings, R.drawable.ic_tune)
    Act.TV_SETTINGS -> ActionMeta(R.string.settings, R.drawable.ic_settings)
    Act.SCREENSAVER -> ActionMeta(R.string.screensaver, R.drawable.ms_bedtime)
    Act.POWER -> ActionMeta(R.string.act_power, R.drawable.ic_power)
    Act.NEXT_SHOWS -> ActionMeta(R.string.next_show_list, R.drawable.ms_chevron_right) { it.component(Component.CARDS) != null }
    Act.SET, Act.NEXT, Act.OPEN, Act.CLOSE -> ActionMeta(null, R.drawable.ms_check)
    Act.START_TIMER, Act.ADD_TIMER -> ActionMeta(R.string.isl_timer, R.drawable.ms_timer)
    Act.TOGGLE_TIMER -> ActionMeta(R.string.isl_timer_pause, R.drawable.ic_pause)
    Act.STOP_TIMER -> ActionMeta(R.string.isl_timer_stop, R.drawable.ic_isl_stop)
    Act.CUSTOM_TIMER -> ActionMeta(R.string.isl_custom, R.drawable.ms_timer)
}

/** The existing translated name of the action. */
internal fun MainActivity.actionName(act: Act): String = actionMeta(act).label?.let { getString(it) }.orEmpty()

internal fun MainActivity.actionIcon(act: Act): Int = actionMeta(act).icon

/** openInputs: only with inputs; nextShowList: only with cards. */
internal fun MainActivity.actionUsable(act: Act): Boolean = actionMeta(act).usable(this)

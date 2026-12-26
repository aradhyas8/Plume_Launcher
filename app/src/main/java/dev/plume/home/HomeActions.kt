package dev.plume.home

import android.provider.Settings
import android.view.View
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.screensaver.startScreensaver
import dev.plume.settings.openLauncherSettings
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
        Act.NEXT_SHOWS -> homeCards.cycleSource(1, round = true) // one button has no way back
        Act.SET -> parts?.setState(action.state ?: return, action.value ?: return)
        Act.NEXT -> parts?.let { p ->
            val state = p.pack.states.firstOrNull { it.name == action.state } ?: return
            p.setState(state.name, state.values[(state.values.indexOf(p.state(state.name)) + 1) % state.values.size])
        }
        Act.OPEN -> parts?.openPanel(action.state ?: return)
        Act.CLOSE -> parts?.closePanel()
    }
}

/** The existing translated name of the action. */
internal fun MainActivity.actionName(act: Act): String = when (act) {
    Act.ALL_APPS -> getString(R.string.all_apps)
    Act.RECENTS -> getString(R.string.recent_apps)
    Act.INPUTS -> getString(R.string.sources)
    Act.TIMER -> getString(R.string.isl_timers)
    Act.NETWORK -> getString(R.string.network_settings)
    Act.PLUME_SETTINGS -> getString(R.string.plume_settings)
    Act.TV_SETTINGS -> getString(R.string.settings)
    Act.SCREENSAVER -> getString(R.string.screensaver)
    Act.NEXT_SHOWS -> getString(R.string.next_show_list)
    Act.SET, Act.NEXT, Act.OPEN, Act.CLOSE -> "" // a theme's own state: its control names it
}

internal fun MainActivity.actionIcon(act: Act): Int = when (act) {
    Act.ALL_APPS -> R.drawable.ic_apps
    Act.RECENTS -> R.drawable.ic_history
    Act.INPUTS -> R.drawable.ic_sources
    Act.TIMER -> R.drawable.ms_timer
    Act.NETWORK -> R.drawable.ic_wifi
    Act.PLUME_SETTINGS -> R.drawable.ic_tune
    Act.TV_SETTINGS -> R.drawable.ic_settings
    Act.SCREENSAVER -> R.drawable.ms_bedtime
    Act.NEXT_SHOWS -> R.drawable.ms_chevron_right
    Act.SET, Act.NEXT, Act.OPEN, Act.CLOSE -> R.drawable.ms_check
}

/** openInputs: only with inputs; nextShowList: only with cards. */
internal fun MainActivity.actionUsable(act: Act): Boolean = when (act) {
    Act.INPUTS -> homeTop.hasSources()
    Act.NEXT_SHOWS -> component(Component.CARDS) != null
    else -> true
}

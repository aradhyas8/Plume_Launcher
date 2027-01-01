package dev.plume.setup

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.home.homeFocusable
import dev.plume.wallpaper.loadWallpaper

private val CONFIRM_KEYS = setOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER)
private val PREVIEW_STAGES = listOf(
    SetupStage.WELCOME, SetupStage.ASK, SetupStage.PRESS, SetupStage.PRESS_OK, SetupStage.YOURS,
    SetupStage.GTV_ASK, SetupStage.NOTICE, SetupStage.SWITCH_OFF, SetupStage.FAILED, SetupStage.RESTRICTED,
    SetupStage.ADB, SetupStage.LATER, SetupStage.LATER_DOWN,
)

internal fun MainActivity.currentStageOrInitial(): SetupStage = loadStage(prefs) ?: SetupStage.WELCOME

internal fun MainActivity.setupDevice(): SetupDevice =
    SetupDevice(googleTv(), fireTv(), fromPlay(), sdk())

private fun MainActivity.fromPlay(): Boolean = try {
    val installer = if (Build.VERSION.SDK_INT >= 30) {
        packageManager.getInstallSourceInfo(packageName).installingPackageName
    } else {
        @Suppress("DEPRECATION")
        packageManager.getInstallerPackageName(packageName)
    }
    installer == "com.android.vending"
} catch (e: Exception) {
    false
}

internal fun MainActivity.showSetup(stage: SetupStage = currentStageOrInitial(), photo: SetupPhoto = loadPhoto(prefs)) {
    saveStage(prefs, stage)
    if (stage == SetupStage.RESTRICTED) prefs.edit().putBoolean("setup_tried_restricted", true).apply()
    val overlay = setupOverlay ?: return
    if (stage == SetupStage.SWITCH) {
        overlay.visibility = View.GONE
        layout.content?.visibility = View.VISIBLE
        return
    }
    overlay.visibility = View.VISIBLE
    val hideHome = stage == SetupStage.WELCOME || stage == SetupStage.NOTICE || stage == SetupStage.ADB
    layout.content?.visibility = if (hideHome) View.INVISIBLE else View.VISIBLE
    when (stage) {
        SetupStage.YOURS, SetupStage.LATER -> {
            homeFocusable(true)
            overlay.selectLaterButton(false)
            overlay.render(stage, photo, setupDevice())
            homeApps.first()?.requestFocus()
        }
        SetupStage.LATER_DOWN -> {
            homeFocusable(false)
            currentFocus?.clearFocus()
            overlay.selectLaterButton(true)
            overlay.render(stage, photo, setupDevice())
            overlay.focusFirst()
        }
        SetupStage.PRESS -> {
            homeFocusable(false)
            currentFocus?.clearFocus()
            overlay.selectLaterButton(false)
            overlay.render(stage, photo, setupDevice())
        }
        else -> {
            homeFocusable(false)
            currentFocus?.clearFocus()
            overlay.selectLaterButton(false)
            overlay.render(stage, photo, setupDevice())
            overlay.focusFirst()
        }
    }
}

internal fun MainActivity.hideSetup() {
    setupOverlay?.let {
        if (it.findFocus() != null) it.findFocus()?.clearFocus()
        it.visibility = View.GONE
    }
    layout.content?.visibility = View.VISIBLE
    homeFocusable(true)
}

internal fun MainActivity.setupActive(): Boolean {
    if (setupOverlay?.visibility == View.VISIBLE) return true
    val stage = loadStage(prefs) ?: return false
    return stage == SetupStage.SWITCH || stage == SetupStage.RESTRICTED
}

private fun MainActivity.stageAndShow(stage: SetupStage, photo: SetupPhoto = loadPhoto(prefs)) {
    if (stage == SetupStage.PRESS) prefs.edit().putBoolean("setup_left", false).apply()
    saveStage(prefs, stage)
    showSetup(stage, photo)
}

private fun MainActivity.pauseAndHide() {
    if (loadStage(prefs) != null) pauseSetup(prefs)
    prefs.edit().putBoolean("setup_left", false).putBoolean("setup_waiting_role", false)
        .putBoolean("setup_app_info", false).putBoolean("setup_second_try", false).apply()
    hideSetup()
    homeApps.first()?.requestFocus()
}

private fun MainActivity.finishAndHide() {
    finishSetup(prefs)
    prefs.edit().putBoolean("setup_left", false).putBoolean("setup_waiting_role", false)
        .putBoolean("setup_app_info", false).putBoolean("setup_second_try", false).apply()
    hideSetup()
    homeApps.first()?.requestFocus()
    if (checkSelfPermission(MainActivity.TV_LISTINGS) == PackageManager.PERMISSION_GRANTED) homeCards.refreshWatchNext()
}

private fun MainActivity.dismissLater() {
    laterDone(prefs)
    saveStage(prefs, SetupStage.DONE)
    hideSetup()
    homeApps.first()?.requestFocus()
}

internal fun MainActivity.completeLaterOffer() {
    laterDone(prefs)
    saveStage(prefs, SetupStage.DONE)
    hideSetup()
    homeCards.refreshWatchNext()
    homeApps.first()?.requestFocus()
}

internal fun MainActivity.maybeShowLaterOffer() {
    if (setupActive()) return
    if (settingsScrim.visibility == View.VISIBLE || allApps.visibility == View.VISIBLE || recents.isOpen) return
    val granted = checkSelfPermission(MainActivity.TV_LISTINGS) == PackageManager.PERMISSION_GRANTED
    if (!shouldShowLaterOffer(prefs, granted, prefs.getInt("app_returns", 0))) return
    showSetup(SetupStage.LATER, loadPhoto(prefs))
}

internal fun MainActivity.setupBack(): Boolean {
    val stage = loadStage(prefs) ?: return false
    when (stage) {
        SetupStage.LATER, SetupStage.LATER_DOWN -> dismissLater()
        SetupStage.YOURS -> finishAndHide()
        else -> {
            val target = backTarget(stage, setupDevice())
            if (target == null) pauseAndHide() else stageAndShow(target)
        }
    }
    return true
}

internal fun MainActivity.setupKey(event: KeyEvent): Boolean {
    val stage = loadStage(prefs) ?: return false
    val down = event.action == KeyEvent.ACTION_DOWN
    val first = down && event.repeatCount == 0
    if (event.keyCode == KeyEvent.KEYCODE_BACK) {
        if (first) setupBack()
        return true
    }
    val confirm = event.keyCode in CONFIRM_KEYS
    when (stage) {
        SetupStage.YOURS -> {
            if (down) finishAndHide()
            return true
        }
        SetupStage.WELCOME -> when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (first) onSetupAction(SetupAction.PREV_PHOTO)
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (first) onSetupAction(SetupAction.NEXT_PHOTO)
                return true
            }
            else -> if (confirm) {
                if (first) onSetupAction(SetupAction.BEGIN)
                return true
            }
        }
        SetupStage.PRESS -> {
            if (confirm) {
                if (first) stageAndShow(SetupStage.PRESS_OK)
                return true
            }
            return true
        }
        SetupStage.LATER -> {
            if (event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN && first && inHomeContent(currentFocus)) {
                stageAndShow(SetupStage.LATER_DOWN)
                return true
            }
        }
        SetupStage.LATER_DOWN -> {
            if (event.keyCode == KeyEvent.KEYCODE_DPAD_UP && first) {
                stageAndShow(SetupStage.LATER)
                return true
            }
        }
        else -> {}
    }
    return false
}

private fun MainActivity.inHomeContent(v: View?): Boolean {
    val content = layout.content ?: return false
    var at = v
    while (at != null) {
        if (at === content) return true
        at = at.parent as? View
    }
    return false
}

private fun MainActivity.startSwitch(secondTry: Boolean) {
    prefs.edit().putBoolean("setup_second_try", secondTry).apply()
    saveStage(prefs, SetupStage.SWITCH)
    setupOverlay?.visibility = View.GONE
    layout.content?.visibility = View.VISIBLE
    toast(getString(R.string.setup_switch_hint), long = true, system = true)
    if (!openHomeServiceSettings()) {
        prefs.edit().remove("setup_second_try").apply()
        stageAndShow(SetupStage.ADB)
    }
}

private fun MainActivity.askContinue() {
    if (isDefaultHome() || homeServiceOn()) {
        stageAndShow(SetupStage.PRESS)
        return
    }
    prefs.edit().putBoolean("setup_waiting_role", true).apply()
    saveStage(prefs, SetupStage.ASK)
    makeDefaultHome()
    // makeDefaultHome is shared with Settings; setup returns to its own overlay, not the settings panel.
    prefs.edit().remove("return_settings").remove("return_dream").apply()
}

internal fun MainActivity.onSetupAction(action: SetupAction) {
    val stage = loadStage(prefs) ?: return
    val photo = loadPhoto(prefs)
    when (action) {
        SetupAction.BEGIN -> if (stage == SetupStage.WELCOME) {
            savePhoto(prefs, photo)
            applySetupPhoto(photo)
            stageAndShow(initialStage(setupDevice()), photo)
        }
        SetupAction.PREV_PHOTO -> if (stage == SetupStage.WELCOME) {
            val next = photo.prev()
            savePhoto(prefs, next)
            applySetupPhoto(next)
            showSetup(SetupStage.WELCOME, next)
        }
        SetupAction.NEXT_PHOTO -> if (stage == SetupStage.WELCOME) {
            val next = photo.next()
            savePhoto(prefs, next)
            applySetupPhoto(next)
            showSetup(SetupStage.WELCOME, next)
        }
        SetupAction.CONTINUE -> when (stage) {
            SetupStage.ASK -> askContinue()
            SetupStage.GTV_ASK -> stageAndShow(SetupStage.NOTICE, photo)
            else -> {}
        }
        SetupAction.AGREE -> if (stage == SetupStage.NOTICE) {
            prefs.edit().putBoolean("setup_play_agreed", true).apply()
            startSwitch(secondTry = false)
        }
        SetupAction.NOT_NOW -> when (stage) {
            SetupStage.LATER, SetupStage.LATER_DOWN -> dismissLater()
            else -> pauseAndHide()
        }
        SetupAction.OPEN_ACCESSIBILITY -> when (stage) {
            SetupStage.SWITCH_OFF -> if (homeServiceOn()) stageAndShow(SetupStage.PRESS) else startSwitch(secondTry = true)
            SetupStage.SWITCH -> startSwitch(secondTry = prefs.getBoolean("setup_second_try", false))
            else -> {}
        }
        SetupAction.OPEN_APP_INFO -> if (stage == SetupStage.RESTRICTED) {
            prefs.edit().putBoolean("setup_tried_restricted", true).putBoolean("setup_app_info", true).apply()
            saveStage(prefs, SetupStage.RESTRICTED)
            try {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            } catch (e: Exception) {
                prefs.edit().remove("setup_app_info").apply()
                stageAndShow(SetupStage.ADB, photo)
            }
        }
        SetupAction.NO_MENU -> if (stage == SetupStage.RESTRICTED) stageAndShow(afterRestrictedSkip(), photo)
        SetupAction.TRY_AGAIN -> if (stage == SetupStage.ADB) {
            ensureHomeService()
            if (homeServiceOn()) stageAndShow(SetupStage.PRESS, photo) else showSetup(SetupStage.ADB, photo)
        }
        SetupAction.USE_SWITCH -> if (stage == SetupStage.FAILED) {
            if (googleTv() || setupDevice().fromPlay) stageAndShow(SetupStage.NOTICE, photo) else startSwitch(secondTry = false)
        }
        SetupAction.SHOW_IT -> if (stage == SetupStage.LATER || stage == SetupStage.LATER_DOWN) {
            if (checkSelfPermission(MainActivity.TV_LISTINGS) == PackageManager.PERMISSION_GRANTED) {
                completeLaterOffer()
            } else {
                requestPermissions(arrayOf(MainActivity.TV_LISTINGS), MainActivity.TV_LISTINGS_REQUEST)
            }
        }
    }
}

internal fun MainActivity.setupResumed() {
    val stage = loadStage(prefs) ?: return
    if (prefs.getBoolean("setup_done", false) || prefs.getBoolean("setup_paused", false)) return
    val shown = setupOverlay?.visibility == View.VISIBLE
    when (stage) {
        SetupStage.SWITCH -> {
            val secondTry = prefs.getBoolean("setup_second_try", false)
            val tried = prefs.getBoolean("setup_tried_restricted", false)
            prefs.edit().remove("setup_second_try").apply()
            val next = if (homeServiceOn()) SetupStage.PRESS
                else afterAccessibilityReturn(false, setupDevice(), tried, secondTry)
            stageAndShow(next)
            return
        }
        SetupStage.RESTRICTED -> if (prefs.getBoolean("setup_app_info", false)) {
            prefs.edit().remove("setup_app_info").apply()
            stageAndShow(afterAppInfoReturn(homeServiceOn()))
            return
        }
        SetupStage.PRESS -> if (prefs.getBoolean("setup_left", false)) {
            prefs.edit().putBoolean("setup_left", false).apply()
            stageAndShow(SetupStage.FAILED)
            return
        }
        SetupStage.ASK -> if (prefs.getBoolean("setup_waiting_role", false)) {
            prefs.edit().putBoolean("setup_waiting_role", false).apply()
            stageAndShow(afterAskContinue(isDefaultHome(), homeServiceOn(), setupDevice()))
            return
        }
        else -> {}
    }
    if (!shown) showSetup(stage)
}

internal fun MainActivity.setupHomeIntent(): Boolean {
    if (!setupActive()) return false
    val stage = loadStage(prefs) ?: return false
    if (stage == SetupStage.PRESS || stage == SetupStage.PRESS_OK || stage == SetupStage.ASK) {
        prefs.edit().putBoolean("setup_left", false).apply()
        stageAndShow(SetupStage.YOURS, loadPhoto(prefs))
    }
    return true
}

internal fun MainActivity.setupStopped() {
    if (isChangingConfigurations) return
    if (setupOverlay?.visibility == View.VISIBLE && loadStage(prefs) == SetupStage.PRESS) {
        prefs.edit().putBoolean("setup_left", true).apply()
    }
}

internal fun MainActivity.setupRoleResult() {
    if (!prefs.getBoolean("setup_waiting_role", false)) return
    prefs.edit().putBoolean("setup_waiting_role", false).apply()
    stageAndShow(afterAskContinue(isDefaultHome(), homeServiceOn(), setupDevice()))
}

internal fun MainActivity.startSetupFromSettings(force: Boolean = false) {
    val saved = loadStage(prefs)
    val done = prefs.getBoolean("setup_done", false)
    val stage = if (force || done || saved == null || saved == SetupStage.DONE || saved == SetupStage.WELCOME)
        initialStage(setupDevice()) else saved
    prefs.edit().putBoolean("setup_shown", true).putBoolean("setup_done", false).putBoolean("setup_paused", false)
        .putBoolean("setup_left", false).putBoolean("setup_waiting_role", false).putBoolean("setup_app_info", false)
        .putBoolean("setup_second_try", false).apply()
    val photo = loadPhoto(prefs)
    applySetupPhoto(photo)
    stageAndShow(stage, photo)
}

internal fun MainActivity.applySetupPhoto(photo: SetupPhoto) {
    val choice = "pack:${photo.file}"
    if (prefs.getString("wp_light", null) == choice && prefs.getString("wp_dark", null) == choice) return
    prefs.edit().putString("wp_light", choice).putString("wp_dark", choice).apply()
    loadWallpaper()
}

internal fun MainActivity.previewHomeSetup() {
    previewSetupAt = (previewSetupAt + 1) % PREVIEW_STAGES.size
    val stage = PREVIEW_STAGES[previewSetupAt]
    prefs.edit().putBoolean("setup_shown", true).putBoolean("setup_done", false).putBoolean("setup_paused", false)
        .putBoolean("setup_left", false).putBoolean("setup_waiting_role", false)
        .putBoolean("setup_app_info", false).putBoolean("setup_second_try", false).apply()
    showSetup(stage, loadPhoto(prefs))
}

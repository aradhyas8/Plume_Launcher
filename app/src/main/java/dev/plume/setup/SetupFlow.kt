package dev.plume.setup

import android.content.SharedPreferences

internal enum class SetupStage {
    WELCOME, ASK, PRESS, PRESS_OK, YOURS, GTV_ASK, NOTICE, SWITCH, SWITCH_OFF,
    FAILED, RESTRICTED, ADB, DONE, LATER, LATER_DOWN
}

internal enum class SetupPhoto(val file: String, val label: String) {
    ARCTIC("05_Arctic_Aurora.webp", "Arctic Aurora"),
    RIDGE("10_Moonlit_Ridge.webp", "Moonlit Ridge"),
    DUSK("03_Coastal_Dusk.webp", "Coastal Dusk");

    fun next(): SetupPhoto = entries[(ordinal + 1) % entries.size]
    fun prev(): SetupPhoto = entries[(ordinal + entries.size - 1) % entries.size]
}

internal data class SetupDevice(val googleTv: Boolean, val fireTv: Boolean, val fromPlay: Boolean, val sdk: Int)

private const val KEY_STAGE = "setup_stage"
private const val KEY_PHOTO = "setup_photo"
private const val KEY_PAUSED = "setup_paused"
private const val KEY_DONE = "setup_done"
private const val KEY_SHOWN = "setup_shown"
private const val KEY_LATER_DONE = "later_done"
private const val KEY_RETURNS = "app_returns"

internal fun setupShouldAutoStart(prefs: SharedPreferences): Boolean =
    !prefs.getBoolean(KEY_DONE, false) && !prefs.getBoolean(KEY_PAUSED, false) &&
        (!prefs.getBoolean(KEY_SHOWN, false) || loadStage(prefs) != null)

// Existing installs with Home already set must not auto-start onboarding on update; a saved stage still resumes.
internal fun setupShouldAutoStart(prefs: SharedPreferences, homeSetUp: Boolean): Boolean =
    setupShouldAutoStart(prefs) && (loadStage(prefs) != null || !homeSetUp)

internal fun isHomeTest(stage: SetupStage): Boolean =
    stage == SetupStage.PRESS || stage == SetupStage.PRESS_OK

internal fun setupAutoStartStage(prefs: SharedPreferences): SetupStage {
    val saved = loadStage(prefs)
    return when {
        saved == null -> SetupStage.WELCOME
        isHomeTest(saved) && prefs.getBoolean("setup_left", false) -> SetupStage.FAILED
        else -> saved
    }
}

internal fun homeIntentStage(stage: SetupStage): SetupStage? =
    if (isHomeTest(stage) || stage == SetupStage.ASK) SetupStage.YOURS else null

internal fun setupLeftOnStop(stage: SetupStage?, overlayVisible: Boolean): Boolean =
    overlayVisible && stage != null && isHomeTest(stage)

internal fun afterSetupLeftReturn(stage: SetupStage, left: Boolean): SetupStage? =
    if (isHomeTest(stage) && left) SetupStage.FAILED else null

internal fun startSetupStage(saved: SetupStage?, done: Boolean, force: Boolean, device: SetupDevice): SetupStage =
    if (force || done || saved == null || saved == SetupStage.DONE || saved == SetupStage.WELCOME)
        initialStage(device) else saved

internal fun resetSetupForStart(prefs: SharedPreferences) {
    prefs.edit().putBoolean(KEY_SHOWN, true).putBoolean(KEY_DONE, false).putBoolean(KEY_PAUSED, false)
        .putBoolean("setup_left", false).putBoolean("setup_waiting_role", false).putBoolean("setup_app_info", false)
        .putBoolean("setup_second_try", false).putBoolean("setup_tried_restricted", false).apply()
}

internal fun initialStage(device: SetupDevice): SetupStage =
    if (device.googleTv) SetupStage.GTV_ASK else SetupStage.ASK

internal fun loadStage(prefs: SharedPreferences): SetupStage? =
    prefs.getString(KEY_STAGE, null)?.let { name -> SetupStage.entries.firstOrNull { it.name == name } }

internal fun saveStage(prefs: SharedPreferences, stage: SetupStage) {
    prefs.edit().putString(KEY_STAGE, stage.name).apply()
}

internal fun loadPhoto(prefs: SharedPreferences): SetupPhoto =
    prefs.getString(KEY_PHOTO, null)?.let { name ->
        SetupPhoto.entries.firstOrNull { it.name == name || it.file == name }
    } ?: SetupPhoto.ARCTIC

internal fun savePhoto(prefs: SharedPreferences, photo: SetupPhoto) {
    prefs.edit().putString(KEY_PHOTO, photo.name).apply()
}

internal fun afterAskContinue(defaultHome: Boolean, serviceOn: Boolean, device: SetupDevice): SetupStage =
    if (defaultHome || serviceOn) SetupStage.PRESS else SetupStage.FAILED

internal fun afterAccessibilityReturn(
    serviceOn: Boolean,
    device: SetupDevice,
    restrictedTried: Boolean,
    secondTry: Boolean,
): SetupStage = when {
    serviceOn -> SetupStage.PRESS
    !secondTry -> SetupStage.SWITCH_OFF
    device.sdk >= 33 && !restrictedTried -> SetupStage.RESTRICTED
    else -> SetupStage.ADB
}

internal fun afterAppInfoReturn(serviceOn: Boolean): SetupStage =
    if (serviceOn) SetupStage.PRESS else SetupStage.SWITCH_OFF

internal fun afterRestrictedSkip(): SetupStage = SetupStage.ADB

internal fun backTarget(stage: SetupStage, device: SetupDevice): SetupStage? = when (stage) {
    SetupStage.WELCOME -> null
    SetupStage.ASK -> SetupStage.WELCOME
    SetupStage.PRESS -> SetupStage.ASK
    SetupStage.PRESS_OK -> SetupStage.PRESS
    SetupStage.GTV_ASK -> SetupStage.WELCOME
    SetupStage.NOTICE -> SetupStage.GTV_ASK
    SetupStage.SWITCH -> SetupStage.GTV_ASK
    SetupStage.SWITCH_OFF -> if (device.googleTv) SetupStage.GTV_ASK else SetupStage.ASK
    SetupStage.FAILED -> SetupStage.ASK
    SetupStage.RESTRICTED -> SetupStage.SWITCH_OFF
    SetupStage.ADB -> SetupStage.SWITCH_OFF
    SetupStage.YOURS, SetupStage.DONE, SetupStage.LATER, SetupStage.LATER_DOWN -> null
}

internal fun pauseSetup(prefs: SharedPreferences) {
    prefs.edit().putBoolean(KEY_PAUSED, true).apply()
}

internal fun finishSetup(prefs: SharedPreferences) {
    prefs.edit().putBoolean(KEY_DONE, true).putBoolean(KEY_PAUSED, false)
        .putString(KEY_STAGE, SetupStage.DONE.name).apply()
}

internal fun shouldShowLaterOffer(prefs: SharedPreferences, permissionGranted: Boolean, returns: Int): Boolean =
    prefs.getBoolean(KEY_DONE, false) && !prefs.getBoolean(KEY_LATER_DONE, false) &&
        !permissionGranted && returns >= 2

internal fun laterDone(prefs: SharedPreferences) {
    prefs.edit().putBoolean(KEY_LATER_DONE, true).apply()
}

internal fun isAppReturn(
    appReturnPending: Boolean,
    openedFrom: Boolean,
    returnKey: String?,
    launchPending: Boolean,
): Boolean = appReturnPending || openedFrom || returnKey != null || launchPending

internal fun recordAppReturn(prefs: SharedPreferences): Int =
    (prefs.getInt(KEY_RETURNS, 0) + 1).also { prefs.edit().putInt(KEY_RETURNS, it).apply() }

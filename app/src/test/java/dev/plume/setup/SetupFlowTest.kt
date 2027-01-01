package dev.plume.setup

import dev.plume.FakePrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupFlowTest {
    private val stock30 = SetupDevice(googleTv = false, fireTv = false, fromPlay = false, sdk = 30)
    private val stock33 = SetupDevice(googleTv = false, fireTv = false, fromPlay = false, sdk = 33)
    private val stock34 = SetupDevice(googleTv = false, fireTv = false, fromPlay = false, sdk = 34)
    private val googleTv = SetupDevice(googleTv = true, fireTv = false, fromPlay = true, sdk = 34)
    private val fireTv = SetupDevice(googleTv = false, fireTv = true, fromPlay = false, sdk = 30)

    @Test fun autoStartMatrix() {
        assertTrue(setupShouldAutoStart(FakePrefs()))

        val existing = FakePrefs().apply { values["setup_shown"] = true }
        assertFalse(setupShouldAutoStart(existing))

        val freshShown = FakePrefs().apply {
            values["setup_shown"] = true
            values["setup_stage"] = SetupStage.WELCOME.name
        }
        assertTrue(setupShouldAutoStart(freshShown))

        val crashedMidPress = FakePrefs().apply {
            values["setup_shown"] = true
            values["setup_stage"] = SetupStage.PRESS.name
        }
        assertTrue(setupShouldAutoStart(crashedMidPress))

        val paused = FakePrefs().apply {
            values["setup_shown"] = true
            values["setup_paused"] = true
            values["setup_stage"] = SetupStage.WELCOME.name
        }
        assertFalse(setupShouldAutoStart(paused))

        val done = FakePrefs().apply {
            values["setup_shown"] = true
            values["setup_done"] = true
            values["setup_stage"] = SetupStage.DONE.name
        }
        assertFalse(setupShouldAutoStart(done))

        val pausedNew = FakePrefs().apply {
            values["setup_paused"] = true
            values["setup_stage"] = SetupStage.ASK.name
        }
        assertFalse(setupShouldAutoStart(pausedNew))
    }

    @Test fun stageRoundTripAndInvalid() {
        val prefs = FakePrefs()
        assertNull(loadStage(prefs))
        saveStage(prefs, SetupStage.RESTRICTED)
        assertEquals(SetupStage.RESTRICTED, loadStage(prefs))
        prefs.values["setup_stage"] = "BOGUS"
        assertNull(loadStage(prefs))
    }

    @Test fun initialStageByDevice() {
        assertEquals(SetupStage.ASK, initialStage(stock34))
        assertEquals(SetupStage.ASK, initialStage(fireTv))
        assertEquals(SetupStage.GTV_ASK, initialStage(googleTv))
    }

    @Test fun photoCycleAndPersistence() {
        assertEquals(SetupPhoto.RIDGE, SetupPhoto.ARCTIC.next())
        assertEquals(SetupPhoto.DUSK, SetupPhoto.RIDGE.next())
        assertEquals(SetupPhoto.ARCTIC, SetupPhoto.DUSK.next())
        assertEquals(SetupPhoto.DUSK, SetupPhoto.ARCTIC.prev())
        assertEquals(SetupPhoto.RIDGE, SetupPhoto.DUSK.prev())
        assertEquals(SetupPhoto.ARCTIC, SetupPhoto.RIDGE.prev())

        val prefs = FakePrefs()
        assertEquals(SetupPhoto.ARCTIC, loadPhoto(prefs))
        savePhoto(prefs, SetupPhoto.DUSK)
        assertEquals("DUSK", prefs.getString("setup_photo", null))
        assertEquals(SetupPhoto.DUSK, loadPhoto(prefs))
        prefs.values["setup_photo"] = "NOPE"
        assertEquals(SetupPhoto.ARCTIC, loadPhoto(prefs))
    }

    @Test fun afterAskContinue() {
        assertEquals(SetupStage.PRESS, afterAskContinue(defaultHome = true, serviceOn = false, device = stock34))
        assertEquals(SetupStage.PRESS, afterAskContinue(defaultHome = false, serviceOn = true, device = googleTv))
        assertEquals(SetupStage.FAILED, afterAskContinue(defaultHome = false, serviceOn = false, device = stock34))
        assertEquals(SetupStage.FAILED, afterAskContinue(defaultHome = false, serviceOn = false, device = fireTv))
    }

    @Test fun afterAccessibilityReturn() {
        assertEquals(SetupStage.PRESS, afterAccessibilityReturn(true, stock34, restrictedTried = false, secondTry = false))
        assertEquals(SetupStage.SWITCH_OFF, afterAccessibilityReturn(false, stock34, restrictedTried = false, secondTry = false))
        assertEquals(SetupStage.SWITCH_OFF, afterAccessibilityReturn(false, googleTv, restrictedTried = false, secondTry = false))

        // First retry from SWITCH_OFF: SDK 33+ and not yet tried restricted -> RESTRICTED.
        assertEquals(SetupStage.RESTRICTED, afterAccessibilityReturn(false, stock33, restrictedTried = false, secondTry = true))
        assertEquals(SetupStage.RESTRICTED, afterAccessibilityReturn(false, stock34, restrictedTried = false, secondTry = true))
        assertEquals(SetupStage.RESTRICTED, afterAccessibilityReturn(false, googleTv, restrictedTried = false, secondTry = true))

        // SDK below 33 -> ADB.
        assertEquals(SetupStage.ADB, afterAccessibilityReturn(false, stock30, restrictedTried = false, secondTry = true))
        // Already tried restricted -> ADB.
        assertEquals(SetupStage.ADB, afterAccessibilityReturn(false, stock34, restrictedTried = true, secondTry = true))
        assertEquals(SetupStage.ADB, afterAccessibilityReturn(false, stock30, restrictedTried = true, secondTry = true))
    }

    @Test fun afterAppInfoReturnAndRestrictedSkip() {
        assertEquals(SetupStage.PRESS, afterAppInfoReturn(true))
        assertEquals(SetupStage.SWITCH_OFF, afterAppInfoReturn(false))
        assertEquals(SetupStage.ADB, afterRestrictedSkip())
    }

    @Test fun backTargets() {
        assertNull(backTarget(SetupStage.WELCOME, stock34))
        assertEquals(SetupStage.WELCOME, backTarget(SetupStage.ASK, stock34))
        assertEquals(SetupStage.ASK, backTarget(SetupStage.PRESS, stock34))
        assertEquals(SetupStage.PRESS, backTarget(SetupStage.PRESS_OK, stock34))
        assertEquals(SetupStage.WELCOME, backTarget(SetupStage.GTV_ASK, googleTv))
        assertEquals(SetupStage.GTV_ASK, backTarget(SetupStage.NOTICE, googleTv))
        assertEquals(SetupStage.ASK, backTarget(SetupStage.SWITCH_OFF, stock34))
        assertEquals(SetupStage.GTV_ASK, backTarget(SetupStage.SWITCH_OFF, googleTv))
        assertEquals(SetupStage.ASK, backTarget(SetupStage.FAILED, stock34))
        assertEquals(SetupStage.SWITCH_OFF, backTarget(SetupStage.RESTRICTED, stock34))
        assertEquals(SetupStage.SWITCH_OFF, backTarget(SetupStage.ADB, stock34))
        assertNull(backTarget(SetupStage.YOURS, stock34))
        assertNull(backTarget(SetupStage.LATER, stock34))
        assertNull(backTarget(SetupStage.LATER_DOWN, stock34))
        assertNull(backTarget(SetupStage.DONE, stock34))
        assertEquals(SetupStage.GTV_ASK, backTarget(SetupStage.SWITCH, googleTv))
    }

    @Test fun pauseAndFinishPersistence() {
        val prefs = FakePrefs()
        savePhoto(prefs, SetupPhoto.RIDGE)
        saveStage(prefs, SetupStage.PRESS)
        pauseSetup(prefs)
        assertTrue(prefs.getBoolean("setup_paused", false))
        assertFalse(prefs.getBoolean("setup_done", false))
        assertEquals(SetupStage.PRESS.name, prefs.getString("setup_stage", null))
        assertEquals("RIDGE", prefs.getString("setup_photo", null))

        finishSetup(prefs)
        assertTrue(prefs.getBoolean("setup_done", false))
        assertFalse(prefs.getBoolean("setup_paused", true))
        assertEquals("DONE", prefs.getString("setup_stage", null))
        assertEquals("RIDGE", prefs.getString("setup_photo", null))
    }

    @Test fun laterOfferGate() {
        val prefs = FakePrefs()
        // Not after setup done.
        assertFalse(shouldShowLaterOffer(prefs, permissionGranted = false, returns = 5))
        prefs.edit().putBoolean("setup_done", true).apply()
        // Never on first return, only from second.
        assertFalse(shouldShowLaterOffer(prefs, permissionGranted = false, returns = 0))
        assertFalse(shouldShowLaterOffer(prefs, permissionGranted = false, returns = 1))
        assertTrue(shouldShowLaterOffer(prefs, permissionGranted = false, returns = 2))
        assertTrue(shouldShowLaterOffer(prefs, permissionGranted = false, returns = 3))
        // Granted or later_done: never.
        assertFalse(shouldShowLaterOffer(prefs, permissionGranted = true, returns = 2))
        laterDone(prefs)
        assertFalse(shouldShowLaterOffer(prefs, permissionGranted = false, returns = 2))
    }

    @Test fun laterDoneMarksDone() {
        val prefs = FakePrefs()
        assertFalse(prefs.getBoolean("later_done", false))
        laterDone(prefs)
        assertTrue(prefs.getBoolean("later_done", false))
    }

    @Test fun appReturnWithNoFocusStillCounts() {
        assertTrue(isAppReturn(appReturnPending = true, openedFrom = false, returnKey = null, launchPending = false))
        assertTrue(isAppReturn(appReturnPending = false, openedFrom = true, returnKey = null, launchPending = false))
        assertTrue(isAppReturn(appReturnPending = false, openedFrom = false, returnKey = "pkg", launchPending = false))
        assertTrue(isAppReturn(appReturnPending = false, openedFrom = false, returnKey = null, launchPending = true))
        assertFalse(isAppReturn(appReturnPending = false, openedFrom = false, returnKey = null, launchPending = false))
    }

    @Test fun appReturnsDriveLaterOffer() {
        val prefs = FakePrefs()
        prefs.edit().putBoolean("setup_done", true).apply()
        assertEquals(1, recordAppReturn(prefs))
        assertFalse(shouldShowLaterOffer(prefs, permissionGranted = false, returns = prefs.getInt("app_returns", 0)))
        assertEquals(2, recordAppReturn(prefs))
        assertTrue(shouldShowLaterOffer(prefs, permissionGranted = false, returns = prefs.getInt("app_returns", 0)))
    }

    @Test fun laterOfferGrantOrDismissMarksDone() {
        val prefs = FakePrefs()
        prefs.edit().putBoolean("setup_done", true).apply()
        recordAppReturn(prefs)
        recordAppReturn(prefs)
        // Permission callback (granted or denied) marks the offer done and it never comes back.
        laterDone(prefs)
        assertTrue(prefs.getBoolean("later_done", false))
        assertFalse(shouldShowLaterOffer(prefs, permissionGranted = true, returns = 2))
        assertFalse(shouldShowLaterOffer(prefs, permissionGranted = false, returns = 2))
    }

    @Test fun existingHomeSuppressedButMidFlowResumes() {
        // Existing install with Home already set and setup_shown never written: no auto-start on update.
        val oldUser = FakePrefs()
        assertTrue(setupShouldAutoStart(oldUser))
        assertFalse(setupShouldAutoStart(oldUser, homeSetUp = true))
        assertTrue(setupShouldAutoStart(oldUser, homeSetUp = false))

        val shownOld = FakePrefs().apply { values["setup_shown"] = true }
        assertFalse(setupShouldAutoStart(shownOld, homeSetUp = true))

        // Mid-flow resume still starts even with Home already set.
        val mid = FakePrefs().apply {
            values["setup_shown"] = true
            values["setup_stage"] = SetupStage.ASK.name
        }
        assertTrue(setupShouldAutoStart(mid, homeSetUp = true))
        assertEquals(SetupStage.ASK, setupAutoStartStage(mid))

        // A paused mid-flow setup does not auto-start.
        pauseSetup(mid)
        assertFalse(setupShouldAutoStart(mid, homeSetUp = true))
    }

    @Test fun autoStartStageResolvesSavedAndStopped() {
        assertEquals(SetupStage.WELCOME, setupAutoStartStage(FakePrefs()))
        val saved = FakePrefs().apply { values["setup_stage"] = SetupStage.PRESS.name }
        assertEquals(SetupStage.PRESS, setupAutoStartStage(saved))
        saved.edit().putBoolean("setup_left", true).apply()
        assertEquals(SetupStage.FAILED, setupAutoStartStage(saved))

        val pressOk = FakePrefs().apply {
            values["setup_stage"] = SetupStage.PRESS_OK.name
            values["setup_left"] = true
        }
        assertEquals(SetupStage.FAILED, setupAutoStartStage(pressOk))
    }

    @Test fun homeIntentDecision() {
        assertEquals(SetupStage.YOURS, homeIntentStage(SetupStage.PRESS))
        assertEquals(SetupStage.YOURS, homeIntentStage(SetupStage.PRESS_OK))
        assertEquals(SetupStage.YOURS, homeIntentStage(SetupStage.ASK))
        assertNull(homeIntentStage(SetupStage.WELCOME))
        assertNull(homeIntentStage(SetupStage.FAILED))
        assertNull(homeIntentStage(SetupStage.NOTICE))
    }

    @Test fun stopDuringPressFailsOnReturn() {
        assertTrue(setupLeftOnStop(SetupStage.PRESS, overlayVisible = true))
        assertFalse(setupLeftOnStop(SetupStage.PRESS, overlayVisible = false))
        assertFalse(setupLeftOnStop(SetupStage.ASK, overlayVisible = true))
        assertFalse(setupLeftOnStop(null, overlayVisible = true))
        assertEquals(SetupStage.FAILED, afterSetupLeftReturn(SetupStage.PRESS, left = true))
        assertNull(afterSetupLeftReturn(SetupStage.PRESS, left = false))
        assertNull(afterSetupLeftReturn(SetupStage.ASK, left = true))

        assertTrue(setupLeftOnStop(SetupStage.PRESS_OK, overlayVisible = true))
        assertFalse(setupLeftOnStop(SetupStage.PRESS_OK, overlayVisible = false))
        assertEquals(SetupStage.FAILED, afterSetupLeftReturn(SetupStage.PRESS_OK, left = true))
        assertNull(afterSetupLeftReturn(SetupStage.PRESS_OK, left = false))
    }

    @Test fun startSetupFromSettingsStageDecision() {
        // Done, forced, missing or WELCOME start at the device's initial stage.
        assertEquals(SetupStage.ASK, startSetupStage(null, done = false, force = false, device = stock34))
        assertEquals(SetupStage.GTV_ASK, startSetupStage(null, done = false, force = false, device = googleTv))
        assertEquals(SetupStage.ASK, startSetupStage(SetupStage.DONE, done = true, force = false, device = stock34))
        assertEquals(SetupStage.ASK, startSetupStage(SetupStage.WELCOME, done = false, force = false, device = stock34))
        assertEquals(SetupStage.ASK, startSetupStage(SetupStage.ADB, done = false, force = true, device = stock34))
        // Unfinished stage resumes when not forced.
        assertEquals(SetupStage.ADB, startSetupStage(SetupStage.ADB, done = false, force = false, device = stock34))
        assertEquals(SetupStage.RESTRICTED, startSetupStage(SetupStage.RESTRICTED, done = false, force = false, device = stock34))
    }

    @Test fun resetSetupForStartClearsTransientFlags() {
        val prefs = FakePrefs().apply {
            values["setup_tried_restricted"] = true
            values["setup_left"] = true
            values["setup_waiting_role"] = true
            values["setup_app_info"] = true
            values["setup_second_try"] = true
            values["setup_photo"] = SetupPhoto.DUSK.name
        }
        resetSetupForStart(prefs)
        assertTrue(prefs.getBoolean("setup_shown", false))
        assertFalse(prefs.getBoolean("setup_done", true))
        assertFalse(prefs.getBoolean("setup_paused", true))
        assertFalse(prefs.getBoolean("setup_tried_restricted", true))
        assertFalse(prefs.getBoolean("setup_left", true))
        assertFalse(prefs.getBoolean("setup_waiting_role", true))
        assertFalse(prefs.getBoolean("setup_app_info", true))
        assertFalse(prefs.getBoolean("setup_second_try", true))
        assertEquals("DUSK", prefs.getString("setup_photo", null))
    }

    @Test fun keysMatchContract() {
        val prefs = FakePrefs()
        saveStage(prefs, SetupStage.ASK)
        savePhoto(prefs, SetupPhoto.DUSK)
        assertTrue(prefs.values.containsKey("setup_stage"))
        assertTrue(prefs.values.containsKey("setup_photo"))
        pauseSetup(prefs)
        assertTrue(prefs.values.containsKey("setup_paused"))
        finishSetup(prefs)
        assertTrue(prefs.values.containsKey("setup_done"))
        laterDone(prefs)
        assertTrue(prefs.values.containsKey("later_done"))
    }
}

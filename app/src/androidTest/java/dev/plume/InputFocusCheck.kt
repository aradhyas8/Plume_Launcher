package dev.plume

import android.annotation.TargetApi
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.TextView
import dev.plume.cue.CueTimers
import dev.plume.home.ClockFormat
import dev.plume.home.editClockFormat
import dev.plume.home.pickCity
import dev.plume.home.pickRowName
import dev.plume.settings.closeLauncherSettings
import dev.plume.settings.hashPin
import dev.plume.settings.pinMatches
import dev.plume.settings.setLock
import dev.plume.settings.showPanel
import dev.plume.settings.unlock
import dev.plume.wallpaper.configureTmdb
import java.io.File

/**
 * What you type in: the PIN boxes and the settings' text fields. The one in use stands out at 3:1 or more, measured on
 * the screen in light and dark with every glass style, and the keys, the masking and the messages work. The wallpaper is
 * a picture made here: the default one is a new photo each day, and the contrast through the glass follows it.
 * Isolated emulator check (Android 11 and later): -e class dev.plume.InputFocusCheck.
 */
class InputFocusCheck(private val runner: Instrumentation) {
    private val context = runner.targetContext
    private val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)
    private lateinit var home: MainActivity
    private val list get() = home.findViewById<ViewGroup>(R.id.settingsList)
    private val boxes get() = (home.pinBox as ViewGroup).let { row -> List(row.childCount) { row.getChildAt(it) as TextView } }

    private val picture = File(context.getExternalFilesDir("wallpapers"), "input-focus-check.png")

    /** Runs the checks by name through [test], with the preferences, the wallpaper and the keyboard setting put back after. */
    fun run(test: (String, () -> Unit) -> Unit) {
        val saved = HashMap(prefs.all)
        val keyboard = shell("settings get secure show_ime_with_hard_keyboard").trim()
        try {
            shell("settings put secure show_ime_with_hard_keyboard 1")
            writePicture()
            for ((name, body) in listOf(
                "inputPinBoxesStandOut" to { everyLook(::pinLook) },
                "inputTextFieldStandsOut" to { everyLook(::fieldLook) },
                "inputPinKeysMoveAndMask" to ::pinKeys,
                "inputPinSetup" to ::pinSetup,
                "inputWrongPin" to ::wrongPin,
                "inputLockout" to ::lockout,
                "inputEveryFieldShowsFocus" to ::everyField,
                "inputTimerSaysWhatIsWrong" to ::timerInput,
                "inputKeyboardLeavesTheFieldLit" to ::keyboard,
            )) test(name) { body() }
        } finally {
            shell(if (keyboard == "null") "settings delete secure show_ime_with_hard_keyboard" else "settings put secure show_ime_with_hard_keyboard $keyboard")
            if (::home.isInitialized) runner.runOnMainSync { CueTimers.cancelTimer(context); home.finish() }
            picture.delete()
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

    private fun writePicture() {
        val image = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        image.eraseColor(0xFF4A5B72.toInt())
        picture.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Could not write the wallpaper" } }
        image.recycle()
    }

    // ---------- how they look ----------

    /** Runs [measure] in light and dark with each glass style and fails with every contrast that is too low. */
    private fun everyLook(measure: () -> List<Pair<String, Pair<Float, Float>>>) {
        val low = ArrayList<String>()
        for (theme in listOf("dark", "light")) for (glass in listOf("off", "frosted", "clear")) {
            open(theme, glass)
            for ((what, got) in measure()) {
                val line = "$theme $glass, $what: %.2f, wants %.1f".format(got.first, got.second)
                if (got.first < got.second) low += line
            }
        }
        check(low.isEmpty()) { low.joinToString("\n") }
    }

    private fun pinLook(): List<Pair<String, Pair<Float, Float>>> {
        page { home.setLock() }
        key(KeyEvent.KEYCODE_5)
        SystemClock.sleep(SETTLE)
        // The first box is filled, the second is in use and the last two are empty.
        val shot = shot()
        val at = main { boxes.map { bounds(it) } }
        fun fill(i: Int) = shot.getPixel(at[i].centerX(), at[i].top + at[i].height() / 8)
        val panel = shot.getPixel((at[2].right + at[3].left) / 2, at[2].centerY())
        val inks = main { boxes.map { it.currentTextColor } }
        // The hint under the boxes; its line is as wide as the page and centred, so its start is bare panel.
        val hint = main { labels().first { it.text.toString() == context.getString(R.string.pin_hint) }.let { it.currentTextColor to it.alpha to bounds(it) } }
        val ground = shot.getPixel(hint.second.left + 2, hint.second.centerY())
        val ink = hint.first.let { (c, a) -> Color.argb((Color.alpha(c) * a).toInt(), Color.red(c), Color.green(c), Color.blue(c)) }
        return listOf(
            "hint on the panel" to (contrast(over(ink, ground), ground) to 4.5f),
            "active box on the panel" to (contrast(fill(1), panel) to 3f),
            "active box and an empty one" to (contrast(fill(1), fill(2)) to 3f),
            "empty box on the panel" to (contrast(fill(3), panel) to 3f),
            "digit in the active box" to (contrast(over(inks[1], fill(1)), fill(1)) to 4.5f),
            "dot in a filled box" to (contrast(over(inks[0], fill(0)), fill(0)) to 4.5f),
        )
    }

    private fun fieldLook(): List<Pair<String, Pair<Float, Float>>> {
        timerPage()
        val field = field()
        fun fill(shot: Bitmap, b: Rect) = shot.getPixel(b.right - b.width() / 5, b.centerY())
        fun inks(state: String, fill: Int) = main { listOf(
            "text in the $state field" to (contrast(over(field.currentTextColor, fill), fill) to 4.5f),
            "hint in the $state field" to (contrast(over(field.currentHintTextColor, fill), fill) to 4.5f),
        ) }
        SystemClock.sleep(SETTLE)
        val lit = main { bounds(field) }
        val on = shot().let { fill(it, lit) to it.getPixel(lit.centerX(), lit.top - 4) }
        val out = inks("focused", on.first)
        main { list.getChildAt(1).requestFocus() }
        SystemClock.sleep(SETTLE)
        check(main { bounds(field) } == lit) { "The field moved when it lost focus" }
        val off = fill(shot(), lit)
        return listOf(
            "focused field on the panel" to (contrast(on.first, on.second) to 3f),
            "focused field and the same one at rest" to (contrast(on.first, off) to 3f),
        ) + out + inks("resting", off)
    }

    // ---------- PIN ----------

    private fun pinKeys() {
        open()
        page { home.setLock() }
        val size = main { boxes.map { bounds(it) } }
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        expect(0, "", "", "", "") // an empty box has to be filled first
        key(KeyEvent.KEYCODE_DPAD_UP)
        key(KeyEvent.KEYCODE_DPAD_UP)
        expect(0, "2", "", "", "")
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        expect(1, DOT, "", "", "")
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        expect(1, DOT, "9", "", "")
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        expect(2, DOT, DOT, "", "")
        key(KeyEvent.KEYCODE_DPAD_LEFT)
        key(KeyEvent.KEYCODE_DPAD_LEFT)
        key(KeyEvent.KEYCODE_DPAD_LEFT)
        expect(0, "2", DOT, "", "")
        check(main { boxes.map { bounds(it) } } == size) { "The boxes moved" }
    }

    private fun pinSetup() {
        open()
        page { home.setLock() }
        type("1234")
        await("The PIN is not asked for again") { title() == context.getString(R.string.enter_again) }
        expect(0, "", "", "", "")
        type("1235")
        await("A different PIN was taken") { title() == context.getString(R.string.choose_pin) }
        check(!prefs.contains("lock_pin")) { "A PIN was stored after two different ones" }
        type("1234")
        await("The PIN is not asked for again") { title() == context.getString(R.string.enter_again) }
        type("1234")
        await("The PIN was not stored") { prefs.getString("lock_pin", null)?.let { pinMatches(it, "1234") } == true }
    }

    private fun wrongPin() {
        prefs.edit().putString("lock_pin", hashPin("1234")).commit()
        open()
        var in_ = false
        page { home.unlockedUntil = 0; home.unlock { in_ = true } }
        val before = main { boxes.map { bounds(it) } }
        type("9999")
        await("Nothing says the PIN is wrong") { shows(context.getString(R.string.wrong_pin)) }
        expect(0, "", "", "", "")
        SystemClock.sleep(SETTLE) // the shake
        check(main { boxes.map { bounds(it) } } == before) { "The message moved the boxes" }
        check(!in_) { "A wrong PIN unlocked" }
        type("1234")
        await("The right PIN did not unlock") { in_ }
    }

    /** Five wrong PINs refuse even the right one for 30 seconds, also on a page opened anew. */
    private fun lockout() {
        prefs.edit().putString("lock_pin", hashPin("1234")).commit()
        open()
        var in_ = false
        val ask = { home.unlockedUntil = 0; home.unlock { in_ = true } }
        page(ask)
        repeat(4) {
            type("9999")
            await("Nothing says PIN ${it + 1} is wrong") { shows(context.getString(R.string.wrong_pin)) }
        }
        type("9999")
        val since = SystemClock.elapsedRealtime()
        await("The fifth wrong PIN does not lock") { shows(context.getString(R.string.too_many_tries, 30)) }
        val message = main { labels().first { it.text.toString() == context.getString(R.string.too_many_tries, 30) } }
        check(main { message.layout.getEllipsisCount(message.lineCount - 1) } == 0) { "The message is cut off" }
        fun refused(where: String) {
            type("1234")
            await("No countdown $where") { (1..30).any { shows(context.getString(R.string.too_many_tries, it)) } }
            check(!in_) { "The right PIN unlocked $where, ${SystemClock.elapsedRealtime() - since} ms into the wait" }
        }
        refused("on the same page")
        main { home.closeLauncherSettings() }
        page(ask)
        refused("on a new page")
        SystemClock.sleep(maxOf(0, since + 28_000 - SystemClock.elapsedRealtime()))
        refused("just before the end")
        SystemClock.sleep(maxOf(0, since + 30_500 - SystemClock.elapsedRealtime()))
        type("1234")
        await("The right PIN did not unlock after the wait") { in_ }
    }

    private fun expect(active: Int, vararg texts: String) {
        val got = main { boxes.map { it.text.toString() } }
        check(got == texts.toList()) { "The boxes show $got, not ${texts.toList()}" }
        // The one in use is the odd one out.
        val fills = main { boxes.map { b -> Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888).also { b.background.draw(android.graphics.Canvas(it)) }.getPixel(b.width / 2, b.height / 8) } }
        check(fills.indices.filter { i -> fills.count { it == fills[i] } == 1 } == listOf(active)) { "Box $active is not the one lit: ${fills.map(Integer::toHexString)}" }
    }

    // ---------- text fields ----------

    private fun everyField() {
        open()
        for ((name, body) in listOf<Pair<String, () -> Unit>>(
            "timer" to { home.isl.customTimer(home::closeLauncherSettings) },
            "city" to { home.pickCity() },
            "row name" to { home.pickRowName() },
            "clock" to { home.editClockFormat(R.string.date_format, ClockFormat.DATE, "EEE d") },
            "TMDB key" to { home.configureTmdb { home.closeLauncherSettings() } },
        )) {
            page(body)
            val field = field()
            main { field.requestFocus() }
            val lit = main { fillOf(field) }
            main { list.getChildAt(1).requestFocus() }
            await("$name: focus stayed in the field") { !field.isFocused }
            val rest = main { fillOf(field) }
            check(lit != rest) { "$name: the field looks the same with and without focus" }
            key(KeyEvent.KEYCODE_DPAD_UP)
            await("$name: Up did not reach the field") { field.isFocused }
            check(main { fillOf(field) } == lit) { "$name: the field is not lit again" }
            main { home.closeLauncherSettings() }
        }
    }

    private fun timerInput() {
        open()
        timerPage()
        val field = field()
        val start = main { bounds(list.getChildAt(1)) }
        val wrong = context.getString(R.string.isl_custom_range)
        for (value in listOf("", "0", "000")) for (byKeyboard in listOf(true, false)) {
            main { field.setText("1"); field.setText(value) }
            await("The message stayed while typing") { !shows(wrong) }
            main { if (byKeyboard) field.onEditorAction(EditorInfo.IME_ACTION_DONE) else list.getChildAt(1).performClick() }
            await("\"$value\" says nothing") { shows(wrong) }
            check(main { bounds(list.getChildAt(1)) } == start) { "The message moved Start" }
            check(prefs.getInt("isl_t_state", 0) == 0) { "\"$value\" started a timer" }
        }
        main { field.setText("999"); list.getChildAt(1).performClick() }
        await("999 minutes did not start") { prefs.getInt("isl_t_state", 0) != 0 && prefs.getLong("isl_t_total", 0) == 999 * 60_000L }
        main { CueTimers.cancelTimer(context) }
    }

    @TargetApi(30)
    private fun keyboard() {
        open()
        timerPage()
        val field = field()
        val lit = main { fillOf(field) }
        fun up() = field.rootWindowInsets.isVisible(WindowInsets.Type.ime())
        if (!main(::up)) key(KeyEvent.KEYCODE_DPAD_CENTER)
        await("OK did not bring the keyboard") { up() }
        main { field.setText("12"); field.setSelection(2) } // the cursor where typing leaves it
        key(KeyEvent.KEYCODE_BACK)
        await("Back did not put the keyboard away") { !up() }
        check(main { field.isFocused && fillOf(field) == lit && field.text.toString() == "12" }) { "Back did more than put the keyboard away" }
        SystemClock.sleep(SETTLE) // it slides out, and still takes keys
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        await("Down did not reach Start") { list.getChildAt(1).isFocused }
        key(KeyEvent.KEYCODE_DPAD_UP)
        await("Up did not go back to the field") { field.isFocused }
    }

    private fun timerPage() = page { home.isl.customTimer(home::closeLauncherSettings) }

    /** Opens the settings on the page that [body] shows, and waits until it stands still. */
    private fun page(body: () -> Unit) {
        main { home.showPanel(); body() }
        SystemClock.sleep(SETTLE)
    }

    private fun field(): EditText {
        fun find(v: View): EditText? = v as? EditText ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }
        return main { find(list)!! }
    }

    private fun fillOf(v: View) = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        .also { v.background.draw(android.graphics.Canvas(it)) }.getPixel(v.width / 2, v.height / 2)

    // ---------- helpers ----------

    /** A new Home in [theme] with [glass], nothing open on it. */
    private fun open(theme: String = "dark", glass: String = "off") {
        if (::home.isInitialized) { runner.runOnMainSync { home.finish() }; await("Home stayed") { home.isDestroyed } }
        val notes = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        prefs.edit().putBoolean("setup_shown", true).putString("seen_notes", notes).putBoolean("isl_access_asked", true).putBoolean("isl_tip", true)
            .putBoolean("isl_on", true).putBoolean("isl_alerts", false).putBoolean("isl_sports", false)
            .putBoolean("wp_shared", true).putString("wp_dark", "file:${picture.name}").putString("wp_light", "file:${picture.name}")
            .putString("theme", theme).putString("glass_style", glass).commit()
        home = runner.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        await("Home has no focus") { home.hasWindowFocus() && home.homeApps.first() != null }
        await("The wallpaper did not load") { home.wpThumb != null && !home.wallpaperFadeRunning }
        SystemClock.sleep(SETTLE) // its glass
    }

    private fun title() = home.findViewById<TextView>(R.id.settingsTitle).text.toString()

    private fun shows(text: String) = labels().any { it.isShown && it.text.toString() == text }

    private fun labels(v: View = list): List<TextView> =
        if (v is ViewGroup) (0 until v.childCount).flatMap { labels(v.getChildAt(it)) } else listOfNotNull(v as? TextView)

    private fun bounds(v: View) = IntArray(2).let { v.getLocationOnScreen(it); Rect(it[0], it[1], it[0] + v.width, it[1] + v.height) }

    private fun shot() = runner.uiAutomation.takeScreenshot().copy(Bitmap.Config.ARGB_8888, false)

    private fun over(ink: Int, ground: Int) = (Color.alpha(ink) / 255f).let { a ->
        Color.rgb((Color.red(ink) * a + Color.red(ground) * (1 - a)).toInt(), (Color.green(ink) * a + Color.green(ground) * (1 - a)).toInt(), (Color.blue(ink) * a + Color.blue(ground) * (1 - a)).toInt())
    }

    private fun contrast(a: Int, b: Int): Float {
        val (x, y) = Color.luminance(a) to Color.luminance(b)
        return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
    }

    private fun type(pin: String) = pin.forEach { key(KeyEvent.KEYCODE_0 + (it - '0')) }

    /** As a remote sends it: Android keeps the arrows of a plain keyboard inside a text field. */
    private fun key(code: Int) {
        val at = SystemClock.uptimeMillis()
        for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) runner.sendKeySync(
            KeyEvent(at, at, action, code, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD or InputDevice.SOURCE_DPAD))
        runner.waitForIdleSync()
    }

    private fun shell(command: String) =
        ParcelFileDescriptor.AutoCloseInputStream(runner.uiAutomation.executeShellCommand(command)).use { it.readBytes().decodeToString() }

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
        const val SETTLE = 700L
        const val DOT = "●"
    }
}

package dev.plume.settings

import android.animation.ObjectAnimator
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.home.rimCard
import dev.plume.settings.hashPin
import dev.plume.settings.pinMatches
import dev.plume.ui.dp
import dev.plume.ui.label
import dev.plume.MainActivity.Companion.PIN_TRIES
import dev.plume.MainActivity.Companion.UNLOCKED_MS
import dev.plume.MainActivity.Companion.PIN_KEYS

// ---------- layout lock ----------
// A PIN in front of Plume settings, the Wi-Fi and Android settings icons, and everything that changes the home
// screen; apps still open as usual. It keeps the layout safe from small hands, it doesn't keep apps from kids:
// voice search and the remote's Settings button get past it, so it's called a layout lock, not parental controls.

internal fun MainActivity.lockOn() = prefs.contains("lock_pin")

internal fun MainActivity.locked() = lockOn() && SystemClock.elapsedRealtime() > unlockedUntil

/** Runs [then] at once when unlocked, otherwise after the right PIN. [back] is where Back goes from the PIN page. */
internal fun MainActivity.unlock(back: (() -> Unit)? = null, then: () -> Unit) {
    if (!locked()) return then()
    if (settingsScrim.visibility != View.VISIBLE) showPanel() // from inside the panel, keep where its focus returns to
    pinPage(getString(R.string.enter_pin), back = back) { pin ->
        val now = SystemClock.elapsedRealtime()
        if (now < pinWaitUntil) return@pinPage getString(R.string.too_many_tries, (pinWaitUntil - now) / 1000 + 1)
        if (!pinMatches(prefs.getString("lock_pin", null)!!, pin)) {
            if (++pinFails < PIN_TRIES) return@pinPage getString(R.string.wrong_pin)
            pinFails = 0
            pinWaitUntil = now + 30_000L
            return@pinPage getString(R.string.too_many_tries, 30)
        }
        pinFails = 0
        unlockedUntil = now + UNLOCKED_MS
        val under = pages.dropLast(1) // the pages below the PIN; if then() opens the panel again, Back still slides left
        closeLauncherSettings()
        then()
        if (settingsScrim.visibility == View.VISIBLE) pages.addAll(0, under)
        null
    }
}

internal fun MainActivity.setLock(): Unit = pinPage(getString(R.string.choose_pin), { renderSettings(R.string.lock_layout) }) { first ->
    pinPage(getString(R.string.enter_again), { renderSettings(R.string.lock_layout) }) { again ->
        if (again != first) {
            toast(getString(R.string.pins_mismatch), long = true)
            setLock()
            return@pinPage null
        }
        prefs.edit().putString("lock_pin", hashPin(first)).apply()
        unlockedUntil = SystemClock.elapsedRealtime() + UNLOCKED_MS // no PIN straight away for the one who set it
        renderSettings(R.string.lock_layout)
        toast(getString(R.string.layout_locked), long = true)
        null
    }
    null
}

/**
 * Four digit boxes: ▲ ▼ change a digit, ◀ ▶ move between boxes, number keys type, OK enters.
 * [done] gets the PIN and returns null when it's accepted, or a message to show before trying again.
 */
internal fun MainActivity.pinPage(title: String, back: (() -> Unit)?, done: (String) -> String?) {
    val digits = arrayOfNulls<Int>(4)
    var at = 0
    val boxes = List(4) { label("", 24f, look).apply { gravity = Gravity.CENTER } }
        val status = label("", 13f, look).apply { gravity = Gravity.CENTER; alpha = 0.6f }
    val row = LinearLayout(this).apply {
        id = View.generateViewId()
        gravity = Gravity.CENTER
        isFocusable = true
        boxes.forEach { addView(it, LinearLayout.LayoutParams(dp(48), dp(56)).apply { marginStart = dp(6); marginEnd = dp(6) }) }
    }
    fun draw() = boxes.forEachIndexed { i, b ->
        // Only the box being changed shows its digit.
        b.text = if (digits[i] == null) "" else if (i == at) digits[i].toString() else "•"
        b.background = GradientDrawable().apply {
            cornerRadius = dp(8).toFloat()
            setColor(Color.WHITE)
            if (i == at) setStroke(dp(2), fg)
        }
        if (dark) b.background = rimCard(dp(8), i == at)
    }
    fun submit() {
        val error = done(digits.joinToString("")) ?: return
        digits.fill(null)
        at = 0
        draw()
        status.text = error
        ObjectAnimator.ofFloat(row, View.TRANSLATION_X, 0f, -dp(12).toFloat(), dp(12).toFloat(), -dp(8).toFloat(), dp(8).toFloat(), 0f).setDuration(300).start()
    }
    row.setOnKeyListener { _, code, e ->
        val digit = when (code) {
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> code - KeyEvent.KEYCODE_0
            in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> code - KeyEvent.KEYCODE_NUMPAD_0
            else -> null
        }
        if (digit == null && code !in PIN_KEYS) return@setOnKeyListener false // Back still leaves
        if (e.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener true
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> digits[at] = ((digits[at] ?: 0) + 1) % 10
            KeyEvent.KEYCODE_DPAD_DOWN -> digits[at] = ((digits[at] ?: 0) + 9) % 10
            KeyEvent.KEYCODE_DPAD_LEFT -> at = maxOf(0, at - 1)
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (digits[at] != null) at = minOf(3, at + 1)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                if (digits.all { it != null }) return@setOnKeyListener true.also { submit() }
                else if (digits[at] != null) at = minOf(3, at + 1)
            else -> {
                digits[at] = digit
                if (at == 3) return@setOnKeyListener true.also { draw(); submit() }
                at++
            }
        }
        draw()
        true
    }
    draw()
    val box = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(16), 0, dp(8))
        addView(row)
        addView(status.apply { setPadding(0, dp(12), 0, 0) })
        addView(label(getString(R.string.pin_hint), 12f, look).apply {
            maxLines = 2
            gravity = Gravity.CENTER
            alpha = 0.6f
            setPadding(0, dp(8), 0, 0)
        })
        if (lockOn()) addView(label(getString(R.string.pin_forgot), 12f, look).apply {
            gravity = Gravity.CENTER
            alpha = 0.6f
            maxLines = 3
            setPadding(0, dp(24), 0, 0)
        })
    }
    showPage(title, emptyList(), top = box, back = back)
    pinBox = row
    row.requestFocus()
}

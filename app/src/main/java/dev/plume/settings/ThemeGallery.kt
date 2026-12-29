package dev.plume.settings

import android.app.Activity
import android.app.Application
import android.app.Dialog
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.DECELERATE
import dev.plume.R
import dev.plume.home.attempt
import dev.plume.home.decodeTheme
import dev.plume.theme.CLASSIC_PACK
import dev.plume.theme.THEME_FAILS
import dev.plume.theme.THEME_PACK
import dev.plume.theme.ThemePack
import dev.plume.theme.themePacks
import dev.plume.ui.dp
import dev.plume.ui.label

/** The page while it is open, for the emulator check; null when closed. */
internal var themesPage: Dialog? = null

private const val ACROSS = 4
private const val GAP = 22

/**
 * Reads the themes on a thread of its own (io can be busy with the wallpaper), then opens the page. It stays closed when
 * the user has left the row that asked for it by then.
 */
internal fun MainActivity.openThemes(force: Boolean = false) {
    if (readingThemes) return // a second OK must not open the page again after it was closed
    readingThemes = true
    val from = currentFocus
    val vocab = themeVocab()
    val inUse = homePack.id
    themeAssets.lookAgain(inUse)
    Thread {
        // The theme on screen never changes its release under it.
        val packs = themePacks(themeAssets.ids(), vocab, { it != inUse && themeAssets.fallBack(it, vocab) }, themeAssets::json)
        ui.post {
            readingThemes = false
            if (resumed && themesPage == null && settingsScrim.visibility == View.VISIBLE &&
                (force || currentFocus === from)) openThemes(packs)
        }
    }.start()
}

/** Every theme with its picture (`themes/<id>/preview.webp`), on one screen. OK uses the one in focus; Back changes nothing. */
internal fun MainActivity.openThemes(packs: List<ThemePack>) {
    val dialog = Dialog(this, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen).apply { setTitle(getString(R.string.themes)) }
    val ground = if (dark) 0xFF101114.toInt() else 0xFFE9ECEF.toInt()
    val premium = if (premiumAvailable()) premiumButton(premiumTitle(this)) { openPremiumPage() } else null
    val list = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(48), dp(40), dp(48), dp(40))
        clipChildren = false
        clipToPadding = false
        val title = label(getString(R.string.themes), 32f, look).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(look.focusInk())
        }
        if (premium == null) {
            addView(title)
        } else {
            addView(LinearLayout(this@openThemes).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(title, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(premium, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
            })
        }
    }
    val shown = packs.filter { it.valid }.sortedBy { it.id != CLASSIC_PACK }
    val w = (resources.displayMetrics.widthPixels - dp(96) - dp(GAP) * (ACROSS - 1)) / ACROSS
    val cells = mutableListOf<LinearLayout>()
    for (four in shown.chunked(ACROSS)) list.addView(LinearLayout(this).apply {
        clipChildren = false
        for ((i, pack) in four.withIndex()) {
            val cell = themeCell(pack, w) {
                dialog.dismiss()
                if (pack.id != homePack.id) {
                    val next = readSettings(pack.id, themeSettings(prefs.all, pack.id)).getOrNull()
                    // One that no longer reads is not stored. Else it is committed first, so a start after a crash reads it, and
                    // with the crash-guard count cleared: picking a pack is a fresh start for it (§4.8). User prefs are untouched.
                    if (next == null && readSettings(pack.id, emptyMap()).isFailure ||
                        !prefs.edit().putString(THEME_PACK, pack.id).putInt(THEME_FAILS, 0).commit()) toast(getString(R.string.theme_pack_failed))
                    else if (next != null) {
                        closeLauncherSettings()
                        showPack(next)
                    } else recreate() // stored settings the file no longer reads with: a new start leaves them out (see loadHome)
                }
            }
            cells += cell
            addView(cell, LinearLayout.LayoutParams(w, WRAP_CONTENT).apply { if (i > 0) marginStart = dp(GAP) })
        }
    }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(34) })
    if (premium != null) {
        val firstRow = cells.take(ACROSS)
        for (cell in firstRow) (cell.getChildAt(0) as? View)?.let {
            it.id = View.generateViewId()
            it.nextFocusUpId = premium.id
        }
        (firstRow.firstOrNull()?.getChildAt(0) as? View)?.let { premium.nextFocusDownId = it.id }
        premium.nextFocusUpId = premium.id
    }
    dialog.setContentView(ScrollView(this).apply {
        isVerticalScrollBarEnabled = false
        clipChildren = false
        background = glass.blur?.let {
            LayerDrawable(arrayOf(BitmapDrawable(resources, it).apply { gravity = Gravity.FILL }, ColorDrawable(ground and 0xFFFFFF or (0x99 shl 24))))
        } ?: ColorDrawable(ground)
        addView(list)
    })
    // The window must not outlive this Activity (recreate() or the system destroying it), and the pictures go with it.
    val leave = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityDestroyed(a: Activity) { if (a === this@openThemes) dialog.dismiss() }
        override fun onActivityCreated(a: Activity, state: Bundle?) {}
        override fun onActivityStarted(a: Activity) {}
        override fun onActivityResumed(a: Activity) {}
        override fun onActivityPaused(a: Activity) {}
        override fun onActivityStopped(a: Activity) {}
        override fun onActivitySaveInstanceState(a: Activity, out: Bundle) {}
    }
    application.registerActivityLifecycleCallbacks(leave)
    dialog.setOnDismissListener {
        application.unregisterActivityLifecycleCallbacks(leave)
        if (themesPage === dialog) themesPage = null
        cells.forEach { (it.getChildAt(0) as ImageView).setImageDrawable(null) }
    }
    dialog.show()
    themesPage = dialog
    // One thread of its own, so the pictures do not wait behind the apps and icons on io.
    Thread {
        for (cell in cells) {
            if (!dialog.isShowing) break
            val art = attempt("Preview of ${cell.tag}") { decodeTheme(themeAssets, cell.tag.toString(), "preview.webp", w, w * 9 / 16) } // it is only its name then
            if (art != null) ui.post { if (dialog.isShowing) (cell.getChildAt(0) as ImageView).setImageBitmap(art) } // not after the page closed
        }
    }.start()
    // Focus starts on the theme in use; the first one if that theme is not listed.
    (cells.firstOrNull { it.tag == homePack.id } ?: cells.firstOrNull())?.getChildAt(0)?.let { it.post { it.requestFocus() } } // after the window is laid out
}

/** A theme's picture, which takes focus, over its name; a check marks the one in use. Its tag is the pack id. */
private fun MainActivity.themeCell(pack: ThemePack, w: Int, pick: () -> Unit) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    gravity = Gravity.CENTER_HORIZONTAL
    clipChildren = false
    tag = pack.id
    val inUse = pack.id == homePack.id
    val name = label(pack.name, 16f, look).apply {
        setTextColor(look.restInk())
        gravity = Gravity.CENTER
        if (inUse) {
            setCompoundDrawablesRelative(arrow(R.drawable.ms_check, look.restInk()), null, null, null)
            compoundDrawablePadding = dp(6)
        }
    }
    val picture = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(look.ink(.12f)) }
        clipToOutline = true
        elevation = dp(4).toFloat()
        isFocusable = true
        contentDescription = pack.name
        isSelected = inUse
        setOnClickListener { pick() }
        setOnFocusChangeListener { v, focused ->
            v.animate().scaleX(if (focused) 1.14f else 1f).scaleY(if (focused) 1.14f else 1f)
                .translationZ(if (focused) dp(20).toFloat() else 0f).setDuration(200).setInterpolator(DECELERATE).start()
            name.animate().translationY(if (focused) dp(10).toFloat() else 0f).setDuration(200).setInterpolator(DECELERATE).start()
            name.setTextColor(if (focused) look.focusInk() else look.restInk())
        }
    }
    addView(picture, LinearLayout.LayoutParams(w, w * 9 / 16))
    addView(name, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(10) })
}

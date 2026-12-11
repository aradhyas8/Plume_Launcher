package dev.plume.remote

import android.widget.Toast
import dev.plume.HomeOverride
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.CHOSEN
import dev.plume.MainActivity.Companion.HDMI
import dev.plume.R
import dev.plume.home.keys
import dev.plume.home.sortedApps
import dev.plume.settings.page
import dev.plume.settings.renderSettings
import dev.plume.settings.showPage
import dev.plume.ui.dp

// ---------- remote keys ----------
// Settings > Remote keys: press a key on the remote to pick it, then choose what it does. The work is done by
// the Home key service (see Remap), which is why the page asks for it to be on.

internal fun MainActivity.keysSummary() = Remap.all(this).size.let { if (it == 0) getString(R.string.key_unset) else resources.getQuantityString(R.plurals.n_keys, it, it) }

internal fun MainActivity.pickKeys(focus: Int = 0) {
    val keys = Remap.all(this).entries.toList()
    showPage(getString(R.string.section_keys),
        listOf(page(getString(R.string.key_add)) { learnKey() }) + keys.map { (id, e) ->
            page(Remap.name(this, id), Remap.describe(this, e.short.ifEmpty { e.long })) { keyPage(id) }
        }, focus) { renderSettings(R.string.section_keys) }
}

/** Waits for the next key press (Back and the arrows are left alone so the page can always be left). */
internal fun MainActivity.learnKey() {
    if (HomeOverride.running == null) return Toast.makeText(this, getString(R.string.home_on_hint), Toast.LENGTH_LONG).show()
    val hint = label(getString(R.string.key_press_prompt), 15f).apply {
        maxLines = 5
        setPadding(dp(14), dp(10), dp(14), dp(10))
    }
    Remap.learn = { e ->
        val id = Remap.id(e) // read now: the framework recycles the event as soon as the service returns
        ui.post { Remap.learn = null; keyPage(id) }
    }
    showPage(getString(R.string.key_add), emptyList(), top = hint) { Remap.learn = null; pickKeys() }
    pageExit = { Remap.learn = null }
}

internal fun MainActivity.keyPage(id: String, focus: Int = 0) {
    val e = Remap.all(this)[id] ?: Remap.Entry("", "")
    showPage(Remap.name(this, id), listOf(
        page(getString(R.string.key_short), Remap.describe(this, e.short)) { pickAction(id, false) },
        page(getString(R.string.key_long), Remap.describe(this, e.long)) { pickAction(id, true) },
        page(getString(R.string.key_remove)) { Remap.put(this, id, "", ""); pickKeys() },
    ), focus) { pickKeys() }
}

/** Saves [action] as what [id] does on a press (or a hold) and returns to the key's page. */
internal fun MainActivity.setAction(id: String, hold: Boolean, action: String) {
    val e = Remap.all(this)[id] ?: Remap.Entry("", "")
    if (hold) Remap.put(this, id, e.short, action) else Remap.put(this, id, action, e.long)
    keyPage(id, if (hold) 1 else 0)
}

internal fun MainActivity.pickAction(id: String, hold: Boolean) {
    val e = Remap.all(this)[id] ?: Remap.Entry("", "")
    val now = if (hold) e.long else e.short
    fun row(action: String, name: String) = page(name, if (action == now) CHOSEN else "") { setAction(id, hold, action) }
    val rows = listOf(
        row("", getString(R.string.key_unset)),
        row("none", getString(R.string.key_block)),
        page(getString(R.string.key_open_app), if (now.startsWith("app:") || now.startsWith("hdmi:")) Remap.describe(this, now) else "") {
            pickApp(id, hold, now)
        },
    ) + Remap.MEDIA.map { (k, v) -> row("media:$k", getString(v.second)) } +
        Remap.SYS.map { (k, v) -> row("sys:$k", getString(v.second)) } +
        Remap.OPEN.map { (k, v) -> row("open:$k", getString(v.second)) }
    showPage(getString(if (hold) R.string.key_long else R.string.key_short), rows) { keyPage(id, if (hold) 1 else 0) }
}

internal fun MainActivity.pickApp(id: String, hold: Boolean, now: String) {
    // Every input counts, with or without a signal: sortedApps() has only the ones pinned to the row.
    showPage(getString(R.string.key_open_app), (sources + sortedApps().filter { !it.pkg.startsWith(HDMI) }).map { a ->
        val action = if (a.pkg.startsWith(HDMI)) "hdmi:" + a.pkg.removePrefix(HDMI) else "app:" + a.pkg
        page(a.label, if (action == now) CHOSEN else "") { setAction(id, hold, action) }
    }) { pickAction(id, hold) }
}

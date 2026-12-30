package dev.plume.home

import android.content.SharedPreferences
import dev.plume.MainActivity
import dev.plume.settings.readsShared
import dev.plume.settings.sharedSourceOf
import dev.plume.theme.Component
import dev.plume.theme.Node
import dev.plume.theme.Prop

internal fun Node.findComponent(component: Component): Node? =
    if (this.component == component) this else children.firstNotNullOfOrNull { it.findComponent(component) }

internal fun MainActivity.component(component: Component): Node? = homePack.layout.findComponent(component)

internal fun Prop.editable(node: Node?) = appliesTo(node) && this !in node!!.locks

internal fun MainActivity.editable(prop: Prop) = prop.editable(component(prop.component))

internal fun Prop.value(node: Node?, stored: String?): String {
    if (!appliesTo(node)) return classic
    val themed = themeValue(node)
    return if (this in node!!.locks) requireNotNull(themed) else stored ?: themed ?: classic
}

internal fun MainActivity.value(prop: Prop): String {
    val stored = if (prop == Prop.CARDS_DROP) {
        if (prefs.contains(prop.prefKey)) prefs.getBoolean(prop.prefKey, false).toString() else null
    } else prefs.getString(prop.prefKey, null)
    return prop.value(component(prop.component), stored)
}

internal fun Prop.overrideValue(node: Node?, chosen: String) = chosen.takeUnless { it == (themeValue(node) ?: classic) }

/** Whether the theme on screen reads [prop] itself: then the setting counts even when its component is missing or locks it. */
private fun MainActivity.themeReads(prop: Prop) = readsShared(sharedSourceOf(prop)?.source)

/** The value a settings row shows and steps from. [value] is what the component draws. */
internal fun MainActivity.settingValue(prop: Prop): String =
    if (themeReads(prop)) prefs.getString(prop.prefKey, null) ?: prop.classic else value(prop)

/** Keeps the same global keys and types used by existing installs and settings backups. */
internal fun Prop.storeValue(prefs: SharedPreferences, node: Node?, chosen: String, read: Boolean) {
    val prop = this
    val override = if (read) {
        chosen.takeUnless { it == classic && (themeValue(node) ?: classic) == classic }
    } else {
        overrideValue(node, chosen)
    }
    prefs.edit().apply {
        when {
            override == null -> remove(prop.prefKey)
            prop == Prop.CARDS_DROP -> putBoolean(prop.prefKey, override.toBooleanStrict())
            else -> putString(prop.prefKey, override)
        }
    }.apply()
}

internal fun MainActivity.setValue(prop: Prop, chosen: String) {
    val node = component(prop.component)
    val read = themeReads(prop)
    if (!read && !prop.editable(node)) return
    prop.storeValue(prefs, node, chosen, read)
}

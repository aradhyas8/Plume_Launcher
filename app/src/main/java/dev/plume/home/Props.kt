package dev.plume.home

import dev.plume.MainActivity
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

/** The Plume settings that a theme state can read with `from`, by the name it uses. */
private val SHARED = mapOf(Prop.CLOCK_SIZE to "clockSize", Prop.CLOCK_FACE to "clockFace", Prop.ROW_SIZE to "rowSize")

/** Whether the theme on screen reads [prop] itself: then the setting counts even when its component is missing or locks it. */
private fun MainActivity.themeReads(prop: Prop) = SHARED[prop]?.let { source -> homePack.states.any { it.from == source } } == true

/** The value a settings row shows and steps from. [value] is what the component draws. */
internal fun MainActivity.settingValue(prop: Prop): String =
    if (themeReads(prop)) prefs.getString(prop.prefKey, null) ?: prop.classic else value(prop)

/** Keep the same global keys and types used by existing installs and settings backups. */
internal fun MainActivity.setValue(prop: Prop, chosen: String) {
    val node = component(prop.component)
    val read = themeReads(prop)
    if (!read && !prop.editable(node)) return
    val override = if (read) chosen else prop.overrideValue(node, chosen)
    prefs.edit().apply {
        when {
            override == null -> remove(prop.prefKey)
            prop == Prop.CARDS_DROP -> putBoolean(prop.prefKey, override.toBooleanStrict())
            else -> putString(prop.prefKey, override)
        }
    }.apply()
}

package dev.plume.theme

internal data class ThemePack(val id: String, val name: String, val reason: String? = null) {
    val valid get() = reason == null
}

/** Reads one entry per bundled theme.json; absent directories are not packs. */
internal fun themePacks(ids: List<String>, read: (String) -> ByteArray?): List<ThemePack> = ids.sorted().mapNotNull { id ->
    val bytes = try { read(id) } catch (e: Exception) { return@mapNotNull ThemePack(id, id, e.message ?: "Unreadable") }
        ?: return@mapNotNull null
    try {
        val theme = ThemeFile.parse(bytes, id).theme
        ThemePack(id, theme.name)
    } catch (e: Exception) {
        ThemePack(id, id, e.message ?: "Invalid")
    }
}

internal fun selectableThemePack(id: String, packs: List<ThemePack>): ThemePack? =
    packs.firstOrNull { it.id == id && it.valid }

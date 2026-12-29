package dev.plume.theme

/** One pack as the picker lists it. [reason] is set when the pack cannot be chosen. */
internal data class ThemePack(val id: String, val name: String, val reason: String? = null) {
    val valid get() = reason == null
}

/**
 * Reads one entry per theme folder, sorted by id; a folder with no theme.json is not a pack. [fallBack] says that a theme that
 * does not read has an older release to read now.
 */
internal fun themePacks(ids: List<String>, vocab: Vocab, fallBack: (String) -> Boolean = { false }, read: (String) -> ByteArray?): List<ThemePack> =
    ids.sorted().mapNotNull { id ->
        var pack = themePack(id, vocab, read)
        while (pack?.valid == false && fallBack(id)) pack = themePack(id, vocab, read)
        pack
    }

private fun themePack(id: String, vocab: Vocab, read: (String) -> ByteArray?): ThemePack? {
    val bytes = try {
        read(id)
    } catch (e: Exception) {
        return ThemePack(id, id, e.message ?: "Unreadable")
    } ?: return null
    return try {
        ThemePack(id, ThemeFile.parse(bytes, id, vocab).name)
    } catch (e: Exception) {
        ThemePack(id, id, e.message ?: "Invalid")
    }
}

package dev.plume.theme

/** One bundled pack as the picker lists it. [reason] is set when the pack cannot be chosen. */
internal data class ThemePack(val id: String, val name: String, val reason: String? = null) {
    val valid get() = reason == null
}

/** Reads one entry per bundled folder, sorted by id; a folder with no theme.json is not a pack. */
internal fun themePacks(ids: List<String>, vocab: Vocab, read: (String) -> ByteArray?): List<ThemePack> =
    ids.sorted().mapNotNull { id ->
        val bytes = try {
            read(id)
        } catch (e: Exception) {
            return@mapNotNull ThemePack(id, id, e.message ?: "Unreadable")
        } ?: return@mapNotNull null
        try {
            ThemePack(id, ThemeFile.parse(bytes, id, vocab).name)
        } catch (e: Exception) {
            ThemePack(id, id, e.message ?: "Invalid")
        }
    }

/** The valid pack [dir] steps from [current], wrapping; an invalid pack is never offered. */
internal fun nextThemePack(packs: List<ThemePack>, current: String, dir: Int): ThemePack? {
    val valid = packs.filter { it.valid }
    if (valid.isEmpty()) return null
    val step = if (dir < 0) -1 else 1
    val at = valid.indexOfFirst { it.id == current }
    if (at < 0) return valid.first().takeIf { step > 0 } ?: valid.last()
    return valid[(at + step).mod(valid.size)]
}

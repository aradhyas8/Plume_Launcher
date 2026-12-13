package dev.plume.theme

/** The preference that names the chosen theme pack. */
internal const val THEME_PACK = "theme_pack"

/** The default pack and the fallback for a pack that will not load. */
internal const val CLASSIC_PACK = "classic"

/**
 * The parsed theme, the pack ID used for the load, and any failure message.
 * [theme] is null when the bundled Classic pack itself fails to load.
 */
internal data class ThemeLoad(val theme: Pack?, val pack: String, val reason: String? = null)

/**
 * Loads [stored], defaulting to Classic when it is null or blank. A failed selection falls back to
 * Classic and retains the original diagnostic. The caller's stored selection is preserved for retry.
 */
internal fun loadThemePack(stored: String?, vocab: Vocab, read: (String) -> ByteArray?): ThemeLoad {
    val wanted = stored?.takeIf { it.isNotBlank() } ?: CLASSIC_PACK
    val (theme, reason) = readPack(wanted, vocab, read)
    if (theme != null || wanted == CLASSIC_PACK) return ThemeLoad(theme, wanted, reason)

    val (classic, classicReason) = readPack(CLASSIC_PACK, vocab, read)
    return ThemeLoad(classic, CLASSIC_PACK, if (classic != null) reason else "$reason; classic: $classicReason")
}

/** Validates a single pack. [read] returns its theme.json bytes or null if it is missing. */
internal fun readPack(id: String, vocab: Vocab, read: (String) -> ByteArray?): Pair<Pack?, String?> {
    if (!ThemeFile.ID.matches(id)) return null to "Theme pack \"$id\" is not a valid id"
    val bytes = try {
        read(id)
    } catch (e: Exception) {
        return null to "Theme pack \"$id\" is unreadable: ${e.message}"
    } ?: return null to "Theme pack \"$id\" is missing"

    return try {
        ThemeFile.parse(bytes, id, vocab) to null
    } catch (e: Exception) {
        null to "Theme pack \"$id\" is invalid: ${e.message}"
    }
}

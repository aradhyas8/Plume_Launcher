package dev.plume.theme

/** The preference that names the chosen theme pack. */
internal const val THEME_PACK = "theme_pack"

/** Consecutive starts of a non-Classic pack that died during its build before Classic is stored (§4.8). */
internal const val THEME_FAILS = "theme_fails"
internal const val THEME_FAIL_LIMIT = 2

/**
 * One crash-guard decision (§4.8): the pack to load, the fail count to commit before building (null =
 * write nothing, Classic is never counted), and whether a repeatedly failing pack fell back to Classic.
 */
internal data class ThemeGuard(val pack: String, val fails: Int?, val fellBack: Boolean)

/** Classic is never guarded. A non-Classic pack counts each start until its first frame clears the count. */
internal fun themeGuard(stored: String?, fails: Int): ThemeGuard {
    val wanted = stored?.takeIf { it.isNotBlank() } ?: CLASSIC_PACK
    if (wanted == CLASSIC_PACK) return ThemeGuard(CLASSIC_PACK, null, false)
    val count = fails.coerceAtLeast(0)
    return if (count >= THEME_FAIL_LIMIT) ThemeGuard(CLASSIC_PACK, 0, true)
    else ThemeGuard(wanted, count + 1, false)
}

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

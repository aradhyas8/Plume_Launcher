package dev.plume.theme

/** The preference that names the chosen theme pack. */
internal const val THEME_PACK = "theme_pack"

/** The pack every install starts on, and the fallback for a pack that will not load. */
internal const val CLASSIC_PACK = "classic"

/**
 * The pack Home is built from, the id that actually loaded (classic after a fallback), and why a
 * requested pack was rejected. [theme] is null only when the bundled classic pack itself fails.
 */
internal data class ThemeLoad(val theme: Theme?, val pack: String, val reason: String? = null)

/** The stored pack id; a missing or blank preference means [CLASSIC_PACK]. */
internal fun themePack(read: (String) -> String?): String =
    read(THEME_PACK)?.takeIf { it.isNotBlank() } ?: CLASSIC_PACK

/** Stores the chosen pack. Section 5.7 writes this only after a swap commits without throwing. */
internal fun setThemePack(write: (String) -> Unit, id: String) = write(id)

internal data class PackResult(val success: Boolean, val reason: String? = null)

/**
 * Loads the pack named by [stored] (null or blank means classic) through [read], which returns its
 * theme.json or null when the file is absent. A missing, unreadable or invalid pack is caught and
 * reported in [ThemeLoad.reason] while classic loads instead; nothing throws and the stored id is
 * never rewritten, so the previous Home stays on screen and a later boot retries the stored pack.
 */
internal fun loadThemePack(stored: String?, read: (String) -> ByteArray?): ThemeLoad {
    val wanted = stored?.takeIf { it.isNotBlank() } ?: CLASSIC_PACK
    val (theme, reason) = readPack(wanted, read)
    if (theme != null) return ThemeLoad(theme, wanted)
    if (wanted == CLASSIC_PACK) return ThemeLoad(null, CLASSIC_PACK, reason)
    val (classic, classicReason) = readPack(CLASSIC_PACK, read)
    return ThemeLoad(classic, CLASSIC_PACK, if (classic != null) reason else "$reason; classic: $classicReason")
}

/** One pack, parsed and validated. A failure is a message, never an exception. */
internal fun readPack(id: String, read: (String) -> ByteArray?): Pair<Theme?, String?> {
    if (!ThemeRules.ID.matches(id)) return null to "Theme pack \"$id\" is not a valid id"
    val bytes = try {
        read(id)
    } catch (e: Exception) {
        return null to "Theme pack \"$id\" is unreadable: ${e.message}"
    } ?: return null to "Theme pack \"$id\" is missing"
    return try {
        ThemeFile.parse(bytes, id).theme to null
    } catch (e: Exception) {
        null to "Theme pack \"$id\" is invalid: ${e.message}"
    }
}
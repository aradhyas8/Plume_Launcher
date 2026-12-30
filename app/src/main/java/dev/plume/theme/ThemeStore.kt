package dev.plume.theme

/** The preference that stores a theme setting (a state with a `setting`) of one pack. */
internal fun themeSettingKey(pack: String, state: String) = "theme_set.$pack.$state"

/** The preference that names the chosen theme pack. */
internal const val THEME_PACK = "theme_pack"

/** Consecutive starts of a non-Classic pack that died during its build before Classic is stored (§4.8). */
internal const val THEME_FAILS = "theme_fails"
internal const val THEME_FAIL_LIMIT = 2

/**
 * The release of an installed theme that started last, as `id/file`: [THEME_FAILS] and [THEME_CRASH] are about this one.
 * `id/` when none of the theme's files read and the user was told. Never written for a theme in the APK.
 */
internal const val THEME_RELEASE = "theme_release"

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

/** The pack id and wall-clock time (`id|millis`) of the last uncaught crash while that pack ran. */
internal const val THEME_CRASH = "theme_crash"
internal const val THEME_CRASH_WINDOW_MS = 10 * 60 * 1000L

/** What the crash handler stores: the new crash record (null = none) and whether the limit is reached. */
internal data class ThemeCrash(val record: String?, val limit: Boolean)

/**
 * Decides what to store for an uncaught crash while [running] was on screen (after the first frame
 * too). Classic never counts. A second crash of the same pack within ten minutes reaches the limit;
 * a record of another pack, a broken record or a time in the future (clock jump) counts as no earlier crash.
 */
internal fun themeCrash(record: String?, running: String, now: Long): ThemeCrash? {
    if (running == CLASSIC_PACK) return null
    val parts = record?.split('|')
    val at = parts?.takeIf { it.size == 2 && it[0] == running }?.get(1)?.toLongOrNull()
    return if (at != null && at <= now && now - at <= THEME_CRASH_WINDOW_MS) ThemeCrash(null, true)
    else ThemeCrash("$running|$now", false)
}

/** Choosing a pack is a fresh start: a crash record that names another pack than [selected] is dropped. */
internal fun themeCrashFor(record: String?, selected: String?): String? =
    record?.takeIf { it.substringBefore('|') == (selected?.takeIf { s -> s.isNotBlank() } ?: CLASSIC_PACK) }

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
internal fun loadThemePack(stored: String?, vocab: Vocab, read: (String) -> ByteArray?): ThemeLoad =
    loadThemePack(stored, vocab, read, { emptyMap() }, "en")

internal fun loadThemePack(
    stored: String?, vocab: Vocab, read: (String) -> ByteArray?,
    settings: (String) -> Map<String, String>, locale: String, shared: Map<String, String> = emptyMap(),
): ThemeLoad {
    val wanted = stored?.takeIf { it.isNotBlank() } ?: CLASSIC_PACK
    val (theme, reason) = readPack(wanted, vocab, read, settings, locale, shared)
    if (theme != null || wanted == CLASSIC_PACK) return ThemeLoad(theme, wanted, reason)

    val (classic, classicReason) = readPack(CLASSIC_PACK, vocab, read, settings, locale, shared)
    return ThemeLoad(classic, CLASSIC_PACK, if (classic != null) reason else "$reason; classic: $classicReason")
}

/** Validates a single pack. [read] returns its theme.json bytes or null if it is missing. */
internal fun readPack(id: String, vocab: Vocab, read: (String) -> ByteArray?): Pair<Pack?, String?> =
    readPack(id, vocab, read, { emptyMap() }, "en")

internal fun readPack(
    id: String, vocab: Vocab, read: (String) -> ByteArray?,
    settings: (String) -> Map<String, String>, locale: String, shared: Map<String, String> = emptyMap(),
): Pair<Pack?, String?> = readOnce(id, vocab, read, settings(id), locale, shared)

private fun readOnce(
    id: String, vocab: Vocab, read: (String) -> ByteArray?,
    settings: Map<String, String>, locale: String, shared: Map<String, String>,
): Pair<Pack?, String?> {
    if (!ThemeFile.ID.matches(id)) return null to "Theme pack \"$id\" is not a valid id"
    val bytes = try {
        read(id)
    } catch (e: Exception) {
        return null to "Theme pack \"$id\" is unreadable: ${e.message}"
    } ?: return null to "Theme pack \"$id\" is missing"

    return try {
        ThemeFile.parse(bytes, id, vocab, settings, locale, shared) to null
    } catch (e: Exception) {
        null to "Theme pack \"$id\" is invalid: ${e.message}"
    }
}

/** A theme read by the fallback order: a pack when one read, and the first failure reason. [settingsFault]: stored settings fail even with the `from` defaults. */
internal data class ThemeFallback(val pack: Pack?, val reason: String? = null, val settingsFault: Boolean = false)

/**
 * Reads [id] with its stored settings and [shared] Plume values; on failure its start settings and [shared]; on failure
 * its start settings and the default of every `from` state. Null only when all three fail.
 */
internal fun readThemeFallback(
    id: String, vocab: Vocab, read: (String) -> ByteArray?,
    stored: Map<String, String>, locale: String, shared: Map<String, String>,
): ThemeFallback {
    val (first, reason) = readOnce(id, vocab, read, stored, locale, shared)
    if (first != null) return ThemeFallback(first)
    var result = if (stored.isEmpty()) first to reason else readOnce(id, vocab, read, emptyMap(), locale, shared)
    if (result.first == null) result = readOnce(id, vocab, read, emptyMap(), locale, emptyMap())
    val pack = result.first ?: return ThemeFallback(null, result.second ?: reason)
    val fault = stored.isNotEmpty() && readOnce(id, vocab, read, stored, locale, emptyMap()).first == null
    return ThemeFallback(pack, reason, fault)
}

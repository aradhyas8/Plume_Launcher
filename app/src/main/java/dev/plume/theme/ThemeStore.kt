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

/**
 * Counts uncaught crashes of the running pack (§4.8 covers only starts that die before the first
 * frame). Installed once per process; it keeps no Activity and always hands on to the previous handler.
 */
internal object ThemeCrashGuard {
    /** The pack on screen, set by each start. Classic when Classic stands in for a pack that failed to build. */
    @Volatile var running: String = CLASSIC_PACK
    private var installed = false

    @Synchronized fun install(context: android.content.Context) {
        if (installed) return
        installed = true
        val prefs = context.applicationContext.getSharedPreferences("home", android.content.Context.MODE_PRIVATE)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                themeCrash(prefs.getString(THEME_CRASH, null), running, System.currentTimeMillis())?.let {
                    prefs.edit().putString(THEME_CRASH, it.record)
                        .apply { if (it.limit) putInt(THEME_FAILS, THEME_FAIL_LIMIT) }.commit()
                }
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, error)
        }
    }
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

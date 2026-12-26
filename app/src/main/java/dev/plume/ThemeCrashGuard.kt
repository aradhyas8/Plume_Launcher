package dev.plume

import android.content.Context
import dev.plume.theme.THEME_CRASH
import dev.plume.theme.THEME_FAILS
import dev.plume.theme.THEME_FAIL_LIMIT
import dev.plume.theme.CLASSIC_PACK
import dev.plume.theme.themeCrash
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Counts uncaught crashes of the running pack (§4.8 covers only starts that die before the first
 * frame). Installed once per process; it keeps no Activity and always hands on to the previous handler.
 * Only the first uncaught crash of a process counts: one incident can kill several threads.
 */
internal object ThemeCrashGuard {
    /** The pack on screen, set by each start. Classic when Classic stands in for a pack that failed to build. */
    @Volatile var running: String = CLASSIC_PACK
    private val crashedFlag = AtomicBoolean(false)
    private var installed = false

    /** True once this process has had an uncaught crash. */
    val crashed: Boolean get() = crashedFlag.get()

    @Synchronized fun install(context: Context) {
        if (installed) return
        installed = true
        val prefs = context.applicationContext.getSharedPreferences("home", Context.MODE_PRIVATE)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                if (crashedFlag.compareAndSet(false, true)) {
                    themeCrash(prefs.getString(THEME_CRASH, null), running, System.currentTimeMillis())?.let {
                        prefs.edit().putString(THEME_CRASH, it.record)
                            .apply { if (it.limit) putInt(THEME_FAILS, THEME_FAIL_LIMIT) }.commit()
                    }
                }
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, error)
        }
    }
}

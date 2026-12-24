package dev.plume

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.ImageView
import java.lang.ref.WeakReference
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * A poster or preview download still in flight on a background pool must not keep a recreated
 * screen alive. A local server accepts the request and stalls the response; the old Activity is
 * then recreated and must collect while the worker is still blocked.
 */
internal class BackgroundTaskRetentionCheck(private val runner: Instrumentation) {
    fun run() = with(runner) {
        val prefs = targetContext.getSharedPreferences("home", Context.MODE_PRIVATE)
        val saved = HashMap(prefs.all)
        try {
            val version = targetContext.packageManager.getPackageInfo(targetContext.packageName, 0).versionName
            prefs.edit().putString("theme", "light").putBoolean("setup_shown", true)
                .putString("seen_notes", version).putString("glass_style", "off").commit()
            checkStalledFetch("poster") { activity, url ->
                activity.homeCards.loadPoster(ImageView(activity), url)
            }
            checkStalledFetch("preview") { activity, url ->
                activity.isl.logo(url, ImageView(activity))
            }
        } finally {
            prefs.edit().clear().apply {
                saved.forEach { (k, v) ->
                    when (v) {
                        is Boolean -> putBoolean(k, v)
                        is Int -> putInt(k, v)
                        is Long -> putLong(k, v)
                        is Float -> putFloat(k, v)
                        is String -> putString(k, v)
                        is Set<*> -> @Suppress("UNCHECKED_CAST") putStringSet(k, v as Set<String>)
                    }
                }
            }.commit()
        }
    }

    private fun Instrumentation.checkStalledFetch(name: String, trigger: (MainActivity, String) -> Unit) {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val accepted = CountDownLatch(1)
        val release = CountDownLatch(1)
        val acceptThread = Thread {
            try {
                server.accept().use {
                    accepted.countDown()
                    release.await(30, TimeUnit.SECONDS)
                }
            } catch (_: Exception) {
            }
        }.apply { isDaemon = true; start() }
        var next: MainActivity? = null
        try {
            val url = "http://127.0.0.1:${server.localPort}/poster.jpg"
            // The old Activity is kept alive only in this helper's frame: a debuggable process can
            // keep the caller's locals alive, which would hide whether the task itself holds it.
            fun createAndRecreate(): Pair<WeakReference<MainActivity>, MainActivity> {
                val activity = startActivitySync(Intent(targetContext, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
                await("Home did not gain focus") { activity.hasWindowFocus() }
                await("Home did not load apps") {
                    MainActivity::class.java.getDeclaredField("APPS").apply { isAccessible = true }.get(null) != null
                }
                runOnMainSync { trigger(activity, url) }
                check(accepted.await(5, TimeUnit.SECONDS)) { "$name: request never reached the stalled server" }
                val dead = WeakReference(activity)
                val monitor = addMonitor(MainActivity::class.java.name, null, false)
                val rebuilt = try {
                    runOnMainSync { activity.recreate() }
                    var candidate: MainActivity? = null
                    val until = SystemClock.uptimeMillis() + 10_000
                    do {
                        candidate = monitor.waitForActivityWithTimeout(maxOf(1L, until - SystemClock.uptimeMillis())) as? MainActivity
                    } while (candidate === activity && SystemClock.uptimeMillis() < until)
                    checkNotNull(candidate) { "$name: recreate did not produce a new activity" }
                } finally {
                    removeMonitor(monitor)
                }
                await("Recreated Home did not regain focus") { rebuilt.hasWindowFocus() && !rebuilt.isDestroyed }
                return dead to rebuilt
            }
            val (dead, live) = createAndRecreate()
            next = live
            var tries = 0
            var retained = true
            val until = SystemClock.uptimeMillis() + 3_500
            while (SystemClock.uptimeMillis() < until) {
                tries++
                System.gc()
                System.runFinalization()
                System.gc()
                retained = dead.get() != null
                if (!retained) break
                val pressure = ArrayList<ByteArray>()
                repeat(8) { pressure += ByteArray(1024 * 1024) }
                check(pressure.size == 8) { "pressure" }
                SystemClock.sleep(100)
            }
            check(!retained) { "$name: old activity retained while its fetch is stalled; tries=$tries ${threadFrames()}" }
        } finally {
            release.countDown()
            server.close()
            runOnMainSync { next?.takeIf { !it.isDestroyed }?.finish() }
            acceptThread.join(1_000)
        }
    }

    private fun Instrumentation.await(message: String, condition: () -> Boolean) {
        val until = SystemClock.uptimeMillis() + 5_000
        do {
            var ok = false
            runOnMainSync { ok = condition() }
            if (ok) return
            SystemClock.sleep(50)
        } while (SystemClock.uptimeMillis() < until)
        error(message)
    }

    private fun threadFrames() = Thread.getAllStackTraces().mapNotNull { (thread, stack) ->
        val plume = stack.filter { it.className.startsWith("dev.plume") }.take(3)
        if (plume.isEmpty()) null else "${thread.name}: ${plume.joinToString(" <- ") { "${it.className}.${it.methodName}" }}"
    }.take(5)
}

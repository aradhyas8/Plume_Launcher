package dev.plume.update

import android.content.Context
import dev.plume.MainActivity

/** True only for the status callback from the PendingIntent we gave the package installer. */
internal fun isOurUpdateStatus(action: String?, token: String?, expectedToken: String?): Boolean =
    action == MainActivity.UPDATE_STATUS && expectedToken != null && expectedToken.isNotEmpty() && token == expectedToken

/** "1.10" > "1.9" > "1.2.1" > "1.2": compared number by number, missing parts count as 0. */
internal fun newerVersion(a: String, b: String): Boolean {
    val x = a.split('.').map { it.toIntOrNull() ?: 0 }
    val y = b.split('.').map { it.toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(x.size, y.size)) {
        val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
        if (d != 0) return d > 0
    }
    return false
}

/** Sessions the TV's own installer left waiting for the confirm box (see MainActivity.openApk). */
internal fun dropSessions(c: Context) {
    val installer = c.packageManager.packageInstaller
    installer.mySessions.forEach {
        try {
            installer.abandonSession(it.sessionId)
        } catch (_: Exception) { // already gone
        }
    }
}

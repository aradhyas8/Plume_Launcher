package dev.plume.update

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageInstaller
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.SpannableString
import android.text.style.BulletSpan
import android.text.style.StyleSpan
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import dev.plume.ApkProvider
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.INSTALL_REQUEST
import dev.plume.MainActivity.Companion.REPO
import dev.plume.MainActivity.Companion.UPDATE_STATUS
import dev.plume.MainActivity.Companion.updateToken
import dev.plume.R
import dev.plume.settings.openLauncherSettings
import dev.plume.settings.page
import dev.plume.settings.renderSettings
import dev.plume.settings.showPage
import dev.plume.settings.unlock
import dev.plume.setup.homePopup
import dev.plume.ui.label
import dev.plume.ui.dp
import dev.plume.ui.openStream
import java.io.File
import java.lang.ref.WeakReference
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import org.json.JSONObject

/** Extra on the update PendingIntent that proves the status came from our install session. */
private const val UPDATE_TOKEN = "dev.plume.UPDATE_TOKEN"

/**
 * Once after an update: the first six CHANGELOG.md entries of this version, so put the best ones first.
 * The card shows each entry's bold headline and the sentence after it; See all changes shows the rest.
 * Closing it counts as reading the notes, which clears the dot on the Plume settings icon. Opening it does not: a second
 * Home screen can cover this one just after an update, and it must show the card too.
 */
internal fun MainActivity.whatsNewCard() {
    val notes = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        getString(R.string.whats_new).split('\n').filter { !it.startsWith("#") }.take(6).forEach {
            val head = it.indexOf("**", 2)
            val cut = if (head < 0) -1 else it.indexOf(". ", head + 2)
            addView(label("", 15f, look).apply {
                text = noteText(if (cut < 0) it else it.substring(0, cut + 1))
                maxLines = Int.MAX_VALUE
                ellipsize = null
                setLineSpacing(0f, 1.15f)
                setPadding(0, dp(12), 0, 0)
            })
        }
    }
    homePopup(0, getString(R.string.whats_new_card_title, myVersion()), null, notes,
        getString(R.string.done) to { setupDialog?.dismiss() },
        getString(R.string.see_all_changes) to {
            setupDialog?.dismiss()
            unlock { openLauncherSettings(R.string.updates); showUpdates() }
        }, frosted = true, onClose = {
            notesCard = null
            prefs.edit().putString("seen_notes", myVersion()).apply()
            updateBadge()
        })
    notesCard = setupDialog
}

internal fun MainActivity.myVersion() = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()

/** The newer version a check found, if any (null again once it's installed). */
internal fun MainActivity.availableUpdate() = prefs.getString("upd_ver", null)?.takeIf { newerVersion(it, myVersion()) }

internal fun MainActivity.checkUpdate(force: Boolean) {
    if (checking || !force && System.currentTimeMillis() - prefs.getLong("upd_time", 0) < 24 * 3600_000L) return
    checking = true
    if (force) renderSettings(R.string.updates)
    val appContext = applicationContext
    val homePrefs = prefs
    val handler = ui
    val activityRef = WeakReference(this)
    io.execute {
        val latest = try {
            JSONObject(appContext.openStream("https://api.github.com/repos/$REPO/releases/latest")
                .use { it.readBytes().decodeToString() }).getString("tag_name").removePrefix("v")
        } catch (e: Exception) {
            android.util.Log.w("Plume", "update check failed ($e)")
            null
        }
        if (latest != null) homePrefs.edit().putString("upd_ver", latest).putLong("upd_time", System.currentTimeMillis()).apply()
        handler.post {
            val activity = activityRef.get() ?: return@post
            if (activity.isDestroyed) return@post
            activity.checking = false
            val ver = activity.availableUpdate()
            if (ver != null && (force || activity.prefs.getString("upd_told", null) != ver)) {
                activity.prefs.edit().putString("upd_told", ver).apply()
                if (!force) activity.toast(activity.getString(R.string.update_available_toast, ver), long = true)
            } else if (force) {
                activity.toast(activity.getString(if (latest == null) R.string.update_check_failed else R.string.up_to_date_toast))
            }
            activity.updateBadge()
            // A background check only refreshes the badge; re-rendering updates would replace whichever settings page is open.
            if (force && activity.settingsScrim.visibility == View.VISIBLE) activity.renderSettings(R.string.updates)
        }
    }
}

/** What's new in this version (the CHANGELOG.md section the build put in), with check or install on top. */
internal fun MainActivity.showUpdates() {
    prefs.edit().putString("seen_notes", myVersion()).apply()
    updateBadge()
    val ver = availableUpdate()
    showPage(getString(R.string.whats_new_title, myVersion()), listOf(
        if (ver != null) page(getString(R.string.install_update, ver)) { installUpdate(ver) }
        else page(getString(R.string.check_updates)) { checkUpdate(force = true) },
    ), back = { renderSettings(R.string.updates) })
    // Focusable, lit on focus, so Down walks through notes longer than the panel and it scrolls along.
    getString(R.string.whats_new).split('\n').forEach {
        if (it.startsWith("#")) {
            settingsList.addView(label(it.substring(1), 13f, look).apply {
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(14), dp(18), dp(14), dp(2))
            })
            return@forEach
        }
        settingsList.addView(readingRow(noteText(it)))
    }
    settingsList.getChildAt(0).nextFocusDownId = View.NO_ID // showPage stops Down at its last row
    settingsList.getChildAt(settingsList.childCount - 1).let { it.id = View.generateViewId(); it.nextFocusDownId = it.id }
}

/** One paragraph of a text to read: lit while focused, so the remote walks through a text longer than the panel. */
internal fun MainActivity.readingRow(entry: CharSequence) = label("", 13f, look).apply {
    text = entry
    maxLines = Int.MAX_VALUE
    ellipsize = null
    alpha = 0.7f
    isFocusable = true
    setOnFocusChangeListener { v, focused -> v.alpha = if (focused) 1f else 0.7f }
    setPadding(dp(14), dp(10), dp(14), dp(2))
}

/** A What's new entry with a bullet, its **marked** words bold and the marks removed. */
internal fun MainActivity.noteText(entry: String): SpannableString {
    val parts = entry.split("**")
    val s = SpannableString(parts.joinToString(""))
    var at = 0
    parts.forEachIndexed { i, part ->
        if (i % 2 == 1) s.setSpan(StyleSpan(Typeface.BOLD), at, at + part.length, 0)
        at += part.length
    }
    s.setSpan(BulletSpan(dp(10), fg), 0, s.length, 0)
    return s
}

/** Notes the user hasn't opened since updating. A fresh install has nothing new to tell. */
internal fun MainActivity.notesUnseen(): Boolean {
    val info = packageManager.getPackageInfo(packageName, 0)
    return info.firstInstallTime != info.lastUpdateTime && prefs.getString("seen_notes", null) != info.versionName
}

/** A dot on the Plume settings icon while an update waits or its notes are unread. */
internal fun MainActivity.updateBadge() {
    val icon = layout.topIcons[R.id.launcherSettings] ?: return // a theme may have no top bar
    icon.overlay.clear()
    if (availableUpdate() == null && !notesUnseen()) return
    val size = dp(9)
    badge.setBounds(icon.width - size - dp(3), dp(3), icon.width - dp(3), dp(3) + size)
    icon.overlay.add(badge)
}

internal fun MainActivity.installUpdate(ver: String) {
    if (updating) return
    if (!packageManager.canRequestPackageInstalls()) {
        toast(getString(R.string.allow_installs), long = true, system = true)
        return openSettings(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
    }
    updating = true
    val token = UUID.randomUUID().toString()
    updateToken.set(token)
    renderSettings(R.string.updates)
    val installer = packageManager.packageInstaller
    val apk = File(cacheDir, ApkProvider.NAME)
    io.execute {
        val ok = try {
            apk.delete()
            // Copied by hand, not copyTo, so Cue can show how far the download is.
            val conn = URL("https://github.com/$REPO/releases/download/v$ver/Plume.apk").openConnection() as HttpURLConnection
            conn.connectTimeout = 5000
            conn.readTimeout = 5000
            val total = conn.contentLengthLong
            ui.post { isl.updateDone = 0f; isl.show() }
            conn.inputStream.use { input ->
                apk.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var got = 0L
                    var shown = 0
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        got += n
                        val pc = if (total > 0) (got * 100 / total).toInt() else 0
                        if (pc != shown) { shown = pc; ui.post { isl.updateDone = pc / 100f; isl.show() } }
                    }
                }
            }
            ui.post { isl.updateDone = 1f; isl.show() }
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(packageName)
            // Android 12+ can skip the confirm box when we're the app's installer; otherwise Android asks.
            if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            val id = installer.createSession(params)
            installer.openSession(id).use { session ->
                try {
                    apk.inputStream().use { input ->
                        session.openWrite("Plume.apk", 0, apk.length()).use { out ->
                            input.copyTo(out)
                            session.fsync(out)
                        }
                    }
                } catch (e: Exception) {
                    session.abandon()
                    throw e
                }
                // A request code from the token gives each attempt its own PendingIntent, even across process restarts.
                val done = PendingIntent.getActivity(this, token.hashCode(),
                    Intent(this, MainActivity::class.java).setAction(UPDATE_STATUS).putExtra(UPDATE_TOKEN, token),
                    PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_MUTABLE)
                session.commit(done.intentSender)
            }
            true
        } catch (e: Exception) {
            android.util.Log.w("Plume", "update download failed ($e)")
            updateToken.compareAndSet(token, null)
            apk.delete()
            false
        }
        ui.post {
            if (isDestroyed) return@post
            if (!ok) {
                isl.updateDone = -1f
                isl.show()
                updating = false
                toast(getString(R.string.update_download_failed), long = true)
            }
            if (settingsScrim.visibility == View.VISIBLE) renderSettings(R.string.updates)
        }
    }
}

/** The install session reports back here: show Android's confirm box (or the TV's own installer), or say why it failed. */
internal fun MainActivity.installStatus(intent: Intent) {
    val token = intent.getStringExtra(UPDATE_TOKEN)
    if (!isOurUpdateStatus(intent.action, token, updateToken.get())) return
    val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
    if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
        try {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)?.let { startActivity(it) }
            return
        } catch (_: ActivityNotFoundException) {
            // Some TVs (Xiaomi HyperOS) have no confirm box: their own installer takes the file instead.
            updateToken.compareAndSet(token, null)
            return openApk()
        }
    }
    updateToken.compareAndSet(token, null)
    updating = false
    isl.updateDone = -1f
    isl.show()
    if (status != PackageInstaller.STATUS_SUCCESS) {
        File(cacheDir, ApkProvider.NAME).delete()
        val why = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        android.util.Log.w("Plume", "update install failed: $status $why")
        if (status != PackageInstaller.STATUS_FAILURE_ABORTED) {
            toast(getString(R.string.update_install_failed), long = true)
        }
    }
    if (settingsScrim.visibility == View.VISIBLE) renderSettings(R.string.updates)
}

/** Opens the file in the TV's own installer, for a TV without the confirm box. */
internal fun MainActivity.openApk() {
    updating = false
    try {
        startActivityForResult(Intent(Intent.ACTION_VIEW)
            .setDataAndType(ApkProvider.uri(this), "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), INSTALL_REQUEST)
    } catch (_: Exception) {
        installerClosed()
        toast(getString(R.string.update_install_failed), long = true)
    }
    if (settingsScrim.visibility == View.VISIBLE) renderSettings(R.string.updates)
}

/**
 * Only now drops the waiting session: dropping it sends its result back to this activity, which would bring Plume
 * back over the installer. After a successful update Plume restarts instead, and Updated drops it.
 */
internal fun MainActivity.installerClosed() {
    dropSessions(this)
    File(cacheDir, ApkProvider.NAME).delete()
}

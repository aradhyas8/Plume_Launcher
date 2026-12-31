package dev.plume.settings

import android.app.Dialog
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.SystemClock
import android.system.ErrnoException
import android.system.OsConstants
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import dev.plume.BuildConfig
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.theme.ThemeAssets
import dev.plume.theme.ThemePackage
import dev.plume.ui.dp
import dev.plume.ui.label
import dev.plume.wallpaper.qrBitmap
import java.io.File
import java.io.IOException
import java.security.KeyFactory
import java.security.PublicKey
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.net.ssl.SSLException

/** The page while it is open, for the device checks; null when closed. */
internal var premiumPage: Dialog? = null

/** The server and the keys of this build. Only the device checks change them. */
internal var premiumUrl = BuildConfig.PREMIUM_URL
internal var premiumKeys = BuildConfig.PREMIUM_KEYS

/** Public keys, Base64 with commas between. A wrong one is a mistake in the build and must not pass unseen. */
internal fun parseKeys(text: String): List<PublicKey> = text.split(',').filter { it.isNotBlank() }
    .map { KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(it.trim()))) }

internal fun MainActivity.openPremium() {
    if (premiumPage == null) PremiumPage(this).open()
}

/** What the page says after [e]. [online]: Android has reached the internet, so a server that does not answer has the problem. */
internal fun premiumError(e: Throwable, online: Boolean): Int = when {
    e is PremiumException && e.status == 403 -> R.string.premium_no_premium
    e is PremiumException || e !is IOException -> R.string.premium_server_problem
    isFull(e) -> R.string.premium_storage_full
    online && e !is SSLException -> R.string.premium_server_problem // a wrong date is an SSLException
    else -> R.string.premium_no_internet
}

private fun isFull(e: IOException) = (e.cause as? ErrnoException)?.errno == OsConstants.ENOSPC

/** A solid button that fills when it has focus. */
internal fun MainActivity.pageButton(text: String, click: () -> Unit) = label(text, 16f, look).apply {
    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    gravity = Gravity.CENTER
    minHeight = dp(48)
    setPadding(dp(20), 0, dp(20), 0)
    isFocusable = true
    val plate = GradientDrawable().apply { cornerRadius = dp(12).toFloat() }
    background = plate
    fun paint(focused: Boolean) {
        setTextColor(if (focused) look.focusInk() else look.restInk())
        plate.setColor(if (!focused) look.ink(.12f) else if (dark) 0x40FFFFFF else Color.WHITE)
    }
    paint(false)
    setOnFocusChangeListener { _, focused -> paint(focused) }
    setOnClickListener { click() }
}

/**
 * Connects this TV to a Premium account with a code for the phone, then installs the themes of that account. One thread does all
 * the work, from opening the page or pressing a button to the next message with buttons.
 */
private class PremiumPage(private val home: MainActivity) {
    private val context = home.applicationContext
    private val vocab = home.themeVocab()
    @Suppress("DEPRECATION") // longVersionCode needs Android 9
    private val app = context.packageManager.getPackageInfo(context.packageName, 0).versionCode
    private val row = LinearLayout(home).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(home.dp(48), home.dp(40), home.dp(48), home.dp(40))
        defaultFocusHighlightEnabled = false
    }
    private lateinit var worker: Thread
    @Volatile private var closed = false
    private var openThemes = false // on closing, because there are new ones or the user asked

    fun open() {
        premiumPage = home.fullPage(R.string.premium, row) {
            closed = true
            worker.interrupt()
            premiumPage = null
            if (openThemes && themesPage?.isShowing == true) { // not when Home closed both pages
                themesPage?.dismiss()
                home.openThemes()
            }
        }
        start()
    }

    private fun start() {
        show(listOf(home.getString(R.string.checking)))
        worker = Thread {
            try {
                work()
            } catch (e: Throwable) { // an answer of thousands of arrays in each other is a StackOverflowError
                android.util.Log.w("PlumePremium", "Premium stopped", e)
                val text = premiumError(e, online())
                ui { show(listOf(home.getString(text)), R.string.setup_try_again to ::start) }
            }
        }.apply { start() }
    }

    private fun work() {
        TvSecret.read(context)?.let { secret ->
            try {
                return connect(secret, known = true)
            } catch (e: PremiumException) {
                if (e.status != 401) throw e // else the account no longer has this TV: it starts again as a new one
            }
        }
        val secret = newSecret()
        TvSecret.store(context, secret) // before the server knows it, or a crash would leave a TV there that nobody has
        connect(secret, known = false)
    }

    private fun connect(secret: String, known: Boolean) {
        val client = PremiumClient(premiumUrl, secret, app)
        var themes = if (known) client.themes() else null
        if (themes == null) {
            val code = client.pair(Build.MODEL)
            if (code != null) ui { show(listOf(home.getString(R.string.premium_scan), premiumUrl.substringAfter("://")), code = code.text) }
            themes = if (code == null) client.themes() else poll(client, code.seconds)
        }
        if (themes == null) ui { show(emptyList(), R.string.premium_new_code to ::start) } else install(client, themes)
    }

    /** Asks every 5 seconds until somebody connects the TV; null when the code has run out. */
    private fun poll(client: PremiumClient, seconds: Int): PremiumClient.Themes? {
        val end = SystemClock.elapsedRealtime() + seconds * 1000L
        var pause = 5
        while (SystemClock.elapsedRealtime() < end) {
            Thread.sleep(pause * 1000L) // closing the page ends it
            pause = 5
            if (home.resumed) try {
                client.themes()?.let { return it }
            } catch (e: PremiumException) {
                if (e.status == 401 || e.status == 403) throw e
                pause = e.retryAfter.coerceIn(5, 60)
            } catch (e: IOException) { // the network can come back before the code runs out
            }
        }
        return null
    }

    private fun install(client: PremiumClient, themes: PremiumClient.Themes) {
        val folder = ThemeAssets.folder(context)
        val missing = themes.list.filterNot { ThemePackage.skip(File(folder, it.id), it.release, app, vocab) }
        val owner = themes.owner?.let { home.getString(R.string.premium_connected_to, it) }
        val keys = parseKeys(premiumKeys)
        val bundled = context.assets.list("themes").orEmpty().toSet()
        val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)
        val done = client.install(missing, { closed }, ::isFull, { n ->
            ui {
                openThemes = true
                show(listOfNotNull(owner, home.getString(R.string.premium_installing, n, missing.size)))
            }
        }) { theme, input ->
            ThemePackage.install(input, folder, keys, bundled, app, vocab, { themeSettings(prefs.all, it) }, { picture ->
                val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeStream(picture, null, size)
                if (size.outWidth > 0) size.outWidth to size.outHeight else null
            }, expected = theme.id to theme.release)
        }
        val result = if (missing.isEmpty()) home.getString(R.string.premium_nothing_new) else home.getString(R.string.premium_installed, done, missing.size)
        val update = if (themes.needsUpdate) home.getString(R.string.premium_needs_update) else null
        val again = (if (done < missing.size) R.string.setup_try_again else R.string.premium_check_themes) to ::start
        val choose = R.string.premium_choose_theme to ::choose
        ui { show(listOfNotNull(owner, result, update), *if (done < missing.size) arrayOf(again, choose) else arrayOf(choose, again)) }
    }

    private fun choose() {
        openThemes = true
        premiumPage?.dismiss()
    }

    private fun online(): Boolean {
        val networks = context.getSystemService(ConnectivityManager::class.java)
        return networks.getNetworkCapabilities(networks.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }

    private fun ui(change: () -> Unit) {
        home.ui.post { if (!closed) change() }
    }

    /** Puts [lines] and [buttons] on the page, with the QR code and the letters of [code] to connect. */
    private fun show(lines: List<String>, vararg buttons: Pair<Int, () -> Unit>, code: String? = null) {
        val texts = LinearLayout(home).apply { orientation = LinearLayout.VERTICAL }
        fun add(view: View, top: Int) = texts.addView(view, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = home.dp(top) })
        fun text(value: String, size: Float, ink: Int) = home.label(value, size, home.look).apply {
            setTextColor(ink)
            maxLines = Int.MAX_VALUE
        }
        fun title(value: String, size: Float): TextView =
            text(value, size, home.look.focusInk()).apply { typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }
        add(title(home.getString(R.string.premium), 32f), 0)
        for (line in lines) add(text(line, 18f, home.look.restInk()), 14)
        if (code != null) add(title(code, 44f), 14)
        val pressed = buttons.map { (name, click) -> home.pageButton(home.getString(name), click) }
        pressed.forEachIndexed { i, button -> add(button, if (i == 0) 28 else 12) }

        row.removeAllViews()
        if (code != null) row.addView(ImageView(home).apply {
            setImageBitmap(home.qrBitmap("$premiumUrl/#$code", home.dp(300)))
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = home.dp(48) })
        row.addView(texts, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        // With no button the page itself has focus, so a screen reader still says what is on it.
        row.contentDescription = (lines + listOfNotNull(code)).joinToString("\n")
        row.isFocusable = pressed.isEmpty()
        (pressed.firstOrNull() ?: row).requestFocus()
    }
}

package dev.plume.settings

import android.app.Activity
import android.app.Application
import android.app.Dialog
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.plume.BuildConfig
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.theme.ThemeAssets
import dev.plume.ui.dp
import dev.plume.ui.label
import dev.plume.wallpaper.qrBitmap
import java.io.InputStream
import java.lang.ref.WeakReference
import java.security.PublicKey
import java.util.concurrent.atomic.AtomicBoolean

/** The Premium page while it is open, for device checks; null when closed. */
internal var premiumPage: Dialog? = null

/** Device-test overrides, debug builds only. */
@Volatile internal var premiumTestUrl: String? = null
@Volatile internal var premiumTestKeys: String? = null

internal fun premiumUrl(): String? {
    val raw = (if (BuildConfig.DEBUG) premiumTestUrl else null) ?: BuildConfig.PREMIUM_URL
    val url = raw.trim().trimEnd('/')
    if (url.isEmpty()) return null
    if (!BuildConfig.DEBUG && !url.startsWith("https://")) return null
    return url
}

internal fun premiumAvailable(): Boolean = BuildConfig.PREMIUM && premiumUrl() != null

internal fun premiumTitle(context: Context): String = context.getString(R.string.premium)

internal fun premiumKeys(): List<PublicKey> =
    parsePremiumKeys((if (BuildConfig.DEBUG) premiumTestKeys else null) ?: BuildConfig.PREMIUM_KEYS)

internal fun MainActivity.openPremiumPage() {
    if (!premiumAvailable() || premiumPage != null) return
    PremiumPage(this).show()
}

/** A quiet solid button for the Themes heading and the Premium page; no ring or gradient. */
internal fun MainActivity.premiumButton(text: String, onClick: () -> Unit): TextView = TextView(this).apply {
    id = View.generateViewId()
    this.text = text
    contentDescription = text
    textSize = 16f
    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    gravity = Gravity.CENTER
    isFocusable = true
    isClickable = true
    minHeight = dp(48)
    maxLines = 3
    ellipsize = null
    setPadding(dp(20), dp(10), dp(20), dp(10))
    setTextColor(look.restInk())
    background = premiumButtonBackground(false)
    setOnFocusChangeListener { v, focused ->
        setTextColor(if (focused) look.focusInk() else look.restInk())
        v.background = premiumButtonBackground(focused)
    }
    setOnClickListener { onClick() }
}

private fun MainActivity.premiumButtonBackground(focused: Boolean) = GradientDrawable().apply {
    cornerRadius = dp(12).toFloat()
    setColor(if (focused) (if (dark) 0x40FFFFFF else Color.WHITE) else look.ink(if (dark) .14f else .10f))
}

private fun premiumImageSize(stream: InputStream): Pair<Int, Int>? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeStream(stream, null, options)
    return if (options.outWidth > 0 && options.outHeight > 0) options.outWidth to options.outHeight else null
}

private const val PREMIUM_POLL_MS = 5_000L
private const val ACTION_OPEN = 1
private const val ACTION_NEW_CODE = 2
private const val ACTION_CHOOSE = 3

private class PremiumPage(owner: MainActivity) {
    private val app = owner.application
    private val appContext: Context = owner.applicationContext
    private val weakActivity = WeakReference(owner)
    private val main = Handler(Looper.getMainLooper())
    private val closed = AtomicBoolean(false)
    private val rekeyed = AtomicBoolean(false)
    private val baseUrl: String = premiumUrl().orEmpty()
    private val vocab = owner.themeVocab()
    private val look = owner.look
    private val model = (Build.MODEL ?: "").take(64)
    @Suppress("DEPRECATION")
    private val appVersion = appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionCode

    private var activity: MainActivity? = owner
    private var dialog: Dialog? = Dialog(owner, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen).apply {
        setTitle(owner.getString(R.string.premium))
    }
    private var root: LinearLayout? = null
    private var waitingRow: LinearLayout? = null
    private var heading: TextView? = null
    private var qr: ImageView? = null
    private var address: TextView? = null
    private var code: TextView? = null
    private var line1: TextView? = null
    private var line2: TextView? = null
    private var button1: TextView? = null
    private var button2: TextView? = null
    private var leave: Application.ActivityLifecycleCallbacks? = null
    private var renderId = 0
    private var action1 = 0
    private var action2 = 0

    init {
        val ground = if (owner.dark) 0xFF101114.toInt() else 0xFFE9ECEF.toInt()
        val content = LinearLayout(owner).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(owner.dp(48), owner.dp(40), owner.dp(48), owner.dp(40))
            isFocusable = true
            contentDescription = owner.getString(R.string.premium)
        }
        val body = LinearLayout(owner).apply { orientation = LinearLayout.VERTICAL }
        content.addView(body, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root = content

        fun line(size: Float, color: Int, medium: Boolean = false) = owner.label("", size, look).apply {
            setTextColor(color)
            maxLines = 6
            ellipsize = null
            setLineSpacing(0f, 1.15f)
            if (medium) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            visibility = View.GONE
        }
        fun add(v: View, lp: LinearLayout.LayoutParams) = body.addView(v, lp)
        fun lp(top: Int = 0, wrap: Boolean = false) =
            LinearLayout.LayoutParams(if (wrap) WRAP_CONTENT else MATCH_PARENT, WRAP_CONTENT).apply {
                if (top > 0) topMargin = owner.dp(top)
            }

        val waitTitle = line(32f, look.focusInk(), medium = true).apply { text = owner.getString(R.string.premium) }
        val scan = line(17f, look.restInk()).apply { text = owner.getString(R.string.premium_scan); visibility = View.VISIBLE }
        val addr = line(17f, look.valueInk()).apply { textDirection = View.TEXT_DIRECTION_LTR; visibility = View.VISIBLE }
        val codeView = line(44f, look.focusInk(), medium = true).apply { textDirection = View.TEXT_DIRECTION_LTR; visibility = View.VISIBLE }
        address = addr
        code = codeView
        val qrView = ImageView(owner).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = owner.getString(R.string.premium_scan)
        }
        qr = qrView
        val info = LinearLayout(owner).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            addView(waitTitle, lp())
            addView(scan, lp(14))
            addView(addr, lp(12))
            addView(codeView, lp(6))
        }
        val row = LinearLayout(owner).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(qrView, LinearLayout.LayoutParams(owner.dp(220), owner.dp(220)).apply { marginEnd = owner.dp(40) })
            addView(info, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            visibility = View.GONE
        }
        waitingRow = row
        add(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        val title = line(32f, look.focusInk(), medium = true).apply { visibility = View.VISIBLE }
        heading = title
        val l1 = line(19f, look.restInk())
        val l2 = line(19f, look.restInk())
        line1 = l1
        line2 = l2
        val b1 = owner.premiumButton("") { click(1) }
        val b2 = owner.premiumButton("") { click(2) }
        b1.visibility = View.GONE
        b2.visibility = View.GONE
        button1 = b1
        button2 = b2
        add(title, lp())
        add(l1, lp(20))
        add(l2, lp(14))
        add(b1, lp(24, wrap = true))
        add(b2, lp(12, wrap = true))

        val scroll = ScrollView(owner).apply {
            isVerticalScrollBarEnabled = false
            clipChildren = false
            background = owner.glass.blur?.let { blur ->
                LayerDrawable(arrayOf(
                    BitmapDrawable(owner.resources, blur).apply { gravity = Gravity.FILL },
                    ColorDrawable(ground and 0xFFFFFF or (0x99 shl 24)),
                ))
            } ?: ColorDrawable(ground)
            addView(content)
        }
        dialog?.setContentView(scroll)
    }

    fun show() {
        val a = activity ?: return
        val d = dialog ?: return
        val lifecycle = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityDestroyed(activity: Activity) { if (activity === a) d.dismiss() }
            override fun onActivityCreated(activity: Activity, state: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, out: Bundle) {}
        }
        leave = lifecycle
        app.registerActivityLifecycleCallbacks(lifecycle)
        d.setOnDismissListener {
            if (premiumPage === d) premiumPage = null
            close()
        }
        d.show()
        premiumPage = d
        start(false)
    }

    private fun close() {
        if (!closed.compareAndSet(false, true)) return
        leave?.let { app.unregisterActivityLifecycleCallbacks(it) }
        leave = null
        qr?.setImageDrawable(null)
        qr = null
        waitingRow = null
        heading = null
        address = null
        code = null
        line1 = null
        line2 = null
        button1 = null
        button2 = null
        root = null
        dialog = null
        activity = null
    }

    private fun post(block: () -> Unit) {
        main.post { if (!closed.get()) block() }
    }

    private fun focusLater(target: View?) {
        val id = ++renderId
        val view = target ?: root ?: return
        view.post {
            if (closed.get() || id != renderId) return@post
            val chosen = if (view.isAttachedToWindow) view else root
            if (chosen != null && !chosen.hasFocus()) chosen.requestFocus()
        }
    }

    private fun setLine(view: TextView?, value: String?) {
        if (view == null) return
        if (value == null) {
            view.visibility = View.GONE
        } else {
            view.text = value
            view.visibility = View.VISIBLE
        }
    }

    private fun setButton(view: TextView?, res: Int) {
        if (view == null) return
        if (res == 0) {
            view.visibility = View.GONE
        } else {
            val text = appContext.getString(res)
            view.text = text
            view.contentDescription = text
            view.visibility = View.VISIBLE
        }
    }

    private fun showMain(line1Text: String?, line2Text: String?, b1: Int = 0, act1: Int = 0, b2: Int = 0, act2: Int = 0, focus: View?) {
        waitingRow?.visibility = View.GONE
        heading?.visibility = View.VISIBLE
        setLine(line1, line1Text)
        setLine(line2, line2Text)
        setButton(button1, b1)
        setButton(button2, b2)
        action1 = act1
        action2 = act2
        focusLater(focus)
    }

    private fun renderWaiting(code: String) {
        val a = activity ?: return
        val base = baseUrl.takeIf { it.isNotEmpty() } ?: return
        val wait = waitingRow ?: return
        wait.visibility = View.VISIBLE
        heading?.visibility = View.GONE
        setLine(line1, null)
        setLine(line2, null)
        setButton(button1, 0)
        setButton(button2, 0)
        this.address?.text = base.substringAfter("://")
        this.code?.text = code
        qr?.setImageBitmap(runCatching { a.qrBitmap("$base/#$code", a.dp(220)) }.getOrNull())
        focusLater(root)
    }

    private fun renderConnected(owner: String?, progress: String?) {
        val a = activity ?: return
        showMain(owner?.let { a.getString(R.string.premium_connected_to, it) }, progress, focus = null)
    }

    private fun renderSuccess(owner: String?, installed: Int, total: Int) {
        val a = activity ?: return
        showMain(
            owner?.let { a.getString(R.string.premium_connected_to, it) },
            a.getString(R.string.premium_installed, installed, total),
            R.string.premium_choose_theme, ACTION_CHOOSE, R.string.premium_check_themes, ACTION_OPEN, button1,
        )
    }

    private fun renderMessage(message: String, buttonRes: Int = 0) {
        showMain(message, null, if (buttonRes == 0) R.string.setup_try_again else buttonRes, ACTION_OPEN, focus = button1)
    }

    private fun click(which: Int) {
        when (if (which == 1) action1 else action2) {
            ACTION_NEW_CODE -> start(true)
            ACTION_CHOOSE -> chooseTheme()
            else -> start(false)
        }
    }

    private fun start(newCode: Boolean) {
        if (closed.get()) return
        showMain(null, null, focus = null)
        Thread({ flow(newCode) }, "plume-premium").start()
    }

    private fun say(res: Int, buttonRes: Int = 0) {
        post { renderMessage(appContext.getString(res), buttonRes) }
    }

    private fun say(text: String) = post { renderMessage(text) }

    private fun flow(pairOnly: Boolean) {
        if (closed.get()) return
        val base = baseUrl
        val secret = readOrCreateSecret() ?: return
        if (pairOnly) {
            pairFlow(base, secret)
            return
        }
        val answer = themes(base, secret, appVersion)
        if (answer.fail != FAIL_NONE) failedFlow(base, answer.fail)
        else if (answer.waiting) pairFlow(base, secret)
        else connectedFlow(base, secret, answer)
    }

    private fun readOrCreateSecret(): String? {
        val read = TvSecret.read(appContext)
        if (read.state == SECRET_FOUND) return read.secret
        if (read.state == SECRET_MISSING) {
            val fresh = newSecret()
            if (TvSecret.store(appContext, fresh)) return fresh
        }
        say(R.string.premium_server_problem)
        return null
    }

    private fun pairFlow(base: String, secret: String) {
        val answer = pair(base, secret, model, appVersion)
        if (answer.fail != FAIL_NONE) {
            failedFlow(base, answer.fail)
            return
        }
        if (answer.waiting) {
            val code = answer.code.orEmpty()
            post { renderWaiting(code) }
            pollFlow(base, secret, answer.expiresIn)
            return
        }
        val answerThemes = themes(base, secret, appVersion)
        if (answerThemes.fail != FAIL_NONE) failedFlow(base, answerThemes.fail)
        else if (answerThemes.waiting) say(R.string.premium_server_problem)
        else connectedFlow(base, secret, answerThemes)
    }

    private fun pollFlow(base: String, secret: String, expiresIn: Int) {
        val deadline = System.currentTimeMillis() + expiresIn.toLong().coerceAtLeast(1L) * 1000L
        var nextPoll = System.currentTimeMillis()
        while (!closed.get()) {
            val now = System.currentTimeMillis()
            if (now >= deadline) {
                post { showMain(null, null, R.string.premium_new_code, ACTION_NEW_CODE, focus = button1) }
                return
            }
            val a = weakActivity.get()
            if (a == null || a.isDestroyed || a.isFinishing) return
            if (!a.resumed) {
                if (!pause(250L)) return
                continue
            }
            if (now < nextPoll) {
                if (!pause(minOf(250L, nextPoll - now))) return
                continue
            }
            val answer = themes(base, secret, appVersion)
            if (answer.fail != FAIL_NONE) {
                when (answer.fail) {
                    FAIL_UNAUTHORIZED -> {
                        rekeyFlow(base)
                        return
                    }
                    FAIL_NO_PREMIUM -> {
                        say(R.string.premium_no_premium)
                        return
                    }
                    else -> {
                        val seconds = answer.retryAfter.takeIf { it > 0 }?.toLong() ?: 5L
                        nextPoll = System.currentTimeMillis() + seconds.coerceAtLeast(1L) * 1000L
                    }
                }
            } else if (answer.waiting) {
                nextPoll = System.currentTimeMillis() + PREMIUM_POLL_MS
            } else {
                connectedFlow(base, secret, answer)
                return
            }
        }
    }

    private fun pause(ms: Long): Boolean {
        var left = ms
        while (left > 0 && !closed.get()) {
            val step = minOf(left, 200L)
            try {
                Thread.sleep(step)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                return false
            }
            left -= step
        }
        return !closed.get()
    }

    private fun failedFlow(base: String, fail: Int) {
        when (fail) {
            FAIL_UNAUTHORIZED -> rekeyFlow(base)
            FAIL_NO_PREMIUM -> say(R.string.premium_no_premium)
            FAIL_NETWORK -> say(R.string.premium_no_internet)
            else -> say(R.string.premium_server_problem)
        }
    }

    private fun rekeyFlow(base: String) {
        if (!rekeyed.compareAndSet(false, true)) {
            say(R.string.premium_server_problem)
            return
        }
        TvSecret.delete(appContext)
        val fresh = newSecret()
        if (!TvSecret.store(appContext, fresh)) {
            say(R.string.premium_server_problem)
            return
        }
        pairFlow(base, fresh)
    }

    private fun connectedFlow(base: String, secret: String, answer: ThemesAnswer) {
        if (answer.needsUpdate) {
            say(R.string.premium_needs_update)
            return
        }
        val folder = ThemeAssets.folder(appContext)
        val pending = missingThemes(answer.themes.orEmpty(), folder, appVersion, vocab)
        if (pending.isEmpty()) {
            say(R.string.premium_nothing_new, R.string.premium_check_themes)
            return
        }
        post { renderConnected(answer.owner, null) }
        val prefs = appContext.getSharedPreferences("home", Context.MODE_PRIVATE)
        val bundled = appContext.assets.list("themes")?.toSet().orEmpty()
        val summary = installThemes(
            base, secret, pending, folder, premiumKeys(), bundled, appVersion, vocab,
            { id -> themeSettings(prefs.all, id) },
            ::premiumImageSize,
            cancelled = { closed.get() },
        ) { index, total ->
            val owner = answer.owner
            val progress = appContext.getString(R.string.premium_installing, index, total)
            post { renderConnected(owner, progress) }
        }
        if (closed.get() || summary.cancelled) return
        when {
            summary.storageFull -> say(R.string.premium_storage_full)
            summary.noPremium -> say(R.string.premium_no_premium)
            summary.unauthorized -> rekeyFlow(base)
            summary.failed > 0 -> say(
                appContext.getString(R.string.premium_installed, summary.installed, summary.pending) + " " +
                    appContext.getString(R.string.setup_try_again) + ".",
            )
            else -> post { renderSuccess(answer.owner, summary.installed, summary.pending) }
        }
    }

    private fun chooseTheme() {
        val a = activity ?: return
        dialog?.dismiss()
        themesPage?.dismiss()
        a.openThemes(force = true)
    }
}

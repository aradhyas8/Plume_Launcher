package dev.plume

import android.app.Dialog
import android.app.Instrumentation
import android.content.Context
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import dev.plume.settings.TvSecret
import dev.plume.settings.closeLauncherSettings
import dev.plume.settings.newSecret
import dev.plume.settings.openPremium
import dev.plume.settings.premiumKeys
import dev.plume.settings.premiumPage
import dev.plume.settings.premiumUrl
import dev.plume.settings.themesPage
import dev.plume.theme.PackageBuilder
import dev.plume.theme.ThemeAssets
import java.io.File
import java.util.Base64
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import dev.plume.TestServer.Reply

/**
 * The Premium page against a local server on the device: pairing, 202 then 200, two installed themes and one failure,
 * Choose a theme, a 401 that replaces the secret, and the encrypted and plain secret files. Debug builds only.
 * -e class dev.plume.PremiumCheck.
 */
class PremiumCheck(private val runner: Instrumentation) {
    private val context = runner.targetContext
    private val parts = ThemePartsCheck(runner)
    private val key = PackageBuilder.keys()
    private val ids = listOf("pc-one", "pc-two", "pc-bad")
    private val keyText = Base64.getEncoder().encodeToString(key.public.encoded)

    fun run(test: (String, () -> Unit) -> Unit) = parts.session {
        test("pairing installs two themes and one fails, then Choose a theme", ::installFlow)
        test("Back after an install lists the new theme", ::backAfterInstall)
        test("a stored 401 gives a new secret and pairs again", ::rekey)
        test("a new TV that gets a 401 shows the error and does not loop", ::newTv401)
        test("the page says that it is checking while the server is slow", ::slowServer)
        test("an answer nested too deep shows the error", ::nestedAnswer)
        test("the secret file is encrypted and the plain fallback reads back", ::secretFiles)
    }

    private fun entries(id: String, release: Int = 1): Map<String, ByteArray> {
        val assets = context.assets
        val files = assets.list("themes/atlas")!!.associateWith { name -> assets.open("themes/atlas/$name").use { it.readBytes() } }
        val theme = files.getValue("theme.json").toString(Charsets.UTF_8)
        val renamed = theme.replaceFirst("\"id\": \"atlas\"", "\"id\": \"$id\"")
        check(renamed != theme) { "atlas has no id to replace" }
        return files + ("theme.json" to renamed.toByteArray()) + ("manifest.json" to PackageBuilder.manifest(id, release.toString()))
    }

    private fun pack(id: String, release: Int = 1): ByteArray =
        PackageBuilder.sign(PackageBuilder.zip(entries(id, release)), key.private)

    private fun themesJson(owner: String, ids: List<String>) = buildString {
        append("{\"owner\":\"").append(owner).append("\",\"themes\":[")
        ids.forEachIndexed { index, id ->
            if (index > 0) append(',')
            append("{\"id\":\"").append(id).append("\",\"release\":1,\"size\":100}")
        }
        append("],\"needsUpdate\":false}")
    }

    private fun await(what: String, timeoutMs: Long = 25_000, condition: () -> Boolean) {
        val until = SystemClock.uptimeMillis() + timeoutMs
        while (true) {
            val ok = try {
                parts.main(condition)
            } catch (_: Exception) {
                false
            }
            if (ok) return
            check(SystemClock.uptimeMillis() < until) { "$what: ${parts.main { dialogTexts(premiumPage) }}" }
            SystemClock.sleep(100)
        }
    }

    private fun texts(dialog: Dialog?): List<String> {
        val out = ArrayList<String>()
        fun walk(v: View) {
            if (v is TextView) v.text?.toString()?.let(out::add)
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        dialog?.window?.decorView?.let(::walk)
        return out
    }

    private fun dialogTexts(dialog: Dialog?): List<String> = texts(dialog)

    private fun button(dialog: Dialog?, text: String): View? {
        var found: View? = null
        fun walk(v: View) {
            if (found == null && v is TextView && v.text?.toString() == text && v.isFocusable) found = v
            if (v is ViewGroup) for (i in 0 until v.childCount) if (found == null) walk(v.getChildAt(i))
        }
        dialog?.window?.decorView?.let(::walk)
        return found
    }

    private fun hasText(dialog: Dialog?, text: String) = texts(dialog).any { it == text || it.contains(text) }

    private fun listedThemes(): Set<String> {
        val found = HashSet<String>()
        fun walk(v: View) {
            if (v is ImageView && v.isFocusable && v.contentDescription != null) {
                (v.parent as? View)?.tag?.toString()?.let(found::add)
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        themesPage?.window?.decorView?.let(::walk)
        return found
    }

    private fun cleanFiles() {
        TvSecret.file(context).delete()
        ids.forEach { File(ThemeAssets.folder(context), it).deleteRecursively() }
    }

    private fun rowWithText(text: String): View? {
        val list = parts.home.settingsList
        for (index in 0 until list.childCount) {
            val child = list.getChildAt(index)
            var found = false
            fun walk(v: View) {
                if ((v as? TextView)?.text?.toString() == text) found = true
                if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(child)
            if (found) return child
        }
        return null
    }

    private fun titleOf(v: View?): String? {
        if (v == null) return null
        var title: String? = null
        fun walk(v: View) {
            if (title == null && v is TextView) title = v.text?.toString()
            if (title == null && v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(v)
        return title
    }

    private fun premiumButton(): View? {
        var found: View? = null
        fun walk(v: View) {
            if (found == null && v is TextView && v.text?.toString() == parts.home.getString(R.string.premium) && v.isFocusable) found = v
            if (found == null && v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        themesPage?.window?.decorView?.let(::walk)
        return found
    }

    /** Opens the Premium page the way a viewer does: Settings, Style, Themes row, OK, then OK on Premium. */
    private fun openPremiumViaThemes() {
        val home = parts.home
        parts.main { home.findViewById<View>(R.id.launcherSettings).performClick() }
        parts.await("Settings did not open for the Premium page") { home.findViewById<View>(R.id.settingsScrim).isShown }
        val style = parts.main { checkNotNull(rowWithText(home.getString(R.string.section_style))) { "Style row not found in Settings" } }
        parts.main { check(style.requestFocus()) { "Style row did not take focus" } }
        parts.await("Style row did not take focus") { home.currentFocus === style }
        runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        parts.await("Style section did not open") {
            home.findViewById<TextView>(R.id.settingsTitle).text.toString() == home.getString(R.string.section_style)
        }
        parts.await("Theme row did not take focus in Style") { titleOf(home.currentFocus) == home.getString(R.string.theme) }
        runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        parts.await("Themes row did not take focus") { titleOf(home.currentFocus) == home.getString(R.string.themes) }
        runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        parts.await("The Themes page did not open") {
            themesPage != null && themesPage?.window?.decorView?.hasWindowFocus() == true && themesPage?.currentFocus is ImageView
        }
        openPremiumFromThemes()
    }

    private fun openPremiumFromThemes() {
        parts.await("The Themes page did not gain focus") { themesPage?.window?.decorView?.hasWindowFocus() == true }
        val button = parts.main { checkNotNull(premiumButton()) { "No Premium button on the Themes page" } }
        parts.main { check(button.requestFocus()) { "Premium button did not take focus" } }
        parts.await("Premium button did not take focus") { themesPage?.currentFocus === button }
        runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        parts.await("The Premium page did not open") {
            premiumPage != null && premiumPage?.window?.decorView?.hasWindowFocus() == true
        }
    }

    private fun withHome(body: () -> Unit) {
        cleanFiles()
        parts.open("classic", "dark")
        try {
            body()
        } finally {
            parts.main {
                premiumPage?.dismiss()
                themesPage?.dismiss()
            }
            premiumUrl = BuildConfig.PREMIUM_URL
            premiumKeys = BuildConfig.PREMIUM_KEYS
            cleanFiles()
            parts.finish()
        }
    }

    private fun installFlow() {
        val good1 = pack(ids[0])
        val good2 = pack(ids[1])
        val bad = pack(ids[2])
        var pairCount = 0
        var themesCount = 0
        var badDownloads = 0
        val secrets = ArrayList<String>()
        TestServer { request ->
            val auth = request.headers["authorization"].orEmpty().removePrefix("Bearer ")
            when {
                request.method == "POST" && request.path == "/v1/pair" -> {
                    secrets += auth
                    pairCount++
                    Reply(200, """{"status":"waiting","code":"PREVIEW$pairCount","expiresIn":900}""")
                }
                request.path.startsWith("/v1/themes?app=") -> {
                    themesCount++
                    when (themesCount) {
                        1 -> Reply(202, "")
                        else -> Reply(200, themesJson("a***@g***.com", ids))
                    }
                }
                request.path == "/v1/themes/${ids[0]}/1" -> Reply(200, good1)
                request.path == "/v1/themes/${ids[1]}/1" -> Reply(200, good2)
                request.path == "/v1/themes/${ids[2]}/1" -> {
                    badDownloads++
                    if (badDownloads == 1) Reply(404, "{}") else Reply(200, bad)
                }
                else -> Reply(404, "{}")
            }
        }.use { server ->
            withHome {
                premiumUrl = server.base
                premiumKeys = keyText
                openPremiumViaThemes()
                val code = "PREVIEW1"
                await("The pairing screen did not show the code") {
                    premiumPage != null && hasText(premiumPage, code)
                }
                await("The page did not show the partial result") {
                    hasText(premiumPage, context.getString(R.string.premium_installed, 2, 3))
                }
                check(File(ThemeAssets.folder(context), ids[0]).isDirectory) { "First theme is not installed" }
                check(File(ThemeAssets.folder(context), ids[1]).isDirectory) { "Second theme is not installed" }
                check(!File(ThemeAssets.folder(context), ids[2]).exists()) { "The failed theme was installed" }
                check(secrets.isNotEmpty()) { "The server never saw the TV secret" }
                val firstSecret = secrets.first()
                check(TvSecret.read(context) == firstSecret) { "The secret is not stored" }
                val bytes = TvSecret.file(context).readBytes()
                check(bytes[0] == TvSecret.ENCRYPTED) { "The secret file is not encrypted: kind ${bytes[0]}" }
                check(!String(bytes, Charsets.ISO_8859_1).contains(firstSecret)) { "The encrypted file holds the plain secret" }

                parts.main {
                    val retry = checkNotNull(button(premiumPage, context.getString(R.string.setup_try_again))) { "No Try again button" }
                    retry.performClick()
                }
                await("The retry did not install all themes") {
                    hasText(premiumPage, context.getString(R.string.premium_installed, 1, 1))
                }
                await("No Choose a theme button") {
                    button(premiumPage, context.getString(R.string.premium_choose_theme)) != null
                }
                check(button(premiumPage, context.getString(R.string.premium_check_themes)) != null) { "No Check for new themes button" }
                parts.main {
                    checkNotNull(button(premiumPage, context.getString(R.string.premium_choose_theme))).performClick()
                }
                await("The Themes page did not reopen") { themesPage != null && premiumPage == null }
                await("The Themes page does not list the installed themes") {
                    listedThemes().containsAll(ids)
                }
                // Home closes the Premium page with the settings panel.
                openPremiumFromThemes()
                parts.main { parts.home.closeLauncherSettings() }
                await("Home did not close the Premium page") {
                    premiumPage == null && themesPage == null && !parts.home.findViewById<View>(R.id.settingsScrim).isShown
                }
            }
        }
    }

    private fun backAfterInstall() {
        val good = pack(ids[0])
        TestServer { request ->
            when {
                request.path.startsWith("/v1/themes?app=") -> Reply(200, themesJson("a***@g***.com", ids.take(1)))
                request.path == "/v1/themes/${ids[0]}/1" -> Reply(200, good)
                else -> Reply(404, "{}")
            }
        }.use { server ->
            withHome {
                premiumUrl = server.base
                premiumKeys = keyText
                TvSecret.store(context, newSecret())
                openPremiumViaThemes()
                check(ids[0] !in parts.main { listedThemes() }) { "The theme is listed before it is installed" }
                await("The theme was not installed") { hasText(premiumPage, context.getString(R.string.premium_installed, 1, 1)) }
                runner.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                await("Back does not list the new theme") { premiumPage == null && ids[0] in listedThemes() }
                await("The Themes page has no focus after Back") {
                    themesPage?.window?.decorView?.hasWindowFocus() == true && themesPage?.currentFocus is ImageView
                }
            }
        }
    }

    private fun rekey() {
        val before = newSecret()
        val paired = Collections.synchronizedList(ArrayList<String>())
        val themesSecrets = Collections.synchronizedList(ArrayList<String>())
        var pairs = 0
        TestServer { request ->
            val auth = request.headers["authorization"].orEmpty().removePrefix("Bearer ")
            when {
                request.method == "POST" && request.path == "/v1/pair" -> {
                    paired += auth
                    pairs++
                    Reply(200, """{"status":"waiting","code":"REKEY$pairs","expiresIn":900}""")
                }
                request.path.startsWith("/v1/themes?app=") -> {
                    themesSecrets += auth
                    if (auth == before) Reply(401, "{}") else Reply(202, "")
                }
                else -> Reply(404, "{}")
            }
        }.use { server ->
            withHome {
                premiumUrl = server.base
                premiumKeys = keyText
                TvSecret.store(context, before)
                openPremiumViaThemes()
                await("A 401 did not make a new secret and pair again", timeoutMs = 10_000) { paired.isNotEmpty() }
                check(themesSecrets.firstOrNull() == before) { "The stored secret was not tried first" }
                val fresh = paired[0]
                check(fresh != before) { "The secret did not change after 401" }
                check(TvSecret.read(context) == fresh) { "The new secret is not stored" }
                await("The new pairing code is not on the page") { hasText(premiumPage, "REKEY1") }
            }
        }
    }

    private fun newTv401() {
        val paired = Collections.synchronizedList(ArrayList<String>())
        var pairs = 0
        TestServer { request ->
            val auth = request.headers["authorization"].orEmpty().removePrefix("Bearer ")
            when {
                request.method == "POST" && request.path == "/v1/pair" -> {
                    paired += auth
                    pairs++
                    Reply(200, """{"status":"waiting","code":"NEWTV$pairs","expiresIn":900}""")
                }
                request.path.startsWith("/v1/themes?app=") -> Reply(401, "{}")
                else -> Reply(404, "{}")
            }
        }.use { server ->
            withHome {
                premiumUrl = server.base
                premiumKeys = keyText
                openPremiumViaThemes()
                await("A new TV that gets a 401 did not show the error") {
                    hasText(premiumPage, context.getString(R.string.premium_server_problem))
                }
                check(pairs == 1 && paired.size == 1) { "A new TV paired $pairs times after a 401" }
                check(TvSecret.read(context) == paired[0]) { "A new TV changed its secret after a 401" }
            }
        }
    }

    private fun slowServer() {
        val answer = CountDownLatch(1)
        TestServer { answer.await(8, TimeUnit.SECONDS); Reply(500, "{}") }.use { server ->
            withHome {
                premiumUrl = server.base
                premiumKeys = keyText
                openPremiumViaThemes()
                await("The page did not say that it is checking") { hasText(premiumPage, context.getString(R.string.checking)) }
                answer.countDown()
                await("The page did not show the error") { hasText(premiumPage, context.getString(R.string.premium_server_problem)) }
            }
        }
    }

    private fun nestedAnswer() = TestServer { Reply(200, "{\"status\":" + "[".repeat(60_000)) }.use { server ->
        withHome {
            premiumUrl = server.base
            premiumKeys = keyText
            openPremiumViaThemes()
            await("An answer nested too deep did not show the error") {
                hasText(premiumPage, context.getString(R.string.premium_server_problem))
            }
        }
    }

    private fun secretFiles() {
        val file = TvSecret.file(context)
        try {
            file.delete()
            check(TvSecret.read(context) == null) { "A secret without a file" }
            val secret = newSecret()
            TvSecret.store(context, secret)
            val bytes = file.readBytes()
            check(bytes[0] == TvSecret.ENCRYPTED && secret !in String(bytes, Charsets.ISO_8859_1)) { "The secret is not encrypted: ${bytes[0]}" }
            check(TvSecret.read(context) == secret) { "The encrypted secret does not read" }
            file.writeBytes(bytes.apply { this[size - 1] = (this[size - 1] + 1).toByte() })
            check(TvSecret.read(context) == null) { "A changed file reads" }
            val plain = newSecret()
            TvSecret.store(context, plain, keystore = false)
            check(file.readBytes()[0] == TvSecret.PLAIN && TvSecret.read(context) == plain) { "The plain secret does not read" }
            file.writeBytes(byteArrayOf(42, 1, 2))
            check(TvSecret.read(context) == null) { "An unknown file reads" }
        } finally {
            file.delete()
        }
    }
}

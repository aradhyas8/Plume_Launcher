package dev.plume

import android.app.Activity
import android.app.Instrumentation
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import dev.plume.home.Prog

/**
 * Run on a test emulator with -e class dev.plume.CardLinksCheck. Opens cards and reads the start request Plume makes;
 * nothing else opens. The test app plays the app that published the cards (see the androidTest manifest).
 */
class CardLinksCheck(private val runner: Instrumentation) {
    fun run() = with(runner) {
        targetContext.getSharedPreferences("home", Context.MODE_PRIVATE).edit()
            .putBoolean("setup_shown", true).putString("theme", "light")
            .putString("seen_notes", targetContext.packageManager.getPackageInfo(targetContext.packageName, 0).versionName).commit()
        val activity = startActivitySync(Intent(targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        val publisher = context.packageName
        val missing = ComponentName("no.such.app", "no.such.app.Play")
        val started = ArrayList<Intent>()
        // Answers each start itself, except one for an app that is not there: Android must refuse that one.
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                started += Intent(intent)
                return if (intent.component == missing) null else Instrumentation.ActivityResult(Activity.RESULT_OK, null)
            }
        }
        fun open(link: String?, pkg: String? = publisher): Intent {
            started.clear()
            runOnMainSync { activity.homeCards.open(Prog("Show", "", 0, null, link, pkg)) }
            return started.lastOrNull() ?: error("Nothing opened for $link")
        }
        addMonitor(monitor)
        try {
            // #324: a web link opened in the browser, though the app that published the card opens it.
            val web = open("intent://publisher.example/play/7#Intent;scheme=https;action=android.intent.action.VIEW;launchFlags=0x4000000;S.from=card;end")
            check(web.component == ComponentName(publisher, "dev.plume.CardLinkFixtureActivity")) { "Card left the app that published it: $web" }
            check(web.dataString == "https://publisher.example/play/7" && web.getStringExtra("from") == "card") { "Card link changed: $web" }
            check(web.flags == Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP) { "Card flags changed: ${web.flags}" }
            check(open("https://publisher.example/play/7").component?.packageName == publisher) { "Plain web link left the app" }

            // Links the publisher does not open, or keeps to itself, still go to any app that takes them.
            for ((link, pkg) in listOf("https://other.example/7" to publisher, "https://private.example/7" to publisher,
                "https://publisher.example/7" to null, "https://publisher.example/7" to "no.such.app")) {
                val any = open(link, pkg)
                check(any.component == null && any.`package` == null && any.dataString == link) { "Link of $pkg was tied to an app: $any" }
            }
            // A link that already names its app is left alone.
            val named = open("intent://publisher.example/7#Intent;scheme=https;package=com.example.player;end")
            check(named.`package` == "com.example.player" && named.component == null) { "Named app changed: $named" }
            val exact = open("intent:#Intent;component=com.example.player/.Play;end")
            check(exact.component == ComponentName("com.example.player", "com.example.player.Play")) { "Named screen changed: $exact" }

            // No link, or one Android cannot start: the publisher's own home screen.
            for (link in listOf(null, "intent:#Intent;component=no.such.app/.Play;end")) {
                val home = open(link)
                check(home.hasCategory(Intent.CATEGORY_LEANBACK_LAUNCHER) && home.component?.packageName == publisher) { "No fallback for $link: $home" }
            }
        } finally {
            removeMonitor(monitor)
            runOnMainSync { activity.finish() }
        }
    }
}

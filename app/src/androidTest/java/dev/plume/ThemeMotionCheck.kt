package dev.plume

import android.animation.ValueAnimator
import android.app.Instrumentation
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import dev.plume.home.Cards
import dev.plume.home.Prog
import dev.plume.home.outOfSight
import dev.plume.theme.readThemeFallback
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Phase 3A of the theme engine on a real Home: motion, enter and exit, layers, panels and baked pictures, on the debug
 * sample Atlas (layers, panel, mask, blur, paged apps, a cut-out in front of the clock) and Desk (focus, selected, enter
 * and exit on the note card). A focus or selected change runs and ends at the right look, 40 rapid keys leave one focused
 * show at place 0 and nothing moving, a state switch ends visible or hidden and focus is never on a node on its way out, a
 * panel opens, holds focus and Back closes it, masked and layered pictures are drawn, animations off are at once, five
 * recreations leave one Activity, an idle Home draws no frame, and a broken file or the shipped themes leave Classic and
 * the four shipped themes as they were. In a right-to-left language the shows keep the diagonal of the left-to-right window.
 * Shows are test data put in the way EmulatorUiCheck does it (showWatchNext). Needs
 * an emulator, no TV, an English device. -e class dev.plume.ThemeMotionCheck.
 */
class ThemeMotionCheck(private val runner: Instrumentation) {
    internal val parts = ThemePartsCheck(runner)
    private val context = runner.targetContext
    private val density = context.resources.displayMetrics.density
    private val home get() = parts.home
    private val shows = 6
    private val picture = File(context.cacheDir, "motion-fixture.png")
    private val orange = Color.rgb(230, 110, 20)

    /** Atlas places 1 and 2 (dp, from the selected one); -1 and -2 are the same with the signs turned. */
    private val places = mapOf(0 to (0f to 0f), 1 to (52f to 22f), 2 to (100f to 42f), -1 to (-52f to -22f), -2 to (-100f to -42f))

    fun run(test: (String, () -> Unit) -> Unit) = session {
        test("atlas/builds with shows and keys reach everything") { builds() }
        test("atlas/focus and selected animations run and end right") { focusAndSelected() }
        test("atlas/items sit on a diagonal, both sides, and loop") { diagonal() }
        test("atlas/a right-to-left language keeps the diagonal of a left-to-right window") { diagonalInRtlLanguage() }
        test("atlas/40 rapid keys leave one focused show at place 0 and nothing moving") { rapidKeys() }
        test("atlas/panel opens, holds focus and Back closes it") { panel() }
        test("atlas/masked and blurred pictures are baked and drawn") { maskedPictures() }
        test("atlas/the cut-out is drawn over the clock") { layered() }
        test("atlas/an item is out of sight once nothing in it shows") { sight() }
        test("atlas/cover with Clear glass shows the cover") { coverClear() }
        test("atlas/glass follows a move on slow frames") { glassFollows() }
        test("atlas/a step in the shows does not ask the glass to follow") { showStepLeavesGlass() }
        test("atlas/a hidden glass plate does not ask the glass to follow") { hiddenGlassLeavesGlass() }
        test("atlas/animations off are at once") { animationsOff() }
        test("atlas/recreate five times leaves one Activity") { recreateFiveTimes() }
        test("atlas/idle Home draws no frame") { atlas(shows); idle("atlas") }
        test("desk/note card enters and exits, focus stays on a shown node") { noteCard() }
        test("desk/focus and selected motion on the inputs") { deskInputs() }
        test("board and desk still build, keep focus on fast keys, and idle") { samples() }
        test("a broken theme file falls back to Classic") { broken() }
        test("classic, rail, reel and wall build with no parts and idle") { shipped() }
    }

    /** Runs [body] in a session of [parts], with the show picture there and the system's animations on; both are put back. */
    internal fun session(body: () -> Unit) = parts.session {
        val scale = parts.shell("settings get global animator_duration_scale").trim()
        try {
            // CI starts with animations disabled. The motion checks need normal speed until animationsOff().
            enableAnimations()
            writePicture()
            body()
        } finally {
            var failure: Throwable? = null
            fun step(body: () -> Unit) { try { body() } catch (e: Throwable) { if (failure == null) failure = e } }
            step { parts.close() }
            step { parts.shell(if (scale == "null" || scale.isEmpty()) "settings delete global animator_duration_scale" else "settings put global animator_duration_scale $scale") }
            step { picture.delete() }
            failure?.let { throw it }
        }
    }

    // --- Fixture ----------------------------------------------------------------------------------------------

    /** One flat colour, so a masked or blurred copy of it is easy to find in a screenshot. */
    internal fun writePicture(width: Int = 640, format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG) {
        val bmp = Bitmap.createBitmap(width, width * 9 / 16, Bitmap.Config.ARGB_8888).apply { eraseColor(orange) }
        try {
            picture.outputStream().use { check(bmp.compress(format, 100, it)) { "Could not write the show picture" } }
        } finally {
            bmp.recycle()
        }
    }

    private fun atlas(n: Int) {
        parts.close()
        parts.open("atlas", "light")
        seed(n)
    }

    /** [n] shows called "Motion show k" (a [name] of its own starts and ends like that), each with the flat picture. The refresh that Home starts with must land first or it would replace them. */
    internal fun seed(n: Int, pkg: (Int) -> String = { "dev.plume.test.card$it" }, name: (Int) -> String = { "Motion show $it" }) {
        parts.await("The first cards refresh did not settle") { home.homeCards.watchKey != null }
        val drained = CountDownLatch(1)
        home.io.execute { drained.countDown() }
        check(drained.await(5, TimeUnit.SECONDS)) { "The cards refresh did not drain before the shows were put in" }
        runner.runOnMainSync {
            home.homeCards.showWatchNext(Cards(emptyList(), null, List(n) {
                Prog(name(it), "Episode $it", 20 + 10 * it, "file://${picture.absolutePath}", null, pkg(it))
            }))
        }
        parts.await("The shows did not appear") { rawItems().count { it.isShown } >= minOf(n, 3) }
        rest() // the first look is at rest, whatever motion the shows came in with
    }

    // --- What is on screen ------------------------------------------------------------------------------------

    private fun <T> main(body: () -> T): T = parts.main(body)

    /** The show items, by index. Main thread. */
    private fun rawItems(): List<View> =
        parts.collect(home.window.decorView) { it.contentDescription?.startsWith("Motion show") == true }.sortedBy { index(it) }

    private fun index(v: View) = v.contentDescription.toString().substringAfterLast(' ').toInt()

    internal fun rawShow(k: Int) = rawItems().first { index(it) == k }

    /** The index of the focused show, or -1. */
    private fun current(): Int = main { home.currentFocus?.takeIf { it.contentDescription?.startsWith("Motion show") == true }?.let(::index) ?: -1 }

    /** The alpha a view is drawn with: its own times every parent's, up to [root]. */
    private fun effAlpha(v: View, root: View): Float {
        var a = 1f
        var x: View? = v
        while (x != null) {
            a *= x.alpha
            if (x === root) break
            x = x.parent as? View
        }
        return a
    }

    internal fun title(item: View) = parts.collect(item) { it is TextView && it.text.startsWith("Motion show") }.first()

    /** How visible the name of show [k] is. Main thread. */
    private fun titleAlpha(k: Int): Float = rawShow(k).let { effAlpha(title(it), it) }

    /** Where the middle of a view is in the window, with every scale on the way. */
    private fun middle(v: View): Pair<Float, Float> {
        val at = IntArray(2)
        v.getLocationInWindow(at)
        var sx = 1f
        var sy = 1f
        var x: View? = v
        while (x != null) {
            sx *= x.scaleX
            sy *= x.scaleY
            x = x.parent as? View
        }
        return (at[0] + v.width * sx / 2) to (at[1] + v.height * sy / 2)
    }

    /** Show [at] is the focused, shown one in the middle of its box, and every other show stands at its place. Main thread. */
    private fun checkPlaces(at: Int, what: String) {
        val items = rawItems()
        val selected = items.first { index(it) == at }
        check(selected.isFocused && selected.isShown) { "$what: show $at is not the focused, shown one" }
        val (cx, cy) = middle(selected)
        val (bx, by) = middle(selected.parent as View)
        check(abs(cx - bx) <= 6 * density && abs(cy - by) <= 14 * density) { "$what: show $at is at ($cx, $cy), its box middle at ($bx, $by), density $density" }
        for (v in items) {
            var step = ((index(v) - at) % items.size + items.size) % items.size
            if (step > items.size / 2) step -= items.size
            val place = places[step]
            if (place == null) {
                check(!v.isShown || effAlpha(v, v.rootView) < 0.02f) { "$what: show ${index(v)} (step $step) is still shown" }
                continue
            }
            check(v.isShown) { "$what: show ${index(v)} (step $step) is not shown" }
            val (x, y) = middle(v)
            check(abs(x - cx - place.first * density) <= 5 * density && abs(y - cy - place.second * density) <= 5 * density) {
                "$what: show ${index(v)} is at (${(x - cx) / density}, ${(y - cy) / density}) dp from show $at, not at $place"
            }
        }
    }

    /** What [read] shows on each frame while [during] runs. */
    internal fun <T> traced(read: () -> T, during: () -> Unit): List<T> {
        val seen = ArrayList<T>()
        val decor = main { home.window.decorView }
        val listener = ViewTreeObserver.OnPreDrawListener {
            runCatching { read() }.getOrNull()?.let { seen += it }
            true
        }
        main { decor.viewTreeObserver.addOnPreDrawListener(listener) }
        try {
            during()
        } finally {
            main { decor.viewTreeObserver.removeOnPreDrawListener(listener) }
        }
        return seen.toList()
    }

    /** How many frames are drawn in [ms]. */
    private fun drawsIn(ms: Long): Int {
        val n = AtomicInteger()
        val decor = main { home.window.decorView }
        val listener = ViewTreeObserver.OnPreDrawListener { n.incrementAndGet(); true }
        main { decor.viewTreeObserver.addOnPreDrawListener(listener) }
        try {
            SystemClock.sleep(ms)
        } finally {
            main { decor.viewTreeObserver.removeOnPreDrawListener(listener) }
        }
        return n.get()
    }

    /** Returns once nothing was drawn for 400 ms: whatever moved has arrived. */
    internal fun rest() {
        val until = SystemClock.uptimeMillis() + 10_000
        while (drawsIn(400) > 0) check(SystemClock.uptimeMillis() < until) { "Home does not come to rest" }
    }

    /** Nothing moves, so nothing draws. The clock may tick once in a window: three tries. */
    internal fun idle(what: String) {
        var draws = -1
        repeat(3) {
            SystemClock.sleep(800)
            draws = drawsIn(1500)
            if (draws == 0) return
        }
        error("$what draws $draws frames in 1.5 s with nothing moving")
    }

    private fun key(code: Int) = parts.key(code)

    // --- Atlas ------------------------------------------------------------------------------------------------

    private fun builds() {
        atlas(shows)
        check(home.homePack.id == "atlas") { "Home shows ${home.homePack.id}, not atlas: the file was refused" }
        check(main { home.parts } != null) { "atlas has no parts" }
        check(main { rawItems().size } == shows) { "atlas shows ${main { rawItems().size }} items, not $shows" }
        // From the first focus, real keys: the menu control and an app are close, no key is a dead end, and Down and Up come back.
        val first = checkNotNull(main { home.currentFocus }) { "atlas has no first focus" }
        val dist = HashMap<View, Int>().apply { put(first, 0) }
        val queue = ArrayDeque(listOf(first))
        val dead = ArrayList<String>()
        while (queue.isNotEmpty() && dist.size < 14) {
            val v = queue.removeFirst()
            if (dist.getValue(v) >= 3) continue
            var moved = false
            for (code in listOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN)) {
                parts.focus(v)
                key(code)
                val next = main { home.currentFocus } ?: continue
                if (next === v) continue
                moved = true
                if (next !in dist) { dist[next] = dist.getValue(v) + 1; queue += next }
            }
            if (!moved) dead += parts.name(v)
        }
        check(dead.isEmpty()) { "atlas: no key leaves $dead" }
        val button = main { parts.card("menuButton") }
        check((dist[button] ?: 99) <= 6) { "atlas: the menu control is not within six presses (${dist[button]})" }
        check(main { dist.keys.any { it.parent === home.homeApps.host } }) { "atlas: no app tile within three presses" }
    }

    /**
     * Focus on an app tile makes it grow in several frames and it ends at its look; the next show's name fades in while the
     * old one fades out, and they end at 1 and 0.
     */
    private fun focusAndSelected() {
        atlas(shows)
        parts.focus(main { rawShow(0) })
        val fade = traced({ titleAlpha(1) }) { key(KeyEvent.KEYCODE_DPAD_RIGHT); SystemClock.sleep(1200) }
        check(fade.size >= 2) { "the selected change drew ${fade.size} frames" }
        check(fade.any { it in 0.02f..0.98f }) { "the new name jumped to its end, it never faded: $fade" }
        check(fade.max() <= 1.001f) { "the name overshot 1: ${fade.max()}" }
        check(fade.last() >= 0.98f) { "the new name ends at ${fade.last()}, not 1" }
        check(main { titleAlpha(0) } <= 0.02f) { "the old name ends at ${main { titleAlpha(0) }}, not 0" }
        check(current() == 1) { "Right did not select the next show: ${current()}" }
        main { checkPlaces(1, "after one step") }

        val tile = main { home.homeApps.host!!.getChildAt(0) }
        val grow = traced({ tile.scaleX }) { main { tile.requestFocus() }; SystemClock.sleep(900) }
        check(grow.any { it > 1.005f && it < 1.115f }) { "the tile jumped to its focused look, it never grew: $grow" }
        check(abs(grow.last() - 1.12f) <= 0.03f) { "the focused tile ends at ${grow.last()}, not 1.12" }
        val back = traced({ tile.scaleX }) { parts.focus(main { rawShow(1) }); SystemClock.sleep(900) }
        check(back.last() <= 1.03f) { "the tile ends at ${back.last()} after focus left it" }
    }

    /** Both sides are shown on a diagonal, an item three steps away is not, and the last is followed by the first. */
    private fun diagonal() {
        atlas(shows)
        parts.focus(main { rawShow(0) })
        main { checkPlaces(0, "at rest") }
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        SystemClock.sleep(1200)
        main { checkPlaces(1, "after Right") }
        key(KeyEvent.KEYCODE_DPAD_LEFT)
        key(KeyEvent.KEYCODE_DPAD_LEFT)
        SystemClock.sleep(1200)
        check(current() == shows - 1) { "Left from the first show went to ${current()}, not the last (loop)" }
        main { checkPlaces(shows - 1, "after the loop") }
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        SystemClock.sleep(1200)
        check(current() == 0) { "Right from the last show went to ${current()}, not the first (loop)" }
    }

    /** Plume's window stays left to right in every language, so the shows must too. Only the configuration changes; Home is built again on it. */
    private fun diagonalInRtlLanguage() {
        parts.close()
        parts.open("atlas", "light") // no shows yet: building Home again would drop them, and the focus on one
        val config = home.resources.configuration
        val locale = config.locales[0]
        try {
            parts.inPlace {
                config.setLayoutDirection(Locale.forLanguageTag("ar"))
                home.parts!!.setState("feel", "quick")
            }
            seed(shows)
            check(main { home.resources.configuration.layoutDirection } == View.LAYOUT_DIRECTION_RTL) { "The language is not right to left" }
            check(main { home.window.decorView.layoutDirection } == View.LAYOUT_DIRECTION_LTR) { "The window is not left to right" }
            parts.focus(main { rawShow(0) })
            main { checkPlaces(0, "in a right-to-left language") }
        } finally {
            main { config.setLayoutDirection(locale) }
        }
    }

    private fun rapidKeys() {
        atlas(shows)
        parts.focus(main { rawShow(0) })
        val onShown = traced({ home.currentFocus?.isShown != false }) {
            repeat(40) { runner.sendKeyDownUpSync(if (it % 7 == 6) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT) }
            rest() // the items that left by the edge come in after they are out: more than 1 s, longer on slow frames
        }
        check(onShown.size > 5 && onShown.all { it }) { "focus was on a hidden node during the keys" }
        runner.waitForIdleSync()
        val focused = main { rawItems().filter { it.isFocused } }
        check(focused.size == 1) { "${focused.size} shows have focus after the keys" }
        val at = current()
        check(at >= 0) { "focus is not on a show after the keys" }
        main { checkPlaces(at, "after 40 keys") }
        fun snapshot() = main { rawItems().flatMap { listOf(it.translationX, it.translationY, it.scaleX, it.scaleY, it.alpha, effAlpha(title(it), it)) } }
        val one = snapshot()
        SystemClock.sleep(250)
        val two = snapshot()
        check(one.indices.all { abs(one[it] - two[it]) <= 0.002f }) { "something still moves after Home came to rest" }
        idle("atlas after 40 keys")
    }

    private fun panelControls(button: View): List<View> = main { home.parts!!.controls.filter { it !== button } }

    private fun panel() {
        atlas(3)
        val button = main { parts.card("menuButton") }
        val inside = panelControls(button)
        check(inside.size == 3) { "the panel has ${inside.size} controls, not 3" }
        val root = main { (inside[0].parent as View).parent as View }
        check(main { !root.isShown && home.parts!!.panel == null }) { "the panel shows before it was opened" }

        parts.focus(button)
        val opening = traced({ root.alpha }) {
            key(KeyEvent.KEYCODE_DPAD_CENTER)
            parts.await("The panel did not open") { home.parts!!.panel == "menu" && root.isShown }
            SystemClock.sleep(800)
        }
        check(opening.any { it < 0.9f }) { "the panel did not fade in: $opening" }
        check(main { root.alpha } >= 0.98f && main { root.translationY } == 0f) { "the panel does not end at its look" }
        parts.await("Focus did not move into the panel") { home.currentFocus in inside }
        // Focus stays inside whatever is pressed.
        repeat(3) {
            for (code in listOf(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)) {
                key(code)
                check(main { home.currentFocus in inside }) { "key $code took focus out of the open panel to ${main { home.currentFocus?.let { parts.name(it) } }}" }
            }
        }
        // Back closes it, focus is back where it was at once, and the panel takes no focus while it leaves.
        val decor = main { home.window.decorView }
        val closing = ArrayList<Boolean>()
        val leaveListener = ViewTreeObserver.OnPreDrawListener {
            if (home.parts!!.panel == null) closing += home.currentFocus in inside
            true
        }
        main { decor.viewTreeObserver.addOnPreDrawListener(leaveListener) }
        try {
            key(KeyEvent.KEYCODE_BACK)
            parts.await("Back did not close the panel") { home.parts!!.panel == null }
            parts.await("The panel did not close") { home.parts!!.panel == null && !root.isShown }
        } finally {
            main { decor.viewTreeObserver.removeOnPreDrawListener(leaveListener) }
        }
        check(closing.isNotEmpty() && closing.none { it }) { "focus was in the panel while it closed" }
        check(main { button.isFocused }) { "Back did not return focus to the control that opened the panel" }
        check(main { inside.none { home.parts!!.takesFocus(it) } }) { "a closed panel still takes focus" }

        // The Close control does the same.
        parts.key(KeyEvent.KEYCODE_DPAD_CENTER, on = button)
        parts.await("The panel did not open again") { home.parts!!.panel == "menu" && root.isShown }
        val close = main { inside.first { it.contentDescription?.toString() == "Close" } }
        parts.await("Focus was not in the panel") { home.currentFocus in inside }
        parts.key(KeyEvent.KEYCODE_DPAD_CENTER, on = close)
        parts.await("Close did not close the panel") { home.parts!!.panel == null && !root.isShown && button.isFocused }
    }

    /** A picture drawn as a view draws it: the ImageView on a bitmap of its own size. Main thread. */
    private fun render(v: ImageView): Bitmap =
        Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }

    private fun near(c: Int, to: Int, tolerance: Int) =
        abs(Color.red(c) - Color.red(to)) <= tolerance && abs(Color.green(c) - Color.green(to)) <= tolerance && abs(Color.blue(c) - Color.blue(to)) <= tolerance

    private fun screenshot(): Bitmap = checkNotNull(runner.uiAutomation.takeScreenshot()) { "no screenshot" }

    private fun maskedPictures() {
        atlas(1) // alone, so no other show lies under the corners of the mask
        parts.focus(main { rawShow(0) })
        val item = main { rawShow(0) }
        parts.await("The pictures were not baked") { parts.collect(item) { it is ImageView && it.width > 200 * density && it.drawable != null }.size >= 2 }
        val (poster, blur) = main { parts.collect(item) { it is ImageView && it.width > 200 * density }.map { it as ImageView } }
        main {
            val p = render(poster)
            check(Color.alpha(p.getPixel(p.width / 2, p.height / 2)) == 255) { "the masked picture is not opaque in the middle" }
            check(near(p.getPixel(p.width / 2, p.height / 2), orange, 40)) { "the masked picture's middle is not the show's picture" }
            check(Color.alpha(p.getPixel(4, 4)) == 0 && Color.alpha(p.getPixel(p.width - 5, p.height - 5)) == 0) { "the corners of the mask were not cut" }
            // A blur has no detail, and the mask file is smaller than the blurred copy: the copy stays small. The other one keeps the node's pixels.
            check(blur.width > dev.plume.ui.BLUR_W) { "the node is only ${blur.width} px wide, so the check below proves nothing" }
            val blurW = (blur.drawable as android.graphics.drawable.BitmapDrawable).bitmap.width
            check(blurW <= dev.plume.ui.BLUR_W) { "the blurred picture is $blurW px wide, the most is ${dev.plume.ui.BLUR_W}" }
            val posterW = (poster.drawable as android.graphics.drawable.BitmapDrawable).bitmap.width
            check(posterW == poster.width) { "the masked picture is $posterW px wide in a node ${poster.width} px wide" }
            val b = render(blur)
            check(Color.alpha(b.getPixel(b.width / 2, 2)) <= 20) { "the blurred copy does not fade to nothing at its top" }
            check(Color.alpha(b.getPixel(b.width / 2, b.height - 3)) >= 200) { "the blurred copy is not there under the text" }
            check(Color.alpha(b.getPixel(4, b.height - 4)) == 0) { "the blurred copy is not cut by the mask" }
            check(near(b.getPixel(b.width / 2, b.height - 3), orange, 40)) { "the blurred copy lost the picture's colour" }
        }
        // And on the screen: the picture inside the mask, the wallpaper outside.
        val r = Rect()
        main { poster.getGlobalVisibleRect(r) }
        val shot = screenshot()
        val inside = shot.getPixel(r.centerX(), r.centerY())
        val outside = shot.getPixel(r.left + 6, r.top + 6)
        check(near(inside, orange, 50)) { "the screen shows #${Integer.toHexString(inside)} inside the mask, not the picture" }
        check(!near(outside, orange, 90)) { "the screen shows the picture outside the mask (#${Integer.toHexString(outside)})" }
    }

    private fun layered() {
        atlas(3)
        val clock = main {
            parts.collect(home.window.decorView) { it is TextView && it.isShown && Regex("""\d+:\d{2}.*""").matches(it.text) }.maxByOrNull { (it as TextView).textSize } as TextView
        }
        val scene = main { parts.collect(home.window.decorView) { it is ImageView && it.isShown && it.width == (380 * density).roundToInt() && it.height == (190 * density).roundToInt() }.map { it as ImageView } }
        check(scene.size == 2) { "the scene has ${scene.size} pictures, not a background and a cut-out" }
        val (back, front) = scene
        parts.await("The two theme pictures did not load") { back.drawable != null && front.drawable != null }
        main {
            // Trim cached copies. The screenshot below must still show both visible images.
            val engine = checkNotNull(home.parts)
            check(engine.cachedPictureBytes > 0) { "Empty image cache before trim" }
            home.onTrimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
            check(engine.cachedPictureBytes == 0) { "Trim left decoded pictures in the cache" }
            val group = clock.parent as ViewGroup
            check(group.indexOfChild(back) < group.indexOfChild(clock) && group.indexOfChild(clock) < group.indexOfChild(front)) { "the clock is not between the background and the cut-out" }
        }
        val cut = context.assets.open("themes/atlas/front.webp").use { BitmapFactory.decodeStream(it) }
        val bg = context.assets.open("themes/atlas/bg.webp").use { BitmapFactory.decodeStream(it) }
        val r = Rect()
        val band = Rect()
        main {
            front.getGlobalVisibleRect(r)
            val width = clock.paint.measureText(clock.text.toString())
            val (mx, my) = middle(clock)
            band.set((mx - width / 2).toInt(), (my - clock.textSize * 0.3f).toInt(), (mx + width / 2).toInt(), (my + clock.textSize * 0.3f).toInt())
        }
        val shot = screenshot()
        var opaque = 0
        var right = 0
        var white = 0
        for (sy in band.top..band.bottom step 3) for (sx in band.left..band.right step 3) {
            val px = ((sx - r.left) * cut.width / r.width()).coerceIn(0, cut.width - 1)
            val py = ((sy - r.top) * cut.height / r.height()).coerceIn(0, cut.height - 1)
            val c = shot.getPixel(sx, sy)
            if (Color.alpha(cut.getPixel(px, py)) == 255) {
                opaque++
                if (near(c, cut.getPixel(px, py), 40)) right++
            } else if (Color.red(c) > 235 && Color.green(c) > 235 && Color.blue(c) > 235) white++
        }
        check(opaque >= 8) { "the cut-out has only $opaque opaque points over the clock" }
        check(right >= opaque * 8 / 10) { "the cut-out shows on $right of $opaque points over the clock: the clock is drawn over it" }
        check(white >= 20) { "the clock is not drawn between the picture and the cut-out ($white white points)" }
        // The picture behind: its sun is where the file puts it.
        val sx = r.left + (88 * r.width() / bg.width)
        val sy = r.top + (64 * r.height() / bg.height)
        check(near(shot.getPixel(sx, sy), bg.getPixel(88, 64), 45)) { "the background picture is not drawn at its sun" }
    }

    /** A box past the edge is out of sight only when no child reaches back in, or when its corners cut that child. */
    private fun sight() {
        atlas(shows)
        val content = main { home.findViewById<ViewGroup>(android.R.id.content) }
        val child = main { View(home) }
        val inner = main { FrameLayout(home).apply { clipChildren = false; addView(child, 100, 100) } }
        val box = main { FrameLayout(home).apply { clipChildren = false; addView(inner, 100, 100) } }
        val host = main { FrameLayout(home).apply { clipChildren = false; addView(box, 100, 100); content.addView(this) } }
        try {
            parts.await("The box was not laid out") { child.width == 100 }
            main {
                check(!outOfSight(box, 24)) { "a box in the window is out of sight" }
                box.translationX = -110f
                check(!outOfSight(box, 24)) { "the shadow of the box does not count" }
                box.translationX = -1000f
                check(outOfSight(box, 24)) { "a box past the edge is in sight" }
                child.translationX = 1200f
                check(!outOfSight(box, 24)) { "a child that reaches into the window does not count" }
                box.clipToOutline = true
                check(outOfSight(box, 24)) { "a child cut by the corners of the box counts" }
            }
        } finally {
            main { content.removeView(host) }
        }
    }

    /** The Background setting "Show picture" with Clear glass: the selected show's picture stands in for the wallpaper. */
    private fun coverClear() {
        val prefs = context.getSharedPreferences("home", android.content.Context.MODE_PRIVATE)
        atlas(3)
        prefs.edit().putString("glass_style", "clear").putString("theme_set.atlas.back", "show").commit()
        parts.recreated { home.recreate() }
        check(main { home.look.glass.active } == dev.plume.ui.CLEAR) { "glass is not Clear" }
        // First load fails. Restore the same URI at thumbnail size, then simulate network recovery.
        check(picture.delete())
        try {
            seed(3)
            parts.await("The cover was never requested") { home.cover != null }
            writePicture(64)
            main { home.homeCards.retryPosters() }
            parts.await("The cover did not recover") { home.cover?.now != null }
            main { check(!checkNotNull(home.cover?.now).thumb.isRecycled) { "Recycled cover thumbnail" } }
        } finally {
            writePicture()
        }
        // The selection rests 300 ms, then the picture is read and fades in: how long that takes is the emulator's.
        var c = 0
        for (i in 1..16) {
            SystemClock.sleep(500)
            c = screenshot().let { it.getPixel(it.width - 40, 40) } // top right: nothing of the theme lies there
            if (near(c, orange, 60)) break
        }
        check(near(c, orange, 60)) { "Clear glass: the top right shows #${Integer.toHexString(c)}, not the show's picture" }
    }

    /**
     * The app row moves while every frame takes 150 ms: the move then lasts longer than its rule says, and the glass, which
     * is drawn behind Home, must still end where the tiles are.
     */
    private fun glassFollows() {
        val prefs = context.getSharedPreferences("home", android.content.Context.MODE_PRIVATE)
        atlas(shows)
        prefs.edit().putString("glass_style", "frosted").putString("wp_light", "bing").putString("wp_dark", "bing").commit()
        parts.recreated { home.recreate() }
        seed(shows)
        parts.focus(main { rawShow(0) })
        rest()
        check(main { home.look.glass.active } == dev.plume.ui.FROSTED) { "glass is not Frosted" }
        val host = main { home.homeApps.host!! }
        val mover = main { home.parts!!.mover }
        val slow = object : android.view.Choreographer.FrameCallback {
            override fun doFrame(ns: Long) {
                SystemClock.sleep(150)
                if (mover.moving(host)) android.view.Choreographer.getInstance().postFrameCallback(this)
            }
        }
        main {
            mover.move(host, dev.plume.home.Place(y = -48 * density), dev.plume.theme.Motion(duration = 250))
            android.view.Choreographer.getInstance().postFrameCallback(slow)
        }
        parts.await("The row did not arrive") { !mover.moving(host) }
        SystemClock.sleep(500)
        val off = main { glassOffsets(host) }
        check(off.isNotEmpty()) { "no glass behind the app row" }
        check(off.all { abs(it) <= 2 }) { "the glass is $off px away from its tiles" }
    }

    /**
     * The shows hold no glass, so a step in them must not keep the glass layer drawing. Nothing else in atlas asks for it
     * on this step: its glass is the app tiles and the menu button, and none of them moves, grows or has focus (a focused
     * tile would start its glint, which also keeps the layer drawing); focus goes from one show to the next, and the
     * shows' nodes are not frosted. Everything is at rest first, so the layer's deadline is in the past.
     */
    private fun showStepLeavesGlass() {
        val prefs = context.getSharedPreferences("home", android.content.Context.MODE_PRIVATE)
        atlas(shows)
        prefs.edit().putString("glass_style", "frosted").putString("wp_light", "bing").putString("wp_dark", "bing").commit()
        parts.recreated { home.recreate() }
        seed(shows)
        parts.focus(main { rawShow(0) })
        rest()
        check(main { home.look.glass.active } == dev.plume.ui.FROSTED) { "glass is not Frosted" }
        check(main { home.glass.has { true } }) { "no glass tile is shown, so the check below proves nothing" }
        val before = glassUntil()
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        check(current() == 1) { "Right did not select the next show: ${current()}" }
        SystemClock.sleep(1200) // the step has arrived
        check(glassUntil() == before) { "a step in the shows asked the glass to follow for another ${glassUntil() - before} ms" }
    }

    /** How long the glass layer is asked to keep drawing: its private deadline. */
    private fun glassUntil() = main { home.glass.javaClass.getDeclaredField("until").apply { isAccessible = true }.getLong(home.glass) }

    /**
     * An item whose glass plate is hidden has nothing for the glass layer to follow. The app tile is the item: it is
     * frosted by the theme, then hidden, and its parts are told of a change to its selection (no node tests it, so only
     * the glass line of Parts.focus() runs). The old line asked for the layer's frames for any frosted node, shown or not.
     * Focus is on a show, so no tile has its glint, and everything is at rest first.
     */
    private fun hiddenGlassLeavesGlass() {
        val prefs = context.getSharedPreferences("home", android.content.Context.MODE_PRIVATE)
        atlas(shows)
        prefs.edit().putString("glass_style", "frosted").putString("wp_light", "bing").putString("wp_dark", "bing").commit()
        parts.recreated { home.recreate() }
        seed(shows)
        parts.focus(main { rawShow(0) })
        rest()
        check(main { home.look.glass.active } == dev.plume.ui.FROSTED) { "glass is not Frosted" }
        val tile = main { home.homeApps.host!!.let { h -> (0 until h.childCount).map(h::getChildAt).firstOrNull { t -> home.glass.has { it === t } } } }
        checkNotNull(tile) { "no app tile holds a shown glass plate, so the check below proves nothing" }
        try {
            main { tile.visibility = View.INVISIBLE }
            check(main { !tile.isShown && !home.glass.has { it === tile } }) { "the tile is still shown" }
            val before = glassUntil()
            main { home.parts!!.itemFocus(tile, false, true) }
            SystemClock.sleep(1200)
            check(glassUntil() == before) { "a hidden glass plate asked the glass to follow for another ${glassUntil() - before} ms" }
        } finally {
            main { home.parts!!.itemFocus(tile, false, false); tile.visibility = View.VISIBLE }
        }
    }

    /** How far below its tile each glass pane of [host] was last drawn, in px. Main thread. */
    private fun glassOffsets(host: View): List<Int> {
        fun Any.field(name: String): Any? = javaClass.getDeclaredField(name).apply { isAccessible = true }.get(this)
        val at = IntArray(2)
        home.glass.getLocationInWindow(at)
        val top = at[1]
        return (home.glass.field("tiles") as List<*>).mapNotNull { tile ->
            val v = (tile!!.field("view") as java.lang.ref.WeakReference<*>).get() as? View ?: return@mapNotNull null
            if (!v.isShown || generateSequence(v.parent) { it.parent }.none { it === host }) return@mapNotNull null
            v.getLocationInWindow(at)
            (tile.field("area") as Rect).takeIf { !it.isEmpty }?.let { it.top - (at[1] - top) } // empty: on another page
        }
    }

    private fun enableAnimations() {
        parts.shell("settings put global animator_duration_scale 1")
        parts.await("The system's animations did not turn on") { ValueAnimator.areAnimatorsEnabled() }
    }

    private fun animationsOff() {
        atlas(shows)
        parts.focus(main { rawShow(0) })
        try {
        parts.shell("settings put global animator_duration_scale 0")
        parts.await("The system's animations are still on") { !ValueAnimator.areAnimatorsEnabled() }
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        main {
            check(titleAlpha(1) >= 0.98f && titleAlpha(0) <= 0.02f) { "the names did not change at once: ${titleAlpha(0)}, ${titleAlpha(1)}" }
            checkPlaces(1, "with animations off")
        }
        val button = main { parts.card("menuButton") }
        val inside = panelControls(button)
        val root = main { (inside[0].parent as View).parent as View }
        parts.key(KeyEvent.KEYCODE_DPAD_CENTER, on = button)
        check(main { root.isShown && root.alpha >= 0.98f && root.translationY == 0f }) { "the panel did not open at once" }
        key(KeyEvent.KEYCODE_BACK)
        check(main { !root.isShown && button.isFocused }) { "the panel did not close at once" }
        } finally {
            // Also after a failure: the checks that follow need animations on.
            enableAnimations()
        }
    }

    internal fun activities(): Int {
        var n = -1
        repeat(4) {
            Runtime.getRuntime().gc() // System.gc() alone does nothing on Android
            SystemClock.sleep(400)
            n = Regex("""Activities:\s*(\d+)""").find(parts.shell("dumpsys meminfo ${context.packageName}"))?.groupValues?.get(1)?.toInt() ?: -1
            if (n == 1) return n
        }
        return n
    }

    private fun recreateFiveTimes() {
        atlas(4)
        repeat(5) { parts.recreated { home.recreate() } }
        val n = activities()
        check(n == 1) { "$n Activities after five recreations, not 1" }
        seed(4)
        idle("atlas after five recreations")
    }

    // --- Desk -------------------------------------------------------------------------------------------------

    /** The note card has two bodies (day, net); OK swaps them, one enters while the other leaves. */
    private fun noteCard() {
        parts.close()
        parts.open("desk", "light")
        val card = main { parts.card("noteCard") }
        val inner = main { (card as ViewGroup).getChildAt(2) as ViewGroup }
        val day = main { inner.getChildAt(2) }
        val net = main { inner.getChildAt(3) }
        check(main { day.isShown && !net.isShown }) { "the note starts with the day body only" }

        class Frame(val dayShown: Boolean, val dayAlpha: Float, val netShown: Boolean, val netAlpha: Float, val focusOk: Boolean)
        fun swap(wantDay: Boolean): List<Frame> {
            val frames = traced({
                Frame(day.visibility == View.VISIBLE, day.alpha, net.visibility == View.VISIBLE, net.alpha, home.currentFocus?.isShown != false)
            }) {
                parts.key(KeyEvent.KEYCODE_DPAD_CENTER, on = card)
                parts.await("The note did not change") { home.parts!!.state("note") == if (wantDay) "day" else "net" }
                SystemClock.sleep(800)
            }
            check(frames.all { it.focusOk }) { "focus was on a hidden node while the note changed" }
            val (entering, leaving) = if (wantDay) day to net else net to day
            check(main { entering.visibility == View.VISIBLE && entering.alpha >= 0.98f && entering.translationY == 0f }) { "the entering body does not end at its look" }
            check(main { leaving.visibility != View.VISIBLE }) { "the leaving body is still there at the end" }
            check(main { home.currentFocus === card }) { "focus left the note card" }
            return frames
        }
        val toNet = swap(false)
        check(toNet.any { it.netShown && it.netAlpha < 0.9f }) { "the net body did not fade in" }
        check(toNet.any { it.dayShown && it.dayAlpha < 0.9f }) { "the day body did not fade out before it went" }
        val toDay = swap(true)
        check(toDay.any { it.dayShown && it.dayAlpha < 0.9f }) { "the day body did not fade in" }
        check(toDay.any { it.netShown && it.netAlpha < 0.9f }) { "the net body did not fade out before it went" }
    }

    /** Three inputs: focus grows the mark, the name of the item the list is on is brighter than the others. */
    private fun deskInputs() {
        parts.close()
        parts.open("desk", "light")
        main {
            home.sources = List(3) { dev.plume.home.App("input.parts$it", "HDMI ${it + 1}", android.content.Intent(android.provider.Settings.ACTION_SETTINGS), android.graphics.drawable.ColorDrawable(Color.WHITE)) }
            home.parts!!.lists.forEach { it.render() }
            home.parts!!.changed("inputs")
        }
        val list = main { home.parts!!.lists.first { it.key == "inputList" } }
        parts.await("The inputs did not show") { list.count == 3 && list.first()!!.width > 0 }
        // Raw readers for the frame callbacks and for inside main {}.
        fun item(k: Int) = list.viewFor("input.parts$k")!!
        fun mark(k: Int) = parts.collect(item(k)) { it is ImageView }.first()
        fun name(k: Int) = parts.collect(item(k)) { it is TextView }.first()
        val grow = traced({ mark(0).scaleX }) { parts.focus(main { item(0) }); SystemClock.sleep(700) }
        check(grow.any { it > 1.01f && it < 1.19f }) { "the mark jumped to its focused size: $grow" }
        check(abs(grow.last() - 1.2f) <= 0.02f) { "the focused mark ends at ${grow.last()}, not 1.2" }
        check(main { effAlpha(name(0), item(0)) } >= 0.98f && main { effAlpha(name(1), item(1)) } <= 0.82f) { "the selected name is not the bright one" }
        val change = traced({ effAlpha(name(1), item(1)) }) { parts.focus(main { item(1) }); SystemClock.sleep(700) }
        check(change.any { it > 0.82f && it < 0.98f }) { "the name jumped to selected: $change" }
        check(main { effAlpha(name(1), item(1)) } >= 0.98f && main { effAlpha(name(0), item(0)) } <= 0.82f) { "the selection did not move to the second input" }
        check(main { mark(0).scaleX } <= 1.02f) { "the first mark did not shrink back after focus left it" }
    }

    // --- Nothing else changed ---------------------------------------------------------------------------------

    /**
     * ThemePartsCheck walks both from every control, but in CI with animations off. Here keys come while the last move
     * still runs.
     */
    private fun samples() {
        for (pack in listOf("board", "desk")) {
            parts.close()
            parts.open(pack, "light")
            parts.builds(pack)
            repeat(3) {
                for (code in listOf(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_UP)) {
                    key(code)
                    check(main { home.currentFocus?.isShown == true }) { "$pack: focus is on ${main { home.currentFocus }} after a fast key" }
                }
            }
            idle(pack)
        }
    }

    /** Parse faults at the file level are the unit tests'; here the store and a real Home. */
    private fun broken() {
        parts.close()
        parts.open("classic", "light")
        val good = home.assets.open("themes/atlas/theme.json").use { it.readBytes() }
        val vocab = main { home.themeVocab() }
        val read = { id: String -> if (id == "atlas") String(good).replace("\"layers\"", "\"layerz\"").toByteArray() else home.assets.open("themes/$id/theme.json").use { it.readBytes() } }
        val load = readThemeFallback("atlas", vocab, read, emptyMap(), "en", emptyMap())
        check(load.pack == null) { "a broken atlas was read" }
        check(load.reason?.contains("atlas") == true) { "the fault does not name the pack: ${load.reason}" }
        // A stored pack that does not exist: Home builds the real Classic parts.
        parts.close()
        parts.open("no-such-pack", "light")
        check(home.homePack.id == "classic") { "a missing pack gave ${home.homePack.id}" }
        check(main { home.parts?.pack?.id } == "classic") { "Classic has no Classic parts after a missing pack" }
    }

    private fun shipped() {
        for (pack in listOf("classic", "rail", "reel", "wall")) {
            parts.close()
            parts.open(pack, "light")
            if (pack == "classic") {
                check(main { home.parts?.pack?.id } == "classic") { "$pack has no parts" }
                check(main { home.parts?.panel } == null) { "$pack has an open panel" }
            } else {
                check(main { home.parts } == null) { "$pack has parts" }
            }
            // The glass layer lights an activated view as focused; only a theme's own shapes may be one.
            check(main { parts.collect(home.window.decorView) { it.isActivated } }.isEmpty()) { "$pack has an activated view" }
            idle(pack)
            if (pack == "wall") for (n in listOf(1, 8)) parts.rightStaysOnLast(n)
        }
    }
}

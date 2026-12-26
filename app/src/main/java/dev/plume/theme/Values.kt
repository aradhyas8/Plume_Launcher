package dev.plume.theme

/** One piece of a [Template]: fixed text or the name of a live value. */
internal sealed class Piece {
    data class Fixed(val text: String) : Piece()
    data class Live(val name: String) : Piece()
}

/** A text with live values in it. */
internal data class Template(val pieces: List<Piece>) {
    /** The names of the live values in it. */
    val live: List<String> get() = pieces.filterIsInstance<Piece.Live>().map { it.name }

    /** The text with every live value filled in, or null when one is missing. */
    fun render(value: (String) -> String?): String? {
        val out = StringBuilder()
        for (piece in pieces) when (piece) {
            is Piece.Fixed -> out.append(piece.text)
            is Piece.Live -> out.append(value(piece.name) ?: return null)
        }
        return out.toString()
    }
}

internal sealed class Tone {
    object Ink : Tone()
    object OnInk : Tone()
    object OnGlass : Tone()
    object None : Tone()
    data class Fixed(val argb: Int) : Tone()
}

internal sealed class Fill {
    object Glass : Fill()
    data class Plain(val tone: Tone) : Fill()
    data class Gradient(val colors: List<Int>) : Fill()
}

/** What may change on a built View; null = not given. */
internal data class Change(
    val text: Template? = null, val src: Template? = null, val value: Template? = null, val color: Tone? = null,
    val fill: Fill? = null, val visible: Boolean? = null, val alpha: Float? = null, val scale: Float? = null,
    val x: Int? = null, val y: Int? = null,
) {
    /** [over]'s given values win. */
    fun with(over: Change) = Change(
        over.text ?: text, over.src ?: src, over.value ?: value, over.color ?: color, over.fill ?: fill,
        over.visible ?: visible, over.alpha ?: alpha, over.scale ?: scale, over.x ?: x, over.y ?: y,
    )
}

/** All [tests] (name to wanted value) must hold for [set] to apply. */
internal data class When(val tests: Map<String, String>, val set: Change)

/** Applies every matching entry on [base]; the last match wins. */
internal fun List<When>.applyTo(base: Change, value: (String) -> String?): Change =
    fold(base) { acc, w -> if (w.tests.all { (name, wanted) -> value(name) == wanted }) acc.with(w.set) else acc }

internal enum class Act(val storedName: String) {
    ALL_APPS("openAllApps"), RECENTS("openRecentApps"), INPUTS("openInputs"), TIMER("openTimer"),
    NETWORK("openNetwork"), PLUME_SETTINGS("openPlumeSettings"), TV_SETTINGS("openTvSettings"),
    SCREENSAVER("startScreensaver"), NEXT_SHOWS("nextShowList"), SET("set"), NEXT("next"),
}

internal data class Action(val act: Act, val state: String? = null, val value: String? = null)

internal enum class Source(val storedName: String) { INPUTS("inputs"), CONTROLS("controls") }

/** One of the theme's states. With a [title] it is a user setting; [labels] name its values. Texts are already translated. */
internal data class State(val name: String, val values: List<String>, val title: String? = null, val labels: List<String> = emptyList())

/** Every default of the parts, in one place; the documentation prints [table]. */
internal object Defaults {
    const val TEXT_SIZE = 15
    const val TEXT_FACE = "normal"
    const val TEXT_LINES = 1
    const val TEXT_ALIGN = "start"
    const val TEXT_FIT = "ellipsis"
    const val IMAGE_CROP = "fill"
    const val SHAPE_SHADOW = 0
    const val PROGRESS_SHAPE = "bar"
    const val PROGRESS_THICKNESS = 4
    const val LIST_ITEMS = "row"
    const val LIST_GAP = 0
    const val VISIBLE = true
    const val ALPHA = 1f
    const val SCALE = 1f
    const val OFFSET = 0

    val table: List<Pair<String, String>> = listOf(
        "text.size" to "$TEXT_SIZE", "text.face" to TEXT_FACE, "text.color" to "ink", "text.lines" to "$TEXT_LINES",
        "text.align" to TEXT_ALIGN, "text.fit" to TEXT_FIT,
        "image.crop" to IMAGE_CROP, "image.color" to "ink for icons, none for pictures", "image.radius" to "style tileRadius for pictures, 0 for icons",
        "shape.fill" to "glass", "shape.radius" to "style tileRadius", "shape.shadow" to "$SHAPE_SHADOW",
        "progress.shape" to PROGRESS_SHAPE, "progress.thickness" to "$PROGRESS_THICKNESS", "progress.color" to "ink", "progress.track" to "color at 25%",
        "list.items" to LIST_ITEMS, "list.gap" to "$LIST_GAP",
        "visible" to "$VISIBLE", "alpha" to "$ALPHA", "scale" to "$SCALE", "x" to "$OFFSET", "y" to "$OFFSET",
    )
}

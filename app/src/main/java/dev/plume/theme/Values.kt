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
    /** The strongest colour of the show's or app's picture, made to read on what is behind it. */
    object Accent : Tone()
    data class Fixed(val argb: Int) : Tone()
}

internal sealed class Fill {
    object Glass : Fill()
    data class Plain(val tone: Tone) : Fill()
    data class Gradient(val colors: List<Int>) : Fill()
}

/** Four sides as parts (0-1) of a node's own size; start and end follow the layout direction. */
internal data class Edges(val top: Float, val start: Float, val bottom: Float, val end: Float)

/** A cubic timing curve through (0,0), (x1,y1), (x2,y2) and (1,1). */
internal data class Ease(val x1: Float, val y1: Float, val x2: Float, val y2: Float) {
    companion object {
        val LINEAR = Ease(0f, 0f, 1f, 1f)
        val IN = Ease(.4f, 0f, 1f, 1f)
        val OUT = Ease(0f, 0f, .2f, 1f)
        val IN_OUT = Ease(.4f, 0f, .2f, 1f)
    }
}

/**
 * How a node goes from one look to the next, after [delay] ms: along [ease] in [duration] ms (null: the style's focus time),
 * or as a spring that never swings past its end when [spring] is given (its rate, 1/s: it settles in about 6 / rate seconds).
 */
internal data class Motion(val duration: Int? = null, val ease: Ease = Ease.OUT, val delay: Int = 0, val spring: Float? = null)

/**
 * `items: "layers"`: where an item stands by its place, the steps from the selected one (0). An item outside [places] is not
 * shown; one whose look has `visible: false` only passes through that place.
 */
internal data class Layers(val places: Map<Int, Layer>, val loop: Boolean = false, val motion: Motion? = null)

/** How a stack behind the wallpaper's foreground may change so that it can be read there: its scale, and how far up it may go in dp. */
internal data class BehindFit(val least: Float = 1f, val most: Float = 1f, val rise: Int = 0)

/** One place: the item's look there, and its drawing order ([z] null: the nearer to the selected one, the higher). */
internal data class Layer(val look: Change, val z: Int? = null)

/** What may change on a built View; null = not given. */
internal data class Change(
    val text: Template? = null, val src: Template? = null, val value: Template? = null, val color: Tone? = null,
    val fill: Fill? = null, val visible: Boolean? = null, val alpha: Float? = null, val scale: Float? = null,
    val x: Int? = null, val y: Int? = null, val clip: Edges? = null,
    /** Only on `cards`, see [Node.cover]. */
    val cover: String? = null,
) {
    /** [over]'s given values win. */
    fun with(over: Change) = Change(
        over.text ?: text, over.src ?: src, over.value ?: value, over.color ?: color, over.fill ?: fill,
        over.visible ?: visible, over.alpha ?: alpha, over.scale ?: scale, over.x ?: x, over.y ?: y, over.clip ?: clip, over.cover ?: cover,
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
    SCREENSAVER("startScreensaver"), POWER("openPower"), NEXT_SHOWS("nextShowList"), SET("set"), NEXT("next"),
    OPEN("open"), CLOSE("close"),
    START_TIMER("startTimer"), ADD_TIMER("addTimer"), TOGGLE_TIMER("toggleTimer"), STOP_TIMER("stopTimer"), CUSTOM_TIMER("customTimer"),
    TOGGLE_MEDIA("toggleMedia"), PREVIOUS_MEDIA("previousMedia"), NEXT_MEDIA("nextMedia"),
}

/** [state]: the state of set and next, or the panel of open. */
internal data class Action(val act: Act, val state: String? = null, val value: String? = null)

internal enum class Source(val storedName: String) { INPUTS("inputs"), CONTROLS("controls"),
    /** The shows of `cards`, for dots and the like: it follows their selection and takes no focus. */
    SHOWS("shows"),
    /** The show lists the user can switch between. */
    LISTS("showLists") }

/**
 * One of the theme's states. With a [title] it is a user setting; [labels] name its values, [help] says what it is for and
 * [icon] names one of Plume's icons. Texts are already translated.
 * [focus]: the values are ids of nodes, and the state is the one that has focus in it; it keeps the last when none has.
 * [from]: the name of one of Plume's own settings; [values] are its values, the first the default.
 * [only]: another setting and its value that must hold for this setting to be shown.
 */
internal data class State(
    val name: String, val values: List<String>, val title: String? = null, val labels: List<String> = emptyList(), val focus: Boolean = false,
    val help: String? = null, val icon: String? = null, val from: String? = null, val only: Only? = null,
)

/** The other setting that must have [value] for this setting to be shown; [label] stays readable for older theme files. */
internal data class Only(val state: String, val value: String, val label: String)

/** Every default of the parts, in one place; the documentation prints [table]. */
internal object Defaults {
    const val TEXT_SIZE = 15
    const val TEXT_FACE = "normal"
    const val TEXT_SPACING = 0f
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
        "text.size" to "$TEXT_SIZE", "text.face" to TEXT_FACE, "text.spacing" to "$TEXT_SPACING", "text.color" to "ink", "text.lines" to "$TEXT_LINES",
        "text.align" to TEXT_ALIGN, "text.fit" to TEXT_FIT,
        "image.crop" to IMAGE_CROP, "image.color" to "ink for icons, none for pictures", "image.radius" to "style tileRadius for pictures, 0 for icons",
        "shape.fill" to "glass", "shape.radius" to "style tileRadius", "shape.shadow" to "$SHAPE_SHADOW",
        "progress.shape" to PROGRESS_SHAPE, "progress.thickness" to "$PROGRESS_THICKNESS", "progress.color" to "ink", "progress.track" to "color at 25%",
        "list.items" to LIST_ITEMS, "list.gap" to "$LIST_GAP",
        "visible" to "$VISIBLE", "alpha" to "$ALPHA", "scale" to "$SCALE", "x" to "$OFFSET", "y" to "$OFFSET",
        "motion.duration" to "style focus.duration", "motion.ease" to "out", "motion.delay" to "${Motion().delay}", "exit" to "enter",
    )
}

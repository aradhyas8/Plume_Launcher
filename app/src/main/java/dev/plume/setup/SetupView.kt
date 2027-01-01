package dev.plume.setup

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.HELP_URL
import dev.plume.R
import dev.plume.ui.dp
import dev.plume.wallpaper.qrBitmap

internal enum class SetupAction {
    BEGIN, PREV_PHOTO, NEXT_PHOTO, CONTINUE, AGREE, NOT_NOW,
    OPEN_ACCESSIBILITY, OPEN_APP_INFO, NO_MENU, TRY_AGAIN, USE_SWITCH, SHOW_IT,
}

private const val OPAQUE_BG = 0xFF040E1C.toInt()

internal class SetupView(activity: MainActivity) : FrameLayout(activity) {
    var onAction: ((SetupAction) -> Unit)? = null

    private val a = activity
    private val pills = ArrayList<TextView>()
    private var activePill: TextView? = null
    private var laterShow: TextView? = null
    private var laterNot: TextView? = null

    init {
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        clipChildren = false
        isFocusable = false
    }

    fun render(stage: SetupStage, photo: SetupPhoto, device: SetupDevice) {
        activePill = null
        removeAllViews()
        pills.clear()
        laterShow = null
        laterNot = null

        if (stage == SetupStage.SWITCH || stage == SetupStage.DONE) {
            setBackgroundColor(Color.TRANSPARENT)
            visibility = GONE
            return
        }
        visibility = VISIBLE
        background = null
        setBackgroundColor(if (stage == SetupStage.NOTICE || stage == SetupStage.ADB) OPAQUE_BG else Color.TRANSPARENT)
        a.layout.content?.visibility =
            if (stage == SetupStage.WELCOME || stage == SetupStage.NOTICE || stage == SetupStage.ADB) INVISIBLE
            else VISIBLE

        when (stage) {
            SetupStage.WELCOME -> welcome(photo)
            SetupStage.ASK -> ask(R.string.setup_ask_body, selectedSdk = device.sdk)
            SetupStage.PRESS -> press(R.string.setup_press_body, button = false)
            SetupStage.PRESS_OK -> press(R.string.setup_press_ok_body, button = true)
            SetupStage.YOURS -> words(R.string.setup_yours_title, R.string.setup_yours_body)
            SetupStage.GTV_ASK -> ask(R.string.setup_gtv_ask_body, selectedSdk = 29)
            SetupStage.NOTICE -> notice()
            SetupStage.SWITCH_OFF -> {
                words(R.string.setup_switch_off_title, R.string.setup_switch_off_body)
                pill(R.string.setup_open_accessibility, SetupAction.OPEN_ACCESSIBILITY, 48, 208, selected = true)
                pill(R.string.setup_not_now, SetupAction.NOT_NOW, 272, 144)
            }
            SetupStage.FAILED -> {
                words(R.string.setup_failed_title, R.string.setup_failed_body)
                pill(R.string.setup_failed_switch, SetupAction.USE_SWITCH, 48, 192, selected = true)
                pill(R.string.setup_not_now, SetupAction.NOT_NOW, 256, 132)
            }
            SetupStage.RESTRICTED -> {
                words(R.string.setup_restricted_title, R.string.setup_restricted_body)
                pill(R.string.setup_open_app_info, SetupAction.OPEN_APP_INFO, 48, 200, selected = true)
                pill(R.string.setup_no_menu, SetupAction.NO_MENU, 264, 176)
            }
            SetupStage.ADB -> adb()
            SetupStage.LATER -> {
                words(R.string.setup_later_title, R.string.setup_later_body)
                laterShow = pill(R.string.setup_later_show, SetupAction.SHOW_IT, 48, 136, focusable = false)
                laterNot = pill(R.string.setup_not_now, SetupAction.NOT_NOW, 200, 144, focusable = false)
            }
            SetupStage.LATER_DOWN -> {
                words(R.string.setup_later_title, R.string.setup_later_body)
                laterShow = pill(R.string.setup_later_show, SetupAction.SHOW_IT, 48, 136, selected = true)
                laterNot = pill(R.string.setup_not_now, SetupAction.NOT_NOW, 200, 144)
            }
            SetupStage.SWITCH, SetupStage.DONE -> Unit
        }
        repaintPills()
        focusFirst()
    }

    /** LATER_DOWN helper: make both later buttons live and focus Show it (or Not now). */
    fun selectLaterButton(showIt: Boolean) {
        val show = laterShow ?: return
        val not = laterNot ?: return
        for (b in listOf(show, not)) {
            b.isFocusable = true
            b.isClickable = true
        }
        val target = if (showIt) show else not
        activePill = target
        repaintPills()
        requestPillFocus(target)
    }

    fun focusFirst() {
        val target = activePill?.takeIf { it.isFocusable && it.parent === this }
            ?: pills.firstOrNull { it.isFocusable && it.parent === this }
            ?: return
        activePill = target
        repaintPills()
        requestPillFocus(target)
    }

    private fun requestPillFocus(target: TextView) {
        target.requestFocus()
        if (!target.hasFocus()) target.post {
            if (target.parent === this && target.isFocusable && findFocus() == null) target.requestFocus()
        }
    }

    private fun d(v: Int) = a.dp(v)

    private fun frameLp(x: Int, y: Int, w: Int = WRAP_CONTENT, h: Int = WRAP_CONTENT) = LayoutParams(
        if (w > 0) d(w) else WRAP_CONTENT,
        if (h > 0) d(h) else WRAP_CONTENT,
    ).apply {
        leftMargin = d(x)
        topMargin = d(y)
    }

    private fun textStyle(t: TextView, size: Float, line: Float, medium: Boolean, color: Int = Color.WHITE, shadow: Boolean) {
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        t.typeface = Typeface.create(if (medium) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
        t.setTextColor(color)
        t.includeFontPadding = false
        // CSS line-height over Roboto's natural line height (1.171875 em).
        t.setLineSpacing(0f, line / (size * 1.171875f))
        if (shadow) t.setShadowLayer(d(2).toFloat(), 0f, d(1).toFloat(), 0x73000000)
    }

    private fun addText(
        text: CharSequence,
        x: Int,
        y: Int,
        width: Int,
        size: Float,
        line: Float,
        medium: Boolean = false,
        shadow: Boolean = true,
        color: Int = Color.WHITE,
        gravity: Int = Gravity.START,
    ) = TextView(a).apply {
        this.text = text
        this.gravity = gravity
        textStyle(this, size, line, medium, color, shadow)
        layoutParams = frameLp(x, y, width)
        addView(this)
    }

    private fun words(titleRes: Int, bodyRes: Int) {
        addText(a.getString(titleRes), 48, 316, 864, 36f, 42f, medium = true)
        addText(a.getString(bodyRes), 48, 366, 864, 20f, 28f)
    }

    private fun pill(
        labelRes: Int,
        action: SetupAction,
        x: Int,
        width: Int,
        y: Int = 444,
        selected: Boolean = false,
        focusable: Boolean = true,
    ) = TextView(a).apply {
        text = a.getString(labelRes)
        contentDescription = text
        gravity = Gravity.CENTER
        maxLines = 1
        textStyle(this, 18f, 22f, medium = true, shadow = false)
        layoutParams = frameLp(x, y, width, 48)
        isFocusable = focusable
        isFocusableInTouchMode = false
        isClickable = focusable
        defaultFocusHighlightEnabled = false
        setOnClickListener { onAction?.invoke(action) }
        setOnFocusChangeListener { v, focused ->
            val p = v as? TextView
            if (focused) activePill = p else if (activePill === p) activePill = null
            repaintPills()
        }
        pills += this
        if (selected && focusable) activePill = this
        addView(this)
    }

    private fun repaintPills() {
        for (p in pills) {
            val on = p === activePill
            p.background = GradientDrawable().apply {
                cornerRadius = d(24).toFloat()
                setColor(if (on) 0xFFFFFFFF.toInt() else 0x29FFFFFF)
            }
            p.setTextColor(if (on) 0xFF111111.toInt() else Color.WHITE)
        }
    }

    private fun welcome(photo: SetupPhoto) {
        addText(a.getString(R.string.setup_wordmark), 48, 30, WRAP_CONTENT, 20f, 24f, medium = true)
        addText(a.getString(R.string.setup_welcome_title), 48, 244, 864, 52f, 58f, medium = true)
        addText(a.getString(R.string.setup_welcome_body), 48, 372, 864, 20f, 28f)
        pill(R.string.setup_begin, SetupAction.BEGIN, 48, 168, selected = true)

        val row = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        fun chevron(res: Int) = ImageView(a).apply {
            setImageResource(res)
            setColorFilter(Color.WHITE)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = LinearLayout.LayoutParams(d(24), d(24))
        }
        val name = TextView(a).apply {
            text = photo.label
            contentDescription = photo.label
            maxLines = 1
            textStyle(this, 20f, 24f, medium = true, shadow = true)
            layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                marginStart = d(7)
                marginEnd = d(7)
            }
        }
        row.addView(chevron(R.drawable.ms_chevron_left))
        row.addView(name)
        row.addView(chevron(R.drawable.ms_chevron_right))
        addView(row, LayoutParams(WRAP_CONTENT, d(24), Gravity.END or Gravity.TOP).apply {
            topMargin = d(456)
            rightMargin = d(39)
        })
    }

    private fun ask(bodyRes: Int, selectedSdk: Int) {
        addText(a.getString(R.string.setup_ask_title), 48, 316, 864, 36f, 42f, medium = true)
        val body = if (selectedSdk < 29) R.string.setup_ask_body_settings else bodyRes
        addText(a.getString(body), 48, 366, 864, 20f, 28f)
        pill(R.string.setup_continue, SetupAction.CONTINUE, 48, 168, selected = true)
        pill(R.string.setup_not_now, SetupAction.NOT_NOW, 232, 144)
    }

    private fun press(bodyRes: Int, button: Boolean) {
        addText(a.getString(R.string.setup_press_title), 48, 316, 864, 36f, 42f, medium = true)
        addText(a.getString(bodyRes), 48, 366, 864, 20f, 28f)
        val key = FrameLayout(a).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF0B0F14.toInt())
            }
        }
        key.addView(ImageView(a).apply {
            setImageResource(R.drawable.ms_home_fill)
            setColorFilter(Color.WHITE)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, FrameLayout.LayoutParams(d(30), d(30), Gravity.CENTER))
        addView(key, frameLp(48, 436, 64, 64))
        if (button) pill(R.string.setup_not_now, SetupAction.NOT_NOW, 136, 144, selected = true)
    }

    private fun notice() {
        addText(a.getString(R.string.setup_notice_title), 48, 40, 864, 34f, 40f, medium = true, shadow = false)
        val scroll = ScrollView(a).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isFocusable = true
            isFocusableInTouchMode = false
            defaultFocusHighlightEnabled = false
        }
        val body = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        }
        val paragraphs = listOf(
            R.string.setup_notice_body_1,
            R.string.setup_notice_body_2,
            R.string.setup_notice_body_3,
            R.string.setup_notice_body_4,
        )
        paragraphs.forEachIndexed { i, res ->
            body.addView(TextView(a).apply {
                text = a.getString(res)
                textStyle(this, 20f, 28f, medium = i == 0, shadow = false)
                layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                    topMargin = if (i == 0) 0 else d(14)
                }
            })
        }
        scroll.addView(body)
        addView(scroll, frameLp(48, 96, 800, 465 - 96))
        pill(R.string.setup_agree_continue, SetupAction.AGREE, 48, 256, y = 465, selected = true)
        pill(R.string.setup_not_now, SetupAction.NOT_NOW, 320, 132, y = 465)
    }

    private fun adb() {
        addText(a.getString(R.string.setup_adb_title), 48, 48, 864, 36f, 42f, medium = true, shadow = false)
        addText(a.getString(R.string.setup_adb_body), 48, 106, 720, 20f, 28f, shadow = false)

        val panel = FrameLayout(a).apply {
            background = GradientDrawable().apply {
                cornerRadius = d(14).toFloat()
                setColor(0x14FFFFFF)
            }
        }
        val inner = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(d(24), d(24), d(24), d(24))
        }
        val pkg = a.packageName
        val commands = setupAdbLines(pkg)
        commands.forEachIndexed { i, line ->
            inner.addView(TextView(a).apply {
                text = wrapAdbCommand(line, pkg)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = Typeface.MONOSPACE
                setTextColor(Color.WHITE)
                includeFontPadding = false
                setLineSpacing(0f, 26f / (18f * 1.171875f))
                layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                    topMargin = if (i == 0) 0 else d(16)
                }
            })
        }
        panel.minimumHeight = d(168)
        panel.addView(inner, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(panel, frameLp(48, 190, 560))

        val qrBox = FrameLayout(a).apply {
            background = GradientDrawable().apply {
                cornerRadius = d(16).toFloat()
                setColor(Color.WHITE)
            }
        }
        qrBox.addView(ImageView(a).apply {
            setImageBitmap(a.qrBitmap(HELP_URL, d(168)))
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = a.getString(R.string.setup_adb_guide)
        }, FrameLayout.LayoutParams(d(168), d(168), Gravity.CENTER))
        addView(qrBox, frameLp(712, 190, 200, 200))
        addText(a.getString(R.string.setup_adb_guide), 712, 404, 200, 16f, 20f, medium = true, shadow = false, gravity = Gravity.CENTER)

        pill(R.string.setup_try_again, SetupAction.TRY_AGAIN, 48, 152, y = 465, selected = true)
        pill(R.string.setup_not_now, SetupAction.NOT_NOW, 216, 132, y = 465)
    }

    private fun wrapAdbCommand(line: String, pkg: String): String {
        val token = " $pkg "
        val at = line.indexOf(token)
        if (at < 0) return line
        val split = at + 1 + pkg.length
        return line.substring(0, split) + "\n  " + line.substring(split + 1)
    }
}

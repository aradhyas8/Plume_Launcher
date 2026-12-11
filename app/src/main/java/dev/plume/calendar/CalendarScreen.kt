package dev.plume.calendar

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.text.format.DateFormat
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.DECELERATE
import dev.plume.R
import dev.plume.home.animationsOn
import dev.plume.home.homeFocusable
import dev.plume.settings.openLauncherSettings
import dev.plume.ui.GlassBox
import dev.plume.ui.dp
import dev.plume.wallpaper.glassActive
import dev.plume.wallpaper.styleGlass
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/**
 * Full-screen 7-day Google Calendar page opened by pressing Down below Continue Watching.
 * Sits directly over the launcher's live/static wallpaper (transparent root) using Plume's glass cards.
 */
internal class CalendarScreen(private val a: MainActivity) {
    val root: FrameLayout by lazy { a.findViewById(R.id.calendarScreen) }
    private var returnFocus: View? = null
    private val headerButtons = ArrayList<View>()
    private var bodyContainer: FrameLayout? = null
    private var rangeLabel: TextView? = null
    private var layoutBtn: TextView? = null
    private var refreshBtn: TextView? = null

    val isOpen: Boolean get() = root.visibility == View.VISIBLE

    fun open(from: View?) {
        if (isOpen) return
        returnFocus = from
        ensureBuilt()
        CalendarStore.setListener({ if (isOpen) render() }, { if (!isOpen) open(a.currentFocus) })
        CalendarStore.refresh(a, a.prefs, force = false)

        a.findViewById<View>(R.id.content).visibility = View.INVISIBLE
        a.homeFocusable(false)
        root.visibility = View.VISIBLE
        render()

        if (a.animationsOn()) {
            root.alpha = 0f
            root.translationY = a.dp(24).toFloat()
            root.animate().alpha(1f).translationY(0f).setDuration(200).setInterpolator(DECELERATE).start()
        } else {
            root.alpha = 1f
            root.translationY = 0f
        }
        focusFirst()
    }

    fun close() {
        if (!isOpen) return
        root.animate().cancel()
        root.visibility = View.GONE
        a.findViewById<View>(R.id.content).visibility = View.VISIBLE
        a.homeFocusable(a.allApps.visibility != View.VISIBLE && a.settingsScrim.visibility != View.VISIBLE)
        val target = returnFocus?.takeIf { it.isAttachedToWindow && it.isShown }
            ?: a.lastCard?.takeIf { it.isAttachedToWindow && it.isShown }
            ?: a.lastApp?.takeIf { it.isAttachedToWindow && it.isShown }
            ?: a.appRow.getChildAt(0)
        returnFocus = null
        target?.requestFocus()
    }

    private fun ensureBuilt() {
        if (bodyContainer != null) return
        root.setBackgroundColor(Color.TRANSPARENT)
        root.removeAllViews()

        val outer = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(a.dp(40), a.dp(24), a.dp(40), a.dp(24))
        }

        // Top header bar
        val header = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        val titleCol = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
        }
        val title = TextView(a).apply {
            text = a.getString(R.string.cal_section)
            textSize = 24f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(a.fg)
            setShadowLayer(4f, 0f, 2f, if (a.dark) 0x80000000.toInt() else 0x33000000)
        }
        val range = TextView(a).apply {
            textSize = 13f
            setTextColor(a.fg)
            alpha = 0.75f
            setShadowLayer(3f, 0f, 1f, if (a.dark) 0x80000000.toInt() else 0x33000000)
        }
        rangeLabel = range
        titleCol.addView(title)
        titleCol.addView(range)
        header.addView(titleCol, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))

        headerButtons.clear()
        val lBtn = headerPill("") {
            val next = if (CalendarStore.layout(a.prefs) == "agenda") "columns" else "agenda"
            a.prefs.edit().putString(CalendarStore.PREF_LAYOUT, next).apply()
            render()
            layoutBtn?.requestFocus()
        }
        layoutBtn = lBtn
        val rBtn = headerPill(a.getString(R.string.cal_refresh)) {
            CalendarStore.refresh(a, a.prefs, force = true)
            render()
        }
        refreshBtn = rBtn
        val sBtn = headerPill(a.getString(R.string.settings)) {
            close()
            a.openLauncherSettings(R.string.cal_section)
        }
        for (btn in listOf(lBtn, rBtn, sBtn)) {
            headerButtons += btn
            header.addView(btn, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                marginStart = a.dp(8)
            })
        }

        outer.addView(header, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            bottomMargin = a.dp(14)
        })

        val body = FrameLayout(a).apply {
            clipChildren = false
            clipToPadding = false
        }
        bodyContainer = body
        outer.addView(body, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        root.addView(outer, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    private fun headerPill(labelText: String, onClick: () -> Unit): TextView {
        val tv = TextView(a).apply {
            text = labelText
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            isFocusable = true
            isClickable = true
            setPadding(a.dp(14), a.dp(7), a.dp(14), a.dp(7))
            setTextColor(a.fg)
            background = pillBg(false)
            setOnFocusChangeListener { v, hasFocus ->
                v.background = pillBg(hasFocus)
                (v as TextView).setTextColor(if (hasFocus) focusTextInk() else a.fg)
            }
            setOnClickListener { onClick() }
            setOnKeyListener { _, keyCode, event ->
                if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                    close()
                    true
                } else false
            }
        }
        return tv
    }

    private fun pillBg(focused: Boolean): GradientDrawable = GradientDrawable().apply {
        cornerRadius = a.dp(18).toFloat()
        if (focused) {
            setColor(if (a.dark) 0xF0FFFFFF.toInt() else 0xF0111827.toInt())
        } else {
            setColor(if (a.dark) 0x55000000 else 0x55FFFFFF)
            setStroke(a.dp(1), if (a.dark) 0x33FFFFFF else 0x33000000)
        }
    }

    private fun focusTextInk(): Int = if (a.dark) 0xFF111827.toInt() else 0xFFFFFFFF.toInt()

    fun render() {
        val body = bodyContainer ?: return
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val endDay = today.plusDays(6)
        val rangeFmt = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
        val syncNote = when {
            CalendarStore.syncing -> "  ·  ${a.getString(R.string.cal_syncing)}"
            CalendarStore.lastError != null -> "  ·  ${CalendarStore.lastError}"
            else -> ""
        }
        rangeLabel?.text = "${today.format(rangeFmt)} – ${endDay.format(rangeFmt)}$syncNote"

        val mode = CalendarStore.layout(a.prefs)
        layoutBtn?.text = if (mode == "columns") a.getString(R.string.cal_view_columns) else a.getString(R.string.cal_view_agenda)
        refreshBtn?.text = if (CalendarStore.syncing) a.getString(R.string.cal_syncing) else a.getString(R.string.cal_refresh)

        body.removeAllViews()

        if (CalendarStore.urls(a.prefs).isEmpty()) {
            body.addView(buildEmptyCard(), FrameLayout.LayoutParams(a.dp(500), WRAP_CONTENT, Gravity.CENTER))
            return
        }

        val days = (0L..6L).map { today.plusDays(it) }
        val byDay = groupEventsByDay(CalendarStore.events, days, zone)
        if (mode == "columns") {
            body.addView(buildColumnsView(days, byDay), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        } else {
            body.addView(buildAgendaView(days, byDay), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
    }

    private fun groupEventsByDay(events: List<CalEvent>, days: List<LocalDate>, zone: ZoneId): Map<LocalDate, List<CalEvent>> {
        val map = LinkedHashMap<LocalDate, MutableList<CalEvent>>()
        for (d in days) map[d] = ArrayList()
        for (ev in events) {
            for (d in days) {
                val dStart = d.atStartOfDay(zone).toInstant().toEpochMilli()
                val dEnd = d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                if (ev.endMs > dStart && ev.startMs < dEnd) {
                    map[d]!!.add(ev)
                }
            }
        }
        return map
    }

    private fun buildEmptyCard(): View {
        val card = makeGlassCard(a.dp(20))
        val col = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(a.dp(28), a.dp(26), a.dp(28), a.dp(26))
        }
        col.addView(TextView(a).apply {
            text = a.getString(R.string.cal_empty_title)
            textSize = 18f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(a.fg)
        })
        col.addView(TextView(a).apply {
            text = a.getString(R.string.cal_empty_desc)
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(a.fg)
            alpha = 0.78f
            setPadding(0, a.dp(8), 0, a.dp(18))
        })
        col.addView(headerPill(a.getString(R.string.cal_connect)) {
            close()
            a.openLauncherSettings(R.string.cal_connect)
        })
        card.addView(col, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        return card
    }

    // ---------- Agenda layout (vertical scrollable list grouped by day) ----------

    private fun buildAgendaView(days: List<LocalDate>, byDay: Map<LocalDate, List<CalEvent>>): View {
        val scroll = ScrollView(a).apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            setPadding(0, a.dp(2), 0, a.dp(16))
        }
        val list = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        val tf = DateFormat.getTimeFormat(a)
        val dayFmt = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())

        days.forEachIndexed { dayIdx, day ->
            val evs = byDay[day].orEmpty()
            val card = makeGlassCard(a.dp(16))
            val inner = LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(a.dp(18), a.dp(12), a.dp(18), a.dp(12))
            }

            val dayTitle = when (dayIdx) {
                0 -> "${a.getString(R.string.cal_today)} · ${day.format(dayFmt)}"
                1 -> "${a.getString(R.string.cal_tomorrow)} · ${day.format(dayFmt)}"
                else -> day.format(dayFmt)
            }
            inner.addView(TextView(a).apply {
                text = dayTitle
                textSize = 14f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(a.fg)
                alpha = if (dayIdx == 0) 1f else 0.8f
                setPadding(0, 0, 0, a.dp(6))
            })

            if (evs.isEmpty()) {
                val emptyRow = TextView(a).apply {
                    text = a.getString(R.string.cal_no_events)
                    textSize = 13f
                    setTextColor(a.fg)
                    alpha = 0.55f
                    isFocusable = true
                    setPadding(a.dp(8), a.dp(6), a.dp(8), a.dp(6))
                    setOnFocusChangeListener { v, f ->
                        v.background = if (f) rowFocusBg() else null
                    }
                }
                inner.addView(emptyRow)
            } else {
                for (ev in evs) {
                    val row = LinearLayout(a).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        isFocusable = true
                        setPadding(a.dp(10), a.dp(8), a.dp(10), a.dp(8))
                        setOnFocusChangeListener { v, f ->
                            v.background = if (f) rowFocusBg() else null
                        }
                    }
                    // Accent bar
                    val bar = View(a).apply {
                        background = GradientDrawable().apply {
                            cornerRadius = a.dp(2).toFloat()
                            setColor(calAccent(ev.calendarIndex))
                        }
                    }
                    row.addView(bar, LinearLayout.LayoutParams(a.dp(3), a.dp(24)).apply { marginEnd = a.dp(10) })

                    // Time column
                    val timeText = if (ev.allDay) a.getString(R.string.cal_all_day)
                    else "${tf.format(Date(ev.startMs))} – ${tf.format(Date(ev.endMs))}"
                    row.addView(TextView(a).apply {
                        text = timeText
                        textSize = 13f
                        fontFeatureSettings = "tnum"
                        setTextColor(a.fg)
                        alpha = 0.78f
                    }, LinearLayout.LayoutParams(a.dp(130), WRAP_CONTENT))

                    // Title + optional location
                    val textCol = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
                    textCol.addView(TextView(a).apply {
                        text = ev.title
                        textSize = 14f
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        setTextColor(a.fg)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    })
                    if (!ev.location.isNullOrBlank()) {
                        textCol.addView(TextView(a).apply {
                            text = ev.location
                            textSize = 12f
                            setTextColor(a.fg)
                            alpha = 0.65f
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        })
                    }
                    row.addView(textCol, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                    inner.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = a.dp(2) })
                }
            }

            card.addView(inner, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            list.addView(card, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = a.dp(10)
            })
        }

        scroll.addView(list, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        return scroll
    }

    // ---------- Columns layout (7-day Google Calendar week view) ----------

    private fun buildColumnsView(days: List<LocalDate>, byDay: Map<LocalDate, List<CalEvent>>): View {
        val row = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }
        val tf = DateFormat.getTimeFormat(a)
        val dowFmt = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())

        days.forEachIndexed { idx, day ->
            val evs = byDay[day].orEmpty()
            val colCard = makeGlassCard(a.dp(14))
            val col = LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(a.dp(8), a.dp(10), a.dp(8), a.dp(10))
            }

            // Day header (e.g. FRI / 11)
            val head = LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(0, 0, 0, a.dp(8))
            }
            head.addView(TextView(a).apply {
                text = day.format(dowFmt).uppercase(Locale.getDefault())
                textSize = 11f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(a.fg)
                alpha = if (idx == 0) 1f else 0.7f
            })
            val numTv = TextView(a).apply {
                text = day.dayOfMonth.toString()
                textSize = 16f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                if (idx == 0) {
                    setTextColor(focusTextInk())
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(if (a.dark) 0xFFFFFFFF.toInt() else 0xFF111827.toInt())
                    }
                } else {
                    setTextColor(a.fg)
                }
            }
            head.addView(numTv, LinearLayout.LayoutParams(a.dp(28), a.dp(28)).apply { topMargin = a.dp(2) })
            col.addView(head)

            // Divider
            col.addView(View(a).apply {
                setBackgroundColor(if (a.dark) 0x22FFFFFF else 0x22000000)
            }, LinearLayout.LayoutParams(MATCH_PARENT, a.dp(1)).apply { bottomMargin = a.dp(8) })

            // Scrollable events in this column
            val dayScroll = ScrollView(a).apply {
                isVerticalScrollBarEnabled = false
                clipToPadding = false
            }
            val evCol = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }

            if (evs.isEmpty()) {
                evCol.addView(TextView(a).apply {
                    text = "—"
                    textSize = 13f
                    gravity = Gravity.CENTER
                    setTextColor(a.fg)
                    alpha = 0.4f
                    isFocusable = true
                    setPadding(a.dp(4), a.dp(12), a.dp(4), a.dp(12))
                    setOnFocusChangeListener { v, f -> v.background = if (f) rowFocusBg() else null }
                }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            } else {
                for (ev in evs) {
                    val accent = calAccent(ev.calendarIndex)
                    val chip = LinearLayout(a).apply {
                        orientation = LinearLayout.VERTICAL
                        isFocusable = true
                        setPadding(a.dp(7), a.dp(6), a.dp(7), a.dp(6))
                        background = chipBg(accent, false)
                        setOnFocusChangeListener { v, f -> v.background = chipBg(accent, f) }
                    }
                    chip.addView(TextView(a).apply {
                        text = if (ev.allDay) a.getString(R.string.cal_all_day) else tf.format(Date(ev.startMs))
                        textSize = 10f
                        fontFeatureSettings = "tnum"
                        setTextColor(a.fg)
                        alpha = 0.78f
                        maxLines = 1
                    })
                    chip.addView(TextView(a).apply {
                        text = ev.title
                        textSize = 12f
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        setTextColor(a.fg)
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                    })
                    evCol.addView(chip, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                        bottomMargin = a.dp(6)
                    })
                }
            }

            dayScroll.addView(evCol, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            col.addView(dayScroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            colCard.addView(col, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

            row.addView(colCard, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply {
                if (idx > 0) marginStart = a.dp(8)
            })
        }
        return row
    }

    private fun makeGlassCard(roundPx: Int): ViewGroup {
        return if (a.glassActive()) {
            GlassBox(a).apply {
                a.styleGlass(glass, roundPx.toFloat())
            }
        } else {
            FrameLayout(a).apply {
                background = GradientDrawable().apply {
                    cornerRadius = roundPx.toFloat()
                    setColor(if (a.dark) 0xCC16181D.toInt() else 0xCCF5F7FA.toInt())
                    setStroke(a.dp(1), if (a.dark) 0x22FFFFFF else 0x22000000)
                }
            }
        }
    }

    private fun rowFocusBg(): GradientDrawable = GradientDrawable().apply {
        cornerRadius = a.dp(10).toFloat()
        setColor(if (a.dark) 0x2EFFFFFF else 0x22000000)
        setStroke(a.dp(1), if (a.dark) 0x88FFFFFF.toInt() else 0x88000000.toInt())
    }

    private fun chipBg(accent: Int, focused: Boolean): GradientDrawable = GradientDrawable().apply {
        cornerRadius = a.dp(9).toFloat()
        val fillAlpha = if (focused) 0x55 else 0x28
        setColor((accent and 0x00FFFFFF) or (fillAlpha shl 24))
        setStroke(a.dp(if (focused) 2 else 1), if (focused) a.fg else ((accent and 0x00FFFFFF) or 0x77000000))
    }

    private fun calAccent(index: Int): Int = ACCENTS[index % ACCENTS.size]

    private fun focusFirst() {
        val body = bodyContainer
        val first = body?.let { findFirstFocusable(it) } ?: headerButtons.firstOrNull()
        first?.requestFocus()
    }

    private fun findFirstFocusable(v: View): View? {
        if (v.isFocusable && v.visibility == View.VISIBLE) return v
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                findFirstFocusable(v.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    companion object {
        private val ACCENTS = intArrayOf(
            0xFF4F9CF9.toInt(), // blue
            0xFF34D399.toInt(), // emerald
            0xFFF59E0B.toInt(), // amber
            0xFFF472B6.toInt(), // pink
            0xFFA78BFA.toInt(), // violet
        )
    }
}

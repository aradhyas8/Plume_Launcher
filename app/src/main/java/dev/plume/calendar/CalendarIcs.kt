package dev.plume.calendar

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import dev.plume.R
import dev.plume.cue.Cue
import dev.plume.cue.CueAction
import dev.plume.cue.CueItem
import dev.plume.cue.CueKind
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** One expanded calendar occurrence inside the 7-day window. */
internal data class CalEvent(
    val uid: String,
    val title: String,
    val startMs: Long,
    val endMs: Long,
    val allDay: Boolean,
    val location: String? = null,
    val calendarIndex: Int = 0,
) {
    /** Stable key for one occurrence (distinguishes recurring instances). */
    val instanceKey: String get() = "cal:$uid:$startMs"
}

/**
 * Fetches, caches, and parses Google Calendar private iCal (.ics) feeds into the next 7 days of events,
 * and exposes upcoming reminders as [CueItem]s. Zero external dependencies: java.time + HttpURLConnection only.
 */
internal object CalendarStore {
    const val PREF_ENABLED = "cal_enabled"
    const val PREF_URLS = "cal_urls"
    const val PREF_LAYOUT = "cal_layout"          // "agenda" | "columns"
    const val PREF_REMINDER_MIN = "cal_rem_min"   // 0 (off), 30, 60, 120, 1440

    val REMINDER_OPTIONS = listOf(0, 30, 60, 120, 1440)
    private const val REFRESH_MS = 15 * 60_000L

    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "plume-cal").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())

    @Volatile var events: List<CalEvent> = emptyList()
        private set
    @Volatile var lastSyncMs: Long = 0L
        private set
    @Volatile var lastError: String? = null
        private set
    @Volatile var syncing: Boolean = false
        private set

    private val dismissed = ConcurrentHashMap.newKeySet<String>()
    private val firstSeen = ConcurrentHashMap<String, Long>()
    @Volatile private var listener: (() -> Unit)? = null
    @Volatile private var openCalendarAction: (() -> Unit)? = null

    fun setListener(onUpdate: (() -> Unit)?, openCal: (() -> Unit)? = null) {
        listener = onUpdate
        if (openCal != null) openCalendarAction = openCal
    }

    fun urls(prefs: SharedPreferences): List<String> =
        prefs.getString(PREF_URLS, "")!!
            .lines()
            .map { it.trim() }
            .filter { isValidIcsUrl(it) }
            .distinct()

    fun saveUrls(prefs: SharedPreferences, rawUrls: List<String>) {
        val clean = rawUrls.map { it.trim() }.filter { isValidIcsUrl(it) }.distinct()
        prefs.edit()
            .putString(PREF_URLS, clean.joinToString("\n"))
            .apply { if (clean.isNotEmpty()) putBoolean(PREF_ENABLED, true) }
            .apply()
    }

    fun isValidIcsUrl(url: String): Boolean {
        val u = url.trim()
        return (u.startsWith("https://") || u.startsWith("http://")) && u.length in 12..2048 && !u.any { it.isWhitespace() }
    }

    fun enabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(PREF_ENABLED, false) || urls(prefs).isNotEmpty() && prefs.getBoolean(PREF_ENABLED, true)

    fun layout(prefs: SharedPreferences): String =
        prefs.getString(PREF_LAYOUT, "agenda").let { if (it == "columns") "columns" else "agenda" }

    fun reminderMinutes(prefs: SharedPreferences): Int =
        prefs.getInt(PREF_REMINDER_MIN, 60).let { if (it in REMINDER_OPTIONS) it else 60 }

    fun dismiss(instanceKey: String) {
        dismissed += instanceKey
        Cue.changed()
    }

    /** Loads cached .ics files immediately (if not loaded yet), and fetches fresh feeds if stale or [force]d. */
    fun refresh(ctx: Context, prefs: SharedPreferences, force: Boolean = false) {
        val list = urls(prefs)
        if (list.isEmpty()) {
            events = emptyList()
            lastError = null
            syncing = false
            notifyChanged()
            return
        }
        val app = ctx.applicationContext
        if (events.isEmpty()) loadFromDisk(app, list.size)
        val now = System.currentTimeMillis()
        if (!force && lastSyncMs > 0 && now - lastSyncMs < REFRESH_MS) return
        if (syncing) return
        syncing = true
        notifyChanged()
        io.execute {
            val all = ArrayList<CalEvent>()
            var err: String? = null
            var okCount = 0
            val cacheDir = File(app.cacheDir, "calendar").apply { mkdirs() }
            list.forEachIndexed { idx, url ->
                try {
                    val body = fetchUrl(url)
                    File(cacheDir, "feed_$idx.ics").writeText(body)
                    all += parseIcs(body, idx)
                    okCount++
                } catch (e: Exception) {
                    err = e.message ?: e.javaClass.simpleName
                    // Fall back to cached feed for this index if available
                    val cached = File(cacheDir, "feed_$idx.ics")
                    if (cached.isFile) {
                        runCatching { all += parseIcs(cached.readText(), idx) }
                    }
                }
            }
            events = all.sortedWith(compareBy<CalEvent> { it.startMs }.thenByDescending { it.allDay }.thenBy { it.title })
            lastError = if (okCount > 0) null else err
            if (okCount > 0) lastSyncMs = System.currentTimeMillis()
            syncing = false
            notifyChanged()
        }
    }

    private fun loadFromDisk(ctx: Context, count: Int) {
        io.execute {
            val cacheDir = File(ctx.cacheDir, "calendar")
            if (!cacheDir.isDirectory) return@execute
            val all = ArrayList<CalEvent>()
            for (idx in 0 until count) {
                val f = File(cacheDir, "feed_$idx.ics")
                if (f.isFile) runCatching { all += parseIcs(f.readText(), idx) }
            }
            if (all.isNotEmpty() && events.isEmpty()) {
                events = all.sortedWith(compareBy<CalEvent> { it.startMs }.thenByDescending { it.allDay }.thenBy { it.title })
                notifyChanged()
            }
        }
    }

    private fun notifyChanged() {
        main.post {
            listener?.invoke()
            Cue.changed()
        }
    }

    private fun fetchUrl(urlStr: String): String {
        var current = urlStr
        repeat(5) {
            val c = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 12000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "PlumeLauncher-Calendar/1.0")
            }
            try {
                val code = c.responseCode
                if (code in 301..308) {
                    val loc = c.getHeaderField("Location") ?: throw java.io.IOException("Redirect without Location")
                    current = URL(URL(current), loc).toString()
                    return@repeat
                }
                if (code !in 200..299) throw java.io.IOException("HTTP $code")
                return c.inputStream.use { it.readBytes().decodeToString() }
            } finally {
                c.disconnect()
            }
        }
        throw java.io.IOException("Too many redirects")
    }

    /** Returns Cue reminder items for upcoming events inside the configured lead-time window. */
    fun cueItems(ctx: Context, prefs: SharedPreferences, now: Long): List<CueItem> {
        if (!enabled(prefs)) return emptyList()
        val leadMin = reminderMinutes(prefs)
        if (leadMin <= 0) return emptyList()
        val leadMs = leadMin * 60_000L
        val tf = DateFormat.getTimeFormat(ctx)
        val out = ArrayList<CueItem>()
        for (ev in events) {
            if (ev.instanceKey in dismissed) continue
            // Show if starting within leadMs, or started less than 15 minutes ago (and still ongoing)
            val untilStart = ev.startMs - now
            val ongoingGrace = now >= ev.startMs && now < minOf(ev.endMs, ev.startMs + 15 * 60_000L)
            if (untilStart > leadMs || (untilStart < 0 && !ongoingGrace)) continue
            val seen = firstSeen.putIfAbsent(ev.instanceKey, now) ?: now
            val sub = formatReminderSub(ctx, tf, ev, now)
            val actions = buildList {
                openCalendarAction?.let { open ->
                    add(CueAction(label = ctx.getString(R.string.cal_open)) { open() })
                }
                add(CueAction(label = ctx.getString(R.string.cal_dismiss)) { dismiss(ev.instanceKey) })
            }
            out += CueItem(
                key = ev.instanceKey,
                kind = CueKind.CALENDAR,
                title = ev.title,
                sub = sub,
                icon = R.drawable.ms_calendar_today,
                mono = true,
                tick = 60_000L,
                since = seen,
                until = minOf(ev.endMs, ev.startMs + 15 * 60_000L).coerceAtLeast(ev.startMs + 60_000L),
                peekUntil = seen + 8_000L,
                actions = actions,
                description = "${ev.title}, $sub",
            )
        }
        return out.take(3)
    }

    private fun formatReminderSub(ctx: Context, tf: java.text.DateFormat, ev: CalEvent, now: Long): String {
        val diff = ev.startMs - now
        val timePart = if (ev.allDay) ctx.getString(R.string.cal_all_day) else tf.format(Date(ev.startMs))
        val rel = when {
            diff <= 60_000L -> ctx.getString(R.string.cal_now)
            diff < 60 * 60_000L -> ctx.getString(R.string.cal_in_min, ((diff + 59_999L) / 60_000L).toInt())
            diff < 24 * 60 * 60_000L -> {
                val h = (diff / 3_600_000L).toInt()
                val m = ((diff % 3_600_000L) / 60_000L).toInt()
                if (m >= 5) ctx.getString(R.string.cal_in_hm, h, m) else ctx.getString(R.string.cal_in_h, h)
            }
            else -> ctx.getString(R.string.cal_in_h, ((diff + 1_800_000L) / 3_600_000L).toInt())
        }
        return "$rel · $timePart"
    }

    // ---------- RFC 5545 iCalendar parser & 7-day recurrence expander ----------

    internal fun parseIcs(icsText: String, calendarIndex: Int = 0, zone: ZoneId = ZoneId.systemDefault(), today: LocalDate = LocalDate.now(zone)): List<CalEvent> {
        val windowStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val windowEnd = today.plusDays(7).atStartOfDay(zone).toInstant().toEpochMilli()

        // Unfold RFC 5545 folded lines (CRLF/LF followed by space or tab)
        val rawLines = icsText.replace("\r\n", "\n").replace("\r", "\n").split('\n')
        val lines = ArrayList<String>(rawLines.size)
        for (line in rawLines) {
            if ((line.startsWith(" ") || line.startsWith("\t")) && lines.isNotEmpty()) {
                lines[lines.lastIndex] = lines[lines.lastIndex] + line.substring(1)
            } else if (line.isNotEmpty()) {
                lines += line
            }
        }

        val out = ArrayList<CalEvent>()
        var inEvent = false
        var uid = ""
        var summary = ""
        var location: String? = null
        var status = ""
        var dtStartRaw = ""
        var dtStartParams = ""
        var dtEndRaw = ""
        var dtEndParams = ""
        var durationRaw = ""
        var rruleRaw = ""
        val exdates = HashSet<Long>()
        val recurrenceOverrides = HashSet<Pair<String, Long>>()
        val pendingRecurring = ArrayList<RawEvent>()

        fun reset() {
            uid = ""; summary = ""; location = null; status = ""
            dtStartRaw = ""; dtStartParams = ""; dtEndRaw = ""; dtEndParams = ""
            durationRaw = ""; rruleRaw = ""; exdates.clear()
        }

        for (line in lines) {
            when (line) {
                "BEGIN:VEVENT" -> { inEvent = true; reset(); continue }
                "END:VEVENT" -> {
                    if (inEvent && status != "CANCELLED" && dtStartRaw.isNotEmpty()) {
                        val parsedStart = parseDateTime(dtStartRaw, dtStartParams, zone)
                        if (parsedStart != null) {
                            val (startZdt, allDay) = parsedStart
                            val endZdt = when {
                                dtEndRaw.isNotEmpty() -> parseDateTime(dtEndRaw, dtEndParams, zone)?.first
                                durationRaw.isNotEmpty() -> parseDuration(durationRaw)?.let { startZdt.plus(it) }
                                allDay -> startZdt.plusDays(1)
                                else -> startZdt.plusHours(1)
                            } ?: if (allDay) startZdt.plusDays(1) else startZdt.plusHours(1)
                            val durMs = (endZdt.toInstant().toEpochMilli() - startZdt.toInstant().toEpochMilli()).coerceAtLeast(if (allDay) 86_400_000L else 60_000L)
                            val title = unescapeIcs(summary).ifBlank { "(No title)" }
                            val loc = location?.let(::unescapeIcs)?.takeIf { it.isNotBlank() }
                            val evUid = uid.ifBlank { "$title:${startZdt.toInstant().toEpochMilli()}" }

                            if (rruleRaw.isNotEmpty()) {
                                pendingRecurring += RawEvent(evUid, title, loc, startZdt, durMs, allDay, rruleRaw, HashSet(exdates), calendarIndex)
                            } else {
                                val sMs = startZdt.toInstant().toEpochMilli()
                                val eMs = sMs + durMs
                                if (eMs > windowStart && sMs < windowEnd) {
                                    out += CalEvent(evUid, title, sMs, eMs, allDay, loc, calendarIndex)
                                }
                            }
                        }
                    }
                    inEvent = false
                    continue
                }
            }
            if (!inEvent) continue
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val left = line.substring(0, colon)
            val value = line.substring(colon + 1)
            val semi = left.indexOf(';')
            val name = (if (semi > 0) left.substring(0, semi) else left).uppercase()
            val params = if (semi > 0) left.substring(semi + 1) else ""

            when (name) {
                "UID" -> uid = value.trim()
                "SUMMARY" -> summary = value
                "LOCATION" -> location = value
                "STATUS" -> status = value.trim().uppercase()
                "DTSTART" -> { dtStartRaw = value.trim(); dtStartParams = params }
                "DTEND" -> { dtEndRaw = value.trim(); dtEndParams = params }
                "DURATION" -> durationRaw = value.trim()
                "RRULE" -> rruleRaw = value.trim()
                "EXDATE" -> {
                    for (part in value.split(',')) {
                        parseDateTime(part.trim(), params, zone)?.first?.toInstant()?.toEpochMilli()?.let { exdates += it }
                    }
                }
                "RECURRENCE-ID" -> {
                    parseDateTime(value.trim(), params, zone)?.first?.toInstant()?.toEpochMilli()?.let {
                        if (uid.isNotEmpty()) recurrenceOverrides += uid to it
                    }
                }
            }
        }

        // Expand recurring events into the 7-day window
        for (raw in pendingRecurring) {
            out += expandRrule(raw, windowStart, windowEnd, zone, recurrenceOverrides)
        }
        return out
    }

    private data class RawEvent(
        val uid: String,
        val title: String,
        val location: String?,
        val start: ZonedDateTime,
        val durMs: Long,
        val allDay: Boolean,
        val rrule: String,
        val exdates: Set<Long>,
        val calendarIndex: Int,
    )

    private fun expandRrule(
        raw: RawEvent,
        windowStart: Long,
        windowEnd: Long,
        zone: ZoneId,
        overrides: Set<Pair<String, Long>>,
    ): List<CalEvent> {
        val parts = raw.rrule.split(';').mapNotNull {
            val eq = it.indexOf('=')
            if (eq > 0) it.substring(0, eq).uppercase() to it.substring(eq + 1).uppercase() else null
        }.toMap()
        val freq = parts["FREQ"] ?: return emptyList()
        val interval = parts["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val count = parts["COUNT"]?.toIntOrNull()
        val untilMs = parts["UNTIL"]?.let { parseDateTime(it, "", zone)?.first?.toInstant()?.toEpochMilli() }
        val limitEnd = if (untilMs != null) minOf(windowEnd, untilMs + 1) else windowEnd
        val byDay = parts["BYDAY"]?.split(',')?.mapNotNull(::parseDayOfWeek)

        val results = ArrayList<CalEvent>()
        var cur = raw.start
        var emitted = 0
        val maxIter = 5000

        // Fast-forward far-past non-COUNT rules close to the window so old recurring events stay fast
        if (count == null && cur.toInstant().toEpochMilli() + raw.durMs < windowStart) {
            val winStartZdt = Instant.ofEpochMilli(windowStart).atZone(cur.zone)
            cur = when (freq) {
                "DAILY" -> {
                    val days = ChronoUnit.DAYS.between(cur.toLocalDate(), winStartZdt.toLocalDate())
                    val steps = ((days - 2).coerceAtLeast(0)) / interval
                    cur.plusDays(steps * interval)
                }
                "WEEKLY" -> {
                    val weeks = ChronoUnit.WEEKS.between(cur.toLocalDate(), winStartZdt.toLocalDate())
                    val steps = ((weeks - 2).coerceAtLeast(0)) / interval
                    cur.plusWeeks(steps * interval)
                }
                "MONTHLY" -> {
                    val months = ChronoUnit.MONTHS.between(cur.toLocalDate().withDayOfMonth(1), winStartZdt.toLocalDate().withDayOfMonth(1))
                    val steps = ((months - 2).coerceAtLeast(0)) / interval
                    cur.plusMonths(steps * interval)
                }
                "YEARLY" -> {
                    val years = ChronoUnit.YEARS.between(cur.toLocalDate().withDayOfYear(1), winStartZdt.toLocalDate().withDayOfYear(1))
                    val steps = ((years - 1).coerceAtLeast(0)) / interval
                    cur.plusYears(steps * interval)
                }
                else -> cur
            }
        }

        var iter = 0
        while (iter++ < maxIter) {
            val candidates: List<ZonedDateTime> = if (freq == "WEEKLY" && !byDay.isNullOrEmpty()) {
                val weekStart = cur.with(DayOfWeek.MONDAY)
                byDay.sortedBy { it.value }.map { dow ->
                    weekStart.plusDays((dow.value - 1).toLong())
                        .withHour(cur.hour).withMinute(cur.minute).withSecond(cur.second)
                }.filter { !it.isBefore(raw.start) }
            } else {
                listOf(cur)
            }

            for (cand in candidates) {
                val sMs = cand.toInstant().toEpochMilli()
                if (sMs >= limitEnd) return results
                if (count != null && emitted >= count) return results
                emitted++
                val eMs = sMs + raw.durMs
                val excluded = sMs in raw.exdates || (raw.uid to sMs) in overrides
                if (!excluded && eMs > windowStart && sMs < windowEnd) {
                    results += CalEvent(raw.uid, raw.title, sMs, eMs, raw.allDay, raw.location, raw.calendarIndex)
                }
            }

            cur = when (freq) {
                "DAILY" -> cur.plusDays(interval.toLong())
                "WEEKLY" -> cur.plusWeeks(interval.toLong())
                "MONTHLY" -> cur.plusMonths(interval.toLong())
                "YEARLY" -> cur.plusYears(interval.toLong())
                else -> break
            }
            if (cur.toInstant().toEpochMilli() >= limitEnd) break
        }
        return results
    }

    private fun parseDayOfWeek(code: String): DayOfWeek? = when (code.takeLast(2)) {
        "MO" -> DayOfWeek.MONDAY
        "TU" -> DayOfWeek.TUESDAY
        "WE" -> DayOfWeek.WEDNESDAY
        "TH" -> DayOfWeek.THURSDAY
        "FR" -> DayOfWeek.FRIDAY
        "SA" -> DayOfWeek.SATURDAY
        "SU" -> DayOfWeek.SUNDAY
        else -> null
    }

    private val DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val DATETIME_FMT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

    private fun parseDateTime(raw: String, params: String, localZone: ZoneId): Pair<ZonedDateTime, Boolean>? = try {
        val v = raw.trim()
        val isDateOnly = v.length == 8 || params.uppercase().contains("VALUE=DATE") && !v.contains('T')
        if (isDateOnly) {
            val d = LocalDate.parse(v.take(8), DATE_FMT)
            d.atStartOfDay(localZone) to true
        } else if (v.endsWith("Z")) {
            val ldt = LocalDateTime.parse(v.dropLast(1).take(15), DATETIME_FMT)
            ldt.atZone(ZoneOffset.UTC).withZoneSameInstant(localZone) to false
        } else {
            val tzParam = params.split(';').firstOrNull { it.uppercase().startsWith("TZID=") }?.substringAfter('=')?.trim('"')
            val srcZone = tzParam?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: localZone
            val ldt = LocalDateTime.parse(v.take(15), DATETIME_FMT)
            ldt.atZone(srcZone).withZoneSameInstant(localZone) to false
        }
    } catch (_: Exception) {
        null
    }

    private fun parseDuration(raw: String): Duration? = try {
        Duration.parse(raw.trim().replace("W", "D"))
    } catch (_: Exception) {
        null
    }

    private fun unescapeIcs(s: String): String = s
        .replace("\\n", " ")
        .replace("\\N", " ")
        .replace("\\,", ",")
        .replace("\\;", ";")
        .replace("\\\\", "\\")
        .trim()
}

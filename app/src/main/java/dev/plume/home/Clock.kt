package dev.plume.home

import android.graphics.Typeface
import android.view.ViewGroup
import android.widget.TextClock
import android.widget.TextView

/**
 * The clock block: the time, the date, and the weather and featured show under it.
 * Every view is nullable: a theme may place only some of them, and one that is absent is simply not styled.
 */
internal class Clock(
    val column: ViewGroup?,   // the clock's column: parent of R.id.clock
    val time: TextClock?,     // R.id.clock
    val date: TextClock?,     // R.id.date
    val weather: TextView?,   // R.id.weather
    val featured: TextView?,  // R.id.featured
) {
    /** The block's text views, for the ink pass. */
    val inkViews: List<TextView> = listOfNotNull(time, date, weather, featured)

    /** The time's and the date's patterns; the date keeps one pattern for 12 and 24 hour clocks. */
    fun applyFormats(time12: String, time24: String, date: String) {
        time?.let { it.format12Hour = time12; it.format24Hour = time24 }
        this.date?.let { it.format12Hour = date; it.format24Hour = date }
    }

    /** The digits only: the date keeps the system font, which has every language's month names. */
    fun applyType(size: Int, face: Typeface) {
        time?.apply { typeface = face; textSize = size.toFloat() }
    }
}
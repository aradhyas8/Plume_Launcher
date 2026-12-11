package dev.plume.home

import android.graphics.Color

/** White or near-black over a background of luminance [lum], whichever has the higher contrast (WCAG). */
/**
 * White or near-black text over [frames] (the luminances behind the text, one array per frame). Each colour is judged
 * by its worst case: white by the bright end (80th percentile) of the brightest frame, dark by the dim end (20th) of
 * the darkest, so one white thread or one bright scene counts, not the average. White wins unless dark reads clearly
 * better (1.5x), as white with its shadow holds up best on busy pictures.
 */
internal fun inkFor(frames: List<FloatArray>): Int {
    val dark = 0xFF111214.toInt()
    val darkLum = 0.0063f // luminance of #111214
    val ends = frames.filter { it.isNotEmpty() }.map { f -> f.sorted().let { it[it.size / 5] to it[(it.size - 1) * 4 / 5] } }
    if (ends.isEmpty()) return Color.WHITE
    val white = 1.05f / (ends.maxOf { it.second } + 0.05f)
    val black = (ends.minOf { it.first } + 0.05f) / (darkLum + 0.05f)
    return if (black > white * 1.5f) dark else Color.WHITE
}

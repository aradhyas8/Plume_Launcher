/*
 * Copyright (C) 2007 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Changed for Plume: the focus search of android/view/FocusFinder.java, rewritten in Kotlin to work on plain boxes.
 */
package dev.plume.home

import android.view.View

/**
 * A rectangle on the screen, in window coordinates: a component's viewport, or one view inside it.
 *
 * Plain Ints, and not `android.graphics.Rect`, because android.jar's Rect is a stub in the JVM unit tests and
 * [nextBox] has to run there (design/theme-engine-v2-plan.md §4.5).
 */
internal data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top

    /** This box cut down to [inside]; null when they do not overlap: a tile in a scrolled row lies partly outside its row's viewport. */
    fun clipped(inside: Box?): Box? {
        if (inside == null) return this
        return Box(maxOf(left, inside.left), maxOf(top, inside.top), minOf(right, inside.right), minOf(bottom, inside.bottom))
            .takeIf { it.width > 0 && it.height > 0 }
    }
}

/**
 * The box [dir] moves focus to from [src], or null when nothing lies that way.
 *
 * This is AOSP's own rule, ported from frameworks/base/core/java/android/view/FocusFinder.java, so that a theme's
 * authors get the behaviour they know from every Android TV app. `findNextFocusInAbsoluteDirection` walks the
 * candidates and keeps the best by `isBetterCandidate`, which is three tests in order:
 * - `isCandidate`: is the box that way at all? Note that a box which starts inside the source and ends past it counts
 *   (for Down: `src.top < dest.top || src.bottom <= dest.top`, and then `src.bottom < dest.bottom`);
 * - `beamBeats`: a box inside the source's beam wins over one outside it, up to a point on the vertical axis;
 * - `getWeightedDistanceFor`: `13 * major² + minor²`, so a large box far away does not beat a small box nearby.
 * Like AOSP, the search starts from an impossible candidate (the source moved back the way the key came), so the
 * first real candidate wins and the rest only have to beat each other.
 *
 * [dir] is one of [View.FOCUS_LEFT], [View.FOCUS_UP], [View.FOCUS_RIGHT] and [View.FOCUS_DOWN].
 */
internal fun nextBox(boxes: List<Box>, src: Box, dir: Int): Box? {
    // FocusFinder.isCandidate's opposite: the best candidate so far, until a box beats it.
    var best = when (dir) {
        View.FOCUS_LEFT -> src.moved(src.width + 1, 0)
        View.FOCUS_RIGHT -> src.moved(-(src.width + 1), 0)
        View.FOCUS_UP -> src.moved(0, src.height + 1)
        View.FOCUS_DOWN -> src.moved(0, -(src.height + 1))
        else -> return null
    }
    var pick: Box? = null
    for (box in boxes) {
        if (!isBetterCandidate(dir, src, box, best)) continue
        best = box
        pick = box
    }
    return pick
}

/** FocusFinder's move by [dx], [dy]. */
private fun Box.moved(dx: Int, dy: Int) = Box(left + dx, top + dy, right + dx, bottom + dy)

/** FocusFinder.isBetterCandidate: the box has to be a candidate, in the beam, and then the nearer of the two. */
private fun isBetterCandidate(dir: Int, src: Box, box: Box, best: Box): Boolean {
    if (!isCandidate(src, box, dir)) return false
    if (!isCandidate(src, best, dir)) return true
    if (beamBeats(dir, src, box, best)) return true
    if (beamBeats(dir, src, best, box)) return false
    return weightedDistance(dir, src, box) < weightedDistance(dir, src, best)
}

/** FocusFinder.isCandidate: [dest] is at least partly that way from [src], overlapping boxes included. */
private fun isCandidate(src: Box, dest: Box, dir: Int) = when (dir) {
    View.FOCUS_LEFT -> (src.right > dest.right || src.left >= dest.right) && src.left > dest.left
    View.FOCUS_RIGHT -> (src.left < dest.left || src.right <= dest.left) && src.right < dest.right
    View.FOCUS_UP -> (src.bottom > dest.bottom || src.top >= dest.bottom) && src.top > dest.top
    View.FOCUS_DOWN -> (src.top < dest.top || src.bottom <= dest.top) && src.bottom < dest.bottom
    else -> false
}

/** FocusFinder.beamBeats: whether [box] wins over [other] by being the only one in the beam the key moves along. */
private fun beamBeats(dir: Int, src: Box, box: Box, other: Box): Boolean {
    val inBeam = beamsOverlap(dir, src, box)
    if (beamsOverlap(dir, src, other) || !inBeam) return false
    // `other` is not that way at all: it would be reached by another key, so the one in the beam wins.
    if (!isToDirectionOf(dir, src, other)) return true
    // Sideways, being the only one in the beam always wins.
    if (dir == View.FOCUS_LEFT || dir == View.FOCUS_RIGHT) return true
    // Up and down, only while `other` is not completely nearer.
    return majorAxisDistance(dir, src, box) < majorAxisDistanceToFarEdge(dir, src, other)
}

/** FocusFinder.beamsOverlap: do the two boxes' edges line up across the key's axis? */
private fun beamsOverlap(dir: Int, a: Box, b: Box) = when (dir) {
    View.FOCUS_LEFT, View.FOCUS_RIGHT -> b.bottom > a.top && b.top < a.bottom
    View.FOCUS_UP, View.FOCUS_DOWN -> b.right > a.left && b.left < a.right
    else -> false
}

/** FocusFinder.isToDirectionOf: is [dest] wholly that way from [src]? */
private fun isToDirectionOf(dir: Int, src: Box, dest: Box) = when (dir) {
    View.FOCUS_LEFT -> src.left >= dest.right
    View.FOCUS_RIGHT -> src.right <= dest.left
    View.FOCUS_UP -> src.top >= dest.bottom
    View.FOCUS_DOWN -> src.bottom <= dest.top
    else -> false
}

/** FocusFinder.majorAxisDistance: the gap along the key's axis, never negative. */
private fun majorAxisDistance(dir: Int, src: Box, dest: Box) = maxOf(0, majorAxisDistanceRaw(dir, src, dest))

private fun majorAxisDistanceRaw(dir: Int, src: Box, dest: Box) = when (dir) {
    View.FOCUS_LEFT -> src.left - dest.right
    View.FOCUS_RIGHT -> dest.left - src.right
    View.FOCUS_UP -> src.top - dest.bottom
    View.FOCUS_DOWN -> dest.top - src.bottom
    else -> 0
}

/** FocusFinder.majorAxisDistanceToFarEdge: the gap to the far edge, at least 1 so it breaks ties with the near edge. */
private fun majorAxisDistanceToFarEdge(dir: Int, src: Box, dest: Box) = when (dir) {
    View.FOCUS_LEFT -> maxOf(1, src.left - dest.left)
    View.FOCUS_RIGHT -> maxOf(1, dest.right - src.right)
    View.FOCUS_UP -> maxOf(1, src.top - dest.top)
    View.FOCUS_DOWN -> maxOf(1, dest.bottom - src.bottom)
    else -> 1
}

/** FocusFinder.minorAxisDistance: how far apart the two boxes' centres are across the key's axis. */
private fun minorAxisDistance(dir: Int, src: Box, dest: Box) = when (dir) {
    View.FOCUS_LEFT, View.FOCUS_RIGHT -> kotlin.math.abs((src.top + src.height / 2) - (dest.top + dest.height / 2))
    View.FOCUS_UP, View.FOCUS_DOWN -> kotlin.math.abs((src.left + src.width / 2) - (dest.left + dest.width / 2))
    else -> 0
}

/** FocusFinder.getWeightedDistanceFor: `13 * major² + minor²`, in a Long because a 1080p box squares past an Int. */
private fun weightedDistance(dir: Int, src: Box, dest: Box): Long {
    val major = majorAxisDistance(dir, src, dest).toLong()
    val minor = minorAxisDistance(dir, src, dest).toLong()
    return 13 * major * major + minor * minor
}

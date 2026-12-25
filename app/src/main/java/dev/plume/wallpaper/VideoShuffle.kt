package dev.plume.wallpaper

import java.io.File
import kotlin.random.Random

internal const val VIDEO_SHUFFLE = "video:shuffle"

/** Downloaded catalog scenes only: uploads and partial files are not part of a shuffle. */
internal fun shuffleCatalogFiles(scenes: List<VideoScene>, dir: File): List<File> =
    scenes.map { it.file }.distinct().map { File(dir, it) }.filter { it.isFile }

/** One shuffled round; [reset] keeps the previous item at the end so a round does not start with it again. */
internal class ShuffleDeck<T>(private val random: Random = Random.Default) {
    private val remaining = ArrayDeque<T>()
    private var last: T? = null

    fun reset(items: List<T>, previous: T? = last) {
        remaining.clear()
        last = previous
        remaining.addAll(items.shuffled(random))
        if (remaining.size > 1 && remaining.first() == last) remaining.addLast(remaining.removeFirst())
    }

    fun next(): T? = remaining.removeFirstOrNull()?.also { last = it }

    fun remove(item: T) { remaining.remove(item) }
}

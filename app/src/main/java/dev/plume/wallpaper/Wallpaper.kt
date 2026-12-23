package dev.plume.wallpaper

import android.content.ContentResolver
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

/** "external" covers every attached volume (USB drives too) from Android 10; before that only the main one. */
internal val PHOTOS: Uri by lazy { // lazy: unit tests load this file without Android
    if (Build.VERSION.SDK_INT >= 29) MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
}

/** Read through MediaStore, which can still be empty when Home starts at boot: a failed load is tried again. */
internal fun fromMediaStore(choice: String) = choice.startsWith("folder:") || choice.startsWith("photo:")

/** Photo ids in a "folder:<bucket id>:<name>" choice. */
internal fun folderPhotos(cr: ContentResolver, choice: String): List<Long> =
    cr.query(PHOTOS, arrayOf(MediaStore.Images.Media._ID), "${MediaStore.Images.Media.BUCKET_ID} = ?", arrayOf(choice.split(':')[1]), null)
        ?.use { c -> List(c.count) { c.moveToNext(); c.getLong(0) } } ?: emptyList()

/** Picks the current or next photo from [ids], preserving [deck] if the media scan is still pending. */
internal fun pickFolderPhoto(
    ids: List<Long>,
    currentSaved: Long?,
    deck: ArrayDeque<Long>,
    previous: Long? = null,
    shuffle: (List<Long>) -> List<Long> = { it.shuffled() }
): Long? {
    if (ids.isEmpty()) return null
    val all = ids.toHashSet()
    if (currentSaved != null && currentSaved in all) return currentSaved
    deck.removeAll { it !in all }
    if (deck.isEmpty()) {
        deck.addAll(shuffle(ids))
        if (deck.size > 1 && deck.first() == previous) deck.addLast(deck.removeFirst())
    }
    return deck.removeFirstOrNull()
}

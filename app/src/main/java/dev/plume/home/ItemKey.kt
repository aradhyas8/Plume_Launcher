package dev.plume.home

/** A list item tag identifies its list and item in one string; view tags are read by focus and restore code. */
internal fun itemTag(listKey: String, itemKey: String) = "$listKey|$itemKey"

internal fun listKeyOf(tag: String) = tag.substringBefore('|')

internal fun itemKeyOf(tag: String) = tag.substringAfter('|')

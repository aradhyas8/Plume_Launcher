package dev.plume.theme

/** Parses a pack the way the app does: same parser, same value sets as [ThemeFileTest.VOCAB]. */
internal fun readPack(bytes: ByteArray, folder: String): Pack = ThemeFile.parse(bytes, folder, ThemeFileTest.VOCAB)

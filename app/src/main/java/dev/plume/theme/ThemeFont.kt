package dev.plume.theme

/**
 * Minimal structural check of a static TrueType font: signature, table directory bounds and the tables every
 * TrueType outline font needs. Fonts with an `fvar` table are refused. It refuses obviously cut-off or malformed
 * files; the platform loader still does the final check when a face is used.
 */
internal object ThemeFont {
    private val REQUIRED = setOf("cmap", "glyf", "head", "hhea", "hmtx", "loca", "maxp", "name", "post")

    fun isTrueType(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        fun u16(at: Int) = ((bytes[at].toInt() and 0xff) shl 8) or (bytes[at + 1].toInt() and 0xff)
        fun u32(at: Int): Long = (u16(at).toLong() shl 16) or u16(at + 2).toLong()

        if (u32(0) != 0x00010000L) return false
        val tables = u16(4)
        if (tables == 0) return false
        val directoryEnd = 12L + 16L * tables
        if (directoryEnd > bytes.size) return false

        val seen = HashSet<String>()
        for (i in 0 until tables) {
            val p = 12 + 16 * i
            for (b in p until p + 4) if ((bytes[b].toInt() and 0xff) !in 0x20..0x7e) return false
            val tag = String(bytes, p, 4, Charsets.ISO_8859_1)
            if (!seen.add(tag)) return false
            val offset = u32(p + 8)
            val length = u32(p + 12)
            if (offset < directoryEnd || length > bytes.size || offset + length > bytes.size) return false
        }
        return seen.containsAll(REQUIRED) && "fvar" !in seen
    }
}

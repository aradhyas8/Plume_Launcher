package dev.plume.theme

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class ThemeFontTest {
    private val required = listOf("cmap", "glyf", "head", "hhea", "hmtx", "loca", "maxp", "name", "post")

    /** A table directory with four bytes of content per table, without the fixture's table semantics. */
    private fun font(tables: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        fun u16(value: Int) {
            out.write(value shr 8 and 0xff)
            out.write(value and 0xff)
        }
        fun u32(value: Int) {
            u16(value shr 16 and 0xffff)
            u16(value and 0xffff)
        }
        val end = 12 + 16 * tables.size
        u32(0x00010000)
        u16(tables.size)
        u16(0)
        u16(0)
        u16(0)
        var offset = end
        for ((tag, data) in tables) {
            out.write(tag.toByteArray(Charsets.ISO_8859_1))
            u32(0)
            u32(offset)
            u32(data.size)
            offset += (data.size + 3) and -4
        }
        for ((_, data) in tables) {
            out.write(data)
            repeat((4 - data.size % 4) % 4) { out.write(0) }
        }
        return out.toByteArray()
    }

    private fun valid() = font(required.map { it to ByteArray(4) })

    private fun put32(bytes: ByteArray, at: Int, value: Int): ByteArray = bytes.copyOf().also {
        it[at] = (value shr 24 and 0xff).toByte()
        it[at + 1] = (value shr 16 and 0xff).toByte()
        it[at + 2] = (value shr 8 and 0xff).toByte()
        it[at + 3] = (value and 0xff).toByte()
    }

    private fun tag(bytes: ByteArray, at: Int, value: String): ByteArray = bytes.copyOf().also {
        value.toByteArray(Charsets.ISO_8859_1).copyInto(it, at)
    }

    @Test fun aValidFontIsAccepted() {
        assertTrue(ThemeFont.isTrueType(PackageBuilder.font()))
        assertTrue(ThemeFont.isTrueType(valid()))
    }

    @Test fun duplicateTagsAreRefused() {
        assertFalse(ThemeFont.isTrueType(font(required.map { it to ByteArray(4) } + ("cmap" to ByteArray(4)))))
    }

    @Test fun offsetInsideTheDirectoryIsRefused() {
        assertFalse(ThemeFont.isTrueType(put32(valid(), 12 + 8, 12 + 8)))
    }

    @Test fun aMissingRequiredTableIsRefused() {
        assertFalse(ThemeFont.isTrueType(font(required.filter { it != "post" }.map { it to ByteArray(4) })))
    }

    @Test fun tooLargeAnOffsetOrLengthIsRefused() {
        val bytes = valid()
        assertFalse(ThemeFont.isTrueType(put32(bytes, 12 + 8, bytes.size + 4)))
        assertFalse(ThemeFont.isTrueType(put32(bytes, 12 + 12, bytes.size + 1)))
    }

    @Test fun collectionOttoAndVariableFontsAreRefused() {
        assertFalse(ThemeFont.isTrueType(tag(valid(), 0, "ttcf")))
        assertFalse(ThemeFont.isTrueType(tag(valid(), 0, "OTTO")))
        assertFalse(ThemeFont.isTrueType(font(required.map { it to ByteArray(4) } + ("fvar" to ByteArray(4)))))
    }
}

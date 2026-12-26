package dev.plume.home

import org.junit.Assert.assertEquals
import org.junit.Test

class ItemKeyTest {
    @Test fun listAndItemKeysRoundTrip() {
        val tag = itemTag("inputs", "hdmi1")
        assertEquals("inputs", listKeyOf(tag))
        assertEquals("hdmi1", itemKeyOf(tag))
    }

    @Test fun anItemKeyWithSeparatorsIsKeptWhole() {
        val tag = itemTag("shows", "card|Show|com.example|intent")
        assertEquals("shows", listKeyOf(tag))
        assertEquals("card|Show|com.example|intent", itemKeyOf(tag))
    }
}

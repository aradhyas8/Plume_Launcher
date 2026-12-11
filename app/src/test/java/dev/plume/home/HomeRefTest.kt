package dev.plume.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeRefTest {
    @Test fun roundTripAndEquality() {
        val ref = HomeRef("cards", "card|title|package|intent")
        val (group, key) = ref
        assertEquals(ref, HomeRef(group, key))
        assertEquals(ref.hashCode(), HomeRef(group, key).hashCode())
        assertNotEquals(ref, HomeRef("apps", key))
        assertNotEquals(ref, HomeRef(group, "other"))
    }

    @Test fun latestRequestSurvivesDrain() {
        val draining = Pending(null, 1)
        val latest = Pending(HomeRef("apps", "package"), 2)
        assertEquals(latest, pendingAfterDrain(latest, draining))
        assertNull(pendingAfterDrain(draining, draining))
    }
}

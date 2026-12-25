package dev.plume

import org.junit.Assert.assertEquals
import org.junit.Test

class MainQueueGateTest {
    @Test fun previewWaitsUntilColdExtractionReleases() {
        val events = mutableListOf<String>()
        val gate = MainQueueGate()
        val extraction = Any()
        val preview = Any()
        gate.acquire(extraction) {}
        gate.acquire(preview) { events += "preview-started" }
        assertEquals(emptyList<String>(), events)
        gate.release(extraction)
        assertEquals(listOf("preview-started"), events)
    }

    @Test fun extractionWaitsUntilPreviewReleases() {
        val events = mutableListOf<String>()
        val gate = MainQueueGate()
        val extraction = Any()
        val preview = Any()
        gate.acquire(preview) {}
        gate.acquire(extraction) { events += "extraction-started" }
        assertEquals(emptyList<String>(), events)
        gate.release(preview)
        assertEquals(listOf("extraction-started"), events)
    }

    @Test fun leavingPreviewBeforeItsTurnCancelsItsStart() {
        val events = mutableListOf<String>()
        val gate = MainQueueGate()
        val extraction = Any()
        val preview = Any()
        gate.acquire(extraction) {}
        gate.acquire(preview) { events += "preview-started" }
        gate.release(preview)
        gate.release(extraction)
        assertEquals(emptyList<String>(), events)
        gate.acquire(Any()) { events += "next" }
        assertEquals(listOf("next"), events)
    }

    @Test fun staleReleaseCannotFreeAnotherOwnersSlot() {
        val events = mutableListOf<String>()
        val gate = MainQueueGate()
        val first = Any()
        val preview = Any()
        val next = Any()
        gate.acquire(first) {}
        gate.release(first)
        gate.acquire(preview) {}
        gate.release(first)
        gate.acquire(next) { events += "next" }
        assertEquals(emptyList<String>(), events)
        gate.release(preview)
        assertEquals(listOf("next"), events)
    }
}

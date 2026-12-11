package dev.plume.home

import org.junit.Assert.assertEquals
import org.junit.Test

class NavOrderTest {
    @Test fun theStopsAreReadTopToBottom() {
        assertEquals(listOf(NavOrder.TOP, NavOrder.APPS, NavOrder.TITLE, NavOrder.CARDS),
            NavOrder.order(top = true, apps = true, title = true, cards = true))
    }

    @Test fun anAbsentStopIsLeftOutAndTheRestKeepTheirOrder() {
        assertEquals(listOf(NavOrder.TOP, NavOrder.APPS, NavOrder.CARDS),
            NavOrder.order(top = true, apps = true, title = false, cards = true))
        assertEquals(listOf(NavOrder.APPS, NavOrder.TITLE, NavOrder.CARDS),
            NavOrder.order(top = false, apps = true, title = true, cards = true))
        assertEquals(listOf(NavOrder.TOP), NavOrder.order(top = true, apps = false, title = false, cards = false))
    }

    @Test fun noStopMeansNoMove() {
        assertEquals(emptyList<String>(), NavOrder.order(top = false, apps = false, title = false, cards = false))
    }
}
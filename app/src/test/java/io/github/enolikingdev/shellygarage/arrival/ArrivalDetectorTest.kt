package io.github.enolikingdev.shellygarage.arrival

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArrivalDetectorTest {
    private val d = ArrivalDetector(250f)

    @Test fun leavingHomeDoesNotAsk() {
        listOf(5f, 100f, 240f, 300f, 390f).forEach { assertFalse(d.onLocation(it, 10f)) }
    }

    @Test fun arrivingAsksOnce() {
        assertFalse(d.onLocation(3000f, 10f))
        assertFalse(d.onLocation(300f, 10f))
        assertTrue(d.onLocation(240f, 10f))
        assertFalse(d.onLocation(100f, 10f))
        assertFalse(d.onLocation(260f, 10f))
        assertFalse(d.onLocation(240f, 10f))
    }

    @Test fun asksAgainAfterLeaving() {
        d.onLocation(3000f, 10f)
        assertTrue(d.onLocation(200f, 10f))
        d.onLocation(500f, 10f)
        assertTrue(d.onLocation(200f, 10f))
    }

    @Test fun ignoresInaccurateFixes() {
        d.onLocation(3000f, 10f)
        assertFalse(d.onLocation(100f, 500f))
        assertTrue(d.onLocation(100f, 20f))
    }
}

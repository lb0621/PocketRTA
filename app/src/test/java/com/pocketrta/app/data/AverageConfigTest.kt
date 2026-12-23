package com.pocketrta.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AverageConfigTest {

    @Test
    fun defaultsAreExponentialOneSecondWithPeakHoldOff() {
        val d = AverageConfig.DEFAULT
        assertEquals(AverageMode.EXPONENTIAL, d.mode)
        assertEquals(1000, d.tauMs)
        assertEquals(2000, d.linearWindowMs)
        assertFalse(d.peakHold)
    }

    @Test
    fun normalizeClampsTauAndLinearWindow() {
        val c = AverageConfig(tauMs = 1, linearWindowMs = 999_999).normalized()
        assertEquals(AverageConfig.MIN_TAU_MS, c.tauMs)
        assertEquals(AverageConfig.MAX_LINEAR_MS, c.linearWindowMs)

        val low = AverageConfig(tauMs = 99_999, linearWindowMs = 1).normalized()
        assertEquals(AverageConfig.MAX_TAU_MS, low.tauMs)
        assertEquals(AverageConfig.MIN_LINEAR_MS, low.linearWindowMs)
    }

    @Test
    fun presetsAndModeIdsRoundTrip() {
        assertEquals(listOf(35, 125, 500, 1000, 3000, 5000), AverageConfig.TAU_PRESETS.toList())
        assertEquals(listOf(1000, 2000, 4000, 8000), AverageConfig.LINEAR_PRESETS.toList())
        for (m in AverageMode.values()) {
            assertEquals(m, AverageMode.byId(m.id))
        }
        assertEquals(AverageMode.EXPONENTIAL, AverageMode.byId("unknown"))
        assertTrue(AverageMode.byId(null) == AverageMode.EXPONENTIAL)
    }
}

package com.pocketrta.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PlotSettingsTest {

    @Test
    fun defaultAxisIsTwentyToTwentyThousandAndValid() {
        val a = AxisConfig.DEFAULT
        assertEquals(20.0, a.freqMinHz, 0.0)
        assertEquals(20000.0, a.freqMaxHz, 0.0)
        assertEquals(-100f, a.dbMin, 0f)
        assertEquals(0f, a.dbMax, 0f)
        assertEquals(FreqScale.LOG, a.freqScale)
        assertNull(a.validationError())
    }

    @Test
    fun frequencyValidationRejectsOutOfDomainOrTooNarrowRanges() {
        assertNotNull(AxisConfig(freqMinHz = 10.0).validateFrequency())
        assertNotNull(AxisConfig(freqMaxHz = 24000.0).validateFrequency())
        assertNotNull(AxisConfig(freqMinHz = 1000.0, freqMaxHz = 1000.4).validateFrequency())
        assertNotNull(AxisConfig(freqMinHz = 2000.0, freqMaxHz = 1000.0).validateFrequency())
        assertNotNull(AxisConfig(freqMinHz = Double.NaN).validateFrequency())
        assertNull(AxisConfig(freqMinHz = 20.0, freqMaxHz = 20000.0).validateFrequency())
        assertNull(AxisConfig(freqMinHz = 100.0, freqMaxHz = 101.0).validateFrequency())
        assertNull(AxisConfig(freqMinHz = 19999.0, freqMaxHz = 20000.0).validateFrequency())
    }

    @Test
    fun amplitudeValidationRequiresAtLeastTenDbAndHardBounds() {
        assertNotNull(AxisConfig(dbMin = -100f, dbMax = -95f).validateAmplitude())
        assertNotNull(AxisConfig(dbMin = -201f, dbMax = -100f).validateAmplitude())
        assertNotNull(AxisConfig(dbMin = 0f, dbMax = 61f).validateAmplitude())
        assertNotNull(AxisConfig(dbMin = -50f, dbMax = -50f).validateAmplitude())
        assertNull(AxisConfig(dbMin = -90f, dbMax = -60f).validateAmplitude())
        assertNull(AxisConfig(dbMin = -200f, dbMax = 60f).validateAmplitude())
        // SPL example: offset +131, displaying 30..110 dB SPL -> relative -101..-21.
        assertNull(AxisConfig(dbMin = 30f - 131f, dbMax = 110f - 131f).validateAmplitude())
    }

    @Test
    fun freqScaleAndSpeedTradeoffIdsRoundTripWithSafeFallback() {
        assertEquals(FreqScale.LOG, FreqScale.byId("log"))
        assertEquals(FreqScale.LINEAR, FreqScale.byId("linear"))
        assertEquals(FreqScale.LOG, FreqScale.byId("bogus"))
        assertEquals(FreqScale.LOG, FreqScale.byId(null))

        assertEquals(SpeedTradeoff.AUTO, SpeedTradeoff.byId("auto"))
        assertEquals(SpeedTradeoff.FINE_20, SpeedTradeoff.byId("20"))
        assertEquals(SpeedTradeoff.BALANCED_40, SpeedTradeoff.byId("40"))
        assertEquals(SpeedTradeoff.FAST_80, SpeedTradeoff.byId("80"))
        assertEquals(SpeedTradeoff.AUTO, SpeedTradeoff.byId("nope"))
        assertEquals(null, SpeedTradeoff.AUTO.fixedFftSize)
        assertEquals(131072, SpeedTradeoff.FINE_20.fixedFftSize)
        assertEquals(65536, SpeedTradeoff.BALANCED_40.fixedFftSize)
        assertEquals(32768, SpeedTradeoff.FAST_80.fixedFftSize)
    }

    @Test
    fun freqAxisMathRoundTripsOnBothScales() {
        for (scale in FreqScale.values()) {
            for (f in doubleArrayOf(20.0, 50.0, 100.0, 1000.0, 12345.0, 20000.0)) {
                val u = FreqAxisMath.norm(f, scale)
                assertEquals("$scale $f u", u, 0.0, 1.0)
                val back = FreqAxisMath.freqAtNorm(u, scale)
                assertEquals("$scale $f", f, back, 1e-6 * f)
            }
        }
        // Log midpoint of 20..20k is sqrt(20*20000)=632.455 Hz; linear midpoint is 10010 Hz.
        assertEquals(632.455532, FreqAxisMath.freqAtNorm(0.5, FreqScale.LOG), 1e-4)
        assertEquals(10010.0, FreqAxisMath.freqAtNorm(0.5, FreqScale.LINEAR), 1e-9)
    }

    @Test
    fun customViewRangeFracMappingWorksOnBothScales() {
        // 100..10000 Hz: log midpoint = 1000 Hz, linear midpoint = 5050 Hz.
        assertEquals(0.5, FreqAxisMath.fracForFreq(1000.0, 100.0, 10000.0, FreqScale.LOG), 1e-9)
        assertEquals(0.5, FreqAxisMath.fracForFreq(5050.0, 100.0, 10000.0, FreqScale.LINEAR), 1e-9)
        assertEquals(1000.0, FreqAxisMath.freqAtFrac(0.5, 100.0, 10000.0, FreqScale.LOG), 1e-6)
        assertEquals(5050.0, FreqAxisMath.freqAtFrac(0.5, 100.0, 10000.0, FreqScale.LINEAR), 1e-6)
        assertEquals(100.0, FreqAxisMath.freqAtFrac(-5.0, 100.0, 10000.0, FreqScale.LOG), 1e-6)
        assertEquals(10000.0, FreqAxisMath.freqAtFrac(5.0, 100.0, 10000.0, FreqScale.LINEAR), 1e-6)
    }
}

package com.pocketrta.app.ui

import com.pocketrta.app.data.AxisConfig
import com.pocketrta.app.data.FreqAxisMath
import com.pocketrta.app.data.FreqScale
import com.pocketrta.app.dsp.OctaveBands
import com.pocketrta.app.dsp.WaterfallBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.log10

class WaterfallMathTest {

    private fun row(t: Long, vararg levels: Float): WaterfallBuffer.Row =
        WaterfallBuffer.Row(t, floatArrayOf(*levels))

    @Test
    fun slicesAreOldestFirstAndBoundedToRequestedTimeWindow() {
        // Rows 0..20 s, keep last 5 s (15..20 s) -> six rows, latest age 0, oldest age 1.
        val rows = (0..20).map { s -> row(s * 1000L, -60f, -70f) }
        val slices = WaterfallMath.buildSlices(rows, spanMs = 5000L, maxSlices = 56, smoothRows = 1)
        assertEquals(6, slices.size)
        assertEquals(15000L, slices.first().timeMs)
        assertEquals(20000L, slices.last().timeMs)
        assertEquals(1f, slices.first().ageFrac, 1e-6f)
        assertEquals(0f, slices.last().ageFrac, 1e-6f)
        for (i in 1 until slices.size) {
            assertTrue("chronological order", slices[i - 1].timeMs < slices[i].timeMs)
            assertTrue("age must decrease toward the front", slices[i].ageFrac < slices[i - 1].ageFrac)
        }
        // Constant input stays constant after power averaging.
        assertEquals(-60f, slices.last().levelsDbfs[0], 1e-3f)
        assertEquals(-70f, slices.last().levelsDbfs[1], 1e-3f)
    }

    @Test
    fun manyRowsAreDecimatedToAtMostMaxSlicesWithPowerAveraging() {
        val rows = (0..9).map { s -> row(s * 1000L, -60f, -70f) }
        val slices = WaterfallMath.buildSlices(rows, spanMs = 10000L, maxSlices = 4, smoothRows = 1)
        assertEquals(4, slices.size)
        // Group ends: [0,1] -> t=1 s, [2,3,4] -> 4 s, [5,6] -> 6 s, [7,8,9] -> 9 s.
        assertEquals(listOf(1000L, 4000L, 6000L, 9000L), slices.map { it.timeMs })
        assertEquals(listOf(0.8f, 0.5f, 0.3f, 0f), slices.map { it.ageFrac })
        assertTrue(slices.all { abs(it.levelsDbfs[0] + 60f) < 1e-3f && abs(it.levelsDbfs[1] + 70f) < 1e-3f })
    }

    @Test
    fun smoothingAveragesInPowerDomainAndReducesSingleSlicePeaks() {
        // Spike between quiet slices: power-domain 3-slice mean of -80, -60, -80.
        val rows = listOf(
            row(0L, -80f),
            row(1000L, -60f),
            row(2000L, -80f)
        )
        val raw = WaterfallMath.buildSlices(rows, 10_000L, 10, smoothRows = 1)
        assertEquals(-60f, raw[1].levelsDbfs[0], 1e-3f)

        val smoothed = WaterfallMath.buildSlices(rows, 10_000L, 10, smoothRows = 3)
        val expected = 10.0 * log10((1e-8 + 1e-6 + 1e-8) / 3.0)
        assertEquals(expected, smoothed[1].levelsDbfs[0].toDouble(), 0.02)
        assertTrue("peak must be reduced", smoothed[1].levelsDbfs[0] < -61f)
        // Edge slices use the available 2-slice window: (1e-8 + 1e-6) / 2.
        val expectedEdge = 10.0 * log10((1e-8 + 1e-6) / 2.0)
        assertEquals(expectedEdge, smoothed[0].levelsDbfs[0].toDouble(), 0.02)
        // Age/time mapping is preserved by smoothing.
        assertEquals(raw.map { it.timeMs }, smoothed.map { it.timeMs })
        assertEquals(raw.map { it.ageFrac }, smoothed.map { it.ageFrac })
    }

    @Test
    fun emptyOrZeroSpanInputYieldsNoSlices() {
        assertTrue(WaterfallMath.buildSlices(emptyList(), 10_000L).isEmpty())
        assertTrue(WaterfallMath.buildSlices(listOf(row(0L, -60f)), 0L).isEmpty())
        val zeroBand = listOf(WaterfallBuffer.Row(0L, floatArrayOf()))
        assertTrue(WaterfallMath.buildSlices(zeroBand, 10_000L).isEmpty())
    }

    @Test
    fun smoothRowsNormalizesToSupportedChoices() {
        assertEquals(1, WaterfallMath.normalizeSmoothRows(0))
        assertEquals(3, WaterfallMath.normalizeSmoothRows(2))
        assertEquals(3, WaterfallMath.normalizeSmoothRows(3))
        assertEquals(5, WaterfallMath.normalizeSmoothRows(4))
        assertEquals(5, WaterfallMath.normalizeSmoothRows(5))
        assertEquals(7, WaterfallMath.normalizeSmoothRows(6))
        assertEquals(7, WaterfallMath.normalizeSmoothRows(99))
    }

    @Test
    fun resampleInterpolatesInAxisNormalizedCoordinatesOnLogAndLinearScales() {
        val centers = OctaveBands.forDenominator(3).centers
        for (scale in FreqScale.values()) {
            val axis = AxisConfig(freqMinHz = 100.0, freqMaxHz = 10000.0, freqScale = scale)
            // Make level a pure linear function of the normalized axis coordinate.
            val levels = FloatArray(centers.size) { (FreqAxisMath.norm(centers[it], scale) * 100.0).toFloat() }
            val cols = 33
            val out = WaterfallMath.resample(levels, centers, axis, cols)
            val a = FreqAxisMath.norm(axis.freqMinHz, scale)
            val b = FreqAxisMath.norm(axis.freqMaxHz, scale)
            for (k in 0 until cols) {
                val expected = ((a + (b - a) * k / (cols - 1)) * 100.0).toFloat()
                assertEquals("$scale col $k", expected, out[k], 0.06f)
            }
        }
    }

    @Test
    fun resampleClampsOutsideBandCenters() {
        // 1/1 octave centres start at 31.5 Hz and end at 16 kHz; edges clamp to the end bands.
        val centers = OctaveBands.forDenominator(1).centers
        val levels = FloatArray(centers.size) { (FreqAxisMath.norm(centers[it], FreqScale.LOG) * 100.0).toFloat() }
        val axis = AxisConfig(freqMinHz = 20.0, freqMaxHz = 20000.0, freqScale = FreqScale.LOG)
        val out = WaterfallMath.resample(levels, centers, axis, 65)
        assertEquals(levels.first(), out.first(), 1e-4f)
        assertEquals(levels.last(), out.last(), 1e-4f)
        for (v in out) assertTrue(v.isFinite())
    }

    @Test
    fun normLevelMapsRelativeDbBounds() {
        val axis = AxisConfig(dbMin = -100f, dbMax = 0f)
        assertEquals(0f, WaterfallMath.normLevel(-100f, axis), 1e-6f)
        assertEquals(0.5f, WaterfallMath.normLevel(-50f, axis), 1e-6f)
        assertEquals(1f, WaterfallMath.normLevel(0f, axis), 1e-6f)
        assertEquals(0f, WaterfallMath.normLevel(-130f, axis), 1e-6f)
        assertEquals(1f, WaterfallMath.normLevel(20f, axis), 1e-6f)
        // Relative window -60..0: raw -60 dBFS is the bottom, 0 dBFS (or above) is the top.
        val rel = AxisConfig(dbMin = -60f, dbMax = 0f)
        assertEquals(0f, WaterfallMath.normLevel(-60f, rel), 1e-6f)
        assertEquals(1f, WaterfallMath.normLevel(0f, rel), 1e-6f)
        assertEquals(0f, WaterfallMath.normLevel(-120f, rel), 1e-6f)
        // Values above the top of the window clamp to the top.
        assertEquals(1f, WaterfallMath.normLevel(-10f, AxisConfig(dbMin = -100f, dbMax = -20f)), 1e-6f)
    }

    @Test
    fun colorNormExpandsLowLevelsWithoutChangingBounds() {
        assertEquals(0f, WaterfallMath.colorNorm(0f), 1e-6f)
        assertEquals(1f, WaterfallMath.colorNorm(1f), 1e-6f)
        assertEquals(0f, WaterfallMath.colorNorm(-0.4f), 1e-6f)
        assertEquals(1f, WaterfallMath.colorNorm(2.5f), 1e-6f)
        // Quiet-room levels sit in the bottom third; the stretch must push them up the ramp.
        assertTrue(WaterfallMath.colorNorm(0.2f) > 0.30f)
        assertTrue(WaterfallMath.colorNorm(0.5f) > 0.5f)
        var prev = -1f
        for (i in 0..20) {
            val v = WaterfallMath.colorNorm(i / 20f)
            assertTrue("monotonic at $i", v >= prev)
            prev = v
        }
    }

    @Test
    fun colorRampStaysBrightAndDifferentiatesLevelsOnDarkBackground() {
        val bgLum = WaterfallMath.luminance(0xFF090F16.toInt())
        val hues = HashSet<Int>()
        for (i in 0..20) {
            val c = WaterfallMath.colorAt(i / 20f)
            val lum = WaterfallMath.luminance(c)
            // Every stop is clearly brighter than the plot background, even at the floor.
            assertTrue("luminance at $i/20 = $lum must exceed background $bgLum", lum > bgLum * 2.2f)
            assertTrue("luminance must not collapse back into the background", lum >= 0.24f)
            hues.add(((c shr 16) and 0xFF) / 48 * 100 + ((c shr 8) and 0xFF) / 48)
        }
        assertTrue("ramp must traverse many hues, got ${hues.size}", hues.size >= 8)
        // Full scale is a warm/red colour, floor is blue-dominant.
        val hot = WaterfallMath.colorAt(1f)
        assertTrue(((hot shr 16) and 0xFF) > ((hot shr 8) and 0xFF))
        val cold = WaterfallMath.colorAt(0f)
        assertTrue((cold and 0xFF) > ((cold shr 16) and 0xFF))
    }
}

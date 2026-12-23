package com.pocketrta.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AxisTicksTest {

    private fun frac(f: Double, lo: Double, hi: Double, scale: FreqScale): Double =
        FreqAxisMath.fracForFreq(f, lo, hi, scale)

    @Test
    fun defaultLogAxisHasDecadeMajorsAndFullLogSubdivision() {
        val axis = AxisConfig.DEFAULT
        val ticks = AxisTicks.frequencyTicks(axis, 20.0, 20000.0, 0.09)
        val byFreq = ticks.associateBy { it.freq }

        // 100 Hz, 1 kHz and 10 kHz are the coarse TrueRTA-style majors.
        assertEquals(listOf(100.0, 1000.0, 10000.0), ticks.filter { it.major }.map { it.freq })
        assertTrue(ticks.filter { it.major }.all { it.labeled })

        // Standard 2..9 multiples exist as grid lines in every decade.
        for (f in listOf(20.0, 30.0, 40.0, 50.0, 60.0, 70.0, 80.0, 90.0,
            200.0, 300.0, 400.0, 500.0, 600.0, 700.0, 800.0, 900.0,
            2000.0, 3000.0, 4000.0, 5000.0, 6000.0, 7000.0, 8000.0, 9000.0, 20000.0)) {
            assertTrue("missing grid tick $f", byFreq.containsKey(f))
        }
        // 1/2/5 labels with all majors protected; 200 Hz also fits at >=30 dp spacing.
        val labeled = ticks.filter { it.labeled }.map { it.freq }
        assertEquals(listOf(20.0, 50.0, 100.0, 200.0, 500.0, 1000.0, 2000.0, 5000.0, 10000.0, 20000.0), labeled)
        assertMinGap(labeled, 20.0, 20000.0, FreqScale.LOG, 0.09)
    }

    @Test
    fun zoomedLogAxisRefinesGridAndLabelsWithoutOverlap() {
        val axis = AxisConfig.DEFAULT
        val ticks = AxisTicks.frequencyTicks(axis, 2000.0, 3000.0, 0.10)
        val labeled = ticks.filter { it.labeled }.map { it.freq }
        assertTrue("expected several labels, got $labeled", labeled.size in 3..9)
        assertTrue(labeled.all { it in 2000.0..3000.0 })
        assertTrue("grid should be finer than one tick per 200 Hz: ${ticks.size}", ticks.size >= 10)
        assertMinGap(labeled, 2000.0, 3000.0, FreqScale.LOG, 0.10)
        // No major decades exist in this zoomed window.
        assertTrue(ticks.none { it.major })
    }

    @Test
    fun narrowerHomeRangeStillProtectsHundredAndThousand() {
        val axis = AxisConfig(freqMinHz = 100.0, freqMaxHz = 1000.0)
        val ticks = AxisTicks.frequencyTicks(axis, 100.0, 1000.0, 0.09)
        val labeled = ticks.filter { it.labeled }.map { it.freq }
        assertTrue(100.0 in labeled)
        assertTrue(1000.0 in labeled)
        assertTrue(500.0 in labeled)
        assertEquals(listOf(100.0, 1000.0), ticks.filter { it.major }.map { it.freq })
        assertTrue(ticks.any { abs(it.freq - 250.0) < 1e-6 })
        assertMinGap(labeled, 100.0, 1000.0, FreqScale.LOG, 0.09)
    }

    @Test
    fun linearAxisUsesNiceStepsAndLabelsEveryTick() {
        val ticks = AxisTicks.frequencyTicks(AxisConfig.DEFAULT.copy(freqScale = FreqScale.LINEAR), 20.0, 20000.0, 0.08)
        val labeled = ticks.filter { it.labeled }.map { it.freq }
        assertEquals(listOf(2500.0, 5000.0, 7500.0, 10000.0, 12500.0, 15000.0, 17500.0, 20000.0), labeled)
        assertEquals(listOf(10000.0), ticks.filter { it.major }.map { it.freq })
        assertMinGap(labeled, 20.0, 20000.0, FreqScale.LINEAR, 0.08)
    }

    @Test
    fun linearCustomRangeUsesNiceStepInsideBounds() {
        val axis = AxisConfig(freqMinHz = 100.0, freqMaxHz = 1000.0, freqScale = FreqScale.LINEAR)
        val ticks = AxisTicks.frequencyTicks(axis, 100.0, 1000.0, 0.09)
        assertEquals(listOf(200.0, 400.0, 600.0, 800.0, 1000.0), ticks.map { it.freq })
        assertEquals(listOf(1000.0), ticks.filter { it.major }.map { it.freq })
        assertTrue(ticks.all { it.labeled })
    }

    @Test
    fun zoomedLinearAxisAddsTicksAndKeepsLabelsReadable() {
        val axis = AxisConfig(freqMinHz = 100.0, freqMaxHz = 1000.0, freqScale = FreqScale.LINEAR)
        val ticks = AxisTicks.frequencyTicks(axis, 500.0, 600.0, 0.10)
        val labeled = ticks.filter { it.labeled }.map { it.freq }
        assertTrue("expected at least 3 ticks, got ${ticks.map { it.freq }}", ticks.size >= 4)
        assertTrue(ticks.all { it.freq in 500.0..600.0 })
        assertMinGap(labeled, 500.0, 600.0, FreqScale.LINEAR, 0.10)
    }

    @Test
    fun invertedOrEmptyRangeYieldsNoTicks() {
        assertTrue(AxisTicks.frequencyTicks(AxisConfig.DEFAULT, 1000.0, 1000.0).isEmpty())
        assertTrue(AxisTicks.frequencyTicks(AxisConfig.DEFAULT, 2000.0, 1000.0).isEmpty())
    }

    private fun assertMinGap(
        labeled: List<Double>,
        lo: Double,
        hi: Double,
        scale: FreqScale,
        minGap: Double
    ) {
        val xs = labeled.map { frac(it, lo, hi, scale) }.sorted()
        for (i in 1 until xs.size) {
            assertTrue("labels overlap: $labeled (${xs[i - 1]} vs ${xs[i]})", xs[i] - xs[i - 1] >= minGap - 1e-6)
        }
        assertFalse(xs.any { it < -1e-9 || it > 1 + 1e-9 })
    }
}

package com.pocketrta.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartGesturesTest {

    // Plot 40..350 x 12..412, axis band 20px: bottom strip 392..412(+labels below),
    // left strip 40..60 (plus labels left of 40).
    private val l = 40f
    private val t = 12f
    private val r = 350f
    private val b = 412f
    private val band = 20f

    private fun zone(x: Float, y: Float) = ChartGestureZones.classify(x, y, l, t, r, b, band)

    @Test
    fun bottomStripAndInnerBandAreFrequencyAxis() {
        assertEquals(ChartZone.FREQ_AXIS, zone(180f, b + 12f))   // on the tick labels
        assertEquals(ChartZone.FREQ_AXIS, zone(180f, b + 0.1f))  // just below the plot
        assertEquals(ChartZone.FREQ_AXIS, zone(180f, b - 15f))   // inside the inner band
        assertEquals(ChartZone.FREQ_AXIS, zone(100f, b - band))  // band edge
        assertEquals(ChartZone.PLOT, zone(180f, b - band - 1f))  // above the band
    }

    @Test
    fun leftStripAndInnerBandAreLevelAxis() {
        assertEquals(ChartZone.LEVEL_AXIS, zone(18f, 200f))      // on the dB labels
        assertEquals(ChartZone.LEVEL_AXIS, zone(l + 10f, 200f))  // inside the inner band
        assertEquals(ChartZone.LEVEL_AXIS, zone(l + band, 200f)) // band edge
        assertEquals(ChartZone.PLOT, zone(l + band + 1f, 200f))  // inside the plot
    }

    @Test
    fun plotMiddleIsPlainPlot() {
        assertEquals(ChartZone.PLOT, zone(200f, 200f))
        assertEquals(ChartZone.PLOT, zone(200f, t + 5f))
        // right margin above the bottom strip is not an axis zone
        assertEquals(ChartZone.PLOT, zone(r + 5f, 200f))
    }

    @Test
    fun bottomLeftCornerBelongsToFrequencyAxis() {
        assertEquals(ChartZone.FREQ_AXIS, zone(20f, b + 5f))
        assertEquals(ChartZone.FREQ_AXIS, zone(l + 5f, b - 5f))
    }

    @Test
    fun unmeasuredPlotNeverClassifiesAsAxis() {
        assertEquals(ChartZone.PLOT, ChartGestureZones.classify(10f, 10f, 0f, 0f, 0f, 0f, 20f))
    }

    @Test
    fun insidePlotHonoursInset() {
        assertTrue(ChartGestureZones.insidePlot(200f, 200f, l, t, r, b, 6f))
        assertTrue(ChartGestureZones.insidePlot(l + 6f, t + 6f, l, t, r, b, 6f))
        assertFalse(ChartGestureZones.insidePlot(l + 3f, 200f, l, t, r, b, 6f))
        assertFalse(ChartGestureZones.insidePlot(200f, b + 2f, l, t, r, b, 6f))
        assertFalse(ChartGestureZones.insidePlot(200f, 200f, 0f, 0f, 0f, 0f, 6f))
        // inset larger than half the plot leaves no valid area
        assertFalse(ChartGestureZones.insidePlot(15f, 15f, 0f, 0f, 20f, 20f, 12f))
    }

    // ---- pinch restriction per zone ----

    private fun delta(scaleX: Float = 1f, scaleY: Float = 1f, panX: Float = 0f, panY: Float = 0f) =
        PinchTracker.Delta(0.4f, 0.6f, scaleX, scaleY, panX, panY)

    @Test
    fun frequencyStripOnlyScalesAndPansFrequency() {
        val d = ChartGestureZones.restrict(delta(scaleX = 1.5f, scaleY = 2f, panX = 0.1f, panY = 0.2f), ChartZone.FREQ_AXIS)
        assertEquals(1.5f, d.scaleX, 0f)
        assertEquals(1f, d.scaleY, 0f)
        assertEquals(0.1f, d.panFracX, 0f)
        assertEquals(0f, d.panFracY, 0f)
        assertEquals(0.4f, d.focusFracX, 0f)
    }

    @Test
    fun levelStripOnlyScalesAndPansAmplitude() {
        val d = ChartGestureZones.restrict(delta(scaleX = 2f, scaleY = 1.5f, panX = 0.1f, panY = 0.2f), ChartZone.LEVEL_AXIS)
        assertEquals(1f, d.scaleX, 0f)
        assertEquals(1.5f, d.scaleY, 0f)
        assertEquals(0f, d.panFracX, 0f)
        assertEquals(0.2f, d.panFracY, 0f)
        assertEquals(0.6f, d.focusFracY, 0f)
    }

    @Test
    fun plotPinchNeverScalesButStillPans() {
        val d = ChartGestureZones.restrict(delta(scaleX = 1.5f, scaleY = 2f, panX = 0.1f, panY = 0.2f), ChartZone.PLOT)
        assertEquals(1f, d.scaleX, 0f)
        assertEquals(1f, d.scaleY, 0f)
        assertEquals(0.1f, d.panFracX, 0f)
        assertEquals(0.2f, d.panFracY, 0f)
    }

    // ---- double tap tracker ----

    private val tracker = DoubleTapTracker(maxGapMs = 300L, minGapMs = 40L, slopPx = 40f)

    @Test
    fun twoCleanTapsInsideZoneFormDoubleTap() {
        assertFalse(tracker.onTap(200f, 200f, 100L, 160L, true))
        assertTrue(tracker.onTap(205f, 198f, 280L, 330L, true))
        // a third tap starts a new sequence
        assertFalse(tracker.onTap(205f, 198f, 400L, 450L, true))
    }

    @Test
    fun tapsOutsideZoneNeverTrigger() {
        assertFalse(tracker.onTap(20f, 200f, 100L, 160L, false))
        assertFalse(tracker.onTap(20f, 200f, 280L, 330L, false))
        // first tap inside, second outside -> reset, no trigger
        assertFalse(tracker.onTap(200f, 200f, 500L, 550L, true))
        assertFalse(tracker.onTap(20f, 200f, 650L, 700L, false))
        // and the outside tap does not become a first tap either
        assertFalse(tracker.onTap(200f, 200f, 760L, 800L, true))
    }

    @Test
    fun slowOrDistantSecondTapDoesNotTrigger() {
        assertFalse(tracker.onTap(200f, 200f, 100L, 160L, true))
        // gap 400ms > 300ms
        assertFalse(tracker.onTap(200f, 200f, 560L, 620L, true))
        // that slow tap becomes the new first tap, so a quick follower completes a double tap
        assertTrue(tracker.onTap(200f, 200f, 700L, 750L, true))

        val far = DoubleTapTracker(maxGapMs = 300L, minGapMs = 40L, slopPx = 40f)
        assertFalse(far.onTap(200f, 200f, 100L, 160L, true))
        assertFalse(far.onTap(245f, 200f, 250L, 300L, true)) // 45px > 40px slop
    }

    @Test
    fun gapShorterThanMinimumIsRejected() {
        val t = DoubleTapTracker(maxGapMs = 300L, minGapMs = 40L, slopPx = 40f)
        assertFalse(t.onTap(200f, 200f, 100L, 160L, true))
        assertFalse(t.onTap(200f, 200f, 180L, 220L, true)) // 20ms gap
    }

    @Test
    fun resetForgetsPendingFirstTap() {
        assertFalse(tracker.onTap(200f, 200f, 100L, 160L, true))
        tracker.reset()
        assertFalse(tracker.onTap(200f, 200f, 280L, 330L, true))
    }
}

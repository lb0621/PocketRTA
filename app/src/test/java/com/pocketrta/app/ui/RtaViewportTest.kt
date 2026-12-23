package com.pocketrta.app.ui

import com.pocketrta.app.data.AxisConfig
import com.pocketrta.app.data.FreqAxisMath
import com.pocketrta.app.data.FreqScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.log10

class RtaViewportTest {

    @Test
    fun defaultsMatchFullRange() {
        val vp = RtaViewport()
        assertEquals(20.0, vp.viewMinFreq, 1e-9)
        assertEquals(20000.0, vp.viewMaxFreq, 1e-9)
        assertEquals(-100f, vp.minDb, 1e-6f)
        assertEquals(0f, vp.maxDb, 1e-6f)
        assertEquals(1f, vp.zoomX, 1e-6f)
        assertEquals(1f, vp.zoomY, 1e-6f)
        assertFalse(vp.isZoomedX)
        assertFalse(vp.isZoomedY)
        assertEquals(0f, vp.fracForFreq(20.0), 1e-6f)
        assertEquals(1f, vp.fracForFreq(20000.0), 1e-6f)
        // 1 kHz sits at log10(50)/3 of a 20 Hz..20 kHz log axis.
        assertEquals((log10(50.0) / 3.0).toFloat(), vp.fracForFreq(1000.0), 1e-5f)
    }

    @Test
    fun logAndLinearMappingsAgreeAtAnchorsAndMidpoint() {
        val cfg = AxisConfig(freqScale = FreqScale.LINEAR)
        val vp = RtaViewport(cfg)
        assertEquals(0f, vp.fracForFreq(20.0), 1e-6f)
        assertEquals(1f, vp.fracForFreq(20000.0), 1e-6f)
        assertEquals((980.0 / 19980.0).toFloat(), vp.fracForFreq(1000.0), 1e-5f)
        assertEquals(10010.0, vp.freqAtFrac(0.5f), 1.0)
        // Linear axis between 100 and 1000 Hz has its midpoint exactly at 550 Hz.
        val sub = RtaViewport(AxisConfig(freqMinHz = 100.0, freqMaxHz = 1000.0, freqScale = FreqScale.LINEAR))
        assertEquals(0.5f, sub.fracForFreq(550.0), 1e-5f)
        assertEquals(550.0, sub.freqAtFrac(0.5f), 1e-3)
        // Log axis keeps geometric midpoint.
        val logSub = RtaViewport(AxisConfig(freqMinHz = 100.0, freqMaxHz = 10000.0, freqScale = FreqScale.LOG))
        assertEquals(1000.0, logSub.freqAtFrac(0.5f), 1e-3)
        val expectedLogFrac = ((FreqAxisMath.norm(550.0, FreqScale.LOG) - FreqAxisMath.norm(100.0, FreqScale.LOG)) /
            (FreqAxisMath.norm(10000.0, FreqScale.LOG) - FreqAxisMath.norm(100.0, FreqScale.LOG))).toFloat()
        assertEquals(expectedLogFrac, logSub.fracForFreq(550.0), 1e-5f)
    }

    @Test
    fun amplitudeZoomKeepsFocalPointAndClampsToMinimumSpan() {
        val vp = RtaViewport()
        vp.zoomBy(0.5f, 0.25f, 1f, 2f)
        // focus rel = -100 + 0.25*100 = -75 dB must stay at 25% from the bottom
        val newFocus = vp.minDb + 0.25f * vp.spanDb
        assertEquals(-75f, newFocus, 1e-4f)
        assertEquals(50f, vp.spanDb, 1e-4f)
        assertEquals(2f, vp.zoomY, 1e-4f)
        assertTrue(vp.isZoomedY)

        repeat(20) { vp.zoomBy(0.5f, 0.5f, 1f, 3f) }
        assertEquals(RtaViewport.MIN_SPAN_DB, vp.spanDb, 1e-4f)
    }

    @Test
    fun amplitudeZoomOutIsBoundedByConfiguredHomeRange() {
        val vp = RtaViewport()
        repeat(10) { vp.zoomBy(0.5f, 0.5f, 1f, 0.5f) }
        assertEquals(100f, vp.spanDb, 1e-4f)
        assertEquals(-100f, vp.minDb, 1e-4f)
        assertEquals(0f, vp.maxDb, 1e-4f)

        // Zoom in, then out: returns to exactly the configured range.
        vp.zoomBy(0.5f, 0.5f, 1f, 2f)
        repeat(10) { vp.zoomBy(0.5f, 0.5f, 1f, 0.5f) }
        assertEquals(-100f, vp.minDb, 1e-4f)
        assertEquals(0f, vp.maxDb, 1e-4f)
    }

    @Test
    fun amplitudePanMovesWindowAndClampsInsideHomeRange() {
        val vp = RtaViewport()
        vp.zoomBy(0.5f, 0.5f, 1f, 2f) // span 50
        val before = vp.minDb
        vp.panBy(0f, 0.5f)
        assertTrue(vp.minDb > before)
        assertEquals(50f, vp.spanDb, 1e-4f)

        repeat(30) { vp.panBy(0f, 5f) }
        assertEquals(0f - vp.spanDb, vp.minDb, 1e-3f)
        repeat(60) { vp.panBy(0f, -5f) }
        assertEquals(-100f, vp.minDb, 1e-3f)
        assertEquals(-50f, vp.maxDb, 1e-3f)
    }

    @Test
    fun frequencyZoomAndPanStayInsideHomeRange() {
        val vp = RtaViewport()
        vp.zoomBy(0.5f, 0.5f, 2f, 1f)
        val base = vp.baseSpanU
        assertEquals(base / 2.0, FreqAxisMath.norm(vp.viewMaxFreq, FreqScale.LOG) - FreqAxisMath.norm(vp.viewMinFreq, FreqScale.LOG), 1e-9)
        // Focal point (center) stays centered: window shrinks to 0.25 .. 0.75 of the home domain.
        assertEquals(0.25, FreqAxisMath.norm(vp.viewMinFreq, FreqScale.LOG), 1e-9)
        assertEquals(0.75, FreqAxisMath.norm(vp.viewMaxFreq, FreqScale.LOG), 1e-9)

        val beforeMin = FreqAxisMath.norm(vp.viewMinFreq, FreqScale.LOG)
        vp.panBy(0.2f, 0f)
        assertTrue(FreqAxisMath.norm(vp.viewMinFreq, FreqScale.LOG) > beforeMin)
        repeat(30) { vp.panBy(5f, 0f) }
        assertEquals(20000.0, vp.viewMaxFreq, 1e-6)
        repeat(60) { vp.panBy(-5f, 0f) }
        assertEquals(20.0, vp.viewMinFreq, 1e-6)
    }

    @Test
    fun frequencyZoomInCannotExceedMaximum() {
        val vp = RtaViewport()
        repeat(20) { vp.zoomBy(0.5f, 0.5f, 4f, 1f) }
        val span = FreqAxisMath.norm(vp.viewMaxFreq, FreqScale.LOG) - FreqAxisMath.norm(vp.viewMinFreq, FreqScale.LOG)
        assertEquals(vp.baseSpanU / RtaViewport.MAX_ZOOM, span, 1e-9)
        assertEquals(RtaViewport.MAX_ZOOM.toFloat(), vp.zoomX, 1e-3f)
        assertTrue(vp.viewMinFreq >= 20.0 - 1e-6)
        assertTrue(vp.viewMaxFreq <= 20000.0 + 1e-6)
    }

    @Test
    fun customHomeBoundsAreExactAndResetRestoresThem() {
        val cfg = AxisConfig(freqMinHz = 100.0, freqMaxHz = 10000.0, dbMin = -60f, dbMax = -10f)
        val vp = RtaViewport(cfg)
        assertEquals(100.0, vp.viewMinFreq, 1e-9)
        assertEquals(10000.0, vp.viewMaxFreq, 1e-9)
        assertEquals(-60f, vp.minDb, 1e-6f)
        assertEquals(-10f, vp.maxDb, 1e-6f)
        assertEquals(1f, vp.zoomX, 1e-6f)
        assertEquals(1f, vp.zoomY, 1e-6f)
        assertEquals(1000.0, vp.freqAtFrac(0.5f), 1e-3)

        vp.zoomBy(0.3f, 0.7f, 3f, 2f)
        vp.panBy(0.4f, -0.2f)
        assertTrue(vp.isZoomedX)
        assertTrue(vp.isZoomedY)
        assertEquals(25f, vp.spanDb, 1e-4f)
        vp.reset()
        assertEquals(100.0, vp.viewMinFreq, 1e-9)
        assertEquals(10000.0, vp.viewMaxFreq, 1e-9)
        assertEquals(-60f, vp.minDb, 1e-6f)
        assertEquals(-10f, vp.maxDb, 1e-6f)
        assertFalse(vp.isZoomedX)
        assertFalse(vp.isZoomedY)
    }

    @Test
    fun reconfiguringReplacesHomeBoundsAndPreservesValidatedRange() {
        val vp = RtaViewport()
        vp.zoomBy(0.5f, 0.5f, 4f, 4f)
        val next = AxisConfig(freqMinHz = 200.0, freqMaxHz = 5000.0, dbMin = -80f, dbMax = 10f, freqScale = FreqScale.LINEAR)
        vp.configure(next)
        assertEquals(FreqScale.LINEAR, vp.scale)
        assertEquals(200.0, vp.viewMinFreq, 1e-9)
        assertEquals(5000.0, vp.viewMaxFreq, 1e-9)
        assertEquals(-80f, vp.minDb, 1e-6f)
        assertEquals(10f, vp.maxDb, 1e-6f)
        // Zooming out cannot leave the newly configured range.
        repeat(20) { vp.zoomBy(0.5f, 0.5f, 0.25f, 0.25f) }
        assertEquals(200.0, vp.viewMinFreq, 1e-6)
        assertEquals(5000.0, vp.viewMaxFreq, 1e-6)
        assertEquals(-80f, vp.minDb, 1e-4f)
        assertEquals(10f, vp.maxDb, 1e-4f)
    }

    @Test
    fun rawDbFractionIsIndependentOfDisplayOffset() {
        val vp = RtaViewport(AxisConfig(dbMin = -100f, dbMax = 0f))
        // raw -50 dBFS -> middle of the window, whether offset is 0 dBFS or +131 dB SPL
        assertEquals(0.5f, vp.fracForRawDb(-50f), 1e-5f)
        vp.configure(AxisConfig(dbMin = -100f, dbMax = 0f))
        assertEquals(0.5f, vp.fracForRawDb(-50f), 1e-5f)
        assertEquals(0f, vp.fracForRawDb(-120f), 1e-5f)
        assertEquals(1f, vp.fracForRawDb(10f), 1e-5f)
    }

    @Test
    fun dbStepIsNiceForTypicalSpans() {
        assertEquals(20f, RtaViewport.dbStepFor(100f), 1e-6f)
        assertEquals(20f, RtaViewport.dbStepFor(120f), 1e-6f)
        assertEquals(10f, RtaViewport.dbStepFor(60f), 1e-6f)
        assertEquals(5f, RtaViewport.dbStepFor(30f), 1e-6f)
        assertEquals(2f, RtaViewport.dbStepFor(10f), 1e-6f)
        // spans always keep a few grid lines on screen
        for (span in intArrayOf(10, 11, 20, 25, 40, 50, 80, 100, 120)) {
            val step = RtaViewport.dbStepFor(span.toFloat())
            val lines = span / step
            assertTrue("span=$span step=$step lines=$lines", lines >= 3f && lines <= 12f)
            assertTrue(abs(step - step.toInt().toFloat()) < 1e-6f)
        }
    }

    // ---- PinchTracker ----

    private fun pinch(t: PinchTracker, x0: Float, y0: Float, x1: Float, y1: Float) =
        t.update(x0, y0, x1, y1, 0f, 0f, 1000f, 500f, 20f)

    @Test
    fun horizontalSpreadZoomsOnlyFrequency() {
        val t = PinchTracker()
        assertTrue(pinch(t, 400f, 250f, 600f, 250f) == null)
        val d = pinch(t, 300f, 250f, 700f, 250f)!!
        assertEquals(2f, d.scaleX, 1e-4f)
        assertEquals(1f, d.scaleY, 1e-4f)
        assertEquals(0.5f, d.focusFracX, 1e-4f)
        assertEquals(0.5f, d.focusFracY, 1e-4f)
        assertEquals(0f, d.panFracX, 1e-5f)
        assertEquals(0f, d.panFracY, 1e-5f)
    }

    @Test
    fun verticalSpreadZoomsOnlyAmplitude() {
        val t = PinchTracker()
        pinch(t, 500f, 150f, 500f, 350f)
        val d = pinch(t, 500f, 50f, 500f, 450f)!!
        assertEquals(1f, d.scaleX, 1e-4f)
        assertEquals(2f, d.scaleY, 1e-4f)
        assertEquals(0.5f, d.focusFracY, 1e-4f)
    }

    @Test
    fun pinchFocusIsMeasuredFromPlotBottom() {
        val t = PinchTracker()
        pinch(t, 500f, 250f, 500f, 450f) // mid y = 350 -> 150px above bottom
        val d = pinch(t, 500f, 150f, 500f, 550f)!!
        assertEquals(0.3f, d.focusFracY, 1e-4f)
        assertTrue(d.scaleY > 1f)
    }

    @Test
    fun movingBothFingersTogetherPansWithFingerDirection() {
        val t = PinchTracker()
        pinch(t, 400f, 200f, 600f, 300f)
        // fingers move right (+40) and up (-20), spacing unchanged
        val d = pinch(t, 440f, 180f, 640f, 280f)!!
        assertEquals(1f, d.scaleX, 1e-4f)
        assertEquals(1f, d.scaleY, 1e-4f)
        // content follows finger: right -> lower frequency (negative), up -> lower dB window (negative)
        assertEquals(-0.04f, d.panFracX, 1e-4f)
        assertEquals(-0.04f, d.panFracY, 1e-4f)
    }

    @Test
    fun tinySpansDoNotZoomAndResetRestartsBaseline() {
        val t = PinchTracker()
        pinch(t, 500f, 240f, 505f, 245f) // spans < 20px
        val d = pinch(t, 490f, 230f, 515f, 255f)!!
        assertEquals(1f, d.scaleX, 1e-4f)
        assertEquals(1f, d.scaleY, 1e-4f)
        t.reset()
        // after reset the next sample only establishes a new baseline
        assertTrue(pinch(t, 300f, 250f, 700f, 250f) == null)
    }
}

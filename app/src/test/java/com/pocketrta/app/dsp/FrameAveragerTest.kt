package com.pocketrta.app.dsp

import com.pocketrta.app.data.AverageMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp

class FrameAveragerTest {

    private fun step(avg: FrameAverager, v: Float): Float {
        val raw = floatArrayOf(v)
        val out = FloatArray(1)
        avg.process(raw, out)
        return out[0]
    }

    @Test
    fun offModePassesRawThrough() {
        val avg = FrameAverager()
        avg.configure(AverageMode.OFF, 1000, 2000, 0.25, 1)
        assertEquals(3f, step(avg, 3f), 1e-6f)
        assertEquals(7f, step(avg, 7f), 1e-6f)
        assertEquals(1f, avg.currentAlpha, 1e-6f)
    }

    @Test
    fun exponentialMatchesOnePoleRecursion() {
        val avg = FrameAverager()
        val dt = 0.25
        avg.configure(AverageMode.EXPONENTIAL, 1000, 2000, dt, 2)
        val expectedAlpha = (1.0 - exp(-dt / 1.0)).toFloat()
        assertEquals(expectedAlpha, avg.currentAlpha, 1e-6f)

        val out = FloatArray(2)
        avg.process(floatArrayOf(1f, 2f), out)
        assertEquals(1f, out[0], 1e-6f)
        assertEquals(2f, out[1], 1e-6f)

        avg.process(floatArrayOf(5f, 4f), out)
        assertEquals(expectedAlpha * 5f + (1 - expectedAlpha) * 1f, out[0], 1e-5f)
        assertEquals(expectedAlpha * 4f + (1 - expectedAlpha) * 2f, out[1], 1e-5f)
    }

    @Test
    fun exponentialStepReachesSixtyThreePercentAfterOneTau() {
        val avg = FrameAverager()
        val dt = 0.25
        val tauMs = 1000
        avg.configure(AverageMode.EXPONENTIAL, tauMs, 2000, dt, 1)
        assertEquals(1f, step(avg, 1f), 1e-6f)
        val stepsPerTau = (tauMs / 1000.0 / dt).toInt()
        var v = 1f
        repeat(stepsPerTau) { v = step(avg, 8f) }
        val expected = 8f - 7f * exp(-1.0).toFloat()
        assertEquals(expected, v, 0.01f)
        // After several more time constants the step is essentially fully followed.
        repeat(stepsPerTau * 6) { v = step(avg, 8f) }
        assertEquals(8f, v, 0.02f)
    }

    @Test
    fun linearAveragesLastNFramesIncludingPartialWarmup() {
        val avg = FrameAverager()
        avg.configure(AverageMode.LINEAR, 1000, 1000, 0.25, 1)
        assertEquals(4, avg.windowFrames)

        // Warm-up uses only the frames seen so far.
        assertEquals(2f, step(avg, 2f), 1e-6f)
        assertEquals(3f, step(avg, 4f), 1e-6f)
        assertEquals((2f + 4f + 6f) / 3f, step(avg, 6f), 1e-6f)
        assertEquals(4f, step(avg, 4f), 1e-6f)
        // Window now holds 2,4,6,4; the next frame drops 2 and sees 4,6,4,2.
        assertEquals(4f, step(avg, 2f), 1e-6f)
    }

    @Test
    fun linearWindowSlidesCorrectly() {
        val avg = FrameAverager()
        avg.configure(AverageMode.LINEAR, 1000, 1000, 0.25, 1)
        // Fill window with four 1s.
        repeat(4) { assertEquals(1f, step(avg, 1f), 1e-6f) }
        // Spike of 5 keeps a 4-frame plateau at 2.0, then leaves the window.
        assertEquals(2f, step(avg, 5f), 1e-6f)
        assertEquals(2f, step(avg, 1f), 1e-6f)
        assertEquals(2f, step(avg, 1f), 1e-6f)
        assertEquals(2f, step(avg, 1f), 1e-6f)
        assertEquals(1f, step(avg, 1f), 1e-6f)
    }

    @Test
    fun changingWindowOrModeResetsButTweakingTauKeepsState() {
        val avg = FrameAverager()
        avg.configure(AverageMode.LINEAR, 1000, 1000, 0.25, 1)
        repeat(4) { step(avg, 4f) }
        assertEquals(4f, step(avg, 4f), 1e-6f)

        // Longer window -> fresh window (new frame alone).
        avg.configure(AverageMode.LINEAR, 1000, 2000, 0.25, 1)
        assertEquals(8, avg.windowFrames)
        assertEquals(2f, step(avg, 2f), 1e-6f)

        // Switching to exponential starts from the first raw frame.
        avg.configure(AverageMode.EXPONENTIAL, 1000, 2000, 0.25, 1)
        assertEquals(3f, step(avg, 3f), 1e-6f)
        // Changing tau keeps the exponential state (first frame after = blended toward 7).
        avg.configure(AverageMode.EXPONENTIAL, 500, 2000, 0.25, 1)
        val a = (1.0 - exp(-0.25 / 0.5)).toFloat()
        assertEquals(a * 7f + (1 - a) * 3f, step(avg, 7f), 1e-5f)
    }

    @Test
    fun linearFrameCountIsClamped() {
        val avg = FrameAverager()
        avg.configure(AverageMode.LINEAR, 1000, 5000, 10.0, 1) // 0.5 frame -> 1
        assertEquals(1, avg.windowFrames)
        avg.configure(AverageMode.LINEAR, 1000, 30000, 0.01, 1) // 3000 -> capped
        assertEquals(FrameAverager.MAX_FRAMES, avg.windowFrames)
        assertTrue(avg.windowFrames <= 256)
    }
}

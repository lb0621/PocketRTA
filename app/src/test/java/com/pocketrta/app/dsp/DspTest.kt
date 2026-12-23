package com.pocketrta.app.dsp

import com.pocketrta.app.data.AverageMode
import com.pocketrta.app.data.SpeedTradeoff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class DspTest {

    @Test
    fun fftMatchesNaiveDft() {
        val n = 1024
        val rnd = Random(7)
        val signal = FloatArray(n) { rnd.nextFloat() * 2f - 1f }
        val re = signal.copyOf()
        val im = FloatArray(n)
        FftPlan.of(n).transform(re, im)

        for (k in intArrayOf(0, 1, 7, 100, 511, 512, 700, 1023)) {
            var sr = 0.0
            var si = 0.0
            for (t in 0 until n) {
                val a = -2.0 * PI * k * t / n
                sr += signal[t] * cos(a)
                si += signal[t] * sin(a)
            }
            assertEquals("real bin $k", sr, re[k].toDouble(), 2e-3)
            assertEquals("imag bin $k", si, im[k].toDouble(), 2e-3)
        }
    }

    @Test
    fun octaveBandDefinitions() {
        val expected = mapOf(1 to 10, 3 to 31, 6 to 61, 12 to 121, 24 to 241)
        for ((denom, count) in expected) {
            val bands = OctaveBands.forDenominator(denom)
            assertEquals("band count for 1/$denom", count, bands.size)
            if (denom == 1) {
                assertEquals("lowest centre 1/1", 31.5, bands.centers.first(), 1e-9)
                assertEquals("highest centre 1/1", 16000.0, bands.centers.last(), 1e-9)
            } else {
                assertEquals("lowest centre 1/$denom", 20.0, bands.centers.first(), 1e-9)
                assertEquals("highest centre 1/$denom", 20000.0, bands.centers.last(), 1e-9)
            }
            for (i in 0 until bands.size - 1) {
                assertTrue(bands.centers[i] < bands.centers[i + 1])
                assertEquals(bands.upper[i].toFloat(), bands.lower[i + 1].toFloat(), 1e-3f)
            }
            for (i in bands.centers.indices) {
                assertTrue(bands.lower[i] < bands.centers[i])
                assertTrue(bands.centers[i] < bands.upper[i])
            }
        }
        val third = OctaveBands.forDenominator(3)
        assertTrue(third.centers.any { abs(it - 1000.0) < 1e-9 })
        val one = OctaveBands.forDenominator(1)
        assertEquals(31.5, one.centers.first(), 1e-9)
        assertEquals(16000.0, one.centers.last(), 1e-9)
    }

    private fun sine(freq: Double, seconds: Double, fs: Int = 48000): FloatArray {
        val n = (seconds * fs).toInt()
        return FloatArray(n) { sin(2.0 * PI * freq * it / fs).toFloat() }
    }

    @Test
    fun oneKhzFullScaleToneReadsZeroDbfsInOneThirdOctave() {
        val core = RtaCore(48000, 3, 125)
        val samples = sine(1000.0, 2.0)
        var last: BandFrame? = null
        var pos = 0
        val block = 960
        while (pos < samples.size) {
            val end = minOf(pos + block, samples.size)
            val frame = core.feed(samples.copyOfRange(pos, end), pos.toLong() * 1000L / 48000L)
            if (frame != null) last = frame
            pos = end
        }
        val frame = requireNotNull(last)
        val idx1k = frame.centerFreqs.indexOfFirst { abs(it - 1000.0) < 1e-6 }
        assertTrue(idx1k >= 0)
        assertEquals(0.0, frame.levelsDbfs[idx1k].toDouble(), 0.12)
        assertEquals(0.0, frame.overallDbfs.toDouble(), 0.15)
        for (i in frame.centerFreqs.indices) {
            if (i == idx1k) continue
            val f = frame.centerFreqs[i]
            // One third octave away: at least 20 dB below the tone.
            if (f < 700.0 || f > 1400.0) {
                assertTrue(
                    "band $f should be far below tone, was ${frame.levelsDbfs[i]}",
                    frame.levelsDbfs[i] < -25f
                )
            }
        }
        assertTrue(core.waterfall.rowCount() > 10)
    }

    @Test
    fun oneTwentyFourthOctaveLongFftWorks() {
        val core = RtaCore(48000, 24, 125)
        val samples = sine(1000.0, 3.2)
        var last: BandFrame? = null
        var pos = 0
        while (pos < samples.size) {
            val end = minOf(pos + 4800, samples.size)
            val f = core.feed(samples.copyOfRange(pos, end), (pos.toLong() * 1000L / 48000L))
            if (f != null) last = f
            pos = end
        }
        val frame = requireNotNull(last)
        assertEquals(24, frame.octaveDenominator)
        assertEquals(241, frame.centerFreqs.size)
        val idx = frame.centerFreqs.indexOfFirst { abs(it - 1000.0) < 1e-6 }
        assertTrue(idx >= 0)
        assertEquals(0.0, frame.levelsDbfs[idx].toDouble(), 0.25)
    }

    @Test
    fun silenceHitsFloorAndOctaveSwitchResetsWaterfall() {
        val core = RtaCore(48000, 3, 125)
        val silence = FloatArray(48000)
        var last: BandFrame? = null
        var pos = 0
        while (pos < silence.size) {
            val end = minOf(pos + 960, silence.size)
            last = core.feed(silence.copyOfRange(pos, end), pos.toLong()) ?: last
            pos = end
        }
        val frame = requireNotNull(last)
        assertTrue(frame.levelsDbfs.all { it <= -149.9f })
        assertEquals(-150.0, frame.overallDbfs.toDouble(), 0.01)
        assertTrue(core.waterfall.rowCount() > 0)
        core.setOctave(6)
        assertEquals(6, core.octaveDenominator)
        assertTrue(core.waterfall.rowCount() == 0)
        assertEquals(6, core.waterfall.octaveDenominator)
    }

    @Test
    fun speedTradeoffMapsFftSizesAndSwitchesCleanlyAtRuntime() {
        // Auto mapping is preserved for existing behaviour.
        assertEquals(32768, RtaCore.fftSizeFor(1, SpeedTradeoff.AUTO))
        assertEquals(32768, RtaCore.fftSizeFor(3, SpeedTradeoff.AUTO))
        assertEquals(65536, RtaCore.fftSizeFor(6, SpeedTradeoff.AUTO))
        assertEquals(65536, RtaCore.fftSizeFor(12, SpeedTradeoff.AUTO))
        assertEquals(131072, RtaCore.fftSizeFor(24, SpeedTradeoff.AUTO))
        // Fixed tradeoff overrides the octave mapping.
        for (d in intArrayOf(1, 3, 6, 12, 24)) {
            assertEquals(131072, RtaCore.fftSizeFor(d, SpeedTradeoff.FINE_20))
            assertEquals(65536, RtaCore.fftSizeFor(d, SpeedTradeoff.BALANCED_40))
            assertEquals(32768, RtaCore.fftSizeFor(d, SpeedTradeoff.FAST_80))
        }

        val core = RtaCore(48000, 24, 125, 0, SpeedTradeoff.FAST_80)
        assertEquals(32768, core.fftSize)
        assertEquals(4096, core.hopSize)

        // Feed 2 s of white noise: FAST_80 must already produce frames and waterfall rows.
        val rnd = Random(31)
        val block = FloatArray(960) { rnd.nextFloat() * 0.2f - 0.1f }
        var produced = 0
        for (i in 0 until 100) {
            if (core.feed(block, i * 20L) != null) produced++
        }
        assertTrue("FAST_80 should produce frames after ~1.5 s of samples, got $produced", produced > 0)
        assertTrue(core.waterfall.rowCount() > 0)

        // Switching to the fine window clears the mixed-length history and changes hop.
        core.setSpeedTradeoff(SpeedTradeoff.FINE_20)
        assertEquals(131072, core.fftSize)
        assertEquals(16384, core.hopSize)
        assertEquals(0, core.waterfall.rowCount())
        assertEquals(SpeedTradeoff.FINE_20, core.speedTradeoff)

        // A fixed tradeoff survives an octave change; AUTO returns to per-octave sizes.
        core.setOctave(3)
        assertEquals(131072, core.fftSize)
        core.setSpeedTradeoff(SpeedTradeoff.AUTO)
        assertEquals(32768, core.fftSize)
        assertEquals(0, core.waterfall.rowCount())
        core.setOctave(6)
        assertEquals(65536, core.fftSize)
    }

    @Test
    fun whiteNoiseBandLevelsAreFiniteAndOverallMatchesBandSumTrend() {
        val core = RtaCore(48000, 3, 500)
        val rnd = Random(19)
        val rms = 0.1
        val samples = FloatArray(96000) { ((rnd.nextGaussian() * rms).toFloat()) }
        var last: BandFrame? = null
        var pos = 0
        while (pos < samples.size) {
            val end = minOf(pos + 960, samples.size)
            val f = core.feed(samples.copyOfRange(pos, end), pos.toLong() * 1000L / 48000L)
            if (f != null) last = f
            pos = end
        }
        val frame = requireNotNull(last)
        val expectedOverall = 20.0 * log10(rms / 0.7071067811865476)
        assertEquals(expectedOverall, frame.overallDbfs.toDouble(), 1.5)
        assertTrue(frame.levelsDbfs.all { it.isFinite() && it > -120f })
        // Summing the third-octave band powers should be close to the broadband level.
        val sumPower = frame.levelsDbfs.sumOf { 10.0.pow(it.toDouble() / 10.0) }
        val summedDb = 10.0 * log10(sumPower)
        assertEquals(frame.overallDbfs.toDouble(), summedDb, 3.0)
    }

    private fun feedAmp(core: RtaCore, amp: Float, seconds: Double, freq: Double = 1000.0): BandFrame? {
        val samples = sine(freq, seconds)
        var last: BandFrame? = null
        var pos = 0
        while (pos < samples.size) {
            val end = minOf(pos + 480, samples.size)
            val chunk = FloatArray(end - pos) { samples[pos + it] * amp }
            core.feed(chunk, pos.toLong() * 1000L / 48000L)?.let { last = it }
            pos = end
        }
        return last
    }

    @Test
    fun peakHoldLatchesMaximumWhileWaterfallKeepsAveragedHistory() {
        val core = RtaCore(48000, 3, 125, 0, SpeedTradeoff.AUTO, AverageMode.OFF, 2000, true)
        val loud = requireNotNull(feedAmp(core, 0.5f, 1.0))
        val idx = loud.centerFreqs.indexOfFirst { abs(it - 1000.0) < 1e-6 }
        assertTrue(idx >= 0)
        assertEquals(-6.02, loud.levelsDbfs[idx].toDouble(), 0.2)

        // 6 dB quieter input: the displayed trace stays latched at the loud reading.
        val held = requireNotNull(feedAmp(core, 0.25f, 1.0))
        assertEquals(loud.levelsDbfs[idx], held.levelsDbfs[idx], 0.05f)
        assertEquals(loud.overallDbfs, held.overallDbfs, 0.05f)

        // Waterfall history is recorded from the averaged (non peak-held) trace.
        val wfLast = core.waterfall.snapshot().last()
        assertEquals(-12.04, wfLast.levelsDbfs[idx].toDouble(), 0.25)

        // Turning peak hold off releases the latch immediately on the next frame.
        core.setPeakHold(false)
        val released = requireNotNull(feedAmp(core, 0.25f, 0.4))
        assertEquals(-12.04, released.levelsDbfs[idx].toDouble(), 0.25)
        assertEquals(-12.04, released.overallDbfs.toDouble(), 0.3)
    }

    @Test
    fun exponentialSlowTauLagsA6DbStepWhileOffModeFollowsImmediately() {
        val exp = RtaCore(48000, 3, 3000, 0, SpeedTradeoff.AUTO, AverageMode.EXPONENTIAL)
        val off = RtaCore(48000, 3, 3000, 0, SpeedTradeoff.AUTO, AverageMode.OFF)
        for (core in listOf(exp, off)) feedAmp(core, 0.5f, 1.5)

        val expAfter = requireNotNull(feedAmp(exp, 0.25f, 1.0))
        val offAfter = requireNotNull(feedAmp(off, 0.25f, 1.0))
        val idx = offAfter.centerFreqs.indexOfFirst { abs(it - 1000.0) < 1e-6 }

        assertEquals(-12.04, offAfter.levelsDbfs[idx].toDouble(), 0.3)
        // tau = 3 s, 1 s after the step: only ~1 dB of the 6 dB drop has happened.
        assertEquals(-7.06, expAfter.levelsDbfs[idx].toDouble(), 0.6)
        assertTrue(expAfter.levelsDbfs[idx] > offAfter.levelsDbfs[idx] + 3.5f)

        // The running state is kept when only tau changes, and reset by a mode change.
        exp.setSmoothing(125)
        assertEquals(125, exp.smoothingMs)
        exp.setAverageMode(AverageMode.OFF)
        assertEquals(AverageMode.OFF, exp.averageMode)
        val instant = requireNotNull(feedAmp(exp, 0.25f, 0.5))
        assertEquals(-12.04, instant.levelsDbfs[idx].toDouble(), 0.3)
    }

    @Test
    fun linearAverageUsesTimeWindowOfFrames() {
        val linear = RtaCore(48000, 3, 125, 0, SpeedTradeoff.AUTO, AverageMode.LINEAR, 2000, false)
        assertEquals(AverageMode.LINEAR, linear.averageMode)
        assertEquals(2000, linear.linearWindowMs)
        // 1/3 octave AUTO uses a 32768-point FFT -> 85.3 ms/frame; a 2 s window is ~23 frames.
        val frames = (2000.0 / linear.frameIntervalMs).toInt()
        assertTrue("expected about 23 frames, got $frames", frames in 22..24)

        val loud = requireNotNull(feedAmp(linear, 0.5f, 1.5))
        val idx = loud.centerFreqs.indexOfFirst { abs(it - 1000.0) < 1e-6 }
        assertEquals(-6.02, loud.levelsDbfs[idx].toDouble(), 0.3)

        // 0.4 s of a 6 dB quieter tone only fills a few frames of the 2 s window,
        // so the equal-weight mean stays close to the loud level.
        val lagging = requireNotNull(feedAmp(linear, 0.25f, 0.4))
        assertTrue("linear mean should still be near the loud level, got ${lagging.levelsDbfs[idx]}",
            lagging.levelsDbfs[idx] > -11.5f)

        // A shorter window (0.5 s) resets and settles on the new steady level.
        linear.setLinearWindowMs(500)
        assertEquals(500, linear.linearWindowMs)
        val settled = requireNotNull(feedAmp(linear, 0.5f, 2.0))
        assertEquals(-6.02, settled.levelsDbfs[idx].toDouble(), 0.3)
    }
}

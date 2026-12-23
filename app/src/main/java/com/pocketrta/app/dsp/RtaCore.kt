package com.pocketrta.app.dsp

import com.pocketrta.app.data.AverageConfig
import com.pocketrta.app.data.AverageMode
import com.pocketrta.app.data.SpeedTradeoff
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** One analysed frame: averaged band levels in dBFS (sine-referenced full scale). */
data class BandFrame(
    val channel: Int,
    val levelsDbfs: FloatArray,
    val centerFreqs: DoubleArray,
    val overallDbfs: Float,
    val octaveDenominator: Int,
    val smoothingMs: Int,
    val timestampMs: Long
)

/**
 * Pure JVM RTA core for one channel: FFT -> fractional-octave band integration ->
 * power-domain temporal averaging (off / exponential / linear) + optional peak hold
 * -> waterfall history (recorded from the averaged trace, never peak-held). No
 * Android dependencies, so it can be unit-tested on the desktop JVM.
 */
class RtaCore(
    val sampleRate: Int,
    initialOctave: Int = 3,
    initialSmoothingMs: Int = 1000,
    val channel: Int = 0,
    initialSpeedTradeoff: SpeedTradeoff = SpeedTradeoff.AUTO,
    initialAverageMode: AverageMode = AverageMode.EXPONENTIAL,
    initialLinearWindowMs: Int = 2000,
    initialPeakHold: Boolean = false
) {
    companion object {
        private const val MAX_FFT = 131072
        private const val F_MIN = 20.0
        private const val F_MAX = 20000.0
        const val DB_FLOOR = -150f

        /**
         * FFT length for a fractional-octave resolution and speed tradeoff.
         * AUTO keeps the original per-octave mapping; 20/40/80 Hz fix the window
         * at 131072 / 65536 / 32768 points (more precise/slower -> faster/coarser).
         */
        fun fftSizeFor(denominator: Int, tradeoff: SpeedTradeoff = SpeedTradeoff.AUTO): Int {
            tradeoff.fixedFftSize?.let { return it }
            return when (denominator) {
                1, 3 -> 32768
                6, 12 -> 65536
                24 -> 131072
                else -> 32768
            }
        }
    }

    private class Plan(val denominator: Int, val sampleRate: Int, val tradeoff: SpeedTradeoff) {
        val bands = OctaveBands.forDenominator(denominator)
        val fftSize: Int = fftSizeFor(denominator, tradeoff)
        val hop: Int = fftSize / 8
        val fft: FftPlan = FftPlan.of(fftSize)
        val window = FloatArray(fftSize)
        val windowEnergy: Float
        val binLow = IntArray(bands.size)
        val binHigh = IntArray(bands.size)
        val prefix = FloatArray(fftSize / 2 + 2)
        val re = FloatArray(fftSize)
        val im = FloatArray(fftSize)

        init {
            var energy = 0.0
            for (i in 0 until fftSize) {
                val w = (0.5 - 0.5 * cos(2.0 * PI * i / fftSize)).toFloat()
                window[i] = w
                energy += w.toDouble() * w.toDouble()
            }
            windowEnergy = energy.toFloat()
            val binsPerHz = fftSize.toDouble() / sampleRate
            val maxBin = fftSize / 2 - 1
            for (b in 0 until bands.size) {
                var lo = kotlin.math.ceil(bands.lower[b] * binsPerHz).toInt()
                var hi = kotlin.math.floor(bands.upper[b] * binsPerHz).toInt()
                lo = lo.coerceIn(1, maxBin)
                hi = hi.coerceIn(1, maxBin)
                if (hi < lo) {
                    val nearest = ((bands.centers[b] * binsPerHz).toInt()).coerceIn(1, maxBin)
                    lo = nearest
                    hi = nearest
                }
                binLow[b] = lo
                binHigh[b] = hi
            }
        }
    }

    private val lock = Any()
    private var plan = Plan(initialOctave, sampleRate, initialSpeedTradeoff)
    private val ring = FloatArray(MAX_FFT)
    private var writePos = 0
    private var filled = 0
    private var sinceFrame = 0
    private val bandAverager = FrameAverager()
    private val overallAverager = FrameAverager()
    private var avgBandPower = FloatArray(0)
    private val rawOverallVec = FloatArray(1)
    private val avgOverallVec = FloatArray(1)
    private var peakBandPower: FloatArray? = null
    private var peakOverallPower = 0f

    private var bandPowers = FloatArray(0)
    private var bandPrefix = FloatArray(0)

    var octaveDenominator: Int = initialOctave
        private set
    var smoothingMs: Int = initialSmoothingMs
        private set
    var speedTradeoff: SpeedTradeoff = initialSpeedTradeoff
        private set
    var averageMode: AverageMode = initialAverageMode
        private set
    var linearWindowMs: Int = initialLinearWindowMs.coerceIn(
        AverageConfig.MIN_LINEAR_MS, AverageConfig.MAX_LINEAR_MS
    )
        private set
    var peakHold: Boolean = initialPeakHold
        private set

    /** Current FFT length in samples. */
    val fftSize: Int get() = plan.fftSize
    /** Current hop (samples between analysed frames). */
    val hopSize: Int get() = plan.hop
    /** Current frame interval in milliseconds for UI / display purposes. */
    val frameIntervalMs: Double get() = plan.hop * 1000.0 / sampleRate

    val waterfall = WaterfallBuffer(120_000L)

    init {
        require(sampleRate > 0)
        require(OctaveBands.isSupported(initialOctave))
        waterfall.clear(octaveDenominator)
        rebuildAveragers()
    }

    fun setOctave(denominator: Int) {
        if (!OctaveBands.isSupported(denominator)) return
        synchronized(lock) {
            if (denominator == octaveDenominator) return
            octaveDenominator = denominator
            plan = Plan(denominator, sampleRate, speedTradeoff)
            resetStreamLocked(clearWaterfall = true)
            rebuildAveragers()
        }
    }

    /**
     * Change the FFT window / speed tradeoff while running. The analysis plan is
     * rebuilt and the stream + waterfall restart so mixed window lengths never
     * appear in one history.
     */
    fun setSpeedTradeoff(tradeoff: SpeedTradeoff) {
        synchronized(lock) {
            if (tradeoff == speedTradeoff) return
            speedTradeoff = tradeoff
            plan = Plan(octaveDenominator, sampleRate, tradeoff)
            resetStreamLocked(clearWaterfall = true)
            rebuildAveragers()
        }
    }

    /** Exponential time constant (ms); used when [averageMode] is EXPONENTIAL. Keeps running state. */
    fun setSmoothing(ms: Int) {
        synchronized(lock) {
            val v = ms.coerceIn(10, 10000)
            if (v == smoothingMs) return
            smoothingMs = v
            rebuildAveragers()
        }
    }

    /** Off / exponential / linear averaging. Changing mode restarts the average and peak hold. */
    fun setAverageMode(mode: AverageMode) {
        synchronized(lock) {
            if (mode == averageMode) return
            averageMode = mode
            clearPeakLocked()
            rebuildAveragers()
        }
    }

    /** Linear averaging time window (ms). Changing it restarts the window and peak hold. */
    fun setLinearWindowMs(ms: Int) {
        synchronized(lock) {
            val v = ms.coerceIn(AverageConfig.MIN_LINEAR_MS, AverageConfig.MAX_LINEAR_MS)
            if (v == linearWindowMs) return
            linearWindowMs = v
            clearPeakLocked()
            rebuildAveragers()
        }
    }

    /** Independent peak hold: latches the maximum averaged power per band/overall. */
    fun setPeakHold(enabled: Boolean) {
        synchronized(lock) {
            if (enabled == peakHold) return
            peakHold = enabled
            clearPeakLocked()
        }
    }

    /** Clears filter state (e.g. after an audio pause) but keeps waterfall history by default. */
    fun resetStream(clearWaterfall: Boolean = false) {
        synchronized(lock) {
            resetStreamLocked(clearWaterfall)
        }
    }

    private fun rebuildAveragers() {
        val dt = plan.hop.toDouble() / sampleRate
        bandAverager.configure(averageMode, smoothingMs, linearWindowMs, dt, plan.bands.size)
        overallAverager.configure(averageMode, smoothingMs, linearWindowMs, dt, 1)
    }

    private fun clearPeakLocked() {
        peakBandPower = null
        peakOverallPower = 0f
    }

    private fun resetStreamLocked(clearWaterfall: Boolean) {
        writePos = 0
        filled = 0
        sinceFrame = 0
        bandAverager.reset()
        overallAverager.reset()
        clearPeakLocked()
        if (clearWaterfall) waterfall.clear(octaveDenominator)
    }

    /**
     * Feed mono PCM samples in [-1, 1]. Returns the most recent analysed frame
     * produced by this block, or null when the FFT hop has not been reached yet.
     */
    fun feed(block: FloatArray, timestampMs: Long): BandFrame? {
        synchronized(lock) {
            val p = plan
            var lastFrame: BandFrame? = null
            for (s in block) {
                ring[writePos] = s
                writePos = (writePos + 1) and (p.fftSize - 1)
                if (filled < p.fftSize) filled++
                sinceFrame++
                if (sinceFrame >= p.hop) {
                    sinceFrame = 0
                    if (filled >= p.fftSize) {
                        lastFrame = processFrameLocked(timestampMs, p)
                    }
                }
            }
            return lastFrame
        }
    }

    private fun processFrameLocked(timestampMs: Long, p: Plan): BandFrame {
        val n = p.fftSize
        val centerFreqs = p.bands.centers
        val nb = centerFreqs.size
        if (bandPowers.size != nb) {
            bandPowers = FloatArray(nb)
            bandPrefix = FloatArray(nb + 1)
        }
        // Copy the latest N samples in chronological order and apply the Hann window.
        val mask = n - 1
        var idx = writePos
        for (i in 0 until n) {
            p.re[i] = ring[(idx + i) and mask] * p.window[i]
            p.im[i] = 0f
        }
        p.fft.transform(p.re, p.im)

        val half = n / 2
        val norm = 1.0 / (n.toDouble() * p.windowEnergy)
        val prefix = p.prefix
        prefix[0] = 0f
        var acc = 0.0
        for (k in 0..half) {
            val re = p.re[k].toDouble()
            val im = p.im[k].toDouble()
            val mag2 = re * re + im * im
            val power = if (k == 0 || k == half) mag2 * norm else 2.0 * mag2 * norm
            acc += power
            prefix[k + 1] = acc.toFloat()
        }
        // prefix[k] now equals sum of one-sided power for bins 0..k-1.

        val rawBand = bandPowers
        for (b in 0 until nb) {
            val lo = p.binLow[b]
            val hi = p.binHigh[b]
            rawBand[b] = (prefix[hi + 1] - prefix[lo]).coerceAtLeast(0f)
        }

        // Overall level over the 20 Hz - 20 kHz analysis span.
        val kLo = kotlin.math.ceil(F_MIN * n / sampleRate).toInt().coerceIn(1, half - 1)
        val kHi = kotlin.math.floor(min(F_MAX, sampleRate * 0.499) * n / sampleRate).toInt().coerceIn(kLo, half - 1)
        val rawOverall = (prefix[kHi + 1] - prefix[kLo]).coerceAtLeast(0f)

        // Temporal averaging in the power domain (off / exponential / linear).
        if (avgBandPower.size != nb) avgBandPower = FloatArray(nb)
        bandAverager.process(rawBand, avgBandPower)
        rawOverallVec[0] = rawOverall
        overallAverager.process(rawOverallVec, avgOverallVec)
        val avgOverall = avgOverallVec[0]

        // Peak hold latches the maximum averaged power; it never feeds the waterfall.
        var pk = peakBandPower
        if (peakHold) {
            if (pk == null || pk.size != nb) {
                pk = avgBandPower.copyOf()
                peakBandPower = pk
                peakOverallPower = avgOverall
            } else {
                for (b in 0 until nb) if (avgBandPower[b] > pk[b]) pk[b] = avgBandPower[b]
                if (avgOverall > peakOverallPower) peakOverallPower = avgOverall
            }
        } else if (pk != null) {
            clearPeakLocked()
            pk = null
        }

        val out = FloatArray(nb)
        if (pk == null) {
            for (b in 0 until nb) out[b] = powerToDbfs(avgBandPower[b])
            waterfall.add(timestampMs, p.denominator, out)
        } else {
            val wf = FloatArray(nb)
            for (b in 0 until nb) {
                wf[b] = powerToDbfs(avgBandPower[b])
                out[b] = powerToDbfs(pk[b])
            }
            waterfall.add(timestampMs, p.denominator, wf)
        }
        val overall = powerToDbfs(if (pk != null) peakOverallPower else avgOverall)

        return BandFrame(
            channel = channel,
            levelsDbfs = out,
            centerFreqs = centerFreqs,
            overallDbfs = overall,
            octaveDenominator = p.denominator,
            smoothingMs = smoothingMs,
            timestampMs = timestampMs
        )
    }

    private fun powerToDbfs(power: Float): Float {
        if (power <= 0f) return DB_FLOOR
        return (10.0 * log10(2.0 * max(power, 1e-18f))).toFloat().coerceAtLeast(DB_FLOOR)
    }
}

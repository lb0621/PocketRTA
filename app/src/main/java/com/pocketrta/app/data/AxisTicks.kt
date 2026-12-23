package com.pocketrta.app.data

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.round

/** One frequency tick on the chart / waterfall axis. */
data class FreqTick(
    val freq: Double,
    /** Coarse TrueRTA-style decade line: 100 Hz, 1 kHz, 10 kHz. */
    val major: Boolean,
    val labeled: Boolean
)

/**
 * Frequency grid and label selection.
 *
 * Log scale draws a coarse true-log grid: decades 100 Hz / 1 kHz / 10 kHz are
 * emphasized, with 2..9 multiples per decade between them. When zoomed in the
 * mantissa step gets finer so the grid never collapses to two lonely lines.
 * Linear scale uses a 1 / 2 / 2.5 / 5 nice step.
 */
object AxisTicks {
    private const val EPS = 1e-9

    fun frequencyTicks(
        axis: AxisConfig,
        viewMinFreq: Double,
        viewMaxFreq: Double,
        minLabelGapFrac: Double = 0.09
    ): List<FreqTick> {
        val lo = max(axis.freqMinHz, viewMinFreq).coerceAtLeast(AxisConfig.HARD_MIN_FREQ)
        val hi = viewMaxFreq.coerceAtMost(axis.freqMaxHz).coerceAtMost(AxisConfig.HARD_MAX_FREQ)
        if (hi <= lo) return emptyList()
        val raw = if (axis.freqScale == FreqScale.LOG) logTicks(lo, hi) else linearTicks(lo, hi)
        return chooseLabels(raw, axis.freqScale, lo, hi, minLabelGapFrac)
    }

    private fun logTicks(lo: Double, hi: Double): List<FreqTick> {
        val decades = log10(hi / lo)
        val step = when {
            decades >= 1.4 -> 1.0
            decades >= 0.65 -> 0.5
            decades >= 0.30 -> 0.25
            decades >= 0.12 -> 0.10
            else -> 0.05
        }
        val perDecade = round(9.0 / step).toInt()
        val kStart = floor(log10(lo)).toInt() - 1
        val kEnd = ceil(log10(hi)).toInt() + 1
        val out = ArrayList<FreqTick>()
        for (k in kStart..kEnd) {
            val base = 10.0.pow(k)
            for (i in 0 until perDecade) {
                val mantissa = 1.0 + i * step
                val freq = clean(base * mantissa)
                if (freq < lo * (1 - 1e-7) || freq > hi * (1 + 1e-7)) continue
                val major = abs(mantissa - 1.0) < 1e-7 && freq >= 100.0 - 1e-6 && freq <= 10000.0 + 1e-6
                out.add(FreqTick(freq, major, false))
            }
        }
        out.sortBy { it.freq }
        return out
    }

    private fun linearTicks(lo: Double, hi: Double): List<FreqTick> {
        val span = hi - lo
        val rawStep = span / 8.0
        if (rawStep <= 0.0 || !rawStep.isFinite()) return emptyList()
        val exp = floor(log10(rawStep)).toInt()
        val base = 10.0.pow(exp)
        val ratio = rawStep / base
        val nice = when {
            ratio <= 1.0 -> 1.0
            ratio <= 2.0 -> 2.0
            ratio <= 2.5 -> 2.5
            ratio <= 5.0 -> 5.0
            else -> 10.0
        }
        val step = nice * base
        val startIdx = ceil((lo - step * 1e-9) / step).toInt()
        val endIdx = floor((hi + step * 1e-9) / step).toInt()
        val out = ArrayList<FreqTick>()
        for (i in startIdx..endIdx) {
            val freq = clean(i * step)
            if (freq < lo - step * 1e-7 || freq > hi + step * 1e-7) continue
            val major = isCoarseDecade(freq)
            out.add(FreqTick(freq, major, false))
        }
        return out
    }

    private fun chooseLabels(
        raw: List<FreqTick>,
        scale: FreqScale,
        lo: Double,
        hi: Double,
        minGapFrac: Double
    ): List<FreqTick> {
        if (raw.isEmpty()) return raw
        val a = FreqAxisMath.norm(lo, scale)
        val b = FreqAxisMath.norm(hi, scale)
        val span = b - a
        if (span <= 0.0) return raw.map { it.copy(labeled = true) }
        val fracOf = { f: Double -> (FreqAxisMath.norm(f, scale) - a) / span }
        val placed = ArrayList<Double>()
        val labeled = HashSet<Double>()

        fun gapOk(f: Double): Boolean {
            val x = fracOf(f)
            if (x < -1e-6 || x > 1 + 1e-6) return false
            return placed.all { abs(x - it) >= minGapFrac - 1e-9 }
        }
        fun place(f: Double) {
            if (f in labeled) return
            if (!gapOk(f)) return
            labeled.add(f)
            placed.add(fracOf(f))
        }

        // 1) Major decade lines are protected: 100 Hz, 1 kHz, 10 kHz.
        raw.filter { it.major }.forEach { place(it.freq) }

        // 2) Preferred log labels: 5-multiples, then range edges and 2-multiples.
        val preferred = raw.filter { !it.major }
            .sortedWith(compareBy<FreqTick> { priority(it.freq) }.thenBy { fracOf(it.freq) })
        preferred.forEach { place(it.freq) }

        // 3) Fill remaining space left-to-right with whatever else fits (zoomed views).
        val rest = raw.filter { !it.major && it.freq !in labeled }.sortedBy { fracOf(it.freq) }
        rest.forEach { place(it.freq) }

        return raw.map { it.copy(labeled = it.freq in labeled) }
    }

    private fun priority(freq: Double): Int {
        if (isCoarseDecade(freq)) return 0
        if (freq <= 20.0 + 1e-6 || freq >= 20000.0 - 1e-6) return 1
        val mantissa = leadingMantissa(freq)
        return when {
            abs(mantissa - 5.0) < 1e-4 -> 2
            abs(mantissa - 2.0) < 1e-4 -> 3
            else -> 4
        }
    }

    private fun leadingMantissa(freq: Double): Double {
        var m = freq
        while (m >= 10.0 - 1e-9) m /= 10.0
        while (m < 1.0 - 1e-9) m *= 10.0
        return m
    }

    private fun isCoarseDecade(freq: Double): Boolean =
        abs(freq - 100.0) < 0.05 || abs(freq - 1000.0) < 0.5 || abs(freq - 10000.0) < 5.0

    private fun clean(v: Double): Double {
        if (!v.isFinite()) return v
        val r = round(v)
        val tol = max(1e-7, abs(v) * 1e-9)
        return if (abs(v - r) < tol) r else v
    }
}

package com.pocketrta.app.ui

import com.pocketrta.app.data.AxisConfig
import com.pocketrta.app.data.FreqAxisMath
import com.pocketrta.app.dsp.WaterfallBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * One depth slice of the pseudo-3D waterfall, already averaged and smoothed.
 * [ageFrac] is 0 at the newest (front) slice and 1 at the oldest (back) slice.
 */
data class WaterfallSlice(
    val ageFrac: Float,
    val timeMs: Long,
    val levelsDbfs: FloatArray
)

/**
 * Pure aggregation / smoothing / frequency resampling for the waterfall.
 * Kept free of Android types so it can be unit tested on the desktop JVM.
 */
object WaterfallMath {
    const val MAX_SLICES = 56
    const val GRID_COLS = 64
    private const val DB_FLOOR = -150f

    fun normalizeSmoothRows(rows: Int): Int = when {
        rows <= 1 -> 1
        rows <= 3 -> 3
        rows <= 5 -> 5
        else -> 7
    }

    /**
     * Turn raw waterfall rows (chronological) into at most [maxSlices] drawing
     * slices within the last [spanMs]. More rows than slices are averaged in the
     * power domain; [smoothRows] applies a symmetric power-domain moving average
     * across neighbouring slices so 3D ridges stay readable instead of spiky.
     *
     * Returned slices are ordered oldest first (painter's order: back to front).
     */
    fun buildSlices(
        rows: List<WaterfallBuffer.Row>,
        spanMs: Long,
        maxSlices: Int = MAX_SLICES,
        smoothRows: Int = 5
    ): List<WaterfallSlice> {
        if (rows.isEmpty() || spanMs <= 0L) return emptyList()
        val latest = rows.last().timeMs
        val cutoff = latest - spanMs
        val inRange = rows.filter { it.timeMs in cutoff..latest }
        if (inRange.isEmpty()) return emptyList()
        val bands = inRange.minOf { it.levelsDbfs.size }
        if (bands <= 0) return emptyList()

        val n = inRange.size
        val groups = min(maxSlices.coerceAtLeast(1), n)
        val raw = Array(groups) { FloatArray(bands) }
        val times = LongArray(groups)
        for (g in 0 until groups) {
            val start = ((g.toLong() * n) / groups).toInt().coerceIn(0, n - 1)
            val end = (((g + 1).toLong() * n) / groups).toInt().coerceIn(start + 1, n)
            val count = end - start
            val acc = raw[g]
            for (r in start until end) {
                val lv = inRange[r].levelsDbfs
                for (b in 0 until bands) acc[b] += dbToPower(lv[b])
            }
            for (b in 0 until bands) acc[b] /= count
            times[g] = inRange[end - 1].timeMs
        }

        val radius = (normalizeSmoothRows(smoothRows) - 1) / 2
        val out = ArrayList<WaterfallSlice>(groups)
        for (g in 0 until groups) {
            val lo = max(0, g - radius)
            val hi = min(groups - 1, g + radius)
            val cnt = hi - lo + 1
            val levels = FloatArray(bands)
            for (b in 0 until bands) {
                var p = 0f
                for (k in lo..hi) p += raw[k][b]
                levels[b] = powerToDb(p / cnt)
            }
            val age = ((latest - times[g]).toFloat() / spanMs.toFloat()).coerceIn(0f, 1f)
            out.add(WaterfallSlice(age, times[g], levels))
        }
        return out
    }

    /**
     * Resample band levels onto [cols] equally spaced horizontal positions from
     * [AxisConfig.freqMinHz] to [AxisConfig.freqMaxHz] under the axis scale.
     * Linear interpolation happens in the same normalized coordinate as drawing,
     * so resampled points are evenly spaced on screen for both log and linear axes.
     */
    fun resample(
        levelsDbfs: FloatArray,
        centers: DoubleArray,
        axis: AxisConfig,
        cols: Int = GRID_COLS
    ): FloatArray {
        val c = cols.coerceAtLeast(2)
        val n = min(levelsDbfs.size, centers.size)
        if (n == 0) return FloatArray(c) { DB_FLOOR }
        val scale = axis.freqScale
        val a = FreqAxisMath.norm(axis.freqMinHz, scale)
        val b = FreqAxisMath.norm(axis.freqMaxHz, scale)
        val us = DoubleArray(n) { FreqAxisMath.norm(centers[it], scale) }
        val out = FloatArray(c)
        var j = 0
        for (k in 0 until c) {
            val target = a + (b - a) * k / (c - 1)
            out[k] = when {
                target <= us[0] -> levelsDbfs[0]
                target >= us[n - 1] -> levelsDbfs[n - 1]
                else -> {
                    while (j < n - 2 && us[j + 1] < target) j++
                    val u0 = us[j]
                    val u1 = us[j + 1]
                    val t = if (u1 > u0) ((target - u0) / (u1 - u0)).toFloat().coerceIn(0f, 1f) else 0f
                    levelsDbfs[j] + (levelsDbfs[j + 1] - levelsDbfs[j]) * t
                }
            }
        }
        return out
    }

    /** 0..1 position of [rawDb] between the axis relative dB bounds (offset cancels). */
    fun normLevel(rawDb: Float, axis: AxisConfig): Float {
        val span = axis.dbMax - axis.dbMin
        if (span <= 0f) return 0f
        return ((rawDb - axis.dbMin) / span).coerceIn(0f, 1f)
    }

    /**
     * Colour-only stretch of [normLevel]: the lower part of the amplitude window
     * gets more of the colour ramp so quiet rooms (most bands in the bottom third
     * of the axis) still show clearly different colours. Heights remain linear.
     */
    fun colorNorm(norm: Float): Float = norm.coerceIn(0f, 1f).pow(0.72f)

    private val COLOR_STOPS = floatArrayOf(0f, 0.12f, 0.26f, 0.40f, 0.52f, 0.64f, 0.75f, 0.86f, 1f)
    // Vivid blue -> azure -> cyan -> green -> lime -> yellow -> orange -> red.
    // Every stop is bright enough to stay readable on the dark plot background.
    private val COLOR_RGB = intArrayOf(
        0x2A55C8, 0x2E6BFF, 0x12A8FF, 0x00DCDA, 0x2BEC8A,
        0xB8F23C, 0xFFE53B, 0xFF9F2E, 0xFF3D57
    )

    private fun buildColor(t: Float): Int {
        var seg = 0
        while (seg < COLOR_STOPS.size - 2 && t > COLOR_STOPS[seg + 1]) seg++
        val f = ((t - COLOR_STOPS[seg]) / (COLOR_STOPS[seg + 1] - COLOR_STOPS[seg])).coerceIn(0f, 1f)
        val c0 = COLOR_RGB[seg]
        val c1 = COLOR_RGB[seg + 1]
        val r = (((c0 shr 16) and 0xFF) * (1 - f) + ((c1 shr 16) and 0xFF) * f).roundToInt()
        val g = (((c0 shr 8) and 0xFF) * (1 - f) + ((c1 shr 8) and 0xFF) * f).roundToInt()
        val b = ((c0 and 0xFF) * (1 - f) + (c1 and 0xFF) * f).roundToInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private val colorLut = IntArray(256) { buildColor(it / 255f) }

    /** ARGB colour of the high-contrast waterfall ramp at position [t] (0..1). */
    fun colorAt(t: Float): Int = colorLut[(t.coerceIn(0f, 1f) * 255f).roundToInt()]

    /** Relative luminance (0..1, Rec.709 weights) of an ARGB colour. */
    fun luminance(argb: Int): Float {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f
    }

    private fun dbToPower(db: Float): Float {
        if (!db.isFinite()) return 0f
        return 10.0.pow(db.coerceAtLeast(DB_FLOOR) / 10.0).toFloat()
    }

    private fun powerToDb(power: Float): Float {
        if (power <= 0f) return DB_FLOOR
        return (10.0 * kotlin.math.log10(power.toDouble())).toFloat().coerceAtLeast(DB_FLOOR)
    }
}

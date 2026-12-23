package com.pocketrta.app.ui

import com.pocketrta.app.data.AxisConfig
import com.pocketrta.app.data.FreqAxisMath
import com.pocketrta.app.data.FreqScale
import kotlin.math.abs

/**
 * Pure viewport state for the RTA chart and waterfall.
 *
 * Frequency: configured home bounds (default 20 Hz .. 20 kHz) mapped through the
 * selected log / linear scale into a normalized u-domain, then optionally zoomed
 * and panned inside those bounds. Amplitude: dB window relative to the display
 * offset (dBFS offset 0; estimated SPL offset = 94 - refDbfs), default -100 .. 0.
 *
 * Kept free of Android types so clamping / scale / zoom math can be unit tested.
 */
class RtaViewport(initialConfig: AxisConfig = AxisConfig.DEFAULT) {
    var config: AxisConfig = initialConfig
        private set

    private var minU: Double = 0.0
    private var maxU: Double = 1.0
    var minDb: Float = initialConfig.dbMin
        private set
    var maxDb: Float = initialConfig.dbMax
        private set

    val scale: FreqScale get() = config.freqScale
    val baseMinU: Double get() = FreqAxisMath.norm(config.freqMinHz, scale)
    val baseMaxU: Double get() = FreqAxisMath.norm(config.freqMaxHz, scale)
    val baseSpanU: Double get() = baseMaxU - baseMinU
    val baseSpanDb: Float get() = config.dbMax - config.dbMin

    val viewMinFreq: Double get() = FreqAxisMath.freqAtNorm(minU, scale)
    val viewMaxFreq: Double get() = FreqAxisMath.freqAtNorm(maxU, scale)

    val spanDb: Float get() = maxDb - minDb
    val zoomX: Float get() = if (spanU <= 0.0) 1f else (baseSpanU / spanU).toFloat()
    val zoomY: Float get() = if (baseSpanDb <= 0f) 1f else baseSpanDb / spanDb
    val isZoomedX: Boolean get() = spanU < baseSpanU - 1e-12
    val isZoomedY: Boolean get() = spanDb < baseSpanDb - 1e-4f

    private val spanU: Double get() = maxU - minU

    init {
        reset()
    }

    /** Apply new home bounds; the visible window resets to exactly these bounds. */
    fun configure(newConfig: AxisConfig) {
        config = newConfig
        reset()
    }

    fun reset() {
        minU = baseMinU
        maxU = baseMaxU
        minDb = config.dbMin
        maxDb = config.dbMax
    }

    /**
     * Zoom around a focal point.
     * [focusFracX] 0 = left edge, 1 = right edge.
     * [focusFracY] 0 = bottom, 1 = top.
     * scale > 1 zooms in (shrinks span), scale < 1 zooms out (bounded by home bounds).
     */
    fun zoomBy(focusFracX: Float, focusFracY: Float, scaleX: Float, scaleY: Float) {
        if (scaleX.isFinite() && scaleX > 0f) {
            val base = baseSpanU
            if (base > 0.0) {
                val oldSpan = spanU
                val newSpan = (oldSpan / scaleX).coerceIn(base / MAX_ZOOM, base)
                val fx = focusFracX.coerceIn(0f, 1f).toDouble()
                val focusU = minU + fx * oldSpan
                val upper = (baseMaxU - newSpan).coerceAtLeast(baseMinU)
                val newMin = (focusU - fx * newSpan).coerceIn(baseMinU, upper)
                minU = newMin
                maxU = (newMin + newSpan).coerceAtMost(baseMaxU)
            }
        }
        if (scaleY.isFinite() && scaleY > 0f) {
            val base = baseSpanDb
            if (base > 0f) {
                val oldSpan = spanDb
                val newSpan = (oldSpan / scaleY).coerceIn(minOf(MIN_SPAN_DB, base), base)
                val fy = focusFracY.coerceIn(0f, 1f)
                val focusDb = minDb + fy * oldSpan
                val upper = (config.dbMax - newSpan).coerceAtLeast(config.dbMin)
                val newMin = (focusDb - fy * newSpan).coerceIn(config.dbMin, upper)
                minDb = newMin
                maxDb = (newMin + newSpan).coerceAtMost(config.dbMax)
            }
        }
    }

    /**
     * Pan by fractions of the plot size.
     * Positive [fx] reveals higher frequencies; positive [fy] reveals higher dB.
     */
    fun panBy(fx: Float, fy: Float) {
        if (isZoomedX) {
            val s = spanU
            val upper = (baseMaxU - s).coerceAtLeast(baseMinU)
            val newMin = (minU + fx * s).coerceIn(baseMinU, upper)
            minU = newMin
            maxU = (newMin + s).coerceAtMost(baseMaxU)
        }
        if (isZoomedY) {
            val s = spanDb
            val upper = (config.dbMax - s).coerceAtLeast(config.dbMin)
            val newMin = (minDb + fy * s).coerceIn(config.dbMin, upper)
            minDb = newMin
            maxDb = (newMin + s).coerceAtMost(config.dbMax)
        }
    }

    /** Horizontal screen fraction 0..1 for [freqHz] (may fall outside 0..1 when off-screen). */
    fun fracForFreq(freqHz: Double): Float {
        val s = spanU
        if (s <= 0.0) return 0f
        return ((FreqAxisMath.norm(freqHz, scale) - minU) / s).toFloat()
    }

    fun freqAtFrac(frac: Float): Double {
        val u = minU + frac.toDouble() * spanU
        return FreqAxisMath.freqAtNorm(u, scale)
    }

    /**
     * Vertical fraction 0..1 for a raw (pre-offset) band level in dBFS.
     * Offsets cancel, so this is valid in both dBFS and estimated SPL modes.
     */
    fun fracForRawDb(rawDb: Float): Float {
        if (spanDb <= 0f) return 0f
        return ((rawDb - minDb) / spanDb).coerceIn(0f, 1f)
    }

    companion object {
        const val MAX_ZOOM = 16.0
        const val MIN_SPAN_DB = 10f

        /** Nice tick step (dB) targeting roughly 4–6 labels in the visible vertical span. */
        fun dbStepFor(spanDb: Float): Float = when {
            spanDb <= 14f -> 2f
            spanDb <= 30f -> 5f
            spanDb <= 60f -> 10f
            spanDb <= 130f -> 20f
            else -> 50f
        }
    }
}

/**
 * Tracks a two-finger pinch and turns consecutive pointer samples into per-axis
 * zoom factors and pan deltas expressed as fractions of the plot.
 *
 * Fingers spreading horizontally zoom the frequency axis, spreading vertically
 * zooms the amplitude axis, diagonal spreads zoom both. Moving both fingers
 * together pans. Pure math so it can be unit tested without MotionEvent.
 */
class PinchTracker {
    data class Delta(
        val focusFracX: Float,
        val focusFracY: Float,
        val scaleX: Float,
        val scaleY: Float,
        val panFracX: Float,
        val panFracY: Float
    )

    private var active = false
    private var prevSpanX = 0f
    private var prevSpanY = 0f
    private var prevMidX = 0f
    private var prevMidY = 0f

    fun reset() {
        active = false
    }

    /**
     * Feed one two-pointer sample. Returns null for the first sample (which only
     * establishes the baseline) and when the plot area is not measurable.
     */
    fun update(
        x0: Float, y0: Float, x1: Float, y1: Float,
        plotLeft: Float, plotTop: Float, plotRight: Float, plotBottom: Float,
        minSpanPx: Float
    ): Delta? {
        val w = plotRight - plotLeft
        val h = plotBottom - plotTop
        if (w <= 0f || h <= 0f) return null
        val sx = abs(x1 - x0)
        val sy = abs(y1 - y0)
        val mx = (x0 + x1) / 2f
        val my = (y0 + y1) / 2f
        if (!active) {
            active = true
            prevSpanX = sx
            prevSpanY = sy
            prevMidX = mx
            prevMidY = my
            return null
        }
        val scaleX = if (prevSpanX >= minSpanPx && sx >= minSpanPx) (sx / prevSpanX).coerceIn(0.25f, 4f) else 1f
        val scaleY = if (prevSpanY >= minSpanPx && sy >= minSpanPx) (sy / prevSpanY).coerceIn(0.25f, 4f) else 1f
        val fx = ((mx - plotLeft) / w).coerceIn(0f, 1f)
        val fy = ((plotBottom - my) / h).coerceIn(0f, 1f)
        // Content follows the fingers: moving right/up moves the window left/down.
        val panX = -(mx - prevMidX) / w
        val panY = (my - prevMidY) / h
        prevSpanX = sx
        prevSpanY = sy
        prevMidX = mx
        prevMidY = my
        return Delta(fx, fy, scaleX, scaleY, panX, panY)
    }
}

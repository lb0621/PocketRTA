package com.pocketrta.app.ui

/** Interactive region of the chart under a touch point. */
enum class ChartZone {
    /** Inside the plotting rectangle. */
    PLOT,

    /** Bottom frequency-axis strip (labels plus a band just inside the plot). */
    FREQ_AXIS,

    /** Left amplitude-axis strip (labels plus a band just inside the plot). */
    LEVEL_AXIS
}

/**
 * Geometry rules that keep chart gestures from firing accidentally.
 *
 * Kept free of Android types so they can be unit tested.
 */
object ChartGestureZones {
    /**
     * Classify a touch point into an axis strip or the plot itself.
     * Both strips extend [axisBand] pixels into the plot so they are easy to hit;
     * at the bottom-left corner the frequency strip wins.
     */
    fun classify(
        x: Float, y: Float,
        plotLeft: Float, plotTop: Float, plotRight: Float, plotBottom: Float,
        axisBand: Float
    ): ChartZone {
        if (plotRight - plotLeft <= 1f || plotBottom - plotTop <= 1f) return ChartZone.PLOT
        val band = if (axisBand > 0f) axisBand else 0f
        return when {
            y >= plotBottom - band -> ChartZone.FREQ_AXIS
            x <= plotLeft + band -> ChartZone.LEVEL_AXIS
            else -> ChartZone.PLOT
        }
    }

    /** True when (x, y) lies inside the plot rectangle shrunk by [inset] pixels. */
    fun insidePlot(
        x: Float, y: Float,
        plotLeft: Float, plotTop: Float, plotRight: Float, plotBottom: Float,
        inset: Float
    ): Boolean {
        val w = plotRight - plotLeft
        val h = plotBottom - plotTop
        if (w <= 1f || h <= 1f) return false
        val i = if (inset > 0f) inset else 0f
        if (w <= 2f * i || h <= 2f * i) return false
        return x >= plotLeft + i && x <= plotRight - i && y >= plotTop + i && y <= plotBottom - i
    }

    /**
     * Restricts a raw two-finger delta to what the starting [zone] allows:
     * the frequency strip only zooms / pans frequency, the amplitude strip only
     * zooms / pans amplitude, and a pinch inside the plot never zooms at all
     * (a two-finger drag still pans whichever axes are zoomed).
     */
    fun restrict(delta: PinchTracker.Delta, zone: ChartZone): PinchTracker.Delta = when (zone) {
        ChartZone.FREQ_AXIS -> PinchTracker.Delta(
            focusFracX = delta.focusFracX,
            focusFracY = delta.focusFracY,
            scaleX = delta.scaleX,
            scaleY = 1f,
            panFracX = delta.panFracX,
            panFracY = 0f
        )
        ChartZone.LEVEL_AXIS -> PinchTracker.Delta(
            focusFracX = delta.focusFracX,
            focusFracY = delta.focusFracY,
            scaleX = 1f,
            scaleY = delta.scaleY,
            panFracX = 0f,
            panFracY = delta.panFracY
        )
        ChartZone.PLOT -> PinchTracker.Delta(
            focusFracX = delta.focusFracX,
            focusFracY = delta.focusFracY,
            scaleX = 1f,
            scaleY = 1f,
            panFracX = delta.panFracX,
            panFracY = delta.panFracY
        )
    }
}

/**
 * Recognises double taps that only count when both taps land in the focus zone.
 *
 * Taps are reported on finger-up with their down/up timestamps, so a touch that
 * turns into a pan, pinch or long press never completes a double tap.
 */
class DoubleTapTracker(
    private val maxGapMs: Long = 300L,
    private val minGapMs: Long = 40L,
    private val slopPx: Float = 40f
) {
    private var hasFirst = false
    private var firstX = 0f
    private var firstY = 0f
    private var firstUpTime = 0L

    fun reset() {
        hasFirst = false
    }

    /**
     * Report one completed tap. [downTimeMs] / [upTimeMs] are the touch timestamps
     * of that tap and [inFocusZone] tells whether it ended inside the allowed area.
     * Returns true when this tap is the second half of a valid double tap.
     */
    fun onTap(x: Float, y: Float, downTimeMs: Long, upTimeMs: Long, inFocusZone: Boolean): Boolean {
        if (!inFocusZone) {
            hasFirst = false
            return false
        }
        if (hasFirst && downTimeMs >= firstUpTime) {
            val gap = downTimeMs - firstUpTime
            val dx = x - firstX
            val dy = y - firstY
            if (gap in minGapMs..maxGapMs && dx * dx + dy * dy <= slopPx * slopPx) {
                hasFirst = false
                return true
            }
        }
        hasFirst = true
        firstX = x
        firstY = y
        firstUpTime = upTimeMs
        return false
    }
}

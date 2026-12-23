package com.pocketrta.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.pocketrta.app.data.AxisConfig
import com.pocketrta.app.data.AxisTicks
import com.pocketrta.app.data.FreqAxisMath
import com.pocketrta.app.data.Trace
import com.pocketrta.app.dsp.BandFrame
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/**
 * A built-in reference curve ready to draw. [levelsDb] are raw chart-domain
 * levels (same domain as saved trace dBFS; the chart adds its display offset),
 * [anchorDb] is the raw level of its 1 kHz point (used by the drag label).
 */
data class RefCurveOverlay(
    val id: String,
    val name: String,
    val shortName: String,
    val colorHex: String,
    val centerFreqs: DoubleArray,
    val levelsDb: FloatArray,
    val anchorDb: Float
)

/**
 * Live RTA chart: curve / bar rendering, frozen reference overlays, built-in
 * recommended reference curves (dashed, vertically draggable inside the plot),
 * log frequency axis, dB amplitude axis, two-axis zoom, pan, tap-to-cursor and
 * double-tap callback for focus mode.
 *
 * Zooming is bound to the axis strips to avoid accidental changes: pinching on the
 * bottom frequency-axis strip zooms only frequency, pinching on the left
 * amplitude-axis strip zooms only amplitude, and pinching inside the plot never
 * zooms (a two-finger drag still pans whichever axes are zoomed). Entering or
 * leaving focus mode requires both taps of a clean double tap inside the plot.
 */
class RtaChartView(context: Context) : View(context) {
    enum class Mode { CURVE, BAR }

    var liveFrame: BandFrame? = null
        set(value) { field = value; invalidate() }
    var traces: List<Trace> = emptyList()
        set(value) { field = value; invalidate() }
    var refCurves: List<RefCurveOverlay> = emptyList()
        set(value) { field = value; invalidate() }
    var onRefSlideStart: ((String) -> Unit)? = null
    /** Called while dragging a reference curve with the total dB delta since drag start. */
    var onRefSlide: ((String, Float) -> Unit)? = null
    var onRefSlideEnd: ((String) -> Unit)? = null
    var offsetDb: Float = 0f
        set(value) { field = value; invalidate() }
    var splActive: Boolean = false
        set(value) { field = value; invalidate() }
    var mode: Mode = Mode.CURVE
        set(value) { field = value; invalidate() }
    var focused: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            if (!value) resetZoom()
            invalidate()
        }
    var onDoubleTap: (() -> Unit)? = null

    /**
     * Home frequency / amplitude bounds and log-vs-linear frequency scale.
     * Changing it resets the zoomed view to exactly these bounds.
     */
    var axisConfig: AxisConfig = AxisConfig.DEFAULT
        set(value) {
            if (field == value) return
            field = value
            viewport.configure(value)
            cursorFreqHz = null
            invalidate()
        }

    private val viewport = RtaViewport()
    private var cursorFreqHz: Double? = null

    private val plot = RectF()

    private fun dpf(v: Number): Float = context.dpf(v)
    private fun spf(v: Number): Float = context.spf(v)
    private val clipPath = Path()
    private val linePath = Path()
    private val fillPath = Path()
    private var shaderTop = 0f
    private var shaderBottom = 0f
    private var fillShader: LinearGradient? = null

    private val plotBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ink.PLOT; style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ink.STROKE; style = Paint.Style.STROKE; strokeWidth = context.dpf(1f)
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ink.GRID; style = Paint.Style.STROKE; strokeWidth = context.dpf(1f)
    }
    private val majorGridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF2B3E54.toInt(); style = Paint.Style.STROKE; strokeWidth = context.dpf(1.35f)
    }
    private val gridSoftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ink.GRID_SOFT; style = Paint.Style.STROKE; strokeWidth = context.dpf(1f)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ink.MUTED; textSize = context.spf(9.5f); typeface = Fonts.mono
    }
    private val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ink.DIM; textSize = context.spf(9.5f); typeface = Fonts.mono
    }
    private val liveLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ink.ACCENT; style = Paint.Style.STROKE; strokeWidth = context.dpf(2.1f)
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val liveGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x403AD6FF; style = Paint.Style.STROKE; strokeWidth = context.dpf(5.5f)
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val liveDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ink.ACCENT; style = Paint.Style.FILL }
    private val liveBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; typeface = Fonts.medium
    }
    private val emptySubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; color = Ink.DIM; typeface = Fonts.sans
    }
    private val cursorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x99DCE8F7.toInt(); style = Paint.Style.STROKE; strokeWidth = context.dpf(1f)
    }
    private val axisActivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ink.ACCENT; style = Paint.Style.STROKE; strokeWidth = context.dpf(2.4f)
        strokeCap = Paint.Cap.ROUND
    }
    private val refDash = DashPathEffect(floatArrayOf(context.dpf(8f), context.dpf(5f)), 0f)
    private val refLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = context.dpf(1.7f)
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        pathEffect = refDash
    }
    private val refDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val refDotBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ink.PLOT; style = Paint.Style.FILL }
    private val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xEE0D151F.toInt(); style = Paint.Style.FILL }
    private val panelStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ink.STROKE; style = Paint.Style.STROKE; strokeWidth = context.dpf(1f)
    }
    private val panelTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ink.TEXT; textSize = context.spf(10.5f); typeface = Fonts.mono
    }

    private var scaling = false
    private var suppressTap = false
    private var tapCandidate = false
    private var downX = 0f
    private var downY = 0f
    private var downZone = ChartZone.PLOT
    private var pinchZone = ChartZone.PLOT
    private var activeAxis: ChartZone? = null
    private val pinchTracker = PinchTracker()
    private val refPath = Path()
    private var refHitId: String? = null
    private var dragRefId: String? = null
    private var dragStartY = 0f
    private var dragDeltaDb = 0f

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val longPressMs = ViewConfiguration.getLongPressTimeout().toLong()
    private val doubleTapTracker = DoubleTapTracker(
        maxGapMs = ViewConfiguration.getDoubleTapTimeout().toLong(),
        minGapMs = 40L,
        slopPx = dpf(40f)
    )

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            if (!suppressTap) handleTap(e.x, e.y)
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean = true

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            if (scaling || suppressTap || dragRefId != null) return true
            when (downZone) {
                ChartZone.FREQ_AXIS -> {
                    setActiveAxis(ChartZone.FREQ_AXIS)
                    panBy(distanceX, 0f)
                }
                ChartZone.LEVEL_AXIS -> {
                    setActiveAxis(ChartZone.LEVEL_AXIS)
                    panBy(0f, distanceY)
                }
                ChartZone.PLOT -> panBy(distanceX, distanceY)
            }
            return true
        }
    })

    init {
        isClickable = true
        isFocusable = true
        setPadding(0, 0, 0, 0)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        liveBarPaint.shader = null
        fillShader = null
    }

    fun resetZoom() {
        viewport.reset()
        cursorFreqHz = null
        invalidate()
    }

    private fun panBy(dx: Float, dy: Float) {
        if (plot.width() <= 1f || plot.height() <= 1f) return
        val fx = dx / plot.width()
        // Vertical panning only after the amplitude axis has been zoomed in.
        val fy = if (viewport.isZoomedY) -(dy / plot.height()) else 0f
        if (!viewport.isZoomedX && fy == 0f) return
        viewport.panBy(fx, fy)
        invalidate()
    }

    private fun handlePinch(event: MotionEvent) {
        if (plot.width() <= 1f || plot.height() <= 1f) return
        val raw = pinchTracker.update(
            event.getX(0), event.getY(0), event.getX(1), event.getY(1),
            plot.left, plot.top, plot.right, plot.bottom, dpf(18f)
        ) ?: return
        // Only the axis strip where the pinch started may scale; its own axis only.
        val d = ChartGestureZones.restrict(raw, pinchZone)
        if (d.scaleX != 1f || d.scaleY != 1f) {
            viewport.zoomBy(d.focusFracX, d.focusFracY, d.scaleX, d.scaleY)
        }
        // Moving both fingers together pans the zoomed axes allowed by the zone.
        if (abs(d.panFracX) > 1e-4f || abs(d.panFracY) > 1e-4f) {
            viewport.panBy(d.panFracX, if (viewport.isZoomedY) d.panFracY else 0f)
        }
        invalidate()
    }

    private fun setActiveAxis(zone: ChartZone?) {
        if (activeAxis != zone) {
            activeAxis = zone
            invalidate()
        }
    }

    /** Screen y of a reference curve at screen x, or null when x is outside its band range. */
    private fun refYAt(x: Float, o: RefCurveOverlay): Float? {
        val n = min(o.centerFreqs.size, o.levelsDb.size)
        if (n == 0 || plot.width() <= 1f) return null
        val frac = ((x - plot.left) / plot.width()).coerceIn(0f, 1f)
        val targetU = FreqAxisMath.norm(viewport.freqAtFrac(frac), viewport.scale)
        val firstU = FreqAxisMath.norm(o.centerFreqs[0], viewport.scale)
        val lastU = FreqAxisMath.norm(o.centerFreqs[n - 1], viewport.scale)
        if (targetU < firstU - 1e-9 || targetU > lastU + 1e-9) return null
        var hi = n - 1
        for (i in 0 until n) {
            if (FreqAxisMath.norm(o.centerFreqs[i], viewport.scale) >= targetU) {
                hi = i
                break
            }
        }
        val v: Float = if (hi == 0) {
            o.levelsDb[0]
        } else {
            val l0 = FreqAxisMath.norm(o.centerFreqs[hi - 1], viewport.scale)
            val l1 = FreqAxisMath.norm(o.centerFreqs[hi], viewport.scale)
            val t = if (l1 > l0) ((targetU - l0) / (l1 - l0)).toFloat().coerceIn(0f, 1f) else 0f
            o.levelsDb[hi - 1] + (o.levelsDb[hi] - o.levelsDb[hi - 1]) * t
        }
        return dbToY(v + offsetDb)
    }

    /** Id of the visible reference curve closest to (x, y) within the grab band. */
    private fun hitRefCurve(x: Float, y: Float): String? {
        if (refCurves.isEmpty()) return null
        if (!ChartGestureZones.insidePlot(x, y, plot.left, plot.top, plot.right, plot.bottom, dpf(2f))) return null
        val threshold = dpf(18f)
        var bestId: String? = null
        var bestD = Float.MAX_VALUE
        for (o in refCurves) {
            val cy = refYAt(x, o) ?: continue
            val d = abs(y - cy)
            if (d <= threshold && d < bestD) {
                bestD = d
                bestId = o.id
            }
        }
        return bestId
    }

    private fun finishRefDrag() {
        val id = dragRefId ?: return
        dragRefId = null
        refHitId = null
        dragDeltaDb = 0f
        onRefSlideEnd?.invoke(id)
        invalidate()
    }

    private fun handleTap(x: Float, y: Float) {
        if (plot.width() <= 1f) return
        val margin = dpf(10f)
        if (x < plot.left - margin || x > plot.right + margin || y < plot.top - margin || y > plot.bottom + margin) {
            cursorFreqHz = null
            invalidate()
            return
        }
        val cx = cursorX()
        if (cursorFreqHz != null && cx != null && abs(x - cx) < dpf(18f)) {
            cursorFreqHz = null
        } else {
            val f = ((x - plot.left) / plot.width()).coerceIn(0f, 1f)
            cursorFreqHz = viewport.freqAtFrac(f)
        }
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val band = dpf(20f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                suppressTap = false
                scaling = false
                tapCandidate = true
                pinchTracker.reset()
                downX = event.x
                downY = event.y
                downZone = ChartGestureZones.classify(event.x, event.y, plot.left, plot.top, plot.right, plot.bottom, band)
                setActiveAxis(null)
                dragRefId = null
                refHitId = if (downZone == ChartZone.PLOT) hitRefCurve(event.x, event.y) else null
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (dragRefId != null) finishRefDrag()
                suppressTap = true
                scaling = true
                tapCandidate = false
                pinchTracker.reset()
                if (event.pointerCount >= 2) {
                    // The strip under the midpoint of the first two fingers owns the gesture.
                    val mx = (event.getX(0) + event.getX(1)) / 2f
                    val my = (event.getY(0) + event.getY(1)) / 2f
                    pinchZone = ChartGestureZones.classify(mx, my, plot.left, plot.top, plot.right, plot.bottom, band)
                    setActiveAxis(if (pinchZone == ChartZone.PLOT) null else pinchZone)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount == 1) {
                    if (tapCandidate &&
                        (abs(event.x - downX) > touchSlop || abs(event.y - downY) > touchSlop)
                    ) {
                        tapCandidate = false
                    }
                    // Start sliding a reference curve only on a mostly vertical drag
                    // inside the plot that began near the curve.
                    val hit = refHitId
                    if (dragRefId == null && hit != null && downZone == ChartZone.PLOT) {
                        val dx = abs(event.x - downX)
                        val dy = abs(event.y - downY)
                        if (dy > touchSlop && dy >= dx) {
                            dragRefId = hit
                            dragStartY = event.y
                            dragDeltaDb = 0f
                            suppressTap = true
                            onRefSlideStart?.invoke(hit)
                            invalidate()
                        }
                    }
                    val active = dragRefId
                    if (active != null && plot.height() > 1f) {
                        val d = (dragStartY - event.y) / plot.height() * viewport.spanDb
                        if (abs(d - dragDeltaDb) > 1e-3f) {
                            dragDeltaDb = d
                            onRefSlide?.invoke(active, d)
                            invalidate()
                        }
                    }
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                scaling = false
                pinchTracker.reset()
            }
            MotionEvent.ACTION_UP -> {
                if (dragRefId != null) {
                    tapCandidate = false
                    scaling = false
                    pinchTracker.reset()
                    setActiveAxis(null)
                    finishRefDrag()
                } else {
                    val isTap = tapCandidate && !scaling && event.pointerCount <= 1 &&
                        event.eventTime - event.downTime <= longPressMs
                    tapCandidate = false
                    scaling = false
                    pinchTracker.reset()
                    refHitId = null
                    setActiveAxis(null)
                    if (isTap) {
                        // Focus mode only toggles for a clean double tap fully inside the plot.
                        val inPlot = ChartGestureZones.insidePlot(
                            event.x, event.y, plot.left, plot.top, plot.right, plot.bottom, dpf(6f)
                        )
                        if (doubleTapTracker.onTap(event.x, event.y, event.downTime, event.eventTime, inPlot)) {
                            onDoubleTap?.invoke()
                        }
                    }
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                if (dragRefId != null) finishRefDrag() else refHitId = null
                tapCandidate = false
                scaling = false
                pinchTracker.reset()
                doubleTapTracker.reset()
                setActiveAxis(null)
            }
        }
        if (event.actionMasked == MotionEvent.ACTION_MOVE && event.pointerCount >= 2) {
            handlePinch(event)
        }
        gestureDetector.onTouchEvent(event)
        return true
    }

    private fun xForFreq(f: Double): Float {
        return plot.left + viewport.fracForFreq(f) * plot.width()
    }

    private fun dbToY(db: Float): Float {
        val frac = (db - offsetDb - viewport.minDb) / viewport.spanDb
        return plot.bottom - frac * plot.height()
    }

    private fun fmtDb(v: Float): String {
        val r = round(v)
        return if (abs(v - r) < 0.05f) r.toInt().toString() else String.format(Locale.US, "%.1f", v)
    }

    private fun fmtFreq(f: Double): String = when {
        f >= 1000.0 -> {
            val k = f / 1000.0
            val r = round(k)
            if (abs(k - r) < 0.005) "${r.toInt()}k"
            else String.format(Locale.US, "%.2f", k).trimEnd('0').trimEnd('.') + "k"
        }
        f >= 100.0 -> round(f).toInt().toString()
        else -> if (abs(f - round(f)) < 0.05) round(f).toInt().toString() else String.format(Locale.US, "%.1f", f)
    }

    private fun fmtCursorFreq(f: Double): String = when {
        f >= 1000.0 -> String.format(Locale.US, "%.2f kHz", f / 1000.0)
        f >= 100.0 -> String.format(Locale.US, "%.0f Hz", f)
        else -> String.format(Locale.US, "%.1f Hz", f)
    }

    private fun nearestIndex(centers: DoubleArray, targetFreq: Double): Int {
        var best = 0
        var bestD = Double.MAX_VALUE
        val tu = FreqAxisMath.norm(targetFreq, viewport.scale)
        for (i in centers.indices) {
            val d = abs(FreqAxisMath.norm(centers[i], viewport.scale) - tu)
            if (d < bestD) {
                bestD = d
                best = i
            }
        }
        return best
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Ink.BG)
        val left = paddingLeft + dpf(40f)
        val right = width - paddingRight - dpf(10f)
        val top = paddingTop + dpf(12f)
        val bottom = height - paddingBottom - dpf(27f)
        plot.set(left, top, right, bottom)
        if (plot.width() < 30f || plot.height() < 30f) return

        val r = dpf(10f)
        canvas.drawRoundRect(plot, r, r, plotBgPaint)

        val zoomX = viewport.zoomX
        val zoomY = viewport.zoomY

        // ---- grid + axis labels ----
        clipPath.reset()
        clipPath.addRoundRect(plot, r, r, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clipPath)

        // Coarse 100 Hz / 1 kHz / 10 kHz grid with logarithmic subdivision (or nice linear ticks).
        val freqTicks = AxisTicks.frequencyTicks(
            axisConfig,
            viewport.viewMinFreq,
            viewport.viewMaxFreq,
            (dpf(30f) / plot.width()).toDouble()
        )
        for (t in freqTicks) {
            val x = xForFreq(t.freq)
            if (x < plot.left - 1f || x > plot.right + 1f) continue
            if (t.major) canvas.drawLine(x, plot.top, x, plot.bottom, majorGridPaint)
            else canvas.drawLine(x, plot.top, x, plot.bottom, gridPaint)
        }
        val stepDb = RtaViewport.dbStepFor(viewport.spanDb)
        val kStart = ceil((viewport.minDb / stepDb).toDouble()).toInt()
        val kEnd = floor((viewport.maxDb / stepDb).toDouble()).toInt()
        for (k in kStart..kEnd) {
            val rel = k * stepDb
            if (rel < viewport.minDb - 1e-3f || rel > viewport.maxDb + 1e-3f) continue
            val y = dbToY(offsetDb + rel)
            canvas.drawLine(plot.left, y, plot.right, y, gridPaint)
            // faint half-step line when there is enough vertical room
            val half = rel + stepDb / 2f
            if (half < viewport.maxDb - 1e-3f) {
                val hy = dbToY(offsetDb + half)
                if (hy > plot.top + dpf(10f) && hy < plot.bottom - dpf(4f)) {
                    canvas.drawLine(plot.left, hy, plot.right, hy, gridSoftPaint)
                }
            }
        }
        canvas.restore()

        // Axis labels outside the clip. The strip being pinched / dragged is highlighted.
        val freqActive = activeAxis == ChartZone.FREQ_AXIS
        labelPaint.color = if (freqActive) Ink.ACCENT else Ink.MUTED
        var lastLabelRight = -10000f
        for (t in freqTicks) {
            if (!t.labeled) continue
            val x = xForFreq(t.freq)
            if (x < plot.left - 1f || x > plot.right + 1f) continue
            val text = fmtFreq(t.freq)
            val tw = labelPaint.measureText(text)
            var tx = (x - tw / 2f).coerceIn(plot.left, plot.right - tw)
            if (tx < lastLabelRight + dpf(2f)) {
                if (t.major) tx = lastLabelRight + dpf(2f) else continue
                if (tx + tw > plot.right) continue
            }
            labelPaint.color = when {
                freqActive -> Ink.ACCENT
                t.major -> 0xFFB2C4D8.toInt()
                else -> Ink.MUTED
            }
            canvas.drawText(text, tx, plot.bottom + dpf(17f), labelPaint)
            lastLabelRight = tx + tw
        }
        val yLabelX = plot.left - dpf(6f)
        labelPaint.color = if (activeAxis == ChartZone.LEVEL_AXIS) Ink.ACCENT else Ink.MUTED
        labelPaint.textAlign = Paint.Align.RIGHT
        for (k in kStart..kEnd) {
            val rel = k * stepDb
            if (rel < viewport.minDb - 1e-3f || rel > viewport.maxDb + 1e-3f) continue
            val v = offsetDb + rel
            val y = dbToY(v)
            if (y < plot.top + dpf(6f) || y > plot.bottom - dpf(1f)) continue
            canvas.drawText(fmtDb(v), yLabelX, y + dpf(3.2f), labelPaint)
        }
        labelPaint.textAlign = Paint.Align.LEFT
        labelPaint.color = Ink.MUTED

        // ---- data ----
        canvas.save()
        canvas.clipPath(clipPath)
        drawTraces(canvas)
        drawLive(canvas)
        drawRefCurves(canvas)
        canvas.restore()

        // Unit label + zoom hint.
        canvas.drawText(if (splActive) "dB SPL（估算）" else "dBFS", plot.left + dpf(7f), plot.top + dpf(14f), unitPaint)
        if (zoomX > 1.02f || zoomY > 1.02f) {
            val parts = ArrayList<String>()
            if (zoomX > 1.02f) parts.add(String.format(Locale.US, "频率 %.1f×", zoomX))
            if (zoomY > 1.02f) parts.add(String.format(Locale.US, "幅度 %.1f×", zoomY))
            val values = parts.joinToString(" · ")
            val unitW = unitPaint.measureText(if (splActive) "dB SPL（估算）" else "dBFS")
            val avail = plot.width() - dpf(7f) * 2f - unitW - dpf(8f)
            val withTip = values + " · 轴线上双指缩放"
            val hint = if (unitPaint.measureText(withTip) <= avail) withTip else values
            val w = unitPaint.measureText(hint)
            canvas.drawText(hint, plot.right - dpf(7f) - w, plot.top + dpf(14f), unitPaint)
        }
        canvas.drawRoundRect(plot, r, r, borderPaint)
        // Accent edge on the axis strip currently being adjusted.
        if (activeAxis == ChartZone.FREQ_AXIS) {
            canvas.drawLine(plot.left + r, plot.bottom, plot.right - r, plot.bottom, axisActivePaint)
        } else if (activeAxis == ChartZone.LEVEL_AXIS) {
            canvas.drawLine(plot.left, plot.top + r, plot.left, plot.bottom - r, axisActivePaint)
        }
        drawRefDragLabel(canvas)

        // Empty state
        val live = liveFrame
        if (live == null && traces.none { it.visible } && refCurves.isEmpty()) {
            emptyPaint.textSize = spf(14f)
            emptyPaint.color = Ink.TEXT
            emptySubPaint.textSize = spf(11.5f)
            val cy = plot.centerY()
            canvas.drawText("点击下方“开始测量”", plot.centerX(), cy - dpf(4f), emptyPaint)
            canvas.drawText("双击曲线区进入专注模式", plot.centerX(), cy + dpf(17f), emptySubPaint)
            canvas.drawText("双指在坐标轴上缩放", plot.centerX(), cy + dpf(35f), emptySubPaint)
            emptyPaint.color = 0x33FFFFFF
            // faint emblem: three bars
            val bw = dpf(6f)
            val base = cy - dpf(44f)
            canvas.drawRoundRect(plot.centerX() - dpf(22f), base, plot.centerX() - dpf(22f) + bw, base + dpf(20f), bw / 2, bw / 2, emptyPaint)
            canvas.drawRoundRect(plot.centerX() - bw / 2, base - dpf(12f), plot.centerX() + bw / 2, base + dpf(20f), bw / 2, bw / 2, emptyPaint)
            canvas.drawRoundRect(plot.centerX() + dpf(16f), base + dpf(5f), plot.centerX() + dpf(16f) + bw, base + dpf(20f), bw / 2, bw / 2, emptyPaint)
        }

        drawCursor(canvas)
    }

    private fun drawRefCurves(canvas: Canvas) {
        if (refCurves.isEmpty()) return
        for (o in refCurves) {
            val n = min(o.centerFreqs.size, o.levelsDb.size)
            if (n == 0) continue
            val color = runCatching { Color.parseColor(o.colorHex) }.getOrDefault(Ink.MUTED)
            val dragging = o.id == dragRefId
            refPath.reset()
            for (i in 0 until n) {
                val x = xForFreq(o.centerFreqs[i])
                val y = dbToY(o.levelsDb[i] + offsetDb)
                if (i == 0) refPath.moveTo(x, y) else refPath.lineTo(x, y)
            }
            refLinePaint.color = color
            refLinePaint.alpha = if (dragging) 255 else 235
            refLinePaint.strokeWidth = if (dragging) dpf(3.0f) else dpf(1.7f)
            refLinePaint.pathEffect = if (dragging) null else refDash
            canvas.drawPath(refPath, refLinePaint)
            // 1 kHz alignment point marker.
            val idx1k = nearestIndex(o.centerFreqs, 1000.0)
            if (abs(o.centerFreqs[idx1k] / 1000.0 - 1.0) < 0.05) {
                val mx = xForFreq(o.centerFreqs[idx1k])
                val my = dbToY(o.levelsDb[idx1k] + offsetDb)
                if (mx in plot.left..plot.right && my in plot.top..plot.bottom) {
                    canvas.drawCircle(mx, my, dpf(3.4f), refDotBgPaint)
                    refDotPaint.color = color
                    canvas.drawCircle(mx, my, dpf(2.3f), refDotPaint)
                }
            }
        }
    }

    private fun drawRefDragLabel(canvas: Canvas) {
        val id = dragRefId ?: return
        val o = refCurves.firstOrNull { it.id == id } ?: return
        val unit = if (splActive) "dB SPL" else "dBFS"
        val text = "${o.shortName} · 1 kHz ${fmtDb(o.anchorDb + offsetDb)} $unit"
        panelTextPaint.textAlign = Paint.Align.LEFT
        panelTextPaint.color = Ink.TEXT
        val padH = dpf(9f)
        val padV = dpf(5f)
        val lineH = dpf(13f)
        val tw = panelTextPaint.measureText(text)
        val boxW = tw + padH * 2f
        val boxH = lineH + padV * 2f
        val left = (plot.centerX() - boxW / 2f).coerceIn(plot.left + dpf(4f), plot.right - boxW - dpf(4f))
        val top = plot.top + dpf(8f)
        canvas.drawRoundRect(left, top, left + boxW, top + boxH, dpf(7f), dpf(7f), panelPaint)
        canvas.drawRoundRect(left, top, left + boxW, top + boxH, dpf(7f), dpf(7f), panelStrokePaint)
        canvas.drawText(text, left + padH, top + padV + dpf(10f), panelTextPaint)
    }

    private fun drawTraces(canvas: Canvas) {
        val refPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dpf(1.8f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        for (t in traces) {
            if (!t.visible || t.levelsDbfs.isEmpty()) continue
            val color = runCatching { Color.parseColor(t.colorHex) }.getOrDefault(Ink.MUTED)
            if (mode == Mode.CURVE) {
                linePath.reset()
                var started = false
                for (i in t.levelsDbfs.indices) {
                    val x = xForFreq(t.centerFreqs[i])
                    val y = dbToY(t.levelsDbfs[i] + offsetDb)
                    if (!started) {
                        linePath.moveTo(x, y)
                        started = true
                    } else {
                        linePath.lineTo(x, y)
                    }
                }
                if (started) {
                    refPaint.color = color
                    canvas.drawPath(linePath, refPaint)
                    if (t.levelsDbfs.size <= 36) {
                        dotPaint.color = color
                        for (i in t.levelsDbfs.indices) {
                            val frac = viewport.fracForFreq(t.centerFreqs[i])
                            if (frac < 0f || frac > 1f) continue
                            canvas.drawCircle(xForFreq(t.centerFreqs[i]), dbToY(t.levelsDbfs[i] + offsetDb), dpf(2.1f), dotPaint)
                        }
                    }
                }
            } else {
                dotPaint.color = (color and 0x00FFFFFF) or 0xE6000000.toInt()
                for (i in t.levelsDbfs.indices) {
                    val frac = viewport.fracForFreq(t.centerFreqs[i])
                    if (frac < 0f || frac > 1f) continue
                    val y = dbToY(t.levelsDbfs[i] + offsetDb)
                    canvas.drawCircle(xForFreq(t.centerFreqs[i]), y, dpf(2.2f), dotPaint)
                }
            }
        }
    }

    private fun drawLive(canvas: Canvas) {
        val live = liveFrame ?: return
        val levels = live.levelsDbfs
        val centers = live.centerFreqs
        if (levels.isEmpty() || centers.isEmpty()) return
        val n = min(levels.size, centers.size)
        if (mode == Mode.CURVE) {
            linePath.reset()
            var started = false
            for (i in 0 until n) {
                val x = xForFreq(centers[i])
                val y = dbToY(levels[i] + offsetDb)
                if (!started) {
                    linePath.moveTo(x, y)
                    started = true
                } else {
                    linePath.lineTo(x, y)
                }
            }
            if (!started) return
            // soft fill under the curve
            if (shaderTop != plot.top || shaderBottom != plot.bottom || fillShader == null) {
                shaderTop = plot.top
                shaderBottom = plot.bottom
                fillShader = LinearGradient(
                    0f, plot.top, 0f, plot.bottom,
                    intArrayOf(0x663AD6FF, 0x1A3AD6FF, 0x003AD6FF),
                    floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
                )
            }
            fillPath.reset()
            fillPath.addPath(linePath)
            val firstX = xForFreq(centers[0])
            val lastX = xForFreq(centers[n - 1])
            fillPath.lineTo(lastX, plot.bottom)
            fillPath.lineTo(firstX, plot.bottom)
            fillPath.close()
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                shader = fillShader
            }
            canvas.drawPath(fillPath, fillPaint)
            canvas.drawPath(linePath, liveGlowPaint)
            canvas.drawPath(linePath, liveLinePaint)
            if (n <= 40) {
                for (i in 0 until n) {
                    val x = xForFreq(centers[i])
                    if (x < plot.left - dpf(2f) || x > plot.right + dpf(2f)) continue
                    canvas.drawCircle(x, dbToY(levels[i] + offsetDb), dpf(2.3f), liveDotPaint)
                }
            }
        } else {
            if (liveBarPaint.shader == null) {
                liveBarPaint.shader = LinearGradient(
                    0f, plot.top, 0f, plot.bottom,
                    intArrayOf(0xFF54E0FF.toInt(), 0xFF2AA8D8.toInt(), 0xFF165B7C.toInt(), 0xFF0C2C3F.toInt()),
                    floatArrayOf(0f, 0.4f, 0.75f, 1f), Shader.TileMode.CLAMP
                )
            }
            val fracs = FloatArray(n) { viewport.fracForFreq(centers[it]) }
            for (i in 0 until n) {
                val cx = xForFreq(centers[i])
                if (cx < plot.left - dpf(4f) || cx > plot.right + dpf(4f)) continue
                val topY = dbToY(levels[i] + offsetDb)
                if (topY > plot.bottom + dpf(1f)) continue
                // Local spacing so bars stay evenly proportioned on both log and linear axes.
                val prevF = if (i > 0) fracs[i - 1] else fracs[i]
                val nextF = if (i < n - 1) fracs[i + 1] else fracs[i]
                val spanF = abs(nextF - prevF)
                val slot = if (spanF > 1e-7f) spanF * 0.5f * plot.width() else plot.width() / n
                val barW = max(dpf(1f), slot * 0.68f).coerceAtMost(plot.width() * 0.08f)
                val radius = min(dpf(2.4f), barW / 2f)
                val l = cx - barW / 2f
                canvas.drawRoundRect(l, topY, l + barW, plot.bottom + dpf(1f), radius, radius, liveBarPaint)
            }
        }
    }

    private fun cursorX(): Float? {
        val f = cursorFreqHz ?: return null
        return xForFreq(f)
    }

    private fun drawCursor(canvas: Canvas) {
        val cursorFreq = cursorFreqHz ?: return
        val cursorFrac = viewport.fracForFreq(cursorFreq)
        if (cursorFrac < 0f || cursorFrac > 1f) return
        val cx = xForFreq(cursorFreq)
        if (cx < plot.left || cx > plot.right) return
        canvas.drawLine(cx, plot.top, cx, plot.bottom, cursorPaint)

        val live = liveFrame
        val rows = ArrayList<Triple<String, Float, Int>>() // name, level, color
        var titleFreq = cursorFreq
        if (live != null && live.centerFreqs.isNotEmpty()) {
            val idx = nearestIndex(live.centerFreqs, cursorFreq)
            titleFreq = live.centerFreqs[idx]
            if (idx < live.levelsDbfs.size) {
                rows.add(Triple("实时", live.levelsDbfs[idx] + offsetDb, Ink.ACCENT))
                val my = dbToY(live.levelsDbfs[idx] + offsetDb)
                if (my in plot.top..plot.bottom) {
                    val mx = xForFreq(titleFreq)
                    canvas.drawCircle(
                        mx, my, dpf(3.6f),
                        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ink.ACCENT; style = Paint.Style.FILL }
                    )
                    canvas.drawCircle(
                        mx, my, dpf(6.2f),
                        Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = 0x553AD6FF; style = Paint.Style.STROKE; strokeWidth = dpf(1.2f)
                        }
                    )
                }
            }
        }
        for (o in refCurves) {
            if (rows.size >= 6) break
            val n = min(o.centerFreqs.size, o.levelsDb.size)
            if (n == 0) continue
            val idx = nearestIndex(o.centerFreqs, cursorFreq)
            if (idx >= n) continue
            val col = runCatching { Color.parseColor(o.colorHex) }.getOrDefault(Ink.MUTED)
            rows.add(Triple(o.shortName, o.levelsDb[idx] + offsetDb, col))
        }
        for (t in traces) {
            if (!t.visible || t.levelsDbfs.isEmpty()) continue
            if (rows.size >= 6) break
            val idx = nearestIndex(t.centerFreqs, cursorFreq)
            if (idx >= t.levelsDbfs.size) continue
            val col = runCatching { Color.parseColor(t.colorHex) }.getOrDefault(Ink.MUTED)
            rows.add(Triple(t.name, t.levelsDbfs[idx] + offsetDb, col))
        }
        if (rows.isEmpty()) return

        panelTextPaint.textAlign = Paint.Align.LEFT
        val pad = dpf(8f)
        val lineH = dpf(15f)
        val titleText = fmtCursorFreq(titleFreq)
        var maxW = panelTextPaint.measureText(titleText)
        for ((name, level, _) in rows) {
            val short = if (name.length > 8) name.take(7) + "…" else name
            maxW = max(maxW, panelTextPaint.measureText("$short  ${fmtDb(level)} dB"))
        }
        val boxW = maxW + pad * 2f
        val boxH = pad * 2f + lineH * (rows.size + 1) - dpf(2f)
        val preferLeft = cx > plot.centerX()
        var bx = if (preferLeft) cx - dpf(10f) - boxW else cx + dpf(10f)
        bx = bx.coerceIn(plot.left + dpf(5f), plot.right - boxW - dpf(5f))
        val by = plot.top + dpf(8f)
        canvas.drawRoundRect(bx, by, bx + boxW, by + boxH, dpf(7f), dpf(7f), panelPaint)
        canvas.drawRoundRect(bx, by, bx + boxW, by + boxH, dpf(7f), dpf(7f), panelStrokePaint)
        var ty = by + pad + dpf(9f)
        panelTextPaint.color = Ink.MUTED
        canvas.drawText(titleText, bx + pad, ty, panelTextPaint)
        ty += lineH
        for ((name, level, col) in rows) {
            val short = if (name.length > 8) name.take(7) + "…" else name
            panelTextPaint.color = col
            canvas.drawText(short, bx + pad, ty, panelTextPaint)
            panelTextPaint.color = Ink.TEXT
            panelTextPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("${fmtDb(level)} dB", bx + boxW - pad, ty, panelTextPaint)
            panelTextPaint.textAlign = Paint.Align.LEFT
            ty += lineH
        }
    }
}

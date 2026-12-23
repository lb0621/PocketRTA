package com.pocketrta.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.pocketrta.app.data.AxisConfig
import com.pocketrta.app.data.AxisTicks
import com.pocketrta.app.data.FreqAxisMath
import com.pocketrta.app.dsp.OctaveBands
import com.pocketrta.app.dsp.WaterfallBuffer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.roundToInt

/**
 * Pseudo-3D realtime waterfall in the spirit of REW: frequency runs left-to-right
 * along the front, amplitude is the vertical height (also colour), and time is
 * the depth axis with the newest slice at the front and history receding up-right.
 *
 * Rows are power-averaged and smoothed by [WaterfallMath], then drawn back to
 * front as translucent-looking coloured ridges so amplitude differences remain
 * obvious instead of collapsing into a flat heat map. A clean double tap inside
 * the plot toggles focus mode.
 */
class WaterfallView(context: Context) : View(context) {
    var buffer: WaterfallBuffer? = null
        set(value) {
            if (field === value) return
            field = value
            invalidate()
        }
    var offsetDb: Float = 0f
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    var splActive: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    var focused: Boolean = false
        set(value) { field = value; invalidate() }

    /** Home frequency bounds / log-linear scale / amplitude z-range. */
    var axisConfig: AxisConfig = AxisConfig.DEFAULT
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** Visible history length, clamped to 5..120 s (default 10 s). */
    var spanMs: Long = 10_000L
        set(value) {
            val c = value.coerceIn(5_000L, 120_000L)
            if (field == c) return
            field = c
            invalidate()
        }

    /** Number of slices used by the power-domain moving average: 1 = off, 3 / 5 / 7. */
    var smoothRows: Int = 5
        set(value) {
            val c = WaterfallMath.normalizeSmoothRows(value)
            if (field == c) return
            field = c
            invalidate()
        }

    var onDoubleTap: (() -> Unit)? = null

    private val plot = RectF()
    private val basePath = Path()
    private val sliceFillPath = Path()
    private val sliceLinePath = Path()

    private fun dpf(v: Number): Float = context.dpf(v)

    private val plotBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF090F16.toInt(); style = Paint.Style.FILL }
    private val baseFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0B141E.toInt(); style = Paint.Style.FILL }
    private val baseEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF24384C.toInt(); style = Paint.Style.STROKE; strokeWidth = context.dpf(1.1f)
    }
    private val baseGridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF182838.toInt(); style = Paint.Style.STROKE; strokeWidth = context.dpf(0.8f)
    }
    private val baseGridMajorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF2A4055.toInt(); style = Paint.Style.STROKE; strokeWidth = context.dpf(1.05f)
    }
    private val zAxisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF2B3F53.toInt(); style = Paint.Style.STROKE; strokeWidth = context.dpf(1.1f)
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ridgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dpf(1.05f)
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ink.MUTED; textSize = context.spf(9.5f); typeface = Fonts.mono
    }
    private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF8FA4B8.toInt(); textSize = context.spf(8.8f); typeface = Fonts.mono
    }
    private val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ink.MUTED; textSize = context.spf(10f); typeface = Fonts.medium
    }
    private val headerDimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ink.DIM; textSize = context.spf(10f); typeface = Fonts.sans
    }
    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; color = Ink.TEXT; textSize = context.spf(14f); typeface = Fonts.medium
    }
    private val emptySubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; color = Ink.MUTED; textSize = context.spf(11.5f); typeface = Fonts.sans
    }

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val longPressMs = ViewConfiguration.getLongPressTimeout().toLong()
    private val doubleTapTracker = DoubleTapTracker(
        maxGapMs = ViewConfiguration.getDoubleTapTimeout().toLong(),
        minGapMs = 40L,
        slopPx = dpf(40f)
    )
    private var downX = 0f
    private var downY = 0f
    private var tapCandidate = false

    init {
        isClickable = true
        isFocusable = true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                tapCandidate = true
            }
            MotionEvent.ACTION_POINTER_DOWN -> tapCandidate = false
            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount == 1 && tapCandidate &&
                    (abs(event.x - downX) > touchSlop || abs(event.y - downY) > touchSlop)
                ) {
                    tapCandidate = false
                }
            }
            MotionEvent.ACTION_UP -> {
                val isTap = tapCandidate && event.pointerCount <= 1 &&
                    event.eventTime - event.downTime <= longPressMs
                tapCandidate = false
                if (isTap) {
                    // Focus mode only toggles for a clean double tap inside the waterfall plot.
                    val inPlot = ChartGestureZones.insidePlot(
                        event.x, event.y, plot.left, plot.top, plot.right, plot.bottom, dpf(6f)
                    )
                    if (doubleTapTracker.onTap(event.x, event.y, event.downTime, event.eventTime, inPlot)) {
                        onDoubleTap?.invoke()
                    }
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                tapCandidate = false
                doubleTapTracker.reset()
            }
        }
        return true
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

    private fun fmtDb(v: Float): String {
        val r = round(v)
        return if (abs(v - r) < 0.05f) r.toInt().toString() else String.format(Locale.US, "%.1f", v)
    }

    private fun shadeColor(color: Int, factor: Float): Int {
        val f = factor.coerceIn(0f, 1.15f)
        val r = (((color shr 16) and 0xFF) * f).roundToInt().coerceIn(0, 255)
        val g = (((color shr 8) and 0xFF) * f).roundToInt().coerceIn(0, 255)
        val b = ((color and 0xFF) * f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Ink.BG)
        val left = paddingLeft + dpf(40f)
        val right = width - paddingRight - dpf(10f)
        val top = paddingTop + dpf(26f)
        val bottom = height - paddingBottom - dpf(27f)
        plot.set(left, top, right, bottom)
        if (plot.width() < 90f || plot.height() < 100f) return

        val axis = axisConfig
        val origin = axis.dbMin
        val spanDb = axis.dbMax - origin
        val cols = WaterfallMath.GRID_COLS
        val spanSec = spanMs / 1000f

        // Header -----------------------------------------------------------------
        val header = "实时瀑布 · 伪 3D · 最近 ${formatSeconds(spanSec)}"
        canvas.drawText(header, plot.left, dpf(14f), headerPaint)
        val hintFull = "近端 = 最新（现在）· 高度/颜色 = 幅度"
        val hintShort = "近端 = 最新 · 颜色 = 幅度"
        val headerW = headerPaint.measureText(header)
        val hint = if (headerW + dpf(10f) + headerDimPaint.measureText(hintFull) <= plot.width()) hintFull else hintShort
        val hw = headerDimPaint.measureText(hint)
        canvas.drawText(hint, plot.right - hw, dpf(14f), headerDimPaint)

        val r = dpf(10f)
        canvas.drawRoundRect(plot, r, r, plotBgPaint)

        // 3D geometry ------------------------------------------------------------
        val depthX = min(plot.width() * 0.16f, dpf(50f))
        val depthY = min(plot.height() * 0.27f, dpf(78f))
        val x0 = plot.left + dpf(2f)
        val x1 = plot.right - depthX - dpf(24f)
        val frontW = x1 - x0
        if (frontW < dpf(60f)) return
        val baseY = plot.bottom - dpf(15f)
        val topPad = dpf(18f)
        val hMax = (plot.height() - depthY - dpf(16f) - topPad).coerceAtLeast(dpf(36f))

        val buf = buffer
        val rows = buf?.snapshot().orEmpty()
        val slices = if (buf != null && rows.isNotEmpty()) {
            WaterfallMath.buildSlices(rows, spanMs, WaterfallMath.MAX_SLICES, smoothRows)
        } else emptyList()
        val centers = OctaveBands.forDenominator(buf?.octaveDenominator?.takeIf { it > 0 } ?: 3).centers

        canvas.save()
        canvas.clipRect(plot.left - dpf(2f), plot.top, plot.right + dpf(2f), plot.bottom + dpf(4f))

        // Base plane (floor) -----------------------------------------------------
        basePath.reset()
        basePath.moveTo(x0, baseY)
        basePath.lineTo(x1, baseY)
        basePath.lineTo(x1 + depthX, baseY - depthY)
        basePath.lineTo(x0 + depthX, baseY - depthY)
        basePath.close()
        canvas.drawPath(basePath, baseFillPaint)

        val floorTicks = AxisTicks.frequencyTicks(
            axis, axis.freqMinHz, axis.freqMaxHz, (dpf(34f) / frontW).toDouble()
        ).filter { it.major || it.labeled }
        for (t in floorTicks) {
            val frac = FreqAxisMath.fracForFreq(t.freq, axis.freqMinHz, axis.freqMaxHz, axis.freqScale)
            val fx = x0 + frac.toFloat() * frontW
            canvas.drawLine(fx, baseY, fx + depthX, baseY - depthY, if (t.major) baseGridMajorPaint else baseGridPaint)
        }
        for (k in 0..4) {
            val d = k / 4f
            val gy = baseY - d * depthY
            canvas.drawLine(x0 + d * depthX, gy, x1 + d * depthX, gy, baseGridPaint)
        }
        canvas.drawPath(basePath, baseEdgePaint)
        // Front z-axis and right time-axis.
        canvas.drawLine(x0, baseY, x0, baseY - hMax, zAxisPaint)
        canvas.drawLine(x1, baseY, x1 + depthX, baseY - depthY, baseEdgePaint)

        // Surface slices, oldest/back first so newer ridges occlude them naturally.
        // The newest slice sits on the front edge (closest to the viewer) and is
        // drawn with a brighter, slightly thicker ridge so "now" is unmistakable.
        val fillColors = IntArray(cols)
        val lineColors = IntArray(cols)
        val sampled = FloatArray(cols)
        val baseLineWidth = dpf(1.05f)
        val newestLineWidth = dpf(1.85f)
        for ((index, slice) in slices.withIndex()) {
            val newest = index == slices.lastIndex
            val re = WaterfallMath.resample(slice.levelsDbfs, centers, axis, cols)
            System.arraycopy(re, 0, sampled, 0, cols)
            val shadeFill = (1f - 0.30f * slice.ageFrac) * if (newest) 1.06f else 1f
            val shadeLine = (1f - 0.10f * slice.ageFrac) * if (newest) 1.12f else 1f
            for (k in 0 until cols) {
                val t = WaterfallMath.colorNorm(WaterfallMath.normLevel(sampled[k], axis))
                val baseColor = WaterfallMath.colorAt(t)
                fillColors[k] = shadeColor(baseColor, shadeFill)
                lineColors[k] = shadeColor(baseColor, shadeLine)
            }
            fillPaint.shader = LinearGradient(x0, 0f, x1, 0f, fillColors, null, Shader.TileMode.CLAMP)
            ridgePaint.shader = LinearGradient(x0, 0f, x1, 0f, lineColors, null, Shader.TileMode.CLAMP)
            ridgePaint.strokeWidth = if (newest) newestLineWidth else baseLineWidth

            sliceFillPath.reset()
            sliceLinePath.reset()
            for (k in 0 until cols) {
                val x = x0 + frontW * k / (cols - 1)
                val norm = WaterfallMath.normLevel(sampled[k], axis)
                val y = baseY - norm * hMax
                if (k == 0) {
                    sliceLinePath.moveTo(x, y)
                    sliceFillPath.moveTo(x, y)
                } else {
                    sliceLinePath.lineTo(x, y)
                    sliceFillPath.lineTo(x, y)
                }
            }
            sliceFillPath.lineTo(x1, baseY)
            sliceFillPath.lineTo(x0, baseY)
            sliceFillPath.close()

            val dx = slice.ageFrac * depthX
            val dy = slice.ageFrac * depthY
            canvas.save()
            canvas.translate(dx, -dy)
            canvas.drawPath(sliceFillPath, fillPaint)
            canvas.drawPath(sliceLinePath, ridgePaint)
            canvas.restore()
        }
        canvas.restore()

        // Empty state ------------------------------------------------------------
        if (slices.isEmpty()) {
            val cy = plot.centerY()
            canvas.drawText("开始测量后生成 3D 瀑布", plot.centerX(), cy - dpf(6f), emptyPaint)
            canvas.drawText("双击瀑布图区域进入专注模式", plot.centerX(), cy + dpf(14f), emptySubPaint)
        }

        // Z-axis (amplitude) labels ---------------------------------------------
        val stepDb = RtaViewport.dbStepFor(spanDb)
        val kStart = ceil((origin / stepDb).toDouble()).toInt()
        val kEnd = floor((axis.dbMax / stepDb).toDouble()).toInt()
        labelPaint.textAlign = Paint.Align.RIGHT
        labelPaint.color = Ink.MUTED
        for (k in kStart..kEnd) {
            val rel = k * stepDb
            if (rel < origin - 1e-3f || rel > axis.dbMax + 1e-3f) continue
            val y = baseY - ((rel - origin) / spanDb) * hMax
            if (y < baseY - hMax - dpf(2f) || y > baseY + dpf(2f)) continue
            canvas.drawText(fmtDb(rel + offsetDb), x0 - dpf(5f), y + dpf(3.2f), labelPaint)
        }

        // Front frequency labels -------------------------------------------------
        val ticks = AxisTicks.frequencyTicks(
            axis, axis.freqMinHz, axis.freqMaxHz, (dpf(30f) / frontW).toDouble()
        )
        labelPaint.textAlign = Paint.Align.LEFT
        var lastRight = -10000f
        for (t in ticks) {
            if (!t.labeled) continue
            val frac = FreqAxisMath.fracForFreq(t.freq, axis.freqMinHz, axis.freqMaxHz, axis.freqScale)
            val x = x0 + frac.toFloat() * frontW
            val text = fmtFreq(t.freq)
            val tw = labelPaint.measureText(text)
            val tx = (x - tw / 2f).coerceIn(x0, x1 - tw)
            if (tx < lastRight + dpf(2f)) continue
            labelPaint.color = if (t.major) 0xFFB6C8DB.toInt() else Ink.MUTED
            canvas.drawText(text, tx, baseY + dpf(15.5f), labelPaint)
            lastRight = tx + tw
        }

        // Time labels along the right depth axis: the front corner (closest to the
        // viewer) is "now", older slices recede up-right into the past.
        labelPaint.textAlign = Paint.Align.LEFT
        val steps = 4
        for (k in 0..steps) {
            val d = k / steps.toFloat()
            val sec = spanSec * d
            val text = if (k == 0) "现在" else "${formatSeconds(sec)}前"
            val tx = x1 + d * depthX + dpf(4f)
            val ty = baseY - d * depthY + dpf(3.2f)
            timePaint.color = if (k == 0) 0xFFC8D6E6.toInt() else 0xFF8FA4B8.toInt()
            canvas.drawText(text, tx.coerceAtMost(plot.right - timePaint.measureText(text)), ty, timePaint)
        }
    }

    private fun formatSeconds(sec: Float): String {
        val r = round(sec)
        return if (abs(sec - r) < 0.05f) "${r.toInt()}s" else String.format(Locale.US, "%.1fs", sec)
    }
}

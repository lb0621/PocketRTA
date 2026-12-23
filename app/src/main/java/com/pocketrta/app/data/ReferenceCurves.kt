package com.pocketrta.app.data

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.log10
import kotlin.math.roundToInt

/** Grouping used by the reference-curve picker. */
enum class RefGroup(val label: String) {
    NOISE("噪声分布"),
    ROOM("房间与影院"),
    CAR("车载风格（示意）")
}

/**
 * Built-in recommended reference curves. Levels are shapes relative to 1 kHz
 * (always 0 dB at 1 kHz); the absolute position comes from a live 1 kHz anchor
 * or a manual vertical offset. Car-audio styled curves are community-style
 * approximations, not official manufacturer target curves.
 */
enum class RefPreset(
    val id: String,
    val label: String,
    val shortName: String,
    val group: RefGroup,
    val colorHex: String,
    val desc: String
) {
    PINK(
        "pink", "粉噪分布", "粉噪", RefGroup.NOISE, "#FFB454",
        "各频带电平相等：相对 1 kHz 是一条水平线（每 Hz 功率谱密度 ∝ 1/f，即 −3.01 dB/倍频程；倍频程带宽同步翻倍，所以带总电平近似平坦）。"
    ),
    WHITE(
        "white", "白噪分布", "白噪", RefGroup.NOISE, "#DCE6F2",
        "频带电平每倍频程 +3.01 dB（每 Hz 功率谱密度恒定，带宽 ∝ f 所以带功率 ∝ f），1 kHz 为 0 dB 基准。"
    ),
    HARMAN(
        "harman", "哈曼风格房间曲线", "哈曼", RefGroup.ROOM, "#FF6FB5",
        "100 Hz 以下 +8 dB 低频搁架，100–300 Hz 平滑回落；1 kHz 以上每倍频程 -1 dB 缓降。"
    ),
    X_CURVE(
        "xcurve", "影院 X 曲线", "X曲线", RefGroup.ROOM, "#B58CFF",
        "2 kHz 以下平直；2–10 kHz 每倍频程 -3 dB 滚降，10 kHz 以上保持约 -7 dB（SMPTE 风格）。"
    ),
    BURMESTER(
        "burmester", "柏林之声风格（车载）", "柏林", RefGroup.CAR, "#FF8A5C",
        "低频 +6 dB 温暖下潜，250–500 Hz 略收，3–4 kHz 与高频提亮；社区常见走向的示意曲线，非厂商官方数据。"
    ),
    BOWERS(
        "bowers", "宝华韦健风格（车载）", "宝华", RefGroup.CAR, "#5CA8FF",
        "低频 +3 dB，中频平顺，2 kHz 以上逐渐提亮；社区常见走向的示意曲线，非厂商官方数据。"
    ),
    BOSE(
        "bose", "BOSE 风格（车载）", "BOSE", RefGroup.CAR, "#4FE3C1",
        "低频 +9 dB 重低音，中高频略收；社区常见走向的示意曲线，非厂商官方数据。"
    );

    companion object {
        fun byId(id: String): RefPreset? = values().firstOrNull { it.id == id }
    }
}

/** Persisted per-preset state: visibility, 1 kHz auto-follow and vertical offset. */
data class RefCurveState(
    val preset: RefPreset,
    val visible: Boolean = false,
    val auto: Boolean = true,
    val offsetDb: Float = 0f
)

/**
 * Pure math for built-in reference curves so shapes / anchoring can be unit
 * tested without Android types.
 *
 * Effective raw anchor (chart's pre-offset dB domain, same as trace dBFS):
 *   auto   -> live 1 kHz level (or [FALLBACK_1K_RAW] when there is no live data) + offsetDb
 *   manual -> offsetDb
 */
object RefCurveMath {
    const val FALLBACK_1K_RAW = -40f
    const val OFFSET_MIN = -200f
    const val OFFSET_MAX = 40f
    const val OFFSET_STEP = 0.5f
    const val SLIDER_MAX = 480 // (40 - (-200)) / 0.5

    private val BURMESTER_POINTS = arrayOf(
        doubleArrayOf(20.0, 6.0), doubleArrayOf(40.0, 6.0), doubleArrayOf(80.0, 5.2),
        doubleArrayOf(160.0, 2.0), doubleArrayOf(250.0, -0.6), doubleArrayOf(500.0, -0.8),
        doubleArrayOf(700.0, -0.2), doubleArrayOf(1000.0, 0.0), doubleArrayOf(1500.0, 0.5),
        doubleArrayOf(2500.0, 1.2), doubleArrayOf(4000.0, 1.8), doubleArrayOf(6300.0, 1.6),
        doubleArrayOf(10000.0, 1.8), doubleArrayOf(20000.0, 2.4)
    )
    private val BOWERS_POINTS = arrayOf(
        doubleArrayOf(20.0, 3.0), doubleArrayOf(40.0, 3.0), doubleArrayOf(80.0, 2.4),
        doubleArrayOf(160.0, 0.6), doubleArrayOf(250.0, -0.4), doubleArrayOf(500.0, -0.2),
        doubleArrayOf(800.0, 0.0), doubleArrayOf(1000.0, 0.0), doubleArrayOf(2000.0, 0.4),
        doubleArrayOf(3150.0, 1.2), doubleArrayOf(6300.0, 1.4), doubleArrayOf(10000.0, 1.6),
        doubleArrayOf(20000.0, 2.0)
    )
    private val BOSE_POINTS = arrayOf(
        doubleArrayOf(20.0, 9.0), doubleArrayOf(40.0, 8.0), doubleArrayOf(60.0, 7.0),
        doubleArrayOf(100.0, 4.5), doubleArrayOf(160.0, 2.0), doubleArrayOf(250.0, 0.6),
        doubleArrayOf(400.0, 0.0), doubleArrayOf(1000.0, 0.0), doubleArrayOf(2000.0, -0.2),
        doubleArrayOf(4000.0, -0.5), doubleArrayOf(8000.0, -0.6), doubleArrayOf(12000.0, -0.8),
        doubleArrayOf(20000.0, -1.0)
    )

    /** Band level relative to 1 kHz (0 dB at 1 kHz) for a preset at [freqHz]. */
    fun relativeDb(preset: RefPreset, freqHz: Double): Double {
        val f = if (freqHz.isFinite() && freqHz > 0.0) freqHz else 1000.0
        return when (preset) {
            RefPreset.PINK -> 0.0
            RefPreset.WHITE -> 10.0 * log10(f / 1000.0)
            RefPreset.HARMAN -> {
                val bass = when {
                    f <= 100.0 -> 8.0
                    f < 300.0 -> 8.0 * (1.0 - ln(f / 100.0) / ln(3.0))
                    else -> 0.0
                }
                val tilt = if (f > 1000.0) -ln(f / 1000.0) / ln(2.0) else 0.0
                bass + tilt
            }
            RefPreset.X_CURVE -> when {
                f <= 2000.0 -> 0.0
                f <= 10000.0 -> -3.0 * log2(f / 2000.0)
                else -> -3.0 * log2(5.0)
            }
            RefPreset.BURMESTER -> polyline(f, BURMESTER_POINTS)
            RefPreset.BOWERS -> polyline(f, BOWERS_POINTS)
            RefPreset.BOSE -> polyline(f, BOSE_POINTS)
        }
    }

    /** Relative levels for every band centre, in the same order as [centersHz]. */
    fun shapeLevels(preset: RefPreset, centersHz: DoubleArray): FloatArray =
        FloatArray(centersHz.size) { relativeDb(preset, centersHz[it]).toFloat() }

    /** Live level at the band nearest 1 kHz, or null when unavailable. */
    fun liveAt1k(centersHz: DoubleArray, levelsDbfs: FloatArray): Float? {
        val n = minOf(centersHz.size, levelsDbfs.size)
        if (n <= 0) return null
        var best = -1
        var bestD = Double.MAX_VALUE
        for (i in 0 until n) {
            val c = centersHz[i]
            if (!c.isFinite() || c <= 0.0) continue
            val d = abs(log2(c / 1000.0))
            if (d < bestD) {
                bestD = d
                best = i
            }
        }
        if (best < 0 || bestD > 0.05) return null
        val v = levelsDbfs[best]
        return if (v.isFinite()) v else null
    }

    /** Raw anchor (pre-display-offset dB) of the curve's 1 kHz point. */
    fun anchorRaw(auto: Boolean, live1k: Float?, offsetDb: Float): Float =
        (if (auto) (live1k ?: FALLBACK_1K_RAW) else 0f) + clampOffset(offsetDb)

    fun clampOffset(v: Float): Float =
        if (!v.isFinite()) 0f else v.coerceIn(OFFSET_MIN, OFFSET_MAX)

    /** SeekBar progress (0..[SLIDER_MAX]) for an offset in dB. */
    fun sliderProgress(offsetDb: Float): Int =
        ((clampOffset(offsetDb) - OFFSET_MIN) / OFFSET_STEP).roundToInt().coerceIn(0, SLIDER_MAX)

    /** Offset in dB for a SeekBar progress position. */
    fun offsetForProgress(progress: Int): Float =
        clampOffset(OFFSET_MIN + progress.coerceIn(0, SLIDER_MAX) * OFFSET_STEP)

    /** Piecewise linear interpolation in log frequency, flat outside the points. */
    private fun polyline(f: Double, pts: Array<DoubleArray>): Double {
        if (f <= pts.first()[0]) return pts.first()[1]
        if (f >= pts.last()[0]) return pts.last()[1]
        for (i in 1 until pts.size) {
            val f1 = pts[i][0]
            if (f <= f1) {
                val f0 = pts[i - 1][0]
                val t = (ln(f) - ln(f0)) / (ln(f1) - ln(f0))
                return pts[i - 1][1] + (pts[i][1] - pts[i - 1][1]) * t
            }
        }
        return pts.last()[1]
    }
}

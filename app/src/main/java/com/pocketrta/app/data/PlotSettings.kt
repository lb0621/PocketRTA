package com.pocketrta.app.data

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow

/** Horizontal frequency axis mapping. */
enum class FreqScale(val id: String, val label: String) {
    LOG("log", "对数"),
    LINEAR("linear", "线性");

    companion object {
        fun byId(id: String?): FreqScale = values().firstOrNull { it.id == id } ?: LOG
    }
}

/**
 * TrueRTA-style speed tradeoff: shorter FFT windows update faster but lose low
 * frequency / narrow-band resolution. [fixedFftSize] == null means "auto by octave".
 */
enum class SpeedTradeoff(
    val id: String,
    val label: String,
    val shortLabel: String,
    val fixedFftSize: Int?
) {
    AUTO("auto", "自动（按倍频程）", "自动", null),
    FINE_20("20", "20 Hz（精细 / 慢）", "20 Hz", 131072),
    BALANCED_40("40", "40 Hz（均衡）", "40 Hz", 65536),
    FAST_80("80", "80 Hz（快速）", "80 Hz", 32768);

    companion object {
        fun byId(id: String?): SpeedTradeoff = values().firstOrNull { it.id == id } ?: AUTO
    }
}

/**
 * Plot domain configuration shared by the RTA chart and the waterfall.
 *
 * [dbMin] / [dbMax] are relative to the display offset, i.e. the chart adds the
 * calibration offset on top of them (dBFS mode offset = 0). The defaults therefore
 * show -100..0 dBFS uncalibrated, or 31..131 dB SPL with a +131 dB offset.
 */
data class AxisConfig(
    val freqMinHz: Double = 20.0,
    val freqMaxHz: Double = 20000.0,
    val dbMin: Float = -100f,
    val dbMax: Float = 0f,
    val freqScale: FreqScale = FreqScale.LOG
) {
    fun validateFrequency(): String? {
        if (!freqMinHz.isFinite() || !freqMaxHz.isFinite()) return "频率上下限必须是有效数字"
        if (freqMinHz < HARD_MIN_FREQ - 1e-6 || freqMaxHz > HARD_MAX_FREQ + 1e-6) {
            return "频率范围需在 20 Hz – 20000 Hz 之内"
        }
        if (freqMaxHz - freqMinHz < MIN_FREQ_SPAN) return "频率上限需比下限至少高 1 Hz"
        return null
    }

    fun validateAmplitude(): String? {
        if (!dbMin.isFinite() || !dbMax.isFinite()) return "幅度上下限必须是有效数字"
        if (dbMin < HARD_MIN_DB - 1e-3f || dbMax > HARD_MAX_DB + 1e-3f) {
            return "幅度范围超出允许区间（相对 dB ${HARD_MIN_DB.toInt()} – ${HARD_MAX_DB.toInt()}）"
        }
        if (dbMax - dbMin < MIN_DB_SPAN - 1e-3f) return "幅度上限需比下限至少高 ${MIN_DB_SPAN.toInt()} dB"
        return null
    }

    fun validationError(): String? = validateFrequency() ?: validateAmplitude()

    companion object {
        const val HARD_MIN_FREQ = 20.0
        const val HARD_MAX_FREQ = 20000.0
        const val MIN_FREQ_SPAN = 1.0
        const val HARD_MIN_DB = -200f
        const val HARD_MAX_DB = 60f
        const val MIN_DB_SPAN = 10f
        val DEFAULT = AxisConfig()
    }
}

/**
 * Frequency mapping in a normalized domain [0, 1] covering 20 Hz .. 20 kHz.
 * The chart viewport then narrows this to the configured display bounds and zoom.
 */
object FreqAxisMath {
    const val DOMAIN_MIN = 20.0
    const val DOMAIN_MAX = 20000.0
    private val LOG_SPAN = ln(DOMAIN_MAX / DOMAIN_MIN)

    fun norm(freqHz: Double, scale: FreqScale): Double {
        val f = freqHz.coerceIn(DOMAIN_MIN, DOMAIN_MAX)
        return when (scale) {
            FreqScale.LOG -> ln(f / DOMAIN_MIN) / LOG_SPAN
            FreqScale.LINEAR -> (f - DOMAIN_MIN) / (DOMAIN_MAX - DOMAIN_MIN)
        }
    }

    fun freqAtNorm(u: Double, scale: FreqScale): Double {
        val c = u.coerceIn(0.0, 1.0)
        return when (scale) {
            FreqScale.LOG -> DOMAIN_MIN * (DOMAIN_MAX / DOMAIN_MIN).pow(c)
            FreqScale.LINEAR -> DOMAIN_MIN + c * (DOMAIN_MAX - DOMAIN_MIN)
        }
    }

    /** Fraction 0..1 of [freqHz] between the view bounds under [scale]. */
    fun fracForFreq(freqHz: Double, viewMin: Double, viewMax: Double, scale: FreqScale): Double {
        if (viewMax <= viewMin) return 0.0
        return (norm(freqHz, scale) - norm(viewMin, scale)) / (norm(viewMax, scale) - norm(viewMin, scale))
    }

    fun freqAtFrac(frac: Double, viewMin: Double, viewMax: Double, scale: FreqScale): Double {
        val a = norm(viewMin, scale)
        val b = norm(viewMax, scale)
        return freqAtNorm(a + (b - a) * frac.coerceIn(0.0, 1.0), scale)
    }
}

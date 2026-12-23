package com.pocketrta.app.data

/**
 * Temporal averaging applied to the band / overall powers of successive FFT frames.
 *
 * - [OFF]: every frame is displayed as-is (fastest response, most jitter).
 * - [EXPONENTIAL]: TrueRTA / SPL-meter style exponential averaging (one-pole power
 *   smoothing). Fast = 125 ms, Slow = 1 s; Intermediate values act as custom time constants.
 * - [LINEAR]: equal-weight mean of the last N frames, where N is derived from the
 *   requested time window and the current frame interval (no abrupt "forgetting" of
 *   old frames before they leave the window).
 *
 * [peakHold] is independent of the averaging mode: it keeps the maximum averaged
 * level seen per band since the current measurement / reset started.
 */
data class AverageConfig(
    val mode: AverageMode = AverageMode.EXPONENTIAL,
    val tauMs: Int = 1000,
    val linearWindowMs: Int = 2000,
    val peakHold: Boolean = false
) {
    fun normalized(): AverageConfig = copy(
        tauMs = normalizeTau(tauMs),
        linearWindowMs = normalizeLinear(linearWindowMs)
    )

    companion object {
        const val MIN_TAU_MS = 10
        const val MAX_TAU_MS = 10000
        const val MIN_LINEAR_MS = 250
        const val MAX_LINEAR_MS = 30000

        /** 35 ms Impulse, 125 ms Fast, 1 s Slow plus the app's intermediate presets. */
        val TAU_PRESETS = intArrayOf(35, 125, 500, 1000, 3000, 5000)
        val LINEAR_PRESETS = intArrayOf(1000, 2000, 4000, 8000)

        val DEFAULT = AverageConfig()

        fun normalizeTau(ms: Int): Int = ms.coerceIn(MIN_TAU_MS, MAX_TAU_MS)

        fun normalizeLinear(ms: Int): Int = ms.coerceIn(MIN_LINEAR_MS, MAX_LINEAR_MS)
    }
}

enum class AverageMode(val id: String, val label: String, val shortLabel: String) {
    OFF("off", "关闭（逐帧显示，不做平均）", "关"),
    EXPONENTIAL("exp", "指数平均（平滑跟随，类似 Fast / Slow）", "指数"),
    LINEAR("linear", "线性平均（最近时间窗等权平均）", "线性");

    companion object {
        fun byId(id: String?): AverageMode = values().firstOrNull { it.id == id } ?: EXPONENTIAL
    }
}

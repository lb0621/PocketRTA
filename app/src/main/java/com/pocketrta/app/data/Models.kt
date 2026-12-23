package com.pocketrta.app.data

/** A frozen RTA result. Levels are always stored in dBFS (sine-referenced). */
data class Trace(
    val id: String,
    val name: String,
    val colorHex: String,
    val visible: Boolean,
    val createdAtMs: Long,
    val levelsDbfs: FloatArray,
    val centerFreqs: DoubleArray,
    val octaveDenominator: Int,
    val smoothingMs: Int,
    val sampleRate: Int,
    val sourceLabel: String,
    val deviceLabel: String,
    val channelLabel: String
)

/** Calibration for one exact capture chain: device + source + channel + sample rate. */
data class CalibrationProfile(
    val refDbfsAt94: Float,
    val updatedAtMs: Long
)

data class SessionData(
    val traces: MutableList<Trace> = mutableListOf(),
    val calibrationProfiles: MutableMap<String, CalibrationProfile> = mutableMapOf()
)

data class ImportedProject(
    val traces: MutableList<Trace>,
    val calibrationProfiles: MutableMap<String, CalibrationProfile>,
    val splMode: Boolean,
    val displaySplOffsetDb: Float?
)

object TraceMeta {
    /** Distinct hues chosen to stay readable on the dark chart and avoid red/green-only pairing. */
    val PALETTE = listOf(
        "#FFB84D", "#FF6FB5", "#B58CFF", "#5CA8FF", "#FF8A5C",
        "#E8E15C", "#4FE3C1", "#FF5C7A", "#9BE36B", "#C7D2E5"
    )

    fun lowerFreq(trace: Trace): Double = trace.centerFreqs.firstOrNull() ?: 20.0
}

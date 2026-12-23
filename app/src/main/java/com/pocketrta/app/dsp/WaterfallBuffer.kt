package com.pocketrta.app.dsp

/** Rolling history of fractional-octave band levels, used by the realtime waterfall. */
class WaterfallBuffer(val keepMs: Long = 120_000L) {
    data class Row(val timeMs: Long, val levelsDbfs: FloatArray)

    private val rows = ArrayDeque<Row>()

    var octaveDenominator: Int = 0
        private set

    @Synchronized
    fun add(timeMs: Long, octaveDenominator: Int, levelsDbfs: FloatArray) {
        if (this.octaveDenominator != octaveDenominator) {
            rows.clear()
            this.octaveDenominator = octaveDenominator
        }
        rows.addLast(Row(timeMs, levelsDbfs.copyOf()))
        val cutoff = timeMs - keepMs
        while (rows.isNotEmpty() && rows.first().timeMs < cutoff) rows.removeFirst()
    }

    @Synchronized
    fun snapshot(): List<Row> = ArrayList(rows)

    @Synchronized
    fun clear(octaveDenominator: Int = 0) {
        rows.clear()
        this.octaveDenominator = octaveDenominator
    }

    @Synchronized
    fun rowCount(): Int = rows.size
}

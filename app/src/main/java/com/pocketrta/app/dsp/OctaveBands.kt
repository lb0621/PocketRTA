package com.pocketrta.app.dsp

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sqrt

/** Fractional-octave band definitions following IEC 61260 nominal centre frequencies. */
object OctaveBands {
    val DENOMINATORS = intArrayOf(1, 3, 6, 12, 24)
    private val cache = ConcurrentHashMap<Int, BandSet>()

    private val STANDARD_1_1 = doubleArrayOf(
        31.5, 63.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0
    )

    private val STANDARD_1_3 = doubleArrayOf(
        20.0, 25.0, 31.5, 40.0, 50.0, 63.0, 80.0, 100.0, 125.0, 160.0,
        200.0, 250.0, 315.0, 400.0, 500.0, 630.0, 800.0, 1000.0, 1250.0, 1600.0,
        2000.0, 2500.0, 3150.0, 4000.0, 5000.0, 6300.0, 8000.0, 10000.0, 12500.0, 16000.0, 20000.0
    )

    data class BandSet(
        val denominator: Int,
        val centers: DoubleArray,
        val lower: DoubleArray,
        val upper: DoubleArray
    ) {
        val size: Int get() = centers.size
    }

    fun isSupported(denominator: Int): Boolean = denominator in DENOMINATORS

    fun forDenominator(denominator: Int): BandSet = cache.getOrPut(denominator) { build(denominator) }

    private fun build(denominator: Int): BandSet {
        require(isSupported(denominator)) { "Unsupported octave denominator: $denominator" }
        val centers: DoubleArray = when (denominator) {
            1 -> STANDARD_1_1
            3 -> STANDARD_1_3
            else -> generateCenters(denominator)
        }
        val ratio = 2.0.pow(1.0 / denominator)
        val half = sqrt(ratio)
        val lower = DoubleArray(centers.size)
        val upper = DoubleArray(centers.size)
        for (i in centers.indices) {
            lower[i] = if (i == 0) centers[0] / half else sqrt(centers[i - 1] * centers[i])
            upper[i] = if (i == centers.lastIndex) centers[i] * half else sqrt(centers[i] * centers[i + 1])
        }
        return BandSet(denominator, centers, lower, upper)
    }

    /**
     * 1/6, 1/12 and 1/24 octave centres: exact 1000 * 2^(k/n) series plus the
     * 20 Hz and 20 kHz endpoints, which keeps 1 kHz as an exact band centre.
     */
    private fun generateCenters(denominator: Int): DoubleArray {
        val values = ArrayList<Double>()
        values.add(20.0)
        val kMin = ceil(log2(20.0 / 1000.0) * denominator).toInt()
        val kMax = floor(log2(20000.0 / 1000.0) * denominator).toInt()
        for (k in kMin..kMax) {
            val f = 1000.0 * 2.0.pow(k.toDouble() / denominator)
            if (f > 20.0 * 1.001 && f < 20000.0 * 0.999) values.add(f)
        }
        values.add(20000.0)
        return values.toDoubleArray()
    }
}

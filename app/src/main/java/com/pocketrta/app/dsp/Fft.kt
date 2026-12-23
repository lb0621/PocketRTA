package com.pocketrta.app.dsp

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * In-place radix-2 FFT plan. Plans are immutable and can be shared between threads,
 * but the caller must supply its own re/im work arrays.
 */
class FftPlan private constructor(val n: Int) {
    private val rev = IntArray(n)
    private val cosTable = FloatArray(n / 2)
    private val sinTable = FloatArray(n / 2)

    init {
        require(n >= 2 && (n and (n - 1)) == 0) { "FFT size must be a power of two: $n" }
        val bits = 31 - Integer.numberOfLeadingZeros(n)
        for (i in 0 until n) {
            rev[i] = Integer.reverse(i) ushr (32 - bits)
        }
        for (k in 0 until n / 2) {
            val a = 2.0 * PI * k / n
            cosTable[k] = cos(a).toFloat()
            sinTable[k] = sin(a).toFloat()
        }
    }

    /** Forward transform: X[k] = sum x[n] * exp(-j 2 pi k n / N). */
    fun transform(re: FloatArray, im: FloatArray) {
        require(re.size >= n && im.size >= n)
        for (i in 0 until n) {
            val j = rev[i]
            if (j > i) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val half = len shr 1
            val step = n / len
            var base = 0
            while (base < n) {
                var k = 0
                var j = base
                val end = base + half
                while (j < end) {
                    val c = cosTable[k]
                    val s = sinTable[k]
                    val jr = j + half
                    val ar = re[jr]
                    val ai = im[jr]
                    // (ar + j ai) * (c - j s)
                    val tr = ar * c + ai * s
                    val ti = ai * c - ar * s
                    re[jr] = re[j] - tr
                    im[jr] = im[j] - ti
                    re[j] += tr
                    im[j] += ti
                    k += step
                    j++
                }
                base += len
            }
            len = len shl 1
        }
    }

    companion object {
        private val cache = ConcurrentHashMap<Int, FftPlan>()
        fun of(n: Int): FftPlan = cache.getOrPut(n) { FftPlan(n) }
    }
}

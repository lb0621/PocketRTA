package com.pocketrta.app.dsp

import com.pocketrta.app.data.AverageMode
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Power-domain temporal averaging for a fixed-length vector (one entry per band,
 * or a single overall entry). All arithmetic stays in linear power; callers convert
 * the result to dB afterwards.
 *
 * Exponential:  s[n] = a * x[n] + (1 - a) * s[n - 1],  a = 1 - exp(-dt / tau)
 * Linear:       mean of the last N frames, N = round(window / dt) (clamped 1..MAX_FRAMES)
 * Off:          x[n]
 */
class FrameAverager {
    companion object {
        const val MAX_FRAMES = 256
    }

    private var mode: AverageMode = AverageMode.EXPONENTIAL
    private var size: Int = 0
    private var alpha: Float = 1f
    private var frames: Int = 1

    private var expState = FloatArray(0)
    private var initialized = false

    private var ring: Array<FloatArray> = emptyArray()
    private var ringPos = 0
    private var ringCount = 0
    private var sum = FloatArray(0)

    /** Number of frames currently in the sliding linear window (1..frames). */
    val windowFrames: Int get() = frames

    /** Current exponential smoothing coefficient (1 = no smoothing). */
    val currentAlpha: Float get() = alpha

    /**
     * Reconfigure for a new mode / time constant / window / frame interval / vector size.
     * Existing averaging state is kept only when the mode, window length and vector
     * size are unchanged (e.g. tweaking tau keeps the running exponential state).
     */
    fun configure(mode: AverageMode, tauMs: Int, linearWindowMs: Int, dtSec: Double, size: Int) {
        require(size > 0) { "size must be positive" }
        val safeDt = dtSec.coerceAtLeast(1e-4)
        val newFrames = if (mode == AverageMode.LINEAR) {
            (linearWindowMs / 1000.0 / safeDt).roundToInt().coerceIn(1, MAX_FRAMES)
        } else 1
        val newAlpha = if (mode == AverageMode.EXPONENTIAL) {
            val tau = (tauMs.coerceAtLeast(1)) / 1000.0
            (1.0 - exp(-safeDt / tau)).coerceIn(1e-4, 1.0).toFloat()
        } else 1f

        val structureChanged = mode != this.mode || newFrames != this.frames || size != this.size
        this.mode = mode
        this.size = size
        this.frames = newFrames
        this.alpha = newAlpha
        if (structureChanged) reset()
        ensureStorage()
    }

    fun reset() {
        initialized = false
        ringPos = 0
        ringCount = 0
        if (sum.isNotEmpty()) sum.fill(0f)
    }

    private fun ensureStorage() {
        if (expState.size != size) expState = FloatArray(size)
        if (sum.size != size) sum = FloatArray(size)
        if (ring.size != frames || (ring.isNotEmpty() && ring[0].size != size)) {
            ring = Array(frames) { FloatArray(size) }
            ringPos = 0
            ringCount = 0
            sum.fill(0f)
        }
    }

    /** Averages [raw] into [dest]. Both arrays must have at least [size] entries. */
    fun process(raw: FloatArray, dest: FloatArray) {
        when (mode) {
            AverageMode.OFF -> {
                System.arraycopy(raw, 0, dest, 0, size)
            }

            AverageMode.EXPONENTIAL -> {
                if (!initialized) {
                    System.arraycopy(raw, 0, expState, 0, size)
                    initialized = true
                } else {
                    val a = alpha
                    val k = 1f - a
                    for (i in 0 until size) expState[i] = a * raw[i] + k * expState[i]
                }
                System.arraycopy(expState, 0, dest, 0, size)
            }

            AverageMode.LINEAR -> {
                val slot = ring[ringPos]
                if (ringCount == frames) {
                    for (i in 0 until size) {
                        sum[i] += raw[i] - slot[i]
                    }
                } else {
                    ringCount++
                    for (i in 0 until size) sum[i] += raw[i]
                }
                System.arraycopy(raw, 0, slot, 0, size)
                ringPos = (ringPos + 1) % frames
                val inv = 1f / ringCount.coerceAtLeast(1)
                for (i in 0 until size) {
                    val v = sum[i] * inv
                    dest[i] = if (v.isFinite()) v.coerceAtLeast(0f) else 0f
                }
            }
        }
    }
}

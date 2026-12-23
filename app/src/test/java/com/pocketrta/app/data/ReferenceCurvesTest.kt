package com.pocketrta.app.data

import com.pocketrta.app.dsp.OctaveBands
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.log10

class ReferenceCurvesTest {

    @Test
    fun everyPresetIsZeroAtOneKilohertz() {
        for (p in RefPreset.values()) {
            assertEquals("preset=$p", 0.0, RefCurveMath.relativeDb(p, 1000.0), 1e-9)
        }
    }

    @Test
    fun pinkIsFlatAndWhiteRisesThreeDbPerOctave() {
        for (f in doubleArrayOf(20.0, 100.0, 1000.0, 5000.0, 20000.0)) {
            assertEquals(0.0, RefCurveMath.relativeDb(RefPreset.PINK, f), 1e-9)
        }
        assertEquals(3.0103, RefCurveMath.relativeDb(RefPreset.WHITE, 2000.0), 1e-3)
        assertEquals(-3.0103, RefCurveMath.relativeDb(RefPreset.WHITE, 500.0), 1e-3)
        assertEquals(10.0 * log10(20.0), RefCurveMath.relativeDb(RefPreset.WHITE, 20000.0), 1e-6)
        // 10 octaves from 20 Hz to 20 kHz -> 30 dB for white noise
        val span = RefCurveMath.relativeDb(RefPreset.WHITE, 20000.0) -
            RefCurveMath.relativeDb(RefPreset.WHITE, 20.0)
        assertEquals(10.0 * log10(1000.0), span, 1e-6)
    }

    @Test
    fun harmanStyleRoomCurveShape() {
        // +8 dB bass shelf, smooth-ish return to 0 by 300 Hz
        assertEquals(8.0, RefCurveMath.relativeDb(RefPreset.HARMAN, 20.0), 1e-9)
        assertEquals(8.0, RefCurveMath.relativeDb(RefPreset.HARMAN, 100.0), 1e-9)
        val at200 = RefCurveMath.relativeDb(RefPreset.HARMAN, 200.0)
        assertTrue("200 Hz should stay between 0 and +8 but was $at200", at200 > 2.9 && at200 < 3.0)
        assertEquals(0.0, RefCurveMath.relativeDb(RefPreset.HARMAN, 300.0), 1e-9)
        assertEquals(0.0, RefCurveMath.relativeDb(RefPreset.HARMAN, 800.0), 1e-9)
        // -1 dB/oct above 1 kHz
        assertEquals(-1.0, RefCurveMath.relativeDb(RefPreset.HARMAN, 2000.0), 1e-9)
        assertEquals(-3.0, RefCurveMath.relativeDb(RefPreset.HARMAN, 8000.0), 1e-9)
        assertEquals(-log10(20.0) / log10(2.0), RefCurveMath.relativeDb(RefPreset.HARMAN, 20000.0), 1e-9)
    }

    @Test
    fun xCurveRollsOffThreeDbPerOctaveAboveTwoKilohertz() {
        assertEquals(0.0, RefCurveMath.relativeDb(RefPreset.X_CURVE, 1000.0), 1e-9)
        assertEquals(0.0, RefCurveMath.relativeDb(RefPreset.X_CURVE, 2000.0), 1e-9)
        assertEquals(-3.0, RefCurveMath.relativeDb(RefPreset.X_CURVE, 4000.0), 1e-9)
        assertEquals(-6.0, RefCurveMath.relativeDb(RefPreset.X_CURVE, 8000.0), 1e-9)
        val shelf = -3.0 * kotlin.math.log2(5.0)
        assertEquals(shelf, RefCurveMath.relativeDb(RefPreset.X_CURVE, 10000.0), 1e-9)
        assertEquals(shelf, RefCurveMath.relativeDb(RefPreset.X_CURVE, 20000.0), 1e-9)
        assertEquals(shelf, -6.9658, 1e-3)
    }

    @Test
    fun carStyleCurvesFollowTheirDocumentedAnchors() {
        // 柏林之声风格: warm low end, small dip around 250-500 Hz, lifted presence/air
        assertEquals(6.0, RefCurveMath.relativeDb(RefPreset.BURMESTER, 40.0), 1e-9)
        assertEquals(-0.8, RefCurveMath.relativeDb(RefPreset.BURMESTER, 500.0), 1e-9)
        assertEquals(1.8, RefCurveMath.relativeDb(RefPreset.BURMESTER, 4000.0), 1e-9)
        assertTrue(RefCurveMath.relativeDb(RefPreset.BURMESTER, 500.0) < RefCurveMath.relativeDb(RefPreset.BURMESTER, 250.0))
        assertTrue(RefCurveMath.relativeDb(RefPreset.BURMESTER, 4000.0) > RefCurveMath.relativeDb(RefPreset.BURMESTER, 6300.0) - 0.5)

        // 宝华韦健风格: lighter bass lift, midrange clean, gentle rise above 2 kHz
        assertEquals(3.0, RefCurveMath.relativeDb(RefPreset.BOWERS, 40.0), 1e-9)
        assertEquals(0.0, RefCurveMath.relativeDb(RefPreset.BOWERS, 800.0), 1e-9)
        assertEquals(2.0, RefCurveMath.relativeDb(RefPreset.BOWERS, 20000.0), 1e-9)

        // BOSE 风格: heavy bass shelf, slightly recessed upper mids / treble
        assertEquals(9.0, RefCurveMath.relativeDb(RefPreset.BOSE, 20.0), 1e-9)
        assertEquals(7.0, RefCurveMath.relativeDb(RefPreset.BOSE, 60.0), 1e-9)
        assertTrue(RefCurveMath.relativeDb(RefPreset.BOSE, 4000.0) < 0.0)
        assertEquals(-1.0, RefCurveMath.relativeDb(RefPreset.BOSE, 20000.0), 1e-9)
        assertTrue(
            RefCurveMath.relativeDb(RefPreset.BOSE, 30.0) > RefCurveMath.relativeDb(RefPreset.BURMESTER, 30.0)
        )
    }

    @Test
    fun shapeLevelsMatchBandSetsAndKeepOneKilohertzAnchored() {
        for (denom in OctaveBands.DENOMINATORS) {
            val centers = OctaveBands.forDenominator(denom).centers
            for (p in RefPreset.values()) {
                val shape = RefCurveMath.shapeLevels(p, centers)
                assertEquals(centers.size, shape.size)
                var idx1k = -1
                for (i in centers.indices) if (abs(centers[i] - 1000.0) < 1e-6) idx1k = i
                assertTrue("denom=$denom must include a 1 kHz centre", idx1k >= 0)
                assertEquals("denom=$denom preset=$p", 0f, shape[idx1k], 1e-4f)
                assertTrue(shape.all { it.isFinite() })
            }
        }
        // 1/1 octave set only spans 31.5 Hz..16 kHz, still anchored at 1 kHz
        val low = RefCurveMath.shapeLevels(RefPreset.PINK, OctaveBands.forDenominator(1).centers)
        assertTrue(low.all { it == 0f })
    }

    @Test
    fun liveAtOneKilohertzPicksNearestBand() {
        val centers = doubleArrayOf(20.0, 100.0, 1000.0, 10000.0)
        val levels = floatArrayOf(-80f, -70f, -55.5f, -90f)
        assertEquals(-55.5f, RefCurveMath.liveAt1k(centers, levels)!!, 1e-6f)
        // 1/24 octave centres include exactly 1000 Hz
        val c24 = OctaveBands.forDenominator(24).centers
        val l24 = FloatArray(c24.size) { -60f }
        l24[c24.indexOfFirst { abs(it - 1000.0) < 1e-6 }] = -47f
        assertEquals(-47f, RefCurveMath.liveAt1k(c24, l24)!!, 1e-6f)

        assertNull(RefCurveMath.liveAt1k(DoubleArray(0), FloatArray(0)))
        assertNull(RefCurveMath.liveAt1k(doubleArrayOf(900.0), floatArrayOf(-50f)))
        assertNull(RefCurveMath.liveAt1k(doubleArrayOf(1000.0), floatArrayOf(Float.NaN)))
        assertNotNull(RefCurveMath.liveAt1k(centers, levels))
    }

    @Test
    fun anchorFollowsLiveInAutoModeAndUsesOffsetManually() {
        // auto: live 1 kHz + manual offset on top
        assertEquals(-61f, RefCurveMath.anchorRaw(true, -62.5f, 1.5f), 1e-4f)
        // auto without live data falls back to a visible mid-chart position
        assertEquals(RefCurveMath.FALLBACK_1K_RAW, RefCurveMath.anchorRaw(true, null, 0f), 1e-4f)
        assertEquals(RefCurveMath.FALLBACK_1K_RAW + 3f, RefCurveMath.anchorRaw(true, null, 3f), 1e-4f)
        // manual ignores live completely; offset is the raw 1 kHz position
        assertEquals(-70f, RefCurveMath.anchorRaw(false, -62.5f, -70f), 1e-4f)
        // out-of-range or non-finite offsets are clamped
        assertEquals(RefCurveMath.OFFSET_MAX, RefCurveMath.anchorRaw(false, null, 999f), 1e-4f)
        assertEquals(RefCurveMath.OFFSET_MIN, RefCurveMath.anchorRaw(false, null, -999f), 1e-4f)
        // non-finite offset behaves like 0 dB
        assertEquals(-50f, RefCurveMath.anchorRaw(true, -50f, Float.NaN), 1e-4f)
        assertEquals(floatArrayOf(0f)[0], RefCurveMath.clampOffset(Float.NaN), 0f)
    }

    @Test
    fun sliderMappingRoundTripsAndClamps() {
        assertEquals(400, RefCurveMath.sliderProgress(0f))
        assertEquals(0, RefCurveMath.sliderProgress(-999f))
        assertEquals(RefCurveMath.SLIDER_MAX, RefCurveMath.sliderProgress(999f))
        assertEquals(0f, RefCurveMath.offsetForProgress(400), 1e-4f)
        assertEquals(RefCurveMath.OFFSET_MIN, RefCurveMath.offsetForProgress(0), 1e-4f)
        assertEquals(RefCurveMath.OFFSET_MAX, RefCurveMath.offsetForProgress(9999), 1e-4f)
        for (v in floatArrayOf(-200f, -150.5f, -100.5f, -63f, -0.5f, 0f, 12.5f, 40f)) {
            val p = RefCurveMath.sliderProgress(v)
            assertEquals("offset=$v", v, RefCurveMath.offsetForProgress(p), 1e-3f)
        }
    }

    @Test
    fun presetIdsAreUniqueAndLookupWorks() {
        assertEquals(RefPreset.values().size, RefPreset.values().map { it.id }.toSet().size)
        assertEquals(RefPreset.HARMAN, RefPreset.byId("harman"))
        assertNull(RefPreset.byId("nope"))
        assertEquals(3, RefGroup.values().size)
        assertEquals(7, RefPreset.values().size)
    }
}

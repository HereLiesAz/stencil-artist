package com.hereliesaz.stencilartist.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DetailTest {
    private val n = 48
    private val all = BooleanArray(n * n) { true }

    /** A broad ramp with a one-cell checker ripple of amplitude 0.04 on top. */
    private fun rippledRamp() = FloatArray(n * n) { i ->
        val x = i % n; val y = i / n
        .3f + .4f * x / (n - 1) + if ((x + y) % 2 == 0) .02f else -.02f
    }

    private fun ripple(v: FloatArray): Float {
        var sum = 0f
        for (y in 4 until n - 4) for (x in 4 until n - 4) {
            val i = y * n + x
            sum += abs(v[i] - (v[i - 1] + v[i + 1] + v[i - n] + v[i + n]) / 4f)
        }
        return sum
    }

    @Test fun detailZeroReturnsTheInput() {
        val input = rippledRamp()
        assertContentEquals(input, DepthSmoothing.sharpenDetail(input, all, n, n, 0f))
    }

    @Test fun smallFeaturesAreSharpened() {
        val input = rippledRamp()
        assertTrue(ripple(DepthSmoothing.sharpenDetail(input, all, n, n, 1f)) > ripple(input) * 1.5f)
    }

    /** Row-averaged profile, then a 4-cell box average along x: the broad form, with the one-cell ripple gone. */
    private fun broadProfile(v: FloatArray): FloatArray {
        val row = FloatArray(n) { x -> (0 until n).map { y -> v[y * n + x] }.average().toFloat() }
        return FloatArray(n) { x ->
            val lo = maxOf(0, x - 2); val hi = minOf(n - 1, x + 2)
            (lo..hi).map { row[it] }.average().toFloat()
        }
    }

    @Test fun broadFormsKeepTheirShape() {
        val input = rippledRamp()
        val out = DepthSmoothing.sharpenDetail(input, all, n, n, 1f)
        val before = broadProfile(input); val after = broadProfile(out)
        // Across the whole interior (the border is edge-affected), the broad profile stays close to the input.
        for (x in 6 until n - 6) assertEquals(before[x], after[x], .03f, "broad profile drifted at x=$x")
    }

    @Test fun maskedCellsAreUntouchedAndStayInRange() {
        val input = rippledRamp()
        val mask = BooleanArray(n * n) { it % n >= 8 }
        val out = DepthSmoothing.sharpenDetail(input, mask, n, n, 1f)
        for (i in input.indices) {
            if (!mask[i]) assertEquals(input[i], out[i])
            assertTrue(out[i] in 0f..1f)
        }
    }

    @Test fun tinyGridsAreLeftAlone() {
        val m = DepthSmoothing.MIN_DETAIL_GRID - 1
        val input = FloatArray(m * m) { (it % 7) / 7f }
        assertContentEquals(input, DepthSmoothing.sharpenDetail(input, BooleanArray(m * m) { true }, m, m, 1f))
    }

    @Test fun lightingDetailIsBoundedAndOnByDefault() {
        assertEquals(.5f, LightingParams().detail)
        LightingParams(detail = 1f)
        kotlin.test.assertFailsWith<IllegalArgumentException> { LightingParams(detail = 1.1f) }
    }
}

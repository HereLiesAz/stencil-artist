package com.hereliesaz.stencilartist.core

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue

class DepthSmoothingTest {
    private val n = 64
    private val mask = BooleanArray(n * n) { true }
    private val weight = FloatArray(n * n) { 1f }

    /** Deterministic noisy, stair-stepped ramp. */
    private fun noisyRamp(): FloatArray {
        var seed = 12345
        return FloatArray(n * n) { i ->
            seed = seed * 1103515245 + 12345
            val noise = ((seed ushr 16) and 0x7FFF) / 32767f - .5f
            val ramp = .2f + .5f * (i % n) / (n - 1)
            (floor(ramp / .06f) * .06f + noise * .04f).coerceIn(0f, 1f)
        }
    }

    private fun smooth(d: FloatArray, strength: Float = 1f) =
        DepthSmoothing.smooth(d, weight, n, n, 4, DepthSmoothing.epsilon(strength))

    /** Mean angle (radians) between horizontally/vertically neighbouring unit normals. */
    private fun meanNormalStep(depth: FloatArray): Float {
        val nm = DepthSmoothing.heightNormals(depth, mask, n, n, 20f)
        var sum = 0f; var count = 0
        fun angle(a: Int, b: Int): Float {
            val dot = nm[a * 3] * nm[b * 3] + nm[a * 3 + 1] * nm[b * 3 + 1] + nm[a * 3 + 2] * nm[b * 3 + 2]
            return acos(dot.coerceIn(-1f, 1f))
        }
        for (y in 0 until n) for (x in 0 until n) {
            if (x + 1 < n) { sum += angle(y * n + x, y * n + x + 1); count++ }
            if (y + 1 < n) { sum += angle(y * n + x, (y + 1) * n + x); count++ }
        }
        return sum / count
    }

    @Test
    fun noisySteppedDepthGivesMeasurablySmootherNormals() {
        val raw = noisyRamp()
        val before = meanNormalStep(raw)
        val after = meanNormalStep(smooth(raw))
        println("normal step before=$before after=$after ratio=${before / after}")
        assertTrue(after * 4f < before, "before=$before after=$after")
    }

    @Test
    fun sharpSubjectBackgroundEdgeSurvives() {
        val noisy = noisyRamp()
        val d = FloatArray(n * n) { i -> (if (i % n < n / 2) .15f else .9f) + (noisy[i] - .2f) * .05f }
        val out = smooth(d)
        val left = out[10 * n + n / 2 - 2]; val right = out[10 * n + n / 2 + 1]
        println("edge step before=${d[10 * n + n / 2 + 1] - d[10 * n + n / 2 - 2]} after=${right - left}")
        assertTrue(right - left > .6f, "edge collapsed: ${right - left}")
        assertTrue(abs(out[10 * n + 5] - .15f) < .05f && abs(out[10 * n + 58] - .9f) < .05f)
    }

    @Test
    fun backgroundDepthNeverLeaksIntoMaskedSubject() {
        val d = FloatArray(n * n) { if (it % n < n / 2) .5f else 1f }
        val w = FloatArray(n * n) { if (it % n < n / 2) 1f else 0f }
        val out = DepthSmoothing.smooth(d, w, n, n, 4, DepthSmoothing.epsilon(1f))
        for (i in d.indices) if (w[i] > 0f) assertTrue(abs(out[i] - .5f) < 1e-4f)
    }

    @Test
    fun smoothingIsDeterministicAndStrengthZeroIsIdentity() {
        val raw = noisyRamp()
        assertContentEquals(smooth(raw), smooth(raw))
        val image = RgbaImage(n, n, IntArray(n * n) { 0xFF808080.toInt() })
        val p = LightingParams(enabled = true, smoothing = 0f)
        val a = DepthLighting.relight(image, raw, p).pixels
        assertContentEquals(a, DepthLighting.relight(image, raw, p).pixels)
        assertContentEquals(DepthSmoothing.smooth(raw, weight, n, n, 0, 1f), raw)
    }

    @Test
    fun smoothedExtrusionRendersDeterministicallyAndStaysInsideTheSilhouette() {
        val src = RgbaImage(n, n, IntArray(n * n) { if (it % n in 8..55) 0xFF9090A0.toInt() else 0 })
        val depth = noisyRamp()
        val light = LightingParams(enabled = true, depthStrength = 6f)
        val a = ReliefScene.prepare(src, depth, light).renderSource(light)
        val b = ReliefScene.prepare(src, depth, light).renderSource(light)
        assertContentEquals(a.pixels, b.pixels)
        for (i in src.pixels.indices) assertTrue((a.pixels[i] ushr 24) == (src.pixels[i] ushr 24))
    }
}

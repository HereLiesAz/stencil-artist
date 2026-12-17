package com.hereliesaz.stencilartist.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * P3.7 pipeline invariants: the no-depth fallback is the identity, source alpha survives lighting and
 * separation, the source-camera render does not depend on any orbit, and separating the same picture twice
 * (a locked palette) gives the same plan regardless of what else was computed in between.
 */
class PipelineInvariantTest {
    private val w = 24
    private val h = 16

    /** Asymmetric picture with a transparent notch and three flat colours. */
    private fun picture(): RgbaImage = RgbaImage(w, h, IntArray(w * h) { i ->
        val x = i % w; val y = i / w
        when {
            x < 3 && y < 4 -> 0
            x < 10 -> 0xFF202020.toInt()
            y < 8 -> 0xFFCC3300.toInt()
            else -> 0xFF33AA66.toInt()
        }
    })

    @Test
    fun noDepthFallbackIsIdentity() {
        val image = picture()
        assertSame(image, DepthLighting.relight(image, FloatArray(w * h), LightingParams(enabled = false)))
        assertSame(image, DepthLighting.relight(image, FloatArray(w * h) { .5f }, LightingParams(enabled = true, depthStrength = 0f)))
    }

    @Test
    fun sourceAlphaSurvivesLightingAndSeparation() {
        val image = picture()
        val depth = FloatArray(w * h) { (it % w).toFloat() / w }
        val lit = DepthLighting.relight(image, depth, LightingParams(enabled = true))
        for (i in image.pixels.indices) {
            assertEquals(image.pixels[i] ushr 24 == 0, lit.pixels[i] ushr 24 == 0, "alpha changed at $i")
        }
        val result = assertNotNull(ColorSeparator.separate(image, ColorParams(sheets = 3, smoothing = 1, closing = 1)))
        val rendered = result.separation.render()
        for (y in 0 until 4) for (x in 0 until 3) assertEquals(0, rendered[y * w + x] ushr 24, "transparent notch painted at $x,$y")
        assertTrue(rendered.count { it ushr 24 != 0 } > 0)
    }

    @Test
    fun sourceRenderIgnoresOrbit() {
        val image = picture()
        val depth = FloatArray(w * h) { (it / w).toFloat() / h }
        val light = LightingParams(enabled = true)
        val scene = ReliefScene.prepare(image, depth, light)
        val first = scene.renderSource(light).pixels.copyOf()
        scene.renderOrbit(light, 40f, 20f)
        scene.renderOrbit(light, -70f, -10f, shadowOnly = true)
        assertContentEquals(first, scene.renderSource(light).pixels)
    }

    @Test
    fun repeatedSeparationIsIndependentOfInterleavedWork() {
        val image = picture()
        val params = ColorParams(sheets = 3, smoothing = 1, closing = 1)
        val a = assertNotNull(ColorSeparator.separate(image, params)).separation
        ColorSeparator.separate(image, ColorParams(sheets = 2), progressive = true)
        DepthLighting.relight(image, FloatArray(w * h) { .3f }, LightingParams(enabled = true))
        val b = assertNotNull(ColorSeparator.separate(image, params)).separation
        assertEquals(a.sheets, b.sheets)
        assertContentEquals(a.render(), b.render())
        assertEquals(StencilPackManifest.encode(a), StencilPackManifest.encode(b))
    }
}

package com.hereliesaz.stencilartist.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Protected areas: marked with the brush, then spared by the depth filter, the layer smoothing and the bridges. */
class ProtectedAreasTest {
    private fun flat(w: Int, h: Int, argb: Int = 0xFF808080.toInt()) = RgbaImage(w, h, IntArray(w * h) { argb })
    private fun stroke(x: Float, y: Float, r: Float, protect: Boolean = true) = MaskStroke(listOf(MaskPoint(x, y)), r, restore = protect)

    @Test fun aBrushProtectsAndALaterBrushUnprotects() {
        val img = flat(20, 20)
        assertNull(ProtectedAreas.mask(img, emptyList()), "nothing marked, nothing protected")
        val marked = assertNotNull(ProtectedAreas.mask(img, listOf(stroke(10f, 10f, 3f))))
        assertTrue(marked[10 * 20 + 10]); assertFalse(marked[0])
        assertNull(ProtectedAreas.mask(img, listOf(stroke(10f, 10f, 3f), stroke(10f, 10f, 6f, protect = false))), "the last stroke wins")
    }

    @Test fun originalRegionSurvivesCropAndAppearanceChanges() {
        val source = RgbaImage(4, 1, intArrayOf(0xFF101010.toInt(), 0xFF202020.toInt(), -1, -1))
        val region = MaskStroke(listOf(MaskPoint(0f, 0f)), 1f, true, region = true)
        val guard = assertNotNull(ProtectedAreas.mask(source, listOf(region)))
        assertContentEquals(booleanArrayOf(true, true, false, false), guard)
        // The seed is clipped out, but the surviving part is still protected.
        assertContentEquals(booleanArrayOf(true, false, false), Framing.crop(guard, 4, CropRect(1, 0, 4, 1)))
    }

    @Test fun protectedDepthIsNotSmoothedOver() {
        val n = 40
        val image = flat(n, n)
        val ripple = FloatArray(n * n) { .5f + if ((it % n + it / n) % 2 == 0) .01f else -.01f }
        val light = LightingParams(enabled = true, depthStrength = 8f, elevation = 40f)
        val all = BooleanArray(n * n) { true }
        val smoothed = DepthLighting.relight(image, ripple, light)
        val kept = DepthLighting.relight(image, ripple, light, protect = all)
        assertContentEquals(DepthLighting.relight(image, ripple, light.copy(smoothing = 0f)).pixels, kept.pixels, "protected means raw depth")
        assertFalse(smoothed.pixels.contentEquals(kept.pixels), "the filter changes unprotected depth")
        assertContentEquals(smoothed.pixels, DepthLighting.relight(image, ripple, light, protect = BooleanArray(n * n)).pixels, "an empty mask protects nothing")
    }

    @Test fun aProtectedAreaGetsTheFinestRelief() {
        val size = 400
        val depth = FloatArray(size * size) { .5f }
        val light = LightingParams(enabled = true)
        val plain = ReliefScene.prepare(flat(size, size), depth, light)
        val guarded = ReliefScene.prepare(flat(size, size), depth, light, protect = BooleanArray(size * size) { it == 5 })
        assertTrue(guarded.meshVertexCount > plain.meshVertexCount * 3, "${plain.meshVertexCount} -> ${guarded.meshVertexCount}")
    }

    @Test fun closingDoesNotFillAProtectedGap() {
        // A light field with one dark pixel: closing the light sheet fills the gap, unless the gap is protected.
        val n = 21
        val centre = 10 * n + 10
        val image = RgbaImage(n, n, IntArray(n * n) { if (it == centre) 0xFF141414.toInt() else 0xFFC8C8C8.toInt() })
        val params = TonalParams(sheets = 2, smoothing = 1, closing = 3, bias = 0, base = Base.DARK)
        val filled = assertNotNull(TonalSeparator.separate(image, params)).separation
        assertEquals(1, filled.index[centre], "closing fills a one-pixel gap")
        val spared = assertNotNull(TonalSeparator.separate(image, params, protect = BooleanArray(n * n) { it == centre })).separation
        assertEquals(0, spared.index[centre], "a protected gap stays open")
        assertEquals(1, spared.index[centre + 3], "everything else is unchanged")
    }

    @Test fun protectedDetailTakesPartInChoosingTheThreshold() {
        // A dark 5x5 block on a light field: heavy smoothing erases it from the histogram, so without protection both
        // land on one sheet. Protected, its own tone counts and it gets a sheet of its own.
        val n = 21
        val block = { i: Int -> i % n in 8..12 && i / n in 8..12 }
        val image = RgbaImage(n, n, IntArray(n * n) { if (block(it)) 0xFF141414.toInt() else 0xFFC8C8C8.toInt() })
        val params = TonalParams(sheets = 2, smoothing = 9, closing = 1, bias = 0, base = Base.LIGHT)
        val plain = assertNotNull(TonalSeparator.separate(image, params)).separation
        val spared = assertNotNull(TonalSeparator.separate(image, params, protect = BooleanArray(n * n) { block(it) })).separation
        val centre = 10 * n + 10
        assertEquals(plain.index[0], plain.index[centre], "unprotected, the block is smoothed away")
        assertTrue(spared.index[centre] != spared.index[0], "protected, the block keeps its own sheet")
    }

    @Test fun oneStrayDepthValueDoesNotHideARealEdge() {
        val n = 20
        val image = RgbaImage(n, n, IntArray(n * n) { 0xFF808080.toInt() })
        val depth = FloatArray(n * n) { if (it % n < 10) .3f else .44f }
        depth[0] = 0f; depth[n * n - 1] = 1f
        val edge = assertNotNull(ProtectedAreas.depthEdges(image, depth))
        assertTrue(edge[5 * n + 9] && edge[5 * n + 10], "the step is measured against the subject's spread, not the outliers'")
    }

    @Test fun aDepthJumpIsAnEdgeTheLayersKeep() {
        val n = 20
        val image = RgbaImage(n, n, IntArray(n * n) { 0xFF808080.toInt() })
        val step = FloatArray(n * n) { if (it % n < 10) .1f else .9f }
        val edge = ProtectedAreas.depthEdges(image, step)!!
        assertTrue(edge[9] && edge[10], "both sides of the jump")
        assertFalse(edge[0] || edge[n - 1], "far from the jump nothing is kept")
        assertNull(ProtectedAreas.depthEdges(image, FloatArray(n * n) { (it % n) / 400f }), "a gentle slope has no edge")
        assertNull(ProtectedAreas.depthEdges(image, FloatArray(n * n) { .5f }), "flat has none")
    }

    @Test
    fun aNearObjectUnderTwoPercentOfTheSubjectStillHasEdges() {
        val n = 40
        val image = RgbaImage(n, n, IntArray(n * n) { 0xFF808080.toInt() })
        // 25 pixels of 1600.
        val depth = FloatArray(n * n) { if (it % n in 10..14 && it / n in 10..14) .9f else .2f }
        val edge = assertNotNull(ProtectedAreas.depthEdges(image, depth))
        assertTrue(edge[12 * n + 9] && edge[12 * n + 10] && edge[9 * n + 12] && edge[10 * n + 12])
        assertFalse(edge[0] || edge[12 * n + 12])
        val stray = FloatArray(n * n) { if (it == 12 * n + 12) .9f else .2f }
        assertNull(ProtectedAreas.depthEdges(image, stray), "one stray value is not an edge")
    }
}

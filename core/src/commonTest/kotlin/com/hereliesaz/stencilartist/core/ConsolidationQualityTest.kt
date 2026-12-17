package com.hereliesaz.stencilartist.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Read-only fidelity measurement: literal expectations on flat, hand-controlled pictures. */
class ConsolidationQualityTest {

    @Test
    fun flatSourceReconstructsExactlyAndKeepsEveryPixelOpaque() {
        val source = flatRegions(distinctColors(4), columns = 2, cell = 8)
        val stencil = assertNotNull(
            ColorSeparator.separate(source, ColorParams(sheets = 4, smoothing = 1, closing = 1), progressive = true),
        ).separation
        val q = ConsolidationQuality.reconstructionError(source, stencil)
        assertEquals(source.width * source.height, q.comparedPixels)
        assertEquals(0, q.alphaMismatch)
        assertTrue(q.meanDeltaE < 1e-6, "distinct flat colours should reproduce exactly: ${q.meanDeltaE}")
        assertEquals(q.meanDeltaE, q.maxDeltaE)
    }

    @Test
    fun transparentHolesMustNotBeCountedAsMatches() {
        val source = RgbaImage(2, 1, intArrayOf(0, 0xFFFF0000.toInt()))
        val painted = Separation.fromMasks(2, 1, listOf(Sheet(0xFFFF0000.toInt())), listOf(booleanArrayOf(false, true)))
        val q = ConsolidationQuality.reconstructionError(source, painted)
        assertEquals(0, q.alphaMismatch)
        assertEquals(1, q.comparedPixels)
        val wrongHole = Separation.fromMasks(2, 1, listOf(Sheet(0xFFFF0000.toInt())), listOf(booleanArrayOf(true, true)))
        assertEquals(1, ConsolidationQuality.reconstructionError(source, wrongHole).alphaMismatch)
    }

    @Test
    fun partialOpacityMismatchIsNotSilentlyCountedAsExactReconstruction() {
        val original = RgbaImage(2, 1, intArrayOf(0x80FFFFFF.toInt(), 0))
        val candidate = RgbaImage(2, 1, intArrayOf(-1, 0))
        val q = ConsolidationQuality.reconstructionError(original, candidate)
        assertEquals(1, q.alphaMismatch)
        assertEquals(1, q.comparedPixels)
        assertEquals(0.0, q.meanDeltaE)
    }

    @Test
    fun progressiveAndLegacyAreMeasuredAgainstTheSameSource() {
        val source = flatRegions(distinctColors(5), columns = 2, cell = 10)
        fun separate(progressive: Boolean) = assertNotNull(
            ColorSeparator.separate(source, ColorParams(sheets = 3), progressive = progressive),
        ).separation
        val first = ConsolidationQuality.compare(source, separate(true), separate(false))
        val second = ConsolidationQuality.compare(source, separate(true), separate(false))
        assertEquals(first.progressive.meanDeltaE, second.progressive.meanDeltaE)
        assertEquals(first.legacy.meanDeltaE, second.legacy.meanDeltaE)
        assertEquals(first.progressiveIsNoWorse, second.progressiveIsNoWorse)
    }
}

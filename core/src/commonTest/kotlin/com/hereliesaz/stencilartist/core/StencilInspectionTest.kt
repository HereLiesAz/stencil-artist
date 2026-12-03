package com.hereliesaz.stencilartist.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class StencilInspectionTest {
    private val paint = Sheet(0xFF111111.toInt())

    @Test
    fun closedRingReportsOneIslandAndDoesNotChangeCut() {
        val cut = BooleanArray(81) { i ->
            val x = i % 9; val y = i / 9
            x in 2..6 && y in 2..6 && (x == 2 || x == 6 || y == 2 || y == 6)
        }
        val stencil = Separation.fromMasks(9, 9, listOf(paint), listOf(cut))
        val before = stencil.render(0)
        val result = StencilInspection.inspect(stencil, 0, 90.0, 1.5)
        assertEquals(1, result.islands)
        assertEquals(0, result.fineCuts)
        assertEquals(StencilInspection.DANGER, result.image.pixels[4 * 9 + 4])
        assertEquals(StencilInspection.OPENING, result.image.pixels[2 * 9 + 2])
        assertContentEquals(cut, stencil.mask(0))
        assertContentEquals(before, stencil.render(0))
    }

    @Test
    fun narrowSupportedStockIsFlaggedAtSmallSizeButNotLargeSize() {
        val cut = BooleanArray(35) { i -> i % 7 == 2 || i % 7 == 4 }
        val stencil = Separation.fromMasks(7, 5, listOf(paint), listOf(cut))
        val small = StencilInspection.inspect(stencil, 0, 7.0, 1.5)
        assertEquals(0, small.islands)
        assertEquals(2, small.fineCuts)
        assertEquals(5, small.narrowStockPixels)
        val large = StencilInspection.inspect(stencil, 0, 70.0, 1.5)
        assertEquals(0, large.fineCuts)
        assertEquals(0, large.narrowStockPixels)
        assertEquals(StencilInspection.SAFE, large.image.pixels[3])
        assertEquals(StencilInspection.DANGER, small.image.pixels[3])
    }

    @Test
    fun crossingStockRunsAreCountedOnlyOnce() {
        val cut = BooleanArray(9) { it in setOf(1, 3, 5, 7) }
        val stencil = Separation.fromMasks(3, 3, listOf(paint), listOf(cut))
        assertEquals(1, StencilInspection.inspect(stencil, 0, 3.0, 1.5).narrowStockPixels)
    }

    @Test
    fun independentSheetsAreInspectedRatherThanReconstructedFromFinishedColour() {
        val first = BooleanArray(25)
        val second = BooleanArray(25) { true }
        first[12] = true
        val stencil = Separation.fromMasks(5, 5, listOf(paint, Sheet(0xFFEEEEEE.toInt())), listOf(first, second))
        assertTrue(stencil.index.all { it == 1 })
        val early = StencilInspection.inspect(stencil, 0, 5.0, 1.5)
        val late = StencilInspection.inspect(stencil, 1, 5.0, 1.5)
        assertEquals(1, early.fineCuts)
        assertEquals(StencilInspection.heat(StencilInspection.FINE_DANGER), early.image.pixels[12])
        assertEquals(0, late.fineCuts)
        assertTrue(late.image.pixels.all { it == StencilInspection.OPENING })
    }

    @Test
    fun thinnerBridgesRunHotterThanThickOnes() {
        // Two bridges between openings: 1 px wide (x=2) and 3 px wide (x=6..8), 1 mm per pixel.
        val cut = BooleanArray(12 * 5) { i -> (i % 12) in setOf(1, 3, 5, 9) }
        val stencil = Separation.fromMasks(12, 5, listOf(paint), listOf(cut))
        val image = StencilInspection.inspect(stencil, 0, 12.0, 1.0).image
        assertEquals(StencilInspection.DANGER, image.pixels[2])
        assertEquals(StencilInspection.heat(1f / 3f), image.pixels[6])
        assertTrue(image.pixels[2] != image.pixels[6])
    }

    @Test
    fun diagonalBridgeIsMeasuredAcrossItsNarrowDirection() {
        // A stock band two pixels wide along the diagonal: 2 mm across rows, but only 1.41 mm corner to corner.
        val cut = BooleanArray(64) { i -> (i % 8 - i / 8) !in 0..1 }
        val stencil = Separation.fromMasks(8, 8, listOf(paint), listOf(cut))
        val image = StencilInspection.inspect(stencil, 0, 8.0, 1.5).image
        assertEquals(StencilInspection.DANGER, image.pixels[3 * 8 + 3])
    }

    /** A ~10 mm island in a 1 mm opening ring, joined to the frame through gaps in the ring. */
    private fun heldIsland(gaps: List<Pair<IntRange, Int>>): CutInspection {
        val cut = BooleanArray(900) { i ->
            val x = i % 30; val y = i / 30
            val ring = x in 8..21 && y in 8..21 && !(x in 9..20 && y in 9..20)
            ring && gaps.none { (xs, row) -> y == row && x in xs }
        }
        return StencilInspection.inspect(Separation.fromMasks(30, 30, listOf(paint), listOf(cut)), 0, 30.0, 2.0)
    }

    @Test
    fun islandSecurityGrowsSmoothlyWithEveryBridge() {
        val centre = 14 * 30 + 14
        val one = heldIsland(listOf(13..14 to 8))
        val two = heldIsland(listOf(13..14 to 8, 13..14 to 21))
        val twoPlusThin = heldIsland(listOf(13..14 to 8, 14..14 to 21))
        assertEquals(1, one.weakIslands)
        assertEquals(StencilInspection.SAFE, two.image.pixels[centre])
        // A thin extra bridge still helps; it is never a penalty.
        assertEquals(0, twoPlusThin.weakIslands)
    }

    @Test
    fun capacityHasNoCutoffAndTwoWeakBridgesBeatOneBorderlineBridge() {
        assertTrue(StencilInspection.bridgeCapacityMm(listOf(1.0, 1.0)) > StencilInspection.bridgeCapacityMm(listOf(1.5)))
        assertEquals(0.0, StencilInspection.bridgeCapacityMm(listOf(0.3)))
        assertTrue(StencilInspection.bridgeCapacityMm(listOf(1.01)) > StencilInspection.bridgeCapacityMm(listOf(1.0)))
        assertTrue(StencilInspection.islandSecurity(2.0, 400.0) < StencilInspection.islandSecurity(2.0, 100.0))
    }

    @Test
    fun heatRampRunsGreenThroughYellowToRed() {
        assertEquals(StencilInspection.SAFE, StencilInspection.heat(0f))
        assertEquals(StencilInspection.WATCH, StencilInspection.heat(.5f))
        assertEquals(StencilInspection.DANGER, StencilInspection.heat(1f))
        assertEquals(StencilInspection.heat(1f), StencilInspection.heat(7f))
    }

    @Test
    fun invalidPhysicalDimensionsAndSheetFailExplicitly() {
        val stencil = Separation.fromMasks(1, 1, listOf(paint), listOf(booleanArrayOf(false)))
        assertFailsWith<IllegalArgumentException> { StencilInspection.inspect(stencil, 0, Double.NaN, 1.5) }
        assertFailsWith<IllegalArgumentException> { StencilInspection.inspect(stencil, 0, 10.0, 0.0) }
        assertFailsWith<IllegalArgumentException> { StencilInspection.inspect(stencil, 1, 10.0, 1.5) }
    }
}

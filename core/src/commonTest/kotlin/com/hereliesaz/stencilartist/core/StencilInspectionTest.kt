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
    }

    @Test
    fun aggregateSummaryRetainsOnlyCountsAndSumsEverySheet() {
        val cut = BooleanArray(35) { i -> i % 7 == 2 || i % 7 == 4 }
        val stencil = Separation.fromMasks(7, 5, listOf(paint, Sheet(0xFF222222.toInt())),
            listOf(cut, BooleanArray(35) { false }))
        val one = StencilInspection.inspect(stencil, 0, 7.0, 1.5)
        val summary = StencilInspection.summariseAll(stencil, 7.0, 1.5)
        assertEquals(2, summary.sheets.size)
        assertEquals(one.islands, summary.sheets[0].looseIslands)
        assertEquals(one.fineCuts, summary.sheets[0].fineCuts)
        assertEquals(one.narrowStockPixels, summary.sheets[0].narrowStockPixels)
        assertEquals(0, summary.sheets[1].looseIslands)
        assertEquals(one.islands, summary.looseIslands)
        assertEquals(one.fineCuts, summary.fineCuts)
        assertEquals(one.narrowStockPixels, summary.narrowStockPixels)
        assertContentEquals(cut, stencil.mask(0), "an aggregate must not change committed cuts")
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
    fun diagonalBridgeIsMeasuredAcrossItsNarrowDirection() {
        // A stock band two pixels wide along the diagonal: 2 mm across rows, but only 1.41 mm corner to corner.
        val cut = BooleanArray(64) { i -> (i % 8 - i / 8) !in 0..1 }
        val stencil = Separation.fromMasks(8, 8, listOf(paint), listOf(cut))
        assertTrue(StencilInspection.inspect(stencil, 0, 8.0, 1.5).narrowStockPixels > 0)
        // Horizontal and vertical runs alone see a 2 mm band, which a 1.5 mm minimum accepts.
        assertEquals(0, StencilInspection.inspect(stencil, 0, 8.0, 1.0).narrowStockPixels)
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
    fun islandHeldOnOppositeSidesIsSafeButOneBridgeOrOneSideIsNot() {
        val centre = 14 * 30 + 14
        val one = heldIsland(listOf(14..15 to 8))
        val opposite = heldIsland(listOf(14..15 to 8, 14..15 to 21))
        val sameSide = heldIsland(listOf(12..13 to 8, 16..17 to 8))
        assertEquals(1, one.weakIslands)
        assertEquals(0, opposite.weakIslands)
        assertEquals(StencilInspection.SAFE, opposite.image.pixels[centre])
        assertEquals(1, sameSide.weakIslands)
    }

    /** An outer ring of stock (island B) around an inner island A, each joined through a gap in its 1 px cut ring. */
    private fun nested(outerGaps: List<Pair<IntRange, Int>>): IslandAssessment {
        val cut = BooleanArray(1600) { i ->
            val x = i % 40; val y = i / 40
            val outer = x in 8..31 && y in 8..31 && !(x in 9..30 && y in 9..30)
            val inner = x in 16..23 && y in 16..23 && !(x in 17..22 && y in 17..22)
            val innerGap = y == 16 && x in 19..20
            val outerOpen = outerGaps.any { (xs, row) -> y == row && x in xs }
            (outer && !outerOpen) || (inner && !innerGap)
        }
        return StencilInspection.assessIslands(cut, 40, 40, 40.0)
    }

    @Test
    fun islandHeldThroughAnotherIslandIsOnlyAsStrongAsThatLink() {
        val inner = 19 * 40 + 19
        val strong = nested(listOf(11..16 to 8, 11..16 to 31, 24..29 to 8, 24..29 to 31))
        val weak = nested(listOf(19..20 to 8))
        val strongA = strong.islands[strong.body[inner]]
        val weakA = weak.islands[weak.body[inner]]
        assertTrue(!strongA.anchored && !weakA.anchored)
        assertTrue(strongA.safety > weakA.safety)
    }

    @Test
    fun islandsHungOffAWeaklyHeldIslandDoNotCountAsItsSupport() {
        // 1 mm per pixel. A firmly held ring; inside it block B, with C and D each hung off B by two 5 mm links,
        // and B tied to the ring by one 1 mm thread. Everything B, C and D weigh goes through that thread.
        val n = 200
        val cut = BooleanArray(n * n) { i ->
            val x = i % n; val y = i / n
            var open = x in 6..193 && y in 6..193
            if (x in 20..179 && y in 20..179 && !(x in 32..167 && y in 32..167)) open = false
            val spots = (0 until 8).map { 24 + it * 18 }
            if (spots.any { x in it until it + 5 } && (y in 6..19 || y in 180..193)) open = false
            if (spots.any { y in it until it + 5 } && (x in 6..19 || x in 180..193)) open = false
            if (x in 85..114 && y in 85..114) open = false
            if ((x in 44..76 || x in 123..155) && y in 80..120) open = false
            if ((x in 77..84 || x in 115..122) && (y in 87..91 || y in 108..112)) open = false
            if (x == 99 && y in 32..84) open = false
            open
        }
        val a = StencilInspection.assessIslands(cut, n, n, n.toDouble())
        for ((x, y) in listOf(99 to 99, 60 to 100, 140 to 100)) {
            val island = a.islands[a.body[y * n + x]]
            assertTrue(!island.anchored && island.safety < StencilInspection.SAFETY_HOPELESS, "at $x,$y safety is ${island.safety}")
        }
        assertTrue(a.islands[a.body[25 * n + 99]].safety >= StencilInspection.SAFETY_OK, "the ring itself is firmly held")
    }

    @Test
    fun holdingForceFollowsPosterboardStatics() {
        val board = Posterboard()
        val up = BridgeSupport(1.0, 0.0, -5.0)
        val down = BridgeSupport(1.0, 0.0, 5.0)
        // Opposite bridges cancel the moment and hold the sum of their forces.
        assertEquals(2 * StencilInspection.bridgeForceN(1.0, board), StencilInspection.holdingForceN(listOf(up, down), board), 1e-4)
        // The same bridges side by side are limited by root bending.
        val sideBySide = StencilInspection.holdingForceN(listOf(up, up), board)
        assertTrue(sideBySide < StencilInspection.holdingForceN(listOf(up, down), board) / 10)
        // A lone bridge holds M / d exactly.
        assertEquals(StencilInspection.bridgeMomentNmm(1.0, board) / 5.0, StencilInspection.holdingForceN(listOf(up), board), 1e-4)
        // Two weak 1.0 mm bridges on opposite sides outhold one 1.5 mm bridge; nothing is a cutoff.
        val borderline = StencilInspection.holdingForceN(listOf(BridgeSupport(1.5, 0.0, -5.0)), board)
        assertTrue(StencilInspection.holdingForceN(listOf(up, down), board) > borderline)
        assertTrue(StencilInspection.bridgeForceN(1.01, board) > StencilInspection.bridgeForceN(1.0, board))
        assertEquals(0.0, StencilInspection.bridgeForceN(0.3, board))
        // A small imbalance is absorbed by shifting load between the bridges rather than collapsing the island.
        val skewed = StencilInspection.holdingForceN(listOf(up, BridgeSupport(1.0, 0.0, 6.0)), board)
        assertTrue(skewed > 0.9 * StencilInspection.holdingForceN(listOf(up, down), board))
        // Heavier island, lower safety factor.
        assertTrue(StencilInspection.islandSecurity(5.0, 400.0, board) < StencilInspection.islandSecurity(5.0, 100.0, board))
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

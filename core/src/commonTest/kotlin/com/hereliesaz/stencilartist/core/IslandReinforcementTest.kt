package com.hereliesaz.stencilartist.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IslandReinforcementTest {
    private val paint = Sheet(0xFF111111.toInt())
    private val cover = Sheet(0xFFEEEEEE.toInt())

    /** Sheet 0 cuts a ring round a 12 mm island, joined by one narrow bridge; sheet 1 repaints everything, hiding any change. */
    private fun separation(): Separation {
        val first = BooleanArray(900) { i ->
            val x = i % 30; val y = i / 30
            val ring = x in 8..21 && y in 8..21 && !(x in 9..20 && y in 9..20)
            ring && !(y == 8 && x in 14..15)
        }
        return Separation.fromMasks(30, 30, listOf(paint, cover), listOf(first, BooleanArray(900) { true }))
    }

    private fun safety(separation: Separation): Double {
        val a = StencilInspection.assessIslands(separation.mask(0), 30, 30, 30.0)
        return a.islands[a.body[14 * 30 + 14]].safety
    }

    @Test
    fun weakIslandGetsExtraConcealedBridgesAndTheCompositeIsUnchanged() {
        val before = separation()
        val plain = IslandPlanner.repair(before, minimumBridgePixels = 2)
        assertEquals(0, plain.reinforcedBridges)
        assertContentEquals(before.mask(0), plain.separation.mask(0))
        val plan = IslandPlanner.repair(before, minimumBridgePixels = 2, physicalWidthMm = 30.0)
        assertTrue(plan.reinforcedBridges > 0)
        assertTrue(safety(plan.separation) > 2 * safety(before))
        assertContentEquals(before.render(), plan.separation.render())
    }

    @Test
    fun anIslandNoLaterPaintCanHideIsLeftAlone() {
        val first = BooleanArray(900) { i ->
            val x = i % 30; val y = i / 30
            val ring = x in 8..21 && y in 8..21 && !(x in 9..20 && y in 9..20)
            ring && !(y == 8 && x in 14..15)
        }
        val exposed = Separation.fromMasks(30, 30, listOf(paint), listOf(first))
        val plan = IslandPlanner.repair(exposed, minimumBridgePixels = 2, physicalWidthMm = 30.0)
        assertEquals(0, plan.reinforcedBridges)
        assertContentEquals(first, plan.separation.mask(0))
    }
}

class IslandReinforcementWidthTest {
    @Test
    fun aHeavyIslandGetsABridgeWiderThanThreeMillimetres() {
        // A 30 mm island on a 90 mm sheet, one 2 mm bridge, everything repainted by a later sheet.
        val first = BooleanArray(8100) { i ->
            val x = i % 90; val y = i / 90
            val ring = x in 29..60 && y in 29..60 && !(x in 30..59 && y in 30..59)
            ring && !(y == 29 && x in 44..45)
        }
        val s = Separation.fromMasks(90, 90, listOf(Sheet(0xFF111111.toInt()), Sheet(0xFFEEEEEE.toInt())), listOf(first, BooleanArray(8100) { true }))
        val plan = IslandPlanner.repair(s, minimumBridgePixels = 2, physicalWidthMm = 90.0)
        val a = StencilInspection.assessIslands(plan.separation.mask(0), 90, 90, 90.0)
        val widest = a.islands[a.body[45 * 90 + 45]].bridges.maxOf { it.widthMm }
        assertTrue(widest > 3.0, "widest bridge was $widest mm")
    }
}

class IslandWideningTest {
    @Test
    fun forceLimitedIslandHasItsExistingBridgesWidened() {
        // Two balanced 2 mm bridges hold a 30 mm island too weakly; widening them is enough, and later paint hides it.
        val first = BooleanArray(8100) { i ->
            val x = i % 90; val y = i / 90
            val ring = x in 29..60 && y in 29..60 && !(x in 30..59 && y in 30..59)
            ring && !(y == 29 && x in 44..45) && !(y == 60 && x in 44..45)
        }
        val s = Separation.fromMasks(90, 90, listOf(Sheet(0xFF111111.toInt()), Sheet(0xFFEEEEEE.toInt())), listOf(first, BooleanArray(8100) { true }))
        val plan = IslandPlanner.repair(s, minimumBridgePixels = 2, physicalWidthMm = 90.0)
        assertTrue(plan.widenedBridges > 0)
        assertContentEquals(s.render(), plan.separation.render())
        val before = StencilInspection.assessIslands(first, 90, 90, 90.0)
        val after = StencilInspection.assessIslands(plan.separation.mask(0), 90, 90, 90.0)
        val centre = 45 * 90 + 45
        assertTrue(after.islands[after.body[centre]].safety > before.islands[before.body[centre]].safety)
    }
}

class IslandAdaptationTest {
    /** A base sheet underlies a ring cut in sheet 1; nothing repaints the ring, so any bridge shows the base. */
    private fun separation(base: Int): Separation {
        val ring = BooleanArray(900) { i ->
            val x = i % 30; val y = i / 30
            x in 8..21 && y in 8..21 && !(x in 9..20 && y in 9..20) && !(y == 8 && x in 14..15)
        }
        return Separation.fromMasks(30, 30, listOf(Sheet(base), Sheet(0xFF111111.toInt())), listOf(BooleanArray(900) { true }, ring))
    }

    @Test
    fun layersAdaptWhenTheColourShiftIsSmall() {
        val s = separation(0xFF1A1A1A.toInt())
        val strict = IslandPlanner.repair(s, minimumBridgePixels = 2, physicalWidthMm = 30.0, maxColourShift = 0)
        assertEquals(0, strict.reinforcedBridges + strict.widenedBridges)
        val plan = IslandPlanner.repair(s, minimumBridgePixels = 2, physicalWidthMm = 30.0)
        assertTrue(plan.reinforcedBridges + plan.widenedBridges > 0)
        assertTrue(plan.separation.render().indices.any { plan.separation.render()[it] != s.render()[it] })
    }

    @Test
    fun layersDoNotAdaptWhenTheColourShiftIsLarge() {
        val plan = IslandPlanner.repair(separation(0xFFFFFFFF.toInt()), minimumBridgePixels = 2, physicalWidthMm = 30.0)
        assertEquals(0, plan.reinforcedBridges + plan.widenedBridges)
    }
}

class IslandLendingTest {
    /** Sheet 0 cuts a ring with one bridge gap over bare substrate; sheet 1 is a similar colour and cuts nothing nearby. */
    private fun separation(lenderColour: Int): Separation {
        val ring = BooleanArray(900) { i ->
            val x = i % 30; val y = i / 30
            x in 8..21 && y in 8..21 && !(x in 9..20 && y in 9..20) && !(y == 8 && x in 14..15)
        }
        val lender = BooleanArray(900) { i -> i % 30 < 2 }
        return Separation.fromMasks(30, 30, listOf(Sheet(0xFF111111.toInt()), Sheet(lenderColour)), listOf(ring, lender))
    }

    @Test
    fun aLaterSheetOfSimilarColourPaintsTheBridge() {
        val s = separation(0xFF1A1A1A.toInt())
        val plan = IslandPlanner.repair(s, minimumBridgePixels = 2, physicalWidthMm = 30.0)
        assertTrue(plan.reinforcedBridges + plan.widenedBridges > 0)
        assertTrue(plan.separation.mask(1).count { it } > s.mask(1).count { it })
    }

    @Test
    fun aSheetOfAnotherColourIsNotAskedToPaint() {
        val plan = IslandPlanner.repair(separation(0xFFFFFFFF.toInt()), minimumBridgePixels = 2, physicalWidthMm = 30.0)
        assertEquals(0, plan.reinforcedBridges + plan.widenedBridges)
    }
}

class IslandLendingFitTest {
    private fun separation(lenderColour: Int): Separation {
        val ring = BooleanArray(900) { i ->
            val x = i % 30; val y = i / 30
            x in 8..21 && y in 8..21 && !(x in 9..20 && y in 9..20) && !(y == 8 && x in 14..15)
        }
        val lender = BooleanArray(900) { i -> i % 30 < 2 }
        return Separation.fromMasks(30, 30, listOf(Sheet(0xFF111111.toInt()), Sheet(lenderColour)), listOf(ring, lender))
    }

    @Test
    fun aLenderThatLooksWrongAgainstTheSourceIsNotUsed() {
        // 0x2F is within the allowed shift of 0x11, but the picture there is 0x11: it would look off.
        val s = separation(0xFF2F2F2F.toInt())
        assertTrue(IslandPlanner.repair(s, minimumBridgePixels = 2, physicalWidthMm = 30.0).let { it.reinforcedBridges + it.widenedBridges } > 0)
        val source = RgbaImage(30, 30, IntArray(900) { 0xFF111111.toInt() })
        val plan = IslandPlanner.repair(s, source, minimumBridgePixels = 2, physicalWidthMm = 30.0)
        assertEquals(0, plan.reinforcedBridges + plan.widenedBridges)
    }
}

/** One correction can build on another; the colour shift is measured from the finished picture, so shifts never add up. */
class IslandAccumulatedShiftTest {
    private fun grey(v: Int) = Sheet((0xFF shl 24) or (v shl 16) or (v shl 8) or v)

    /** A 1 px square ring from [lo] to [hi] with a 2 px gap at [gap] on one side. */
    private fun ring(lo: Int, hi: Int, side: Char, gap: Int) = BooleanArray(900) { i ->
        val x = i % 30; val y = i / 30
        val open = when (side) {
            'T' -> y == lo && x in gap..gap + 1
            'B' -> y == hi && x in gap..gap + 1
            'L' -> x == lo && y in gap..gap + 1
            else -> x == hi && y in gap..gap + 1
        }
        x in lo..hi && y in lo..hi && !(x in lo + 1 until hi && y in lo + 1 until hi) && !open
    }

    private fun assertWithinShift(separation: Separation) {
        val before = separation.render()
        // Repair itself refuses (throws) a change beyond the allowed shift.
        val plan = IslandPlanner.repair(separation, minimumBridgePixels = 2, physicalWidthMm = 30.0)
        assertTrue(plan.reinforcedBridges + plan.widenedBridges > 0)
        val after = plan.separation.render()
        for (i in before.indices) {
            val d = (before[i] and 255) - (after[i] and 255)
            assertTrue(3 * d * d <= IslandPlanner.ADAPT_SHIFT, "pixel $i moved by $d")
        }
    }

    @Test
    fun revealingTheSheetBelowIsJudgedAgainstWhatThePixelShowed() {
        assertWithinShift(Separation.fromMasks(30, 30, listOf(grey(0x4E), grey(0x24), grey(0x32)),
            listOf(BooleanArray(900) { true }, ring(9, 20, 'T', 17), ring(8, 21, 'R', 11))))
    }

    @Test
    fun lendingOnIsJudgedAgainstWhatThePixelShowed() {
        assertWithinShift(Separation.fromMasks(30, 30, listOf(grey(0x4E), grey(0x40), grey(0x24)),
            listOf(ring(8, 21, 'R', 10), ring(9, 20, 'T', 11), ring(7, 22, 'R', 19))))
    }
}

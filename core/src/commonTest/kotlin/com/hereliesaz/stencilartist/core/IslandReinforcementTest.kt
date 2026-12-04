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

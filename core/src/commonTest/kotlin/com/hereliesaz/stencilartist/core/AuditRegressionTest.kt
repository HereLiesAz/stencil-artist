package com.hereliesaz.stencilartist.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** One test per audit finding in separation and geometry; each failed before its fix. */
class AuditRegressionTest {
    private val black = Sheet(0xFF000000.toInt())
    private val white = Sheet(0xFFFFFFFF.toInt())

    /**
     * Two islands side by side inside one cut rectangle, each tied to the sheet at its own outer end and
     * to the other across the divider, at 1 mm per pixel.
     */
    private fun linkedPair(): BooleanArray = BooleanArray(60 * 30) { i ->
        val x = i % 60; val y = i / 60
        val outline = x in 10..50 && y in 8..21 && (x == 10 || x == 50 || y == 8 || y == 21)
        val divider = x == 30 && y in 8..21
        val gap = y in 14..15 && (x == 10 || x == 30 || x == 50)
        (outline || divider) && !gap
    }

    @Test
    fun linkedIslandsAnchoredAtOppositeEndsHoldEachOther() {
        val assessment = StencilInspection.assessIslands(linkedPair(), 60, 30, 60.0)
        val left = assessment.islands[assessment.body[14 * 60 + 20]]
        val right = assessment.islands[assessment.body[14 * 60 + 40]]
        assertTrue(!left.anchored && !right.anchored && left.id != right.id)
        assertTrue(left.safety >= StencilInspection.SAFETY_OK, "left ${left.safety}")
        assertTrue(right.safety >= StencilInspection.SAFETY_OK, "right ${right.safety}")
        val stencil = Separation.fromMasks(60, 30, listOf(black, white), listOf(linkedPair(), BooleanArray(60 * 30) { true }))
        val plan = IslandPlanner.repair(stencil, minimumBridgePixels = 2, physicalWidthMm = 60.0)
        assertEquals(0, plan.reinforcedBridges + plan.widenedBridges, "no needless bridges")
    }

    /** Inputs that made the planner refuse its own result, losing the whole stencil. */
    @Test
    fun aBentSlitIsAFineCutHoweverLargeItsBoundingBox() {
        val w = 20
        val slit = BooleanArray(w * w) { val x = it % w; val y = it / w; (x == 4 && y in 4..15) || (y == 15 && x in 4..15) }
        val inspection = StencilInspection.inspect(Separation.fromMasks(w, w, listOf(black), listOf(slit)), 0, 20.0, 1.5)
        assertEquals(1, inspection.fineCuts)
        assertEquals(1, StencilPrintTips.detect(slit, w, w, 20.0).count { it.kind == PrintTipKind.FINE_CUT })
        val block = BooleanArray(w * w) { it % w in 4..15 && it / w in 4..15 }
        assertEquals(0, StencilInspection.inspect(Separation.fromMasks(w, w, listOf(black), listOf(block)), 0, 20.0, 1.5).fineCuts)
    }
}

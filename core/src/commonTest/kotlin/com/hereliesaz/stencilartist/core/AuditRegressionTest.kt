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
    fun adaptationsNeverAddUpToAChangeThePlannerRejects() {
        for (seed in listOf(698765, 1346015)) {
            val r = Random(seed)
            val w = 8 + r.nextInt(10); val h = 8 + r.nextInt(10); val s = 2 + r.nextInt(4)
            val step = 20 + r.nextInt(30)
            fun grey() = (r.nextInt(5) * step).let { 0xFF000000.toInt() or (it shl 16) or (it shl 8) or it }
            val sheets = List(s) { Sheet(grey()) }
            val masks = List(s) {
                val m = BooleanArray(w * h) { r.nextInt(12) == 0 }
                repeat(1 + r.nextInt(5)) {
                    val x0 = r.nextInt(w); val y0 = r.nextInt(h); val x1 = x0 + r.nextInt(w - x0); val y1 = y0 + r.nextInt(h - y0)
                    val ring = r.nextBoolean()
                    for (y in y0..y1) for (x in x0..x1) if (!ring || x == x0 || x == x1 || y == y0 || y == y1) m[y * w + x] = true
                }
                m
            }
            val source = if (r.nextBoolean()) {
                val g = IntArray(3) { grey() }
                RgbaImage(w, h, IntArray(w * h) { g[r.nextInt(3)] })
            } else null
            val plan = IslandPlanner.repair(Separation.fromMasks(w, h, sheets, masks), source,
                minimumBridgePixels = 1 + r.nextInt(3), physicalWidthMm = 10.0 + r.nextInt(400))
            assertEquals(w * h, plan.separation.index.size)
        }
    }

    @Test
    fun aCorrectionNeverRepaintsProtectedDetail() {
        val w = 9
        val ring = BooleanArray(w * w)
        val partial = BooleanArray(w * w)
        for (y in 2..6) for (x in 2..6) if (x == 2 || x == 6 || y == 2 || y == 6) ring[y * w + x] = true
        for (y in 3..5) for (x in 3..5) if (x != 4 || y != 4) partial[y * w + x] = true
        val image = RgbaImage(w, w, IntArray(w * w) { if (it % w in 3..5 && it / w in 3..5) white.color else black.color })
        val original = Separation.fromMasks(w, w, listOf(black, white), listOf(ring, partial))
        assertEquals(1, IslandPlanner.repair(original, source = image).sourceGuidedIslands)
        val protect = BooleanArray(w * w) { it == 4 * w + 4 }
        val plan = IslandPlanner.repair(original, source = image, protect = protect)
        assertEquals(0, plan.sourceGuidedIslands)
        assertEquals(2, plan.unresolved, "both sheets' islands are left and reported")
        assertContentEquals(original.render(), plan.separation.render())
    }

    @Test
    fun theCutOutKeepsThePicturesOwnTransparency() {
        val image = RgbaImage(3, 1, intArrayOf(0x80112233.toInt(), 0x00445566, 0xFF778899.toInt()))
        val cut = Saliency.cutOut(image, floatArrayOf(1f, 1f, 1f))!!
        assertContentEquals(image.pixels, cut.pixels)
    }

    @Test
    fun theLastToneAlwaysHasALevel() {
        val histogram = IntArray(256).also { it[255] = 500 }
        for (count in listOf(2, 3, 8, 256)) {
            val t = Tones.thresholds(histogram, count)!!
            assertTrue(t.last() <= 254, "$count tones: ${t.toList().takeLast(3)}")
            for (i in 1 until t.size) assertTrue(t[i - 1] < t[i])
        }
    }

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

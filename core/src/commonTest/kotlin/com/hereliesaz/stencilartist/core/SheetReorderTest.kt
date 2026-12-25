package com.hereliesaz.stencilartist.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SheetReorderTest {
    private val w = 30
    private val h = 30
    private val dark = 0xFF101010.toInt()
    private val red = 0xFFCC0000.toInt()
    private val blue = 0xFF0000CC.toInt()

    private fun square(x0: Int, y0: Int, x1: Int, y1: Int) = BooleanArray(w * h) { val x = it % w; val y = it / w; x in x0..x1 && y in y0..y1 }

    private fun stencil() = Separation.fromMasks(
        w, h, listOf(Sheet(dark), Sheet(red), Sheet(blue)),
        listOf(square(0, 0, 19, 19), square(10, 10, 24, 24), square(26, 0, 29, 3)),
    )

    @Test fun orderMovesOneLayer() {
        assertEquals(listOf(1, 2, 0), SheetReorder.order(3, 0, 2))
        assertEquals(listOf(2, 0, 1), SheetReorder.order(3, 2, 0))
    }

    @Test fun fixedMaskReorderKeepsEveryOpeningAndCountsOverlapChange() {
        val s = stencil()
        val before = s.render().copyOf()
        val preview = SheetReorder.preview(s, 1, 0)
        // Openings are carried unchanged, only their order moves.
        assertContentEquals(s.mask(1), preview.reordered.mask(0))
        assertContentEquals(s.mask(0), preview.reordered.mask(1))
        assertContentEquals(s.mask(2), preview.reordered.mask(2))
        // Overlap 10..19 x 10..19 = 100 pixels flips from red to dark; nothing else changes.
        assertEquals(100, preview.changedPixels)
        assertEquals(dark, preview.reordered.render()[15 * w + 15])
        // The input separation is untouched.
        assertContentEquals(before, s.render())
    }

    @Test fun disjointLayerReorderChangesNothingVisible() {
        assertEquals(0, SheetReorder.preview(stencil(), 2, 0).changedPixels)
    }

    @Test fun movingTheCoveringLayerFirstExposesEveryConcealedBridgePixel() {
        val ring = BooleanArray(w * h) {
            val x = it % w; val y = it / w
            x in 8..21 && y in 8..21 && !(x in 9..20 && y in 9..20) && !(x in 14..15 && (y == 8 || y == 21))
        }
        val s = Separation.fromMasks(w, h, listOf(Sheet(dark), Sheet(red)), listOf(ring, square(0, 0, 29, 14)))
        val concealed = DiagnosticOverlays.bridges(s, 0, 30.0).pixels.count { it == DiagnosticOverlays.BRIDGE_CONCEALED }
        assertTrue(concealed > 0)
        // The red sheet has no island of its own, so only the dark sheet's bridges change state.
        assertEquals(concealed, SheetReorder.preview(s, 1, 0, physicalWidthMm = 30.0).bridgeVisibilityChanges)
    }

    @Test fun bridgeVisibilityIsReportedWhenAssessed() {
        val preview = SheetReorder.preview(stencil(), 1, 0, physicalWidthMm = 300.0)
        assertNotNull(preview.bridgeVisibilityChanges)
        assertEquals(null, SheetReorder.preview(stencil(), 1, 0).bridgeVisibilityChanges)
    }
}

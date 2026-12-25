package com.hereliesaz.stencilartist.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Audit fixes that added a parameter: protected detail in the stylers, and a kept paint order. */
class AuditApiRegressionTest {
    private val black = Sheet(0xFF000000.toInt())
    private val grey = Sheet(0xFF808080.toInt())

    private fun ramp(w: Int, h: Int) = RgbaImage(w, h, IntArray(w * h) {
        val v = (45 + (it % w) * 2).coerceAtMost(245)
        (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    })

    @Test
    fun brushStylingLeavesProtectedDetailSolid() {
        val w = 100
        val h = 90
        val patch = BooleanArray(w * h) { it % w in 15..85 && it / w in 15..75 }
        val input = Separation.fromMasks(w, h, listOf(black, grey), listOf(BooleanArray(w * h) { true }, patch))
        val free = StrokeStyler.stylize(ramp(w, h), input).mask(1)
        val protect = BooleanArray(w * h) { patch[it] && !free[it] }
        assertTrue(protect.any { it }, "the fixture must have gaps to protect")
        val kept = StrokeStyler.stylize(ramp(w, h), input, protect = protect).mask(1)
        for (i in protect.indices) if (protect[i]) assertTrue(kept[i], "gap opened in protected pixel $i")
    }

    @Test
    fun aRegionThatKeepsItsGeometryGetsNoGapsEither() {
        val w = 100
        val h = 90
        val patch = BooleanArray(w * h) { it % w in 15..85 && it / w in 15..75 }
        val input = Separation.fromMasks(w, h, listOf(black, grey), listOf(BooleanArray(w * h) { true }, patch))
        // Ribbons one pixel wide cannot repaint 99.5 percent of the patch, so it is left as it was.
        val styled = StrokeStyler.stylize(ramp(w, h), input, strokeWidthPixels = 1, maximumRemovedFraction = 0.01)
        assertContentEquals(patch, styled.mask(1))
    }

    @Test
    fun neuralGapsLeaveProtectedDetailSolid() {
        val w = 64
        val patch = BooleanArray(w * w) { it % w in 8..55 && it / w in 8..55 }
        val input = Separation.fromMasks(w, w, listOf(black, grey), listOf(BooleanArray(w * w) { true }, patch))
        val marks = listOf(emptyList(), listOf(NeuralStroke(0.5f, 0.5f, 0.05f, 0.05f, 0f)))
        val free = NeuralStrokeMask.apply(input, marks).mask(1)
        val protect = BooleanArray(w * w) { patch[it] && !free[it] }
        assertTrue(protect.any { it }, "the fixture must have gaps to protect")
        val kept = NeuralStrokeMask.apply(input, marks, protect = protect).mask(1)
        for (i in protect.indices) if (protect[i]) assertTrue(kept[i], "gap opened in protected pixel $i")
    }

    @Test
    fun aKeptColorOrderSpraysThePaintsAsArranged() {
        val image = RgbaImage(12, 4, IntArray(48) { if (it % 12 < 6) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() })
        val colors = listOf(0xFFFFFFFF.toInt(), 0xFFFF0000.toInt(), 0xFF000000.toInt())
        for (order in ColorOrder.entries) {
            val made = assertNotNull(ColorSeparator.separate(image,
                ColorParams(sheets = 3, smoothing = 1, closing = 1, order = order, colors = colors, keepColorOrder = true)))
            assertEquals(colors, made.separation.sheets.map { it.color }, "$order")
            assertEquals(0, made.separation.index[11], "white is sheet 1")
            assertEquals(2, made.separation.index[0], "black is sheet 3")
        }
    }
}

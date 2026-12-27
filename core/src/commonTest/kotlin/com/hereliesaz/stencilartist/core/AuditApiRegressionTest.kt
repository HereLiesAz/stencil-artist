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

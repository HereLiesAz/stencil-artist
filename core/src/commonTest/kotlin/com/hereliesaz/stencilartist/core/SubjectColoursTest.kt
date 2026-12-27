package com.hereliesaz.stencilartist.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SubjectColoursTest {
    private fun image(vararg parts: Pair<Int, Int>): RgbaImage {
        val pixels = parts.flatMap { (colour, n) -> List(n) { colour } }.toIntArray()
        return RgbaImage(pixels.size, 1, pixels)
    }

    @Test fun shadesThatLookAlikeAreOneColour() {
        val colours = SubjectColours.of(image(0xFFD02020.toInt() to 50, 0xFFC82828.toInt() to 30, 0xFF2040C0.toInt() to 20))
        assertEquals(2, colours.size)
    }

    @Test fun specksAndTransparentPixelsDoNotCount() {
        val colours = SubjectColours.of(image(0xFF000000.toInt() to 97, 0xFF00FF00.toInt() to 2, 0x00FF0000 to 900))
        assertEquals(listOf(0xFF000000.toInt()), colours)
    }

    @Test fun manyColoursStopAtTheMaximumLargestFirst() {
        val vivid = listOf(0x000000, 0xFFFFFF, 0xFF0000, 0x00FF00, 0x0000FF, 0xFFFF00, 0xFF00FF, 0x00FFFF)
        val colours = SubjectColours.of(image(*vivid.mapIndexed { i, c -> (c or (255 shl 24)) to 40 - i }.toTypedArray()))
        assertEquals(6, colours.size)
        assertEquals(0xFF000000.toInt(), colours.first())
    }

    @Test fun aGreyRampGivesAFewTonesNotOnePerShade() {
        val ramp = SubjectColours.of(image(*IntArray(256) { it }.map { (0xFF000000.toInt() or it * 0x010101) to 4 }.toTypedArray()))
        assertTrue(ramp.size in 3..6, "got ${ramp.size}")
    }

    @Test fun nothingOpaqueHasNoColours() = assertEquals(emptyList(), SubjectColours.of(image(0 to 4)))
}

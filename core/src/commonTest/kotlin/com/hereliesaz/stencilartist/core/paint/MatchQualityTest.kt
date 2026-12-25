package com.hereliesaz.stencilartist.core.paint

import kotlin.test.Test
import kotlin.test.assertEquals

class MatchQualityTest {
    private fun quality(target: Int, paint: Int): MatchQuality {
        val can = Can("B", "L", "N", null, null, paint, HexSource.OFFICIAL, null)
        return ShoppingList.of(listOf(PaintLayer(paint, listOf(can), target))).single().quality
    }

    @Test
    fun nearBlacksNobodyCanTellApartAreNotCalledApproximate() {
        assertEquals(MatchQuality.EXACT, quality(0xFF000000.toInt(), 0xFF010101.toInt()))
        assertEquals(MatchQuality.EXACT, quality(0xFF000000.toInt(), 0xFF030201.toInt()))
        assertEquals(MatchQuality.CLOSE, quality(0xFF000000.toInt(), 0xFF101010.toInt()))
    }

    @Test
    fun coloursThatDoDifferAreStillSaidTo() {
        assertEquals(MatchQuality.APPROXIMATE, quality(0xFF000000.toInt(), 0xFF303030.toInt()))
        assertEquals(MatchQuality.APPROXIMATE, quality(0xFFFF0000.toInt(), 0xFF0000FF.toInt()))
        assertEquals(MatchQuality.EXACT, quality(0xFF808080.toInt(), 0xFF808080.toInt()))
    }
}

package com.hereliesaz.stencilartist.core

import com.hereliesaz.stencilartist.core.export.PrintOptions
import com.hereliesaz.stencilartist.core.export.PrintPdf
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OversprayTest {
    private val w = 120
    private val h = 40
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    /** Black everywhere, then white on the left 40 columns. */
    private val cuts = Separation.fromMasks(
        w, h, listOf(Sheet(black), Sheet(white)),
        listOf(BooleanArray(w * h) { true }, BooleanArray(w * h) { it % w < 40 }),
    )

    private fun picture(grey: (Int) -> Int) = RgbaImage(w, h, IntArray(w * h) {
        val v = grey(it % w)
        black or (v shl 16) or (v shl 8) or v
    })

    /** White to column 40, fading to black by column 70. */
    private val fading = picture { x -> if (x < 40) 255 else if (x >= 70) 0 else 255 - (x - 39) * 255 / 31 }

    private fun at(strength: ByteArray, x: Int) = strength[20 * w + x].toInt() and 255

    @Test fun aFadeBesideACutIsMarkedOnKeptStockAndWeakensOutwards() {
        val plan = Overspray.plan(fading, cuts, 20)
        assertNull(plan[0], "the base has nothing under it")
        val strength = assertNotNull(plan[1])
        assertEquals(0, at(strength, 39), "openings are not marked")
        assertTrue(at(strength, 40) > 180)
        assertTrue(at(strength, 50) in 1 until at(strength, 41))
        assertEquals(0, at(strength, 61), "nothing past the range")
    }

    @Test fun aLongerRangeReachesFurther() {
        val near = assertNotNull(Overspray.plan(fading, cuts, 8)[1])
        val far = assertNotNull(Overspray.plan(fading, cuts, 25)[1])
        assertEquals(0, at(near, 52))
        assertTrue(at(far, 52) > 0)
    }

    @Test fun hardEdgesAndFlatMidTonesAreLeftAlone() {
        assertNull(Overspray.plan(picture { x -> if (x < 40) 255 else 0 }, cuts, 20)[1])
        assertNull(Overspray.plan(picture { x -> if (x < 40) 255 else 128 }, cuts, 20)[1])
    }

    @Test fun thePreviewFadesWhileCutsAndFlatColoursStayPut() {
        val sprayed = cuts.withOverspray(Overspray.plan(fading, cuts, 20))
        assertContentEquals(cuts.render(), sprayed.render())
        assertContentEquals(cuts.mask(1), sprayed.mask(1))
        val shown = sprayed.renderSprayed()
        val grey = shown[20 * w + 45] and 255
        assertTrue(grey in 1..254)
        assertEquals(black, shown[20 * w + 100])
        assertContentEquals(cuts.renderThrough(0), sprayed.renderSprayed(hidden = setOf(1)))
        assertContentEquals(cuts.renderThrough(0), sprayed.renderSprayed(through = 0))
        val marked = sprayed.renderMarked(1, 160.0 / w)
        assertTrue((40 until 55).any { x -> (0 until h).any { marked[it * w + x] == white } }, "stipple on the stock")
    }

    @Test fun coinsSitAtTheEndOfTheFadeAndStackWithItsReach() {
        fun spots(range: Int, mmPerPx: Double) = cuts.withOverspray(Overspray.plan(fading, cuts, range)).coinSpots(1, mmPerPx)
        // The cut is between columns 39 and 40, so column x is x - 39 pixels, 1.5 mm each, from it.
        fun setBack(count: Int, mmPerPx: Double) = 39 + kotlin.math.ceil(Overspray.coinSetBackMm(count) / mmPerPx).toInt()
        val near = spots(8, .8)
        val far = spots(20, 1.5)
        assertTrue(near.isNotEmpty() && near.all { it.count == 1 && it.x == setBack(1, .8) }, near.joinToString { "${it.count}@${it.x}" })
        assertTrue(far.isNotEmpty() && far.all { it.count == Overspray.MAX_COINS && it.x >= setBack(it.count, 1.5) })
        assertTrue(far.zipWithNext().all { (a, b) -> (a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y) >= 26 * 26 })
        assertTrue(cuts.coinSpots(1, 1.5).isEmpty())
    }

    @Test fun aCoinTooCloseForItsStackGetsFewerOrNone() {
        fun spots(mmPerPx: Double) = cuts.withOverspray(Overspray.plan(fading, cuts, 20)).coinSpots(1, mmPerPx)
        // 80 pixels of stock: at .3 mm each there is room for one coin only, at .1 mm for none.
        assertTrue(spots(.3).isNotEmpty() && spots(.3).all { it.count == 1 })
        assertTrue(spots(.1).isEmpty())
    }

    @Test fun printedSheetsCarryTheDots() {
        val sprayed = cuts.withOverspray(Overspray.plan(fading, cuts, 20))
        val options = PrintOptions(widthMm = 160.0)
        val flat = PrintPdf.make(cuts, options).decodeToString()
        val dotted = PrintPdf.make(sprayed, options).decodeToString()
        assertTrue("0.55 g\n" in dotted && "OVERSPRAY" in dotted)
        assertTrue("c h\nB\n" in dotted, "coin circles")
        assertTrue("0.55 g\n" !in flat && "OVERSPRAY" !in flat)
        assertEquals(PrintPdf.plan(sprayed, options).tilesPerSheet, PrintPdf.plan(cuts, options).tilesPerSheet)
    }
}

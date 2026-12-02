package com.hereliesaz.stencilartist.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal fun String.unhex(): ByteArray = ByteArray(length / 2) { substring(it * 2, it * 2 + 2).toInt(16).toByte() }

internal fun String.unhexMask(): BooleanArray = unhex().let { bytes -> BooleanArray(bytes.size) { bytes[it].toInt() != 0 } }

/** Holds the raster operations to what OpenCV produced for the same input ([Golden]). */
class RasterTest {

    private val w = Golden.PLANE_W
    private val h = Golden.PLANE_H

    @Test
    fun medianBlurMatchesOpenCv() {
        val plane = Golden.PLANE.unhex()
        assertContentEquals(Golden.MEDIAN_3.unhex(), Raster.medianBlur(plane, w, h, 3))
        assertContentEquals(Golden.MEDIAN_5.unhex(), Raster.medianBlur(plane, w, h, 5))
        assertContentEquals(Golden.MEDIAN_9.unhex(), Raster.medianBlur(plane, w, h, 9))
    }

    @Test
    fun closingMatchesOpenCv() {
        val mask = Golden.MASK.unhexMask()
        assertContentEquals(Golden.CLOSE_2.unhexMask(), Raster.close(mask, w, h, 2), "2x2")
        assertContentEquals(Golden.CLOSE_3.unhexMask(), Raster.close(mask, w, h, 3), "3x3")
        assertContentEquals(Golden.CLOSE_4.unhexMask(), Raster.close(mask, w, h, 4), "4x4")
        assertContentEquals(Golden.CLOSE_5.unhexMask(), Raster.close(mask, w, h, 5), "5x5")
        assertContentEquals(Golden.CLOSE_7.unhexMask(), Raster.close(mask, w, h, 7), "7x7")
    }

    @Test
    fun fillingHolesMatchesOpenCv() {
        assertContentEquals(Golden.FILLED.unhexMask(), Raster.fillHoles(Golden.MASK.unhexMask(), w, h))
    }

    @Test
    fun aKernelOfOneChangesNothing() {
        val plane = Golden.PLANE.unhex()
        val mask = Golden.MASK.unhexMask()
        assertContentEquals(plane, Raster.medianBlur(plane, w, h, 1))
        assertContentEquals(mask, Raster.close(mask, w, h, 1))
    }

    @Test
    fun aRingIsFilledAndAnOpenRingIsNot() {
        fun mask(vararg rows: String) = BooleanArray(rows.size * rows[0].length) { rows[it / rows[0].length][it % rows[0].length] == '#' }
        val ring = mask(
            ".....",
            ".###.",
            ".#.#.",
            ".###.",
            ".....",
        )
        assertEquals(9, Raster.fillHoles(ring, 5, 5).count { it })
        val open = mask(
            ".....",
            ".#.#.",
            ".#.#.",
            ".###.",
            ".....",
        )
        assertContentEquals(open, Raster.fillHoles(open, 5, 5))
    }

    /** Dilation (any) or erosion (every in-image pixel) with the OpenCV anchor, the slow obvious way. */
    private fun naiveBox(m: BooleanArray, w: Int, h: Int, k: Int, any: Boolean): BooleanArray {
        val before = k / 2
        val after = k - 1 - before
        return BooleanArray(w * h) { i ->
            val x = i % w
            val y = i / w
            var anySet = false
            var allSet = true
            for (yy in maxOf(0, y - before)..minOf(h - 1, y + after)) for (xx in maxOf(0, x - before)..minOf(w - 1, x + after)) {
                if (m[yy * w + xx]) anySet = true else allSet = false
            }
            if (any) anySet else allSet
        }
    }

    @Test
    fun closeEqualsNaiveDilateThenErodeOnRandomMasks() {
        val rnd = com.hereliesaz.stencilartist.core.vector.Lcg(5)
        for (case in 0 until 30) {
            val cw = 3 + rnd.below(20)
            val ch = 3 + rnd.below(20)
            val m = BooleanArray(cw * ch) { rnd.below(100) < 40 }
            for (k in intArrayOf(2, 3, 4, 5, 8, 11)) {
                val expected = naiveBox(naiveBox(m, cw, ch, k, true), cw, ch, k, false)
                assertContentEquals(expected, Raster.close(m, cw, ch, k), "case $case k=$k ${cw}x$ch")
            }
        }
    }

    @Test
    fun hugeClosingKernelDoesNotOverflowAndMatchesTheClampedOne() {
        val m = Golden.MASK.unhexMask()
        val expected = Raster.close(m, w, h, 2 * maxOf(w, h))
        assertContentEquals(expected, Raster.close(m, w, h, 50_001))
        assertContentEquals(expected, Raster.close(m, w, h, Int.MAX_VALUE))
    }

    @Test
    fun medianKernelIsBounded() {
        val plane = Golden.PLANE.unhex()
        assertEquals(plane.size, Raster.medianBlur(plane, w, h, Raster.MAX_KERNEL).size)
        assertFailsWith<IllegalArgumentException> { Raster.medianBlur(plane, w, h, 50_001) }
    }

    @Test
    fun separationParamsBoundTheKernels() {
        assertFailsWith<IllegalArgumentException> { TonalParams(smoothing = 50_001) }
        assertFailsWith<IllegalArgumentException> { TonalParams(closing = 50_001) }
        assertFailsWith<IllegalArgumentException> { ColorParams(smoothing = 50_001) }
        assertFailsWith<IllegalArgumentException> { ColorParams(closing = 50_001) }
        // What the sliders can reach (smoothing side 1..31, closing 1..25) is accepted.
        TonalParams(smoothing = 31, closing = 25)
        ColorParams(smoothing = 31, closing = 25)
        TonalParams(smoothing = Raster.MAX_KERNEL, closing = Raster.MAX_KERNEL)
    }
}

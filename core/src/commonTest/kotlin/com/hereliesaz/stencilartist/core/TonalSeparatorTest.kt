package com.hereliesaz.stencilartist.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TonalSeparatorTest {

    private val w = Golden.SUBJECT_W
    private val h = Golden.SUBJECT_H

    /** RGBA bytes, as OpenCV holds them, to the pipeline's ARGB ints. */
    private fun image(rgbaHex: String): RgbaImage {
        val b = rgbaHex.unhex()
        return RgbaImage(w, h, IntArray(w * h) { i ->
            fun c(k: Int) = b[i * 4 + k].toInt() and 0xFF
            (c(3) shl 24) or (c(0) shl 16) or (c(1) shl 8) or c(2)
        })
    }

    private fun ranks(hex: String) = hex.unhex().let { b -> IntArray(b.size) { if (b[it].toInt() and 0xFF == 255) Separation.NONE else b[it].toInt() } }

    private val darkSubject get() = image(Golden.SUBJECT_DARK_RGBA)
    private val lightSubject get() = image(Golden.SUBJECT_LIGHT_RGBA)

    /** GraffitiXR's cleanup: its median is 9 px; this app now starts at 3. */
    private val graffitiXr = TonalParams(smoothing = 9)

    @Test
    fun theDefaultsAreSmoothingThree() {
        assertEquals(3, TonalParams().smoothing)
        assertEquals(3, ColorParams().smoothing)
    }

    @Test
    fun theDefaultsReproduceGraffitiXrOnADarkSubject() {
        val result = assertNotNull(TonalSeparator.separate(darkSubject, graffitiXr))
        assertTrue(result.dark)
        assertContentEquals(ranks(Golden.SUBJECT_DARK_RANKS), result.separation.index)
        assertEquals(listOf(0xFF000000.toInt(), 0xFF808080.toInt(), 0xFFFFFFFF.toInt()), result.separation.sheets.map { it.color })
    }

    @Test
    fun theDefaultsReproduceGraffitiXrOnALightSubject() {
        val result = assertNotNull(TonalSeparator.separate(lightSubject, graffitiXr))
        assertTrue(!result.dark)
        assertContentEquals(ranks(Golden.SUBJECT_LIGHT_RANKS), result.separation.index)
        assertEquals(listOf(0xFFFFFFFF.toInt(), 0xFF808080.toInt(), 0xFF000000.toInt()), result.separation.sheets.map { it.color })
    }

    @Test
    fun anyNumberOfSheetsNestAndTheBaseIsAlwaysTheSameSilhouette() {
        val silhouette = TonalSeparator.separate(darkSubject)!!.separation.mask(0)
        for (count in listOf(1, 2, 3, 4, 6, 9, 24)) {
            for (subject in listOf(darkSubject, lightSubject)) {
                val s = TonalSeparator.separate(subject, TonalParams(sheets = count))!!.separation
                assertEquals(count, s.sheets.size)
                assertTrue(s.index.all { it == Separation.NONE || it in 0 until count })
                assertContentEquals(silhouette, s.mask(0), "$count sheets: the base is the silhouette")
                for (sheet in 1 until count) {
                    val outer = s.mask(sheet - 1)
                    val inner = s.mask(sheet)
                    assertTrue(inner.indices.all { !inner[it] || outer[it] }, "$count sheets: sheet $sheet escapes sheet ${sheet - 1}")
                }
            }
        }
    }

    @Test fun progressiveToneConsolidatesOccupiedLevels() {
        val values = listOf(16, 48, 144, 240)
        val image = RgbaImage(8, 2, IntArray(16) { i ->
            val v = values[(i % 8) / 2]
            0xFF000000.toInt() or (v shl 16) or (v shl 8) or v
        })
        fun separate(n: Int) = assertNotNull(TonalSeparator.separate(
            image, TonalParams(n, 1, 1, base = Base.DARK), progressive = true,
        )).separation
        val fine = separate(256)
        assertEquals(4, fine.sheets.size)
        assertEquals(listOf(0, 0, 1, 1, 2, 2, 3, 3), fine.index.take(8))
        assertEquals(listOf(0, 0, 0, 0, 1, 1, 1, 1), separate(2).index.take(8))
        assertContentEquals(fine.index, separate(4).index)
    }

    @Test fun progressiveToneTracksSpatialRegionsAndProtectsMarkedValueDetails() {
        val w = 30
        val h = 10
        val values = listOf(32, 64, 176, 224)
        val image = RgbaImage(w, h, IntArray(w * h) { i ->
            val x = i % w
            val v = when {
                x < 12 -> values[0]
                x < 21 -> values[1]
                x < 26 -> values[2]
                else -> values[3]
            }
            0xFF000000.toInt() or (v shl 16) or (v shl 8) or v
        })
        val protect = BooleanArray(w * h) { i -> i % w >= 26 }
        val params = TonalParams(sheets = 3, smoothing = 1, closing = 1, base = Base.DARK)
        val unprotected = assertNotNull(TonalSeparator.separate(image, params, progressive = true)).separation
        val protected = assertNotNull(TonalSeparator.separate(image, params, protect = protect, progressive = true)).separation
        assertEquals(unprotected.index[5 * w + 23], unprotected.index[5 * w + 28])
        assertTrue(protected.index[5 * w + 23] != protected.index[5 * w + 28], "protected tonal detail must survive consolidation")
        val prov = assertNotNull(protected.provenance)
        assertEquals(4, prov.virtualLayers)
        assertEquals(4, prov.spatialRegions)
        assertEquals(3, prov.requestedSheets)
        assertEquals(3, prov.achievedSheets)
        assertEquals(40, prov.protectedPixels)
    }

    @Test
    fun moreSheetsUseMoreOfThem() {
        val four = TonalSeparator.separate(darkSubject, TonalParams(sheets = 4))!!.separation
        assertEquals(setOf(Separation.NONE, 0, 1, 2, 3), four.index.toSet())
    }

    @Test
    fun theBaseCanBeForcedEitherWay() {
        assertTrue(TonalSeparator.separate(lightSubject, TonalParams(base = Base.DARK))!!.dark)
        assertTrue(!TonalSeparator.separate(darkSubject, TonalParams(base = Base.LIGHT))!!.dark)
    }

    @Test
    fun biasMovesAreaBetweenTheBaseAndTheSheetsOverIt() {
        fun overBase(bias: Int) = TonalSeparator.separate(darkSubject, TonalParams(bias = bias))!!.separation.index.count { it >= 1 }
        // On a dark image, raising the thresholds leaves less of it light enough to leave the base.
        assertTrue(overBase(40) < overBase(0))
        assertTrue(overBase(-40) > overBase(0))
    }

    @Test
    fun sheetsTakeWhateverColoursTheyAreGiven() {
        val colors = listOf(0xFF102030.toInt(), 0xFFE04010.toInt(), 0xFF10C0F0.toInt(), 0xFFFFE000.toInt(), 0xFF7F00FF.toInt())
        val s = TonalSeparator.separate(darkSubject, TonalParams(sheets = 5, colors = colors))!!.separation
        assertEquals(colors, s.sheets.map { it.color })
        assertTrue(s.render().all { it == 0 || it in colors })
        assertFailsWith<IllegalArgumentException> { TonalParams(sheets = 3, colors = colors) }
    }

    @Test
    fun anUncutImageIsAllSubject() {
        val opaque = RgbaImage(w, h, IntArray(w * h) { darkSubject.pixels[it] or (0xFF shl 24) })
        assertTrue(TonalSeparator.separate(opaque)!!.separation.index.none { it == Separation.NONE })
    }

    @Test
    fun nothingToSeparateIsNull() {
        assertNull(TonalSeparator.separate(RgbaImage(1, 1, IntArray(1))))
        assertNull(TonalSeparator.separate(RgbaImage(8, 8, IntArray(64))), "fully transparent")
    }
}

class TonePeakTest {
    private val levels = intArrayOf(10, 90, 170, 250)
    private val image = RgbaImage(16, 16, IntArray(256) { val v = levels[(it % 16) / 4]; (0xFF shl 24) or (v shl 16) or (v shl 8) or v })

    @Test
    fun eachPixelJoinsTheNearestPeak() {
        val params = TonalParams(sheets = 2, smoothing = 1, closing = 1, base = Base.DARK, peaks = listOf(10, 250))
        val cut = TonalSeparator.separate(image, params)!!.separation
        assertEquals(listOf(0, 0, 1, 1), List(4) { cut.index[it * 4] })
        val moved = TonalSeparator.separate(image, params.copy(peaks = listOf(10, 100)))!!.separation
        assertEquals(listOf(0, 1, 1, 1), List(4) { moved.index[it * 4] })
    }

    @Test
    fun thePicturesOwnPeaksSitOnItsTones() {
        val histogram = IntArray(256).also { h -> for (v in levels) h[v] = 64 }
        assertEquals(levels.toList(), TonalSeparator.peaksOf(histogram, 4))
        assertEquals(8, TonalSeparator.peaksOf(histogram, 8).distinct().size)
    }
}

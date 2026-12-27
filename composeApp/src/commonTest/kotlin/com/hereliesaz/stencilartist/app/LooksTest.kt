package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.ImageAdjustments
import com.hereliesaz.stencilartist.core.RgbaImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class LooksTest {
    private val start = LookSettings(SeparationMode.COLOUR, 4, ImageAdjustments(autoLevels = true, exposure = .5f), false)

    @Test fun aLookKeepsAdjustmentsItDoesNotName() {
        val bold = Look.BOLD.applyTo(start)
        assertEquals(SeparationMode.TONE, bold.mode)
        assertEquals(3, bold.sheets)
        assertTrue(bold.adjustments.autoLevels)
        assertEquals(.5f, bold.adjustments.exposure)
        assertEquals(.35f, bold.adjustments.contrast)
    }

    @Test fun everyLookIsRecognisedOnceApplied() {
        for (look in Look.entries) assertEquals(look, Look.matching(look.applyTo(start)), look.label)
    }

    @Test fun anEditedLookIsNoLongerThatLook() {
        val edited = Look.POP.applyTo(start).copy(sheets = 9)
        assertNull(Look.matching(edited))
    }

    @Test fun aFlatTwoColourImageStartsWithTwoSheets() {
        val pixels = IntArray(100) { if (it < 50) 0xFFF03018.toInt() else 0xFF1ED2B4.toInt() }
        val plan = ImportDefaults.forImage(RgbaImage(10, 10, pixels))
        assertEquals(2, plan.sheets)
        assertFalse(plan.autoLevels)
    }

    @Test fun aTransparentImageIsNotAutoLevelled() {
        val pixels = IntArray(100) { if (it % 3 == 0) 0 else 0xFF000000.toInt() or (it * 2_654_435) }
        assertFalse(ImportDefaults.forImage(RgbaImage(10, 10, pixels)).autoLevels)
    }

    @Test fun aPhotographStartsWithFourSheetsAndAutoLevels() {
        val pixels = IntArray(64 * 64) { 0xFF000000.toInt() or ((it * 2_654_435_761L).toInt() and 0xFFFFFF) }
        val plan = ImportDefaults.forImage(RgbaImage(64, 64, pixels))
        assertEquals(4, plan.sheets)
        assertTrue(plan.autoLevels)
    }

    @Test fun thumbnailsShrinkToTheEdgeAndKeepAspect() {
        val image = RgbaImage(400, 200, IntArray(400 * 200) { 0xFF808080.toInt() })
        val thumb = Thumbnails.of(image, 100)
        assertEquals(100, thumb.width); assertEquals(50, thumb.height)
        assertEquals(0xFF808080.toInt(), thumb.pixels[0])
    }

    @Test fun smallImagesAreNotEnlargedAndTransparencyIsKept() {
        val image = RgbaImage(4, 2, IntArray(8) { if (it < 4) 0 else 0xFFFF0000.toInt() })
        assertSame(image, Thumbnails.of(image, 160))
        val half = Thumbnails.of(RgbaImage(4, 4, IntArray(16) { if (it % 2 == 0) 0 else 0xFFFF0000.toInt() }), 2)
        // Transparent pixels halve the alpha but never darken the red.
        assertEquals(0x7FFF0000, half.pixels[0])
    }

    @Test
    fun edgeFiltersScaleWithTheImageSoSmallPicturesKeepTheirDetail() {
        fun sides(edge: Int) = ImportDefaults.forImage(RgbaImage(edge, 2, IntArray(edge * 2) { -1 }))
            .let { it.smoothing to it.closing }
        assertEquals(9 to 5, sides(MAX_WORKING_EDGE)) // full size is unchanged
        assertEquals(3 to 3, sides(700))
        assertEquals(7 to 3, sides(1200))
        assertEquals(3 to 3, sides(64))
    }
}

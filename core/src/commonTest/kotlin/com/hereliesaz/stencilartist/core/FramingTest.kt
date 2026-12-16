package com.hereliesaz.stencilartist.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FramingTest {
    private val ink = 0xFF336699.toInt()

    /** A [w] x [h] transparent picture with an opaque block from ([x0], [y0]) until ([x1], [y1]). */
    private fun block(w: Int, h: Int, x0: Int, y0: Int, x1: Int, y1: Int) =
        RgbaImage(w, h, IntArray(w * h) { if (it % w in x0 until x1 && it / w in y0 until y1) ink else 0 })

    @Test fun framingNeverGrowsTheSilhouette() {
        // Closing ignores pixels outside the picture, so a margin narrower than the closing would be filled in whole.
        val w = 40
        val whole = block(w, w, 10, 10, 30, 30)
        val before = Subject.silhouette(BooleanArray(w * w) { whole.pixels[it] ushr 24 != 0 }, w, w).count { it }
        val frame = assertNotNull(Framing.frame(whole))
        val framed = Framing.crop(whole, frame)
        val after = Subject.silhouette(BooleanArray(framed.pixels.size) { framed.pixels[it] ushr 24 != 0 }, framed.width, framed.height).count { it }
        assertEquals(before, after)
    }

    @Test fun theFrameIsTheDrawnPartPlusAMargin() {
        val frame = assertNotNull(Framing.frame(block(100, 80, 30, 20, 50, 40), margin = 2))
        assertEquals(CropRect(28, 18, 52, 42), frame)
    }

    @Test fun emptySpaceGetsNoFrame() {
        assertNull(Framing.frame(RgbaImage(10, 10, IntArray(100))), "a picture with nothing drawn has no frame")
        assertNull(Framing.frame(RgbaImage(0, 0, IntArray(0))))
    }

    @Test fun theMarginNeverLeavesThePicture() {
        assertEquals(CropRect(0, 0, 12, 12), Framing.frame(block(40, 40, 0, 0, 10, 10), margin = 2))
        assertEquals(CropRect(28, 28, 40, 40), Framing.frame(block(40, 40, 30, 30, 40, 40), margin = 2))
    }

    @Test fun cropKeepsOnlyWhatLiesInsideIt() {
        val picture = block(100, 100, 10, 10, 90, 90)
        val crop = CropRect(40, 40, 60, 60)
        val frame = assertNotNull(Framing.frame(picture, crop, margin = 0))
        assertEquals(crop, frame, "the whole crop is drawn, so the frame is the crop")
        val kept = Framing.keepInside(picture, crop)
        assertEquals(100, kept.width, "the picture keeps its size so painted coordinates stay valid")
        assertEquals(0, kept.pixels[5 * 100 + 5], "outside the crop is transparent")
        assertEquals(ink, kept.pixels[50 * 100 + 50])
        assertEquals(20 * 20, kept.pixels.count { it ushr 24 != 0 })
    }

    @Test fun aCropOverEmptySpaceStillTrimsToWhatIsDrawn() {
        // The box was drawn generously: most of it is empty, and none of that empty part may be printed.
        val picture = block(100, 100, 45, 45, 55, 55)
        val frame = assertNotNull(Framing.frame(picture, CropRect(10, 10, 90, 90), margin = 0))
        assertEquals(CropRect(45, 45, 55, 55), frame)
    }

    @Test fun aCropWithNothingDrawnInItHasNoFrame() {
        assertNull(Framing.frame(block(100, 100, 5, 5, 15, 15), CropRect(50, 50, 90, 90)))
        assertNull(Framing.frame(block(100, 100, 5, 5, 15, 15), CropRect(200, 200, 300, 300)), "a crop off the picture")
    }

    @Test fun excludedPixelsAreNotDrawn() {
        val picture = RgbaImage(20, 20, IntArray(400) { ink }) // a backdrop fills everything
        val excluded = BooleanArray(400) { it % 20 !in 8 until 12 || it / 20 !in 8 until 12 }
        assertEquals(CropRect(8, 8, 12, 12), Framing.frame(picture, excluded = excluded, margin = 0))
    }

    @Test fun outsideTheCropIsExactlyTheComplement() {
        val outside = assertNotNull(Framing.outside(10, 10, CropRect(2, 3, 5, 6)))
        assertEquals(100 - 9, outside.count { it })
        assertFalse(outside[3 * 10 + 2]); assertTrue(outside[0]); assertNull(Framing.outside(10, 10, null))
    }

    @Test fun croppingCopiesTheFrameAndNothingElse() {
        val picture = RgbaImage(6, 4, IntArray(24) { it })
        val cut = Framing.crop(picture, CropRect(1, 1, 4, 3))
        assertEquals(3, cut.width); assertEquals(2, cut.height)
        assertEquals(listOf(7, 8, 9, 13, 14, 15), cut.pixels.toList())
        val mask = BooleanArray(24) { it % 2 == 0 }
        assertEquals(listOf(false, true, false, false, true, false), Framing.crop(mask, 6, CropRect(1, 1, 4, 3)).toList())
        assertFailsWith<IllegalArgumentException> { Framing.crop(picture, CropRect(0, 0, 7, 4)) }
    }

    @Test fun framedPreviewIsPlacedAtItsSourceOffsetWithoutChangingPaintPixels() {
        val image = RgbaImage(2, 2, intArrayOf(ink, 0, 0x80334455.toInt(), 0xFF112233.toInt()))
        val placed = Framing.inSource(image, CropRect(1, 2, 3, 4), 4, 5)
        assertEquals(4, placed.width)
        assertEquals(5, placed.height)
        assertEquals(listOf(
            0, 0, 0, 0,
            0, 0, 0, 0,
            0, ink, 0, 0,
            0, 0x80334455.toInt(), 0xFF112233.toInt(), 0,
            0, 0, 0, 0,
        ), placed.pixels.toList())
        assertEquals(listOf(ink, 0, 0x80334455.toInt(), 0xFF112233.toInt()), image.pixels.toList())
        assertTrue(Framing.inSource(image, null, 2, 2) === image)
        assertFailsWith<IllegalArgumentException> { Framing.inSource(image, null, 4, 5) }
        assertFailsWith<IllegalArgumentException> { Framing.inSource(image, CropRect(1, 2, 4, 4), 4, 5) }
    }

    @Test fun aDragMakesABoxInEitherDirectionHeldOnThePicture() {
        assertEquals(CropRect(10, 20, 31, 41), CropRect.spanning(10.4f, 20.2f, 30.1f, 40.9f, 100, 100))
        assertEquals(CropRect(10, 20, 31, 41), CropRect.spanning(30.1f, 40.9f, 10.4f, 20.2f, 100, 100))
        assertEquals(CropRect(90, 90, 100, 100), CropRect.spanning(90f, 90f, 500f, 500f, 100, 100))
        assertNull(CropRect.spanning(50f, 50f, 50f, 50f, 100, 100), "a tap is not a crop")
        assertNull(CropRect.spanning(-50f, -50f, -10f, -10f, 100, 100), "a drag wholly off the picture")
    }

    @Test fun aCropIsClippedToThePictureItIsAppliedTo() {
        assertEquals(CropRect(10, 10, 20, 20), CropRect(10, 10, 20, 20).within(100, 100))
        assertEquals(CropRect(90, 90, 100, 100), CropRect(90, 90, 200, 200).within(100, 100))
        assertNull(CropRect(150, 150, 200, 200).within(100, 100))
        assertTrue(CropRect(0, 0, 100, 100).isWhole(100, 100))
    }
}

package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.ViewTransform
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CanvasGeometryTest {
    @Test fun aWideImageIsLetterboxedInATallView() {
        val r = CanvasGeometry.imageRect(200, 100, 100f, 300f, ViewTransform.Identity)
        assertEquals(ImageRect(0f, 125f, 100f, 50f), r)
    }

    @Test fun canvasAndImagePointsRoundTrip() {
        val r = CanvasGeometry.imageRect(200, 100, 400f, 400f, ViewTransform(2f, 30f, -10f))
        val (ix, iy) = r.toImage(250f, 210f, 200, 100)
        val (cx, cy) = r.toCanvas(ix, iy, 200, 100)
        assertEquals(250f, cx, 1e-3f); assertEquals(210f, cy, 1e-3f)
    }

    @Test fun zoomIsAboutTheCentreAndPanIsClamped() {
        // 2x a square image in a square view: the picture is twice the view; pan may move it by half a view.
        val r = CanvasGeometry.imageRect(10, 10, 100f, 100f, ViewTransform(2f, 500f, 0f))
        assertEquals(200f, r.width)
        assertEquals(0f, r.left, "panned to its limit, the picture's left edge meets the view's")
        val (x, y) = r.toImage(50f, 50f, 10, 10)
        assertEquals(2.5f, x, 1e-4f); assertEquals(5f, y, 1e-4f)
    }

    @Test fun theWipeDividerFollowsTheFingerWithinThePicture() {
        val r = ImageRect(10f, 0f, 100f, 50f)
        assertEquals(10f, CanvasGeometry.wipeX(r, -1f))
        assertEquals(60f, CanvasGeometry.wipeX(r, .5f))
        assertEquals(.25f, CanvasGeometry.wipeFraction(35f, r))
        assertEquals(1f, CanvasGeometry.wipeFraction(500f, r))
        assertEquals(0f, CanvasGeometry.wipeFraction(-5f, r))
        assertTrue(CanvasGeometry.nearWipe(64f, r, .5f, 8f))
        assertFalse(CanvasGeometry.nearWipe(80f, r, .5f, 8f))
    }

    @Test fun anEmptyViewHasNoPicture() {
        assertEquals(0f to 0f, CanvasGeometry.fitted(10, 10, 0f, 100f))
        assertEquals(0f, CanvasGeometry.wipeFraction(3f, ImageRect(0f, 0f, 0f, 0f)))
        assertTrue(CanvasGeometry.inside(0f, 0f, 1, 1))
        assertFalse(CanvasGeometry.inside(1f, 0f, 1, 1))
    }

    @Test fun halfAndHalfIsTwoWholePicturesNotAClippedReveal() {
        // The 1/2 button parks the wipe at .5; only then, and only with an original to show, are there two panes.
        assertTrue(CanvasGeometry.sideBySide(.5f, hasOriginal = true))
        assertFalse(CanvasGeometry.sideBySide(0f, hasOriginal = true), "2 shows the stencil alone")
        assertFalse(CanvasGeometry.sideBySide(1f, hasOriginal = true), "1 shows the original alone")
        assertFalse(CanvasGeometry.sideBySide(.5f, hasOriginal = false), "nothing to compare with")
    }
}

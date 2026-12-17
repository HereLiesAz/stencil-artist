package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.ViewTransform
import com.hereliesaz.stencilartist.core.CropRect
import com.hereliesaz.stencilartist.core.LightPointer
import kotlin.test.assertNull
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

    @Test fun asymmetricSourceAndFrameKeepTheSamePixelAcrossViewportSizes() {
        val frame = CropRect(3, 2, 9, 6)
        val first = CanvasGeometry.imageRect(11, 7, 220f, 140f, ViewTransform.Identity)
        val second = CanvasGeometry.imageRect(11, 7, 110f, 300f, ViewTransform.Identity)
        assertEquals(2 to 1, CanvasGeometry.sourceToFrame(5, 3, frame, 11, 7))
        assertNull(CanvasGeometry.sourceToFrame(2, 3, frame, 11, 7))
        assertEquals(100f to 60f, first.toCanvas(5f, 3f, 11, 7))
        assertEquals(50f to 145f, second.toCanvas(5f, 3f, 11, 7))
        assertEquals(5f to 3f, second.toImage(50f, 145f, 11, 7))
    }

    @Test fun lightAtRightGuideRimIsGrazingRegardlessOfPaneOrZoom() {
        val rect = CanvasGeometry.imageRect(200, 100, 400f, 300f, ViewTransform(2f, 60f, 10f))
        // At scale 2 the shorter side is 400 px; the guide radius is 168 px.
        val centreX = 260f
        val centreY = 160f
        val (x, y) = rect.toImage(centreX + 168f, centreY, 200, 100)
        val angles = LightPointer.fromPoint(x, y, 200f, 100f)
        assertEquals(0f, angles.azimuth, .01f)
        assertEquals(0f, angles.elevation, .05f)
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

    @Test fun focalPointSurvivesUnequalPanesAndOrientation() {
        val view = ViewTransform(4f, 80f, -40f)
        for ((w, h) in listOf(400f to 200f, 180f to 250f, 360f to 180f)) {
            val rect = CanvasGeometry.sourceRect(200, 100, w, h, view)
            val (x, y) = rect.toImage(w / 2, h / 2, 200, 100)
            assertEquals(80f, x, .001f)
            assertEquals(60f, y, .001f)
        }
    }

    @Test fun clampedNarrowPaneDoesNotDestroySavedFocus() {
        val view = ViewTransform(2f, 40f, 0f)
        val tall = CanvasGeometry.sourceRect(100, 100, 500f, 100f, view)
        assertEquals(50f, tall.toImage(250f, 50f, 100, 100).first)
        val square = CanvasGeometry.sourceRect(100, 100, 200f, 200f, view)
        assertEquals(30f, square.toImage(100f, 100f, 100, 100).first)
    }

    @Test fun frameAnchorAndRestoredExtentRoundTrip() {
        val crop = CropRect(3, 2, 9, 6)
        assertEquals(5 to 3, CanvasGeometry.frameToSource(2, 1, crop, 11, 7))
        assertNull(CanvasGeometry.frameToSource(6, 1, crop, 11, 7))
        assertNull(CanvasGeometry.sourceToFrame(1, 1, crop, 11, 7))
        assertEquals(1 to 1, CanvasGeometry.sourceToFrame(1, 1, null, 11, 7))
    }

    @Test fun referenceNeverReceivesAuthoringGestureAtFullWipe() {
        val r = ImageRect(20f, 10f, 100f, 50f)
        assertFalse(CanvasGeometry.editableAt(69f, r, .5f, true))
        assertTrue(CanvasGeometry.editableAt(70f, r, .5f, true))
        assertFalse(CanvasGeometry.editableAt(150f, r, 1f, true))
        assertTrue(CanvasGeometry.editableAt(69f, r, .5f, false))
    }

    @Test fun aVerticalPanInClampedPanePreservesHorizontalFocus() {
        val original = ViewTransform(2f, 40f, 0f)
        val displayed = ViewTransform(2f, 0f, 0f)
        val moved = ViewTransform(2f, 0f, 20f)
        assertEquals(ViewTransform(2f, 40f, 20f),
            CanvasGeometry.panResult(original, displayed, moved, 100, 100, 500f, 100f))
    }
}

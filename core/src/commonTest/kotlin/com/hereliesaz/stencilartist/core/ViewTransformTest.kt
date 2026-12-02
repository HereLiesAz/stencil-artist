package com.hereliesaz.stencilartist.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ViewTransformTest {
    private val cw = 400f; private val ch = 300f; private val vw = 400f; private val vh = 400f

    private fun near(a: Float, b: Float, eps: Float = 1e-3f) = assertTrue(abs(a - b) < eps, "$a != $b")

    @Test fun scaleClampsToOneThroughEight() {
        val z = ViewTransform.Identity.zoomedAbout(0f, 0f, 100f, cw, ch, vw, vh)
        assertEquals(8f, z.scale)
        val o = z.zoomedAbout(0f, 0f, 0.0001f, cw, ch, vw, vh)
        assertEquals(1f, o.scale)
        assertEquals(0f, o.panX); assertEquals(0f, o.panY)
    }

    @Test fun zoomKeepsFocalPointFixed() {
        val f = 100f to 50f
        val z = ViewTransform.Identity.zoomedAbout(f.first, f.second, 2f, cw, ch, vw, vh)
        // screen = centre + pan + scale * (p), p fixed: p = focus before; after: pan + 2p == focus
        near(z.panX + 2f * f.first, f.first)
        near(z.panY + 2f * f.second, f.second)
    }

    @Test fun panIsBoundedByContent() {
        val z = ViewTransform(2f).pannedBy(10_000f, -10_000f, cw, ch, vw, vh)
        near(z.panX, (cw * 2f - vw) / 2f)
        near(z.panY, -maxOf(0f, (ch * 2f - vh) / 2f))
    }

    @Test fun noPanAtOneX() {
        val z = ViewTransform.Identity.pannedBy(50f, 50f, cw, ch, vw, vh)
        assertEquals(ViewTransform.Identity, z)
    }

    @Test fun doubleTapTogglesBetweenTwoXAndReset() {
        val a = ViewTransform.Identity.doubleTapped(80f, 20f, cw, ch, vw, vh)
        assertEquals(2f, a.scale)
        val b = a.doubleTapped(0f, 0f, cw, ch, vw, vh)
        assertEquals(ViewTransform.Identity, b)
    }

    @Test fun nonFiniteInputsDoNotPoison() {
        val z = ViewTransform(2f).zoomedAbout(0f, 0f, Float.NaN, cw, ch, vw, vh)
        assertEquals(2f, z.scale)
        val bad = ViewTransform(2f, Float.NaN, 0f).clamped(cw, ch, vw, vh)
        assertEquals(2f, bad.scale); assertEquals(0f, bad.panX)
    }

    @Test fun transformCombinesZoomAndPan() {
        val z = ViewTransform.Identity.transformedBy(0f, 0f, 2f, 30f, 0f, cw, ch, vw, vh)
        assertEquals(2f, z.scale)
        near(z.panX, 30f)
    }

    @Test fun pinchOutAtEdgeKeepsCentroidTravel() {
        // Zoom 2x -> 1.5x at the right edge while the fingers travel left: clamp once, after combining.
        val z = ViewTransform(2f, 100f, 0f).transformedBy(0f, 0f, 0.75f, -25f, 0f, 200f, 200f, 200f, 200f)
        near(z.scale, 1.5f)
        near(z.panX, 50f)
    }
}

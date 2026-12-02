package com.hereliesaz.stencilartist.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LightPointerTest {
    private val w = 500f; private val h = 400f
    private val r = 400f * LightPointer.GUIDE_RADIUS_FRACTION
    private fun near(a: Float, b: Float, eps: Float = 0.05f) = assertTrue(abs(a - b) < eps, "$a != $b")

    @Test fun rightIsAzimuthZeroGrazing() {
        val a = LightPointer.fromPoint(w / 2 + r, h / 2, w, h)
        near(a.azimuth, 0f); near(a.elevation, 0f)
    }

    @Test fun belowIsPlusNinety() {
        val a = LightPointer.fromPoint(w / 2, h / 2 + r, w, h)
        near(a.azimuth, 90f)
    }

    @Test fun aboveIsMinusNinety() {
        near(LightPointer.fromPoint(w / 2, h / 2 - r, w, h).azimuth, -90f)
    }

    @Test fun leftIsPlusMinus180() {
        assertEquals(180f, abs(LightPointer.fromPoint(w / 2 - r, h / 2, w, h).azimuth))
    }

    @Test fun centreIsOverheadKeepingAzimuth() {
        val a = LightPointer.fromPoint(w / 2, h / 2, w, h, fallbackAzimuth = 33f)
        assertEquals(33f, a.azimuth); near(a.elevation, 90f)
    }

    @Test fun beyondRimClampsToGrazing() {
        near(LightPointer.fromPoint(w * 3, h / 2, w, h).elevation, 0f)
    }

    @Test fun roundTripsWithGuideGeometry() {
        for (az in listOf(-150f, -45f, 10f, 120f)) for (el in listOf(10f, 40f, 75f)) {
            val p = LightGuideGeometry.lightPosition(az, el)
            val back = LightPointer.fromPoint(w / 2 + p.x * r, h / 2 + p.y * r, w, h)
            near(back.azimuth, az, 0.1f); near(back.elevation, el, 0.1f)
        }
    }

    @Test fun degenerateAreaIsSafe() {
        val a = LightPointer.fromPoint(1f, 1f, 0f, 0f, 12f)
        assertEquals(12f, a.azimuth)
    }
}

package com.hereliesaz.stencilartist.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LightGuideGeometryTest {
    private fun near(a: Float, b: Float) = assertTrue(LightGuideGeometry.nearlyEqual(a, b, 1e-3f), "$a != $b")

    @Test fun azimuthZeroPointsRightAndNinetyDown() {
        val right = LightGuideGeometry.directionToLight(0f)
        near(right.x, 1f); near(right.y, 0f)
        val down = LightGuideGeometry.directionToLight(90f)
        near(down.x, 0f); near(down.y, 1f)
    }

    @Test fun overheadSitsAtCentreAndGrazingAtRim() {
        val top = LightGuideGeometry.lightPosition(45f, 90f)
        near(top.x, 0f); near(top.y, 0f)
        val rim = LightGuideGeometry.lightPosition(90f, 0f)
        near(rim.x, 0f); near(rim.y, 1f)
    }

    @Test fun conePolygonShape() {
        val poly = LightGuideGeometry.conePolygon(GuidePoint(0f, -1f), GuidePoint(0f, 0f), 20f, arcSteps = 4)
        assertEquals(6, poly.size)
        assertEquals(GuidePoint(0f, -1f), poly.first())
        near(poly[3].x, 0f); near(poly[3].y, 0f)
        assertEquals(1, LightGuideGeometry.conePolygon(GuidePoint(0f, 0f), GuidePoint(0f, 0f), 20f).size)
    }

    @Test fun alphaNeverExceedsTwentyPercent() {
        assertTrue(LightGuideGeometry.coneFillAlpha(5f, 90f) <= 0.2f)
        assertTrue(LightGuideGeometry.coneFillAlpha(-1f, 0f) >= 0f)
    }

    @Test fun rayCountAndDescribeAndVisible() {
        assertEquals(5, LightGuideGeometry.parallelRays(10f, 30f).size)
        assertEquals("Light from 45° at 30° elevation", LightGuideGeometry.describe(45.2f, 29.6f))
        assertTrue(LightGuideGeometry.visible(true, false))
        assertTrue(LightGuideGeometry.visible(false, true))
        assertTrue(!LightGuideGeometry.visible(false, false))
    }
}

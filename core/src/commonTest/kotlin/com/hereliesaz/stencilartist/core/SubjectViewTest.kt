package com.hereliesaz.stencilartist.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Depth for lighting is read from the subject alone, then put back where the subject was. */
class SubjectViewTest {
    private val red = 0xFFFF0000.toInt()
    private val picture = RgbaImage(6, 5, IntArray(30) { if (it % 6 in 2..3 && it / 6 in 1..3) red else 0 })

    @Test fun theViewIsTheSubjectsBoundsOnGrey() {
        val view = DepthLighting.subjectView(picture)!!
        assertEquals(2 to 3, view.image.width to view.image.height)
        assertEquals(red, view.image.pixels[0])
        val hole = RgbaImage(3, 1, intArrayOf(red, 0, red))
        assertEquals(0xFF7F7F7F.toInt(), DepthLighting.subjectView(hole)!!.image.pixels[1])
    }

    @Test fun depthGoesBackWhereItCameFrom() {
        val placed = DepthLighting.subjectView(picture)!!.place(FloatArray(6) { 1f }, 6, 5)
        assertEquals((0 until 30).map { if (picture.pixels[it] == red) 1f else 0f }, placed.toList())
    }

    @Test fun nothingVisibleHasNoView() {
        assertNull(DepthLighting.subjectView(RgbaImage(2, 2, IntArray(4))))
    }

    @Test fun theSubjectIsReadLargerThanThePicture() {
        val image = RgbaImage(100, 200, IntArray(20000) { red })
        assertEquals(DepthLighting.SUBJECT_EDGE, DepthLighting.input(image, DepthLighting.SUBJECT_EDGE).height)
        assertEquals(DepthLighting.INPUT_EDGE, DepthLighting.input(image).height)
    }
}

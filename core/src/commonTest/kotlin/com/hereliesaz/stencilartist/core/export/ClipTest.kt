package com.hereliesaz.stencilartist.core.export

import com.hereliesaz.stencilartist.core.vector.Lcg
import com.hereliesaz.stencilartist.core.vector.Point
import com.hereliesaz.stencilartist.core.vector.Ring
import com.hereliesaz.stencilartist.core.vector.Tracer
import com.hereliesaz.stencilartist.core.vector.randomMask
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.TimeSource

class ClipTest {
    private fun insideLoops(loops: List<List<Point>>, x: Double, y: Double) =
        loops.count { Ring(it, false).contains(x, y) } % 2 == 1

    @Test
    fun clippedLoopsCoverExactlyTheShapeInsideTheRectangle() {
        val rnd = Lcg(11)
        for (seed in 1L..25L) {
            val mask = randomMask(seed, 28, 24, 50)
            for (shape in Tracer.trace(mask, 28, 24)) {
                val x0 = rnd.below(20) + 0.37
                val y0 = rnd.below(16) + 0.61
                val rect = RectMm(x0, y0, x0 + 3 + rnd.below(10) + 0.13, y0 + 3 + rnd.below(10) + 0.29)
                val loops = Clip.shape(shape.outer.points, shape.holes.map { it.points }, rect)
                repeat(40) {
                    val x = rect.x0 + (rnd.below(100000) + 0.5) / 100000.0 * rect.width
                    val y = rect.y0 + (rnd.below(100000) + 0.5) / 100000.0 * rect.height
                    val expected = shape.rings.count { it.contains(x, y) } % 2 == 1
                    assertEquals(expected, insideLoops(loops, x, y), "seed $seed at $x,$y in $rect")
                }
            }
        }
    }

    @Test
    fun negativeZeroNeverReachesTheOutput() {
        val outer = listOf(Point(-5.0, -5.0), Point(5.0, -5.0), Point(5.0, 5.0), Point(-5.0, 5.0))
        // The rectangle's edges are -0.0 and 0.0; points that land on them must come out as +0.0.
        val loops = Clip.shape(outer, emptyList(), RectMm(-0.0, -0.0, 3.0, 3.0))
        assertTrue(loops.isNotEmpty())
        val coordinates = loops.flatten().flatMap { listOf(it.x, it.y) }
        assertTrue(coordinates.none { it == 0.0 && 1.0 / it < 0.0 }, "found -0.0 in $loops")
        assertEquals(
            listOf(Point(0.0, 0.0), Point(3.0, 0.0), Point(3.0, 3.0), Point(0.0, 3.0)).toSet(),
            loops.single().toSet(),
        )
    }

    @Test
    fun anEdgeThroughNegativeZeroStillClosesIntoOneLoop() {
        val outer = listOf(Point(-4.0, -4.0), Point(4.0, -4.0), Point(4.0, 4.0), Point(-4.0, 4.0))
        val loops = Clip.shape(outer, emptyList(), RectMm(0.0, -4.0, 4.0, -0.0))
        assertEquals(1, loops.size)
        assertEquals(16.0, kotlin.math.abs(Ring(loops.single(), false).signedArea), 1e-9)
    }

    @Test
    fun nearDegenerateGeometryNeverThrows() {
        val rnd = Lcg(3)
        val tiny = doubleArrayOf(0.0, 1e-13, -1e-13, 1e-10, -1e-10, 1e-9, 5e-10, 1e-7, -1e-7)
        var produced = 0
        for (case in 0 until 400) {
            val mask = randomMask(case.toLong() + 100, 16, 16, 55)
            for (shape in Tracer.trace(mask, 16, 16)) {
                // The rectangle sits on lattice lines, off by float-sized amounts, so ring edges graze,
                // overlap or just miss its sides.
                val x0 = rnd.below(10).toDouble() + tiny[rnd.below(tiny.size)]
                val y0 = rnd.below(10).toDouble() + tiny[rnd.below(tiny.size)]
                val rect = RectMm(
                    x0, y0,
                    x0 + 1 + rnd.below(6) + tiny[rnd.below(tiny.size)],
                    y0 + 1 + rnd.below(6) + tiny[rnd.below(tiny.size)],
                )
                // Jitter every vertex by float noise too, so edges are no longer exactly axis-aligned.
                fun jitter(points: List<Point>) =
                    points.map { Point(it.x + tiny[rnd.below(tiny.size)], it.y + tiny[rnd.below(tiny.size)]) }
                val loops = Clip.shape(jitter(shape.outer.points), shape.holes.map { jitter(it.points) }, rect)
                for (loop in loops) assertTrue(loop.size >= 3)
                produced += loops.size
            }
        }
        assertTrue(produced > 0)
    }

    @Test
    fun aSpikeTouchingTheRectangleSideAtAPointIsClippedWithoutFailing() {
        val outer = listOf(
            Point(0.0, 0.0), Point(10.0, 5.0), Point(0.0, 10.0), Point(10.0 + 1e-12, 5.0 - 1e-12),
            Point(20.0, 0.0), Point(20.0, 10.0), Point(10.0 + 2e-12, 5.0),
        )
        Clip.shape(outer, emptyList(), RectMm(0.0, 0.0, 10.0, 10.0))
    }

    @Test
    fun manyHolesAndSubintervalsClipInBoundedTime() {
        val holes = ArrayList<List<Point>>()
        for (i in 0 until 3000) {
            val x = 2.0 + (i % 60) * 3.0
            val y = 2.0 + (i / 60) * 1.0
            holes.add(listOf(Point(x, y), Point(x, y + 0.5), Point(x + 0.5, y + 0.5), Point(x + 0.5, y)))
        }
        val outer = listOf(Point(0.0, 0.0), Point(200.0, 0.0), Point(200.0, 100.0), Point(0.0, 100.0))
        val mark = TimeSource.Monotonic.markNow()
        val loops = Clip.shape(outer, holes, RectMm(1.0, 1.0, 100.0, 60.0))
        val ms = mark.elapsedNow().inWholeMilliseconds
        assertTrue(loops.size > 1000, "expected the holes inside the rectangle to survive, got ${loops.size}")
        assertTrue(ms < 5000, "clip took $ms ms")
    }
}

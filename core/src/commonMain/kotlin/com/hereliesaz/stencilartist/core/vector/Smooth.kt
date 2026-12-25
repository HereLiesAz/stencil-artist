package com.hereliesaz.stencilartist.core.vector

import kotlin.math.sqrt

/**
 * Chaikin corner cutting. Each pass replaces every corner with two points a quarter of the way along
 * its neighbouring edges, but never more than [MAX_CUT] pixels from the corner, so the staircase of a
 * traced mask is rounded while long edges and the corners between them stay where they are. Rings
 * stay closed, a ring of n points becomes 2n, and the curve stays inside the original polygon, so
 * outer rings shrink and holes shrink slightly with each pass.
 */
object Smooth {
    /** The most passes allowed: each doubles the point count. */
    const val MAX_ITERATIONS = 6

    /** The furthest along an edge, in pixels, that one pass cuts into a corner. */
    const val MAX_CUT = 0.5

    /** [ring] after [iterations] passes; 0 returns it unchanged. */
    fun ring(ring: Ring, iterations: Int): Ring {
        require(iterations in 0..MAX_ITERATIONS) { "smoothing must be 0..$MAX_ITERATIONS passes, got $iterations" }
        var pts = ring.points
        repeat(iterations) {
            val next = ArrayList<Point>(pts.size * 2)
            var prev = pts.last()
            for (p in pts) {
                val dx = p.x - prev.x
                val dy = p.y - prev.y
                val length = sqrt(dx * dx + dy * dy)
                val t = if (length > 0.0) minOf(0.25, MAX_CUT / length) else 0.25
                next.add(Point(prev.x + t * dx, prev.y + t * dy))
                next.add(Point(p.x - t * dx, p.y - t * dy))
                prev = p
            }
            pts = next
        }
        return if (iterations == 0) ring else Ring(pts, ring.isHole)
    }

    /** [ring] on every ring of [shape]. */
    fun shape(shape: Shape, iterations: Int): Shape =
        Shape(ring(shape.outer, iterations), shape.holes.map { ring(it, iterations) })
}

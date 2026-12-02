package com.hereliesaz.stencilartist.core.export

import com.hereliesaz.stencilartist.core.vector.Point
import com.hereliesaz.stencilartist.core.vector.Ring
import kotlin.math.abs
import kotlin.math.atan2

/**
 * Clips the CUT REGION of a shape (outer ring minus holes) to a rectangle, for vector cutters.
 *
 * A concave polygon can intersect one tile in several disconnected pieces. Sutherland-Hodgman
 * joins those pieces by overlapping/reversed edges on the tile border; plotters and lasers then cut
 * those edges twice. Instead, retain original edges inside the tile and add each rectangle-border
 * interval only when the material immediately INSIDE that interval belongs to the shape. Directed
 * segments form separate closed loops, with no artificial bridge or retraced border.
 *
 * Each original polygon is assumed simple, with holes contained in its outer ring (as produced by
 * the tracer). Output may contain multiple outer loops and hole loops. All output coordinates stay
 * in the ORIGINAL drawing frame; exporters translate a tile to their own origin.
 */
object Clip {
    private const val EPS = 1e-9
    private data class Edge(val start: Point, val end: Point)

    /** [p] with any -0.0 coordinate turned into 0.0: the two are equal as numbers but not as Point keys. */
    private fun norm(p: Point): Point = Point(p.x + 0.0, p.y + 0.0)

    /**
     * Whether the probe points of one tile side are inside a set of rings, answered from one pass over
     * the rings. The probe line is fixed ([horizontal]: y = [c], else x = [c]); the even-odd test along
     * it needs only where the rings cross that line, so those crossings are found once and sorted, and
     * each probe costs a binary search instead of a walk of every ring edge.
     */
    private class Crossings(rings: List<List<Point>>, horizontal: Boolean, c: Double) {
        private val at: DoubleArray

        init {
            var found = DoubleArray(16)
            var size = 0
            for (ring in rings) {
                var prev = ring.last()
                for (p in ring) {
                    // Along y = c the ray runs towards +x; along x = c it runs towards +y.
                    val pa = if (horizontal) p.y else p.x
                    val qa = if (horizontal) prev.y else prev.x
                    if ((pa > c) != (qa > c)) {
                        val value = if (horizontal) (prev.x - p.x) * (c - p.y) / (prev.y - p.y) + p.x
                        else (prev.y - p.y) * (c - p.x) / (prev.x - p.x) + p.y
                        if (size == found.size) found = found.copyOf(size * 2)
                        found[size++] = value
                    }
                    prev = p
                }
            }
            at = found.copyOf(size)
            at.sort()
        }

        /** Even-odd inside-ness of the point at [t] along the probe line. */
        fun inside(t: Double): Boolean {
            // Count crossings strictly beyond t: the first index whose value is > t.
            var lo = 0
            var hi = at.size
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (at[mid] > t) hi = mid else lo = mid + 1
            }
            return (at.size - lo) % 2 == 1
        }
    }

    /**
     * Clip an outer ring and all its [holes] as one cut region. Rings are oriented with cut
     * material to the right of travel (positive area for outer loops, negative for holes).
     * Preserves input points and ordering when the entire shape fits in [rect].
     */
    fun shape(outer: List<Point>, holes: List<List<Point>>, rect: RectMm): List<List<Point>> {
        require(outer.size >= 3 && holes.all { it.size >= 3 }) { "each ring needs three points" }
        require(rect.width > 0.0 && rect.height > 0.0) { "clip rectangle needs positive area" }
        val source = listOf(outer) + holes
        if (source.all { polygon -> polygon.all { p -> within(p, rect) } }) return source

        val edges = ArrayList<Edge>()
        for ((index, polygon) in source.withIndex()) {
            // Tracer uses clockwise outer and counter-clockwise hole winding in y-down space.
            // Normalize externally supplied shapes too, before assembling directed edges.
            val expectedPositive = index == 0
            val oriented = if ((area(polygon) > 0.0) == expectedPositive) polygon else polygon.asReversed()
            var previous = oriented.last()
            for (point in oriented) {
                val clipped = clipSegment(previous, point, rect)
                if (clipped != null && !onSameSide(clipped.start, clipped.end, rect)) {
                    edges.add(Edge(norm(clipped.start), norm(clipped.end)))
                }
                previous = point
            }
        }

        // Clockwise walk around the rectangle: top -> right -> bottom -> left. For every
        // subinterval, sample immediately INSIDE the tile, not directly on a polygon border.
        // Holes are subtracted here, so a tile swallowed by a hole yields NO cutting paths.
        val corners = listOf(
            norm(Point(rect.x0, rect.y0)), norm(Point(rect.x1, rect.y0)),
            norm(Point(rect.x1, rect.y1)), norm(Point(rect.x0, rect.y1)),
        )
        val boundaries = Array(4) { side -> mutableListOf(corners[side], corners[(side + 1) % 4]) }
        val rectX0 = rect.x0 + 0.0; val rectX1 = rect.x1 + 0.0; val rectY0 = rect.y0 + 0.0; val rectY1 = rect.y1 + 0.0
        for (edge in edges) for (point in listOf(edge.start, edge.end)) {
            if (point.y == rectY0) boundaries[0].add(point)
            if (point.x == rectX1) boundaries[1].add(point)
            if (point.y == rectY1) boundaries[2].add(point)
            if (point.x == rectX0) boundaries[3].add(point)
        }
        // Probe points differ only in their inset, so crossings are found once per (side, inset). Holes
        // are disjoint, so the parity of all their crossings together is odd exactly when one holds the point.
        class Testers(val outer: Crossings, val holes: Crossings)
        for (side in 0..3) {
            val sorted = boundaries[side].distinct().sortedBy { p ->
                when (side) {
                    0 -> p.x
                    1 -> p.y
                    2 -> -p.x
                    else -> -p.y
                }
            }
            val testers = HashMap<Double, Testers>()
            for (i in 1 until sorted.size) {
                val start = sorted[i - 1]
                val end = sorted[i]
                if (same(start, end)) continue
                val distance = abs(end.x - start.x) + abs(end.y - start.y)
                val probe = minOf(1e-6, distance / 8.0, rect.width / 8.0, rect.height / 8.0)
                val mx = (start.x + end.x) / 2.0
                val my = (start.y + end.y) / 2.0
                val horizontal = side == 0 || side == 2
                val line = when (side) {
                    0 -> rect.y0 + probe
                    1 -> rect.x1 - probe
                    2 -> rect.y1 - probe
                    else -> rect.x0 + probe
                }
                val tester = testers.getOrPut(probe) {
                    Testers(Crossings(listOf(outer), horizontal, line), Crossings(holes, horizontal, line))
                }
                val along = if (horizontal) mx else my
                if (tester.outer.inside(along) && !tester.holes.inside(along)) {
                    edges.add(Edge(start, end))
                }
            }
        }
        if (edges.isEmpty()) return emptyList()

        val outgoing = HashMap<Point, MutableList<Int>>()
        edges.forEachIndexed { index, edge -> outgoing.getOrPut(edge.start) { ArrayList(1) }.add(index) }
        val visited = BooleanArray(edges.size)
        val loops = ArrayList<List<Point>>()
        for (seed in edges.indices) {
            if (visited[seed]) continue
            val first = edges[seed].start
            val points = ArrayList<Point>()
            var next = seed
            while (true) {
                val edge = edges[next]
                visited[next] = true
                points.add(edge.start)
                if (edge.end == first) break
                val candidates = outgoing[edge.end]?.filterNot { visited[it] }.orEmpty()
                // A walk that cannot continue (float noise left a gap or a doubled edge) is closed straight
                // back to its start instead of failing the whole export; a sliver of that kind is dropped
                // below by the area test.
                if (candidates.isEmpty()) break
                // At a point touch, continue along the rightmost path to keep cut material
                // on the right rather than welding two otherwise separate components together.
                next = candidates.minBy { candidate ->
                    val other = edges[candidate]
                    val ax = edge.end.x - edge.start.x
                    val ay = edge.end.y - edge.start.y
                    val bx = other.end.x - other.start.x
                    val by = other.end.y - other.start.y
                    val radians = atan2(ax * by - ay * bx, ax * bx + ay * by)
                    if (radians < 0.0) radians + 2.0 * kotlin.math.PI else radians
                }
            }
            val clean = dedupe(points)
            if (clean.size >= 3 && abs(area(clean)) > EPS) loops.add(clean)
        }
        // Keep outer loops ahead of holes in SVG and DXF even when a tile splits one outer ring.
        return loops.sortedByDescending { area(it) }
    }

    /**
     * Legacy single-polygon clipping for callers that know the intersection is connected.
     * Multi-component cut geometry must use [shape]; it cannot be honestly returned as one ring.
     */
    fun ring(ring: List<Point>, rect: RectMm): List<Point> {
        val loops = shape(ring, emptyList(), rect)
        require(loops.size <= 1) { "ring meets tile in disconnected pieces; use Clip.shape" }
        return loops.firstOrNull().orEmpty()
    }

    private fun clipSegment(a: Point, b: Point, rect: RectMm): Edge? {
        val dx = b.x - a.x
        val dy = b.y - a.y
        var from = 0.0
        var to = 1.0
        fun keep(p: Double, q: Double): Boolean {
            if (p == 0.0) return q >= 0.0
            val t = q / p
            if (p < 0.0) {
                if (t > to) return false
                if (t > from) from = t
            } else {
                if (t < from) return false
                if (t < to) to = t
            }
            return true
        }
        if (!keep(-dx, a.x - rect.x0) || !keep(dx, rect.x1 - a.x) ||
            !keep(-dy, a.y - rect.y0) || !keep(dy, rect.y1 - a.y) ||
            to - from <= EPS) return null

        fun snapped(t: Double): Point {
            // Reconstructing a source endpoint with a + 1.0 * (b - a) need not equal b
            // bit-for-bit. The next edge uses b itself, so this would leave the directed
            // graph open even though the polygon is geometrically closed.
            val x = when (t) { 0.0 -> a.x; 1.0 -> b.x; else -> a.x + t * dx }
            val y = when (t) { 0.0 -> a.y; 1.0 -> b.y; else -> a.y + t * dy }
            return norm(Point(
                when {
                    abs(x - rect.x0) < EPS -> rect.x0
                    abs(x - rect.x1) < EPS -> rect.x1
                    else -> x
                },
                when {
                    abs(y - rect.y0) < EPS -> rect.y0
                    abs(y - rect.y1) < EPS -> rect.y1
                    else -> y
                },
            ))
        }
        return Edge(snapped(from), snapped(to))
    }

    private fun onSameSide(a: Point, b: Point, rect: RectMm): Boolean =
        (a.x == b.x && (a.x == rect.x0 || a.x == rect.x1)) ||
            (a.y == b.y && (a.y == rect.y0 || a.y == rect.y1))

    private fun within(p: Point, rect: RectMm): Boolean =
        p.x >= rect.x0 && p.x <= rect.x1 && p.y >= rect.y0 && p.y <= rect.y1

    private fun dedupe(points: List<Point>): List<Point> {
        val out = ArrayList<Point>(points.size)
        for (point in points) if (out.isEmpty() || !same(out.last(), point)) out.add(point)
        while (out.size > 1 && same(out.first(), out.last())) out.removeAt(out.lastIndex)
        return out
    }

    private fun same(a: Point, b: Point): Boolean =
        abs(a.x - b.x) < EPS && abs(a.y - b.y) < EPS

    private fun area(points: List<Point>): Double {
        var sum = 0.0
        var previous = points.last()
        for (point in points) {
            sum += previous.x * point.y - point.x * previous.y
            previous = point
        }
        return sum / 2.0
    }
}

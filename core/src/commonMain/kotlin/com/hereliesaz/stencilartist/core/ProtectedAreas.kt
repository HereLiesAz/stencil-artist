package com.hereliesaz.stencilartist.core

/**
 * Areas the artist has marked as detail to keep (a face, lettering). A protected pixel is not smoothed over by the
 * depth filter or the relief, not simplified by layer smoothing or edge closing, and is the last place a bridge
 * is cut. Marked with the mask brush's strokes: [MaskStroke.restore] protects, otherwise it unprotects; the last
 * stroke over a pixel wins.
 */
object ProtectedAreas {
    /** The protected pixels of [source] after [strokes], or null when nothing is protected. */
    fun mask(source: RgbaImage, strokes: List<MaskStroke>): BooleanArray? {
        if (strokes.isEmpty()) return null
        val w = source.width; val h = source.height
        val protected = BooleanArray(w * h)
        val scratch = RegionScratch(protected.size)
        for (stroke in strokes) {
            val mark: (Int) -> Unit = { protected[it] = stroke.restore }
            if (stroke.region) visitRegionPixels(source, stroke.points.single(), scratch, mark)
            else visitBrushPixels(w, h, stroke.points, stroke.radius) { i, _ -> mark(i) }
        }
        return protected.takeIf { p -> p.any { it } }
    }

    /** [source] with the protected pixels washed with a pale tint, so the marked areas read against the picture. */
    fun overlay(source: RgbaImage, strokes: List<MaskStroke>): RgbaImage {
        val protected = mask(source, strokes) ?: return source
        return RgbaImage(source.width, source.height, IntArray(source.pixels.size) { i ->
            val p = source.pixels[i]
            if (!protected[i]) p else {
                val r = (p shr 16 and 255) / 2 + 127; val g = (p shr 8 and 255) / 2 + 24; val b = (p and 255) / 2 + 40
                (p and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
            }
        })
    }

    /**
     * Depth informs the stencil's edges: where depth jumps (the edge of a nose, a jaw against the neck, a hand over
     * a sleeve) the layer edge belongs to the picture, so smoothing and closing must not round it off. Marks every
     * visible pixel within one step of a depth jump of at least [JUMP] of the subject's near-to-far spread (2nd to 98th
     * percentile, so one stray value cannot set the threshold). A near object under 2% of the subject on a flat
     * background falls outside that spread; then steps of at least [MIN_SPREAD] count, where two neighbouring pairs
     * make the same step (a lone stray pixel has no such run). Null when there is no edge either way.
     */
    fun depthEdges(source: RgbaImage, depth: FloatArray, width: Int = source.width, jump: Float = JUMP): BooleanArray? {
        require(depth.size == source.pixels.size) { "Depth doesn't match the image" }
        val h = depth.size / width
        val (lo, hi) = DepthLighting.robustRange(source, depth) ?: return null
        val spread = hi - lo
        val flat = spread < MIN_SPREAD
        val step = if (flat) MIN_SPREAD else jump * spread
        fun visible(i: Int) = source.pixels[i] ushr 24 != 0
        // The step from i to j, and the same one beside it (offset by [along]) on either side.
        fun jumps(i: Int, j: Int) = visible(i) && visible(j) && kotlin.math.abs(depth[j] - depth[i]) >= step
        fun runs(i: Int, j: Int, along: Int, before: Boolean, after: Boolean): Boolean {
            val rising = depth[j] > depth[i]
            fun same(o: Int) = jumps(i + o, j + o) && (depth[j + o] > depth[i + o]) == rising
            return (before && same(-along)) || (after && same(along))
        }
        val onEdge = BooleanArray(depth.size)
        for (y in 0 until h) for (x in 0 until width) {
            val i = y * width + x
            if (!visible(i)) continue
            val right = x + 1 < width && jumps(i, i + 1) && (!flat || runs(i, i + 1, width, y > 0, y + 1 < h))
            val down = y + 1 < h && jumps(i, i + width) && (!flat || runs(i, i + width, 1, x > 0, x + 1 < width))
            if (right || down) {
                onEdge[i] = true
                if (x + 1 < width && visible(i + 1)) onEdge[i + 1] = true
                if (y + 1 < h && visible(i + width)) onEdge[i + width] = true
            }
        }
        return onEdge.takeIf { m -> m.any { it } }
    }

    /** Both masks together: a pixel is kept if either keeps it. Either may be null. */
    fun union(a: BooleanArray?, b: BooleanArray?): BooleanArray? = when {
        a == null -> b
        b == null -> a
        else -> BooleanArray(a.size) { a[it] || b[it] }
    }

    /** A depth step this share of the subject's spread, between neighbours, is an edge. */
    const val JUMP = .15f

    /** A subject flatter than this (normalised depth, 2%..98% of its pixels) has no near part worth keeping. */
    const val MIN_SPREAD = .12f
}

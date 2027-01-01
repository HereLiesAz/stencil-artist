package com.hereliesaz.stencilartist.core

/**
 * Areas the artist has marked as detail to keep (a face, lettering). A protected pixel is not smoothed over by the
 * depth filter or the relief, not simplified by layer smoothing or edge closing, and is the last place a bridge
 * is cut. Marked with the mask brush's strokes: [MaskStroke.restore] protects, otherwise it unprotects; the last
 * stroke over a pixel wins.
 */
object ProtectedAreas {
    /** The protected pixels of [source] after [strokes], or null when nothing is protected. */
    fun mask(source: RgbaImage, strokes: List<MaskStroke>, over: BooleanArray? = null): BooleanArray? {
        if (strokes.isEmpty()) return over
        val w = source.width; val h = source.height
        require(over == null || over.size == w * h) { "the protected area is not the picture's size" }
        val protected = over?.copyOf() ?: BooleanArray(w * h)
        val scratch = RegionScratch(protected.size)
        for (stroke in strokes) {
            val mark: (Int) -> Unit = { protected[it] = stroke.restore }
            if (stroke.region) visitRegionPixels(source, stroke.points.single(), scratch, mark)
            else visitBrushPixels(w, h, stroke.points, stroke.radius) { i, _ -> mark(i) }
        }
        return protected.takeIf { p -> p.any { it } }
    }

    /**
     * The picture's own fine structure, protected without being asked: strands, rim light, features, lettering.
     * A pixel is on an edge when its brightness steps by [CONTRAST] or more to a neighbour, and edges that join
     * into a run of at least [minimumRun] pixels are detail. Shorter runs are speckle, and flat areas have no
     * edges at all, so smoothing and closing still clean both. Null when there is no detail.
     */
    fun detail(source: RgbaImage, minimumRun: Int = maxOf(MIN_RUN, maxOf(source.width, source.height) / 40)): BooleanArray? {
        val w = source.width; val h = source.height
        val size = w * h
        val value = IntArray(size) { VirtualPaintEvidence.valueOf(source.pixels[it]) }
        fun visible(i: Int) = source.pixels[i] ushr 24 != 0
        val edge = BooleanArray(size)
        fun compare(i: Int, j: Int) {
            if (visible(i) && visible(j) && kotlin.math.abs(value[i] - value[j]) >= CONTRAST) {
                edge[i] = true
                edge[j] = true
            }
        }
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (x + 1 < w) compare(i, i + 1)
            if (y + 1 < h) compare(i, i + w)
        }
        val detail = BooleanArray(size)
        val seen = BooleanArray(size)
        val run = IntArray(size)
        for (seed in 0 until size) {
            if (!edge[seed] || seen[seed]) continue
            var head = 0
            var tail = 1
            run[0] = seed
            seen[seed] = true
            while (head < tail) {
                val p = run[head++]
                val px = p % w
                val py = p / w
                for (ny in maxOf(0, py - 1)..minOf(h - 1, py + 1)) for (nx in maxOf(0, px - 1)..minOf(w - 1, px + 1)) {
                    val q = ny * w + nx
                    if (edge[q] && !seen[q]) {
                        seen[q] = true
                        run[tail++] = q
                    }
                }
            }
            if (tail >= minimumRun) for (k in 0 until tail) detail[run[k]] = true
        }
        return detail.takeIf { d -> d.any { it } }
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
     * visible pixel within one step of a depth jump of at least [JUMP] of the subject's near-to-far spread. Null when
     * there is no such jump, or no spread to measure against.
     */
    fun depthEdges(source: RgbaImage, depth: FloatArray, width: Int = source.width, jump: Float = JUMP): BooleanArray? {
        require(depth.size == source.pixels.size) { "Depth doesn't match the image" }
        val h = depth.size / width
        var lo = 1f; var hi = 0f
        for (i in depth.indices) if (source.pixels[i] ushr 24 != 0) { lo = minOf(lo, depth[i]); hi = maxOf(hi, depth[i]) }
        val spread = hi - lo
        if (spread < MIN_SPREAD) return null
        val step = jump * spread
        fun visible(i: Int) = source.pixels[i] ushr 24 != 0
        val onEdge = BooleanArray(depth.size)
        for (y in 0 until h) for (x in 0 until width) {
            val i = y * width + x
            if (!visible(i)) continue
            fun differs(j: Int) = visible(j) && kotlin.math.abs(depth[j] - depth[i]) >= step
            if ((x + 1 < width && differs(i + 1)) || (y + 1 < h && differs(i + width))) {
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

    /** A brightness step this large (of 255) between neighbours is an edge of the picture. */
    const val CONTRAST = 32

    /** The shortest run of edge pixels that is detail rather than speckle, in the smallest pictures. */
    const val MIN_RUN = 16

    /** A depth step this share of the subject's spread, between neighbours, is an edge. */
    const val JUMP = .15f

    /** A subject flatter than this (normalised depth, 2%..98% of its pixels) has no near part worth keeping. */
    const val MIN_SPREAD = .12f
}

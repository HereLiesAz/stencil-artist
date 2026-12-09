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
     * Depth informs the stencil: the nearest part of the subject (a face, a hand) is where the eye looks, so the
     * layers keep its detail and the bridges go round it, exactly as for a painted protected area. Null when the
     * subject has no real depth to speak of (its near-to-far spread is under [MIN_SPREAD]) or nothing is visible.
     */
    fun nearest(source: RgbaImage, depth: FloatArray, fraction: Float = NEAR_FRACTION): BooleanArray? {
        require(depth.size == source.pixels.size) { "Depth doesn't match the image" }
        val histogram = IntArray(256)
        var count = 0
        for (i in depth.indices) if (source.pixels[i] ushr 24 != 0) {
            histogram[(depth[i].coerceIn(0f, 1f) * 255f).toInt()]++
            count++
        }
        if (count == 0) return null
        fun percentile(rank: Int): Int {
            var n = 0
            for (i in histogram.indices) { n += histogram[i]; if (n > rank) return i }
            return 255
        }
        val far = percentile((count - 1) / 50)
        val near = percentile((count - 1) - (count - 1) / 50)
        if ((near - far) / 255f < MIN_SPREAD) return null
        val cut = percentile(((count - 1) * (1f - fraction)).toInt())
        val mask = BooleanArray(depth.size) { source.pixels[it] ushr 24 != 0 && (depth[it].coerceIn(0f, 1f) * 255f).toInt() >= cut }
        return mask.takeIf { m -> m.any { it } }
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

    /** A depth step this share of the subject's spread, between neighbours, is an edge. */
    const val JUMP = .15f

    /** The share of the subject, nearest first, that depth keeps detail in. */
    const val NEAR_FRACTION = .35f

    /** A subject flatter than this (normalised depth, 2%..98% of its pixels) has no near part worth keeping. */
    const val MIN_SPREAD = .12f
}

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
}

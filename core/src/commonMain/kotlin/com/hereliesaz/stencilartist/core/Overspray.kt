package com.hereliesaz.stencilartist.core

/**
 * Where controlled overspray buys the most: kept stock beside a cut where the picture fades from that
 * sheet's paint into the paint already under it. A flat stencil makes a hard step there; letting paint
 * creep under the edge, weaker the further it goes, gives the fade back without another layer.
 *
 * The result is one strength per pixel for each sheet (0 is none, 255 full paint), or null for a sheet
 * with nothing worth spraying. It is guidance and preview only: no cut moves.
 */
object Overspray {
    const val MIN_RANGE_MM = 2f
    const val MAX_RANGE_MM = 50f
    const val DEFAULT_RANGE_MM = 10f

    /** The widest fade planned, in working pixels. */
    private const val MAX_RANGE_PIXELS = 256
    /** Weaker than this share of the sheet's paint is not worth asking a hand to do. */
    private const val FAINTEST = .12f
    /** How much stronger the picture may get one pixel further out and still count as fading. */
    private const val SLACK = .08f
    /** A patch must lose at least this much strength across itself: flat mid-tone is not a gradient. */
    private const val SPREAD = .2f
    /** Paints closer than this (squared RGB distance) leave nothing to fade between. */
    private const val SAME_PAINT = 32 * 32

    /** [range] millimetres on a piece [printWidthMm] wide, in pixels of a stencil [width] across. */
    fun rangePixels(range: Float, printWidthMm: Double, width: Int): Int =
        (range * width / printWidthMm).toInt().coerceIn(1, MAX_RANGE_PIXELS)

    fun plan(source: RgbaImage, stencil: Separation, range: Int): List<ByteArray?> {
        require(source.width == stencil.width && source.height == stencil.height)
        require(range >= 1)
        val w = stencil.width
        val h = stencil.height
        val size = w * h
        val smallest = maxOf(12, size / 5000)
        // The base is sprayed first: it has nothing under it to fade into.
        return List(stencil.sheets.size) { sheet ->
            if (sheet == 0) return@List null
            val open = stencil.mask(sheet)
            val paint = stencil.sheets[sheet].color
            val wanted = FloatArray(size) { -1f }
            // Strength of this paint that would best match the picture at p, or 0 where spraying cannot help.
            fun want(p: Int): Float {
                if (wanted[p] >= 0f) return wanted[p]
                var value = 0f
                val below = stencil.index[p]
                val pixel = source.pixels[p]
                if (below != Separation.NONE && below < sheet && !open[p] && pixel ushr 24 >= 128) {
                    val under = stencil.sheets[below].color
                    var dot = 0
                    var length = 0
                    for (shift in intArrayOf(0, 8, 16)) {
                        val step = (paint shr shift and 255) - (under shr shift and 255)
                        dot += ((pixel shr shift and 255) - (under shr shift and 255)) * step
                        length += step * step
                    }
                    if (length >= SAME_PAINT) value = (dot.toFloat() / length).coerceIn(0f, 1f)
                }
                wanted[p] = value
                return value
            }

            val depth = IntArray(size) // 0: not reached; else pixels from the cut edge
            var frontier = IntArray(64)
            var count = 0
            fun push(p: Int) {
                if (count == frontier.size) frontier = frontier.copyOf(count * 2)
                frontier[count++] = p
            }
            fun neighbours(p: Int, visit: (Int) -> Unit) {
                val x = p % w
                val y = p / w
                for (ny in maxOf(0, y - 1)..minOf(h - 1, y + 1)) for (nx in maxOf(0, x - 1)..minOf(w - 1, x + 1)) {
                    val q = ny * w + nx
                    if (q != p) visit(q)
                }
            }
            for (p in 0 until size) if (open[p]) neighbours(p) { q ->
                if (depth[q] == 0 && want(q) >= FAINTEST) { depth[q] = 1; push(q) }
            }
            var d = 1
            while (count > 0 && d < range) {
                val level = frontier.copyOf(count)
                count = 0
                // Every other step leaves out the diagonals, so the reach rounds its corners instead of squaring them.
                val diagonals = d % 2 == 0
                for (p in level) {
                    var held = false
                    neighbours(p) { q ->
                        val straight = q % w == p % w || q / w == p / w
                        val t = want(q)
                        if (depth[q] == 0 && t >= FAINTEST && t <= wanted[p] + SLACK) {
                            if (straight || diagonals) { depth[q] = d + 1; push(q) } else held = true
                        }
                    }
                    // Its diagonals get their turn on the next step.
                    if (held) push(p)
                }
                d++
            }

            // Keep whole patches that are big, deep and really graded enough to spray by hand.
            val strength = ByteArray(size)
            var any = false
            val seen = BooleanArray(size)
            val patch = IntArray(size)
            for (start in 0 until size) {
                if (depth[start] == 0 || seen[start]) continue
                var head = 0
                var tail = 1
                patch[0] = start
                seen[start] = true
                var deepest = 0
                var low = 1f
                var high = 0f
                while (head < tail) {
                    val p = patch[head++]
                    deepest = maxOf(deepest, depth[p])
                    low = minOf(low, wanted[p])
                    high = maxOf(high, wanted[p])
                    neighbours(p) { q -> if (depth[q] != 0 && !seen[q]) { seen[q] = true; patch[tail++] = q } }
                }
                if (tail < smallest || deepest < minOf(3, range) || high - low < SPREAD) continue
                for (i in 0 until tail) {
                    val p = patch[i]
                    val reach = 1f - (depth[p] - 1f) / range
                    strength[p] = (minOf(wanted[p], reach) * 255f).toInt().toByte()
                }
                any = true
            }
            strength.takeIf { any }
        }
    }
}

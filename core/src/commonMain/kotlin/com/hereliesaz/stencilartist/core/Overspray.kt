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

    /** Coins taped behind a sheet lift it so paint creeps under: the fade one more coin is taken to buy. A starting guess. */
    const val MM_PER_COIN = 7.0
    const val MAX_COINS = 3
    private const val COIN_SPACING_MM = 40.0
    /** A common coin is a little over 20 mm across. */
    private const val COIN_RADIUS_MM = 11.0

    /** How far the middle of a stack must sit from any cut so the spray under the edge never reaches the coins. */
    fun coinSetBackMm(count: Int): Double = count * MM_PER_COIN + COIN_RADIUS_MM

    /** A stack of [count] coins behind the sheet, centred at pixel ([x], [y]). */
    class CoinSpot(val x: Int, val y: Int, val count: Int)

    /**
     * Where to tape coins for one sheet, spaced along the outer end of each patch of [strength], with a taller
     * stack where the fade from the openings in [open] runs further. A taller stack sits further from the cut
     * ([coinSetBackMm]); where there is no room for it the spot gets a shorter stack, or none.
     */
    fun coins(strength: ByteArray, open: BooleanArray, width: Int, mmPerPx: Double): List<CoinSpot> {
        val size = strength.size
        val height = size / width
        fun neighbours(p: Int, visit: (Int) -> Unit) {
            val x = p % width
            val y = p / width
            for (ny in maxOf(0, y - 1)..minOf(height - 1, y + 1)) for (nx in maxOf(0, x - 1)..minOf(width - 1, x + 1)) {
                val q = ny * width + nx
                if (q != p) visit(q)
            }
        }
        // Pixels from the cut edge, through marked stock only.
        val depth = IntArray(size)
        val queue = IntArray(size)
        var tail = 0
        fun reach(q: Int, d: Int) {
            if (depth[q] == 0 && strength[q].toInt() != 0) { depth[q] = d; queue[tail++] = q }
        }
        for (p in 0 until size) if (open[p]) neighbours(p) { reach(it, 1) }
        var head = 0
        while (head < tail) {
            val p = queue[head++]
            neighbours(p) { reach(it, depth[p] + 1) }
        }

        // Pixels from the nearest opening, across all the stock.
        val clear = IntArray(size) { if (open[it]) 0 else -1 }
        var last = 0
        for (p in 0 until size) if (open[p]) queue[last++] = p
        var next = 0
        while (next < last) {
            val p = queue[next++]
            neighbours(p) { q -> if (clear[q] < 0) { clear[q] = clear[p] + 1; queue[last++] = q } }
        }
        // Step away from the cut until [need] pixels clear, or -1 where the stock closes in first.
        fun setBack(from: Int, need: Double): Int {
            var p = from
            while (clear[p] < need) {
                var further = p
                neighbours(p) {
                    // Straight out first: a diagonal step drifts along the edge.
                    val straight = it % width == p % width || it / width == p / width
                    if (clear[it] > clear[further] || (straight && further != p && clear[it] == clear[further])) further = it
                }
                if (further == p) return -1
                p = further
            }
            return p
        }

        val spacing = COIN_SPACING_MM / mmPerPx
        val spots = ArrayList<CoinSpot>()
        val seen = BooleanArray(size)
        for (start in 0 until size) {
            if (depth[start] == 0 || seen[start]) continue
            val patch = arrayListOf(start)
            seen[start] = true
            var i = 0
            while (i < patch.size) neighbours(patch[i++]) { q ->
                if (depth[q] != 0 && !seen[q]) { seen[q] = true; patch += q }
            }
            // The outer end of the fade: nothing beside it lies further from the cut.
            val ends = patch.filter { p ->
                var end = true
                neighbours(p) { if (depth[it] > depth[p]) end = false }
                end
            }.sortedByDescending { depth[it] }
            val own = spots.size
            for (end in ends) {
                val faded = depth[end] * mmPerPx
                var count = kotlin.math.ceil(faded / MM_PER_COIN).toInt().coerceIn(1, MAX_COINS)
                var at = setBack(end, maxOf(coinSetBackMm(count), faded + COIN_RADIUS_MM) / mmPerPx)
                while (at < 0 && count > 1) at = setBack(end, coinSetBackMm(--count) / mmPerPx)
                if (at < 0) continue
                val x = at % width
                val y = at / width
                val crowded = (own until spots.size).any {
                    val dx = (spots[it].x - x).toDouble()
                    val dy = (spots[it].y - y).toDouble()
                    dx * dx + dy * dy < spacing * spacing
                }
                if (!crowded) spots += CoinSpot(x, y, count)
            }
        }
        return spots
    }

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

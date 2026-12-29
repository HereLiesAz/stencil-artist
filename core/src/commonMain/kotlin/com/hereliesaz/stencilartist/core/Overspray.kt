package com.hereliesaz.stencilartist.core

import kotlin.math.roundToInt

/**
 * Where controlled overspray stands in for layers nobody cut: picture a few more layers between each pair of real
 * ones, stepping from the lower paint to the upper. Wherever one of those would have painted is marked on the
 * upper sheet's kept stock, at that step's strength, however far it lies from a cut.
 *
 * The result is one strength per pixel for each sheet (0 is none, 255 full paint), or null for a sheet
 * with nothing worth spraying. It is guidance and preview only: no cut moves.
 */
object Overspray {
    /** How many layers can be imagined between two real ones: more of them spray more of the picture, and heavier. */
    const val MIN_STEPS = 1
    const val MAX_STEPS = 6
    const val DEFAULT_STEPS = 2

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

    /** Paints closer than this (squared RGB distance) leave nothing to step between. */
    private const val SAME_PAINT = 32 * 32

    fun plan(source: RgbaImage, stencil: Separation, steps: Int = DEFAULT_STEPS): List<ByteArray?> {
        require(steps in MIN_STEPS..MAX_STEPS)
        require(source.width == stencil.width && source.height == stencil.height)
        val w = stencil.width
        val h = stencil.height
        val size = w * h
        val smallest = maxOf(12, size / 5000)
        // The base is sprayed first: it has nothing under it to step up from.
        return List(stencil.sheets.size) { sheet ->
            if (sheet == 0) return@List null
            val open = stencil.mask(sheet)
            val paint = stencil.sheets[sheet].color
            // The imagined step at each pixel, 0 where none would paint.
            val step = IntArray(size) { p ->
                val below = stencil.index[p]
                val pixel = source.pixels[p]
                // Only between neighbours in the spray order: further down, another sheet's steps apply.
                if (below == Separation.NONE || below != sheet - 1 || open[p] || pixel ushr 24 < 128) return@IntArray 0
                val under = stencil.sheets[below].color
                var dot = 0
                var length = 0
                for (shift in intArrayOf(0, 8, 16)) {
                    val rise = (paint shr shift and 255) - (under shr shift and 255)
                    dot += ((pixel shr shift and 255) - (under shr shift and 255)) * rise
                    length += rise * rise
                }
                if (length < SAME_PAINT) return@IntArray 0
                // The nearest of under, the steps and the paint itself; past the top step it is still the top step.
                (dot.toFloat() / length * (steps + 1)).roundToInt().coerceIn(0, steps)
            }

            // Keep patches big and wide enough to spray by hand: the soft rim along every edge is not a layer.
            val strength = ByteArray(size)
            var any = false
            val seen = BooleanArray(size)
            val patch = IntArray(size)
            for (start in 0 until size) {
                if (step[start] == 0 || seen[start]) continue
                var head = 0
                var tail = 1
                patch[0] = start
                seen[start] = true
                var wide = false
                while (head < tail) {
                    val p = patch[head++]
                    val x = p % w
                    val y = p / w
                    var surrounded = x in 1 until w - 1 && y in 1 until h - 1
                    for (ny in maxOf(0, y - 1)..minOf(h - 1, y + 1)) for (nx in maxOf(0, x - 1)..minOf(w - 1, x + 1)) {
                        val q = ny * w + nx
                        if (step[q] == 0) { surrounded = false; continue }
                        if (!seen[q]) { seen[q] = true; patch[tail++] = q }
                    }
                    if (surrounded) wide = true
                }
                if (tail < smallest || !wide) continue
                for (i in 0 until tail) strength[patch[i]] = (step[patch[i]] * 255 / (steps + 1)).toByte()
                any = true
            }
            strength.takeIf { any }
        }
    }
}

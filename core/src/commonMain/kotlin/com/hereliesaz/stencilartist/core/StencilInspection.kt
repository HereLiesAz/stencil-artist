package com.hereliesaz.stencilartist.core

/**
 * Read-only inspection of one committed cut sheet, in full-image coordinates.
 * The coloured raster is a diagnostic heatmap, never a printable sheet or separator input.
 * [narrowStockPixels] counts candidate pixels, not distinct bridges or measured material strength.
 */
data class CutInspection(
    val image: RgbaImage,
    val islands: Int,
    val fineCuts: Int,
    val narrowStockPixels: Int,
)

/** Inspect actual paint openings, including independent masks created by island repair. */
object StencilInspection {
    /** Plain opening: nothing to worry about, drawn dark so the shape stays readable. */
    const val OPENING = 0xFF252525.toInt()
    /** Heat ramp anchors: no worry, caution, certain failure. */
    const val SAFE = 0xFF2EB85C.toInt()
    const val WATCH = 0xFFF2C91B.toInt()
    const val DANGER = 0xFFD62748.toInt()

    /** Danger given to an opening narrower than the fine-cut threshold. */
    const val FINE_DANGER = 0.75f

    /** Stock thinner than this many minimum-bridge widths starts to warm up; at one width it is red. */
    private const val SAFE_AT_MULTIPLE = 4.0

    /** Heat colour for a danger in 0..1: green at 0, yellow at 0.5, red at 1. Out-of-range input is clamped. */
    fun heat(danger: Float): Int {
        val d = danger.coerceIn(0f, 1f)
        return if (d < 0.5f) blend(SAFE, WATCH, d * 2f) else blend(WATCH, DANGER, (d - 0.5f) * 2f)
    }

    private fun blend(from: Int, to: Int, t: Float): Int {
        fun channel(shift: Int): Int {
            val a = (from ushr shift) and 0xFF
            val b = (to ushr shift) and 0xFF
            return (a + (b - a) * t).toInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    /**
     * Colour every pixel by how much trouble it is in: the redder, the worse; the greener, the safer.
     * - Retained stock in a loose island (four-connected, never reaching the sheet edge): full red.
     * - Retained stock bridged by openings on both sides: warmer the thinner the bridge, red at or
     *   below [minimumStockMm], green from four times that. Widths are screened along rows,
     *   columns and both diagonals, and the thinnest one counts. A screening heuristic, not a
     *   material-strength analysis.
     * - Openings under 1.5 mm: [FINE_DANGER]. Every other opening is [OPENING].
     *
     * All geometry comes from [Separation.mask], not finished-colour indices. No masks change.
     * Only one sheet is analysed at a time.
     */
    fun inspect(
        separation: Separation,
        sheet: Int,
        physicalWidthMm: Double,
        minimumStockMm: Double,
    ): CutInspection {
        val w = separation.width
        val h = separation.height
        require(w > 0 && h > 0)
        require(physicalWidthMm.isFinite() && physicalWidthMm > 0.0)
        require(minimumStockMm.isFinite() && minimumStockMm > 0.0)
        val mask = separation.mask(sheet)
        val n = mask.size
        val mmPerPixel = physicalWidthMm / w
        val danger = FloatArray(n)

        // Thinnest bridged stock run through each pixel, in mm. A run touching the sheet edge is not
        // bounded by opposing openings, so it stays infinite. Narrow counts the union of all directions.
        val thickness = DoubleArray(n) { Double.POSITIVE_INFINITY }
        var narrow = 0
        fun markRun(first: Int, length: Int, dx: Int, dy: Int, step: Double) {
            val mm = length * step * mmPerPixel
            var i = first
            repeat(length) {
                if (mm < minimumStockMm && thickness[i] >= minimumStockMm) narrow++
                if (mm < thickness[i]) thickness[i] = mm
                i += dy * w + dx
            }
        }
        // Walk every line in direction (dx, dy). A run of stock counts only when an opening stops it at
        // both ends; its width is its pixel count, times sqrt(2) on a diagonal step.
        fun measureDirection(dx: Int, dy: Int) {
            val step = if (dx != 0 && dy != 0) kotlin.math.sqrt(2.0) else 1.0
            for (start in 0 until n) {
                val sx = start % w
                val sy = start / w
                val px = sx - dx
                val py = sy - dy
                if (px in 0 until w && py in 0 until h) continue // not the first cell of its line
                var x = sx
                var y = sy
                var runStart = -1 // index of the first stock cell in the current run, or -1
                var runLength = 0
                var bounded = false // an opening precedes the run
                while (x in 0 until w && y in 0 until h) {
                    val i = y * w + x
                    if (!mask[i]) {
                        if (runStart < 0) { runStart = i; runLength = 0 }
                        runLength++
                    } else {
                        if (runStart >= 0 && bounded) markRun(runStart, runLength, dx, dy, step)
                        runStart = -1
                        bounded = true
                    }
                    x += dx
                    y += dy
                }
            }
        }
        measureDirection(1, 0)
        measureDirection(0, 1)
        measureDirection(1, 1)
        measureDirection(1, -1)
        for (i in 0 until n) {
            if (!mask[i] && thickness[i].isFinite()) {
                danger[i] = ((SAFE_AT_MULTIPLE * minimumStockMm - thickness[i]) /
                    ((SAFE_AT_MULTIPLE - 1.0) * minimumStockMm)).toFloat().coerceIn(0f, 1f)
            }
        }

        // Four-connected components: loose stock islands go fully red, tiny openings turn warm.
        val visited = BooleanArray(n)
        val queue = IntArray(n)
        var islands = 0
        var fine = 0
        for (start in 0 until n) {
            if (visited[start]) continue
            val opening = mask[start]
            var head = 0
            var tail = 0
            queue[tail++] = start
            visited[start] = true
            var boundary = false
            var minX = w
            var maxX = -1
            var minY = h
            var maxY = -1
            while (head < tail) {
                val index = queue[head++]
                val x = index % w
                val y = index / w
                if (x == 0 || x == w - 1 || y == 0 || y == h - 1) boundary = true
                minX = minOf(minX, x); maxX = maxOf(maxX, x)
                minY = minOf(minY, y); maxY = maxOf(maxY, y)
                fun visit(next: Int) {
                    if (!visited[next] && mask[next] == opening) {
                        visited[next] = true
                        queue[tail++] = next
                    }
                }
                if (x > 0) visit(index - 1)
                if (x + 1 < w) visit(index + 1)
                if (y > 0) visit(index - w)
                if (y + 1 < h) visit(index + w)
            }
            val island = !opening && !boundary
            val tiny = opening && minOf(maxX - minX + 1, maxY - minY + 1) * mmPerPixel < FINE_CUT_MM
            if (island) islands++
            if (tiny) fine++
            if (island || tiny) {
                val level = if (island) 1f else FINE_DANGER
                for (q in 0 until tail) danger[queue[q]] = level
            }
        }

        val pixels = IntArray(n) { i -> if (mask[i] && danger[i] == 0f) OPENING else heat(danger[i]) }
        return CutInspection(RgbaImage(w, h, pixels), islands, fine, narrow)
    }

    private const val FINE_CUT_MM = 1.5
}

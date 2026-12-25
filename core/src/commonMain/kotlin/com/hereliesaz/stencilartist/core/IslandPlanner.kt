package com.hereliesaz.stencilartist.core

import kotlin.math.abs

/**
 * A physically safe island repair result. [unresolved] counts stock islands that still need
 * cross-layer reconstruction or an explicit artistic bridge; none are silently dropped.
 */
data class IslandPlan(
    val separation: Separation,
    val concealedBridges: Int,
    val unresolved: Int,
    val skipped: Boolean = false,
    /** Islands removed from an earlier cut and exactly repainted by existing later cuts. */
    val reconstructedIslands: Int = 0,
    /** Islands repaired with small later-layer source-matched corrective marks. */
    val sourceGuidedIslands: Int = 0,
    /** Number of expensive corrective-geometry validations, including rejected attempts. */
    val sourceGuidedAttempts: Int = 0,
    /** Extra concealed bridges cut in to bring weakly held islands up to a safe holding strength. */
    val reinforcedBridges: Int = 0,
    /** Existing bridges thickened for strength, each counted once per widening of its island. */
    val widenedBridges: Int = 0,
)

/**
 * Plans islands across the entire painting order. An unsupported stock island can be
 * removed by opening the earlier stencil over it if EVERY pixel is already painted by
 * a later sheet. Black may therefore be sprayed beneath a white detail, or beneath a
 * detail reconstructed jointly by grey and white. Otherwise, a negative brushstroke
 * bridge is allowed only where its entire footprint is concealed by later paint.
 * Both strategies keep the finished composite exactly unchanged. The strength pass is the exception:
 * layers adapt to one another, so it may cut a bridge through pixels no later sheet repaints when the
 * next sheet below shows through with a small colour shift ([ADAPT_SHIFT], or `maxColourShift`), or
 * when a later sheet of a similar colour can open up and paint it, provided that strands no new island there. When a processed
 * source is available, a small remaining gap may instead be filled with later-layer
 * paint that is strongly supported by the source, if the new opening does not create
 * a detached stock island in any later sheet. All other exposed details remain intact.
 *
 * Paths use 4-connected stock, trace shortest supported routes, and break equal-distance ties
 * along the source's luminance-contour tangent when one is available. Width is the minimum
 * physical connection specified by the caller, not a cosmetic stroke thickness. The stencil
 * must be scaled before that pixel width can be treated as a cutting-material guarantee.
 *
 * A bridge that would be visible or would exceed the search budget remains unresolved and
 * must appear in the existing contextual cutting tips. Users never have to guess what vanished.
 */
object IslandPlanner {
    /**
     * Largest image (width x height) that is planned: the 1600 px working edge squared. A sheet holds about
     * ten full-size arrays at once, so a bigger frame is declined with [IslandPlan.skipped] set and the
     * separation unchanged, the same answer as for a palette of more than 16 sheets.
     */
    const val MAX_PIXELS = 1600 * 1600

    private const val REINFORCE_ROUNDS = 2

    /** Default squared RGB distance a strength-pass bridge may shift the finished colour of a pixel (about 40 per channel). */
    const val ADAPT_SHIFT = 3 * 40 * 40

    /**
     * Border-supported retained stencil stock. The same four-connected rule is used
     * both to find unsupported islands and to reject new ones in correction layers.
     */
    private fun supportedStock(cut: BooleanArray, w: Int, h: Int): BooleanArray {
        val n = w * h
        val supported = BooleanArray(n)
        val queue = IntArray(n)
        var head = 0
        var tail = 0
        fun visit(pixel: Int) {
            if (!cut[pixel] && !supported[pixel]) {
                supported[pixel] = true
                queue[tail++] = pixel
            }
        }
        for (x in 0 until w) {
            visit(x)
            visit((h - 1) * w + x)
        }
        for (y in 0 until h) {
            visit(y * w)
            visit(y * w + w - 1)
        }
        while (head < tail) {
            val p = queue[head++]
            val x = p % w
            if (x > 0) visit(p - 1)
            if (x + 1 < w) visit(p + 1)
            if (p >= w) visit(p - w)
            if (p + w < n) visit(p + w)
        }
        return supported
    }

    /** Give each unsupported stock component a stable ID for split checks. */
    private fun unsupportedComponents(
        cut: BooleanArray,
        supported: BooleanArray,
        w: Int,
        h: Int,
    ): IntArray {
        val n = w * h
        val ids = IntArray(n)
        val queue = IntArray(n)
        var nextId = 0
        for (start in 0 until n) {
            if (cut[start] || supported[start] || ids[start] != 0) continue
            nextId++
            ids[start] = nextId
            var head = 0
            var tail = 1
            queue[0] = start
            while (head < tail) {
                val p = queue[head++]
                val x = p % w
                fun visit(q: Int) {
                    if (!cut[q] && !supported[q] && ids[q] == 0) {
                        ids[q] = nextId
                        queue[tail++] = q
                    }
                }
                if (x > 0) visit(p - 1)
                if (x + 1 < w) visit(p + 1)
                if (p >= w) visit(p - w)
                if (p + w < n) visit(p + w)
            }
        }
        return ids
    }

    fun repair(
        original: Separation,
        source: RgbaImage? = null,
        minimumBridgePixels: Int = 1,
        maxPathPixels: Int = 128,
        maxCorrectivePaintPixels: Int = 64,
        /** Printed width of the image; when set, weakly held islands are reinforced with extra concealed bridges. */
        physicalWidthMm: Double? = null,
        board: Posterboard = Posterboard(),
        /**
         * Layers adapt to each other: the strength pass may cut a bridge through pixels no later sheet repaints
         * if the finished colour there changes by no more than this squared RGB distance (the colour of the
         * next sheet below shows through). Zero keeps the finished image exactly unchanged.
         */
        maxColourShift: Int = ADAPT_SHIFT,
        /** Detail the artist protects: no bridge is cut through these pixels and no correction repaints them (an island that needs either is left, and reported). */
        protect: BooleanArray? = null,
    ): IslandPlan {
        require(protect == null || protect.size == original.width * original.height) { "the protected area is not the picture's size" }
        require(minimumBridgePixels >= 1 && maxPathPixels >= 1 && maxCorrectivePaintPixels >= 0)
        require(physicalWidthMm == null || (physicalWidthMm.isFinite() && physicalWidthMm > 0.0))
        require(source == null || (source.width == original.width && source.height == original.height))
        val w = original.width
        val h = original.height
        if (w <= 0 || h <= 0 || original.sheets.isEmpty()) return IslandPlan(original, 0, 0)
        // The separate-cut representation is intended for a practical painting stack. Avoid
        // materialising thousands of full-frame masks for huge palette separations.
        if (original.sheets.size > 16) return IslandPlan(original, 0, 0, skipped = true)
        if (w.toLong() * h > MAX_PIXELS) return IslandPlan(original, 0, 0, skipped = true)
        val cuts = original.sheets.indices.map { original.mask(it) }
        val renderedBefore = original.render()
        var repaired = 0
        var reconstructed = 0
        var sourceGuided = 0
        var sourceGuidedAttempts = 0
        var unresolved = 0
        var reinforced = 0
        var widened = 0
        val n = w * h
        val correctedPixels = BooleanArray(n)
        val adaptedPixels = BooleanArray(n)
        // Limit the work spent validating geometry for source-guided corrections.
        val maxSourceGuidedValidations = 16
        val maxSourceErrorSquared = 3 * 36 * 36
        fun colourError(a: Int, b: Int): Int {
            val dr = (a shr 16 and 255) - (b shr 16 and 255)
            val dg = (a shr 8 and 255) - (b shr 8 and 255)
            val db = (a and 255) - (b and 255)
            return dr * dr + dg * dg + db * db
        }
        val radius = minimumBridgePixels / 2

        for (sheet in cuts.indices) {
            val cut = cuts[sheet]
            // The material connected to the border remains in the stencil after cutting.
            val supported = supportedStock(cut, w, h)
            val queue = IntArray(n)
            var tail = 0
            var head = 0
            val visitedIsland = BooleanArray(n)
            val visitedPath = IntArray(n)
            val pathQueue = IntArray(n)
            val parent = IntArray(n)
            val depth = IntArray(n)
            var generation = 0

            // A bridge is permitted only where *all* of its footprint is hidden by later paint.
            // Squared colour change if this sheet stops painting pixel q: zero when later paint hides it, the
            // distance to the next sheet showing through otherwise, and effectively infinite over bare substrate.
            // Whether painting pixel q in `color` still looks right: no worse against its neighbours' finished colours
            // than the paint there now (plus the allowed shift), and, with a source image, no further from the
            // source than the paint there now by more than half the allowed shift.
            fun fits(q: Int, color: Int): Boolean {
                var r = 0; var g = 0; var b = 0; var count = 0
                val x = q % w
                val y = q / w
                for (dy in -1..1) for (dx in -1..1) {
                    if (dx == 0 && dy == 0 || x + dx !in 0 until w || y + dy !in 0 until h) continue
                    val v = renderedBefore[(y + dy) * w + x + dx]
                    if (v ushr 24 == 0) continue
                    r += v shr 16 and 255; g += v shr 8 and 255; b += v and 255; count++
                }
                val now = renderedBefore[q]
                if (count > 0 && now ushr 24 != 0) {
                    val mean = (0xFF shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
                    if (colourError(color, mean) > colourError(now, mean) + maxColourShift) return false
                }
                val truth = source?.pixels?.get(q)
                if (truth != null && now ushr 24 != 0 && colourError(truth, color) > colourError(truth, now) + maxColourShift / 2) return false
                return true
            }
            // The shift is measured from the finished colour the pixel had, not from this sheet's paint: an
            // earlier correction or loan may already show something else there, and shifts must not add up.
            fun lossError(q: Int): Int {
                if ((sheet + 1 until cuts.size).any { cuts[it][q] }) return 0
                val before = renderedBefore[q]
                if (before ushr 24 == 0) return Int.MAX_VALUE
                for (s in sheet - 1 downTo 0) if (cuts[s][q]) {
                    return if (fits(q, original.sheets[s].color)) colourError(before, original.sheets[s].color) else Int.MAX_VALUE
                }
                return Int.MAX_VALUE
            }
            // A later sheet whose colour is close enough to this one's to paint pixel q instead, or -1.
            fun lender(q: Int): Int {
                var best = -1
                var bestError = maxColourShift
                val before = renderedBefore[q]
                if (before ushr 24 == 0) return -1
                for (t in sheet + 1 until cuts.size) {
                    if (cuts[t][q]) continue
                    val e = colourError(before, original.sheets[t].color)
                    if (e <= bestError && fits(q, original.sheets[t].color)) { best = t; bestError = e }
                }
                return best
            }
            // mode 0: later paint already hides the pixel; 1: the sheet below shows through with a small shift;
            // 2: a later sheet of a similar colour opens up and paints it.
            fun canBridge(pixel: Int, reach: Int = radius, mode: Int = 0): Boolean {
                val x = pixel % w
                val y = pixel / w
                for (dy in -reach..reach) for (dx in -reach..reach) {
                    val xx = x + dx
                    val yy = y + dy
                    if (xx !in 0 until w || yy !in 0 until h) return false
                    val q = yy * w + xx
                    if (protect != null && protect[q]) return false
                    if (cut[q] && (sheet + 1 until cuts.size).none { cuts[it][q] } &&
                        !(mode >= 1 && lossError(q) <= maxColourShift) &&
                        !(mode >= 2 && lender(q) >= 0)) return false
                }
                return true
            }
            fun tangentScore(at: Int, candidate: Int): Int {
                val pixels = source?.pixels ?: return 0
                val x = at % w
                val y = at / w
                if (x <= 0 || x + 1 >= w || y <= 0 || y + 1 >= h) return 0
                fun light(p: Int): Int {
                    val v = pixels[p]
                    return ((v shr 16 and 255) * 299 + (v shr 8 and 255) * 587 +
                        (v and 255) * 114) / 1000
                }
                val gx = light(at + 1) - light(at - 1)
                val gy = light(at + w) - light(at - w)
                val dx = (candidate % w) - x
                val dy = (candidate / w) - y
                // Low cost when the path follows the luminance contour.
                return abs(gx * dx + gy * dy)
            }
            fun neighbours(p: Int, visit: (Int) -> Unit) {
                val x = p % w
                if (x > 0) visit(p - 1)
                if (x + 1 < w) visit(p + 1)
                if (p >= w) visit(p - w)
                if (p + w < n) visit(p + w)
            }

            for (start in 0 until n) {
                if (cut[start] || supported[start] || visitedIsland[start]) continue
                head = 0
                tail = 0
                queue[tail++] = start
                visitedIsland[start] = true
                while (head < tail) {
                    val p = queue[head++]
                    neighbours(p) { q ->
                        if (!cut[q] && !supported[q] && !visitedIsland[q]) {
                            visitedIsland[q] = true
                            queue[tail++] = q
                        }
                    }
                }
                // Painting order can eliminate this island entirely: open the earlier
                // stencil over its retained stock, then let existing later cuts restore
                // each pixel's final grey or white (or other later-layer) colour.
                // Only do this when every pixel will be restored. No new later cut is
                // invented, and no previously transparent or dark detail is destroyed.
                val restoredLater = (0 until tail).all { i ->
                    val pixel = queue[i]
                    (sheet + 1 until cuts.size).any { later -> cuts[later][pixel] }
                }
                if (restoredLater) {
                    for (i in 0 until tail) cut[queue[i]] = true
                    reconstructed++
                    continue
                }
                // Prefer a completely concealed negative-stroke bridge over a
                // source-guided correction, because the bridge changes no visible paint.
                generation++
                var searchHead = 0
                var searchTail = 0
                for (i in 0 until tail) {
                    neighbours(queue[i]) { q ->
                        if (cut[q] && visitedPath[q] != generation && canBridge(q)) {
                            visitedPath[q] = generation
                            parent[q] = -1
                            depth[q] = 1
                            pathQueue[searchTail++] = q
                        }
                    }
                }
                var destination = -1
                while (searchHead < searchTail && destination < 0) {
                    val p = pathQueue[searchHead++]
                    if (depth[p] > maxPathPixels) break
                    val options = ArrayList<Int>(4)
                    neighbours(p) { q -> options.add(q) }
                    options.sortBy { tangentScore(p, it) }
                    for (q in options) {
                        if (!cut[q] && supported[q]) {
                            destination = p
                            break
                        }
                        if (cut[q] && visitedPath[q] != generation && depth[p] < maxPathPixels && canBridge(q)) {
                            visitedPath[q] = generation
                            parent[q] = p
                            depth[q] = depth[p] + 1
                            pathQueue[searchTail++] = q
                        }
                    }
                }
                if (destination < 0) {
                    // If existing later cuts and concealed bridges cannot restore
                    // the island, try a limited source-guided correction. Every missing pixel must closely match
                    // an opaque later paint, and that paint must improve the source
                    // colour match over the current composite. A dark feature, uncertain
                    // detail, or transparent source pixel is never repainted on a guess.
                    if (source != null && sourceGuidedAttempts < maxSourceGuidedValidations &&
                        maxCorrectivePaintPixels > 0 && sheet + 1 < cuts.size) {
                        val targets = IntArray(tail) { -1 }
                        var missing = 0
                        var viable = true
                        for (i in 0 until tail) {
                            val pixel = queue[i]
                            if ((sheet + 1 until cuts.size).any { later -> cuts[later][pixel] }) continue
                            // A correction repaints this pixel, which protected detail never allows.
                            if (protect != null && protect[pixel]) {
                                viable = false
                                break
                            }
                            if (++missing > maxCorrectivePaintPixels) {
                                viable = false
                                break
                            }
                            val sampled = source.pixels[pixel]
                            if (sampled ushr 24 < 224) {
                                viable = false
                                break
                            }
                            val currentPaint = renderedBefore[pixel].let {
                                if (it ushr 24 == 0) original.sheets[sheet].color else it
                            }
                            val oldError = colourError(sampled, currentPaint)
                            var bestError = Int.MAX_VALUE
                            var secondBestError = Int.MAX_VALUE
                            var bestSheet = -1
                            for (later in sheet + 1 until cuts.size) {
                                val colour = original.sheets[later].color
                                if (colour ushr 24 != 255) continue
                                val error = colourError(sampled, colour)
                                if (error < bestError) {
                                    secondBestError = bestError
                                    bestError = error
                                    bestSheet = later
                                } else if (error < secondBestError) {
                                    secondBestError = error
                                }
                            }
                            // Two similarly good colours do not provide enough
                            // evidence to choose one by arbitrary sheet order.
                            if (bestSheet < 0 || bestError > maxSourceErrorSquared ||
                                bestError >= oldError || secondBestError - bestError <= 192) {
                                viable = false
                                break
                            }
                            targets[i] = bestSheet
                        }
                        if (viable && missing > 0) {
                            sourceGuidedAttempts++
                            val changedSheets = targets.filter { it >= 0 }.distinct()
                            val originalSupport = changedSheets.associateWith { later ->
                                supportedStock(cuts[later], w, h)
                            }
                            val originalIslands = changedSheets.associateWith { later ->
                                unsupportedComponents(cuts[later], originalSupport.getValue(later), w, h)
                            }
                            for (i in 0 until tail) if (targets[i] >= 0) {
                                cuts[targets[i]][queue[i]] = true
                            }
                            // A later paint stroke may close a cut ring and detach
                            // previously supported stock. Reject the whole correction
                            // instead of exchanging one island for another.
                            val safe = changedSheets.all { later ->
                                val afterSupport = supportedStock(cuts[later], w, h)
                                val afterIslands = unsupportedComponents(cuts[later], afterSupport, w, h)
                                val beforeSupport = originalSupport.getValue(later)
                                val beforeIslands = originalIslands.getValue(later)
                                val remainingComponents = HashMap<Int, Int>()
                                (0 until n).all { pixel ->
                                    if (cuts[later][pixel]) true else if (beforeSupport[pixel]) {
                                        afterSupport[pixel] // a supported piece must not be detached
                                    } else {
                                        val oldId = beforeIslands[pixel]
                                        if (oldId == 0) true else {
                                            val newId = afterIslands[pixel]
                                            val previous = remainingComponents[oldId]
                                            if (newId == 0 || (previous != null && previous != newId)) {
                                                false
                                            } else {
                                                remainingComponents[oldId] = newId
                                                true
                                            }
                                        }
                                    }
                                }
                            }
                            if (safe) {
                                for (i in 0 until tail) {
                                    cut[queue[i]] = true
                                    if (targets[i] >= 0) correctedPixels[queue[i]] = true
                                }
                                sourceGuided++
                                continue
                            }
                            for (i in 0 until tail) if (targets[i] >= 0) {
                                cuts[targets[i]][queue[i]] = false
                            }
                        }
                    }
                    unresolved++
                    continue
                }
                // Everything the carved route newly joins to the border stock is supported now: the
                // island, the footprint, and any other stock island that touches the footprint. The
                // fill reuses pathQueue, which the route search no longer needs.
                var fillTail = 0
                fun support(q: Int) {
                    if (!supported[q]) {
                        supported[q] = true
                        pathQueue[fillTail++] = q
                    }
                }
                var p = destination
                while (p >= 0) {
                    val x = p % w
                    val y = p / w
                    for (dy in -radius..radius) for (dx in -radius..radius) {
                        val q = (y + dy) * w + x + dx
                        cut[q] = false
                        support(q)
                    }
                    p = parent[p]
                }
                // The original disconnected stock is connected through the negative stroke.
                // No visible pixel was changed: the bridge footprint was fully later-painted.
                for (i in 0 until tail) support(queue[i])
                var fillHead = 0
                while (fillHead < fillTail) {
                    neighbours(pathQueue[fillHead++]) { q -> if (!cut[q]) support(q) }
                }
                repaired++
            }

            // Strength pass: an island that is bridged but held too weakly for the posterboard is helped in
            // one of two ways. Held lopsidedly (moment-limited), it gets a new bridge on the side opposite
            // the ones it has; held by too little cross-section (force-limited), its existing bridges are
            // widened first. Either way each change is sized by inverting the bridge strength formula for
            // the force still missing, then narrowed only as far as later paint needs to hide it. Only
            // pixels every later sheet repaints are touched, so the finished image cannot change.
            if (physicalWidthMm != null) {
                val mmPerPixel = physicalWidthMm / w
                val load = board.liftPressureKpa / 1000.0
                fun hidden(q: Int) = cut[q] && (sheet + 1 until cuts.size).any { cuts[it][q] }
                fun widthFor(forceN: Double) =
                    forceN * board.rootConcentration / (board.tensileMpa * board.thicknessMm) + 2 * board.edgeLossMm
                var round = 0
                var progressed = true
                while (round++ < REINFORCE_ROUNDS && progressed) {
                    progressed = false
                    val assessment = StencilInspection.assessIslands(cut, w, h, physicalWidthMm, board)
                    val weakIslands = assessment.islands.filter {
                        !it.anchored && it.bridges.isNotEmpty() && it.safety < StencilInspection.SAFETY_OK
                    }.sortedBy { it.safety }
                    if (weakIslands.isEmpty()) break
                    val members = HashMap<Int, ArrayList<Int>>()
                    for (island in weakIslands) members[island.id] = ArrayList()
                    for (pixel in 0 until n) members[assessment.body[pixel]]?.add(pixel)

                    val undoSheet = ArrayList<Int>()
                    val undoLent = ArrayList<IntArray>()
                    fun carve(q: Int, mode: Int): Boolean {
                        if (!cut[q]) return false
                        if (protect != null && protect[q]) return false
                        if (hidden(q)) { cut[q] = false; undoSheet += q; return true }
                        if (mode >= 1 && lossError(q) <= maxColourShift) {
                            adaptedPixels[q] = true; cut[q] = false; undoSheet += q; return true
                        }
                        if (mode >= 2) {
                            val t = lender(q)
                            if (t >= 0) {
                                adaptedPixels[q] = true; cut[q] = false; cuts[t][q] = true
                                undoSheet += q; undoLent += intArrayOf(t, q)
                                return true
                            }
                        }
                        return false
                    }
                    fun unsupportedCount(t: Int): Int {
                        val sup = supportedStock(cuts[t], w, h)
                        var c = 0
                        for (i in 0 until n) if (!cuts[t][i] && !sup[i]) c++
                        return c
                    }
                    fun rollback() {
                        for (q in undoSheet) cut[q] = true
                        for ((t, q) in undoLent) cuts[t][q] = false
                        undoSheet.clear(); undoLent.clear()
                    }
                    // A lending sheet loses stock where it paints; keep the change only if that strands no new island.
                    fun settle(): Boolean {
                        val lenders = undoLent.map { it[0] }.distinct()
                        val after = lenders.associateWith { unsupportedCount(it) }
                        for ((t, q) in undoLent) cuts[t][q] = false
                        val ok = lenders.all { after.getValue(it) <= unsupportedCount(it) }
                        for ((t, q) in undoLent) cuts[t][q] = true
                        if (!ok) rollback()
                        undoSheet.clear(); undoLent.clear()
                        return ok
                    }

                    fun widen(island: IslandInfo, neededN: Double): Boolean {
                        var changed = false
                        for (adapt in 0..2) {
                            if (changed) break
                            undoSheet.clear(); undoLent.clear()
                        val share = neededN / island.bridges.size
                        for (bridge in island.bridges) {
                            if (bridge.pixels.isEmpty()) continue
                            // Grow the bridge's footprint outward as far as the force it still owes asks for.
                            val reach = (kotlin.math.ceil((widthFor(share + StencilInspection.bridgeForceN(bridge.widthMm, board)) - bridge.widthMm) / mmPerPixel / 2).toInt())
                                .coerceIn(1, maxOf(1, minOf(w, h) / 4))
                            for (pixel in bridge.pixels) {
                                val x = pixel % w
                                val y = pixel / w
                                for (dy in -reach..reach) for (dx in -reach..reach) {
                                    val xx = x + dx
                                    val yy = y + dy
                                    if (xx !in 0 until w || yy !in 0 until h) continue
                                    val q = yy * w + xx
                                    if (carve(q, adapt)) changed = true
                                }
                            }
                        }
                        if (changed && !settle()) changed = false
                        }
                        return changed
                    }

                    fun addBridge(island: IslandInfo, neededN: Double): Boolean {
                        val pixels = members.getValue(island.id)
                        // Existing bridges pull toward one side; look for the opposite one first.
                        var pullX = 0.0
                        var pullY = 0.0
                        for (bridge in island.bridges) {
                            val force = StencilInspection.bridgeForceN(bridge.widthMm, board)
                            pullX += force * bridge.offsetXMm
                            pullY += force * bridge.offsetYMm
                        }
                        val lopsided = kotlin.math.sqrt(pullX * pullX + pullY * pullY) > 1e-9
                        val wideReach = (kotlin.math.ceil(widthFor(neededN) / mmPerPixel).toInt() / 2)
                            .coerceIn(radius, maxOf(radius, minOf(w, h) / 4))
                        for (adapt in 0..2) for (preferOpposite in if (lopsided) listOf(true, false) else listOf(false)) {
                            for (reach in wideReach downTo radius) {
                                generation++
                                var searchHead = 0
                                var searchTail = 0
                                for (pixel in pixels) {
                                    neighbours(pixel) { q ->
                                        if (cut[q] && visitedPath[q] != generation && canBridge(q, reach, adapt)) {
                                            val away = ((q % w) - island.centreX) * pullX + ((q / w) - island.centreY) * pullY
                                            if (!preferOpposite || away < 0.0) {
                                                visitedPath[q] = generation
                                                parent[q] = -1
                                                depth[q] = 1
                                                pathQueue[searchTail++] = q
                                            }
                                        }
                                    }
                                }
                                var target = -1
                                while (searchHead < searchTail && target < 0) {
                                    val p = pathQueue[searchHead++]
                                    if (depth[p] > maxPathPixels) break
                                    neighbours(p) { q ->
                                        if (target < 0) {
                                            val other = assessment.body[q]
                                            if (!cut[q] && other >= 0 && other != island.id) target = p
                                            else if (cut[q] && visitedPath[q] != generation && depth[p] < maxPathPixels && canBridge(q, reach, adapt)) {
                                                visitedPath[q] = generation
                                                parent[q] = p
                                                depth[q] = depth[p] + 1
                                                pathQueue[searchTail++] = q
                                            }
                                        }
                                    }
                                }
                                if (target >= 0) {
                                    undoSheet.clear(); undoLent.clear()
                                    var p = target
                                    while (p >= 0) {
                                        val x = p % w
                                        val y = p / w
                                        for (dy in -reach..reach) for (dx in -reach..reach) carve((y + dy) * w + x + dx, adapt)
                                        p = parent[p]
                                    }
                                    if (settle()) return true
                                }
                            }
                        }
                        return false
                    }

                    for (island in weakIslands) {
                        val neededN = maxOf(0.0, StencilInspection.SAFETY_OK * load * island.areaMm2 - island.holdingN)
                        val reachableN = island.bridges.sumOf { StencilInspection.bridgeForceN(it.widthMm, board) }
                        val momentLimited = island.holdingN < 0.9 * reachableN
                        val order = if (momentLimited) listOf(false, true) else listOf(true, false)
                        for (widenFirst in order) {
                            val did = if (widenFirst) widen(island, neededN) else addBridge(island, neededN)
                            if (did) {
                                if (widenFirst) widened++ else reinforced++
                                progressed = true
                                break
                            }
                        }
                    }
                }
            }
        }

        val after = Separation.fromMasks(w, h, original.sheets, cuts, original.liftZones, original.provenance)
        val renderedAfter = after.render()
        for (pixel in 0 until n) {
            if (renderedBefore[pixel] == renderedAfter[pixel]) continue
            if (adaptedPixels[pixel] && colourError(renderedBefore[pixel], renderedAfter[pixel]) <= maxColourShift) continue
            check(correctedPixels[pixel] && source != null &&
                colourError(source.pixels[pixel], renderedAfter[pixel]) <= maxSourceErrorSquared) {
                "Island planning changed an unapproved detail; refusing the repair"
            }
        }
        return IslandPlan(after, repaired, unresolved,
            reconstructedIslands = reconstructed, sourceGuidedIslands = sourceGuided,
            sourceGuidedAttempts = sourceGuidedAttempts, reinforcedBridges = reinforced, widenedBridges = widened)
    }
}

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
    /** Bridged islands whose bridges, after penalties, are too weak for their size. Loose islands are in [islands]. */
    val weakIslands: Int = 0,
)

/**
 * Posterboard and loading assumed by the island check. The defaults are estimates for wet,
 * cross-grain 14-16 pt paperboard lifted off fresh paint, not measured values; replace them with
 * test results. Strengths are N/mm² (MPa), lengths mm, pressure kPa.
 * - [tensileMpa]: cross-grain tensile strength when damp (dry is roughly 30; paint and humidity cost a third).
 * - [bendingMpa]: bending strength (modulus of rupture) when damp.
 * - [edgeLossMm]: material a cut ruins along each edge, so a strip carries its width minus two of these.
 * - [rootConcentration]: stress concentration where a bridge meets its island; sharp corners, so above 1.
 * - [liftPressureKpa]: out-of-plane pressure on an island when the stencil is peeled off wet paint.
 */
data class Posterboard(
    val thicknessMm: Double = 0.4,
    val tensileMpa: Double = 20.0,
    val bendingMpa: Double = 25.0,
    val edgeLossMm: Double = 0.2,
    val rootConcentration: Double = 2.0,
    val liftPressureKpa: Double = 5.0,
) {
    init {
        require(thicknessMm > 0 && tensileMpa > 0 && bendingMpa > 0 && edgeLossMm >= 0 && rootConcentration >= 1 && liftPressureKpa > 0)
    }
}

/** A bridge as seen from the island it holds: its width, and where it attaches relative to the island's centre (mm, image axes). */
data class BridgeSupport(
    val widthMm: Double,
    val offsetXMm: Double,
    val offsetYMm: Double,
    /** Body on the far side of the bridge, or -1 when unknown. */
    val neighbour: Int = -1,
    /** Most load, in N, the far side can pass on; a bridge to an island is only as good as that island's spare strength. */
    val forceLimitN: Double = Double.POSITIVE_INFINITY,
    /** Stock pixels on both sides of the cut that forms this bridge, for the planner to widen it. */
    val pixels: IntArray = IntArray(0),
)

/** One stock body found by [StencilInspection.assessIslands]. [safety] is 3 or more when safe, 1 or less when it fails; anchored bodies are held by the sheet. */
data class IslandInfo(
    val id: Int,
    val areaMm2: Double,
    val centreX: Double,
    val centreY: Double,
    val anchored: Boolean,
    val bridges: List<BridgeSupport>,
    val holdingN: Double,
    val safety: Double,
)

/** Result of [StencilInspection.assessIslands]: [body] is the body index of every stock pixel (-1 for openings); [islands] is indexed by body. */
class IslandAssessment(val body: IntArray, val islands: List<IslandInfo>)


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

    /** A neck wider than this is never a bridge, whatever the minimum setting says. */
    private const val BRIDGE_MAX_MM = 8.0

    /** A saddle narrower than this fraction of the smaller body's radius is a neck, not part of the body. */
    private const val NECK_RATIO = 0.6

    /** Safety factor (holding force over lift load) that is safe, and the one that is hopeless. */
    const val SAFETY_OK = 3.0
    const val SAFETY_HOPELESS = 1.0

    private fun effectiveWidthMm(widthMm: Double, board: Posterboard) = maxOf(0.0, widthMm - 2 * board.edgeLossMm)

    /** Out-of-plane load, in N, one bridge carries in tension/shear: strength times the surviving cross-section over the root stress concentration. */
    fun bridgeForceN(widthMm: Double, board: Posterboard = Posterboard()): Double =
        board.tensileMpa * board.thicknessMm * effectiveWidthMm(widthMm, board) / board.rootConcentration

    /** Bending moment, in N·mm, a bridge root resists before it tears: bending strength times the section modulus w·t²/6, over the concentration. */
    fun bridgeMomentNmm(widthMm: Double, board: Posterboard = Posterboard()): Double =
        board.bendingMpa * board.thicknessMm * board.thicknessMm * effectiveWidthMm(widthMm, board) / (6 * board.rootConcentration)

    /**
     * Largest out-of-plane load, in N at the island's centre, its bridges can hold. Statics of a rigid
     * island on bridges: bridge i takes a share R_i of the load, 0 ≤ R_i ≤ [bridgeForceN]; the shares
     * sum to the load, and their moment about the island's centre, Σ R_i·offset_i, must be taken by
     * the bridge roots in bending, at most Σ [bridgeMomentNmm]. The bridges can shift load between
     * themselves, so the capacity is the largest ΣR meeting both limits. Bridges on opposite sides
     * balance their moments and hold the sum of their forces; bridges all on one side cannot, so a
     * lone bridge holds only M/d, a hinge. No width cutoff: strength is continuous in width and
     * reaches zero only when edge loss eats the strip.
     *
     * Solved through the dual of that small convex programme, g(λ) = Σ F_i·max(0, 1 − λ·offset_i)
     * + M·|λ|, whose minimum equals the capacity; nested ternary search finds it.
     */
    fun holdingForceN(bridges: List<BridgeSupport>, board: Posterboard = Posterboard()): Double {
        val raw = bridges.map { bridgeForceN(it.widthMm, board) }
        val forces = bridges.mapIndexed { i, b -> minOf(raw[i], b.forceLimitN) }
        val total = forces.sum()
        if (total <= 0.0) return 0.0
        // A bridge whose far side cannot pass on its full force also cannot resist its full root moment.
        val moment = bridges.indices.sumOf { i -> if (raw[i] > 0.0) bridgeMomentNmm(bridges[i].widthMm, board) * forces[i] / raw[i] else 0.0 }
        fun dual(lx: Double, ly: Double): Double {
            var sum = moment * kotlin.math.sqrt(lx * lx + ly * ly)
            for ((i, b) in bridges.withIndex()) sum += forces[i] * maxOf(0.0, 1.0 - (lx * b.offsetXMm + ly * b.offsetYMm))
            return sum
        }
        val range = minOf(1e4, total / maxOf(moment, 1e-9)) // the optimum satisfies M·|λ| ≤ ΣF
        fun minimise(f: (Double) -> Double): Double {
            var lo = -range
            var hi = range
            repeat(80) {
                val m1 = lo + (hi - lo) / 3
                val m2 = hi - (hi - lo) / 3
                if (f(m1) < f(m2)) hi = m2 else lo = m1
            }
            return f((lo + hi) / 2)
        }
        return minOf(total, minimise { lx -> minimise { ly -> dual(lx, ly) } })
    }

    /** Safety factor of an island of [areaMm2]: holding force over the lift pressure on its area. 3 or more is safe, 1 or less fails. */
    fun islandSecurity(holdingN: Double, areaMm2: Double, board: Posterboard = Posterboard()): Double =
        holdingN / maxOf(1e-9, board.liftPressureKpa / 1000.0 * areaMm2)

    /** Squared pixel distance from every pixel to the nearest [features] pixel (exact Euclidean transform); huge when there are none. */
    private fun distanceSquared(features: BooleanArray, w: Int, h: Int): DoubleArray {
        val big = 1e12
        val d = DoubleArray(w * h) { if (features[it]) 0.0 else big }
        val size = maxOf(w, h)
        val f = DoubleArray(size)
        val out = DoubleArray(size)
        val v = IntArray(size)
        val z = DoubleArray(size + 1)
        fun pass(length: Int, index: (Int) -> Int) {
            for (q in 0 until length) f[q] = d[index(q)]
            var k = 0
            v[0] = 0; z[0] = -big; z[1] = big
            for (q in 1 until length) {
                var s: Double
                while (true) {
                    val p = v[k]
                    s = ((f[q] + q.toDouble() * q) - (f[p] + p.toDouble() * p)) / (2.0 * q - 2.0 * p)
                    if (s <= z[k]) k-- else break
                }
                k++
                v[k] = q; z[k] = s; z[k + 1] = big
            }
            k = 0
            for (q in 0 until length) {
                while (z[k + 1] < q) k++
                val dq = (q - v[k]).toDouble()
                out[q] = dq * dq + f[v[k]]
            }
            for (q in 0 until length) d[index(q)] = out[q]
        }
        for (x in 0 until w) pass(h) { y -> y * w + x }
        for (y in 0 until h) pass(w) { x -> y * w + x }
        return d
    }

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
     * Find every stock body on a sheet and how well each is held. [mask] is true for openings. Bodies are
     * made by flooding the distance-to-opening map from the thickest stock outward (a merge tree): two
     * floods meeting at a saddle merge unless the saddle is a neck, under 8 mm across and under 60% of
     * the smaller body's radius. Necks stay as bridges between bodies, however short they are. Each
     * island's bridges feed [holdingForceN]; a bridge to another island only passes on what that
     * island can spare after holding itself, shared among the islands that lean on it, relaxed over a
     * few rounds so chains of islands are judged through every link. Linked islands also hold each
     * other: the load of a linked group must flow through its links down to anchored stock, the
     * islands behind each bottleneck are judged together on the links leaving it, and no member is
     * ever rated above what that flow can carry ([LinkFlow]).
     */
    fun assessIslands(
        mask: BooleanArray,
        w: Int,
        h: Int,
        physicalWidthMm: Double,
        board: Posterboard = Posterboard(),
    ): IslandAssessment {
        val n = mask.size
        require(w > 0 && h > 0 && n == w * h)
        require(physicalWidthMm.isFinite() && physicalWidthMm > 0.0)
        val mmPerPixel = physicalWidthMm / w
        // Segment the stock by flooding its distance-to-opening map from the thickest
        // pixel outward (a merge tree). Two floods meeting at a saddle merge into one body unless the
        // saddle is a neck: under 8 mm across and under 60% of the smaller body's radius. Necks stay
        // as bridges between bodies, however short they are.
        val distance = distanceSquared(mask, w, h)
        val limit = (w + h).toDouble()
        val key = IntArray(n) { if (mask[it]) -1 else (minOf(kotlin.math.sqrt(distance[it]), limit) * 8).toInt() }
        val keyCount = (limit * 8).toInt() + 2
        val bucketStart = IntArray(keyCount + 1)
        for (k in key) if (k >= 0) bucketStart[k + 1]++
        // Descending order: the thickest stock first.
        val order = IntArray(key.count { it >= 0 })
        run {
            val fill = IntArray(keyCount + 1)
            var running = 0
            for (k in keyCount - 1 downTo 0) { fill[k] = running; running += bucketStart[k + 1] }
            for (i in 0 until n) if (key[i] >= 0) order[fill[key[i]]++] = i
        }
        val parent = IntArray(n) { it }
        val peak = FloatArray(n)
        val done = BooleanArray(n)
        fun find(x: Int): Int {
            var root = x
            while (parent[root] != root) root = parent[root]
            var c = x
            while (parent[c] != root) { val next = parent[c]; parent[c] = root; c = next }
            return root
        }
        val neckLimitPx = BRIDGE_MAX_MM / 2 / mmPerPixel
        for (p in order) {
            val d = minOf(kotlin.math.sqrt(distance[p]), limit)
            peak[p] = d.toFloat()
            done[p] = true
            val x = p % w
            val y = p / w
            fun meet(q: Int) {
                if (!done[q]) return
                val a = find(p)
                val b = find(q)
                if (a == b) return
                if (d >= neckLimitPx || d >= NECK_RATIO * minOf(peak[a], peak[b])) {
                    parent[b] = a
                    peak[a] = maxOf(peak[a], peak[b])
                }
            }
            if (x > 0) meet(p - 1)
            if (x + 1 < w) meet(p + 1)
            if (y > 0) meet(p - w)
            if (y + 1 < h) meet(p + w)
        }
        val body = IntArray(n) { -1 } // region index per stock pixel
        val rootIndex = HashMap<Int, Int>()
        for (i in 0 until n) if (!mask[i]) body[i] = rootIndex.getOrPut(find(i)) { rootIndex.size }
        val bodies = rootIndex.size
        val bodyArea = IntArray(bodies)
        val bodyAnchored = BooleanArray(bodies)
        val centreX = DoubleArray(bodies)
        val centreY = DoubleArray(bodies)
        for (i in 0 until n) {
            val id = body[i]
            if (id < 0) continue
            val x = i % w
            val y = i / w
            bodyArea[id]++
            centreX[id] += x.toDouble()
            centreY[id] += y.toDouble()
            if (x == 0 || x == w - 1 || y == 0 || y == h - 1) bodyAnchored[id] = true
        }
        for (k in 0 until bodies) { centreX[k] /= bodyArea[k]; centreY[k] /= bodyArea[k] }
        // Interfaces between neighbouring bodies are the bridges. Group the touching pixel pairs of each
        // body pair into connected cuts; the pixels on one side of a cut count its width.
        val edges = HashMap<Long, ArrayList<IntArray>>() // (low body, high body) -> [low pixel, high pixel]
        fun touch(p: Int, q: Int) {
            val a = body[p]
            val b = body[q]
            if (a < 0 || b < 0 || a == b) return
            val key2 = if (a < b) a.toLong() shl 32 or b.toLong() else b.toLong() shl 32 or a.toLong()
            edges.getOrPut(key2) { ArrayList() } += if (a < b) intArrayOf(p, q) else intArrayOf(q, p)
        }
        for (i in 0 until n) {
            if (mask[i]) continue
            if (i % w + 1 < w) touch(i, i + 1)
            if (i + w < n) touch(i, i + w)
        }
        val support = List(bodies) { ArrayList<BridgeSupport>() }
        for ((pair, list) in edges) {
            val lowId = (pair ushr 32).toInt()
            val highId = (pair and 0xFFFFFFFFL).toInt()
            val at = HashMap<Int, ArrayList<Int>>() // low-side pixel -> edge indices
            for ((e, edge) in list.withIndex()) at.getOrPut(edge[0]) { ArrayList() } += e
            val taken = BooleanArray(list.size)
            for (first in list.indices) {
                if (taken[first]) continue
                val cut = ArrayList<Int>()
                val stack = ArrayList<Int>()
                stack += first
                taken[first] = true
                while (stack.isNotEmpty()) {
                    val e = stack.removeAt(stack.size - 1)
                    cut += e
                    val px = list[e][0] % w
                    val py = list[e][0] / w
                    for (dy in -1..1) for (dx in -1..1) {
                        val nx = px + dx
                        val ny = py + dy
                        if (nx !in 0 until w || ny !in 0 until h) continue
                        for (other in at[ny * w + nx].orEmpty()) if (!taken[other]) { taken[other] = true; stack += other }
                    }
                }
                val lowSide = cut.map { list[it][0] }.toSet()
                val highSide = cut.map { list[it][1] }.toSet()
                val widthMm = maxOf(1, minOf(lowSide.size, highSide.size)) * mmPerPixel
                val all = lowSide + highSide
                val cx = all.sumOf { (it % w).toDouble() } / all.size
                val cy = all.sumOf { (it / w).toDouble() } / all.size
                support[lowId] += BridgeSupport(widthMm, (cx - centreX[lowId]) * mmPerPixel, (cy - centreY[lowId]) * mmPerPixel, highId, pixels = all.toIntArray())
                support[highId] += BridgeSupport(widthMm, (cx - centreX[highId]) * mmPerPixel, (cy - centreY[highId]) * mmPerPixel, lowId, pixels = all.toIntArray())
            }
        }
        val load = board.liftPressureKpa / 1000.0
        val areaMm2 = DoubleArray(bodies) { bodyArea[it] * mmPerPixel * mmPerPixel }
        val hold = DoubleArray(bodies)
        val dependents = IntArray(bodies)
        val chained = BooleanArray(bodies)
        for (k in 0 until bodies) {
            if (bodyAnchored[k]) continue
            for (nb in support[k].map { it.neighbour }.distinct()) if (!bodyAnchored[nb]) { dependents[nb]++; chained[k] = true }
        }
        fun held(k: Int): Double {
            val limited = support[k].map { b ->
                if (bodyAnchored[b.neighbour]) b
                else b.copy(forceLimitN = maxOf(0.0, hold[b.neighbour] - load * areaMm2[b.neighbour]) / maxOf(1, dependents[b.neighbour]))
            }
            return holdingForceN(limited, board)
        }
        // Islands held only by the sheet are settled at once; chained ones relax from zero upward.
        for (k in 0 until bodies) if (!bodyAnchored[k] && !chained[k]) hold[k] = holdingForceN(support[k], board)
        repeat(6) {
            val next = hold.copyOf()
            for (k in 0 until bodies) if (!bodyAnchored[k] && chained[k]) next[k] = held(k)
            next.copyInto(hold)
        }
        // Relaxation starts every linked island at zero spare, so two that are each anchored on one side
        // would never credit each other. Judge each linked group by what can flow through its links down to
        // anchored stock ([LinkFlow]): the members behind each bottleneck are judged together, as one rigid
        // body on the links that leave that bottleneck towards the ground.
        val grouped = BooleanArray(bodies)
        val local = IntArray(bodies) { -1 }
        for (start in 0 until bodies) {
            if (bodyAnchored[start] || grouped[start]) continue
            val group = arrayListOf(start)
            grouped[start] = true
            var next = 0
            while (next < group.size) {
                for (b in support[group[next++]]) {
                    val other = b.neighbour
                    if (bodyAnchored[other] || grouped[other] || bridgeForceN(b.widthMm, board) <= 0.0) continue
                    grouped[other] = true
                    group += other
                }
            }
            if (group.size < 2) continue
            for ((i, k) in group.withIndex()) local[k] = i
            val flow = LinkFlow(DoubleArray(group.size) { load * areaMm2[group[it]] })
            for ((i, k) in group.withIndex()) for (b in support[k]) {
                val force = bridgeForceN(b.widthMm, board)
                if (force <= 0.0) continue
                if (bodyAnchored[b.neighbour]) flow.ground(i, force)
                else if (local[b.neighbour] > i) flow.link(i, local[b.neighbour], force)
            }
            val levels = flow.levels()
            val done = BooleanArray(group.size)
            for (level in levels) {
                for (i in level.members) done[i] = true
                // Bottleneck sets that do not touch one another share no rigid body.
                val member = level.members.map { group[it] }.toHashSet()
                val placed = HashSet<Int>()
                for (first in member) {
                    if (!placed.add(first)) continue
                    val cluster = arrayListOf(first)
                    var at = 0
                    while (at < cluster.size) {
                        for (b in support[cluster[at++]]) {
                            if (b.neighbour in member && bridgeForceN(b.widthMm, board) > 0.0 && placed.add(b.neighbour)) cluster += b.neighbour
                        }
                    }
                    val area = cluster.sumOf { areaMm2[it] }
                    val gx = cluster.sumOf { centreX[it] * mmPerPixel * areaMm2[it] } / area
                    val gy = cluster.sumOf { centreY[it] * mmPerPixel * areaMm2[it] } / area
                    // Towards the ground: anchored stock, and islands better held than this set. Links to
                    // worse-held islands (already settled) are its dependants and hold nothing.
                    val outer = cluster.flatMap { k ->
                        support[k].filter { bodyAnchored[it.neighbour] || (local[it.neighbour] >= 0 && !done[local[it.neighbour]]) }.map {
                            BridgeSupport(it.widthMm, centreX[k] * mmPerPixel + it.offsetXMm - gx, centreY[k] * mmPerPixel + it.offsetYMm - gy)
                        }
                    }
                    val perArea = holdingForceN(outer, board) / area
                    for (k in cluster) {
                        if (cluster.size > 1) hold[k] = maxOf(hold[k], minOf(holdingForceN(support[k], board), perArea * areaMm2[k]))
                        hold[k] = minOf(hold[k], level.safety * load * areaMm2[k])
                    }
                }
            }
            for (k in group) local[k] = -1
        }
        val islands = List(bodies) { k ->
            IslandInfo(
                k, areaMm2[k], centreX[k], centreY[k], bodyAnchored[k], support[k], hold[k],
                if (bodyAnchored[k]) Double.POSITIVE_INFINITY else islandSecurity(hold[k], areaMm2[k], board),
            )
        }
        return IslandAssessment(body, islands)
    }

    /**
     * Whether the opening made of the first [count] [pixels] is nowhere [limitPx] pixels wide. The width
     * at a pixel is the shortest run of opening through it along the row, the column and both diagonals,
     * so a bent or slanted slit is as narrow as it is, however large its bounding box.
     */
    internal fun narrowerThan(limitPx: Double, pixels: IntArray, count: Int, mask: BooleanArray, w: Int, h: Int): Boolean {
        for (at in 0 until count) {
            val x = pixels[at] % w
            val y = pixels[at] / w
            fun wide(dx: Int, dy: Int): Boolean {
                val step = if (dx != 0 && dy != 0) kotlin.math.sqrt(2.0) else 1.0
                var length = 1
                for (sign in -1..1 step 2) {
                    var xx = x + sign * dx
                    var yy = y + sign * dy
                    while (length * step < limitPx && xx in 0 until w && yy in 0 until h && mask[yy * w + xx]) {
                        length++
                        xx += sign * dx
                        yy += sign * dy
                    }
                }
                return length * step >= limitPx
            }
            if (wide(1, 0) && wide(0, 1) && wide(1, 1) && wide(1, -1)) return false
        }
        return true
    }

    /**
     * Colour every pixel by how much trouble it is in: the redder, the worse; the greener, the safer.
     * Stock held by the sheet edge is green; the minimum-bridge setting only feeds the thin-sheet count,
     * screened along rows, columns and both diagonals, and colours nothing.
     * - Retained stock in a loose island (four-connected, never reaching the sheet edge): full red.
     * - Bridged island (a stock body not touching the sheet edge): an engineering check against a
     *   [Posterboard]. Bodies come from flooding the distance-to-opening map;
     *   a narrow neck between two bodies is a bridge, however short. Each bridge is a strip
     *   whose strength and root bending follow from its width ([holdingForceN]); the island's
     *   safety factor is that holding force over the lift pressure on its area ([islandSecurity]),
     *   green from 3, red at 1 or less. An island that leans on other islands is judged through them
     *   ([assessIslands]).
     * - Openings nowhere 1.5 mm wide ([narrowerThan]): [FINE_DANGER]. Every other opening is [OPENING].
     *
     * All geometry comes from [Separation.mask], not finished-colour indices. No masks change.
     * Only one sheet is analysed at a time.
     */
    fun inspect(
        separation: Separation,
        sheet: Int,
        physicalWidthMm: Double,
        minimumStockMm: Double,
        board: Posterboard = Posterboard(),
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
        val queue = IntArray(n)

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
        val assessment = assessIslands(mask, w, h, physicalWidthMm, board)
        val body = assessment.body
        // Heat: a body not held by the sheet edge takes its island's danger. Stock in a body held by the
        // sheet is safe in this model; the minimum-bridge setting no longer colours anything.
        for (i in 0 until n) {
            val id = body[i]
            if (id < 0) continue
            val info = assessment.islands[id]
            if (!info.anchored) danger[i] = ((SAFETY_OK - info.safety) / (SAFETY_OK - SAFETY_HOPELESS)).toFloat().coerceIn(0f, 1f)
        }
        val weak = assessment.islands.count { !it.anchored && it.bridges.isNotEmpty() && it.safety <= (SAFETY_OK + SAFETY_HOPELESS) / 2 }

        // Four-connected components: loose stock islands go fully red, tiny openings turn warm.
        val visited = BooleanArray(n)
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
            while (head < tail) {
                val index = queue[head++]
                val x = index % w
                val y = index / w
                if (x == 0 || x == w - 1 || y == 0 || y == h - 1) boundary = true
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
            val tiny = opening && narrowerThan(FINE_CUT_MM / mmPerPixel, queue, tail, mask, w, h)
            if (island) islands++
            if (tiny) fine++
            if (island || tiny) {
                val level = if (island) 1f else FINE_DANGER
                for (q in 0 until tail) danger[queue[q]] = level
            }
        }

        val pixels = IntArray(n) { i -> if (mask[i] && danger[i] == 0f) OPENING else heat(danger[i]) }
        return CutInspection(RgbaImage(w, h, pixels), islands, fine, narrow, weak)
    }

    /**
     * Counts for one sheet. Kept as integers only: no heatmap is retained, so an aggregate over many
     * sheets costs O(sheets) memory regardless of picture size.
     */
    fun summariseAll(
        separation: Separation,
        physicalWidthMm: Double,
        minimumStockMm: Double,
        board: Posterboard = Posterboard(),
    ): AggregateRiskSummary {
        val rows = ArrayList<SheetRiskCounts>(separation.sheets.size)
        for (sheet in separation.sheets.indices) {
            val one = inspect(separation, sheet, physicalWidthMm, minimumStockMm, board)
            rows += SheetRiskCounts(sheet, one.islands, one.weakIslands, one.fineCuts, one.narrowStockPixels)
            // `one.image` is deliberately dropped here; only one sheet's raster is transiently live.
        }
        return AggregateRiskSummary(rows)
    }

    private const val FINE_CUT_MM = 1.5
}

/** Bounded, display-only summary of every actual sheet. Never a substitute for inspecting a chosen sheet. */
data class AggregateRiskSummary(val sheets: List<SheetRiskCounts>) {
    val looseIslands: Int get() = sheets.sumOf { it.looseIslands }
    val weakIslands: Int get() = sheets.sumOf { it.weakIslands }
    val fineCuts: Int get() = sheets.sumOf { it.fineCuts }
    val narrowStockPixels: Int get() = sheets.sumOf { it.narrowStockPixels }
}

/** One sheet's counts from [StencilInspection.summariseAll]. [sheet] is a zero-based actual sheet index. */
data class SheetRiskCounts(
    val sheet: Int,
    val looseIslands: Int,
    val weakIslands: Int,
    val fineCuts: Int,
    val narrowStockPixels: Int,
)

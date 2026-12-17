package com.hereliesaz.stencilartist.core

/** A neighbouring four-connected virtual region; [anchor] is its first row-major pixel. */
data class VirtualRegionNeighbour(val anchor: Int, val paintId: Int, val sharedEdges: Int)

/**
 * Spatial evidence for one selected atom of the fine plane. IDs are pixel anchors in the plane,
 * not physical sheet indices. [neighbourCount] includes neighbours omitted from the bounded list.
 */
data class VirtualRegion(
    val anchor: Int,
    val paintId: Int,
    val pixels: Int,
    val bounds: CropRect,
    val neighbours: List<VirtualRegionNeighbour>,
    val neighbourCount: Int,
)

/**
 * Non-destructive fine paint vocabulary: one signed 16-bit label per pixel, a fixed-size palette and
 * counts. Transparent pixels use -1. Colour IDs are the actual five-bit RGB cells (0..32767),
 * tone IDs are premultiplied HSV value (0..255), so IDs never depend on encounter order or target
 * sheet count. The original appearance remains available for exact refinement and alpha recovery.
 *
 * No full-size virtual masks are materialized. Connected regions are traversed with a reusable
 * pixel queue; neighbour queries allocate a bounded list for only the requested region.
 * This is information, never a [Separation] or a physical cutting plan.
 * The input image and protection array are borrowed immutable revision data; a new revision
 * must supply new arrays. Defensive fingerprints reject accidentally mutated cache inputs.
 */
class VirtualPaintEvidence private constructor(
    private val input: RgbaImage,
    private val labels: ShortArray,
    private val colours: IntArray,
    internal val counts: IntArray,
    internal val protectedCounts: IntArray,
    internal val boundarySteps: LongArray,
    private val tonal: Boolean,
    private val smoothing: Int,
    private val protect: BooleanArray?,
    private val featureAt: (Int) -> Int,
    private val featureBytes: Long,
) {
    private val inputFingerprint = input.pixels.contentHashCode()
    private val protectionFingerprint = protect?.contentHashCode()

    val width: Int get() = input.width
    val height: Int get() = input.height
    /** Occupied palette IDs in deterministic numerical order. */
    val paintIds: List<Int> = counts.indices.filter { counts[it] > 0 }
    val spatialRegions: Int = countRegions()
    val virtualLayers: Int get() = paintIds.size

    /** Lower bound on retained primitive array bytes (source is shared, list/object overhead excluded). */
    val retainedArrayBytes: Long get() = labels.size * 2L + colours.size * 4L +
        counts.size * 4L + protectedCounts.size * 4L + boundarySteps.size * 8L + featureBytes

    /** Fine paint ID at a linear pixel position; transparent source pixels have no paint. */
    fun paintIdAt(pixel: Int): Int? = labels.getOrNull(pixel)?.toInt()?.takeIf { it >= 0 }

    /** Exact evaluated feature; the separator still refines each pixel rather than flattening to its cell mean. */
    internal fun featureValueAt(pixel: Int): Int = featureAt(pixel)

    /** Cached evidence is valid only for the exact immutable input, mode, smoothing and protection. */
    internal fun matches(image: RgbaImage, tonal: Boolean, smoothing: Int, protect: BooleanArray?): Boolean =
        input === image && this.tonal == tonal && this.smoothing == smoothing && this.protect === protect &&
            inputFingerprint == image.pixels.contentHashCode() && protectionFingerprint == protect?.contentHashCode()

    /** Exact source or prepared sample, including original alpha; not the quantized representative. */
    fun sampleAt(pixel: Int): Int? = input.pixels.getOrNull(pixel)

    /** Opaque representative RGB for an occupied virtual paint, absent for unused cells. */
    fun paintColor(id: Int): Int? = colours.getOrNull(id)?.takeIf { counts[id] > 0 }

    /**
     * Reconstruct the uncut reference using the cell means, preserving per-pixel alpha. A tonal
     * ID measures premultiplied value, so undo that premultiplication for the straight-alpha
     * display (rather than applying opacity twice). Fully transparent pixels stay transparent.
     */
    fun render(): RgbaImage {
        require(inputFingerprint == input.pixels.contentHashCode()) { "Virtual evidence input was mutated" }
        return RgbaImage(width, height, IntArray(labels.size) { i ->
            val id = labels[i].toInt()
            val alpha = input.pixels[i] ushr 24
            if (id < 0 || alpha == 0) 0 else {
                val rgb = if (tonal) {
                    val value = ((id * 255 + alpha / 2) / alpha).coerceIn(0, 255)
                    value * 0x010101
                } else colours[id] and 0xFFFFFF
                (alpha shl 24) or rgb
            }
        })
    }

    /** Independent appearance error: compare reconstructed pixels, not palette assignment costs. */
    fun reconstructionError(reconstruction: RgbaImage = render()): QualityStats =
        ConsolidationQuality.reconstructionError(input, reconstruction)

    /**
     * Resolve the selected region and a sparse list of its distinct adjacent regions, not just
     * adjacent paints. Disconnected regions of the same paint therefore have different anchors.
     * Four-connected edges count once each; a transparent or out-of-frame seed has no region.
     * Only [maxNeighbours] entries are retained even for adversarial noise; no region masks persist.
     * [checkCancelled] lets UI callers abandon expensive queries when the selected point changes.
     */
    fun regionAt(x: Int, y: Int, maxNeighbours: Int = 64, checkCancelled: () -> Unit = {}): VirtualRegion? {
        checkCancelled()
        require(maxNeighbours in 0..4096)
        if (x !in 0 until width || y !in 0 until height) return null
        val seed = y * width + x
        val paint = paintIdAt(seed) ?: return null
        val seen = ByteArray(labels.size)
        val queue = IntArray(labels.size)
        val selectedCount = flood(seed, 1, seen, queue, checkCancelled)
        var anchor = seed
        var left = x; var top = y; var right = x; var bottom = y
        for (i in 0 until selectedCount) {
            if ((i and 4095) == 0) checkCancelled()
            val p = queue[i]
            anchor = minOf(anchor, p)
            left = minOf(left, p % width); right = maxOf(right, p % width)
            top = minOf(top, p / width); bottom = maxOf(bottom, p / width)
        }
        val adjacent = ArrayList<VirtualRegionNeighbour>()
        var totalNeighbours = 0
        // Scan only the selected region's bounding rectangle. The shared queue is now free for
        // adjacent floods, while byte marks keep the selected component intact.
        for (ry in top..bottom) for (rx in left..right) {
            if (rx == left && (ry - top) % 32 == 0) checkCancelled()
            val p = ry * width + rx
            if (seen[p].toInt() != 1) continue
            forEachNeighbour(p) { q ->
                if (seen[q].toInt() == 0 && labels[q].toInt() >= 0) {
                    val size = flood(q, 2, seen, queue, checkCancelled)
                    totalNeighbours++
                    if (adjacent.size < maxNeighbours) {
                        var first = q
                        var edges = 0
                        for (i in 0 until size) {
                            if ((i and 4095) == 0) checkCancelled()
                            val v = queue[i]
                            first = minOf(first, v)
                            forEachNeighbour(v) { n -> if (seen[n].toInt() == 1) edges++ }
                        }
                        adjacent += VirtualRegionNeighbour(first, labels[q].toInt(), edges)
                    }
                }
            }
        }
        return VirtualRegion(anchor, paint, selectedCount, CropRect(left, top, right + 1, bottom + 1),
            adjacent.sortedBy { it.anchor }, totalNeighbours)
    }

    private fun countRegions(): Int {
        val seen = ByteArray(labels.size)
        val queue = IntArray(labels.size)
        var count = 0
        for (seed in labels.indices) if (labels[seed].toInt() >= 0 && seen[seed].toInt() == 0) {
            flood(seed, 1, seen, queue)
            count++
        }
        return count
    }

    private inline fun forEachNeighbour(p: Int, action: (Int) -> Unit) {
        val x = p % width
        if (x > 0) action(p - 1)
        if (x < width - 1) action(p + 1)
        if (p >= width) action(p - width)
        if (p < labels.size - width) action(p + width)
    }

    private fun flood(seed: Int, mark: Byte, seen: ByteArray, queue: IntArray, checkCancelled: () -> Unit = {}): Int {
        val paint = labels[seed]
        var head = 0; var tail = 1
        queue[0] = seed; seen[seed] = mark
        while (head < tail) {
            if ((head and 4095) == 0) checkCancelled()
            forEachNeighbour(queue[head++]) { next ->
                if (seen[next].toInt() == 0 && labels[next] == paint) {
                    seen[next] = mark
                    queue[tail++] = next
                }
            }
        }
        return tail
    }

    companion object {
        private const val COLOUR_CELLS = 1 shl 15

        /** Immutable full-source reference; no subject exclusion, smoothing, lighting or sheet reduction. */
        fun fromSource(image: RgbaImage, tonal: Boolean): VirtualPaintEvidence =
            if (tonal) tone(image, ByteArray(image.pixels.size) { valueOf(image.pixels[it]).toByte() }, null, 1)
            else build(image, false, { image.pixels[it] and 0xFFFFFF }, null, 1, 0)

        /** The same deterministic colour cell used by the progressive and legacy colour separators. */
        internal fun colourId(rgb: Int): Int =
            (((rgb ushr 19) and 31) shl 10) or (((rgb ushr 11) and 31) shl 5) or ((rgb ushr 3) and 31)

        /** The existing tonal separator classifies by alpha-premultiplied HSV value. */
        internal fun valueOf(argb: Int): Int {
            val alpha = argb ushr 24
            return maxOf(Subject.premultiply((argb ushr 16) and 255, alpha),
                Subject.premultiply((argb ushr 8) and 255, alpha), Subject.premultiply(argb and 255, alpha))
        }

        /** Prepared colour features, supplied by the separator after its smoothing/protection pass. */
        internal fun colour(image: RgbaImage, rgbAt: (Int) -> Int, protect: BooleanArray?, smoothing: Int,
            featureBytes: Long = image.pixels.size * 3L): VirtualPaintEvidence =
            build(image, false, rgbAt, protect, smoothing, featureBytes)

        /** Prepared tonal features, supplied by the separator after its smoothing/protection pass. */
        internal fun tone(image: RgbaImage, values: ByteArray, protect: BooleanArray?, smoothing: Int): VirtualPaintEvidence {
            require(values.size == image.pixels.size)
            return build(image, true, { values[it].toInt() and 255 }, protect, smoothing, values.size.toLong())
        }

        private fun build(image: RgbaImage, tonal: Boolean, valueAt: (Int) -> Int, protect: BooleanArray?, smoothing: Int, featureBytes: Long): VirtualPaintEvidence {
            require(protect == null || protect.size == image.pixels.size)
            val cells = if (tonal) 256 else COLOUR_CELLS
            val labels = ShortArray(image.pixels.size) { -1 }
            val counts = IntArray(cells)
            val guarded = IntArray(cells)
            val boundary = LongArray(cells)
            val sums = if (tonal) emptyArray<LongArray>() else Array(3) { LongArray(cells) }
            for (i in labels.indices) {
                if (image.pixels[i] ushr 24 == 0) continue
                val rgb = valueAt(i)
                val id = if (tonal) rgb else colourId(rgb)
                labels[i] = id.toShort()
                counts[id]++
                if (protect?.get(i) == true) guarded[id]++
                if (!tonal) {
                    sums[0][id] += ((rgb ushr 16) and 255).toLong()
                    sums[1][id] += ((rgb ushr 8) and 255).toLong()
                    sums[2][id] += (rgb and 255).toLong()
                }
            }
            fun edge(a: Int, b: Int) {
                if (a >= 0 && b >= 0 && a != b) { boundary[a]++; boundary[b]++ }
            }
            val w = image.width; val h = image.height
            for (y in 0 until h) for (x in 0 until w) {
                val i = y * w + x
                val a = labels[i].toInt()
                if (x + 1 < w) edge(a, labels[i + 1].toInt())
                if (y + 1 < h) edge(a, labels[i + w].toInt())
            }
            val colours = IntArray(cells) { id ->
                val n = counts[id].toLong()
                if (n == 0L) 0 else {
                    fun mean(channel: Int) = ((sums[channel][id] * 2 + n) / (2 * n)).toInt()
                    val rgb = if (tonal) id * 0x010101 else (mean(0) shl 16) or (mean(1) shl 8) or mean(2)
                    0xFF000000.toInt() or rgb
                }
            }
            return VirtualPaintEvidence(image, labels, colours, counts, guarded, boundary, tonal, smoothing, protect, valueAt, featureBytes)
        }
    }
}

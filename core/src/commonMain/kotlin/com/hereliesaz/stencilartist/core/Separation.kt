package com.hereliesaz.stencilartist.core

/**
 * One sheet of a stencil: a single cut, sprayed in a single [color] (straight-alpha ARGB). A sheet
 * is not assumed to be a grey, and nothing downstream may assume it is.
 */
data class Sheet(val color: Int)

/**
 * How a sheet's cut relates to the sheets painted after it.
 *  - [OVERPAINT]: sheets are sprayed in order onto the same surface, each over the last, so a sheet
 *    also covers everything that later sheets will cover. The first sheet is the whole subject.
 *    This is how GraffitiXR's tonal stencil is laid, and it is why its sheets need no bridges
 *    between tones.
 *  - [EXCLUSIVE]: a sheet covers only the pixels that end up its own colour.
 */
enum class Coverage { OVERPAINT, EXCLUSIVE }

/**
 * How the physical stencil stack was consolidated from the fine virtual separation.
 * [virtualLayers] is the number of occupied fine paint candidates before consolidation;
 * [spatialRegions] is the number of 4-connected spatial components in the fine plane;
 * [requestedSheets] is the target sheet count; [achievedSheets] is the resulting physical count;
 * [protectedPixels] is the count of protected/edge pixels preserved during consolidation.
 */
data class ConsolidationProvenance(
    val virtualLayers: Int,
    val spatialRegions: Int,
    val requestedSheets: Int,
    val achievedSheets: Int,
    val protectedPixels: Int = 0,
)

/**
 * An image separated into sheets.
 *
 * [sheets] are in PAINT ORDER: `sheets[0]` goes down first. There may be any number of them, in any
 * colours. [index] holds, for every pixel, the position in [sheets] of the sheet whose colour the
 * finished piece shows there, or [NONE] where the piece is not painted at all (outside the subject).
 *
 * Every consumer (preview, PNG, vectoriser, cutter export) reads a separation through [covers],
 * [mask] and [render]. Legacy index-based sheets use nested masks. Independent cut masks may
 * intentionally repaint earlier colours, including areas cut away as structural bridges; their
 * finished pixel still belongs to the latest sheet that paints it. Consumers must never derive
 * cut geometry directly from [index].
 */
class Separation(
    val width: Int,
    val height: Int,
    val sheets: List<Sheet>,
    val index: IntArray,
    private val independentMasks: List<BooleanArray>? = null,
    /** Local soft-edge locations for controlled lift-and-overspray guidance. */
    val liftZones: List<LiftZone> = emptyList(),
    /** Summary of the fine virtual stack and consolidation outcome that produced this separation. */
    val provenance: ConsolidationProvenance? = null,
    /** Per sheet, how strongly paint may fade onto its kept stock (see [Overspray]); empty when not asked for. */
    val overspray: List<ByteArray?> = emptyList(),
) {
    init {
        require(index.size == width * height) { "expected ${width * height} pixels, got ${index.size}" }
        require(independentMasks == null || (independentMasks.size == sheets.size &&
            independentMasks.all { it.size == index.size })) { "independent mask count or dimensions differ from the sheets" }
    }

    /** Whether the cut of sheet [sheet] is open over pixel [pixel]. */
    fun covers(sheet: Int, pixel: Int, coverage: Coverage = Coverage.OVERPAINT): Boolean {
        val shown = index[pixel]
        if (independentMasks != null) return when (coverage) {
            Coverage.OVERPAINT -> independentMasks[sheet][pixel]
            Coverage.EXCLUSIVE -> shown == sheet && independentMasks[sheet][pixel]
        }
        if (shown == NONE) return false
        return when (coverage) {
            Coverage.OVERPAINT -> shown >= sheet
            Coverage.EXCLUSIVE -> shown == sheet
        }
    }

    /** The cut of sheet [sheet] as a mask: true where paint goes through. */
    fun mask(sheet: Int, coverage: Coverage = Coverage.OVERPAINT): BooleanArray {
        require(sheet in sheets.indices) { "no sheet $sheet in a ${sheets.size}-sheet stencil" }
        if (coverage == Coverage.OVERPAINT && independentMasks != null) return independentMasks[sheet].copyOf()
        return BooleanArray(index.size) { covers(sheet, it, coverage) }
    }

    /**
     * ARGB pixels of the stencil. With [sheet] null, the finished piece: every pixel in the colour of
     * the sheet it shows. With a sheet, that one sheet alone, in its colour, the rest transparent.
     * [NONE] is always transparent.
     */
    fun render(sheet: Int? = null, coverage: Coverage = Coverage.OVERPAINT): IntArray {
        if (sheet == null) return IntArray(index.size) { if (index[it] == NONE) 0 else sheets[index[it]].color }
        require(sheet in sheets.indices) { "no sheet $sheet in a ${sheets.size}-sheet stencil" }
        val color = sheets[sheet].color
        return IntArray(index.size) { if (covers(sheet, it, coverage)) color else 0 }
    }

    /**
     * View-only combined painting when sheets in [hidden] are turned off in the studio preview.
     * Uses actual sheet openings ([covers]) from the highest visible sheet down to 0 so hiding a top
     * sheet reveals the actual underpaint (including bridges and overpainted base) without changing
     * this separation or any export.
     */
    fun renderVisible(hidden: Set<Int>): IntArray {
        if (hidden.isEmpty()) return render()
        return IntArray(index.size) { pixel ->
            val last = index[pixel]
            if (last == NONE) 0
            else if (last !in hidden) sheets[last].color
            else {
                var top = last - 1
                while (top >= 0 && (top in hidden || !covers(top, pixel))) top--
                if (top < 0) 0 else sheets[top].color
            }
        }
    }

    /**
     * The painting after applying sheets 0 through [through], inclusive, in their actual order.
     * Earlier stock and concealed openings come from the real cuts, not a truncated visible rank.
     * Like [render], this is a flat-paint approximation; supplied ARGB is preserved.
     * Only one output raster is allocated, even for a large stack.
     */
    fun renderThrough(through: Int): IntArray {
        require(through in sheets.indices) { "no sheet $through in a ${sheets.size}-sheet stencil" }
        if (through == sheets.lastIndex) return render()
        return IntArray(index.size) { pixel ->
            val last = index[pixel]
            when {
                last == NONE -> 0
                last <= through -> sheets[last].color
                independentMasks == null -> sheets[through].color
                else -> {
                    var earlier = through
                    while (earlier >= 0 && !covers(earlier, pixel)) earlier--
                    if (earlier < 0) 0 else sheets[earlier].color
                }
            }
        }
    }

    /** Transparent display-only contour of actual openings, including hidden underpaint. */
    fun cutBoundaryPixels(sheet: Int): IntArray {
        val open = mask(sheet)
        return IntArray(open.size) { i ->
            val x = i % width
            val y = i / width
            if (open[i] && (x == 0 || y == 0 || x == width - 1 || y == height - 1 ||
                !open[i - 1] || !open[i + 1] || !open[i - width] || !open[i + width])) 0xFFFF375F.toInt() else 0
        }
    }

    /** Recolour an existing sheet, preserving all cuts, paint order, ranks, provenance and gradient guidance.
     * A duplicate paint is valid here: the cut geometry has already been made. */
    fun withSheetColor(sheet: Int, color: Int): Separation {
        require(sheet in sheets.indices)
        return Separation(width, height, sheets.mapIndexed { i, old -> if (i == sheet) Sheet(color or 0xFF000000.toInt()) else old },
            index.copyOf(), independentMasks?.map { it.copyOf() }, liftZones.toList(), provenance, overspray)
    }

    /** The same stencil with [left] and [top] pixels of bare, unpainted stock added before it. */
    fun padded(left: Int, top: Int): Separation {
        require(left >= 0 && top >= 0)
        val w = width + left
        val h = height + top
        fun at(p: Int) = (p / width + top) * w + p % width + left
        val ranks = IntArray(w * h) { NONE }
        for (p in index.indices) ranks[at(p)] = index[p]
        fun move(mask: BooleanArray) = BooleanArray(w * h).also { out -> for (p in mask.indices) out[at(p)] = mask[p] }
        fun move(strength: ByteArray) = ByteArray(w * h).also { out -> for (p in strength.indices) out[at(p)] = strength[p] }
        return Separation(w, h, sheets, ranks, independentMasks?.map(::move),
            liftZones.map { it.copy(x = it.x + left, y = it.y + top) }, provenance, overspray.map { it?.let(::move) })
    }

    /** Explicit user-erased background must not be filled by the automatic silhouette closure. */
    fun excluding(excluded: BooleanArray): Separation {
        require(excluded.size == index.size)
        if (excluded.none { it }) return this
        val ranks = IntArray(index.size) { if (excluded[it]) NONE else index[it] }
        val masks = independentMasks?.map { cut -> BooleanArray(cut.size) { cut[it] && !excluded[it] } }
        return Separation(width, height, sheets, ranks, masks, liftZones, provenance)
    }

    /** Attach gradient guidance without changing a single opening or its finished colour. */
    fun withLiftZones(zones: List<LiftZone>): Separation = Separation(
        width, height, sheets.toList(), index.copyOf(), independentMasks?.map { it.copyOf() }, zones.toList(), provenance, overspray,
    )

    /** Attach consolidation provenance without changing any cut mask or colour. */
    fun withProvenance(provenance: ConsolidationProvenance?): Separation = Separation(
        width, height, sheets.toList(), index.copyOf(), independentMasks?.map { it.copyOf() }, liftZones.toList(), provenance, overspray,
    )

    /** Attach overspray guidance without changing a single opening or flat colour. */
    fun withOverspray(strength: List<ByteArray?>): Separation {
        require(strength.isEmpty() || (strength.size == sheets.size && strength.all { it == null || it.size == index.size }))
        return Separation(width, height, sheets, index, independentMasks, liftZones, provenance, strength.toList())
    }

    /**
     * The painting with its overspray, after sheets 0 through [through] with those in [hidden] left off.
     * Without overspray this is [renderVisible] or [renderThrough].
     */
    fun renderSprayed(hidden: Set<Int> = emptySet(), through: Int = sheets.lastIndex): IntArray {
        val out = if (through < sheets.lastIndex) renderThrough(through) else renderVisible(hidden)
        for (sheet in 0..minOf(through, overspray.lastIndex)) {
            val strength = overspray[sheet] ?: continue
            if (sheet in hidden) continue
            val paint = sheets[sheet].color
            for (p in out.indices) {
                val a = strength[p].toInt() and 255
                if (a == 0 || out[p] == 0) continue
                var mixed = out[p] and 0xFF000000.toInt()
                for (shift in intArrayOf(0, 8, 16)) {
                    val under = out[p] shr shift and 255
                    mixed = mixed or ((under + ((paint shr shift and 255) - under) * a / 255) shl shift)
                }
                out[p] = mixed
            }
        }
        return out
    }

    /** Where to tape coins behind [sheet] on a piece with [mmPerPx]; empty without overspray. */
    fun coinSpots(sheet: Int, mmPerPx: Double): List<Overspray.CoinSpot> =
        overspray.getOrNull(sheet)?.let { Overspray.coins(it, mask(sheet), width, mmPerPx) }.orEmpty()

    /**
     * [render] of one sheet, with its overspray stock stippled (denser where the paint goes on heavier)
     * and each coin spot ringed, one ring per coin.
     */
    fun renderMarked(sheet: Int, mmPerPx: Double): IntArray {
        val out = render(sheet)
        val strength = overspray.getOrNull(sheet) ?: return out
        val cell = maxOf(2, width / 240)
        for (p in out.indices) {
            val a = strength[p].toInt() and 255
            if (a == 0 || out[p] != 0) continue
            val x = p % width / cell
            val y = p / width / cell
            if (a * 16 > STIPPLE[(y and 3) * 4 + (x and 3)] * 255) out[p] = sheets[sheet].color
        }
        // Rings in the sheet's paint with a contrasting edge, so they read on any background.
        val paint = sheets[sheet].color
        val edge = if ((paint shr 16 and 255) * 3 + (paint shr 8 and 255) * 6 + (paint and 255) < 1280) -1 else 0xFF000000.toInt()
        for (spot in coinSpots(sheet, mmPerPx)) for (ring in 1..spot.count) {
            val radius = cell * 3 * ring
            for (y in maxOf(0, spot.y - radius - cell)..minOf(height - 1, spot.y + radius + cell)) {
                for (x in maxOf(0, spot.x - radius - cell)..minOf(width - 1, spot.x + radius + cell)) {
                    val off = kotlin.math.abs(kotlin.math.hypot((x - spot.x).toDouble(), (y - spot.y).toDouble()) - radius)
                    if (off <= cell * .5) out[y * width + x] = paint else if (off <= cell) out[y * width + x] = edge
                }
            }
        }
        return out
    }

    companion object {
        /** 4x4 ordered-dither thresholds, in sixteenths. */
        private val STIPPLE = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

        /** [index] value of a pixel no sheet paints. */
        const val NONE = -1

        /**
         * Builds a separation from independent, aligned paint openings in spraying order.
         * Later paint may overlap or extend beyond earlier openings, unlike index-derived
         * nested masks. This is necessary for stroke-shaped bridges and cross-layer repairs:
         * the finished visible colour alone cannot describe where each sheet was cut.
         *
         * Each input mask is copied so subsequent editing cannot silently change the plan.
         * Unpainted pixels remain transparent; the last opening to cover a pixel is visible.
         */
        fun fromMasks(
            width: Int,
            height: Int,
            sheets: List<Sheet>,
            masks: List<BooleanArray>,
            liftZones: List<LiftZone> = emptyList(),
            provenance: ConsolidationProvenance? = null,
        ): Separation {
            require(width >= 0 && height >= 0) { "negative stencil dimensions" }
            require(masks.size == sheets.size) { "expected ${sheets.size} masks, got ${masks.size}" }
            val size = width * height
            require(masks.all { it.size == size }) { "independent masks must be ${width}x$height" }
            val copies = masks.map { it.copyOf() }
            val index = IntArray(size) { NONE }
            for (sheet in copies.indices) for (pixel in 0 until size) {
                if (copies[sheet][pixel]) index[pixel] = sheet
            }
            return Separation(width, height, sheets.toList(), index, copies, liftZones.toList(), provenance)
        }
    }
}

package com.hereliesaz.stencilartist.core

/** Which end of the tonal range is the base sheet, the one covering the whole subject. */
enum class Base {
    /** Decide from the image ([Tones.isDarkByArea]). */
    AUTO,

    /** Black base; lighter tones are laid over it. */
    DARK,

    /** White base; darker tones are laid over it. */
    LIGHT,
}

/**
 * The knobs of a tonal separation. The defaults are GraffitiXR's fixed values, so a default
 * [TonalParams] reproduces its stencil.
 *
 * @property sheets how many sheets to cut, 1..256 (one is the bare silhouette).
 * @property smoothing side of the median filter that simplifies brightness before it is split; odd.
 *   Larger merges small features into their surroundings. 1 turns it off. At most
 *   [Raster.MAX_KERNEL]; a larger value is rejected (the UI offers far less).
 * @property closing side of the square that closes each sheet's edge, in pixels. Larger fills wider
 *   notches and gaps. 1 turns it off. At most [Raster.MAX_KERNEL].
 * @property bias added to every threshold, in brightness levels (-255..255). Positive moves pixels
 *   towards the darker tones, negative towards the lighter.
 * @property base which end is the base sheet.
 * @property colors the sheets' colours in paint order, or null for the grey ramp ([Tones.ramp]).
 *   If given, there must be exactly [sheets] of them.
 * @property peaks the tone (0..255) each sheet collects around, darkest first: every pixel goes to the nearest.
 *   Null, or a list that is not one per sheet, lets the picture decide.
 */
data class TonalParams(
    val sheets: Int = 3,
    val smoothing: Int = 3,
    val closing: Int = 5,
    val bias: Int = 0,
    val base: Base = Base.AUTO,
    val colors: List<Int>? = null,
    val peaks: List<Int>? = null,
) {
    init {
        require(sheets in 1..MAX_SHEETS) { "a tonal stencil has 1..$MAX_SHEETS sheets, not $sheets" }
        require(smoothing >= 1 && smoothing % 2 == 1 && smoothing <= Raster.MAX_KERNEL) {
            "smoothing must be odd, 1..${Raster.MAX_KERNEL}, got $smoothing"
        }
        require(closing in 1..Raster.MAX_KERNEL) { "closing must be 1..${Raster.MAX_KERNEL}, got $closing" }
        require(bias in -255..255) { "bias is in brightness levels, -255..255, got $bias" }
        require(colors == null || colors.size == sheets) { "expected $sheets colours, got ${colors?.size}" }
        require(peaks == null || (peaks.all { it in 0..255 } && peaks.zipWithNext().all { (a, b) -> a < b })) {
            "tone peaks are brightness levels, darkest first, got $peaks"
        }
    }

    companion object {
        /**
         * The most sheets a TONAL separation can have: one per level of 8-bit brightness. It is a
         * limit of splitting by tone, not of a stencil; [Separation] has none.
         */
        const val MAX_SHEETS = 256
    }
}

/** A tonal separation, and whether the image was judged dark (dark base) or light. */
class TonalResult(val separation: Separation, val dark: Boolean, val evidence: VirtualPaintEvidence)

/**
 * Separates an image into sheets by TONE: GraffitiXR's stencil tool, without OpenCV and without
 * its limit of three sheets.
 *
 * The brightness of the image (V of HSV) is simplified with a median filter and split into as many
 * tones as there are sheets ([Tones.thresholds]). The image is judged dark or light
 * ([Tones.isDarkByArea]), which picks the base: the sheet that covers the whole subject. Every
 * further sheet covers its own tone and everything beyond it, and has its edge closed so it can be
 * cut. The sheets are meant to be sprayed in order, each over the last ([Coverage.OVERPAINT]).
 *
 * Transparent pixels are outside the subject: an image whose background has been removed keeps its
 * cut-out, with any hole inside the subject filled in on the base. A fully opaque image is all
 * subject.
 *
 * This is one way to make a [Separation]; a colour separator is another, and shares nothing with
 * this class but that output type.
 */
object TonalSeparator {

    /** Exact evaluated tone features, reusable independently of the requested sheet count. */
    fun prepareFine(image: RgbaImage, smoothing: Int, protect: BooleanArray? = null): VirtualPaintEvidence {
        require(smoothing in 1..Raster.MAX_KERNEL && smoothing % 2 == 1)
        require(protect == null || protect.size == image.pixels.size)
        if (smoothing == 1 && protect == null) return VirtualPaintEvidence.fromSource(image, tonal = true)
        val value = ByteArray(image.pixels.size) { VirtualPaintEvidence.valueOf(image.pixels[it]).toByte() }
        val smooth = if (value.isEmpty()) value else Raster.medianBlur(value, image.width, image.height, smoothing)
        val tone = if (protect == null || smoothing <= 1) smooth else ByteArray(value.size) { if (protect[it]) value[it] else smooth[it] }
        return VirtualPaintEvidence.tone(image, tone, protect, smoothing)
    }

    /** How many pixels of [evidence], prepared by tone, have each level. */
    fun histogram(evidence: VirtualPaintEvidence): IntArray = evidence.counts.copyOf()

    /** Whether the darkest tone is the base sheet. */
    fun isDark(image: RgbaImage, base: Base): Boolean = when (base) {
        Base.AUTO -> Tones.isDarkByArea(Subject.lumaHistogram(image))
        Base.DARK -> true
        Base.LIGHT -> false
    }

    /**
     * Where [sheets] tones of [histogram] sit when the picture decides: the mean of each split, darkest first.
     * Always [sheets] strictly rising levels.
     */
    fun peaksOf(histogram: IntArray, sheets: Int): List<Int> {
        val cuts = Tones.thresholds(histogram, sheets) ?: IntArray(0)
        val edges = listOf(-1) + cuts.toList() + 255
        val means = edges.zipWithNext().map { (from, to) ->
            var sum = 0L
            var n = 0L
            for (v in from + 1..to) { sum += v.toLong() * histogram[v]; n += histogram[v] }
            if (n == 0L) (from + to + 1) / 2 else (sum / n).toInt()
        }
        // Fewer splits than sheets were possible: share out the rest, then keep every peak apart.
        val out = IntArray(sheets) { means.getOrNull(it) ?: 255 }
        for (i in 0 until sheets) out[i] = out[i].coerceIn(if (i == 0) 0 else out[i - 1] + 1, 255 - (sheets - 1 - i))
        return out.toList()
    }

    /** Returns null for an empty/too-small image. [progressive] consolidates occupied value leaves
     * for automatic paints; explicit ramps and legacy projects retain their existing thresholds.
     * [evidence] may reuse exact tone features from the same immutable revision. */
    fun separate(image: RgbaImage, params: TonalParams = TonalParams(), protect: BooleanArray? = null,
        progressive: Boolean = false, evidence: VirtualPaintEvidence? = null): TonalResult? {
        require(protect == null || protect.size == image.pixels.size) { "the protected area is not the picture's size" }
        val w = image.width
        val h = image.height
        if (w < 2 || h < 2) return null
        val size = w * h

        val observed = BooleanArray(size) { image.pixels[it] ushr 24 != 0 }
        val virtual = evidence?.takeIf { it.matches(image, true, params.smoothing, protect) }
            ?: prepareFine(image, params.smoothing, protect)
        val histogram = virtual.counts
        val protectedHistogram = if (protect != null) virtual.protectedCounts else null
        val placed = params.peaks?.takeIf { it.size == params.sheets }
        val thresholds = (if (placed != null) IntArray(placed.size - 1) { (placed[it] + placed[it + 1]) / 2 }
        else if (progressive && params.colors == null)
            Tones.progressiveThresholds(histogram, params.sheets, protectedHistogram)
        else Tones.thresholds(histogram, params.sheets)) ?: return null
        val actualSheets = thresholds.size + 1
        for (i in thresholds.indices) thresholds[i] = (thresholds[i] + params.bias).coerceIn(0, 255)

        val dark = isDark(image, params.base)

        // The base is the complete silhouette: every pixel the cut-out kept, its gaps closed and its
        // enclosed holes filled.
        val silhouette = Subject.silhouette(observed, w, h)

        // Sheet s (s >= 1) is open where the image is beyond its threshold, moving away from the
        // base: lighter and lighter for a dark image, darker and darker for a light one. A pixel
        // shows the last sheet open over it. Taking the last, not the first that is shut, is what
        // keeps each sheet at least as large as the one after it once their edges are closed.
        val index = IntArray(size) { if (silhouette[it]) 0 else Separation.NONE }
        if (progressive && params.closing == 1) {
            // No-closing provisional/fine views classify each value once, rather than allocate
            // one full mask per level. The threshold comparisons are identical to the loop below.
            for (i in 0 until size) {
                if (!observed[i] || !silhouette[i]) continue
                val v = virtual.featureValueAt(i)
                var lo = 0
                var hi = thresholds.size
                while (lo < hi) {
                    val mid = (lo + hi) ushr 1
                    if (thresholds[mid] < v) lo = mid + 1 else hi = mid
                }
                index[i] = if (dark) lo else thresholds.size - lo
            }
        } else for (s in 1 until actualSheets) {
            val open = BooleanArray(size) { i ->
                val v = virtual.featureValueAt(i)
                if (dark) v > thresholds[s - 1] else v <= thresholds[actualSheets - 1 - s]
            }
            val closed = Raster.close(open, w, h, params.closing)
            // A filled-in hole was never seen, so it has no tone of its own: it stays on the base.
            for (i in 0 until size) {
                val shut = if (protect != null && protect[i]) open[i] else closed[i]
                if (shut && observed[i] && silhouette[i]) index[i] = s
            }
        }

        val sheets = params.colors?.map { Sheet(it) } ?: Tones.ramp(actualSheets, dark)
        val provenance = ConsolidationProvenance(
            virtualLayers = histogram.count { it > 0 },
            spatialRegions = virtual.spatialRegions,
            requestedSheets = params.sheets,
            achievedSheets = actualSheets,
            protectedPixels = virtual.protectedCounts.sum(),
        )
        return TonalResult(Separation(w, h, sheets, index, provenance = provenance), dark, virtual)
    }

}

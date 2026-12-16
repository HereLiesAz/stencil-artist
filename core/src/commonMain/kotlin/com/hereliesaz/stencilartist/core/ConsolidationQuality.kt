package com.hereliesaz.stencilartist.core

import kotlin.math.sqrt

/**
 * Measures how faithfully an actual sheet composition reproduces the source appearance. This is a
 * read-only measurement for artist-facing tradeoffs: it never changes a mask, a palette or an export.
 */
data class QualityStats(
    /** Mean Oklab distance over opaque source pixels that are also painted; lower is closer. */
    val meanDeltaE: Double,
    val maxDeltaE: Double,
    /** Pixels where the source and the actual composition disagree about transparency. */
    val alphaMismatch: Int,
    val comparedPixels: Int,
)

/** The progressive and legacy compositions measured against the same source. */
data class QualityComparison(val progressive: QualityStats, val legacy: QualityStats) {
    /** True when the progressive result is not measurably worse on mean appearance error. */
    val progressiveIsNoWorse: Boolean get() = progressive.meanDeltaE <= legacy.meanDeltaE + 1e-9
}

object ConsolidationQuality {

    /**
     * Compares [source] (the prepared appearance the artist is targeting) with the actual paint of
     * [separation]. Fully transparent source pixels must remain unpainted; counting them as a match
     * would hide a lost hole. Opaque pixels are compared in Oklab, the space the separator uses.
     */
    fun reconstructionError(source: RgbaImage, separation: Separation): QualityStats {
        require(source.width == separation.width && source.height == separation.height) { "the two pictures must align" }
        val painted = separation.render()
        var sum = 0.0
        var max = 0.0
        var mismatch = 0
        var count = 0
        for (i in source.pixels.indices) {
            val s = source.pixels[i]
            val p = painted[i]
            val sourceOpaque = s ushr 24 != 0
            val paintedOpaque = p ushr 24 != 0
            if (!sourceOpaque || !paintedOpaque) {
                if (sourceOpaque != paintedOpaque) mismatch++
                continue
            }
            val a = Oklab.fromArgb(s)
            val b = Oklab.fromArgb(p)
            val dl = a.l - b.l
            val da = a.a - b.a
            val db = a.b - b.b
            val distance = sqrt(dl * dl + da * da + db * db)
            sum += distance
            if (distance > max) max = distance
            count++
        }
        return QualityStats(
            if (count == 0) 0.0 else sum / count,
            max,
            mismatch,
            count,
        )
    }

    /** Both compositions are measured against the same source, so the tradeoff is comparable. */
    fun compare(source: RgbaImage, progressive: Separation, legacy: Separation): QualityComparison =
        QualityComparison(reconstructionError(source, progressive), reconstructionError(source, legacy))
}

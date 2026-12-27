package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.ImageAdjustments
import com.hereliesaz.stencilartist.core.RgbaImage
import com.hereliesaz.stencilartist.core.TonalParams

/** The settings a [Look] decides; everything else (light, mask, paint choice, edges cleanup) is left alone. */
internal data class LookSettings(
    val mode: SeparationMode,
    val sheets: Int,
    val adjustments: ImageAdjustments,
    val strokeBased: Boolean,
)

/** One-tap starting points. Each is a mode, a layer count and a little contrast or colour; all stay editable. */
internal enum class Look(val label: String) {
    NATURAL("Natural"), BOLD("Bold"), TWO_TONE("Two tone"), POP("Pop"), BRUSH("Brush");

    /** [current] with this look's choices applied. Adjustments the look does not name are kept. */
    fun applyTo(current: LookSettings): LookSettings = when (this) {
        NATURAL -> LookSettings(SeparationMode.COLOUR, 4, current.adjustments.copy(contrast = 0f, saturation = 1f), false)
        BOLD -> LookSettings(SeparationMode.TONE, 3, current.adjustments.copy(contrast = .35f, saturation = 1f), false)
        TWO_TONE -> LookSettings(SeparationMode.TONE, 2, current.adjustments.copy(contrast = .2f, saturation = 1f), false)
        POP -> LookSettings(SeparationMode.COLOUR, 5, current.adjustments.copy(contrast = .2f, saturation = 1.5f), false)
        BRUSH -> LookSettings(SeparationMode.COLOUR, 4, current.adjustments.copy(contrast = .1f, saturation = 1f), true)
    }

    companion object {
        /** The look [settings] currently match, if any, so its chip shows as chosen. */
        fun matching(settings: LookSettings): Look? = entries.firstOrNull { it.applyTo(settings) == settings }
    }
}

/** What a newly opened image starts with, so the first stencil is a good one without touching a control. */
internal data class ImportPlan(val sheets: Int, val autoLevels: Boolean, val smoothing: Int, val closing: Int)

internal object ImportDefaults {
    /** Share of the subject's pixels the counted colours must cover. */
    private const val COVERED = 0.95

    /**
     * The odd filter side for an image whose longer edge is [edge], given [full], the side that suits
     * a full-size ([MAX_WORKING_EDGE]) image. The filters count pixels, so the full-size sides on a
     * small picture erase features such as eyes and mouths. Never below 3, never above [full].
     */
    private fun side(full: Int, edge: Int): Int = (full * edge / MAX_WORKING_EDGE / 2 * 2 + 1).coerceIn(3, full)

    /**
     * Layer count from the image's own colours (two to four: a flat two-colour logo makes two sheets, a
     * photograph four) and auto levels for opaque photographs, whose exposure is rarely right for paint.
     * Edge smoothing and gap closing are scaled to the image's size.
     */
    fun forImage(image: RgbaImage): ImportPlan {
        val counts = IntArray(512)
        var opaque = 0
        var transparent = false
        for (p in image.pixels) {
            if (p ushr 24 < 128) { transparent = true; continue }
            opaque++
            counts[((p shr 21) and 7 shl 6) or ((p shr 13) and 7 shl 3) or ((p shr 5) and 7)]++
        }
        // How many coarse colours it takes to cover nearly all of the subject: two for a flat logo, dozens for a photo.
        var colours = 0
        var covered = 0
        for (count in counts.sortedArrayDescending()) {
            if (covered >= opaque * COVERED || count == 0) break
            covered += count
            colours++
        }
        colours = colours.coerceAtLeast(1)
        val edge = maxOf(image.width, image.height)
        return ImportPlan(sheets = colours.coerceIn(2, 4), autoLevels = !transparent && colours > 4,
            smoothing = side(TonalParams().smoothing, edge), closing = side(TonalParams().closing, edge))
    }
}

/** Small previews for the projects gallery. */
internal object Thumbnails {
    const val EDGE = 160

    /** [image] scaled down (area average) so its longer edge is at most [edge]; never scaled up. */
    fun of(image: RgbaImage, edge: Int = EDGE): RgbaImage {
        require(edge >= 1)
        val longest = maxOf(image.width, image.height)
        if (longest <= edge || image.width == 0 || image.height == 0) return image
        val w = maxOf(1, image.width * edge / longest)
        val h = maxOf(1, image.height * edge / longest)
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = y * image.height / h
            val y1 = maxOf(y0 + 1, (y + 1) * image.height / h)
            for (x in 0 until w) {
                val x0 = x * image.width / w
                val x1 = maxOf(x0 + 1, (x + 1) * image.width / w)
                var a = 0L; var r = 0L; var g = 0L; var b = 0L
                for (sy in y0 until y1) for (sx in x0 until x1) {
                    val p = image.pixels[sy * image.width + sx]
                    val alpha = (p ushr 24).toLong()
                    a += alpha
                    // Weight colour by alpha so transparent pixels do not darken the edge of the subject.
                    r += ((p shr 16) and 255) * alpha; g += ((p shr 8) and 255) * alpha; b += (p and 255) * alpha
                }
                val n = (y1 - y0) * (x1 - x0)
                out[y * w + x] = if (a == 0L) 0 else
                    ((a / n).toInt() shl 24) or ((r / a).toInt() shl 16) or ((g / a).toInt() shl 8) or (b / a).toInt()
            }
        }
        return RgbaImage(w, h, out)
    }
}

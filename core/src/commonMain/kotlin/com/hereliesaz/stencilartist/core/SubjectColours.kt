package com.hereliesaz.stencilartist.core

/**
 * The picture's own colours, simplified: colours that look alike are one, and specks are left out.
 * The count proposes how many sheets a new picture starts with; the colours themselves are offered
 * when paint is chosen.
 */
object SubjectColours {
    /** Oklab distance under which two colours look like the same paint. */
    private const val ALIKE = 0.15

    /** A colour covering less than this share of the subject is a speck, not a paint. */
    private const val SPECK = 0.03

    /**
     * Up to [max] colours of the opaque part of [image], the largest first, as opaque ARGB. Empty when
     * nothing is opaque. Deterministic.
     */
    fun of(image: RgbaImage, max: Int = 6): List<Int> {
        require(max >= 1)
        // Cells of 5 bits a channel, each at the mean colour of its pixels.
        val count = IntArray(1 shl 15)
        val red = LongArray(1 shl 15)
        val green = LongArray(1 shl 15)
        val blue = LongArray(1 shl 15)
        var opaque = 0
        for (p in image.pixels) {
            if (p ushr 24 < 128) continue
            val r = (p shr 16) and 255
            val g = (p shr 8) and 255
            val b = p and 255
            val cell = (r shr 3 shl 10) or (g shr 3 shl 5) or (b shr 3)
            opaque++
            count[cell]++
            red[cell] += r.toLong()
            green[cell] += g.toLong()
            blue[cell] += b.toLong()
        }
        // The commonest cell starts a colour; each later cell joins the colour it looks like, or starts one.
        val leaders = ArrayList<DoubleArray>()
        val sums = ArrayList<DoubleArray>()
        val lab = DoubleArray(3)
        for (cell in count.indices.filter { count[it] > 0 }.sortedByDescending { count[it] }) {
            val n = count[cell]
            Oklab.fromRgb((red[cell] / n).toInt(), (green[cell] / n).toInt(), (blue[cell] / n).toInt(), lab)
            var near = -1
            var best = ALIKE * ALIKE
            for ((i, leader) in leaders.withIndex()) {
                var d = 0.0
                for (axis in 0..2) d += (lab[axis] - leader[axis]) * (lab[axis] - leader[axis])
                if (d < best) { best = d; near = i }
            }
            if (near < 0) {
                leaders += lab.copyOf()
                sums += DoubleArray(4)
                near = leaders.lastIndex
            }
            val sum = sums[near]
            for (axis in 0..2) sum[axis] += lab[axis] * n
            sum[3] += n.toDouble()
        }
        val ranked = sums.sortedByDescending { it[3] }
        val kept = ranked.filter { it[3] >= opaque * SPECK }.ifEmpty { ranked.take(1) }
        return kept.take(max).map { Oklab.toArgb(it[0] / it[3], it[1] / it[3], it[2] / it[3]) }
    }
}

package com.hereliesaz.stencilartist.core

import kotlin.math.abs

/**
 * Pure, read-only builders for the display-only diagnostic rasters used by the studio. Every function
 * only reads committed state: nothing here changes a separator mask, a palette or export geometry.
 * All rasters keep the source or frame grid so they can be aligned with [Framing.inSource].
 */
object DiagnosticOverlays {

    /** Concealed bridge stock: later paint covers it, so it will not show on the finished piece. */
    const val BRIDGE_CONCEALED = 0xFF4A90D9.toInt()
    /** Exposed bridge stock: visible on the finished piece. */
    const val BRIDGE_EXPOSED = 0xFFF2A33C.toInt()
    /** A weakly held bridge, whether concealed or exposed. */
    const val BRIDGE_WEAK = 0xFFD62748.toInt()
    /** One gradient guidance marker, pointing towards the unpainted tail. */
    const val GRADIENT_MARKER = 0xFF35C5C5.toInt()
    /** Pixels outside the current crop box. */
    const val OUTSIDE_CROP = 0x55222222.toInt()

    /** Source-space crop overlay: transparent inside [crop], dimmed outside. Null crop draws nothing. */
    fun crop(width: Int, height: Int, crop: CropRect?): RgbaImage {
        require(width >= 0 && height >= 0)
        val outside = Framing.outside(width, height, crop) ?: return RgbaImage(width, height, IntArray(width * height))
        return RgbaImage(width, height, IntArray(outside.size) { i -> if (outside[i]) OUTSIDE_CROP else 0 })
    }

    /** Source-space depth contours from [ProtectedAreas.depthEdges]; null when no depth is available. */
    fun depthContours(source: RgbaImage, depth: FloatArray?): RgbaImage? {
        depth ?: return null
        val edges = ProtectedAreas.depthEdges(source, depth) ?: return null
        return RgbaImage(source.width, source.height, IntArray(edges.size) { i -> if (edges[i]) GRADIENT_MARKER else 0 })
    }

    /**
     * Frame-space gradient guidance for [sheet] only. Each zone marks the measured edge pixel and a
     * short run towards the unpainted tail. Display reference, never a cut instruction.
     */
    fun gradient(separation: Separation, sheet: Int): RgbaImage {
        val pixels = IntArray(separation.width * separation.height)
        for (zone in separation.liftZones) {
            if (zone.sheet != sheet) continue
            val (dx, dy) = when (zone.towards) {
                LiftDirection.LEFT -> -1 to 0
                LiftDirection.RIGHT -> 1 to 0
                LiftDirection.UP -> 0 to -1
                LiftDirection.DOWN -> 0 to 1
            }
            for (step in 0..2) {
                val x = zone.x + dx * step
                val y = zone.y + dy * step
                if (x in 0 until separation.width && y in 0 until separation.height) pixels[y * separation.width + x] = GRADIENT_MARKER
            }
        }
        return RgbaImage(separation.width, separation.height, pixels)
    }

    /**
     * Frame-space bridge overlay derived from the committed actual cuts: the retained stock that holds
     * each island on [sheet]. Concealed means a later sheet paints over that pixel; exposed means it
     * remains visible. A weak bridge is coloured as danger. Openings are never coloured.
     * This reads [StencilInspection.assessIslands] rather than any planner estimate, so it cannot drift
     * from the cuts that will actually be cut.
     */
    fun bridges(
        separation: Separation,
        sheet: Int,
        physicalWidthMm: Double,
        board: Posterboard = Posterboard(),
    ): RgbaImage {
        val mask = separation.mask(sheet)
        val islands = StencilInspection.assessIslands(mask, separation.width, separation.height, physicalWidthMm, board).islands
        val later = (sheet + 1 until separation.sheets.size).map { separation.mask(it) }
        val pixels = IntArray(mask.size)
        for (island in islands) {
            if (island.anchored) continue
            val weak = island.safety <= StencilInspection.SAFETY_HOPELESS
            for (bridge in island.bridges) for (index in bridge.pixels) {
                if (mask[index] || pixels[index] == BRIDGE_WEAK) continue
                pixels[index] = when {
                    weak -> BRIDGE_WEAK
                    later.any { it[index] } -> BRIDGE_CONCEALED
                    else -> BRIDGE_EXPOSED
                }
            }
        }
        return RgbaImage(separation.width, separation.height, pixels)
    }

    /**
     * Transparent where [reference] and [candidate] agree (per-channel distance no greater than
     * [threshold]), a heat tint elsewhere. Both images must share a grid so source points align.
     */
    fun difference(reference: RgbaImage, candidate: RgbaImage, threshold: Int = 8): RgbaImage {
        require(reference.width == candidate.width && reference.height == candidate.height) { "the two pictures must align" }
        val out = IntArray(reference.pixels.size)
        val span = 3f * 255f
        for (i in out.indices) {
            val a = reference.pixels[i]
            val b = candidate.pixels[i]
            val delta = abs((a and 255) - (b and 255)) +
                abs((a shr 8 and 255) - (b shr 8 and 255)) +
                abs((a shr 16 and 255) - (b shr 16 and 255))
            if (delta > threshold) out[i] = StencilInspection.heat((delta.toFloat() / span).coerceIn(0.05f, 1f))
        }
        return RgbaImage(reference.width, reference.height, out)
    }
}

package com.hereliesaz.stencilartist.core

/**
 * P7.5: what a paint-order change would do if the cut masks stayed exactly as they are ("fixed masks"),
 * as opposed to the replan policy that regenerates the separation for the new order. Read-only: the input
 * separation is never modified.
 */
object SheetReorder {
    /**
     * @property reordered the same openings sprayed in the new order.
     * @property changedPixels visible pixels whose final colour differs.
     * @property bridgeVisibilityChanges bridge pixels whose concealed/exposed state differs (only when assessed).
     */
    class Preview(
        val reordered: Separation,
        val changedPixels: Int,
        val bridgeVisibilityChanges: Int?,
    )

    /** Paint order after moving [from] to [to]; entry i is the original index painted i-th. */
    fun order(count: Int, from: Int, to: Int): List<Int> {
        require(from in 0 until count && to in 0 until count) { "no such layer" }
        return (0 until count).toMutableList().also { it.add(to, it.removeAt(from)) }
    }

    fun fixedMasks(separation: Separation, from: Int, to: Int): Separation {
        val order = order(separation.sheets.size, from, to)
        return Separation.fromMasks(
            separation.width, separation.height,
            order.map { separation.sheets[it] },
            order.map { separation.mask(it) },
        )
    }

    /** Bridge-visibility comparison runs only when [physicalWidthMm] is given, since it assesses every sheet. */
    fun preview(separation: Separation, from: Int, to: Int, physicalWidthMm: Double? = null): Preview {
        val reordered = fixedMasks(separation, from, to)
        val before = separation.render()
        val after = reordered.render()
        val changed = before.indices.count { before[it] != after[it] }
        val bridges = physicalWidthMm?.let { mm ->
            val order = order(separation.sheets.size, from, to)
            var differences = 0
            for (newIndex in order.indices) {
                val old = DiagnosticOverlays.bridges(separation, order[newIndex], mm).pixels
                val new = DiagnosticOverlays.bridges(reordered, newIndex, mm).pixels
                for (i in old.indices) if (old[i] != new[i]) differences++
            }
            differences
        }
        return Preview(reordered, changed, bridges)
    }
}

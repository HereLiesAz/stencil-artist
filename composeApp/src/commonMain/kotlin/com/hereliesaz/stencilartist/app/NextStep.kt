package com.hereliesaz.stencilartist.app

/**
 * Everything the ring offers, in its fixed clockwise order. [tool] is the panel an entry opens, if it opens one;
 * [needsStencil] entries have nothing to act on until there is one.
 */
internal enum class RingItem(val label: String, val purpose: String, val tool: StudioTool? = null, val needsStencil: Boolean = false) {
    CUT("Cut out", "Choose what is kept of the picture", StudioTool.SUBJECT),
    COLOUR("Colour", "Choose the layers and their paint", StudioTool.COLOUR),
    LIGHT("Light", "Relight the original", StudioTool.LIGHT),
    EDGES("Edges", "Shape the cut edges", StudioTool.EDGES),
    CHECK("Check", "Find what will fall out of the stencil", StudioTool.CHECK, needsStencil = true),
    LOOK("Look", "Compare and inspect the result", needsStencil = true),
    TAKE("Export", "Choose a format and save the stencil", needsStencil = true),
    KEEP("Projects", "Save this version or open another"),
    HELP("Help", "Explain this screen"),
    ABOUT("About", "Version and licences"),
}

/** What applies now. Positions on the ring are by [RingItem.ordinal], so a missing entry leaves its place empty. */
internal fun applicable(hasStencil: Boolean): List<RingItem> = RingItem.entries.filter { hasStencil || !it.needsStencil }

/** The order a stencil is usually finished in. */
private val USUAL = listOf(RingItem.CUT, RingItem.COLOUR, RingItem.CHECK, RingItem.TAKE)

/**
 * The likeliest next move, always one that applies: with one layer alone on screen, its paint; otherwise the first
 * step of the usual order not yet [visited] on this picture, resting on the last.
 */
internal fun predictNext(hasStencil: Boolean, soloed: Boolean, visited: Set<RingItem>): RingItem {
    val steps = USUAL.filter { it in applicable(hasStencil) }
    return if (soloed && RingItem.COLOUR !in visited) RingItem.COLOUR
    else steps.firstOrNull { it !in visited } ?: steps.last()
}

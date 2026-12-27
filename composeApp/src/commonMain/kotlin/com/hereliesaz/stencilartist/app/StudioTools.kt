package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.MaskPoint
import com.hereliesaz.stencilartist.core.MaskStroke

/**
 * The studio's four tools. The canvas always shows the work; the tray under (or beside) it holds only the
 * active tool's controls. [step] is what is saved with the workspace, so older saves (which recorded one of
 * ten stages) still open on the matching tool.
 */
internal enum class StudioTool(val label: String, val step: Int) {
    // Declared in the order the tabs show: light before colour, because what colours are possible depends on the light.
    // The saved [step] numbers are identifiers and do not follow this order, so older saves open on the same tool.
    SUBJECT("Subject", 1), LIGHT("Light", 3), COLOUR("Layers", 2), CHECK("Checks", 6);

    companion object {
        /** The tool a saved stage belongs to: Image and Subject open Subject, Adjust opens Light, Edges opens Layers,
         * Export to Cutter open Checks. */
        fun ofStep(step: Int): StudioTool = when (step) {
            0, 1 -> SUBJECT
            2, 5 -> COLOUR
            3, 4 -> LIGHT
            else -> CHECK
        }
    }
}

/**
 * The four ways to correct the subject mask, replacing six separate chips: what a stroke does (erase or
 * restore) and whether it paints with the brush or selects a whole connected area.
 */
internal enum class MaskBrush(val label: String, val restore: Boolean, val region: Boolean) {
    ERASE("Erase", restore = false, region = false),
    RESTORE("Restore", restore = true, region = false),
    ERASE_AREA("Erase area", restore = false, region = true),
    RESTORE_AREA("Restore area", restore = true, region = true);

    /** A finished stroke of this brush, as a mask correction. */
    fun stroke(points: List<MaskPoint>, radius: Float) = MaskStroke(points, radius, restore, region = region)

    companion object {
        fun of(restore: Boolean, region: Boolean): MaskBrush = entries.first { it.restore == restore && it.region == region }
    }
}

/** Authoring action resolved independently of the displayed frontal raster. */
internal enum class GestureRoute { PAN, CROP, MASK, PROTECT, DEPTH, LIGHT, COLOUR, CUT, INSPECT }

/** Tool eligibility is explicit; perspective projections and inactive editors can never author source edits. */
internal fun resolveCanvasGesture(
    view: WorkspaceView, tool: StudioTool, cropping: Boolean, mask: Boolean, protect: Boolean,
    depth: Boolean, light: Boolean, colour: Boolean, cut: Boolean,
): GestureRoute = if (!view.frontal) GestureRoute.PAN else when (tool) {
    StudioTool.SUBJECT -> when {
        cropping -> GestureRoute.CROP
        mask -> GestureRoute.MASK
        else -> GestureRoute.PAN
    }
    StudioTool.LIGHT -> when {
        protect -> GestureRoute.PROTECT
        depth -> GestureRoute.DEPTH
        light -> GestureRoute.LIGHT
        else -> GestureRoute.PAN
    }
    StudioTool.COLOUR -> when {
        cut -> GestureRoute.CUT
        colour -> GestureRoute.COLOUR
        else -> GestureRoute.PAN
    }
    StudioTool.CHECK -> GestureRoute.INSPECT
}

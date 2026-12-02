package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.MaskPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StudioToolsTest {
    @Test fun everyOldStageOpensOnTheToolThatNowHoldsItsControls() {
        val expected = listOf(
            StudioTool.SUBJECT, StudioTool.SUBJECT, // Image, Subject
            StudioTool.COLOUR, // Palette
            StudioTool.LIGHT, StudioTool.LIGHT, // Light, Adjust
            StudioTool.EDGES, // Edges
            StudioTool.CHECK, StudioTool.CHECK, StudioTool.CHECK, StudioTool.CHECK, // Check cuts, Export, Print, Cutter
        )
        assertEquals(expected, (0..9).map(StudioTool::ofStep))
    }

    @Test fun aToolSurvivesASaveAndRestore() {
        for (tool in StudioTool.entries) assertEquals(tool, StudioTool.ofStep(tool.step))
    }

    @Test fun fourMaskBrushesCoverEveryEraseAndRestoreCombination() {
        val combos = MaskBrush.entries.map { it.restore to it.region }.toSet()
        assertEquals(4, combos.size)
        for (brush in MaskBrush.entries) assertEquals(brush, MaskBrush.of(brush.restore, brush.region))
    }

    @Test fun aBrushStrokeCarriesItsMode() {
        val points = listOf(MaskPoint(1f, 2f), MaskPoint(3f, 4f))
        val restore = MaskBrush.RESTORE.stroke(points, 5f)
        assertTrue(restore.restore); assertFalse(restore.region)
        assertEquals(points, restore.points); assertEquals(5f, restore.radius)
        val area = MaskBrush.ERASE_AREA.stroke(points.take(1), 5f)
        assertFalse(area.restore); assertTrue(area.region)
    }
}

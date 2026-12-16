package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.LightingParams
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

    @Test fun lightComesBeforeColourInTheTabs() {
        assertEquals(
            listOf(StudioTool.SUBJECT, StudioTool.LIGHT, StudioTool.COLOUR, StudioTool.EDGES, StudioTool.CHECK),
            StudioTool.entries.toList(),
        )
    }

    @Test fun aToolSurvivesASaveAndRestore() {
        for (tool in StudioTool.entries) assertEquals(tool, StudioTool.ofStep(tool.step))
    }

    @Test fun switchingToolsPreservesTheExplicitViewAndPaletteSelection() {
        val ui = StudioUi()
        ui.selectView(WorkspaceView.CUT_RISKS)
        ui.editingLayer = 2
        ui.canvasView = com.hereliesaz.stencilartist.core.ViewTransform(2f, 7f, -4f)
        for (tool in StudioTool.entries) {
            ui.openTool(tool)
            assertEquals(tool, ui.tool)
            assertEquals(WorkspaceView.CUT_RISKS, ui.view)
            assertEquals(2, ui.editingLayer)
            assertEquals(com.hereliesaz.stencilartist.core.ViewTransform(2f, 7f, -4f), ui.canvasView)
        }
        ui.selectView(WorkspaceView.PREVIEW, .5f)
        ui.openTool(StudioTool.LIGHT)
        assertEquals(.5f, ui.wipe)
        assertEquals(WorkspaceView.PREVIEW, ui.view)
        assertEquals(StudioTool.LIGHT, ui.tool)
        ui.selectView(WorkspaceView.MASKING)
        assertEquals(0f, ui.wipe)
        assertEquals(2, ui.editingLayer)
    }

    @Test fun orbitNavigationNeverMovesTheFrontalArtworkAndToolsRetainComparison() {
        val ui = StudioUi()
        val front = com.hereliesaz.stencilartist.core.ViewTransform(2f, 9f, -6f)
        val orbit = com.hereliesaz.stencilartist.core.ViewTransform(3f, -5f, 8f)
        ui.activeCanvasView = front
        ui.selectView(WorkspaceView.ORBIT)
        ui.activeCanvasView = orbit
        ui.selectView(WorkspaceView.PROGRESSION)
        assertEquals(front, ui.activeCanvasView)
        assertTrue(ui.view.usesSheet)
        ui.compareCombined = true
        ui.openTool(StudioTool.SUBJECT)
        assertTrue(ui.compareCombined)
        assertEquals(WorkspaceView.PROGRESSION, ui.view)
        ui.selectView(WorkspaceView.OCCLUSION)
        assertEquals(orbit, ui.activeCanvasView)
        assertFalse(ui.view.frontal)
        assertEquals(front, ui.canvasView)
        ui.selectView(WorkspaceView.PREVIEW)
        assertEquals(front, ui.activeCanvasView)
        assertFalse(ui.compareCombined)
    }

    @Test fun aNewImageStartsOnTheCombinedView() {
        val ui = StudioUi()
        ui.selectView(WorkspaceView.DEPTH)
        ui.depthEditing = true
        ui.newImage(com.hereliesaz.stencilartist.core.RgbaImage(1, 1, intArrayOf(-1)))
        assertEquals(WorkspaceView.PREVIEW, ui.view)
        assertEquals(0f, ui.wipe)
        assertFalse(ui.depthEditing)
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

class LightModesTest {
    private val off = LightingParams(enabled = false)
    private val on = LightingParams(enabled = true)

    @Test fun threeLightModesAreChosenFromTheTwoLightingSettings() {
        assertEquals(LightMode.ORIGINAL, LightMode.of(off, off))
        assertEquals(LightMode.DEPTH_RELIGHT, LightMode.of(off, on))
        assertEquals(LightMode.SCENE_3D, LightMode.of(on, off))
        assertEquals(listOf("Original", "Depth relight", "3D scene"), LightMode.entries.map { it.label })
    }

    @Test fun originalLightOffersOnlyTheImage() {
        assertEquals(listOf(WorkspaceView.PREPARED), lightViews(off, off))
    }

    @Test fun depthRelightOffersTheThreeDepthPreviews() {
        assertEquals(
            listOf(WorkspaceView.PREPARED, WorkspaceView.DEPTH, WorkspaceView.FALSE_COLOUR, WorkspaceView.SHADED),
            lightViews(off, on),
        )
    }

    @Test fun threeDSceneAddsOrbitAndOcclusionPreviews() {
        assertEquals(
            listOf(WorkspaceView.PREPARED, WorkspaceView.DEPTH, WorkspaceView.FALSE_COLOUR, WorkspaceView.SHADED,
                WorkspaceView.ORBIT, WorkspaceView.OCCLUSION),
            lightViews(on, off),
        )
    }
}

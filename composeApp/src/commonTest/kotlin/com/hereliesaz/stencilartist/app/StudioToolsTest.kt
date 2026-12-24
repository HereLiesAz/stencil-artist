package com.hereliesaz.stencilartist.app

import androidx.compose.ui.input.key.Key
import com.hereliesaz.stencilartist.core.AggregateRiskSummary
import com.hereliesaz.stencilartist.core.ConsolidationProvenance
import com.hereliesaz.stencilartist.core.CropRect
import com.hereliesaz.stencilartist.core.LightingParams
import com.hereliesaz.stencilartist.core.MaskPoint
import com.hereliesaz.stencilartist.core.RgbaImage
import com.hereliesaz.stencilartist.core.RegionPaintConstraint
import com.hereliesaz.stencilartist.core.Separation
import com.hereliesaz.stencilartist.core.SheetRiskCounts
import com.hereliesaz.stencilartist.core.Sheet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StudioToolsTest {
    @Test fun allFrontalViewsShareToolRoutingAndOrbitNeverAuthors() {
        for (view in WorkspaceView.entries) {
            fun route(tool: StudioTool, crop: Boolean = false, mask: Boolean = false, protect: Boolean = false,
                      depth: Boolean = false, light: Boolean = false, colour: Boolean = false, cut: Boolean = false) =
                resolveCanvasGesture(view, tool, crop, mask, protect, depth, light, colour, cut)
            val expected = if (view.frontal) listOf(GestureRoute.CROP, GestureRoute.MASK, GestureRoute.PROTECT,
                GestureRoute.DEPTH, GestureRoute.LIGHT, GestureRoute.COLOUR, GestureRoute.CUT, GestureRoute.INSPECT)
                else List(8) { GestureRoute.PAN }
            assertEquals(expected, listOf(route(StudioTool.SUBJECT, crop = true, mask = true),
                route(StudioTool.SUBJECT, mask = true), route(StudioTool.LIGHT, protect = true, depth = true),
                route(StudioTool.LIGHT, depth = true, light = true), route(StudioTool.LIGHT, light = true),
                route(StudioTool.COLOUR, colour = true), route(StudioTool.CHECK, cut = true), route(StudioTool.CHECK)), view.name)
        }
    }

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
        ui.comparisonView = WorkspaceView.FALSE_COLOUR
        ui.wipeComparison = true
        ui.openTool(StudioTool.SUBJECT)
        assertTrue(ui.compareCombined)
        assertEquals(WorkspaceView.FALSE_COLOUR, ui.comparisonView)
        assertTrue(ui.wipeComparison)
        assertEquals(WorkspaceView.PROGRESSION, ui.view)
        ui.selectView(WorkspaceView.OCCLUSION)
        assertEquals(orbit, ui.activeCanvasView)
        assertFalse(ui.view.frontal)
        assertEquals(front, ui.canvasView)
        ui.selectView(WorkspaceView.PREVIEW)
        assertEquals(front, ui.activeCanvasView)
        assertFalse(ui.compareCombined)
        assertFalse(ui.wipeComparison)
    }

    @Test fun staleInspectionCannotSupplyEitherTheHeatmapOrItsLegend() {
        val ui = StudioUi()
        val stencil = com.hereliesaz.stencilartist.core.Separation(1, 1,
            listOf(com.hereliesaz.stencilartist.core.Sheet(-1)), intArrayOf(0))
        val request = InspectionRequest(stencil, 0, 200f, 1f)
        val error = IllegalStateException("test inspection")
        ui.inspection = request to Result.failure(error)
        assertEquals(error, ui.currentInspection(request)?.exceptionOrNull())
        assertEquals(null, ui.currentInspection(null))
        assertEquals(null, ui.currentInspection(request.copy(widthMm = 201f)))
        assertEquals(null, ui.currentInspection(request.copy(bridgeMm = 2f)))
        assertEquals(null, ui.currentInspection(request.copy(sheet = 1)))
        assertEquals(null, ui.currentInspection(request.copy(stencil = stencil.withSheetColor(0, -1))))
    }

    @Test fun exportIdentityIgnoresToolsButNotRelevantLayoutChanges() {
        val ui = StudioUi()
        ui.exportFormat = ExportFormat.PNG
        val png = ui.exportLayoutIdentity(0)
        ui.openTool(StudioTool.LIGHT)
        ui.selectView(WorkspaceView.MASKING)
        assertEquals(png, ui.exportLayoutIdentity(1))
        ui.exportOneSheet = true
        val sheet = ui.exportLayoutIdentity(0)
        assertFalse(sheet == ui.exportLayoutIdentity(1))
        ui.exportFormat = ExportFormat.PRINT
        val print = ui.exportLayoutIdentity(0)
        ui.print.landscape = !ui.print.landscape
        assertFalse(print == ui.exportLayoutIdentity(0))
        ui.exportFormat = ExportFormat.CUTTER
        ui.cutterFormat = CutterFormat.GCODE
        val cutter = ui.exportLayoutIdentity(0)
        ui.gcodeFeed += 10.0
        assertFalse(cutter == ui.exportLayoutIdentity(0))
        val valid = ui.exportLayoutIdentity(0)
        assertFalse(valid == ui.exportLayoutIdentity(0, invalid = setOf("feed")))
    }

    @Test fun invalidPrintDraftsBlockOnlyTheirActiveLayout() {
        val ui = StudioUi()
        ui.exportFormat = ExportFormat.PRINT
        val drafts = setOf("paperWidth", "boardBorder", "boardHeight", "sheetsHigh", "boardsWide", "feed")
        assertEquals(setOf("sheetsHigh"), ui.print.activePrintDrafts(drafts))
        val before = ui.exportLayoutIdentity(null)
        assertEquals(before, ui.exportLayoutIdentity(null, invalid = setOf("feed", "paperWidth")))
        assertFalse(before == ui.exportLayoutIdentity(null, invalid = setOf("sheetsHigh")))
        ui.print.paper = null
        ui.print.mountMode = 2
        assertEquals(setOf("paperWidth", "boardBorder", "boardHeight", "boardsWide"), ui.print.activePrintDrafts(drafts))
        val custom = ui.exportLayoutIdentity(null)
        assertFalse(custom == ui.exportLayoutIdentity(null, invalid = setOf("boardHeight")))
        ui.exportFormat = ExportFormat.CUTTER
        ui.cutterFormat = CutterFormat.GCODE
        val cutter = ui.exportLayoutIdentity(null)
        assertEquals(cutter, ui.exportLayoutIdentity(null, invalid = setOf("paperWidth", "safeZ")))
        assertFalse(cutter == ui.exportLayoutIdentity(null, invalid = setOf("feed")))
    }

    @Test fun fullArtworkRestoresAllSheetsWithoutChangingTool() {
        val ui = StudioUi()
        ui.openTool(StudioTool.CHECK)
        ui.toggleSheetVisibility(1)
        ui.setPaletteDraft(0, -1)
        ui.selectView(WorkspaceView.LAYERS)
        ui.showCompleteArtwork()
        assertTrue(ui.hiddenSheets.isEmpty())
        assertEquals(null, ui.paletteDraft)
        assertEquals(StudioTool.CHECK, ui.tool)
        assertEquals(WorkspaceView.PREVIEW, ui.view)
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

    @Test fun aggregateInspectionRejectsStaleKeysAndUnassessedIsNeverSafe() {
        val ui = StudioUi()
        val stencil = Separation(1, 1, listOf(Sheet(-1)), intArrayOf(0))
        val request = AggregateInspectionRequest(stencil, 200f, 1f)
        val result = Result.success(AggregateRiskSummary(listOf(SheetRiskCounts(0, 0, 0, 0, 0))))
        ui.aggregateInspection = request to result
        assertEquals(result, ui.currentAggregateInspection(request))
        assertNull(ui.currentAggregateInspection(null))
        assertNull(ui.currentAggregateInspection(request.copy(widthMm = 201f)))
        assertNull(ui.currentAggregateInspection(request.copy(bridgeMm = 2f)))
        assertNull(ui.currentAggregateInspection(request.copy(stencil = stencil.withSheetColor(0, -1))))
        assertTrue(ui.currentAggregateInspection(request)?.getOrNull()?.sheets?.size == 1)
    }

    @Test fun regionInspectorExposesProvenanceExactAssignmentAndUnassessedRisk() {
        val provenance = ConsolidationProvenance(
            virtualLayers = 12, spatialRegions = 9, requestedSheets = 3,
            achievedSheets = 2, protectedPixels = 5,
        )
        val stencil = Separation.fromMasks(
            3, 3,
            listOf(Sheet(0xFF000000.toInt()), Sheet(0xFFFFFFFF.toInt())),
            listOf(BooleanArray(9) { false }, BooleanArray(9) { true }),
            provenance = provenance,
        )
        val source = RgbaImage(3, 3, IntArray(9) { 0xFF112233.toInt() })
        val constraint = RegionPaintConstraint(1, 1, 0xFF000000.toInt())
        val hit = assertNotNull(inspectPoint(source, null, stencil, null, null, null, 1, 1, listOf(constraint), "Not assessed"))
        assertEquals(provenance, hit.provenance)
        assertEquals(0, hit.assignedSheet)
        assertEquals("Not assessed", hit.riskLabel)
        val plain = assertNotNull(inspectPoint(source, null, stencil, null, null, null, 1, 1))
        assertNull(plain.assignedSheet)
        assertNull(plain.riskLabel, "an absent risk result must not read as safe")
    }

    @Test fun diagnosticOverlaysAreViewOnlyAndIndependentOfToolsAndPictures() {
        val ui = StudioUi()
        ui.cropOverlay = true; ui.depthOverlay = true; ui.lightOverlay = true
        ui.bridgeOverlay = true; ui.gradientOverlay = true; ui.differenceOverlay = true
        ui.lightOpacity = .25f
        ui.openTool(StudioTool.LIGHT)
        ui.selectView(WorkspaceView.CUT_RISKS)
        assertTrue(ui.cropOverlay && ui.depthOverlay && ui.lightOverlay &&
            ui.bridgeOverlay && ui.gradientOverlay && ui.differenceOverlay)
        assertEquals(.25f, ui.lightOpacity)
        ui.newImage(RgbaImage(1, 1, intArrayOf(-1)))
        assertFalse(ui.cropOverlay || ui.depthOverlay || ui.lightOverlay ||
            ui.bridgeOverlay || ui.gradientOverlay || ui.differenceOverlay)
    }

    @Test fun undoAndRedoHaveKeyboardAlternativesThatNeverInvertEachOther() {
        assertTrue(isUndoShortcut(Key.Z, ctrl = true, meta = false, shift = false))
        assertTrue(isUndoShortcut(Key.Z, ctrl = false, meta = true, shift = false))
        assertFalse(isUndoShortcut(Key.Z, ctrl = false, meta = false, shift = false))
        assertFalse(isUndoShortcut(Key.Z, ctrl = true, meta = false, shift = true))
        assertFalse(isUndoShortcut(Key.Y, ctrl = true, meta = false, shift = false))
        assertTrue(isRedoShortcut(Key.Z, ctrl = true, meta = false, shift = true))
        assertTrue(isRedoShortcut(Key.Z, ctrl = false, meta = true, shift = true))
        assertTrue(isRedoShortcut(Key.Y, ctrl = true, meta = false, shift = false))
        assertFalse(isRedoShortcut(Key.Y, ctrl = false, meta = true, shift = false))
        for (shift in listOf(false, true)) for (ctrl in listOf(false, true)) for (meta in listOf(false, true)) {
            assertFalse(isUndoShortcut(Key.Z, ctrl, meta, shift) && isRedoShortcut(Key.Z, ctrl, meta, shift))
        }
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

    @Test fun draftPaletteVisibilityAndRegionInspectorMapThroughFrame() {
        val ui = StudioUi()
        ui.editingLayer = 0
        ui.setPaletteDraft(0, 0xFFFF0000.toInt())
        assertEquals(0 to 0xFFFF0000.toInt(), ui.paletteDraft)
        ui.setPaletteDraft(1, null) // clearing another slot does not discard active slot 0 draft
        assertEquals(0 to 0xFFFF0000.toInt(), ui.paletteDraft)
        ui.editingLayer = 1
        assertNull(ui.paletteDraft)
        ui.setPaletteDraft(1, 0xFF00FF00.toInt())
        ui.openTool(StudioTool.CHECK)
        assertNull(ui.paletteDraft)

        ui.toggleSheetVisibility(2)
        assertEquals(setOf(2), ui.hiddenSheets)
        ui.toggleSheetVisibility(2)
        assertEquals(emptySet(), ui.hiddenSheets)

        val source = RgbaImage(6, 5, IntArray(30) { 0xFF334455.toInt() })
        val frame = CropRect(2, 1, 5, 4) // 3x3 framed region inside 6x5 source
        val prepared = RgbaImage(3, 3, IntArray(9) { 0xFF667788.toInt() })
        // Framed pixel (fx=1, fy=1) corresponds to source (3, 2), covered by sheets 0 and 2 (skipping 1).
        val m0 = BooleanArray(9) { it == 4 }
        val m1 = BooleanArray(9) { false }
        val m2 = BooleanArray(9) { it == 4 }
        val sep = Separation.fromMasks(
            3, 3,
            listOf(Sheet(0xFF000000.toInt()), Sheet(0xFF808080.toInt()), Sheet(0xFFFFFFFF.toInt())),
            listOf(m0, m1, m2),
        )
        val depth = FloatArray(30) { if (it == 2 * 6 + 3) 0.72f else 0.1f }
        val hit = assertNotNull(inspectPoint(source, prepared, sep, frame, frame, depth, 3, 2))
        assertEquals(3, hit.x)
        assertEquals(2, hit.y)
        assertEquals(0xFF334455.toInt(), hit.sourceColor)
        assertEquals(0xFF667788.toInt(), hit.preparedColor)
        assertEquals(72, hit.depthPercent)
        assertTrue(hit.insideCrop)
        assertEquals(listOf(0, 2), hit.coveringSheets)
        assertEquals(2, hit.visibleSheet)

        val outside = assertNotNull(inspectPoint(source, prepared, sep, frame, frame, depth, 0, 0))
        assertFalse(outside.insideCrop)
        assertEquals(emptyList(), outside.coveringSheets)
        assertNull(outside.visibleSheet)
        assertNull(outside.preparedColor)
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

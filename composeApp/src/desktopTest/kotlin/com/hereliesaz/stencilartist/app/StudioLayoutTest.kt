package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.Base
import com.hereliesaz.stencilartist.core.RgbaImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What is on screen follows what the person is doing. */
class StudioLayoutTest {
    private object NoModels : ModelLoader {
        override suspend fun load(fileName: String): Inference = error("no models in unit tests")
    }

    private object NoCatalogue : CatalogueLoader {
        override suspend fun readBytes(fileName: String): ByteArray = error("no catalogue in unit tests")
    }

    private val job = Job()

    @AfterTest
    fun stop() = job.cancel()

    private fun StencilState.settle() = runBlocking { withTimeout(60_000) { while (busy) delay(10) } }

    private fun opened(): StencilState {
        val colours = intArrayOf(0xFF101010.toInt(), 0xFFD02020.toInt(), 0xFF2040C0.toInt(), 0xFFF0F0F0.toInt())
        val image = RgbaImage(64, 64, IntArray(64 * 64) { colours[(it % 64) / 32 + 2 * (it / 64 / 32)] })
        val state = StencilState(CoroutineScope(job), SubjectIsolator(NoModels), DepthEstimator(NoModels), NoCatalogue)
        state.open(image)
        runBlocking { withTimeout(60_000) { while (state.busy) delay(10) } }
        return state
    }

    @Test fun aSwatchShowsItsSheetAllShowsTheStencilAndASecondTapEditsTheColour() {
        val s = opened()
        val ui = StudioUi()
        ui.tapSheet(s, 1)
        assertEquals(WorkspaceView.LAYERS, ui.view)
        assertEquals(1, s.shownSheet)
        assertNull(ui.editingLayer, "showing a sheet must not arm the colour picker")
        ui.tapSheet(s, 1)
        assertEquals(1, ui.editingLayer)
        assertEquals(StudioTool.COLOUR, ui.tool)
        ui.tapSheet(s, 1)
        assertNull(ui.editingLayer)
        ui.tapSheet(s, null)
        assertEquals(WorkspaceView.PREVIEW, ui.view)
        assertNull(s.shownSheet)
    }

    @Test fun aSwatchKeepsASheetViewThatIsAlreadyOpen() {
        val s = opened()
        val ui = StudioUi().apply { selectView(WorkspaceView.PROGRESSION) }
        ui.tapSheet(s, 2)
        assertEquals(WorkspaceView.PROGRESSION, ui.view)
        assertEquals(2, s.shownSheet)
    }

    @Test fun marksFollowTheTool() {
        val ui = StudioUi()
        val s = opened()
        ui.openTool(StudioTool.SUBJECT)
        assertFalse(ui.removedShown, "no marks until the tool that uses them is open")
        ui.openOption(s, "Cut out")
        assertTrue(ui.removedShown)
        assertFalse(ui.risksShown)
        ui.closeOption(s, keep = true)
        ui.openTool(StudioTool.CHECK)
        ui.openOption(s, "Risks")
        assertFalse(ui.removedShown)
        assertTrue(ui.risksShown)
        ui.closeOption(s, keep = true)
        assertFalse(ui.risksShown, "a mark goes with its tool")
    }

    @Test fun eachAdjustmentShowsItsOwnPictureAndMarksAndTakesThemWithIt() {
        val s = opened()
        val ui = StudioUi().apply { openTool(StudioTool.LIGHT) }
        ui.openOption(s, "Adjust")
        assertEquals(WorkspaceView.PREPARED, ui.shownView(s))
        ui.closeOption(s, keep = true)
        assertEquals(WorkspaceView.PREVIEW, ui.shownView(s))

        ui.openTool(StudioTool.COLOUR)
        ui.openOption(s, "Order")
        assertEquals(WorkspaceView.PROGRESSION, ui.shownView(s))
        assertEquals(0, s.shownSheet, "paint progression belongs to a sheet, so one is chosen")
        ui.openOption(s, "Gap closing")
        assertTrue(ui.differenceShown)
        ui.closeOption(s, keep = true)
        assertFalse(ui.differenceShown)

        ui.openTool(StudioTool.CHECK)
        ui.openOption(s, "Risks")
        assertEquals(WorkspaceView.CUT_RISKS, ui.shownView(s))
        assertTrue(ui.bridgesShown && ui.risksShown && ui.assessAllSheets)
        ui.closeOption(s, keep = true)
        assertFalse(ui.bridgesShown || ui.risksShown || ui.assessAllSheets)
    }

    @Test fun aPickedPictureOutranksTheAdjustmentsUntilItChanges() {
        val s = opened()
        val ui = StudioUi().apply { openTool(StudioTool.LIGHT) }
        ui.openOption(s, "Adjust")
        ui.pick(1f)
        assertEquals(WorkspaceView.PREVIEW, ui.shownView(s))
        assertEquals(1f, ui.wipe)
        ui.pickStencil()
        assertEquals(0f, ui.wipe)
        ui.openOption(s, "After light")
        assertEquals(WorkspaceView.PREPARED, ui.shownView(s))
    }

    @Test fun oneToolIsOpenAtATimeAndChoosingACategoryClosesIt() {
        val s = opened()
        val ui = StudioUi().apply { openTool(StudioTool.SUBJECT) }
        assertTrue(editOptions(s, ui).any { it.label == "Crop" })
        ui.openOption(s, "Crop")
        assertTrue(ui.cropping, "the crop tool draws at once")
        ui.openTool(StudioTool.LIGHT)
        assertNull(ui.option)
        assertFalse(ui.cropping)
    }

    @Test fun anOpenAdjustmentHasUndoAndRedoAtItsFoot() {
        val s = opened()
        val ui = StudioUi().apply { openTool(StudioTool.SUBJECT) }
        ui.openOption(s, "Crop")
        var undone = 0
        var redone = 0
        Screen { OptionActions(s, ui, canUndo = true, canRedo = true, onUndo = { undone++ }, onRedo = { redone++ }) }.use { screen ->
            screen.press("Undo")
            screen.press("Redo")
        }
        assertEquals(1, undone)
        assertEquals(1, redone)
        assertEquals("Crop", ui.option, "undoing does not close the adjustment")
    }

    @Test fun edgesAreASubsectionOfLayers() {
        val s = opened()
        val ui = StudioUi().apply { openTool(StudioTool.COLOUR) }
        val options = editOptions(s, ui)
        assertEquals(listOf("Overspray", "Smoothing", "Gap closing", "Tonal bias"), options.filter { it.group == "Edges" }.map { it.label })
        assertTrue(options.takeLast(4).all { it.group == "Edges" }, "the subsection comes after the other layer tools")
    }

    @Test fun leavingAToolTakesItsViewWithIt() {
        val s = opened()
        val ui = StudioUi()
        ui.openTool(StudioTool.LIGHT)
        assertFalse(ui.aimingLight, "no light on the picture until a light control is open")
        ui.openOption(s, "Mode")
        assertTrue(ui.aimingLight)
        ui.selectView(WorkspaceView.DEPTH)
        ui.closeOption(s, keep = true)
        assertFalse(ui.aimingLight)
        assertEquals(WorkspaceView.PREVIEW, ui.view)

        ui.openTool(StudioTool.CHECK)
        assertFalse(ui.risksShown)
        ui.openOption(s, "Risks")
        assertTrue(ui.risksShown)
        ui.selectView(WorkspaceView.CUT_RISKS)
        ui.openTool(StudioTool.SUBJECT)
        assertFalse(ui.risksShown)
        assertEquals(WorkspaceView.PREVIEW, ui.view)
    }

    @Test fun whatIsAskedForAtCreationOutranksThePicture() {
        val s = opened()
        val red = 0xFFFF0000.toInt()
        val black = 0xFF000000.toInt()
        val ui = StudioUi()
        ui.apply(ProjectSetup(colours = listOf(black, red), widthMm = 300f, posterBoard = true), s)
        s.open(s.source!!, ProjectSetup(colours = listOf(black, red)))
        s.settle()
        assertEquals(2, s.sheetCount)
        assertEquals(null, s.customPalette, "chosen colours never reach the cutting")
        assertEquals(red, s.separation!!.sheets[1].color)
        assertEquals(300f, ui.printWidthMm)
        assertEquals(1, ui.print.mountMode)
        s.open(s.source!!, ProjectSetup(sheets = 6))
        s.settle()
        assertEquals(6, s.sheetCount)
    }

    @Test fun aNewProjectStartsByToneOnABlackBase() {
        val s = opened()
        assertEquals(SeparationMode.TONE, s.mode)
        assertEquals(Base.DARK, s.toneParams.base)
        assertEquals(0xFF000000.toInt(), s.separation!!.sheets.first().color)
    }

    @Test fun colourPaintsALayerWithoutCuttingAgain() {
        val s = opened()
        val cuts = s.separation!!.index.copyOf()
        val red = 0xFFFF0000.toInt()
        s.setSheetColor(1, red)
        assertTrue(cuts.contentEquals(s.separation!!.index))
        assertEquals(red, s.separation!!.sheets[1].color)
        assertFalse(s.busy, "nothing is remade")
        s.setClosing(s.closing + 2)
        s.settle()
        assertEquals(red, s.separation!!.sheets[1].color, "the paint stays through a re-cut")
    }

    @Test fun theXPutsBackWhatTheToolChanged() {
        val s = opened()
        val ui = StudioUi().apply { openTool(StudioTool.COLOUR) }
        val before = s.closing
        ui.openOption(s, "Gap closing")
        s.setClosing(before + 4)
        ui.closeOption(s, keep = false)
        assertNull(ui.option)
        assertEquals(before, s.closing)
        ui.openOption(s, "Gap closing")
        s.setClosing(before + 4)
        ui.closeOption(s, keep = true)
        assertEquals(before + 4, s.closing)
    }

    @Test fun aNewPictureStartsWithAsManySheetsAsItHasColours() {
        val s = opened()
        assertEquals(4, s.pictureColours.size)
        assertEquals(4, s.sheetCount)
        assertEquals(4, s.pickCount)
    }

    @Test fun tryingAColourChangesOnlyTheDraftUntilItIsKept() {
        val s = opened()
        val ui = StudioUi()
        val made = s.separation!!
        val colour = 0xFF388E3C.toInt()
        ui.tryColour(1)
        ui.paletteDraft = 1 to colour
        assertTrue(s.separation === made, "trying must not touch the stencil")
        assertFalse(ui.pendingArtDrafts(s), "a tried colour is not an update on its way")
        assertFalse(ui.removedShown, "no red marks under a colour being judged")
        assertFalse(s.hasKeptColours)
        assertTrue(s.recolorSheet(made, 1, colour))
        assertTrue(s.hasKeptColours)
        assertEquals(colour, s.separation!!.sheets[1].color)
        for (i in 0 until 4) assertTrue(s.separation!!.mask(i).contentEquals(made.mask(i)), "keeping must not re-cut")
        ui.tapSheet(s, 2)
        assertNull(ui.tryingLayer)
        assertNull(ui.paletteDraft)
    }
}

class StudioCanvasTextTest {
    @Test fun swatchesShowTheDraftOnScreenUntilSheetsAreMade() {
        val grey = 0xFF808080.toInt()
        val red = 0xFFFF0000.toInt()
        assertEquals(listOf(grey), swatchSheets(null, listOf(grey), listOf(red)).map { it.color })
        assertEquals(listOf(red), swatchSheets(null, emptyList(), listOf(red)).map { it.color })
    }

    @Test fun thePictureIsNamedWithoutItsFigures() {
        assertEquals("Evaluated fine reference",
            paneTitle("Evaluated fine reference · 90 virtual paints · mean Oklab difference 0.025"))
        assertEquals("Original picture", paneTitle("Original picture"))
    }
}

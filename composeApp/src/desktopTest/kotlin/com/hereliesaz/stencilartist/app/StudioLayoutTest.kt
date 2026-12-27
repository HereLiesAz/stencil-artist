package com.hereliesaz.stencilartist.app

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
        ui.openTool(StudioTool.SUBJECT)
        assertTrue(ui.removedShown)
        assertFalse(ui.risksShown)
        ui.openTool(StudioTool.CHECK)
        assertFalse(ui.removedShown)
        assertTrue(ui.risksShown)
        ui.showOpen = true
        assertFalse(ui.risksShown, "Show has only the marks chosen there")
    }

    @Test fun whatIsLookedAtIsChosenFromDropDownLists() {
        val s = opened()
        val ui = StudioUi().apply { showOpen = true }
        Screen { BottomSheet(s, ui, androidx.compose.ui.Modifier) }.use { screen ->
            for (name in listOf("View: Stencil", "Compare: Nothing", "Marks: None", "Diagnostics: None")) {
                assertTrue(screen.shows(name), name)
            }
            assertFalse(screen.shows("Cut lines"), "a list shows its lines only when opened")
            screen.press("Marks: None")
            screen.press("Cut lines")
            assertEquals(0, s.shownSheet, "cut lines belong to a sheet, so one is chosen")
        }
        ui.openTool(StudioTool.LIGHT)
        assertFalse(ui.showOpen, "choosing a tool shows its controls")
    }

    @Test fun oneToolIsOpenAtATimeAndChoosingACategoryClosesIt() {
        val s = opened()
        val ui = StudioUi().apply { openTool(StudioTool.SUBJECT) }
        assertTrue(editOptions(s, ui).any { it.label == "Crop" })
        ui.openOption(s, "Crop")
        assertTrue(ui.cropping, "the crop tool draws at once")
        ui.openTool(StudioTool.EDGES)
        assertNull(ui.option)
        assertFalse(ui.cropping)
    }

    @Test fun theXPutsBackWhatTheToolChanged() {
        val s = opened()
        val ui = StudioUi().apply { openTool(StudioTool.EDGES) }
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

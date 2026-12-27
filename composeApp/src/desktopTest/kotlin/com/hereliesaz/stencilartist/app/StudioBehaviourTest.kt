package com.hereliesaz.stencilartist.app

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import com.hereliesaz.stencilartist.core.CropRect
import com.hereliesaz.stencilartist.core.LightingParams
import com.hereliesaz.stencilartist.core.MaskPoint
import com.hereliesaz.stencilartist.core.MaskStroke
import com.hereliesaz.stencilartist.core.RegionPaintConstraint
import com.hereliesaz.stencilartist.core.RgbaImage
import com.hereliesaz.stencilartist.core.paint.Can
import com.hereliesaz.stencilartist.core.paint.PaintMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class MapStore : WorkspaceStore {
    val entries = java.util.concurrent.ConcurrentHashMap<String, String>()
    var hold: CompletableDeferred<Unit>? = null
    override suspend fun read(name: String) = entries[name]
    override suspend fun write(name: String, value: String) { hold?.await(); entries[name] = value }
    override suspend fun delete(name: String) { entries.remove(name) }
    override suspend fun names() = entries.keys.filter { it.startsWith(WorkspaceNames.SOURCE_PREFIX) }
}

class StudioBehaviourTest {
    private object NoModels : ModelLoader {
        override suspend fun load(fileName: String): Inference = error("no models in unit tests")
    }

    private object NoCatalogue : CatalogueLoader {
        override suspend fun readBytes(fileName: String): ByteArray = error("no catalogue in unit tests")
    }

    private val job = Job()

    @AfterTest
    fun stop() = job.cancel()

    private fun state() = StencilState(CoroutineScope(job), SubjectIsolator(NoModels), DepthEstimator(NoModels), NoCatalogue)

    private val colours = intArrayOf(0xFF101010.toInt(), 0xFFD02020.toInt(), 0xFF2040C0.toInt(), 0xFFF0F0F0.toInt())

    /** Four blocks of flat colour. */
    private val image = RgbaImage(64, 64, IntArray(64 * 64) { colours[(it % 64) / 32 + 2 * (it / 64 / 32)] })

    private fun StencilState.settle() = runBlocking { withTimeout(60_000) { while (busy) delay(10) } }

    /** By colour, which most of what is tried here belongs to; a new project starts by tone. */
    private fun opened(): StencilState = state().also { it.selectMode(SeparationMode.COLOUR); it.open(image); it.settle() }

    private val stroke = MaskStroke(listOf(MaskPoint(4f, 4f)), 3f, restore = true)

    // --- Locks ----------------------------------------------------------------------------------

    private fun StencilState.assertRefused(sheet: Int, change: () -> Unit) {
        dismissMessage()
        val before = checkpoint()
        change()
        assertEquals("Sheet ${sheet + 1} is locked. Unlock it first.", message)
        assertEquals(before, checkpoint())
        assertFalse(busy)
    }

    @Test fun aLockRefusesEverythingThatWouldRepaintItsSheet() {
        val s = opened()
        s.toggleSheetLock(3)
        s.assertRefused(3) { s.update(s.colorParams.copy(order = com.hereliesaz.stencilartist.core.ColorOrder.LIGHT_TO_DARK)) }
        s.assertRefused(3) { s.selectMode(SeparationMode.TONE) }
        s.assertRefused(3) { s.selectPaintMode(PaintMode.PICK_FOR_ME) }
        s.assertRefused(3) { s.applyLook(Look.entries.first { it.applyTo(s.lookSettings).mode != s.mode }) }
    }

    @Test fun aLockRefusesANewFirstCoatAndAReturnToAutomaticColours() {
        val s = opened()
        s.selectMode(SeparationMode.TONE)
        s.useCustomPalette(true)
        s.settle()
        s.toggleSheetLock(0)
        s.assertRefused(0) { s.update(s.toneParams.copy(base = com.hereliesaz.stencilartist.core.Base.LIGHT)) }
        s.assertRefused(0) { s.useCustomPalette(false) }
    }

    @Test fun aLockRefusesEveryCanChange() {
        val loader = object : CatalogueLoader {
            override suspend fun readBytes(fileName: String) = buildString {
                append("#stencil-artist-paints\t1\n#brand\t0\tAcme\t\n#line\t0\t0\tFine\n")
                for ((i, rgb) in listOf("101010", "D02020", "2040C0", "F0F0F0").withIndex()) append("0\tCan $i\t\t\t$rgb\to\t\n")
            }.encodeToByteArray()
        }
        val cans = StencilState(CoroutineScope(job), SubjectIsolator(NoModels), DepthEstimator(NoModels), loader)
        cans.selectMode(SeparationMode.COLOUR)
        cans.selectPaintMode(PaintMode.PICK_FOR_ME)
        cans.open(image)
        runBlocking { withTimeout(60_000) { while (cans.catalogue == null || cans.busy) delay(10) } }
        val catalogue = assertNotNull(cans.catalogue)
        val can: Can = catalogue.cans.first { it.rgb != null }
        cans.toggleSheetLock(0)
        cans.assertRefused(0) { cans.toggleBrand(can.brand) }
        cans.assertRefused(0) { cans.toggleLine(can.brand, can.line) }
        cans.assertRefused(0) { cans.choosePickCount(2) }
        cans.assertRefused(0) { cans.saveCanColour(can, 0xFF112233.toInt()) }
        cans.assertRefused(0) { cans.selectPaintMode(PaintMode.MY_CANS) }
        cans.toggleSheetLock(0)
        cans.selectPaintMode(PaintMode.MY_CANS)
        cans.toggleCan(can)
        cans.settle()
        cans.toggleSheetLock(0)
        cans.assertRefused(0) { cans.toggleCan(can) }
        cans.assertRefused(0) { cans.removeCan(can) }
        cans.assertRefused(0) { cans.clearCans() }
    }

    @Test fun aLockOnASheetTheStencilNoLongerHasHoldsNothingAndIsDropped() {
        val s = opened()
        s.toggleSheetLock(3)
        // Cropped to the left half, the picture has two colours.
        s.updateCrop(CropRect(0, 0, 32, 64))
        s.settle()
        assertEquals(2, assertNotNull(s.separation).sheets.size)
        s.dismissMessage()
        s.selectMode(SeparationMode.TONE)
        assertEquals(SeparationMode.TONE, s.mode, "a sheet that is gone can't be unlocked, so it can't refuse")
        assertTrue(s.lockedSheets.isEmpty())
        s.settle()
    }

    // --- Wiring ---------------------------------------------------------------------------------

    @Test fun undoAppliesAStrokeThatIsStillSettlingSoRedoCanBringItBack() {
        val s = opened()
        val ui = StudioUi().apply { newImage(image) }
        val history = EditHistory<StencilSnapshot>()
        history.record(assertNotNull(s.checkpoint()).authored())
        ui.protectDraft = listOf(stroke)
        stepHistory(s, ui, history, back = true)
        assertTrue(s.protectStrokes.isEmpty())
        stepHistory(s, ui, history, back = false)
        assertEquals(listOf(stroke), s.protectStrokes)
        s.settle()
    }

    @Test fun aNewImageIsNotOpenedWhenTheCurrentWorkCannotBeKept() {
        val s = opened()
        var opened = false
        runBlocking { openNewImage(RgbaImage(8, 8, IntArray(64) { -1 }), s, StudioUi(), keep = { error("full") }) { opened = true } }
        assertFalse(opened)
        assertTrue(s.source === image)
        assertTrue("full" in assertNotNull(s.message))
    }

    @Test fun savedWorkComesBackWithABrushThatSuitsItsImage() {
        val big = RgbaImage(600, 300, IntArray(600 * 300) { colours[it % 4] })
        val s = state()
        s.open(big)
        s.settle()
        val ui = StudioUi().apply { printWidthMm = 500f }
        val loaded = LoadedWorkspace(WorkspaceSnapshot(assertNotNull(s.checkpoint()), ui.checkpoint()), null)
        val back = state()
        val restored = StudioUi()
        applyLoaded(loaded, WorkspaceSaver(MapStore()), restored, back)
        back.settle()
        assertEquals(10f, restored.protectRadius)
        assertEquals(500.0, back.printWidthMm, 0.001)
        assertTrue(back.source === big)
    }

    @Test fun aStencilThatCannotBeMadeSaysWhyUntilItIs() {
        val s = state()
        s.open(RgbaImage(16, 16, IntArray(256)))
        s.settle()
        assertNull(s.separation)
        assertNotNull(s.failure)
        s.dismissMessage()
        assertNotNull(s.failure, "it outlives the message")
    }

    @Test fun aGenerationThatThrowsSaysWhy() {
        val s = opened()
        val saved = assertNotNull(s.checkpoint()).copy(
            paintMode = PaintMode.PICK_FOR_ME, regionPaintConstraints = listOf(RegionPaintConstraint(1, 1, -1)),
        )
        s.restoreCheckpoint(saved)
        s.settle()
        assertNull(s.separation)
        assertTrue("Local paint assignments" in assertNotNull(s.failure))
    }

    @Test fun sharedPicturesAreOnlyTakenOnceTheSavedWorkIsBack() {
        for (ready in listOf(false, true)) {
            var listening = false
            Screen { IncomingImages(ready, {}, {}) { _, _ -> listening = true } }.use { assertEquals(ready, listening) }
        }
    }

    @Test fun depthIsPaintedOnlyUnderALightThatUsesIt() {
        assertTrue(paintsDepth(StudioTool.LIGHT, asked = true, hasDepth = true, lit = true))
        assertFalse(paintsDepth(StudioTool.LIGHT, asked = true, hasDepth = true, lit = false))
    }

    @Test fun choosingOriginalLightStopsDepthPainting() {
        val s = opened()
        val ui = StudioUi().apply { openTool(StudioTool.LIGHT); openOption(s, "Mode"); depthEditing = true }
        Screen { ToolTray(s, ui, androidx.compose.ui.Modifier) }.use {
            it.press(LightMode.ORIGINAL.label)
            assertFalse(ui.depthEditing)
        }
        s.settle()
    }

    @Test fun aTappedSwatchOpensTheColourTool() {
        val s = opened()
        val ui = StudioUi().apply { openTool(StudioTool.LIGHT) }
        ui.openLayer(s, 1)
        assertEquals(StudioTool.COLOUR, ui.tool)
        assertEquals(1, ui.editingLayer)
    }

    @Test fun swatchesOfAFinishedStencilCannotBeMovedOrRemoved() {
        val s = opened()
        fun actions(existing: Boolean) = Screen { androidx.compose.foundation.layout.Column { FreePaletteEditor(s, existing = existing) } }
            .use { screen -> screen.nodes().flatMap { it.config.getOrNull(SemanticsActions.CustomActions).orEmpty() } }
        assertTrue(actions(existing = false).isNotEmpty())
        assertTrue(actions(existing = true).isEmpty())
    }

    @Test fun thePageCountIsForTheSheetBeingExported() {
        val s = opened()
        s.show(1)
        val ui = StudioUi().apply { exportFormat = ExportFormat.PRINT; exportOneSheet = true }
        val saver = object : FileSaver {
            override fun save(file: ExportFile, isCurrent: () -> Boolean, onResult: (Boolean) -> Unit) = Unit
        }
        val sharer = object : StencilPackSharer {
            override suspend fun share(file: ExportFile, isCurrent: () -> Boolean) = Unit
        }
        val exports = ExportController(s, saver, sharer, CoroutineScope(job)) { false }
        Screen { PrintSetup(s, ui) }.use { screen ->
            screen.until("one sheet's page count") { screen.shows("on sheet 2 (") }
            ui.exportOneSheet = false
            screen.until("the whole count") { screen.shows("pages over 4 sheets") }
        }
    }

    // --- Gallery --------------------------------------------------------------------------------

    private fun gallery(library: ProjectLibrary, deletes: CoroutineScope) = Screen {
        ProjectsGallery(library, hasWork = false, revision = 0, onOpenImage = {}, onSaveVersion = {}, onOpenVersion = {},
            onBack = {}, onFailure = {}, onHelp = {}, deletes = deletes)
    }

    @Test fun anUnreadableListIsNotShownAsEmpty() {
        val store = MapStore()
        store.entries[WorkspaceNames.LIBRARY] = "garbage"
        gallery(ProjectLibrary(store), CoroutineScope(job)).use { screen ->
            screen.until("the list is read") { !screen.shows("Loading") }
            assertTrue(screen.shows("unreadable. Nothing has been deleted."))
            assertFalse(screen.shows("No saved versions"))
        }
    }

    @Test fun aDeleteUnderWayOutlivesTheGallery() {
        val store = MapStore()
        val library = ProjectLibrary(store)
        val entry = runBlocking {
            val s = opened()
            library.save(WorkspaceSnapshot(assertNotNull(s.checkpoint()), StudioUi().checkpoint()), "Wall", image)
        }
        val screen = gallery(library, CoroutineScope(job + kotlinx.coroutines.Dispatchers.Default))
        screen.until("the version is listed") { screen.shows("Delete Wall") }
        store.hold = CompletableDeferred()
        screen.press("Delete Wall")
        screen.close()
        store.hold!!.complete(Unit)
        runBlocking { withTimeout(30_000) { while (store.entries.containsKey(WorkspaceNames.version(entry.id))) delay(10) } }
    }

    // --- Notices --------------------------------------------------------------------------------

    private fun notices(s: StencilState, ui: StudioUi) = Screen { Notices(s, ui, androidx.compose.ui.Modifier) }

    @Test fun anAnswerIsShownEveryTimeAndAGenerationNoteIsNot() {
        val s = opened()
        val note = assertNotNull(s.repeatableNote)
        val ui = StudioUi()
        notices(s, ui).use { screen ->
            assertTrue(screen.shows(note))
            screen.press(note)
            assertNull(s.message)
            // The same words as an answer to something done are shown.
            s.fail(note); screen.frames()
            assertTrue(screen.shows(note))
            screen.press(note)
            s.fail("Saved as Untitled."); screen.frames()
            screen.press("Saved as Untitled.")
            s.fail("Saved as Untitled."); screen.frames()
            assertTrue(screen.shows("Saved as Untitled."))
            screen.press("Saved as Untitled.")
            // The next generation says the note again, and it stays quiet.
            s.setSmoothing(5)
            s.settle()
            screen.frames()
            assertFalse(screen.shows(note))
        }
    }

    @Test fun whatWasDismissedOrIsShowingStaysSoWhenAnotherHostTakesOver() {
        val s = opened()
        val note = assertNotNull(s.repeatableNote)
        val ui = StudioUi()
        s.workspaceWarning = "Work not saved: full"
        notices(s, ui).use { it.press("Work not saved: full"); assertTrue(it.shows(note)) }
        notices(s, ui).use { screen ->
            assertFalse(screen.shows("Work not saved"), "a dismissed warning stays dismissed")
            assertTrue(screen.shows(note), "a note on screen stays on screen")
            s.workspaceWarning = null; screen.frames()
            s.workspaceWarning = "Work not saved: full"; screen.frames()
            assertTrue(screen.shows("Work not saved"), "after saving recovers it is news again")
        }
    }
}

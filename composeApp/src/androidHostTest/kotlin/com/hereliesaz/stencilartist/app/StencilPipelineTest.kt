package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.DepthLighting
import com.hereliesaz.stencilartist.core.CropRect
import com.hereliesaz.stencilartist.core.LightingParams
import com.hereliesaz.stencilartist.core.MaskPoint
import com.hereliesaz.stencilartist.core.MaskStroke
import com.hereliesaz.stencilartist.core.ProtectedAreas
import com.hereliesaz.stencilartist.core.RgbaImage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A real [StencilState] making real stencils, with models that are absent or held back on cue. */
class StencilPipelineTest {
    /** With no [gate] every load fails; with one, loads wait for it and give a model that cannot run. */
    private class FakeModels(val gate: CompletableDeferred<Unit>? = null) : ModelLoader {
        val loads = java.util.concurrent.CopyOnWriteArrayList<String>()
        override suspend fun load(fileName: String): Inference {
            loads += fileName
            if (gate == null) error("no models in unit tests")
            gate.await()
            return object : Inference {
                override suspend fun run(input: FloatArray, shape: IntArray): FloatArray = error("cannot run")
            }
        }
    }

    private object NoCatalogue : CatalogueLoader {
        override suspend fun readBytes(fileName: String): ByteArray = error("no catalogue in unit tests")
    }

    private class Store : WorkspaceStore {
        val entries = LinkedHashMap<String, String>()
        override suspend fun read(name: String) = entries[name]
        override suspend fun write(name: String, value: String) { entries[name] = value }
        override suspend fun delete(name: String) { entries.remove(name) }
        override suspend fun names() = entries.keys.filter { it.startsWith(WorkspaceNames.SOURCE_PREFIX) }
    }

    private val job = Job()

    @AfterTest
    fun stop() = job.cancel()

    private fun state(models: FakeModels) =
        StencilState(CoroutineScope(job), SubjectIsolator(models), DepthEstimator(models), NoCatalogue)

    /** Four blocks of flat colour. */
    private val image = RgbaImage(64, 64, IntArray(64 * 64) {
        val x = it % 64; val y = it / 64
        intArrayOf(0xFF101010.toInt(), 0xFFD02020.toInt(), 0xFF2040C0.toInt(), 0xFFF0F0F0.toInt())[(x / 32) + 2 * (y / 32)]
    })

    private fun StencilState.settle() = runBlocking { withTimeout(60_000) { while (busy) delay(10) } }

    @Test fun relightingKeepsThePicturesBlacks() {
        val s = state(FakeModels())
        val picture = RgbaImage(32, 32, IntArray(1024) { if (it % 32 < 16) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() })
        val depth = FloatArray(1024) { (it % 32) / 31f }
        val lit = DepthLighting.relight(picture, depth, s.flatLighting.copy(enabled = true))
        assertTrue(lit.pixels.filterIndexed { i, _ -> i % 32 < 16 }.all { it == 0xFF000000.toInt() }, "black stays black")
    }

    @Test fun savedWorkWithTheOldMatteMixIsNotWashedOut() {
        val s = state(FakeModels())
        s.open(image)
        s.settle()
        val saved = assertNotNull(s.checkpoint())
        s.restoreCheckpoint(saved.copy(flatLighting = saved.flatLighting.copy(flatMatteMix = .65f)))
        s.settle()
        assertEquals(0f, s.flatLighting.flatMatteMix)
        s.restoreCheckpoint(saved.copy(flatLighting = saved.flatLighting.copy(flatMatteMix = .4f)))
        s.settle()
        assertEquals(.4f, s.flatLighting.flatMatteMix, "a chosen mix is kept")
    }

    @Test fun aFailedDownloadIsTriedAgainOnlyWhenAsked() {
        val models = FakeModels()
        val s = state(models)
        s.open(image)
        s.settle()
        assertNotNull(s.separation)
        assertNull(s.failure)
        assertEquals(1, models.loads.count { it == "u2netp.onnx" })
        s.setSmoothing(5)
        s.settle()
        s.setSheetCount(3)
        s.settle()
        assertEquals(1, models.loads.count { it == "u2netp.onnx" }, "an edit must not fetch the model again")
        assertTrue("Background removal unavailable" in assertNotNull(s.message), "the person is still told")
        s.removeBackground(false)
        s.settle()
        s.removeBackground(true)
        s.settle()
        assertEquals(2, models.loads.count { it == "u2netp.onnx" }, "turning it on again is a retry")
        s.depthAssistedBackground(false)
        s.settle()
        assertEquals(3, models.loads.count { it == "u2netp.onnx" }, "so is changing how it is done")
    }

    @Test fun anEditDuringTheFirstDownloadNeitherRestartsItNorPublishesTheStaleRun() {
        val gate = CompletableDeferred<Unit>()
        val models = FakeModels(gate)
        val s = state(models)
        s.open(image)
        runBlocking { withTimeout(60_000) { while (models.loads.isEmpty()) delay(10) } }
        s.selectMode(SeparationMode.TONE)
        s.setSheetCount(2)
        assertTrue(s.busy)
        assertNull(s.separation)
        gate.complete(Unit)
        s.settle()
        assertEquals(2, assertNotNull(s.separation).sheets.size)
        assertEquals(1, models.loads.count { it == DepthModelName }, "the download outlived the run that began it")
    }

    @Test fun anAutosavedStencilRestoresAsItWas() {
        val s = state(FakeModels())
        s.open(image)
        s.settle()
        s.selectMode(SeparationMode.TONE)
        s.setSheetCount(3)
        s.updateCrop(CropRect(0, 0, 48, 64))
        s.settle()
        val store = Store()
        val ui = StudioUi()
        runBlocking { WorkspaceSaver(store).save(WorkspaceSnapshot(assertNotNull(s.checkpoint()), ui.checkpoint())) }
        val loaded = runBlocking { assertNotNull(loadWorkspace(store)) }
        val restored = state(FakeModels())
        restored.restoreCheckpoint(loaded.snapshot.stencil)
        restored.settle()
        assertEquals(s.crop, restored.crop)
        assertEquals(s.toneParams, restored.toneParams)
        assertContentEquals(assertNotNull(s.separation).index, assertNotNull(restored.separation).index)
    }

    @Test fun aLockedSheetIsKeptThroughMovesAndCountChangesPastIt() {
        val s = state(FakeModels())
        s.open(image)
        s.selectMode(SeparationMode.TONE)
        s.setSheetCount(4)
        s.settle()
        s.toggleSheetLock(2)
        val palette = s.editablePalette
        s.moveSheet(1, 3)
        assertEquals(palette, s.editablePalette, "moving through a locked sheet would shift it")
        s.setSheetCount(2)
        assertEquals(4, s.sheetCount, "fewer layers would remove the locked one")
        s.update(s.toneParams.copy(sheets = 2))
        assertEquals(4, s.sheetCount)
        s.toggleSheetLock(2)
        s.setSheetCount(2)
        assertEquals(2, s.sheetCount)
        s.settle()
    }

    @Test fun choosingTheSelectedStrokeEngineAgainStartsNothing() {
        val s = state(FakeModels())
        s.useStrokeBased(true)
        s.open(image)
        s.settle()
        // A late repaint is what a needless remake would throw away.
        assertTrue(s.recolorSheet(assertNotNull(s.separation), 0, 0xFF00FF00.toInt()))
        val made = s.separation
        s.selectStrokeEngine(s.strokeEngine)
        assertFalse(s.busy)
        assertTrue(made === s.separation)
    }

    @Test fun aHandOrderedPaletteIsSprayedInThatOrderAndKeepsItWhenSaved() {
        val s = state(FakeModels())
        s.open(image)
        s.selectMode(SeparationMode.COLOUR)
        s.settle()
        val before = assertNotNull(s.separation).sheets.map { it.color }
        assertTrue(before.size > 1)
        s.moveSheet(0, before.lastIndex)
        s.settle()
        val after = assertNotNull(s.separation).sheets.map { it.color }
        assertEquals(before.drop(1) + before.first(), after)
        assertTrue(s.colorParams.keepColorOrder)
        val saved = WorkspaceSnapshot(assertNotNull(s.checkpoint()), StudioUi().checkpoint())
        val read = WorkspaceCodec.decode(WorkspaceCodec.encode(saved, "k"), WorkspaceCodec.encodeSource(image))
        assertTrue(read.stencil.colorParams.keepColorOrder)
    }

    @Test fun brushStylingLeavesProtectedDetailAsItWasCut() {
        val strokes = listOf(MaskStroke(listOf(MaskPoint(16f, 16f), MaskPoint(48f, 48f)), 10f, restore = true))
        fun made(brush: Boolean): com.hereliesaz.stencilartist.core.Separation {
            val s = state(FakeModels())
            s.open(image)
            s.useStrokeBased(brush)
            s.updateProtect(strokes)
            s.settle()
            return assertNotNull(s.separation)
        }
        val solid = made(false)
        val styled = made(true)
        val guard = assertNotNull(ProtectedAreas.mask(image, strokes))
        assertEquals(solid.index.size, styled.index.size)
        for (i in guard.indices) if (guard[i]) assertEquals(solid.index[i], styled.index[i], "pixel $i")
    }

    @Test fun strokesStillSettlingAreAppliedBeforeUndoRecords() {
        val s = state(FakeModels())
        s.open(image)
        s.settle()
        val ui = StudioUi()
        ui.newImage(image)
        val stroke = MaskStroke(listOf(MaskPoint(4f, 4f)), 3f, restore = true)
        ui.protectDraft = listOf(stroke)
        commitDrafts(s, ui)
        assertEquals(listOf(stroke), s.protectStrokes)
        s.settle()
    }

    @Test fun aRestoredPictureGetsAProtectBrushThatSuitsIt() {
        val ui = StudioUi()
        ui.restore(StudioUi().checkpoint(), RgbaImage(600, 300, IntArray(600 * 300)))
        assertEquals(10f, ui.protectRadius)
    }

    @Test fun protectionIsWashedWhilePaintingUnlessTheViewAlreadyShowsIt() {
        assertTrue(showsProtectWash(overlayOn = false, painting = true, view = WorkspaceView.PREVIEW))
        assertFalse(showsProtectWash(overlayOn = false, painting = true, view = WorkspaceView.PREPARED))
        assertFalse(showsProtectWash(overlayOn = false, painting = false, view = WorkspaceView.PREVIEW))
    }

    @Test fun theStatusSaysWhyThereIsNoStencil() {
        assertEquals("Couldn't", canvasStatusText(false, false, 0f, false, false, "Couldn't"))
        assertEquals("Making the stencil…", canvasStatusText(false, false, 0f, false, false, null))
        assertNull(canvasStatusText(false, false, 0f, false, true, null))
    }

    @Test fun theLightGuideFollowsWhicheverLightIsOn() {
        val off = LightingParams(enabled = false)
        assertNull(guidedLight(off, off))
        assertEquals(30f, guidedLight(off, LightingParams(enabled = true, azimuth = 30f))?.azimuth)
        assertEquals(60f, guidedLight(LightingParams(enabled = true, azimuth = 60f), off)?.azimuth)
    }

    @Test fun aCropEdgeIsHeldOnThePicture() {
        assertEquals(CropRect(9, 0, 10, 10), cropWithEdge(null, 10, 10, CropEdge.LEFT, 50))
        assertEquals(CropRect(0, 0, 10, 1), cropWithEdge(null, 10, 10, CropEdge.BOTTOM, -5))
    }

    private companion object {
        val DepthModelName = com.hereliesaz.stencilartist.core.DepthLighting.MODEL_FILE
    }
}

package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.Separation
import com.hereliesaz.stencilartist.core.Sheet
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * P3.6: export lifecycle against a stale stencil or layout, driven by a blocked worker released on cue
 * (CompletableDeferred gates), never by sleeps.
 */
class ExportRaceTest {
    private object NoModels : ModelLoader {
        override suspend fun load(fileName: String): Inference = error("no models in unit tests")
    }

    private object NoCatalogue : CatalogueLoader {
        override suspend fun readBytes(fileName: String): ByteArray = error("no catalogue in unit tests")
    }

    private val stateJob = Job()
    private val exportJob = Job()

    private fun state() = StencilState(CoroutineScope(stateJob), SubjectIsolator(NoModels), DepthEstimator(NoModels), NoCatalogue)

    private fun stencil(color: Int) = Separation.fromMasks(2, 2, listOf(Sheet(color)), listOf(BooleanArray(4) { true }))

    private class RecordingSaver : FileSaver, StencilPackSharer {
        val saved = mutableListOf<String>()
        val shared = mutableListOf<String>()
        override fun save(file: ExportFile, isCurrent: () -> Boolean, onResult: (Boolean) -> Unit) {
            val ok = isCurrent()
            if (ok) saved += file.name
            onResult(ok)
        }
        override suspend fun share(file: ExportFile, isCurrent: () -> Boolean) {
            if (isCurrent()) shared += file.name
        }
    }

    private fun finish() = runBlocking { exportJob.children.toList().joinAll() }

    /** Starts a save whose build blocks until [gate] completes; returns once the worker is inside build. */
    private fun ExportController.blockedSave(gate: CompletableDeferred<Unit>, layout: () -> Boolean = { true }) {
        val started = CompletableDeferred<Unit>()
        save("PNG", layout) {
            started.complete(Unit)
            runBlocking { gate.await() }
            ExportFile("out.png", "image/png", ByteArray(1))
        }
        runBlocking { started.await() }
    }

    @Test fun stencilReplacedDuringBuildIsNeverSaved() {
        val s = state()
        s.commitSeparationForTest(stencil(0xFF000000.toInt()))
        val saver = RecordingSaver()
        val exports = ExportController(s, saver, saver, CoroutineScope(exportJob + Dispatchers.Unconfined)) { false }
        val gate = CompletableDeferred<Unit>()
        exports.blockedSave(gate)
        assertEquals("PNG", exports.exporting)
        s.commitSeparationForTest(stencil(0xFFFFFFFF.toInt()))
        gate.complete(Unit)
        finish()
        assertTrue(saver.saved.isEmpty())
        assertEquals("The stencil or export settings changed. Export it again.", s.message)
        assertNull(exports.exporting)
    }

    @Test fun layoutChangedDuringBuildIsNeverSaved() {
        val s = state()
        s.commitSeparationForTest(stencil(0xFF000000.toInt()))
        val saver = RecordingSaver()
        val exports = ExportController(s, saver, saver, CoroutineScope(exportJob + Dispatchers.Unconfined)) { false }
        var layoutCurrent = true
        val gate = CompletableDeferred<Unit>()
        exports.blockedSave(gate) { layoutCurrent }
        layoutCurrent = false
        gate.complete(Unit)
        finish()
        assertTrue(saver.saved.isEmpty())
        assertNull(exports.exporting)
    }

    @Test fun secondExportIsRefusedWhileFirstIsBlockedAndCurrentOneSaves() {
        val s = state()
        s.commitSeparationForTest(stencil(0xFF000000.toInt()))
        val saver = RecordingSaver()
        val exports = ExportController(s, saver, saver, CoroutineScope(exportJob + Dispatchers.Unconfined)) { false }
        val gate = CompletableDeferred<Unit>()
        exports.blockedSave(gate)
        var secondBuilt = false
        exports.save("ZIP", { true }) { secondBuilt = true; ExportFile("x.zip", "application/zip", ByteArray(1)) }
        gate.complete(Unit)
        finish()
        assertTrue(!secondBuilt)
        assertEquals(listOf("out.png"), saver.saved)
        assertNull(exports.exporting)
    }

    @Test fun pendingDraftBlocksExportBeforeAnyWork() {
        val s = state()
        s.commitSeparationForTest(stencil(0xFF000000.toInt()))
        val saver = RecordingSaver()
        val exports = ExportController(s, saver, saver, CoroutineScope(exportJob + Dispatchers.Unconfined)) { true }
        var built = false
        exports.save("PNG", { true }) { built = true; ExportFile("a", "b", ByteArray(0)) }
        finish()
        assertTrue(!built)
        assertEquals("Available when the update finishes.", exports.waiting)
    }

    @Test fun pendingDraftAppearingDuringBuildRejectsOutput() {
        val s = state()
        s.commitSeparationForTest(stencil(0xFF000000.toInt()))
        val saver = RecordingSaver()
        var pending = false
        val exports = ExportController(s, saver, saver, CoroutineScope(exportJob + Dispatchers.Unconfined)) { pending }
        val gate = CompletableDeferred<Unit>()
        exports.blockedSave(gate)
        pending = true
        gate.complete(Unit)
        finish()
        assertTrue(saver.saved.isEmpty())
        assertNull(exports.exporting)
    }

    @Test fun shareRefusesChangedStencilWhileArchiveIsBeingBuilt() {
        val s = state()
        s.commitSeparationForTest(stencil(0xFF000000.toInt()))
        val saver = RecordingSaver()
        val exports = ExportController(s, saver, saver, CoroutineScope(exportJob + Dispatchers.Unconfined)) { false }
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        exports.shareStencilPack {
            started.complete(Unit)
            runBlocking { gate.await() }
            ExportFile("x.stencilpack", "application/zip", ByteArray(1))
        }
        runBlocking { started.await() }
        s.commitSeparationForTest(stencil(0xFFFFFFFF.toInt()))
        gate.complete(Unit)
        finish()
        assertTrue(saver.shared.isEmpty())
        assertEquals("The stencil changed before sharing. Share it again.", s.message)
        assertNull(exports.exporting)
    }

    @Test fun recreatedControllerCannotReplaceOpenDocumentRequest() {
        val s = state()
        s.commitSeparationForTest(stencil(0xFF000000.toInt()))
        val saver = object : FileSaver {
            override val pending = true
            override fun save(file: ExportFile, isCurrent: () -> Boolean, onResult: (Boolean) -> Unit) = error("must not replace request")
        }
        val exports = ExportController(s, saver, RecordingSaver(), CoroutineScope(exportJob + Dispatchers.Unconfined)) { false }
        assertEquals("Finish the open save dialog first.", exports.waiting)
        exports.save("PDF", { true }) { error("must not build") }
        exports.shareStencilPack { error("must not build") }
        assertNull(exports.exporting)
    }

    @Test fun anErrorWhileBuildingEndsTheExport() {
        val s = state()
        s.commitSeparationForTest(stencil(0xFF000000.toInt()))
        val saver = RecordingSaver()
        val exports = ExportController(s, saver, saver, CoroutineScope(exportJob + Dispatchers.Unconfined)) { false }
        exports.save("PNG", { true }) { throw AssertionError("out of memory, say") }
        finish()
        assertNull(exports.exporting)
        assertTrue(saver.saved.isEmpty())
    }

    @Test fun documentChooserRechecksLayoutBeforeWritingAndKeepsLock() {
        val s = state()
        s.commitSeparationForTest(stencil(0xFF000000.toInt()))
        val entered = CompletableDeferred<Unit>()
        var layoutCurrent = true
        var guard: (() -> Boolean)? = null
        var complete: ((Boolean) -> Unit)? = null
        val saver = object : FileSaver {
            override fun save(file: ExportFile, isCurrent: () -> Boolean, onResult: (Boolean) -> Unit) {
                guard = isCurrent
                complete = onResult
                entered.complete(Unit)
            }
        }
        val exports = ExportController(s, saver, RecordingSaver(), CoroutineScope(exportJob + Dispatchers.Unconfined)) { false }
        exports.save("Cutter", { layoutCurrent }) { ExportFile("out.svg", "image/svg+xml", ByteArray(1)) }
        runBlocking { entered.await() }
        assertEquals("Cutter", exports.exporting)
        layoutCurrent = false
        assertEquals(false, guard?.invoke())
        complete?.invoke(false)
        assertNull(exports.exporting)
        assertEquals("The stencil or export settings changed. Export it again.", s.message)
    }
}

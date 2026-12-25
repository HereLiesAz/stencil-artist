package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.*
import com.hereliesaz.stencilartist.core.export.Paper
import com.hereliesaz.stencilartist.core.paint.PaintMode
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class MemoryWorkspaceStore : WorkspaceStore {
    val entries = LinkedHashMap<String, String>()
    var writes = mutableListOf<String>()
    override suspend fun read(name: String) = entries[name]
    override suspend fun write(name: String, value: String) { entries[name] = value; writes += name }
    override suspend fun delete(name: String) { entries.remove(name) }
    override suspend fun names() = entries.keys.filter { it.startsWith(WorkspaceNames.SOURCE_PREFIX) }
}

class WorkspacePersistenceTest {
    private fun snapshot(source: RgbaImage, step: Int = 1, yaw: Float = 35f) = WorkspaceSnapshot(
        StencilSnapshot(
            source, SeparationMode.TONE, TonalParams(), ColorParams(), true, false, LightingParams(), LightingParams(),
            OriginalLightCompensation(), ImageAdjustments(), ImageAdjustments(), emptyList(), DepthEdits(), false,
            StrokeEngine.PROCEDURAL, 4, PaintMode.FREE, 3, "", "", null, false, emptyList(), false, emptyList(),
        ),
        StudioUiSnapshot(
            step, WorkspaceView.PREVIEW, emptyList(), DepthEdits(), false, true, 1f, true, DepthBrush.RAISE, 1f, .25f, .75f, .5f,
            yaw, 20f, 203.2f, 1.5f, CutterFormat.SVG, -1, 304.8, 304.8, 304.8, 6.35, 10.0, true, true, 1200.0, 6000.0, 1000.0,
            1, 5.0, -1.0, Paper.A4, 210.0, 297.0, false, 0, 24.0, 36.0, 0.0,
        ),
    )

    private fun image(seed: Int) = RgbaImage(2, 2, IntArray(4) { 0xFF000000.toInt() or (seed * 16 + it) })

    @Test fun theImageIsWrittenOnceAndTheSmallCheckpointEveryTime() = runBlocking<Unit> {
        val store = MemoryWorkspaceStore()
        val saver = WorkspaceSaver(store)
        val source = image(1)
        saver.save(snapshot(source, yaw = 10f))
        saver.save(snapshot(source, yaw = 11f))
        saver.save(snapshot(source, yaw = 12f))
        val sourceWrites = store.writes.count { it.startsWith(WorkspaceNames.SOURCE_PREFIX) }
        assertEquals(1, sourceWrites)
        assertEquals(3, store.writes.count { it == WorkspaceNames.MAIN })
        // The image goes down before the checkpoint that refers to it.
        assertTrue(store.writes.first().startsWith(WorkspaceNames.SOURCE_PREFIX))
        val loaded = assertNotNull(loadWorkspace(store))
        assertEquals(12f, loaded.snapshot.ui.yaw)
        assertEquals(source.pixels.toList(), loaded.snapshot.stencil.source.pixels.toList())
    }

    @Test fun aNewSourceReplacesTheOldBlob() = runBlocking<Unit> {
        val store = MemoryWorkspaceStore()
        val saver = WorkspaceSaver(store)
        saver.save(snapshot(image(1)))
        saver.save(snapshot(image(2)))
        assertEquals(1, store.names().size)
        assertEquals(image(2).pixels.toList(), assertNotNull(loadWorkspace(store)).snapshot.stencil.source.pixels.toList())
    }

    @Test fun aRestoredSourceIsNotRewrittenAfterAdopt() = runBlocking<Unit> {
        val store = MemoryWorkspaceStore()
        WorkspaceSaver(store).save(snapshot(image(3)))
        val loaded = assertNotNull(loadWorkspace(store))
        store.writes.clear()
        val saver = WorkspaceSaver(store)
        saver.adopt(loaded.snapshot.stencil.source, assertNotNull(loaded.sourceKey))
        saver.save(loaded.snapshot)
        assertEquals(listOf(WorkspaceNames.MAIN), store.writes)
    }

    @Test fun anUnreadableCheckpointIsKeptBeforeAnythingOverwritesIt() = runBlocking<Unit> {
        val store = MemoryWorkspaceStore()
        store.entries[WorkspaceNames.MAIN] = "garbage that is not a checkpoint"
        assertTrue(assertFailsWith<RestoreFailed> { loadWorkspace(store) }.overwritable)
        assertEquals("garbage that is not a checkpoint", store.entries[WorkspaceNames.UNREADABLE])
        // The next autosave replaces the main entry but not the kept copy.
        WorkspaceSaver(store).save(snapshot(image(4)))
        assertEquals("garbage that is not a checkpoint", store.entries[WorkspaceNames.UNREADABLE])
        assertNotNull(loadWorkspace(store))
    }

    @Test fun aMissingImageBlobIsCorruptAndKept() = runBlocking<Unit> {
        val store = MemoryWorkspaceStore()
        WorkspaceSaver(store).save(snapshot(image(5)))
        store.entries.keys.filter { it.startsWith(WorkspaceNames.SOURCE_PREFIX) }.forEach { store.entries.remove(it) }
        assertTrue(assertFailsWith<RestoreFailed> { loadWorkspace(store) }.overwritable)
        assertNotNull(store.entries[WorkspaceNames.UNREADABLE])
    }

    @Test fun aKeptUnreadableCheckpointKeepsItsImage() = runBlocking<Unit> {
        val store = MemoryWorkspaceStore()
        WorkspaceSaver(store).save(snapshot(image(6)))
        val kept = WorkspaceNames.source(WorkspaceCodec.sourceKey(image(6)))
        store.entries[WorkspaceNames.UNREADABLE] = store.entries.getValue(WorkspaceNames.MAIN).dropLast(3)
        WorkspaceSaver(store).save(snapshot(image(7)))
        WorkspaceSaver(store).save(snapshot(image(8)))
        assertNotNull(store.entries[kept], "the backup's picture survives pruning")
    }

    @Test fun aBackupFromAnUnknownVersionKeepsItsImage() = runBlocking<Unit> {
        val store = MemoryWorkspaceStore()
        val header = "stencil-workspace/99"
        val key = "7x7-feed"
        store.write(WorkspaceNames.source(key), "blob")
        store.write(WorkspaceNames.MAIN, "${header.length}:$header${key.length}:$key")
        assertFailsWith<RestoreFailed> { loadWorkspace(store) }
        val saver = WorkspaceSaver(store)
        saver.save(snapshot(image(1)))
        saver.save(snapshot(image(2)))
        assertNotNull(store.read(WorkspaceNames.source(key)))
        assertNull(store.read(WorkspaceNames.source(WorkspaceCodec.sourceKey(image(1)))), "pruning still ran")
    }

    @Test fun aFailedReadDoesNotClaimACopyWasKept() = runBlocking<Unit> {
        val failing = object : WorkspaceStore by MemoryWorkspaceStore() {
            override suspend fun read(name: String): String? = error("disk")
        }
        val failure = assertFailsWith<RestoreFailed> { loadWorkspace(failing) }
        assertEquals(false, failure.wasRead)
        assertEquals(false, failure.overwritable, "autosave must not write over what could not be read")
        assertTrue("copy" !in restoreMessage(failure))
    }

    @Test fun anImageIsNotOpenedWhenTheCurrentWorkCannotBeKept() = runBlocking<Unit> {
        var replaced = false
        var said: String? = null
        replaceWork(keep = { error("full") }, onFailed = { said = it }) { replaced = true }
        assertEquals(false, replaced)
        assertNotNull(said)
        replaceWork(keep = {}, onFailed = {}) { replaced = true }
        assertTrue(replaced)
    }

    @Test fun nothingSavedIsNotAnError() = runBlocking<Unit> {
        assertNull(loadWorkspace(MemoryWorkspaceStore()))
    }
}

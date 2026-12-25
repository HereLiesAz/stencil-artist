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

private class LibraryTestStore : WorkspaceStore {
    val entries = LinkedHashMap<String, String>()
    override suspend fun read(name: String) = entries[name]
    override suspend fun write(name: String, value: String) { entries[name] = value }
    override suspend fun delete(name: String) { entries.remove(name) }
    override suspend fun names() = entries.keys.filter { it.startsWith(WorkspaceNames.SOURCE_PREFIX) }
}

class ProjectLibraryTest {
    private fun image(seed: Int) = RgbaImage(4, 4, IntArray(16) { 0xFF000000.toInt() or (seed * 64 + it) })

    private fun snapshot(source: RgbaImage, sheets: Int = 3) = WorkspaceSnapshot(
        StencilSnapshot(
            source, SeparationMode.TONE, TonalParams(sheets = sheets), ColorParams(), true, false, LightingParams(),
            LightingParams(), OriginalLightCompensation(), ImageAdjustments(), ImageAdjustments(), emptyList(), DepthEdits(),
            false, StrokeEngine.PROCEDURAL, 4, PaintMode.FREE, 3, "", "", null, false, emptyList(), false, emptyList(),
        ),
        StudioUiSnapshot(
            1, WorkspaceView.PREVIEW, emptyList(), DepthEdits(), false, true, 1f, true, DepthBrush.RAISE, 1f, .25f, .75f, .5f,
            35f, 20f, 203.2f, 1.5f, CutterFormat.SVG, -1, 304.8, 304.8, 304.8, 6.35, 10.0, true, true, 1200.0, 6000.0, 1000.0,
            1, 5.0, -1.0, Paper.A4, 210.0, 297.0, false, 0, 24.0, 36.0, 0.0,
        ),
    )

    @Test fun savedVersionsListNewestFirstAndOpenAsSaved() = runBlocking<Unit> {
        val store = LibraryTestStore()
        val library = ProjectLibrary(store)
        val source = image(1)
        val first = library.save(snapshot(source, 2), "Wall", source)
        val second = library.save(snapshot(source, 5), "Wall 2", source)
        assertEquals(listOf(second.id, first.id), library.entries().map { it.id })
        val opened = library.load(first.id).snapshot.stencil
        assertEquals(2, opened.toneParams.sheets)
        assertTrue(opened.source.pixels.contentEquals(source.pixels))
        assertEquals(1, store.names().size, "two versions of one image store the image once")
        assertNotNull(library.thumbnail(first.id))
    }

    @Test fun anUnreadableGalleryVersionIsKeptVerbatimBeforeTheErrorIsReported() = runBlocking<Unit> {
        val store = LibraryTestStore()
        val library = ProjectLibrary(store)
        val source = image(3)
        val entry = library.save(snapshot(source), "Legacy", source)
        val name = WorkspaceNames.version(entry.id)
        val broken = store.entries[name]!!.dropLast(12)
        store.entries[name] = broken
        assertFailsWith<CorruptWorkspace> { library.load(entry.id) }
        assertEquals(broken, store.entries[WorkspaceNames.unreadableVersion(entry.id)],
            "the original bytes survive a structurally invalid migration")
    }

    @Test fun renameAndDelete() = runBlocking<Unit> {
        val store = LibraryTestStore()
        val library = ProjectLibrary(store)
        val entry = library.save(snapshot(image(2)), "Draft", image(2))
        library.rename(entry.id, "  Final  ")
        assertEquals("Final", library.entries().single().name)
        library.rename(entry.id, "   ")
        assertEquals("Final", library.entries().single().name, "a blank name is refused")
        library.delete(entry.id)
        assertTrue(library.entries().isEmpty())
        assertNull(store.read(WorkspaceNames.version(entry.id)))
        assertNull(library.thumbnail(entry.id))
        assertFailsWith<CorruptWorkspace> { library.load(entry.id) }
    }

    @Test fun freeNamesCountUp() = runBlocking<Unit> {
        val library = ProjectLibrary(LibraryTestStore())
        assertEquals("Untitled", library.freeName("Untitled"))
        library.save(snapshot(image(3)), "Untitled", image(3))
        library.save(snapshot(image(3)), "Untitled 2", image(3))
        assertEquals("Untitled 3", library.freeName("Untitled"))
    }

    @Test fun theAutosaveKeepsImagesThatSavedVersionsUse() = runBlocking<Unit> {
        val store = LibraryTestStore()
        val library = ProjectLibrary(store)
        val kept = image(4)
        library.save(snapshot(kept, 2), "Old", kept)
        val saver = WorkspaceSaver(store)
        saver.save(snapshot(image(5)))
        saver.save(snapshot(image(6)))
        assertNotNull(store.read(WorkspaceNames.source(WorkspaceCodec.sourceKey(kept))), "a version's image survived pruning")
        assertNull(store.read(WorkspaceNames.source(WorkspaceCodec.sourceKey(image(5)))), "an unreferenced image was pruned")
        assertEquals(2, library.load(library.entries().single().id).snapshot.stencil.toneParams.sheets)
    }

    private suspend fun LibraryTestStore.has(source: RgbaImage) =
        read(WorkspaceNames.source(WorkspaceCodec.sourceKey(source))) != null

    /** Autosaves two other images in turn, so pruning runs. */
    private suspend fun LibraryTestStore.autosave(vararg seeds: Int) {
        val saver = WorkspaceSaver(this)
        for (seed in seeds) saver.save(snapshot(image(seed)))
    }

    @Test fun anIndexSetAsideDoesNotStopPruningOfWhatNothingRefersTo() = runBlocking<Unit> {
        val store = LibraryTestStore()
        val library = ProjectLibrary(store)
        val first = library.save(snapshot(image(1)), "One", image(1))
        library.save(snapshot(image(2)), "Two", image(2))
        val third = library.save(snapshot(image(3)), "Three", image(3))
        library.delete(first.id)
        store.entries[WorkspaceNames.LIBRARY] = "garbage"
        library.save(snapshot(image(4)), "New", image(4))
        store.autosave(20, 21)
        for (seed in 2..4) assertTrue(store.has(image(seed)), "version $seed keeps its image")
        assertTrue(!store.has(image(20)), "an image nothing refers to is pruned")
        assertTrue(!store.has(image(1)), "so is a deleted version's")
        assertNotNull(library.load(third.id))
    }

    @Test fun versionsFarApartAreFoundThroughTheHighestNumber() = runBlocking<Unit> {
        val store = LibraryTestStore()
        val source = image(5)
        store.write(WorkspaceNames.source("far"), "blob")
        store.write(WorkspaceNames.version("v900"), WorkspaceCodec.encode(snapshot(source), "far"))
        store.write(WorkspaceNames.LIBRARY_HIGHEST, "900")
        store.write(WorkspaceNames.LIBRARY_UNREADABLE, "garbage")
        store.autosave(20, 21)
        assertNotNull(store.read(WorkspaceNames.source("far")))
    }

    @Test fun savingRecordsTheHighestVersionNumber() = runBlocking<Unit> {
        val store = LibraryTestStore()
        val library = ProjectLibrary(store)
        library.save(snapshot(image(1)), "One", image(1))
        val second = library.save(snapshot(image(2)), "Two", image(2))
        library.delete(second.id)
        assertEquals("2", store.entries[WorkspaceNames.LIBRARY_HIGHEST])
    }

    @Test fun anUnreadableIndexKeepsTheImagesOfItsVersionsOnly() = runBlocking<Unit> {
        val store = LibraryTestStore()
        val library = ProjectLibrary(store)
        val kept = image(7)
        library.save(snapshot(kept), "Old", kept)
        store.entries[WorkspaceNames.LIBRARY] = "garbage"
        assertFailsWith<CorruptWorkspace> { library.entries() }
        assertFailsWith<CorruptWorkspace> { library.rename("v1", "New") }
        assertFailsWith<CorruptWorkspace> { library.delete("v1") }
        assertEquals("garbage", store.entries[WorkspaceNames.LIBRARY])
        store.autosave(8, 9)
        assertTrue(store.has(kept))
        assertTrue(!store.has(image(8)), "pruning still works")
    }

    @Test fun savingOverAnUnreadableIndexKeepsItAndTheVersionsItListed() = runBlocking<Unit> {
        val store = LibraryTestStore()
        val library = ProjectLibrary(store)
        val old = library.save(snapshot(image(7)), "Old", image(7))
        val oldVersion = store.entries[WorkspaceNames.version(old.id)]
        store.entries[WorkspaceNames.LIBRARY] = "garbage"
        val new = library.save(snapshot(image(8)), "New", image(8))
        assertEquals("garbage", store.entries[WorkspaceNames.LIBRARY_UNREADABLE])
        assertEquals(oldVersion, store.entries[WorkspaceNames.version(old.id)], "the older version is not written over")
        assertEquals(listOf(new.id), library.entries().map { it.id })
        val saver = WorkspaceSaver(store)
        saver.save(snapshot(image(9)))
        saver.save(snapshot(image(10)))
        assertNotNull(store.read(WorkspaceNames.source(WorkspaceCodec.sourceKey(image(7)))), "its image is not pruned")
    }

    @Test fun theIndexRoundTrips() {
        val entries = listOf(ProjectEntry("v1", "A: b, c", "1x1-ff", 1), ProjectEntry("v9", "", "2x2-0", 9))
        assertEquals(entries, WorkspaceCodec.decodeLibrary(WorkspaceCodec.encodeLibrary(entries)))
        assertFailsWith<CorruptWorkspace> { WorkspaceCodec.decodeLibrary("5:other") }
    }
}

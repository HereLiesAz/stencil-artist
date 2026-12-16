package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.RgbaImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** One saved version in the projects gallery. [order] only ever grows, so the newest has the largest. */
internal data class ProjectEntry(val id: String, val name: String, val sourceKey: String, val order: Long)

/**
 * One lock for everything that writes or prunes the shared source-image blobs, so the autosave's pruning
 * can never delete an image a version is being saved against.
 */
internal val workspaceBlobLock = Mutex()

/**
 * Saved versions of work, kept beside the autosaved checkpoint in the same [WorkspaceStore]: an index, and
 * per version its checkpoint (the same v3 encoding as the autosave) and a small thumbnail. Versions refer to
 * the shared source-image blobs by key, so ten versions of one photograph store the photograph once.
 */
internal class ProjectLibrary(private val store: WorkspaceStore) {

    /** Every saved version, newest first. An unreadable index reads as empty rather than failing the gallery. */
    suspend fun entries(): List<ProjectEntry> = readIndex().sortedByDescending { it.order }

    private suspend fun readIndex(): List<ProjectEntry> = readIndexOrNull() ?: emptyList()

    /** The index; empty when there is none, null when one exists but cannot be read. */
    private suspend fun readIndexOrNull(): List<ProjectEntry>? {
        val encoded = store.read(WorkspaceNames.LIBRARY) ?: return emptyList()
        return try { WorkspaceCodec.decodeLibrary(encoded) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Throwable) { null }
    }

    /** A name not yet used in the gallery: [base], or [base] followed by the next free number. */
    suspend fun freeName(base: String): String {
        val used = readIndex().map { it.name }.toSet()
        if (base !in used) return base
        var n = 2
        while ("$base $n" in used) n++
        return "$base $n"
    }

    /** Saves [snapshot] under [name] with [thumbnail] (any size; it is reduced) and returns the new entry. */
    suspend fun save(snapshot: WorkspaceSnapshot, name: String, thumbnail: RgbaImage): ProjectEntry = workspaceBlobLock.withLock {
        val image = snapshot.stencil.source
        val key = withContext(Dispatchers.Default) { WorkspaceCodec.sourceKey(image) }
        if (WorkspaceNames.source(key) !in store.names()) {
            store.write(WorkspaceNames.source(key), withContext(Dispatchers.Default) { WorkspaceCodec.encodeSource(image) })
        }
        val index = readIndex()
        val order = (index.maxOfOrNull { it.order } ?: 0L) + 1
        val entry = ProjectEntry("v$order", name.trim().ifEmpty { "Untitled" }, key, order)
        store.write(WorkspaceNames.version(entry.id), withContext(Dispatchers.Default) { WorkspaceCodec.encode(snapshot, key) })
        store.write(WorkspaceNames.thumb(entry.id), withContext(Dispatchers.Default) {
            WorkspaceCodec.encodeSource(Thumbnails.of(thumbnail))
        })
        // The index is written last: until it is, nothing refers to the new files.
        store.write(WorkspaceNames.LIBRARY, WorkspaceCodec.encodeLibrary(index + entry))
        entry
    }

    suspend fun rename(id: String, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val index = readIndex()
        if (index.none { it.id == id }) return
        store.write(WorkspaceNames.LIBRARY, WorkspaceCodec.encodeLibrary(index.map { if (it.id == id) it.copy(name = clean) else it }))
    }

    /** Removes a version for good. The gallery only calls this once the undo window has passed. */
    suspend fun delete(id: String) = workspaceBlobLock.withLock {
        val index = readIndex()
        store.write(WorkspaceNames.LIBRARY, WorkspaceCodec.encodeLibrary(index.filter { it.id != id }))
        store.delete(WorkspaceNames.version(id))
        store.delete(WorkspaceNames.thumb(id))
    }

    suspend fun thumbnail(id: String): RgbaImage? = try {
        store.read(WorkspaceNames.thumb(id))?.let { blob -> withContext(Dispatchers.Default) { WorkspaceCodec.decodeImage(blob) } }
    } catch (cancelled: CancellationException) { throw cancelled } catch (_: Throwable) { null }

    /** The saved version [id], with the key of the source image it was restored from. */
    suspend fun load(id: String): LoadedWorkspace {
        val encoded = store.read(WorkspaceNames.version(id)) ?: throw CorruptWorkspace("This version is missing")
        val key = WorkspaceCodec.sourceKeyOf(encoded)
        val blob = key?.let { store.read(WorkspaceNames.source(it)) }
        try {
            return LoadedWorkspace(withContext(Dispatchers.Default) { WorkspaceCodec.decode(encoded, blob) }, key)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            // A structurally invalid migration must not destroy the only copy of the old bytes.
            try { store.write(WorkspaceNames.unreadableVersion(id), encoded) } catch (_: Throwable) { /* best effort */ }
            throw error
        }
    }

    /**
     * Source-image keys the gallery still needs, so the autosave's pruning keeps them; null when the index
     * cannot be read, in which case nothing may be pruned.
     */
    suspend fun referencedSources(): Set<String>? = readIndexOrNull()?.map { it.sourceKey }?.toSet()
}

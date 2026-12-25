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
 * per version its checkpoint (encoded as the autosave is) and a small thumbnail. Versions refer to
 * the shared source-image blobs by key, so ten versions of one photograph store the photograph once.
 */
internal class ProjectLibrary(private val store: WorkspaceStore) {

    /** Every saved version, newest first. Fails when there is an index that cannot be read, rather than showing none. */
    suspend fun entries(): List<ProjectEntry> = readableIndex().sortedByDescending { it.order }

    /** The index, for showing or changing it: an unreadable one is never treated as empty. */
    private suspend fun readableIndex(): List<ProjectEntry> = readIndexOrNull()
        ?: throw CorruptWorkspace("The list of saved versions can't be read. Nothing has been deleted.")

    /** The index to add to. An unreadable one is copied aside first, so starting a new one loses nothing. */
    private suspend fun indexToAddTo(): List<ProjectEntry> {
        readIndexOrNull()?.let { return it }
        val broken = store.read(WorkspaceNames.LIBRARY) ?: return emptyList()
        var name = WorkspaceNames.LIBRARY_UNREADABLE
        var n = 2
        while (store.read(name).let { it != null && it != broken }) name = "${WorkspaceNames.LIBRARY_UNREADABLE}-${n++}"
        store.write(name, broken)
        return emptyList()
    }

    /** The index; empty when there is none, null when one exists but cannot be read. */
    private suspend fun readIndexOrNull(): List<ProjectEntry>? {
        val encoded = store.read(WorkspaceNames.LIBRARY) ?: return emptyList()
        return try { WorkspaceCodec.decodeLibrary(encoded) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Throwable) { null }
    }

    /** A name not yet used in the gallery: [base], or [base] followed by the next free number. */
    suspend fun freeName(base: String): String {
        val used = readIndexOrNull().orEmpty().map { it.name }.toSet()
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
        val index = indexToAddTo()
        var order = (index.maxOfOrNull { it.order } ?: 0L) + 1
        // A new index must not write over the versions an older, unreadable one listed.
        while (store.read(WorkspaceNames.version("v$order")) != null) order++
        val entry = ProjectEntry("v$order", name.trim().ifEmpty { "Untitled" }, key, order)
        store.write(WorkspaceNames.version(entry.id), withContext(Dispatchers.Default) { WorkspaceCodec.encode(snapshot, key) })
        store.write(WorkspaceNames.thumb(entry.id), withContext(Dispatchers.Default) {
            WorkspaceCodec.encodeSource(Thumbnails.of(thumbnail))
        })
        if (order > highestWritten()) store.write(WorkspaceNames.LIBRARY_HIGHEST, order.toString())
        // The index is written last: until it is, nothing refers to the new files.
        store.write(WorkspaceNames.LIBRARY, WorkspaceCodec.encodeLibrary(index + entry))
        entry
    }

    suspend fun rename(id: String, name: String): Unit = workspaceBlobLock.withLock {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val index = readableIndex()
        if (index.none { it.id == id }) return
        store.write(WorkspaceNames.LIBRARY, WorkspaceCodec.encodeLibrary(index.map { if (it.id == id) it.copy(name = clean) else it }))
    }

    /** Removes a version for good. The gallery only calls this once the undo window has passed. */
    suspend fun delete(id: String) = workspaceBlobLock.withLock {
        val index = readableIndex()
        store.write(WorkspaceNames.LIBRARY, WorkspaceCodec.encodeLibrary(index.filter { it.id != id }))
        store.delete(WorkspaceNames.version(id))
        store.delete(WorkspaceNames.thumb(id))
        store.delete(WorkspaceNames.unreadableVersion(id))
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
     * Which of the source-image [keys] something still refers to: the index, the checkpoints kept because they could
     * not be read and, while an index is unreadable or has been set aside, every surviving version it might have
     * listed. A checkpoint is searched for the key rather than decoded, so one from any version of the app counts.
     */
    suspend fun referenced(keys: Collection<String>): Set<String> {
        val found = HashSet<String>()
        suspend fun search(name: String): Boolean {
            val text = store.read(name) ?: return false
            keys.forEach { if (it in text) found += it }
            return true
        }
        search(WorkspaceNames.UNREADABLE)
        val index = readIndexOrNull()
        index?.forEach {
            found += it.sourceKey
            search(WorkspaceNames.unreadableVersion(it.id))
        }
        val broken = ArrayList<String>()
        if (index == null) store.read(WorkspaceNames.LIBRARY)?.let(broken::add)
        var aside = store.read(WorkspaceNames.LIBRARY_UNREADABLE)
        var n = 2
        while (aside != null) {
            broken += aside
            aside = store.read("${WorkspaceNames.LIBRARY_UNREADABLE}-${n++}")
        }
        if (broken.isEmpty()) return found
        // Versions can only be asked for by name: try every number up to the largest known, then past it until none answer.
        val named = broken.flatMap { text -> VERSION_ID.findAll(text).mapNotNull { it.groupValues[1].toLongOrNull() } }
        val top = maxOf(highestWritten(), index?.maxOfOrNull { it.order } ?: 0L,
            named.filter { it <= MAX_PLAUSIBLE_ID }.maxOrNull() ?: 0L)
        var order = 1L
        var misses = 0
        while (order <= top || misses < PROBE_MISSES) {
            val version = search(WorkspaceNames.version("v$order"))
            val backup = search(WorkspaceNames.unreadableVersion("v$order"))
            misses = if (version || backup) 0 else misses + 1
            order++
        }
        return found
    }

    private suspend fun highestWritten(): Long = store.read(WorkspaceNames.LIBRARY_HIGHEST)?.toLongOrNull() ?: 0L

    private companion object {
        val VERSION_ID = Regex("v([0-9]{1,9})")
        /** A damaged index must not send the search off to an absurd number. */
        const val MAX_PLAUSIBLE_ID = 100_000L
        const val PROBE_MISSES = 256
    }
}

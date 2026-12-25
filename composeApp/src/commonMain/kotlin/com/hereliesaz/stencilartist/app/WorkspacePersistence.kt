package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.RgbaImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** A restored checkpoint and the source-image blob key it came from (null for a legacy inline-image file). */
internal class LoadedWorkspace(val snapshot: WorkspaceSnapshot, val sourceKey: String?)

/**
 * The saved checkpoint could not be restored. [overwritable] is true only when a copy of it was kept, so an autosave
 * over it destroys nothing; when false, nothing may be autosaved.
 */
internal class RestoreFailed(cause: Throwable, val overwritable: Boolean, val wasRead: Boolean) : Exception(cause.message, cause)

/** What to tell the person about [failure]. */
internal fun restoreMessage(failure: RestoreFailed): String {
    val why = describeFailure(failure.cause ?: failure)
    return when {
        failure.overwritable -> "Couldn't restore saved work (a copy was kept): $why"
        failure.wasRead -> "Couldn't restore saved work, and couldn't keep a copy. Autosave is off so it isn't overwritten: $why"
        else -> "Couldn't read your saved work. Autosave is off so it isn't overwritten; restart to try again: $why"
    }
}

/**
 * Reads the saved workspace, or null if there is none. An unreadable checkpoint is copied to
 * [WorkspaceNames.UNREADABLE] before [RestoreFailed] is thrown, so the next autosave cannot destroy it.
 */
internal suspend fun loadWorkspace(store: WorkspaceStore): LoadedWorkspace? {
    val encoded = try { store.read() }
    catch (cancelled: CancellationException) { throw cancelled }
    catch (error: Throwable) { throw RestoreFailed(error, overwritable = false, wasRead = false) } ?: return null
    try {
        val key = WorkspaceCodec.sourceKeyOf(encoded)
        val blob = key?.let { store.read(WorkspaceNames.source(it)) }
        val snapshot = withContext(Dispatchers.Default) { WorkspaceCodec.decode(encoded, blob) }
        return LoadedWorkspace(snapshot, key)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        val kept = try { store.write(WorkspaceNames.UNREADABLE, encoded); true } catch (_: Throwable) { false }
        throw RestoreFailed(error, overwritable = kept, wasRead = true)
    }
}

/**
 * Writes checkpoints. The source image is a separate entry keyed by content hash and is rewritten only when the
 * source changes; the (small) checkpoint that refers to it is rewritten every time. The image is always written
 * first, so a checkpoint never points at a missing image.
 */
internal class WorkspaceSaver(private val store: WorkspaceStore) {
    private var writtenSource: RgbaImage? = null
    private var writtenKey: String? = null

    /** Tell the saver that [image] is already stored under [key] (it was just restored from there). */
    fun adopt(image: RgbaImage, key: String) { writtenSource = image; writtenKey = key }

    suspend fun save(snapshot: WorkspaceSnapshot) {
        val image = snapshot.stencil.source
        var key = writtenKey
        var newBlob = false
        if (image !== writtenSource || key == null) {
            key = withContext(Dispatchers.Default) { WorkspaceCodec.sourceKey(image) }
            if (key != writtenKey) {
                val blob = withContext(Dispatchers.Default) { WorkspaceCodec.encodeSource(image) }
                store.write(WorkspaceNames.source(key), blob)
                newBlob = true
            }
        }
        val main = withContext(Dispatchers.Default) { WorkspaceCodec.encode(snapshot, key) }
        store.write(WorkspaceNames.MAIN, main)
        writtenSource = image
        writtenKey = key
        if (newBlob) workspaceBlobLock.withLock { prune(key) }
    }

    /** Drops source images nothing refers to any more; those an unreadable backup or a saved version refer to are kept. */
    private suspend fun prune(current: String) {
        try {
            val keep = HashSet<String>()
            keep += WorkspaceNames.source(current)
            val saved = ProjectLibrary(store).references() ?: return
            saved.sources.forEach { keep += WorkspaceNames.source(it) }
            // Backups are not source images, so names() does not list them: each is read by its own name.
            val backups = listOf(WorkspaceNames.UNREADABLE) + saved.ids.map(WorkspaceNames::unreadableVersion)
            backups.forEach { name ->
                store.read(name)?.let { WorkspaceCodec.sourceKeyOf(it) }?.let { keep += WorkspaceNames.source(it) }
            }
            store.names().filter { it !in keep }.forEach { store.delete(it) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) { /* housekeeping only; the checkpoint itself is already safe */ }
    }
}

/**
 * Saves the latest value of [changes] once it has been quiet for [quiet] (never later than [maxWait] after the
 * first unsaved change), or immediately when [flush] fires. Slider drags and orbit ticks therefore cost one write,
 * not one per tick.
 */
internal suspend fun autosave(
    changes: Flow<WorkspaceSnapshot?>,
    flush: Channel<Unit>,
    saver: WorkspaceSaver,
    onDirty: () -> Unit,
    onSaved: (WorkspaceSnapshot) -> Unit,
    onFailed: (Throwable) -> Unit,
    quiet: Duration = 500.milliseconds,
    maxWait: Duration = 3.seconds,
) = coroutineScope {
    var latest: WorkspaceSnapshot? = null
    val dirty = Channel<Unit>(Channel.CONFLATED)
    launch {
        changes.collect { snapshot ->
            if (snapshot != null) { latest = snapshot; onDirty(); dirty.trySend(Unit) }
        }
    }
    for (ignored in dirty) {
        val began = TimeSource.Monotonic.markNow()
        while (true) {
            val remaining = maxWait - began.elapsedNow()
            if (remaining <= Duration.ZERO) break
            val moreChanges = withTimeoutOrNull(minOf(quiet, remaining)) {
                select<Boolean> { dirty.onReceive { true }; flush.onReceive { false } }
            }
            if (moreChanges != true) break
        }
        val snapshot = latest ?: continue
        try {
            withContext(NonCancellable) { saver.save(snapshot) }
            onSaved(snapshot)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            onFailed(error)
        }
        flush.tryReceive()
    }
}

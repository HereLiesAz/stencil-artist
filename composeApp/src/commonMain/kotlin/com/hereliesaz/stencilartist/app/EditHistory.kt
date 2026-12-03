package com.hereliesaz.stencilartist.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * Linear undo and redo over whole values (here: every authored setting of the work at once, so mask,
 * palette, light and adjustment edits share one history). Values are compared with `==`; recording the
 * value that is already current does nothing, which is what lets an undone value come back through the
 * same observer without being recorded twice. A new value after an undo drops the redo branch.
 *
 * The undo depth is bounded by [limit]; the oldest step is forgotten first. Counts are snapshot state,
 * so buttons that read [canUndo] and [canRedo] recompose when they change.
 */
internal class EditHistory<T : Any>(private val limit: Int = 100) {
    init { require(limit >= 1) { "an edit history keeps at least one step" } }

    private val past = ArrayDeque<T>()
    private val future = ArrayDeque<T>()
    private var revision by mutableIntStateOf(0)

    /** The value the history is at, or null before anything was recorded. */
    var current: T? = null
        private set

    val canUndo: Boolean get() { revision; return past.isNotEmpty() }
    val canRedo: Boolean get() { revision; return future.isNotEmpty() }
    val undoDepth: Int get() { revision; return past.size }

    /** Makes [value] current; the previous current value becomes the step [undo] returns to. */
    fun record(value: T) {
        if (value == current) return
        current?.let {
            past.addLast(it)
            while (past.size > limit) past.removeFirst()
        }
        current = value
        future.clear()
        revision++
    }

    /** Steps back; returns the value to apply, or null when there is nothing to undo. */
    fun undo(): T? {
        val previous = past.removeLastOrNull() ?: return null
        current?.let(future::addLast)
        current = previous
        revision++
        return previous
    }

    /** Steps forward again after [undo]; returns the value to apply, or null when there is nothing to redo. */
    fun redo(): T? {
        val next = future.removeLastOrNull() ?: return null
        current?.let(past::addLast)
        current = next
        revision++
        return next
    }

    /** Forgets every step; [value] (if any) becomes current with nothing to undo. */
    fun reset(value: T? = null) {
        past.clear()
        future.clear()
        current = value
        revision++
    }
}

/** The settings that make up an edit: what undo restores. View choices and pipeline bookkeeping are left out. */
internal fun StencilSnapshot.authored(): StencilSnapshot =
    copy(shownSheet = null, viewProcessedImage = false, depthRequested = false)

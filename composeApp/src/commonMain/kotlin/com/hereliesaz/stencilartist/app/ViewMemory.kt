package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.ViewTransform

/**
 * Remembers how each picture was last looked at (zoom and pan), so reopening it returns to the same spot.
 * Keyed by the picture's content key; kept in the small [KeyValueStore], which may be empty or unwritable.
 */
internal object ViewMemory {
    private fun slot(sourceKey: String) = "view/$sourceKey"

    /** The remembered view for [sourceKey], or the whole picture if none was stored or it cannot be read. */
    fun load(store: KeyValueStore, sourceKey: String): ViewTransform {
        val parts = store.get(slot(sourceKey))?.split(',') ?: return ViewTransform.Identity
        if (parts.size != 3) return ViewTransform.Identity
        val (s, x, y) = parts.map { it.toFloatOrNull() ?: return ViewTransform.Identity }
        if (!s.isFinite() || !x.isFinite() || !y.isFinite() || s < 1f) return ViewTransform.Identity
        return ViewTransform(s, x, y)
    }

    /** Stores [view] for [sourceKey]; the whole picture is stored as nothing worth keeping. */
    fun save(store: KeyValueStore, sourceKey: String, view: ViewTransform) {
        store.put(slot(sourceKey), "${view.scale},${view.panX},${view.panY}")
    }
}

package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.ViewTransform

/**
 * Remembers how each picture was last looked at (zoom and pan), so reopening it returns to the same spot.
 * Keyed by the picture's content key; kept in the small [KeyValueStore], which may be empty or unwritable.
 */
internal object ViewMemory {
    private fun slot(sourceKey: String) = "view/$sourceKey"
    private fun sourceSlot(sourceKey: String) = "view-source/$sourceKey"

    /** The remembered view for [sourceKey], or the whole picture if none was stored or it cannot be read. */
    fun load(store: KeyValueStore, sourceKey: String, legacyToSource: (ViewTransform) -> ViewTransform = { ViewTransform(it.scale) }): ViewTransform {
        val encoded = store.get(sourceSlot(sourceKey)) ?: store.get(slot(sourceKey)) ?: return ViewTransform.Identity
        val sourceUnits = encoded.startsWith("source:")
        val parts = encoded.removePrefix("source:").split(',')
        if (parts.size != 3) return ViewTransform.Identity
        val (s, x, y) = parts.map { it.toFloatOrNull() ?: return ViewTransform.Identity }
        if (!s.isFinite() || !x.isFinite() || !y.isFinite() || s !in ViewTransform.MIN_SCALE..ViewTransform.MAX_SCALE) return ViewTransform.Identity
        val view = ViewTransform(s, x, y)
        return if (sourceUnits) view else legacyToSource(view)
    }

    /** Stores [view] for [sourceKey]; the whole picture is stored as nothing worth keeping. */
    fun save(store: KeyValueStore, sourceKey: String, view: ViewTransform) {
        store.put(sourceSlot(sourceKey), "source:${view.scale},${view.panX},${view.panY}")
    }
}

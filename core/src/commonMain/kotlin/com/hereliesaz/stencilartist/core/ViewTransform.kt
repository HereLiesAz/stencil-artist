package com.hereliesaz.stencilartist.core

import kotlin.math.abs

/**
 * Pure zoom/pan model for the picture viewer. The picture is drawn scaled about the view centre and
 * then translated by (panX, panY) pixels. Focal points are given relative to the view centre.
 * [contentW]/[contentH] are the picture's on-screen size at scale 1 (after fitting); [viewW]/[viewH]
 * is the viewport.
 */
data class ViewTransform(val scale: Float = 1f, val panX: Float = 0f, val panY: Float = 0f) {

    /** Pan limited so the picture can never leave the viewport; any non-finite state falls back to identity. */
    fun clamped(contentW: Float, contentH: Float, viewW: Float, viewH: Float): ViewTransform {
        val s = if (scale.isFinite()) scale.coerceIn(MIN_SCALE, MAX_SCALE) else 1f
        if (!panX.isFinite() || !panY.isFinite()) return ViewTransform(s)
        val maxX = maxOf(0f, (contentW * s - viewW) / 2f)
        val maxY = maxOf(0f, (contentH * s - viewH) / 2f)
        return ViewTransform(s, panX.coerceIn(-maxX, maxX), panY.coerceIn(-maxY, maxY))
    }

    /** Multiplies the scale by [factor] (result within 1x..8x) keeping the point under the focus fixed. */
    fun zoomedAbout(
        focusX: Float, focusY: Float, factor: Float,
        contentW: Float, contentH: Float, viewW: Float, viewH: Float,
    ): ViewTransform {
        if (!factor.isFinite() || factor <= 0f) return clamped(contentW, contentH, viewW, viewH)
        val next = (scale * factor).coerceIn(MIN_SCALE, MAX_SCALE)
        val ratio = next / scale
        return ViewTransform(next, panX * ratio + focusX * (1f - ratio), panY * ratio + focusY * (1f - ratio))
            .clamped(contentW, contentH, viewW, viewH)
    }

    fun pannedBy(dx: Float, dy: Float, contentW: Float, contentH: Float, viewW: Float, viewH: Float): ViewTransform =
        ViewTransform(scale, panX + dx, panY + dy).clamped(contentW, contentH, viewW, viewH)

    /** Pinch step: zoom about the centroid, then move by the centroid's own travel. */
    fun transformedBy(
        focusX: Float, focusY: Float, factor: Float, dx: Float, dy: Float,
        contentW: Float, contentH: Float, viewW: Float, viewH: Float,
    ): ViewTransform {
        if (!factor.isFinite() || factor <= 0f) return pannedBy(dx, dy, contentW, contentH, viewW, viewH)
        val next = (scale * factor).coerceIn(MIN_SCALE, MAX_SCALE)
        val ratio = next / scale
        // Zoom and travel combine before the single clamp, so a pinch at the edge keeps its displacement.
        return ViewTransform(
            next,
            panX * ratio + focusX * (1f - ratio) + dx,
            panY * ratio + focusY * (1f - ratio) + dy,
        ).clamped(contentW, contentH, viewW, viewH)
    }

    /** Double tap: back to 1x when zoomed in, otherwise 2x about the tapped point. */
    fun doubleTapped(
        focusX: Float, focusY: Float,
        contentW: Float, contentH: Float, viewW: Float, viewH: Float,
    ): ViewTransform =
        if (scale > RESET_EPSILON + 1f) Identity
        else zoomedAbout(focusX, focusY, DOUBLE_TAP_SCALE / scale, contentW, contentH, viewW, viewH)

    val isIdentity: Boolean get() = abs(scale - 1f) < 1e-4f && panX == 0f && panY == 0f

    companion object {
        const val MIN_SCALE = 1f
        const val MAX_SCALE = 8f
        const val DOUBLE_TAP_SCALE = 2f
        private const val RESET_EPSILON = 0.01f
        val Identity = ViewTransform()
    }
}

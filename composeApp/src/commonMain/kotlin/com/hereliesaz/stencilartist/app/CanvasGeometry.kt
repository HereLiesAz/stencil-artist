package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.ViewTransform
import com.hereliesaz.stencilartist.core.CropRect

/** Where the picture lands on the canvas, in canvas pixels. */
internal data class ImageRect(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height

    /** The image pixel under canvas point ([x], [y]) for an image of [imageW] x [imageH]; may lie outside the image. */
    fun toImage(x: Float, y: Float, imageW: Int, imageH: Int): Pair<Float, Float> =
        if (width <= 0f || height <= 0f) 0f to 0f
        else (x - left) * imageW / width to (y - top) * imageH / height

    /** The canvas point of image pixel ([x], [y]). */
    fun toCanvas(x: Float, y: Float, imageW: Int, imageH: Int): Pair<Float, Float> =
        if (imageW <= 0 || imageH <= 0) left to top
        else left + x * width / imageW to top + y * height / imageH
}

/**
 * The one canvas's geometry, shared by every tool: the picture is fitted into the view, scaled about the
 * view centre and moved by the [ViewTransform]; the before/after wipe divides the picture at a fraction of
 * its width. Pure, so it is unit tested and the brush, light and colour picker all map points the same way.
 */
internal object CanvasGeometry {
    /** The picture's size at 1x: as large as fits the view, aspect kept. */
    fun fitted(imageW: Int, imageH: Int, viewW: Float, viewH: Float): Pair<Float, Float> {
        if (imageW <= 0 || imageH <= 0 || viewW <= 0f || viewH <= 0f) return 0f to 0f
        val f = minOf(viewW / imageW, viewH / imageH)
        return imageW * f to imageH * f
    }

    /** The picture's rectangle under [view], after clamping so it never leaves the canvas. */
    fun imageRect(imageW: Int, imageH: Int, viewW: Float, viewH: Float, view: ViewTransform): ImageRect {
        val (cw, ch) = fitted(imageW, imageH, viewW, viewH)
        val t = view.clamped(cw, ch, viewW, viewH)
        val w = cw * t.scale
        val h = ch * t.scale
        return ImageRect((viewW - w) / 2f + t.panX, (viewH - h) / 2f + t.panY, w, h)
    }

    /** Convert a saved pan in source pixels (at scale 1) to the current viewport's pixel units. */
    fun viewportView(view: ViewTransform, imageW: Int, imageH: Int, viewW: Float, viewH: Float): ViewTransform {
        val fit = fitted(imageW, imageH, viewW, viewH).first / imageW.coerceAtLeast(1)
        return ViewTransform(view.scale, view.panX * fit, view.panY * fit)
    }

    /** Inverse of [viewportView]; do not overwrite remembered focus while a pane is unmeasured. */
    fun sourceView(view: ViewTransform, imageW: Int, imageH: Int, viewW: Float, viewH: Float): ViewTransform {
        val fit = fitted(imageW, imageH, viewW, viewH).first / imageW.coerceAtLeast(1)
        return if (fit > 0f) ViewTransform(view.scale, view.panX / fit, view.panY / fit)
        else ViewTransform(view.scale)
    }

    /** Source-space camera projected into this pane; clamping affects display, not saved focus. */
    fun sourceRect(imageW: Int, imageH: Int, viewW: Float, viewH: Float, view: ViewTransform): ImageRect =
        imageRect(imageW, imageH, viewW, viewH, viewportView(view, imageW, imageH, viewW, viewH))

    /** Pan on an axis that cannot move must not erase the other pane's remembered focus. */
    fun panResult(original: ViewTransform, displayed: ViewTransform, moved: ViewTransform,
                  imageW: Int, imageH: Int, viewW: Float, viewH: Float): ViewTransform {
        val result = sourceView(moved, imageW, imageH, viewW, viewH)
        return result.copy(
            panX = if (moved.panX == displayed.panX) original.panX else result.panX,
            panY = if (moved.panY == displayed.panY) original.panY else result.panY,
        )
    }

    /** The same source pixel as [sourceToFrame], but in the opposite direction. */
    fun frameToSource(x: Int, y: Int, frame: CropRect?, sourceW: Int, sourceH: Int): Pair<Int, Int>? {
        if (x !in 0 until (frame?.width ?: sourceW) || y !in 0 until (frame?.height ?: sourceH)) return null
        val sx = x + (frame?.x0 ?: 0)
        val sy = y + (frame?.y0 ?: 0)
        return if (sx in 0 until sourceW && sy in 0 until sourceH) sx to sy else null
    }

    /** A pointer on the result side of a comparison may author a stroke; reference cannot. */
    fun editableAt(x: Float, rect: ImageRect, fraction: Float, hasReference: Boolean): Boolean =
        !hasReference || fraction <= 0f || (fraction < 1f && x >= wipeX(rect, fraction))

    /** Source pixel to framed pixel, or null outside the frame. Null frame means full source. */
    fun sourceToFrame(x: Int, y: Int, frame: CropRect?, sourceW: Int, sourceH: Int): Pair<Int, Int>? {
        if (x !in 0 until sourceW || y !in 0 until sourceH || frame?.contains(x, y) == false) return null
        return (x - (frame?.x0 ?: 0)) to (y - (frame?.y0 ?: 0))
    }

    /** The canvas x of the wipe divider at [fraction] (0 shows only the result, 1 only the original). */
    fun wipeX(rect: ImageRect, fraction: Float): Float = rect.left + rect.width * fraction.coerceIn(0f, 1f)

    /** The wipe fraction for a divider dragged to canvas x [x]. */
    fun wipeFraction(x: Float, rect: ImageRect): Float =
        if (rect.width <= 0f) 0f else ((x - rect.left) / rect.width).coerceIn(0f, 1f)

    /** Whether canvas x [x] is close enough to the divider at [fraction] to grab it. */
    fun nearWipe(x: Float, rect: ImageRect, fraction: Float, slop: Float): Boolean =
        kotlin.math.abs(x - wipeX(rect, fraction)) <= slop

    /**
     * Whether the "1/2" comparison is showing: the original and the result as two whole pictures side by side,
     * rather than one picture (0 shows only the result, 1 only the original). It needs an original to compare.
     */
    fun sideBySide(wipe: Float, hasOriginal: Boolean): Boolean = hasOriginal && wipe > 0f && wipe < 1f

    /** Whether image point ([x], [y]) lies on an [imageW] x [imageH] image. */
    fun inside(x: Float, y: Float, imageW: Int, imageH: Int): Boolean = x >= 0f && y >= 0f && x < imageW && y < imageH
}

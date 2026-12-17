package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.hereliesaz.stencilartist.core.CropRect
import com.hereliesaz.stencilartist.core.MaskPoint
import com.hereliesaz.stencilartist.core.ViewTransform
import kotlin.math.roundToInt

/** What one finger does on the canvas. Two fingers (or the mouse wheel) always zoom and pan. */
internal sealed interface CanvasGesture {
    /** One finger pans a zoomed picture; a double tap zooms in and out. */
    data object Pan : CanvasGesture

    /**
     * One finger paints in image pixels ([region]: a tap selects a connected area instead). [onLive] sees the
     * stroke while it is drawn, so the preview updates under the finger; [onStroke] receives it once lifted.
     */
    class Brush(
        val radius: Float,
        val ink: Color,
        val region: Boolean,
        val onLive: (List<MaskPoint>) -> Unit,
        val onStroke: (List<MaskPoint>) -> Unit,
    ) : CanvasGesture

    /** One finger places the light in the source image coordinate system. */
    class PlaceLight(val onPlace: (x: Float, y: Float, width: Float, height: Float) -> Unit) : CanvasGesture

    /** A tap picks the colour under the finger, in image pixels; a drag pans. */
    class Pick(val onPick: (x: Int, y: Int) -> Unit) : CanvasGesture

    /**
     * One finger drags out the crop box, in image pixels; [box] is the current one, drawn with everything outside it
     * dimmed. A tap does nothing, and a second finger cancels the drag.
     */
    class Crop(val box: CropRect?, val onCrop: (CropRect) -> Unit) : CanvasGesture
}

/**
 * Where the wipe handle sits: on the divider, halfway down the visible picture, but never so near the
 * canvas edge that it is cut off (at the start the divider is at the picture's left edge).
 */
private fun knobAt(rect: ImageRect, wipe: Float, width: Float, height: Float, inset: Float): Offset {
    val x = CanvasGeometry.wipeX(rect, wipe).coerceIn(inset, maxOf(inset, width - inset))
    val y = ((maxOf(rect.top, 0f) + minOf(rect.top + rect.height, height)) / 2f).coerceIn(0f, height)
    return Offset(x, y)
}

/** Radius of the wipe handle's grab area. */
private val WIPE_GRAB = 28.dp

/**
 * The one canvas. It shows the tool's result ([after]) with the original ([before]) revealed to the left of a
 * draggable wipe divider, under one zoom and pan. Everything a finger does on the picture goes through here,
 * mapped through [CanvasGeometry], so painting, placing light and picking colour agree on where a pixel is.
 */
@Composable
internal fun StudioCanvas(
    after: ImageBitmap?,
    before: ImageBitmap?,
    imageW: Int,
    imageH: Int,
    label: String,
    gesture: CanvasGesture,
    wipe: Float,
    onWipe: (Float) -> Unit,
    divider: Boolean,
    /** Camera pan is in source pixels at scale 1, never viewport pixels. */
    view: ViewTransform,
    onView: (ViewTransform) -> Unit,
    modifier: Modifier = Modifier,
    overlays: List<Pair<ImageBitmap, Float>> = emptyList(),
    /** Cancels an in-flight edit when its source or authored tool changes. */
    editIdentity: Any? = null,
    onBounds: (IntSize) -> Unit = {},
) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var stroke by remember { mutableStateOf(emptyList<MaskPoint>()) }
    var liveCrop by remember { mutableStateOf<CropRect?>(null) }
    val currentGesture by rememberUpdatedState(gesture)
    val currentView by rememberUpdatedState(view)
    val changeView by rememberUpdatedState(onView)
    val changeWipe by rememberUpdatedState(onWipe)
    val wipeShown = before != null
    val currentWipe by rememberUpdatedState(wipe)
    val wipeable by rememberUpdatedState(wipeShown && divider)
    val density = LocalDensity.current
    val grab = with(density) { WIPE_GRAB.toPx() }
    val inset = with(density) { 18.dp.toPx() }

    fun rectFor(bounds: IntSize) = CanvasGeometry.sourceRect(imageW, imageH, bounds.width.toFloat(), bounds.height.toFloat(), currentView)
    fun fitted(bounds: IntSize) = CanvasGeometry.fitted(imageW, imageH, bounds.width.toFloat(), bounds.height.toFloat())
    fun transform(centroid: Offset, factor: Float, delta: Offset, bounds: IntSize) {
        val (cw, ch) = fitted(bounds)
        val focus = centroid - Offset(bounds.width / 2f, bounds.height / 2f)
        if (cw <= 0f || ch <= 0f) return
        val w = bounds.width.toFloat(); val h = bounds.height.toFloat()
        val screen = CanvasGeometry.viewportView(currentView, imageW, imageH, w, h).clamped(cw, ch, w, h)
        val next = screen.transformedBy(focus.x, focus.y, factor, delta.x, delta.y, cw, ch, w, h)
        changeView(if (factor == 1f) CanvasGeometry.panResult(currentView, screen, next, imageW, imageH, w, h)
            else CanvasGeometry.sourceView(next, imageW, imageH, w, h))
    }

    Box(modifier.clipToBounds().checkerboard().onSizeChanged { size = it; onBounds(it) }) {
        Canvas(
            Modifier.fillMaxSize()
                .semantics { contentDescription = label }
                .pointerInput(imageW, imageH) {
                    // The mouse wheel zooms about the pointer, as a pinch does.
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type != PointerEventType.Scroll) continue
                            val change = event.changes.firstOrNull() ?: continue
                            val dy = change.scrollDelta.y
                            if (dy == 0f) continue
                            transform(change.position, if (dy < 0f) 1.15f else 1f / 1.15f, Offset.Zero, size)
                            change.consume()
                        }
                    }
                }
                .pointerInput(imageW, imageH, size, editIdentity, wipeable, wipeShown) {
                    var lastTapAt = 0L
                    var lastTap = Offset.Zero
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val bounds = size
                        val rect = rectFor(bounds)
                        // The wipe handle sits on the divider, halfway down the picture.
                        val knob = knobAt(rect, currentWipe, bounds.width.toFloat(), bounds.height.toFloat(), inset)
                        if (wipeable && (down.position - knob).getDistance() <= grab) {
                            down.consume()
                            do {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                changeWipe(CanvasGeometry.wipeFraction(change.position.x, rectFor(bounds)))
                                change.consume()
                            } while (event.changes.any { it.pressed })
                            return@awaitEachGesture
                        }
                        // The reference half is read-only; its gestures can pan, never author source pixels.
                        val mode = if (!CanvasGeometry.editableAt(down.position.x, rect, currentWipe, wipeShown)) CanvasGesture.Pan else currentGesture
                        fun image(at: Offset): MaskPoint {
                            val (x, y) = rectFor(bounds).toImage(at.x, at.y, imageW, imageH)
                            return MaskPoint(x, y)
                        }
                        fun inside(p: MaskPoint) = CanvasGeometry.inside(p.x, p.y, imageW, imageH)
                        val painting = mode is CanvasGesture.Brush && !mode.region
                        val start = image(down.position)
                        stroke = if (painting && inside(start)) listOf(start) else emptyList()
                        down.consume()
                        var multi = false
                        var moved = false
                        var crossedReference = false
                        try {
                            do {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.count { it.pressed }
                                if (pressed >= 2) {
                                    // A second finger cancels the stroke and owns the rest of the gesture.
                                    if (!multi && stroke.isNotEmpty()) { stroke = emptyList(); (mode as? CanvasGesture.Brush)?.onLive?.invoke(emptyList()) }
                                    liveCrop = null
                                    multi = true
                                    if (event.changes.count { it.pressed && it.previousPressed } >= 2) {
                                        transform(event.calculateCentroid(useCurrent = false), event.calculateZoom(), event.calculatePan(), bounds)
                                    }
                                } else if (!multi && pressed == 1) {
                                    val c = event.changes.first { it.pressed }
                                    if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                                    if (mode != CanvasGesture.Pan && !CanvasGeometry.editableAt(c.position.x, rectFor(bounds), currentWipe, wipeShown)) {
                                        crossedReference = true
                                        stroke = emptyList()
                                        liveCrop = null
                                        (mode as? CanvasGesture.Brush)?.onLive?.invoke(emptyList())
                                    }
                                    if (!crossedReference && c.position != c.previousPosition) when {
                                        painting -> if (stroke.isNotEmpty()) {
                                            stroke = stroke + image(c.position)
                                            (mode as CanvasGesture.Brush).onLive(stroke)
                                        }
                                        mode is CanvasGesture.PlaceLight -> if (moved) {
                                            val point = image(c.position)
                                            mode.onPlace(point.x, point.y, imageW.toFloat(), imageH.toFloat())
                                        }
                                        mode is CanvasGesture.Crop -> if (moved) {
                                            val to = image(c.position)
                                            liveCrop = CropRect.spanning(start.x, start.y, to.x, to.y, imageW, imageH)
                                        }
                                        moved -> transform(c.position, 1f, c.position - c.previousPosition, bounds)
                                    }
                                }
                                event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                            if (!multi && !crossedReference) when (mode) {
                                is CanvasGesture.Brush ->
                                    if (!mode.region && stroke.isNotEmpty()) mode.onStroke(stroke)
                                    else if (mode.region && !moved && inside(start)) mode.onStroke(listOf(start))
                                is CanvasGesture.PlaceLight -> if (!moved) {
                                    mode.onPlace(start.x, start.y, imageW.toFloat(), imageH.toFloat())
                                }
                                is CanvasGesture.Pick -> if (!moved && inside(start)) mode.onPick(start.x.toInt(), start.y.toInt())
                                is CanvasGesture.Crop -> liveCrop?.let { mode.onCrop(it) }
                                CanvasGesture.Pan -> if (!moved) {
                                    val now = down.uptimeMillis
                                    if (now - lastTapAt < viewConfiguration.doubleTapTimeoutMillis &&
                                        (down.position - lastTap).getDistance() < viewConfiguration.touchSlop * 4) {
                                        val (cw, ch) = fitted(bounds)
                                        val focus = down.position - Offset(bounds.width / 2f, bounds.height / 2f)
                                        val w = bounds.width.toFloat(); val h = bounds.height.toFloat()
                                        val screen = CanvasGeometry.viewportView(currentView, imageW, imageH, w, h).clamped(cw, ch, w, h)
                                        val next = screen.doubleTapped(focus.x, focus.y, cw, ch, w, h)
                                        changeView(CanvasGeometry.sourceView(next, imageW, imageH, w, h))
                                        lastTapAt = 0L
                                    } else { lastTapAt = now; lastTap = down.position }
                                }
                            }
                        } finally {
                            if (stroke.isNotEmpty()) { stroke = emptyList(); (mode as? CanvasGesture.Brush)?.onLive?.invoke(emptyList()) }
                            liveCrop = null
                        }
                    }
                },
        ) {
            val rect = CanvasGeometry.sourceRect(imageW, imageH, this.size.width, this.size.height, view)
            val offset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt())
            val extent = IntSize(rect.width.roundToInt().coerceAtLeast(1), rect.height.roundToInt().coerceAtLeast(1))
            after?.let {
                val left = if (before != null) CanvasGeometry.wipeX(rect, wipe) else rect.left
                if (left < rect.right) clipRect(left = left, top = rect.top, right = rect.right, bottom = rect.bottom) {
                    drawImage(it, dstOffset = offset, dstSize = extent)
                }
            }
            if (before != null) {
                val x = CanvasGeometry.wipeX(rect, wipe)
                if (wipe > 0f) clipRect(left = rect.left, top = rect.top, right = x, bottom = rect.bottom) {
                    drawImage(before, dstOffset = offset, dstSize = extent)
                }
                if (divider) {
                val halo = Color.Black.copy(alpha = .6f)
                val ink = Color.White
                drawLine(halo, Offset(x, rect.top), Offset(x, rect.bottom), strokeWidth = 3.dp.toPx())
                drawLine(ink, Offset(x, rect.top), Offset(x, rect.bottom), strokeWidth = 1.dp.toPx())
                val knob = knobAt(rect, wipe, this.size.width, this.size.height, inset)
                drawCircle(halo, 15.dp.toPx(), knob)
                drawCircle(ink, 14.dp.toPx(), knob, style = Stroke(1.5.dp.toPx()))
                val a = 4.dp.toPx()
                for (side in listOf(-1f, 1f)) {
                    val tip = knob + Offset(side * 8.dp.toPx(), 0f)
                    drawLine(ink, tip, tip + Offset(-side * a, -a), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(ink, tip, tip + Offset(-side * a, a), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
                }
                }
            }
            val overlayLeft = if (before != null) CanvasGeometry.wipeX(rect, wipe) else rect.left
            if (overlayLeft < rect.right) clipRect(left = overlayLeft, top = rect.top, right = rect.right, bottom = rect.bottom) {
                for ((overlay, opacity) in overlays) drawImage(overlay, dstOffset = offset, dstSize = extent, alpha = opacity.coerceIn(0f, 1f))
            }
            if (overlayLeft < rect.right) clipRect(left = overlayLeft, top = rect.top, right = rect.right, bottom = rect.bottom) {
                val cropping = gesture as? CanvasGesture.Crop
                val box = liveCrop ?: cropping?.box
                if (cropping != null && box != null && imageW > 0) {
                    // The part of the picture that stays is clear; everything else is dimmed, as it will be removed.
                    val (left, top) = rect.toCanvas(box.x0.toFloat(), box.y0.toFloat(), imageW, imageH)
                    val (right, bottom) = rect.toCanvas(box.x1.toFloat(), box.y1.toFloat(), imageW, imageH)
                    val dim = Color.Black.copy(alpha = .55f)
                    drawRect(dim, Offset(rect.left, rect.top), Size(rect.width, top - rect.top))
                    drawRect(dim, Offset(rect.left, bottom), Size(rect.width, rect.bottom - bottom))
                    drawRect(dim, Offset(rect.left, top), Size(left - rect.left, bottom - top))
                    drawRect(dim, Offset(right, top), Size(rect.right - right, bottom - top))
                    drawRect(Color.Black.copy(alpha = .6f), Offset(left, top), Size(right - left, bottom - top), style = Stroke(3.dp.toPx()))
                    drawRect(Color.White, Offset(left, top), Size(right - left, bottom - top), style = Stroke(1.dp.toPx()))
                }
                val brush = gesture as? CanvasGesture.Brush
                if (brush != null && stroke.isNotEmpty() && imageW > 0) {
                    val width = 2 * brush.radius * rect.width / imageW
                    fun at(p: MaskPoint): Offset { val (cx, cy) = rect.toCanvas(p.x, p.y, imageW, imageH); return Offset(cx, cy) }
                    drawCircle(brush.ink, width / 2f, at(stroke.first()))
                    for (i in 1 until stroke.size) drawLine(brush.ink, at(stroke[i - 1]), at(stroke[i]), strokeWidth = width, cap = StrokeCap.Round)
                }
            }
        }
        if (wipeShown && divider && size.width > 0) {
            // The divider as an accessible slider: its value is how much of the original shows.
            val rect = CanvasGeometry.sourceRect(imageW, imageH, size.width.toFloat(), size.height.toFloat(), view)
            val (x, y) = knobAt(rect, wipe, size.width.toFloat(), size.height.toFloat(), inset)
            val change = changeWipe
            Box(
                Modifier.offset { IntOffset((x - grab).roundToInt(), (y - grab).roundToInt()) }
                    .size(WIPE_GRAB * 2)
                    .semantics {
                        contentDescription = "Before and after"
                        stateDescription = "${(wipe * 100).roundToInt()}% reference"
                        progressBarRangeInfo = ProgressBarRangeInfo(wipe, 0f..1f, steps = 9)
                        setProgress { value -> change(value.coerceIn(0f, 1f)); true }
                    },
            )
        }
    }
}

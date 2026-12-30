package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.hereliesaz.stencilartist.core.Separation
import com.hereliesaz.stencilartist.core.export.PrintPdf
import com.hereliesaz.stencilartist.core.export.PrintPlan
import com.hereliesaz.stencilartist.core.export.RectMm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** The narrowest and widest a piece may be pinched to: the Size sliders' own range. */
private const val MIN_WIDTH_MM = 50f
private const val MAX_WIDTH_MM = 1000f

/** How far a drag may push the piece along one axis: one page or board, and never more than half the piece. */
internal fun placementLimit(stepMm: Double, lengthMm: Double): Double = minOf(stepMm, lengthMm / 2).coerceAtLeast(0.0)

/** What the plan puts on paper: the pages that are printed and the boards something is cut on, in grid mm. */
internal class PrintedLayout(val pages: List<RectMm>, val boards: List<RectMm>, val art: List<Pair<RectMm, Offset>>) {
    val widthMm = (pages + boards).maxOfOrNull { it.x1 } ?: 0.0
    val heightMm = (pages + boards).maxOfOrNull { it.y1 } ?: 0.0
}

/**
 * The printed part of [plan] for [shown] (a sheet, or null for all of them). [PrintedLayout.art] is each window the piece
 * shows through, with the shift from the piece's mm to the grid's: the whole grid paper-only, one window a board when mounted.
 */
internal fun printedLayout(plan: PrintPlan, shown: Int?): PrintedLayout {
    val sheets = plan.sheets.filter { shown == null || it.sheet == shown }.ifEmpty { plan.sheets }
    val step = plan.options.spec
    // Pages reach to their paper edge when mounted: the grid then starts at board 1's corner.
    val pages = sheets.flatMap { it.printed }.map { it.clip }.distinct()
    val used = sheets.flatMap { s -> s.boards.filterNot { it.blank }.map { it.board.number } }.toSet()
    val boards = plan.laid.filter { it.number in used }
    val art = if (plan.laid.isEmpty()) {
        pages.map { RectMm(it.x0, it.y0, it.x0 + step.printableWidthMm, it.y0 + step.printableHeightMm) to Offset.Zero }
    } else boards.map { it.art to Offset(it.shiftX.toFloat(), it.shiftY.toFloat()) }
    return PrintedLayout(pages, boards.map { it.rect }, art)
}

/**
 * The print on the canvas, drawn from the same plan the PDF is written from: the piece as it falls on the pages
 * (thin lines) and boards (thick lines) that are printed, and nothing for the ones that are not. A pinch changes
 * the printed width; a drag moves the piece on its pages.
 */
@Composable
internal fun PrintCanvas(state: StencilState, ui: StudioUi, stencil: Separation, modifier: Modifier) {
    val shown = state.shownSheet?.takeIf { it in stencil.sheets.indices }
    val art = remember(stencil, shown) {
        val pixels = if (shown == null) stencil.renderSprayed() else stencil.render(shown)
        argbToImageBitmap(pixels, stencil.width, stencil.height)
    }
    var plan by remember(stencil) { mutableStateOf<PrintPlan?>(null) }
    var failure by remember(stencil) { mutableStateOf<String?>(null) }
    // One plan at a time, always for the latest settings: a pinch never piles up work.
    LaunchedEffect(stencil) {
        snapshotFlow { ui.print.options(ui.printWidthMm.toDouble()) }.conflate().collect { options ->
            val made = withContext(Dispatchers.Default) { runCatching { PrintPdf.plan(stencil, options.getOrThrow()) } }
            plan = made.getOrNull()
            failure = made.exceptionOrNull()?.let { it.message ?: "This cannot be printed." }
        }
    }
    val made = plan
    val layout = made?.let { printedLayout(it, shown) }
    val current by rememberUpdatedState(made)
    val latest by rememberUpdatedState(layout)
    // The scale holds while fingers are down, so the piece grows against its pages instead of the view refitting.
    var held by remember { mutableStateOf<Float?>(null) }
    val pageInk = MaterialTheme.colorScheme.onSurfaceVariant
    val boardInk = MaterialTheme.colorScheme.onSurface
    val pages = layout?.pages?.size ?: 0
    val boards = layout?.boards?.size ?: 0
    val says = failure ?: ("Print layout: $pages page" + (if (pages == 1) "" else "s") +
        (if (boards == 0) "" else " on $boards board" + if (boards == 1) "" else "s"))

    fun fit(width: Float, height: Float, of: PrintedLayout?): Float =
        if (of == null || of.widthMm <= 0.0) 1f else minOf(width / of.widthMm, height / of.heightMm).toFloat()

    fun resize(factor: Float) =
        ui.setPrintWidth(state, (ui.printWidthMm * factor).coerceIn(MIN_WIDTH_MM, MAX_WIDTH_MM))

    Box(modifier.clipToBounds().checkerboard()) {
        Canvas(
            Modifier.matchParentSize().padding(start = Space.l, end = Space.l, bottom = Space.l, top = 40.dp)
                .semantics { contentDescription = says }
                .pointerInput(stencil) {
                    // The mouse wheel sizes the piece, as a pinch does.
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type != PointerEventType.Scroll) continue
                            val change = event.changes.firstOrNull() ?: continue
                            val dy = change.scrollDelta.y
                            if (dy == 0f) continue
                            resize(if (dy < 0f) 1.05f else 1f / 1.05f)
                            change.consume()
                        }
                    }
                }
                .pointerInput(stencil) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false).consume()
                        val scale = fit(size.width.toFloat(), size.height.toFloat(), latest)
                        held = scale
                        try {
                            do {
                                val event = awaitPointerEvent()
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                if (zoom != 1f) resize(zoom)
                                val options = current?.options
                                if (options != null && pan != Offset.Zero && scale > 0f) {
                                    val cell = options.mount?.cutSize(current?.boards?.landscape == true)
                                    val width = ui.printWidthMm.toDouble()
                                    val alongX = placementLimit(cell?.first ?: options.spec.stepWidthMm, width)
                                    val alongY = placementLimit(cell?.second ?: options.spec.stepHeightMm,
                                        width * stencil.height / stencil.width)
                                    ui.print.placeXMm = (ui.print.placeXMm + pan.x / scale).coerceIn(0.0, alongX)
                                    ui.print.placeYMm = (ui.print.placeYMm + pan.y / scale).coerceIn(0.0, alongY)
                                }
                                event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                        } finally {
                            held = null
                        }
                    }
                },
        ) {
            val from = layout ?: return@Canvas
            val options = made.options
            val scale = held ?: fit(size.width, size.height, from)
            val left = ((size.width - from.widthMm * scale) / 2).toFloat()
            val top = ((size.height - from.heightMm * scale) / 2).toFloat()
            fun at(x: Double, y: Double) = Offset(left + x.toFloat() * scale, top + y.toFloat() * scale)
            fun extent(r: RectMm) = Size(r.width.toFloat() * scale, r.height.toFloat() * scale)
            val width = options.widthMm
            val height = width * stencil.height / stencil.width
            for ((window, shift) in from.art) {
                val corner = at(window.x0, window.y0)
                val size = extent(window)
                val origin = at(options.placeXMm + shift.x, options.placeYMm + shift.y)
                clipRect(corner.x, corner.y, corner.x + size.width, corner.y + size.height) {
                    drawImage(art, dstOffset = IntOffset(origin.x.roundToInt(), origin.y.roundToInt()),
                        dstSize = IntSize((width * scale).roundToInt().coerceAtLeast(1), (height * scale).roundToInt().coerceAtLeast(1)))
                }
            }
            val pageSize = Size(options.spec.printableWidthMm.toFloat() * scale, options.spec.printableHeightMm.toFloat() * scale)
            for (page in from.pages) drawRect(pageInk, at(page.x0, page.y0), pageSize, style = Stroke(1.dp.toPx()))
            for (board in from.boards) drawRect(boardInk, at(board.x0, board.y0), extent(board), style = Stroke(3.dp.toPx()))
        }
        Box(Modifier.align(Alignment.TopStart).padding(Space.s)) {
            Hint(failure ?: "$says · ${Units.current().let { it.text(ui.printWidthMm) + " " + it.symbol }} wide")
        }
    }
}

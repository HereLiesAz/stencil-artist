package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

/** How far one accessibility step moves a tone. */
private const val STEP = 8

/**
 * The picture's tones, dark to light, with one numbered arrowhead under them for each layer. A layer collects the
 * tones nearest its arrowhead; drag one to move it. The layer is recut when it is let go.
 */
@Composable
internal fun ToneGraph(state: StencilState) {
    val histogram = state.toneHistogram
    val placed = state.tonePeaks
    if (histogram == null || placed.isEmpty()) return Hint("Available when the stencil is made.")
    // The arrowhead in hand, shown where it is until it is let go.
    var held by remember(placed) { mutableStateOf<Pair<Int, Int>?>(null) }
    val peaks = placed.mapIndexed { i, level -> held?.takeIf { it.first == i }?.second ?: level }
    val current by rememberUpdatedState(peaks)
    fun layer(rank: Int) = if (state.toneDark) rank + 1 else placed.size - rank
    val ink = MaterialTheme.colorScheme.onSurface
    val faint = MaterialTheme.colorScheme.outline
    val numbers = MaterialTheme.typography.labelMedium.copy(color = ink)
    val measure = rememberTextMeasurer()
    fun nearest(level: Int) = current.indices.minByOrNull { abs(current[it] - level) } ?: 0
    fun between(rank: Int, level: Int) = level.coerceIn(
        if (rank == 0) 0 else current[rank - 1] + 1, if (rank == current.lastIndex) 255 else current[rank + 1] - 1,
    )
    // The graph spans the tones there are to share out, not the whole scale with most of it empty.
    val low = minOf(histogram.indexOfFirst { it > 0 }.coerceAtLeast(0), placed.first())
    val high = maxOf(histogram.indexOfLast { it > 0 }, placed.last(), low + 1)
    fun levelAt(x: Float, width: Int) = (low + x / width * (high - low)).roundToInt().coerceIn(0, 255)
    Canvas(
        Modifier.fillMaxWidth().height(132.dp).padding(horizontal = Space.m)
            .semantics {
                contentDescription = "Tones. " + peaks.indices.joinToString(", ") { "layer ${layer(it)} at ${peaks[it] * 100 / 255}%" }
                customActions = peaks.indices.flatMap { rank ->
                    listOf("darker" to -STEP, "lighter" to STEP).map { (name, by) ->
                        CustomAccessibilityAction("Layer ${layer(rank)} $name") { state.setTonePeak(rank, peaks[rank] + by); true }
                    }
                }
            }
            .pointerInput(state, low, high) {
                detectTapGestures { at ->
                    val level = levelAt(at.x, size.width)
                    state.setTonePeak(nearest(level), level)
                }
            }
            .pointerInput(state, low, high) {
                var rank = 0
                detectHorizontalDragGestures(
                    onDragStart = { rank = nearest(levelAt(it.x, size.width)) },
                    onDragEnd = { held?.let { state.setTonePeak(it.first, it.second) } },
                    onDragCancel = { held = null },
                ) { change, _ ->
                    change.consume()
                    held = rank to between(rank, levelAt(change.position.x, size.width))
                }
            },
    ) {
        val floor = size.height - 40.dp.toPx()
        fun x(level: Float) = (level - low) / (high - low) * size.width
        // Square-rooted, so a small but real tone is not flattened by a large one.
        val top = kotlin.math.sqrt((histogram.maxOrNull() ?: 1).coerceAtLeast(1).toFloat())
        val contour = Path().apply {
            moveTo(0f, floor)
            for (v in low..high) lineTo(x(v.toFloat()), floor - kotlin.math.sqrt(histogram[v].toFloat()) / top * floor)
            lineTo(size.width, floor)
            close()
        }
        drawPath(contour, faint)
        // Where one layer's tones end and the next one's begin.
        for ((a, b) in peaks.zipWithNext()) {
            val edge = x((a + b) / 2 + .5f)
            drawLine(ink, Offset(edge, 0f), Offset(edge, floor), strokeWidth = 1.dp.toPx())
        }
        val half = 7.dp.toPx()
        for ((rank, level) in peaks.withIndex()) {
            val at = x(level.toFloat())
            drawPath(Path().apply {
                moveTo(at, floor + 2.dp.toPx())
                lineTo(at - half, floor + 16.dp.toPx())
                lineTo(at + half, floor + 16.dp.toPx())
                close()
            }, ink)
            val text = measure.measure("${layer(rank)}", numbers)
            drawText(text, topLeft = Offset(at - text.size.width / 2f, floor + 20.dp.toPx()))
        }
    }
    if (state.toneParams.peaks != null) SecondaryAction(
        onClick = { state.update(state.toneParams.copy(peaks = null)) }, modifier = Modifier.touchTarget(),
    ) { androidx.compose.material3.Text("Let the picture decide") }
}

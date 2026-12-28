package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.Canvas
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import compose.conveyance.ConveyWeight
import compose.conveyance.conveyPress
import compose.conveyance.foundation.ConveyNavigationBar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * The editor under the picture, laid out as a photo editor is: the categories along the bottom, what the open
 * category can adjust in a row above them, and one adjustment at a time, ended with an X or an O.
 */

/**
 * What the open category can adjust, as a row of icon tools: a ringed glyph over its name, scrolled sideways.
 * Choosing one opens its controls.
 */
@Composable
internal fun OptionRow(state: StencilState, ui: StudioUi) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.s, vertical = Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        var group: String? = null
        for (option in editOptions(state, ui)) {
            // A subsection is set off by a rule and its name.
            if (option.group != group) {
                group = option.group
                group?.let { name ->
                    Box(Modifier.width(1.dp).height(48.dp).background(scheme.outline))
                    Text(name, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface,
                        modifier = Modifier.height(48.dp).wrapContentHeight().padding(horizontal = Space.xs))
                }
            }
            Column(
                Modifier.width(76.dp).conveyPress(role = Role.Button, onClick = { ui.openOption(state, option.label) })
                    .semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                Box(Modifier.size(48.dp).border(1.dp, scheme.outline, CircleShape), contentAlignment = Alignment.Center) {
                    OptionGlyph(option.label, scheme.onSurface)
                }
                Text(option.label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, maxLines = 2)
            }
        }
    }
}

/** One glyph per tool, on a 24-unit grid. */
@Composable
private fun OptionGlyph(label: String, ink: Color) = Canvas(Modifier.size(24.dp)) {
    val u = size.width / 24f
    val line = Stroke(1.8f * u, cap = StrokeCap.Round)
    fun seg(x0: Float, y0: Float, x1: Float, y1: Float) =
        drawLine(ink, Offset(x0 * u, y0 * u), Offset(x1 * u, y1 * u), 1.8f * u, StrokeCap.Round)
    fun ring(x: Float, y: Float, r: Float) = drawCircle(ink, r * u, Offset(x * u, y * u), style = line)
    fun dot(x: Float, y: Float, r: Float) = drawCircle(ink, r * u, Offset(x * u, y * u))
    fun box(x: Float, y: Float, w: Float, h: Float) = drawRect(ink, Offset(x * u, y * u), Size(w * u, h * u), style = line)
    fun fill(x: Float, y: Float, w: Float, h: Float) = drawRect(ink, Offset(x * u, y * u), Size(w * u, h * u))
    fun arc(x: Float, y: Float, r: Float, from: Float, sweep: Float) =
        drawArc(ink, from, sweep, false, Offset((x - r) * u, (y - r) * u), Size(2 * r * u, 2 * r * u), style = line)
    fun sun(r: Float, ray: Float) {
        ring(12f, 12f, r)
        for (i in 0 until 8) {
            val a = i * PI.toFloat() / 4f
            seg(12f + (r + 2f) * cos(a), 12f + (r + 2f) * sin(a), 12f + ray * cos(a), 12f + ray * sin(a))
        }
    }
    when (label) {
        "Cut out" -> { ring(6f, 7f, 3f); ring(6f, 17f, 3f); seg(8.5f, 8.5f, 21f, 17f); seg(8.5f, 15.5f, 21f, 7f) }
        "Brush" -> { seg(20f, 4f, 11f, 13f); dot(8f, 16f, 3.5f); seg(7f, 18f, 3f, 21f) }
        "Crop" -> { seg(7f, 2f, 7f, 17f); seg(7f, 17f, 22f, 17f); seg(2f, 7f, 17f, 7f); seg(17f, 7f, 17f, 22f) }
        "Looks" -> { seg(12f, 3f, 14f, 10f); seg(14f, 10f, 21f, 12f); seg(21f, 12f, 14f, 14f); seg(14f, 14f, 12f, 21f)
            seg(12f, 21f, 10f, 14f); seg(10f, 14f, 3f, 12f); seg(3f, 12f, 10f, 10f); seg(10f, 10f, 12f, 3f) }
        "Tones" -> { seg(3f, 17f, 8f, 7f); seg(8f, 7f, 12f, 13f); seg(12f, 13f, 17f, 5f); seg(17f, 5f, 21f, 17f); seg(3f, 20f, 21f, 20f) }
        "Count" -> for (y in listOf(8f, 13f, 18f)) { seg(3f, y, 12f, y - 4f); seg(12f, y - 4f, 21f, y); if (y == 8f) { seg(3f, y, 12f, y + 4f); seg(12f, y + 4f, 21f, y) } else { seg(3f, y, 5f, y + 1f); seg(21f, y, 19f, y + 1f) } }
        "Paint" -> { box(8f, 9f, 8f, 13f); box(10f, 5f, 4f, 4f); dot(18f, 4f, 1f); dot(20f, 7f, 1f); dot(21f, 3f, 1f) }
        "Order" -> { seg(8f, 4f, 8f, 20f); seg(8f, 4f, 4f, 8f); seg(8f, 4f, 12f, 8f); seg(16f, 4f, 16f, 20f); seg(16f, 20f, 12f, 16f); seg(16f, 20f, 20f, 16f) }
        "Mode" -> { ring(12f, 12f, 9f); drawArc(ink, -90f, 180f, true, Offset(3f * u, 3f * u), Size(18f * u, 18f * u)) }
        "Intensity" -> sun(4f, 10.5f)
        "Depth range" -> { seg(12f, 3f, 12f, 21f); seg(12f, 3f, 8f, 7f); seg(12f, 3f, 16f, 7f); seg(12f, 21f, 8f, 17f); seg(12f, 21f, 16f, 17f) }
        "Beam" -> { dot(5f, 12f, 2.5f); seg(5f, 12f, 21f, 4f); seg(5f, 12f, 21f, 20f); seg(21f, 4f, 21f, 20f) }
        "Detail" -> { ring(10f, 10f, 7f); seg(15f, 15f, 21f, 21f); seg(7f, 10f, 13f, 10f); seg(10f, 7f, 10f, 13f) }
        "Protect" -> { seg(12f, 2f, 20f, 6f); seg(20f, 6f, 19f, 15f); seg(19f, 15f, 12f, 22f); seg(12f, 22f, 5f, 15f); seg(5f, 15f, 4f, 6f); seg(4f, 6f, 12f, 2f) }
        "Adjust" -> for ((y, x) in listOf(6f to 15f, 12f to 8f, 18f to 13f)) { seg(3f, y, 21f, y); dot(x, y, 2.8f) }
        "Fine tuning" -> for ((x, y) in listOf(6f to 9f, 12f to 15f, 18f to 7f)) { seg(x, 3f, x, 21f); dot(x, y, 2.8f) }
        "Depth" -> { ring(12f, 12f, 9f); ring(12f, 12f, 5f); dot(12f, 12f, 1.8f) }
        "3D scene" -> { box(4f, 8f, 12f, 12f); seg(4f, 8f, 8f, 4f); seg(8f, 4f, 20f, 4f); seg(20f, 4f, 16f, 8f); seg(20f, 4f, 20f, 16f); seg(20f, 16f, 16f, 20f) }
        "Original light" -> { sun(3f, 8f); seg(3f, 21f, 21f, 3f) }
        "After light" -> { sun(3f, 7f); dot(19f, 19f, 3f) }
        "Depth views" -> { arc(12f, 20f, 12f, 225f, 90f); arc(12f, 4f, 12f, 45f, 90f); ring(12f, 12f, 3f) }
        "Smoothing" -> { arc(7f, 12f, 5f, 180f, 180f); arc(17f, 12f, 5f, 0f, 180f) }
        "Gap closing" -> { seg(2f, 12f, 8f, 12f); seg(8f, 12f, 5f, 9f); seg(8f, 12f, 5f, 15f); seg(22f, 12f, 16f, 12f); seg(16f, 12f, 19f, 9f); seg(16f, 12f, 19f, 15f) }
        "Tonal bias" -> { box(3f, 6f, 18f, 12f); fill(3f, 6f, 6f, 12f); seg(15f, 6f, 15f, 18f) }
        "Risks" -> { seg(12f, 3f, 22f, 20f); seg(22f, 20f, 2f, 20f); seg(2f, 20f, 12f, 3f); seg(12f, 9f, 12f, 14f); dot(12f, 17f, 1.2f) }
        "Size" -> { seg(3f, 12f, 21f, 12f); seg(3f, 7f, 3f, 17f); seg(21f, 7f, 21f, 17f) }
        "Print" -> { box(4f, 3f, 16f, 18f); seg(12f, 3f, 12f, 21f); seg(4f, 12f, 20f, 12f) }
        "Cutter" -> { seg(4f, 20f, 16f, 8f); seg(16f, 8f, 20f, 4f); seg(4f, 20f, 9f, 19f) }
        "Sheet" -> { box(5f, 3f, 14f, 18f) }
        "Overspray" -> { seg(4f, 3f, 4f, 21f); for ((x, r) in listOf(9f to 1.9f, 14f to 1.3f, 19f to .7f)) for (y in listOf(6f, 12f, 18f)) dot(x, y, r) }
        "Region" -> { ring(12f, 12f, 6f); seg(12f, 2f, 12f, 8f); seg(12f, 16f, 12f, 22f); seg(2f, 12f, 8f, 12f); seg(16f, 12f, 22f, 12f) }
        "Paint list" -> for (y in listOf(6f, 12f, 18f)) { dot(5f, y, 1.8f); seg(10f, y, 21f, y) }
        "Summary" -> { ring(12f, 12f, 9f); dot(12f, 7.5f, 1.2f); seg(12f, 11f, 12f, 17f) }
        else -> ring(12f, 12f, 8f)
    }
}

/** Ends the open adjustment: the X puts the picture back as it was when the adjustment opened, the O keeps it. */
@Composable
internal fun OptionActions(state: StencilState, ui: StudioUi) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        TextAction(onClick = { ui.closeOption(state, keep = false) }, modifier = Modifier.semantics { contentDescription = "Cancel" }) {
            val ink = MaterialTheme.colorScheme.onSurface
            Canvas(Modifier.size(20.dp)) {
                val w = 2.5f.dp.toPx()
                drawLine(ink, Offset.Zero, Offset(size.width, size.height), w, StrokeCap.Round)
                drawLine(ink, Offset(size.width, 0f), Offset(0f, size.height), w, StrokeCap.Round)
            }
        }
        Text(ui.option.orEmpty(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        TextAction(onClick = { ui.closeOption(state, keep = true) }, modifier = Modifier.semantics { contentDescription = "Done" }) {
            val ink = MaterialTheme.colorScheme.onSurface
            // A K, drawn with the same stroke as the X opposite.
            Canvas(Modifier.size(20.dp)) {
                val w = 2.5f.dp.toPx()
                drawLine(ink, Offset(size.width * .2f, 0f), Offset(size.width * .2f, size.height), w)
                drawLine(ink, Offset(size.width * .85f, 0f), Offset(size.width * .2f, size.height * .55f), w)
                drawLine(ink, Offset(size.width * .43f, size.height * .36f), Offset(size.width * .85f, size.height), w)
            }
        }
    }
}

/** The nav bar: the four categories, on Convey's navigation bar. */
@Composable
internal fun CategoryBar(ui: StudioUi) {
    val scheme = MaterialTheme.colorScheme
    ConveyNavigationBar(
        destinations = StudioTool.entries,
        selected = ui.tool,
        onSelect = { ui.openTool(it) },
        color = scheme.surface,
        icon = { tool, chosen -> Box(Modifier.offset(y = (-6).dp)) { ToolGlyph(tool, if (chosen) scheme.onSurface else scheme.onSurfaceVariant) } },
        label = { tool, chosen ->
            // The name starts with the visible word; "tool" keeps it apart from tools that share the word.
            Text(tool.label, style = MaterialTheme.typography.labelMedium, maxLines = 1,
                color = if (chosen) scheme.onSurface else scheme.onSurfaceVariant,
                modifier = Modifier.semantics { contentDescription = "${tool.label} tool" })
        },
    )
}

@Composable
private fun ToolGlyph(tool: StudioTool, ink: Color) = Canvas(Modifier.size(22.dp)) {
    val u = size.width / 24f
    val line = Stroke(2f * u, cap = StrokeCap.Round)
    fun seg(x0: Float, y0: Float, x1: Float, y1: Float) =
        drawLine(ink, Offset(x0 * u, y0 * u), Offset(x1 * u, y1 * u), 2f * u, StrokeCap.Round)
    fun ring(x: Float, y: Float, r: Float) = drawCircle(ink, r * u, Offset(x * u, y * u), style = line)
    when (tool) {
        StudioTool.SUBJECT -> {
            ring(12f, 8f, 4f)
            drawArc(ink, 180f, 180f, false, Offset(5f * u, 14f * u), Size(14f * u, 12f * u), style = line)
        }
        StudioTool.COLOUR -> { ring(12f, 8f, 4.5f); ring(8f, 15f, 4.5f); ring(16f, 15f, 4.5f) }
        StudioTool.LIGHT -> {
            ring(12f, 12f, 4f)
            for (i in 0 until 8) {
                val a = i * PI.toFloat() / 4f
                seg(12f + 7f * cos(a), 12f + 7f * sin(a), 12f + 10f * cos(a), 12f + 10f * sin(a))
            }
        }
        StudioTool.CHECK -> { seg(5f, 13f, 10f, 18f); seg(10f, 18f, 19f, 6f) }
    }
}

package com.hereliesaz.stencilartist.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import compose.conveyance.foundation.ConveyChip
import compose.conveyance.foundation.ConveyScrubColors
import compose.conveyance.foundation.ConveyScrubField
import compose.conveyance.foundation.ConveyScrubSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.conveyance.LocalConveyGrammar
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/** [value] with one decimal place; common Kotlin has no String.format. */
internal fun oneDecimal(value: Float): String {
    val tenths = (value * 10).roundToInt()
    val magnitude = abs(tenths)
    return (if (tenths < 0) "-" else "") + "${magnitude / 10}.${magnitude % 10}"
}

/** [value] to [decimals] places without locale or platform formatting. */
internal fun fixedDecimals(value: Double, decimals: Int): String {
    val scale = 10.0.pow(decimals)
    val scaled = (abs(value) * scale).roundToInt()
    val whole = scaled / scale.roundToInt()
    val fraction = (scaled % scale.roundToInt()).toString().padStart(decimals, '0')
    return (if (value < 0 && scaled != 0) "-" else "") + whole + if (decimals > 0) ".$fraction" else ""
}

/** A wrapping row of [Choice] chips. */
@Composable
internal fun ChipRow(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) { content() }
}

/** A small sentence-case label over a group of controls. */
@Composable
internal fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** One line of help: plain, short and only where the control does not explain itself. */
@Composable
internal fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        content()
    }
}

/** One group of related controls, closed until asked for: a quiet row, with its controls under it when open. */
@Composable
internal fun Group(title: String, startOpen: Boolean = false, content: @Composable () -> Unit) {
    var open by remember { mutableStateOf(startOpen) }
    ToggleRow(title, open) { open = it }
    if (open) Column(verticalArrangement = Arrangement.spacedBy(Space.s)) { content() }
}

/**
 * A collapsed group of rarely needed controls. Closed, it is one quiet row; open, its controls follow it.
 * Each tool keeps its own; the depth map, 3D relief and edge cleanup live here.
 */
@Composable
internal fun Advanced(open: Boolean, onToggle: (Boolean) -> Unit, content: @Composable () -> Unit) {
    ToggleRow("Advanced", open, onChange = onToggle)
    if (open) Column(verticalArrangement = Arrangement.spacedBy(Space.l)) { content() }
}

/**
 * Whether black text reads better on this colour than white. Relative luminance (which weighs
 * green far above blue and works in linear light) crosses over at 0.179, where black and white
 * give equal contrast; a flat 0.5 on gamma values would put white on a bright orange or green.
 */
internal fun Color.isLight(): Boolean = luminance() > 0.179f

@Composable
internal fun Choice(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // A ConveyChip: the change of selection is one colour morph, never a swapped pair.
    ConveyChip(
        label = { Text(text, style = MaterialTheme.typography.labelLarge) },
        selected = selected,
        onClick = onClick,
        selectedColor = MaterialTheme.colorScheme.primary,
        selectedContentColor = MaterialTheme.colorScheme.onPrimary,
        unselectedColor = MaterialTheme.colorScheme.surfaceVariant,
        unselectedContentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.touchTarget().semantics { role = Role.RadioButton },
    )
}

@Composable
internal fun Stepper(value: Int, range: IntRange, label: String, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        SecondaryAction(onClick = { onChange(value - 1) }, enabled = value > range.first,
            modifier = Modifier.touchTarget().semantics { contentDescription = "Fewer $label" }) { Text("−") }
        Text("$value", style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.width(48.dp).semantics { contentDescription = "$value $label" },
            textAlign = TextAlign.Center)
        SecondaryAction(onClick = { onChange(value + 1) }, enabled = value < range.last,
            modifier = Modifier.touchTarget().semantics { contentDescription = "More $label" }) { Text("+") }
    }
}

/**
 * A named number you scrub: drag the field sideways, or tap it to type. [readout] is kept for callers that name
 * the unit they show; the field shows [value] (a fraction shown as a percentage is scaled by 100) to [decimals]
 * places, defaulting to those in [readout], followed by the readout's unit text in full. [step] overrides the
 * drag/typing increment (in the caller's units), defaulting to one unit of the last shown decimal.
 */
@Composable
internal fun ScrubField(
    title: String,
    readout: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float? = null,
    decimals: Int? = null,
    onChange: (Float) -> Unit,
) {
    val unit = readout.dropWhile { it.isDigit() || it == '.' || it == '-' || it == '+' || it == ',' }.trim()
    val percent = unit.startsWith("%")
    val scale = if (percent) 100f else 1f
    val point = (if (unit.isEmpty()) readout else readout.substringBefore(unit)).trim()
    val places = decimals ?: if ('.' in point) point.substringAfter('.').length else 0
    Row(Modifier.fillMaxWidth().heightIn(min = TOUCH_MIN_DP.dp).padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f))
        if (unit.isNotEmpty()) Text(unit, style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = Space.s))
        ScrubNumber(title, value * scale, range.start * scale..range.endInclusive * scale, { onChange(it / scale) }, places, "", Modifier, step?.times(scale))
        // A scrub is a drag from the number, and a finger cannot go past the screen's edge: without this room a drag
        // to the right (an increase) has a few dp to travel, and the system back gesture lives there too.
        Spacer(Modifier.width(SCRUB_ROOM))
    }
}

/** Space kept to the right of a scrub number, so it can be dragged upward as far as it can be dragged downward. */
internal val SCRUB_ROOM = 96.dp

/** A scrub field in the app's ink: a number held in a circle, never the accent. */
@Composable
internal fun ScrubNumber(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    decimals: Int,
    unit: String,
    modifier: Modifier = Modifier,
    stepOverride: Float? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val step = stepOverride ?: if (decimals == 0) 1f else 1f / 10f.pow(decimals)
    ConveyScrubField(
        value = value,
        onValueChange = onChange,
        label = label,
        modifier = modifier,
        valueRange = range,
        step = step,
        valuePerDp = ((range.endInclusive - range.start) / 220f).coerceAtLeast(step / 8f),
        size = ConveyScrubSize.Diameter(60.dp),
        colors = ConveyScrubColors(text = scheme.onPrimary, fill = scheme.primary, outline = scheme.primary),
        format = { fixedDecimals(it.toDouble(), decimals) + unit },
        parse = { it.trim().removeSuffix(unit).replace(',', '.').toFloatOrNull() },
    )
}

/**
 * A small numeric text field: [value] shown to [decimals] places, [onValue] called with each valid number
 * as it is typed (a comma counts as a point). When [value] changes from outside, as "Fit to whole pages"
 * does, the text follows, but typing "2." is never rewritten under the cursor. Optional [onDraft] also sees
 * incomplete text so exports can be held back while a field is invalid, rather than using a stale number.
 */
@Composable
internal fun NumberField(
    title: String,
    value: Double,
    decimals: Int,
    onValue: (Double) -> Unit,
    modifier: Modifier = Modifier,
    onDraft: ((String) -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    var text by remember { mutableStateOf(fixedDecimals(value, decimals)) }
    LaunchedEffect(value) {
        val typed = text.replace(',', '.').toDoubleOrNull()
        if (typed == null || abs(typed - value) > 0.5 / 10.0.pow(decimals)) {
            text = fixedDecimals(value, decimals)
            onDraft?.invoke(text)
        }
    }
    // Hidden fields are disposed when switching formats. On return their text is recreated
    // from the last valid value, so invalidate no export based on a stale prior draft.
    LaunchedEffect(Unit) { onDraft?.invoke(text) }
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        BasicTextField(
            value = text,
            onValueChange = { next ->
                text = next
                onDraft?.invoke(next)
                // Kotlin parses NaN and Infinity; storing either would crash fixedDecimals
                // when this field is recreated and could leak invalid machine parameters.
                next.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }?.let(onValue)
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = TextStyle(color = scheme.onSurface, fontSize = 14.sp),
            cursorBrush = SolidColor(scheme.primary),
            modifier = Modifier.fieldBox(title),
            decorationBox = { inner -> Box(Modifier.padding(horizontal = Space.m), contentAlignment = Alignment.CenterStart) { inner() } },
        )
    }
}

/** The look of a text box: a dark rounded field with a thin outline, named [title] for screen readers. */
@Composable
internal fun Modifier.fieldBox(title: String): Modifier {
    val scheme = MaterialTheme.colorScheme
    return fillMaxWidth().padding(top = Space.xs).touchTarget()
        .clip(MaterialTheme.shapes.small).background(scheme.surfaceVariant)
        .border(1.dp, scheme.outline, MaterialTheme.shapes.small)
        .semantics { contentDescription = title }
}

/** A dim checkerboard, drawn behind: what transparency looks like. */
internal fun Modifier.checkerboard(): Modifier = drawBehind {
    val cell = 12.dp.toPx()
    val dark = Color(0xFF111111)
    val light = Color(0xFF1A1A1A)
    drawRect(dark)
    var y = 0f
    var row = 0
    while (y < size.height) {
        var x = if (row % 2 == 0) 0f else cell
        while (x < size.width) {
            drawRect(light, topLeft = Offset(x, y), size = Size(cell, cell))
            x += cell * 2
        }
        y += cell
        row++
    }
}

package com.hereliesaz.stencilartist.app

import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import compose.conveyance.conveyPress

/** A line of a [Dropdown]: a choice, ticked when [chosen]. */
internal class DropdownItem(val label: String, val chosen: Boolean = false, val pick: () -> Unit)

/**
 * A drop-down list: a field reading "[name]: [value]" whose lines open under it, pressed with Convey's press.
 * A list of switches ([keepOpen]) stays open so that several can be ticked.
 *
 * The lines open in place, not in a pop-up: a pop-up leaves the web build's accessibility tree on the closed
 * list, and in place a long list scrolls with its panel.
 */
@Composable
internal fun Dropdown(name: String, value: String, items: List<DropdownItem>, keepOpen: Boolean = false, maxHeight: Dp? = null) {
    var open by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(6.dp)
    Column(Modifier.fillMaxWidth().border(1.dp, scheme.outline, shape)) {
        Row(
            Modifier.fillMaxWidth().touchTarget().conveyPress(role = Role.DropdownList, onClick = { open = !open })
                .semantics(mergeDescendants = true) { stateDescription = if (open) "expanded" else "collapsed" }
                .padding(horizontal = Space.m),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("$name: $value", style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
            val ink = scheme.onSurfaceVariant
            Canvas(Modifier.size(12.dp)) {
                val w = 2.dp.toPx()
                val (from, to) = if (open) .75f to .3f else .3f to .75f
                drawLine(ink, Offset(0f, size.height * from), Offset(size.width / 2, size.height * to), w, StrokeCap.Round)
                drawLine(ink, Offset(size.width / 2, size.height * to), Offset(size.width, size.height * from), w, StrokeCap.Round)
            }
        }
        // A long list scrolls inside [maxHeight]; without one it is laid out whole.
        val list = if (maxHeight == null) Modifier else Modifier.heightIn(max = maxHeight).verticalScroll(rememberScrollState())
        if (open) Column(list) { for (item in items) {
            Row(
                Modifier.fillMaxWidth().touchTarget()
                    .conveyPress(role = Role.Button, onClick = { item.pick(); if (!keepOpen) open = false })
                    .semantics(mergeDescendants = true) { selected = item.chosen }
                    .background(if (item.chosen) scheme.surfaceContainerHighest else scheme.surfaceVariant)
                    .padding(horizontal = Space.l),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(item.label, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
            }
        } }
    }
}

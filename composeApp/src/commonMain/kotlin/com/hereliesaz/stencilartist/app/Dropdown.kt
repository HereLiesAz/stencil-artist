package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import compose.conveyance.foundation.ConveyMenu
import compose.conveyance.foundation.ConveyMenuItem
import compose.conveyance.foundation.ConveyState

/** A line of a [Dropdown]: a choice, ticked when [chosen]. */
internal class DropdownItem(val label: String, val chosen: Boolean = false, val pick: () -> Unit)

/**
 * A drop-down list: a full-width Convey menu button reading "[name]: [value]". A list of switches ([keepOpen])
 * stays open so that several can be ticked. The menu does not scroll, so a list is kept short enough to fit a
 * phone.
 */
@Composable
internal fun Dropdown(name: String, value: String, items: List<DropdownItem>, keepOpen: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        ConveyMenu(
            label = "$name: $value",
            items = items.map { ConveyMenuItem(it.label, if (it.chosen) ConveyState.Selected else ConveyState.Rest) },
            expanded = open,
            onExpandedChange = { open = it },
            onItemClick = { chosen ->
                items.firstOrNull { it.label == chosen.label }?.pick?.invoke()
                if (!keepOpen) open = false
            },
            triggerWidth = maxWidth,
        )
    }
}

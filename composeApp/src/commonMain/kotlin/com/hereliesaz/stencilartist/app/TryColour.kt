package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hereliesaz.stencilartist.core.PaletteColor

/** Plain paint colours offered beside the picture's own. */
private val BASIC_COLOURS = listOf(
    0x000000, 0xFFFFFF, 0xD32F2F, 0xF57C00, 0xFBC02D, 0x388E3C, 0x1976D2, 0x7B1FA2,
).map { it or (255 shl 24) }

/** A wrapping row of colours to choose from. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColourChips(colours: List<Int>, selected: Int?, onPick: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        for (argb in colours) {
            val chosen = selected != null && (selected and 0xFFFFFF) == (argb and 0xFFFFFF)
            Box(
                Modifier.size(TOUCH_MIN_DP.dp).clip(MaterialTheme.shapes.small).background(Color(argb))
                    .border(if (chosen) 3.dp else 1.dp, if (chosen) scheme.primary else scheme.outline, MaterialTheme.shapes.small)
                    .clickable(role = Role.Button) { onPick(argb) }
                    .semantics {
                        contentDescription = "Colour ${PaletteColor.hex(argb)}"
                        this.selected = chosen
                    },
            )
        }
    }
}

/**
 * What holding a swatch opens: see the layer in another colour. Only the picture on screen changes;
 * the layer, its cuts and every export stay as they are until the colour is kept.
 */
@Composable
internal fun TryColourPanel(state: StencilState, ui: StudioUi, layer: Int, modifier: Modifier) {
    val stencil = state.separation
    val count = stencil?.takeIf { state.snapped }?.sheets?.size ?: state.editablePalette.size
    if (layer !in 0 until count) return
    val tried = ui.paletteDraft?.takeIf { it.first == layer }?.second
    Column(modifier.verticalScroll(rememberScrollState()).padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
        Text("Try a colour on layer ${layer + 1}", style = MaterialTheme.typography.labelMedium)
        ColourChips((state.pictureColours + BASIC_COLOURS).distinctBy { it and 0xFFFFFF }, tried) {
            ui.paletteDraft = layer to it
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            Choice("Keep", false) {
                if (tried != null && stencil != null && state.recolorSheet(stencil, layer, tried)) ui.stopTrying()
                else if (tried != null && state.snapped) state.fail("The colours come from the cans. Change the cans instead.")
            }
            if (!state.snapped) Choice("Remove layer", false) { ui.stopTrying(); state.removeSheet(layer) }
            Choice("Close", false) { ui.stopTrying() }
        }
    }
}

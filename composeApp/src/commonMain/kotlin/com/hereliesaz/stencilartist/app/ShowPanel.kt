package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** What sits above the tool tabs: the active tool's controls, or the Show panel in their place. */
@Composable
internal fun BottomSheet(state: StencilState, ui: StudioUi, modifier: Modifier) {
    val trying = ui.tryingLayer
    when {
        trying != null -> TryColourPanel(state, ui, trying, modifier)
        ui.showOpen -> ShowPanel(state, ui, modifier)
        else -> ToolTray(state, ui, modifier)
    }
}

/** Folds the bottom sheet away and brings it back: a tap, or a drag down or up. */
@Composable
internal fun TrayHandle(ui: StudioUi) {
    val name = if (ui.trayCollapsed) "Open controls" else "Fold controls away"
    Box(
        Modifier.fillMaxWidth().height(20.dp)
            .draggable(rememberDraggableState { if (it > 4f) ui.trayCollapsed = true else if (it < -4f) ui.trayCollapsed = false },
                Orientation.Vertical)
            .clickable(role = Role.Button) { ui.trayCollapsed = !ui.trayCollapsed }
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.size(36.dp, 4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline)) }
}

/**
 * Everything about what is looked at, in one place: which picture, the marks most often wanted over it, and,
 * folded under Diagnostics, the specialist views, comparisons and overlays.
 */
@Composable
internal fun ShowPanel(state: StencilState, ui: StudioUi, modifier: Modifier) {
    val stencil = state.separation
    // Marks and views of one sheet need a sheet chosen.
    fun chooseSheet() { if (state.shownSheet == null && stencil != null && stencil.sheets.isNotEmpty()) state.show(0) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
        val artwork = ui.view == WorkspaceView.PREVIEW && !ui.compareCombined
        Section("Picture") {
            ChipRow {
                Choice("Original", artwork && ui.wipe >= 1f) { ui.selectView(WorkspaceView.PREVIEW, 1f) }
                Choice("Stencil", artwork && ui.wipe <= 0f) { ui.showCompleteArtwork() }
                Choice("Split", artwork && ui.wipe > 0f && ui.wipe < 1f) { ui.selectView(WorkspaceView.PREVIEW, .5f) }
            }
        }
        Section("Marks") {
            ChipRow {
                Choice("Cut lines", ui.cutOverlay) { ui.cutOverlay = !ui.cutOverlay; if (ui.cutOverlay) chooseSheet() }
                Choice("Bridges", ui.bridgeOverlay) { ui.bridgeOverlay = !ui.bridgeOverlay; if (ui.bridgeOverlay) chooseSheet() }
                Choice("Risks", ui.riskOverlay) { ui.riskOverlay = !ui.riskOverlay; if (ui.riskOverlay) chooseSheet() }
            }
        }
        if (ui.bridgeOverlay) Hint("Bridges: blue concealed, orange exposed, red weak. Estimates, not material guarantees.")
        if (ui.risksShown) {
            val assessment = ui.currentInspection(ui.inspectionRequest(state))
            Hint(when {
                state.shownSheet == null -> "Choose a sheet for risk assessment."
                assessment == null -> "Selected sheet risks not yet assessed."
                assessment.isFailure -> "Selected sheet risk assessment failed."
                else -> "Selected sheet: yellow caution, red danger."
            })
        }
        Choice("Diagnostics", ui.diagnosticsOpen) { ui.diagnosticsOpen = !ui.diagnosticsOpen }
        if (ui.diagnosticsOpen) Diagnostics(state, ui, ::chooseSheet)
    }
}

@Composable
private fun Diagnostics(state: StencilState, ui: StudioUi, chooseSheet: () -> Unit) {
    ChipRow {
        for (option in WorkspaceView.entries.filter { !it.virtualEvidence || state.progressive }) {
            // Preview, the original and single sheets are the Picture chips and the swatches.
            if (option == WorkspaceView.PREVIEW || option == WorkspaceView.ORIGINAL || option == WorkspaceView.LAYERS) continue
            Choice("View " + option.label.lowercase(), ui.view == option) {
                ui.selectView(option)
                if (option.usesSheet) chooseSheet()
            }
        }
    }
    if (ui.view.frontal) {
        ChipRow {
            Choice("Compare views", ui.compareCombined) {
                ui.compareCombined = !ui.compareCombined
                ui.comparisonView = if (ui.view == WorkspaceView.PREVIEW) WorkspaceView.ORIGINAL else WorkspaceView.PREVIEW
                ui.wipe = if (ui.compareCombined) .5f else 0f
                ui.wipeComparison = false
            }
            if (ui.compareCombined || ui.wipeComparison || ui.wipe in 0.001f..0.999f) {
                Choice("Side by side", !ui.wipeComparison) { ui.wipeComparison = false; ui.wipe = .5f }
                Choice("Wipe comparison", ui.wipeComparison) { ui.wipeComparison = true; ui.wipe = .5f }
            }
        }
        if (ui.compareCombined) ChipRow {
            for (option in WorkspaceView.entries.filter { it.frontal && it != ui.view && (!it.virtualEvidence || state.progressive) }) {
                Choice("Compare against " + option.label.lowercase(), ui.comparisonView == option) {
                    ui.comparisonView = option
                    if (option.usesSheet) chooseSheet()
                }
            }
        }
    }
    ChipRow {
        Choice("Protected areas", ui.protectOverlay) { ui.protectOverlay = !ui.protectOverlay }
        Choice("Crop", ui.cropOverlay) { ui.cropOverlay = !ui.cropOverlay }
        Choice("Depth contours", ui.depthOverlay) { ui.depthOverlay = !ui.depthOverlay }
        // With the original lighting there is no light whose direction could be shown.
        if (guidedLight(state.flatLighting, state.lighting) != null) {
            Choice("Light direction", ui.lightOverlay) { ui.lightOverlay = !ui.lightOverlay }
        }
        Choice("Gradient guidance", ui.gradientOverlay) { ui.gradientOverlay = !ui.gradientOverlay; if (ui.gradientOverlay) chooseSheet() }
        Choice("Candidate difference", ui.differenceOverlay) { ui.differenceOverlay = !ui.differenceOverlay }
        Choice("Assess all sheets", ui.assessAllSheets) { ui.assessAllSheets = !ui.assessAllSheets }
    }
    @Composable fun opacity(on: Boolean, name: String, value: Float, set: (Float) -> Unit) {
        if (on) ScrubField(name, "${(value * 100).roundToInt()}%", value, 0f..1f, onChange = set)
    }
    opacity(ui.cutOverlay, "Cut boundary opacity", ui.overlayOpacity) { ui.overlayOpacity = it }
    opacity(ui.bridgeOverlay, "Bridge overlay opacity", ui.bridgeOpacity) { ui.bridgeOpacity = it }
    opacity(ui.risksShown, "Cut risk opacity", ui.riskOpacity) { ui.riskOpacity = it }
    opacity(ui.removedShown, "Removed subject opacity", ui.removedOpacity) { ui.removedOpacity = it }
    opacity(ui.protectOverlay, "Protection opacity", ui.protectOpacity) { ui.protectOpacity = it }
    opacity(ui.cropOverlay, "Crop overlay opacity", ui.cropOpacity) { ui.cropOpacity = it }
    opacity(ui.depthOverlay, "Depth contour opacity", ui.depthOpacity) { ui.depthOpacity = it }
    opacity(ui.lightOverlay && guidedLight(state.flatLighting, state.lighting) != null, "Light guide opacity", ui.lightOpacity) { ui.lightOpacity = it }
    opacity(ui.gradientOverlay, "Gradient overlay opacity", ui.gradientOpacity) { ui.gradientOpacity = it }
    opacity(ui.differenceOverlay, "Difference overlay opacity", ui.differenceOpacity) { ui.differenceOpacity = it }
    if (ui.assessAllSheets) {
        val all = ui.currentAggregateInspection(ui.aggregateInspectionRequest(state))
        Hint(when {
            all == null -> "All-sheet risks not yet assessed."
            all.isFailure -> "All-sheet risk assessment failed."
            else -> {
                val summary = all.getOrThrow()
                "All sheets: ${summary.looseIslands} loose islands, ${summary.weakIslands} weakly held, " +
                    "${summary.fineCuts} fine openings, ${summary.narrowStockPixels} narrow-stock pixels. Estimates only."
            }
        })
    }
    if (ui.gradientOverlay) Hint("Gradient arrows point towards the unpainted tail; guidance only, never a cut.")
    if (ui.differenceOverlay) Hint("Difference: transparent where candidate and reference agree; tint marks divergence.")
}

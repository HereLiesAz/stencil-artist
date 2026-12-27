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
 * Everything about what is looked at, in one place, as drop-down lists: the picture, what it is compared with,
 * and the marks and diagnostics over it.
 */
@Composable
internal fun ShowPanel(state: StencilState, ui: StudioUi, modifier: Modifier) {
    val stencil = state.separation
    // Marks and views of one sheet need a sheet chosen.
    fun chooseSheet() { if (state.shownSheet == null && stencil != null && stencil.sheets.isNotEmpty()) state.show(0) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
        val artwork = ui.view == WorkspaceView.PREVIEW && !ui.compareCombined
        ViewDropdown(state, ui, artwork, ::chooseSheet)
        if (ui.view.frontal) CompareDropdowns(state, ui, ::chooseSheet)
        Dropdown("Marks", ticked(listOf(ui.cutOverlay, ui.bridgeOverlay, ui.riskOverlay, ui.protectOverlay, ui.cropOverlay)), listOf(
            DropdownItem("Cut lines", ui.cutOverlay) { ui.cutOverlay = !ui.cutOverlay; if (ui.cutOverlay) chooseSheet() },
            DropdownItem("Bridges", ui.bridgeOverlay) { ui.bridgeOverlay = !ui.bridgeOverlay; if (ui.bridgeOverlay) chooseSheet() },
            DropdownItem("Risks", ui.riskOverlay) { ui.riskOverlay = !ui.riskOverlay; if (ui.riskOverlay) chooseSheet() },
            DropdownItem("Protected areas", ui.protectOverlay) { ui.protectOverlay = !ui.protectOverlay },
            DropdownItem("Crop box", ui.cropOverlay) { ui.cropOverlay = !ui.cropOverlay },
        ), keepOpen = true)
        // With the original lighting there is no light whose direction could be shown.
        val lit = guidedLight(state.flatLighting, state.lighting) != null
        Dropdown("Diagnostics", ticked(listOf(ui.depthOverlay, lit && ui.lightOverlay, ui.gradientOverlay, ui.differenceOverlay, ui.assessAllSheets)), listOfNotNull(
            DropdownItem("Depth contours", ui.depthOverlay) { ui.depthOverlay = !ui.depthOverlay },
            if (lit) DropdownItem("Light direction", ui.lightOverlay) { ui.lightOverlay = !ui.lightOverlay } else null,
            DropdownItem("Gradient guidance", ui.gradientOverlay) { ui.gradientOverlay = !ui.gradientOverlay; if (ui.gradientOverlay) chooseSheet() },
            DropdownItem("Candidate difference", ui.differenceOverlay) { ui.differenceOverlay = !ui.differenceOverlay },
            DropdownItem("Assess all sheets", ui.assessAllSheets) { ui.assessAllSheets = !ui.assessAllSheets },
        ), keepOpen = true)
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
        Diagnostics(state, ui)
    }
}

private fun ticked(marks: List<Boolean>): String = marks.count { it }.let { if (it == 0) "None" else "$it on" }

/** The views that show depth, listed apart so that no list outgrows the screen. */
private val DEPTH_FAMILY = listOf(WorkspaceView.DEPTH, WorkspaceView.FALSE_COLOUR, WorkspaceView.SHADED,
    WorkspaceView.ORBIT, WorkspaceView.OCCLUSION)

private fun viewName(view: WorkspaceView) = if (view == WorkspaceView.PREVIEW) "Stencil" else view.label

/** What is looked at: the picture and its stages, the depth views, and the fine paint references. */
@Composable
private fun ViewDropdown(state: StencilState, ui: StudioUi, artwork: Boolean, chooseSheet: () -> Unit) {
    fun item(view: WorkspaceView) = DropdownItem(view.label, ui.view == view) {
        ui.selectView(view)
        if (view.usesSheet) chooseSheet()
    }
    val split = artwork && ui.wipe > 0f && ui.wipe < 1f
    val value = when {
        artwork && ui.wipe >= 1f -> "Original"
        split -> "Split"
        artwork -> "Stencil"
        else -> ui.view.label
    }
    Dropdown("View", value, listOf(
        DropdownItem("Stencil", artwork && ui.wipe <= 0f) { ui.showCompleteArtwork() },
        DropdownItem("Original", artwork && ui.wipe >= 1f) { ui.selectView(WorkspaceView.PREVIEW, 1f) },
        DropdownItem("Split", split) { ui.selectView(WorkspaceView.PREVIEW, .5f) },
    ) + listOf(WorkspaceView.PREPARED, WorkspaceView.MASKING, WorkspaceView.CUT_RISKS, WorkspaceView.PROGRESSION).map(::item))
    Dropdown("Depth view", if (ui.view in DEPTH_FAMILY) ui.view.label else "None", DEPTH_FAMILY.map(::item))
    if (state.progressive) Dropdown("Fine", if (ui.view.virtualEvidence) ui.view.label else "None",
        listOf(item(WorkspaceView.FINE_SOURCE), item(WorkspaceView.FINE_PREPARED)))
}

/** A second picture beside the first, and how the two are laid out. */
@Composable
private fun CompareDropdowns(state: StencilState, ui: StudioUi, chooseSheet: () -> Unit) {
    val others = WorkspaceView.entries.filter { it.frontal && it != ui.view && (!it.virtualEvidence || state.progressive) }
    fun item(view: WorkspaceView) = DropdownItem(viewName(view), ui.compareCombined && ui.comparisonView == view) {
        if (!ui.compareCombined) { ui.compareCombined = true; ui.wipe = .5f; ui.wipeComparison = false }
        ui.comparisonView = view
        if (view.usesSheet) chooseSheet()
    }
    fun value(family: List<WorkspaceView>) =
        if (ui.compareCombined && ui.comparisonView in family) viewName(ui.comparisonView) else "Nothing"
    val plain = others.filter { it !in DEPTH_FAMILY }
    val extra = others - plain.toSet()
    Dropdown("Compare", value(plain), listOf(
        DropdownItem("Nothing", !ui.compareCombined) { ui.compareCombined = false; ui.wipe = 0f; ui.wipeComparison = false },
    ) + plain.map(::item))
    Dropdown("Compare depth", value(extra), extra.map(::item))
    if (ui.compareCombined) Dropdown("Layout", if (ui.wipeComparison) "Wipe" else "Side by side", listOf(
        DropdownItem("Side by side", !ui.wipeComparison) { ui.wipeComparison = false; ui.wipe = .5f },
        DropdownItem("Wipe", ui.wipeComparison) { ui.wipeComparison = true; ui.wipe = .5f },
    ))
}

/** The strength of each mark that is on, and what the diagnostics have to say. */
@Composable
private fun Diagnostics(state: StencilState, ui: StudioUi) {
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

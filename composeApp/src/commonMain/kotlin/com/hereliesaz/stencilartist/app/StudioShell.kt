package com.hereliesaz.stencilartist.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.conveyance.ConveyWeight
import compose.conveyance.LocalConveyGrammar
import compose.conveyance.foundation.ConveyOutcome
import compose.conveyance.foundation.ConveyYield
import compose.conveyance.foundation.conveyYield
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * The studio: the stencil fills the screen. "1" (bottom left) shows the original; the dabs (bottom right) are the
 * layers. Holding the picture, or Menu, opens the ring; an entry opens its controls beside the picture, and until
 * one is open a drag on the picture only moves it. The likeliest next move is the screen's Hero,
 * above the dabs and in the ring.
 */

/** Opens [item], remembering it so the next prediction moves on. */
internal fun StudioUi.choose(item: RingItem, onProjects: () -> Unit, onHelp: () -> Unit, onAbout: () -> Unit) {
    visited = visited + item
    when (item) {
        RingItem.LOOK -> { stopTrying(); showOpen = true; panelOpen = true }
        RingItem.TAKE -> exportOpen = true
        RingItem.KEEP -> onProjects()
        RingItem.HELP -> onHelp()
        RingItem.ABOUT -> onAbout()
        else -> openTool(item.tool!!)
    }
}

/** Puts the picture back to nothing but the picture. */
internal fun StudioUi.closePanel() {
    stopTrying()
    editingLayer = null
    showOpen = false
    cropping = false
    protecting = false
    depthEditing = false
    cutBrushOpen = null
    panelOpen = false
}

@Composable
internal fun Studio(
    state: StencilState,
    ui: StudioUi,
    history: EditHistory<StencilSnapshot>,
    wide: Boolean,
    onProjects: () -> Unit,
    onAbout: () -> Unit,
    onHelp: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
) {
    // Where the ring is open, in the picture's pixels; Offset.Unspecified is its middle.
    var ring by remember { mutableStateOf<Offset?>(null) }
    val hasStencil = state.separation != null
    val next = predictNext(hasStencil, state.shownSheet != null, ui.visited)
    // The prediction is the screen's one Hero, so it stands down whenever something else is over the picture.
    val offer = next.takeIf { ring == null && !ui.panelOpen && !ui.exportOpen && !ui.aboutOpen }
    val choose: (RingItem) -> Unit = { ring = null; ui.choose(it, onProjects, onHelp, onAbout) }
    val open by rememberUpdatedState(ui.panelOpen)

    @Composable fun Picture(modifier: Modifier) {
        Box(
            modifier.pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    // With controls open the picture belongs to them: no ring over a brush stroke.
                    if (open) return@awaitEachGesture
                    // A hold is one finger, still, for the long-press time; anything else is the canvas's.
                    val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        while (true) {
                            val changes = awaitPointerEvent(PointerEventPass.Initial).changes
                            if (changes.size > 1 || changes.any { !it.pressed || (it.position - down.position).getDistance() > viewConfiguration.touchSlop }) break
                        }
                        true
                    }
                    if (ended == null) ring = down.position
                }
            },
        ) { CanvasHost(state, ui, zoomControls = wide, Modifier.fillMaxSize()) }
    }

    @Composable fun Panel(modifier: Modifier) {
        Column(modifier.background(MaterialTheme.colorScheme.surface)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = Space.s), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (ui.showOpen) "Look" else if (ui.tryingLayer != null) "Paint" else RingItem.entries.first { it.tool == ui.tool }.label,
                    Modifier.weight(1f).padding(start = Space.s), style = MaterialTheme.typography.labelLarge,
                )
                TextAction(onClick = ui::closePanel, modifier = Modifier.touchTarget()) { Text("Done") }
            }
            BottomSheet(state, ui, Modifier.weight(1f, fill = false).fillMaxWidth())
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val panelMax = maxHeight * .46f
        Column(Modifier.fillMaxSize()) {
            TopEdge(state, history, onMenu = { ring = Offset.Unspecified }, onUndo, onRedo)
            if (wide) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        Picture(Modifier.weight(1f).fillMaxWidth())
                        BottomEdge(state, ui, offer, choose)
                    }
                    if (ui.panelOpen) Panel(Modifier.width(360.dp).fillMaxHeight())
                }
            } else {
                Picture(Modifier.weight(1f).fillMaxWidth())
                BottomEdge(state, ui, offer, choose)
                if (ui.panelOpen) Panel(Modifier.fillMaxWidth().heightIn(max = panelMax))
            }
        }
        ring?.let { at ->
            PlatformBackHandler { ring = null }
            Ring(at, applicable(hasStencil), next, choose) { ring = null }
        }
    }
}

/** Menu, whether the work is kept, and history: the only things above the picture. */
@Composable
private fun TopEdge(
    state: StencilState, history: EditHistory<StencilSnapshot>, onMenu: () -> Unit, onUndo: () -> Unit, onRedo: () -> Unit,
) {
    val warning = state.workspaceWarning
    val saved = when {
        warning != null -> "Not saved"
        state.workspaceSaved -> "Saved"
        else -> "Saving…"
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = Space.s, vertical = Space.xs), verticalAlignment = Alignment.CenterVertically) {
        TextAction(onClick = onMenu, modifier = Modifier.touchTarget()) { Text("Menu") }
        Spacer(Modifier.weight(1f))
        Text(
            saved, Modifier.padding(end = Space.s).semantics { contentDescription = saved },
            style = MaterialTheme.typography.labelSmall, maxLines = 1,
            color = if (warning == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
        )
        if (history.canUndo) HistoryButton("Undo", mirrored = false, onClick = onUndo)
        if (history.canRedo) HistoryButton("Redo", mirrored = true, onClick = onRedo)
    }
}

/** The predicted move, then "1" and the layer dabs. */
@Composable
private fun BottomEdge(state: StencilState, ui: StudioUi, next: RingItem?, choose: (RingItem) -> Unit) {
    // With spray cans the layers are the ones the cans made, not the palette slots of the free colours.
    val sheets = swatchSheets(state.separation?.sheets?.takeIf { state.snapped || state.hasKeptColours },
        state.provisionalColours.takeIf { state.separation == null }.orEmpty(), state.editablePalette)
    val original = ui.view == WorkspaceView.PREVIEW && ui.wipe >= 1f && !ui.compareCombined
    val alone = state.shownSheet.takeIf { ui.view.usesSheet }
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.s, vertical = Space.xs)) {
        if (next != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            ConveyAction(
                onClick = { choose(next) }, weight = ConveyWeight.Hero, contentDescription = "Next: ${next.label}",
                purpose = next.purpose, produces = ConveyOutcome.StateChange("the likeliest next step opens"),
            ) { Text("${next.label} →") }
        }
        // The dabs do the waiting: they fill while the layers are remade.
        Row(
            Modifier.fillMaxWidth().conveyYield(
                if (state.updating) ConveyYield.Determinate(state.processingProgress) else ConveyYield.Idle,
                fillColor = MaterialTheme.colorScheme.primary.copy(alpha = .12f),
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ConveyAction(
                onClick = { if (original) ui.showCompleteArtwork() else ui.selectView(WorkspaceView.PREVIEW, 1f) },
                bordered = false, contentDescription = if (original) "Back to stencil" else "Original",
            ) {
                Text("1", fontSize = 28.sp, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic,
                    color = if (original) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            }
            Spacer(Modifier.width(Space.s))
            LayerSwatches(
                state, sheets, alone, {}, Modifier.weight(1f), size = TOUCH_MIN_DP.dp, reorderable = !state.snapped,
                onTap = { ui.tapSheet(state, it) }, locked = state.lockedSheets, onHold = { ui.tryColour(it) },
                shape = CircleShape,
            )
            // Only something to return from once a layer is alone on screen.
            if (alone != null) Choice("All", false) { ui.tapSheet(state, null) }
        }
    }
}

/**
 * The ring, around where the picture was held. Each entry keeps its own place; [items] leaves out what does not
 * apply. [next] is the Hero. A tap anywhere else closes it.
 */
@Composable
private fun Ring(at: Offset, items: List<RingItem>, next: RingItem, choose: (RingItem) -> Unit, close: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val spread by animateFloatAsState(if (shown) 1f else 0f, LocalConveyGrammar.current["reveal"], label = "ring")
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(scheme.scrim.copy(alpha = .55f))
                .clickable(role = Role.Button, onClickLabel = "Close menu", onClick = close)
                .semantics { contentDescription = "Close menu" },
        )
        val density = LocalDensity.current
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val itemW = with(density) { RING_ITEM_WIDTH.toPx() }
        val itemH = with(density) { TOUCH_MIN_DP.dp.toPx() }
        // As wide as the screen allows, and never so near an edge that an entry leaves it.
        val rx = min(with(density) { RING_RADIUS.toPx() }, (width - itemW) / 2f)
        // Taller than wide, so neighbours near the top and bottom clear each other.
        val ry = min(with(density) { RING_RADIUS.toPx() } * 2f, (height - itemH) / 2f)
        val centre = if (at == Offset.Unspecified) Offset(width / 2f, height / 2f) else at
        val cx = centre.x.coerceIn(rx + itemW / 2f, (width - rx - itemW / 2f).coerceAtLeast(rx + itemW / 2f))
        val cy = centre.y.coerceIn(ry + itemH / 2f, (height - ry - itemH / 2f).coerceAtLeast(ry + itemH / 2f))
        for (item in items) {
            val angle = -PI / 2 + item.ordinal * 2 * PI / RingItem.entries.size
            val place = Modifier.offset {
                IntOffset((cx + cos(angle).toFloat() * rx * spread - itemW / 2f).roundToInt(),
                    (cy + sin(angle).toFloat() * ry * spread - itemH / 2f).roundToInt())
            }.width(RING_ITEM_WIDTH)
            if (item == next) ConveyAction(
                onClick = { choose(item) }, modifier = place, weight = ConveyWeight.Hero, purpose = item.purpose, fillWidth = true,
                produces = ConveyOutcome.StateChange("the likeliest next step opens"),
            ) { Text(item.label, maxLines = 1) }
            else ConveyAction(onClick = { choose(item) }, modifier = place.clip(CircleShape).background(scheme.surfaceVariant), fillWidth = true, bordered = false) {
                Text(item.label, maxLines = 1, color = scheme.onSurface)
            }
        }
    }
    HeroAudit("Ring")
}

private val RING_RADIUS = 132.dp
private val RING_ITEM_WIDTH = 104.dp

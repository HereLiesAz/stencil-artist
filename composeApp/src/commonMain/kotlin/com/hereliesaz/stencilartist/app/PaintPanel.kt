@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.zIndex
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import kotlin.math.abs
import kotlinx.coroutines.launch
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import compose.conveyance.foundation.ConveyChip
import compose.conveyance.foundation.ConveyListItem
import compose.conveyance.foundation.ConveyReversal
import compose.conveyance.foundation.ConveyReversalState
import androidx.compose.runtime.key
import com.hereliesaz.stencilartist.core.PaletteColor
import com.hereliesaz.stencilartist.core.Sheet
import com.hereliesaz.stencilartist.core.paint.Can
import com.hereliesaz.stencilartist.core.paint.CanFilter
import com.hereliesaz.stencilartist.core.paint.HexSource
import com.hereliesaz.stencilartist.core.paint.MatchQuality
import com.hereliesaz.stencilartist.core.paint.PaintMode
import com.hereliesaz.stencilartist.core.paint.PaintPlan
import com.hereliesaz.stencilartist.core.paint.ShoppingList
import com.hereliesaz.stencilartist.core.paint.displayName

/**
 * Paint, as one flow: the layer colours are always shown and a tap edits one (or picks it from the picture);
 * "Match spray cans" swaps them for real cans, and "Only cans I have" narrows that to the person's own.
 * [editing] is the layer whose colour is open for editing, hoisted so a tap on the canvas can fill it.
 */
@Composable
internal fun PaintSection(
    state: StencilState,
    editing: Int?,
    onEditing: (Int?) -> Unit,
    onDraftColor: ((Int, Int?) -> Unit)? = null,
) {
    val subdued = MaterialTheme.colorScheme.onSurfaceVariant
    Section("Paint") {
        if (state.mode == SeparationMode.COLOUR) {
            ToggleRow("Match spray cans", state.snapped) {
                onEditing(null)
                state.selectPaintMode(if (it) PaintMode.PICK_FOR_ME else PaintMode.FREE)
            }
            if (state.snapped) ToggleRow("Only cans I have", state.paintMode == PaintMode.MY_CANS) {
                state.selectPaintMode(if (it) PaintMode.MY_CANS else PaintMode.PICK_FOR_ME)
            }
        }
        if (!state.snapped) {
            FreePaletteEditor(state, editingLayer = editing, onEditing = onEditing, onDraftColor = onDraftColor)
            return@Section
        }
        LaunchedEffect(state.paintMode) { state.ensureCatalogue() }
        val catalogue = state.catalogue
        if (catalogue == null) {
            Text(
                if (state.catalogueLoading) "Loading the paint catalogue…" else state.catalogueError ?: "The paint catalogue isn't loaded.",
                style = MaterialTheme.typography.bodySmall, color = subdued,
            )
            if (!state.catalogueLoading) SecondaryAction(onClick = state::ensureCatalogue, modifier = Modifier.fillMaxWidth().touchTarget()) { Text("Try again") }
            return@Section
        }
        when (state.paintMode) {
            PaintMode.PICK_FOR_ME -> PickForMe(state)
            else -> MyCans(state)
        }
        Text(
            "Can colours are approximate. Sampled and entered colours are not measured.",
            style = MaterialTheme.typography.bodySmall, color = subdued,
        )
    }
}

/**
 * Edits requested palette slots in either separator, without modifying can-based paint selection.
 * In setup this is an input palette. With [existing], edit only the completed cut sheets.
 *
 * Only one layer is edited at a time. The local hex/RGB draft is applied on demand rather than on
 * every slider tick: an early colour change regenerates and may reorder the sheets; a late edit
 * changes only the captured separation. All exporters consume the completed separation.
 * An additional catalogue browser lets the user select a real can's recorded colour, with the
 * same can-top grid and full-can carousel as My cans. Entries without resolved RGB are hidden.
 * Custom hex/RGB editing remains available. A palette can be restored to the image-derived colours
 * without changing the requested sheet count.
 */
@Composable
internal fun FreePaletteEditor(
    state: StencilState,
    existing: Boolean = false,
    editingLayer: Int? = null,
    onEditing: ((Int?) -> Unit)? = null,
    onDraftColor: ((Int, Int?) -> Unit)? = null,
) {
    val snapshot = if (existing) state.separation ?: return else null
    val sheets = snapshot?.sheets ?: state.separation?.sheets ?: state.editablePalette.map(::Sheet)
    fun applyColor(index: Int, color: Int): Boolean {
        if (snapshot != null) return state.recolorSheet(snapshot, index, color)
        state.setSheetColor(index, color)
        return true
    }
    val scheme = MaterialTheme.colorScheme
    // Hoisted when the caller wants canvas taps to fill the open layer; local otherwise.
    var localEditing by remember(state.mode, snapshot) { mutableStateOf<Int?>(null) }
    val editing = if (onEditing != null) editingLayer else localEditing
    fun edit(layer: Int?) { if (onEditing != null) onEditing(layer) else localEditing = layer }

    if (existing) Hint("Cuts and paint order stay the same. Remaking the stencil clears these colours.")
    else Hint("Tap a colour to change it. While one is open, tap the picture to pick from it.")
    // With the layer hoisted the colours sit beside the menu; otherwise they are here.
    // On a finished stencil the colours only repaint: moving or removing one would cut every sheet again.
    if (onEditing == null) LayerSwatches(state, sheets, editing, ::edit, reorderable = !existing)

    // Editing a colour locks the palette; this is the one way back to the image's own colours.
    val custom = state.customPalette != null || state.hasKeptColours
    if (!existing && custom) SecondaryAction(onClick = {
        edit(null)
        state.useCustomPalette(false)
    }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
        Text("Use automatic colours")
    }

    val index = editing
    if (index != null && index in sheets.indices) {
        val current = sheets[index].color
        var hexText by remember(index, current) { mutableStateOf(PaletteColor.hex(current)) }
        var carouselPreview by remember(index, current) { mutableStateOf<Int?>(null) }
        val candidate = PaletteColor.parseHex(hexText)
        val duplicate = !existing && candidate != null && sheets.indices.any {
            it != index && (sheets[it].color and 0xFFFFFF) == (candidate and 0xFFFFFF)
        }
        val draft = candidate ?: current
        val previewColor = carouselPreview?.takeIf { rgb ->
            existing || sheets.indices.none { it != index && (sheets[it].color and 0xFFFFFF) == (rgb and 0xFFFFFF) }
        } ?: candidate?.takeIf { !duplicate }
        LaunchedEffect(index, previewColor, current) {
            val next = previewColor?.takeIf { (it and 0xFFFFFF) != (current and 0xFFFFFF) }
            onDraftColor?.invoke(index, next)
        }
        DisposableEffect(index) {
            onDispose { onDraftColor?.invoke(index, null) }
        }
        Column(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                .border(1.dp, scheme.outline, MaterialTheme.shapes.medium).padding(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            ColourChoices(
                state, state.pictureColours, current, hexText, { hexText = it },
                taken = { rgb -> !existing && sheets.indices.any { it != index && (sheets[it].color and 0xFFFFFF) == (rgb and 0xFFFFFF) } },
                onPreview = { carouselPreview = it },
                onPick = { rgb -> applyColor(index, rgb).also { if (it) edit(null) } },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                SecondaryAction(onClick = { edit(null) }, modifier = Modifier.weight(1f).touchTarget()) { Text("Cancel") }
                SecondaryAction(
                    onClick = {
                        if (candidate != null && applyColor(index, candidate)) edit(null)
                    },
                    enabled = candidate != null && !duplicate && (candidate != current || (!existing && !custom)) && !state.busy,
                    modifier = Modifier.weight(1f).touchTarget(),
                ) { Text("Apply colour") }
            }
        }
    }
}

/**
 * Every way there is to choose a paint: the picture's own colours, spray can colours, or a custom one. The same
 * at project creation and on a layer. [hexText] is the custom colour being typed; [onPick] takes a chosen one.
 */
@Composable
internal fun ColourChoices(
    state: StencilState,
    fromPicture: List<Int>,
    current: Int,
    hexText: String,
    onHex: (String) -> Unit,
    taken: (Int) -> Boolean,
    onPreview: (Int?) -> Unit,
    onPick: (Int) -> Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val candidate = PaletteColor.parseHex(hexText)
    val duplicate = candidate != null && taken(candidate)
    val draft = candidate ?: current
    Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
            if (fromPicture.isNotEmpty()) {
                Label("From the picture")
                ColourChips(fromPicture, selected = current) { rgb -> onPick(rgb) }
            }
            Label("Spray can colours")
            if (state.catalogue != null) {
                CanBrowser(
                    state = state,
                    selectedColour = current,
                    requireColour = true,
                    applyOnTap = true,
                    assignLabel = "Use this can's colour",
                    onPreviewCan = { can -> onPreview(can?.rgb) },
                    onPick = { can ->
                        val rgb = can.rgb
                        when {
                            rgb == null -> false
                            taken(rgb) -> {
                                state.fail("Another layer already has that colour.")
                                false
                            }
                            else -> onPick(rgb)
                        }
                    },
                )
            } else {
                Text(
                    if (state.catalogueLoading) "Loading spray can colours…"
                    else state.catalogueError ?: "Spray can catalogue unavailable.",
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                )
                if (!state.catalogueLoading) {
                    SecondaryAction(onClick = state::ensureCatalogue, modifier = Modifier.fillMaxWidth().touchTarget()) { Text("Try again") }
                }
            }
            Label("Custom colour")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                Swatch(draft, 52.dp)
                BasicTextField(
                    value = hexText,
                    onValueChange = onHex,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    textStyle = TextStyle(color = scheme.onSurface, fontSize = 14.sp),
                    cursorBrush = SolidColor(scheme.primary),
                    modifier = Modifier.weight(1f).fieldBox("Hex colour, six digits"),
                    decorationBox = { inner ->
                        Box(Modifier.padding(horizontal = Space.m), contentAlignment = Alignment.CenterStart) { inner() }
                    },
                )
            }
            if (candidate == null) {
                Text("Enter a six-digit hex colour, such as #1A2B3C.",
                    style = MaterialTheme.typography.bodySmall, color = scheme.error)
            } else if (duplicate) {
                Text("Another layer already uses this colour.",
                    style = MaterialTheme.typography.bodySmall, color = scheme.error)
            }
            for ((label, shift) in listOf("Red" to 16, "Green" to 8, "Blue" to 0)) {
                val value = (draft shr shift) and 0xFF
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    fun nudge(d: Int) { onHex(PaletteColor.hex(PaletteColor.withChannel(draft, shift, (value + d).coerceIn(0, 255)))) }
                    ArrowButton("\u2212", "$label channel decrease", enabled = value > 0) { nudge(-1) }
                    NumberSlider("$label channel", value.toFloat(), 0f..255f, 0, Modifier.weight(1f)) {
                        onHex(PaletteColor.hex(PaletteColor.withChannel(draft, shift, it.roundToInt())))
                    }
                    ArrowButton("+", "$label channel increase", enabled = value < 255) { nudge(1) }
                }
            }
    }
}

@Composable
private fun PickForMe(state: StencilState) {
    val catalogue = state.catalogue ?: return
    val subdued = MaterialTheme.colorScheme.onSurfaceVariant
    Label("Layers")
    Stepper(value = state.pickCount, range = 1..state.pickMax, label = "layers", onChange = state::choosePickCount)
    Text(
        "Up to ${state.pickMax}, the number of distinct colours in the allowed cans.",
        style = MaterialTheme.typography.bodySmall, color = subdued,
    )
    Label("Brands")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
        PaintChip("All", selected = state.allowed.isEmpty()) { state.allowAll() }
        for (brand in catalogue.brands) {
            PaintChip(brand, selected = CanFilter.brandActive(state.allowed, brand)) { state.toggleBrand(brand) }
        }
    }
    for (brand in catalogue.brands) {
        if (!CanFilter.brandActive(state.allowed, brand)) continue
        val lines = catalogue.lines(brand)
        if (lines.size < 2) continue
        Label("$brand lines")
        // Some brands have thirty lines: the chips scroll in a bounded box instead of pushing the panel away.
        Column(Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState())) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                for (line in lines) {
                    PaintChip(line, selected = CanFilter.lineActive(state.allowed, brand, line)) { state.toggleLine(brand, line) }
                }
            }
        }
    }
    val chosen = state.paintLayers
    if (state.busy && chosen.isEmpty()) {
        Text("Matching the image's colours to cans…", style = MaterialTheme.typography.bodySmall, color = subdued)
    } else if (chosen.isNotEmpty()) {
        Label("Chosen cans")
        val cans = chosen.map { it.layer.primary }.filter { it.rgb != null }
        var viewing by remember { mutableStateOf<Int?>(null) }
        val index = viewing
        if (index != null && index in cans.indices) {
            CanCarousel(state, cans, index, readOnly = true, onBack = { viewing = null })
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                items(cans.size) { i -> CanTile(cans[i], selected = false, artIndex = i) { viewing = i } }
            }
        }
        Text(
            "${state.layersUsed} layer${if (state.layersUsed == 1) "" else "s"}: " +
                chosen.joinToString(", ") { it.layer.primary.name },
            style = MaterialTheme.typography.bodySmall, color = subdued,
        )
    }
}

@Composable
private fun MyCans(state: StencilState) {
    val subdued = MaterialTheme.colorScheme.onSurfaceVariant
    var open by remember { mutableStateOf(false) }
    val chosen = state.selected.filter { it.rgb != null }
    val layers = chosen.map { it.rgb }.distinct().size
    SecondaryAction(onClick = { open = !open }, modifier = Modifier.fillMaxWidth().touchTarget()) {
        Text(if (open) "Close can picker" else "Choose cans")
    }
    if (open) CanPicker(state)
    if (chosen.isEmpty()) {
        Text("Choose at least one can.", style = MaterialTheme.typography.bodySmall, color = subdued)
    } else {
        Text(
            "${chosen.size} can${if (chosen.size == 1) "" else "s"} chosen: $layers layer${if (layers == 1) "" else "s"}.",
            style = MaterialTheme.typography.bodySmall, color = subdued,
        )
        for (note in PaintPlan.sharedColourNotes(chosen)) Text(note, style = MaterialTheme.typography.bodySmall)
    }
}

/** How far, in pixels, a mouse drag must travel to turn a carousel page. */
private const val SWIPE_PX = 40f

/** A set of cans being looked through in the carousel, from [start]. */
private class Browsing(val cans: List<Can>, val start: Int)

/**
 * My cans adds the scanner and selected-can strip to the same can browser used by Free Colour.
 * Scanning never changes a free-colour palette or its selected sheet.
 */
@Composable
private fun CanPicker(state: StencilState) {
    val scheme = MaterialTheme.colorScheme
    val chosen = state.selected.filter { it.rgb != null }
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .border(1.dp, scheme.outline, MaterialTheme.shapes.medium).padding(Space.m),
        verticalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        ScannerPanel(onGtin = state::addCanByBarcode, onClose = {}, resultNote = state.barcodeNote)
        val unknown = state.unknownBarcode
        unknown?.let { gtin ->
            Text(
                "Barcode $gtin isn't known. Find its can below to remember it.",
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
            )
        }
        CanBrowser(
            state = state,
            onPick = unknown?.let { gtin ->
                { can: Can -> state.learnBarcode(gtin, can); true }
            },
            assignLabel = "Remember barcode for this can",
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("Selected (${chosen.size})")
            Spacer(Modifier.weight(1f))
            if (chosen.isNotEmpty()) Text(
                "Clear all", style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.touchTarget().clickable(role = Role.Button) { state.clearCans() }.padding(horizontal = Space.s, vertical = Space.m),
            )
        }
        if (chosen.isEmpty()) {
            Text("Nothing selected.", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                items(chosen.size, key = { chosen[it].canKey }) { i -> SelectedTop(chosen[i]) { state.removeCan(chosen[i]) } }
            }
        }
    }
}

/**
 * Shared catalogue browser: a top-view grid, search and brand filters, and a full-can carousel.
 * The grid lazily scrolls through every catalogue entry in a fixed-height viewport, so several
 * thousand cans are navigable without inflating the outer controls panel or rendering them all.
 * Opening any can navigates over the complete filtered results, including currently unseen rows.
 *
 * [onPick] applies a can colour to a Free sheet or learns a barcode; null means My cans'
 * usual selection toggle. Unresolved colours are omitted from both rack and carousel;
 * [requireColour] remains for call-site compatibility but no longer affects visibility.
 */
@Composable
private fun CanBrowser(
    state: StencilState,
    onPick: ((Can) -> Boolean)? = null,
    assignLabel: String = "Select can",
    requireColour: Boolean = false,
    selectedColour: Int? = null,
    applyOnTap: Boolean = false,
    onPreviewCan: ((Can?) -> Unit)? = null,
) {
    val catalogue = state.catalogue ?: return
    val scheme = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf<String?>(null) }
    val gridState = rememberLazyGridState()
    var browsing by remember { mutableStateOf<Browsing?>(null) }
    LaunchedEffect(query, brand) { gridState.scrollToItem(0) }
    val open = browsing

    if (open != null) {
        // Catalogue colours can be edited while the carousel is open. Refresh each visible
        // can from its stable key, otherwise a saved colour leaves its action disabled until Back.
        val currentCans = remember(open, catalogue) {
            open.cans.mapNotNull { can ->
                (catalogue.byKey(can.canKey) ?: can).takeIf { it.rgb != null }
            }
        }
        val firstKey = open.cans.getOrNull(open.start)?.canKey
        val firstIndex = currentCans.indexOfFirst { it.canKey == firstKey }
            .takeIf { it >= 0 } ?: open.start.coerceAtMost((currentCans.size - 1).coerceAtLeast(0))
        if (currentCans.isEmpty()) {
            LaunchedEffect(catalogue) { browsing = null }
        } else CanCarousel(
            state, currentCans, firstIndex, readOnly = false, onBack = { browsing = null },
            onAssign = onPick?.let { pick ->
                { can: Can -> if (pick(can)) browsing = null }
            },
            assignLabel = assignLabel,
            requireColour = requireColour,
            onPreviewCan = onPreviewCan,
        )
    } else {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            SmallChoice("All brands", selected = brand == null) { brand = null }
            for (b in catalogue.brands.filter { name -> catalogue.cans(name).any { it.rgb != null } }) {
                SmallChoice(b, selected = brand == b) { brand = b }
            }
        }
        val results = remember(query, brand, catalogue) {
            val b = brand
            when {
                query.isNotBlank() -> catalogue.search(
                    query, catalogue.cans.size, if (b == null) emptySet() else setOf(b),
                )
                b != null -> catalogue.cans(b)
                else -> catalogue.cans
            }.filter { it.rgb != null }
        }
        if (results.isEmpty()) {
            Text("No can matches.", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        } else {
            Text(
                "${results.size} cans",
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
            )
            // The grid scrolls sideways, so the vertically scrollable control panel never nests a second
            // vertical scroller. The fixed height keeps it lazy.
            LazyHorizontalGrid(
                rows = GridCells.Adaptive(minSize = 60.dp),
                modifier = Modifier.fillMaxWidth().height(320.dp).background(Color.White),
                state = gridState,
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                items(results.size) { i ->
                    val can = results[i]
                    CanTile(
                        can,
                        selected = if (onPick == null) can in state.selected
                            else selectedColour != null && can.rgb == selectedColour,
                        artIndex = i,
                        onOpen = { browsing = Browsing(results, i) },
                        onTap = if (applyOnTap && onPick != null) ({ onPick(can) }) else null,
                    )
                }
            }
            Text(
                if (applyOnTap) "Tap a can to use its colour for the selected layer. Press and hold for details."
                else "Tap a can to see it whole.",
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
            )
        }
        SearchField(query, onChange = { query = it })
    }
}

/** One can top in the grid: only cans with a known colour reach this composable. */
@Composable
private fun CanTile(can: Can, selected: Boolean, artIndex: Int = 0, onTap: (() -> Unit)? = null, onOpen: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Column(
        Modifier.width(56.dp).heightIn(min = 48.dp).clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                role = Role.Button, onClick = onTap ?: onOpen,
                onClickLabel = if (onTap != null) "Use this colour" else "Open details", onLongClickLabel = "Show details",
                onLongClick = { menu = true },
            )
            .semantics { contentDescription = can.displayName + (if (selected) ", selected" else "") },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CanTop(can.rgb, selected, can.hexSource == HexSource.SAMPLED, 56.dp, artIndex = artIndex)
        CanMenu(can, menu, { menu = false }, "Open details", onOpen)
    }
}

/** Long-press details for a can: name, colour and one 48dp action. */
@Composable
private fun CanMenu(can: Can, expanded: Boolean, onDismiss: () -> Unit, actionLabel: String, action: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        Text(can.displayName + (can.rgb?.let { " · " + PaletteColor.hex(it) } ?: ""),
            style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = Space.l, vertical = Space.s))
        DropdownMenuItem(text = { Text(actionLabel) }, modifier = Modifier.touchTarget(),
            onClick = { onDismiss(); action() })
    }
}

/**
 * A selected can as a small top. Removing it (tap or long-press menu) collapses it in place to an
 * "Undo" residue for a few seconds; only when that window elapses is [onRemove] called.
 */
@Composable
private fun SelectedTop(can: Can, onRemove: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    val reversal = remember { ConveyReversalState(listOf(can)) }
    val commit by androidx.compose.runtime.rememberUpdatedState(onRemove)
    LaunchedEffect(reversal.items) { if (reversal.items.isEmpty()) commit() }
    // Leaving the picker or the stage mid-window must not lose the removal the person asked for.
    DisposableEffect(Unit) { onDispose { if (reversal.pending != null) { reversal.commit(); commit() } } }
    ConveyReversal(
        item = can, state = reversal, residueHeight = 48.dp,
        modifier = Modifier.size(48.dp),
        residueContent = {
            Box(Modifier.size(48.dp).semantics { contentDescription = "Undo remove ${can.displayName}" }, contentAlignment = Alignment.Center) {
                Text("Undo", style = MaterialTheme.typography.labelSmall)
            }
        },
    ) {
        Box(
            Modifier.size(48.dp).clip(MaterialTheme.shapes.medium)
                .combinedClickable(
                    role = Role.Button, onClick = { reversal.destroy(can) },
                    onClickLabel = "Remove", onLongClickLabel = "Show details",
                    onLongClick = { menu = true },
                )
                .semantics { contentDescription = "Remove ${can.displayName}" },
        ) {
            CanTop(can.rgb, selected = false, sampled = can.hexSource == HexSource.SAMPLED, size = 48.dp)
            CanMenu(can, menu, { menu = false }, "Remove") { reversal.destroy(can) }
            Box(
                Modifier.align(Alignment.TopEnd).size(16.dp).clip(MaterialTheme.shapes.medium).background(scheme.background),
                contentAlignment = Alignment.Center,
            ) { Text("×", style = MaterialTheme.typography.labelSmall, color = scheme.onSurface) }
        }
    }
}

/**
 * The carousel: [cans] in pages about 70% of the panel wide, the page at [start] first, with the edge
 * of the previous and next pages showing at the sides as the cue to swipe. Each page is a whole can at
 * left and its maker, colour name, code, barcode and (where known) match quality at right, with a
 * Select toggle unless [readOnly]. Swipe by mouse drag or touch, or use the keyboard's left and right
 * arrows. Only the pages near the centre are composed and drawn.
 * [onAssign] replaces My cans' selection action with applying a can's colour to a free sheet
 * or teaching an unknown barcode. Entries without resolved RGB are omitted.
 * Both workflows share the same peeking carousel.
 */
@Composable
private fun CanCarousel(
    state: StencilState,
    cans: List<Can>,
    start: Int,
    readOnly: Boolean,
    onBack: () -> Unit,
    onAssign: ((Can) -> Unit)? = null,
    assignLabel: String = "Remember barcode for this can",
    requireColour: Boolean = false,
    onPreviewCan: ((Can?) -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val pager = rememberPagerState(initialPage = start.coerceIn(0, (cans.size - 1).coerceAtLeast(0))) { cans.size }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    fun go(delta: Int) {
        val target = (pager.currentPage + delta).coerceIn(0, cans.size - 1)
        scope.launch { pager.animateScrollToPage(target) }
    }
    val current = cans[pager.currentPage.coerceIn(0, cans.size - 1)]
    LaunchedEffect(current) { onPreviewCan?.invoke(current) }
    DisposableEffect(Unit) { onDispose { onPreviewCan?.invoke(null) } }
    Column(
        Modifier.focusRequester(focus).focusable().onKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) false
            else when (event.key) {
                Key.DirectionLeft -> { go(-1); true }
                Key.DirectionRight -> { go(1); true }
                else -> false
            }
        },
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("‹ Back", style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.touchTarget().clickable(role = Role.Button, onClick = onBack).padding(vertical = Space.m, horizontal = Space.s))
            Spacer(Modifier.weight(1f))
            Text("${pager.currentPage + 1} of ${cans.size}", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            // The pager follows touch by itself. A mouse drag does not move it in the browser, so a drag
            // that no child consumed turns the page by one: the same swipe, by mouse.
            BoxWithConstraints(Modifier.weight(1f).pointerInput(cans) {
                var travelled = 0f
                detectHorizontalDragGestures(
                    onDragStart = { travelled = 0f },
                    onDragEnd = { if (travelled < -SWIPE_PX) go(1) else if (travelled > SWIPE_PX) go(-1) },
                    onHorizontalDrag = { _, amount -> travelled += amount },
                )
            }) {
                // Pages are 70% of the pager; the padding on either side is what lets the neighbours peek.
                val page = maxWidth * 0.7f
                val pad = (maxWidth - page) / 2
                HorizontalPager(
                    state = pager,
                    contentPadding = PaddingValues(horizontal = pad),
                    pageSize = PageSize.Fixed(page),
                    pageSpacing = 4.dp,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxWidth().height(190.dp),
                ) { index ->
                    // Signed distance from the centre in pages: negative for pages to the left.
                    val signed = index - pager.currentPage - pager.currentPageOffsetFraction
                    val offset = abs(signed).coerceIn(0f, 1f)
                    CanPage(
                        cans[index], state, signed, page,
                        modifier = Modifier.graphicsLayer {
                            val scale = 1f - 0.12f * offset
                            scaleX = scale
                            scaleY = scale
                            alpha = 1f - 0.5f * offset
                        },
                    )
                }
            }
        }
        if (!readOnly) {
            // Previously entered colour values can be corrected or cleared. A cleared
            // value disappears from the rack and carousel on the next catalogue update.
            if (current.hexSource == HexSource.USER) {
                var hexDraft by remember(current.canKey, current.rgb) {
                    mutableStateOf(current.rgb?.let(PaletteColor::hex).orEmpty())
                }
                val candidate = PaletteColor.parseHex(hexDraft)
                Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    Text(
                        if (current.rgb == null) "Add your colour for this can"
                        else "Your colour for this can",
                        style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant,
                    )
                    val base = candidate ?: current.rgb ?: 0
                    for ((label, shift) in listOf("Red" to 16, "Green" to 8, "Blue" to 0)) {
                        NumberSlider("$label channel", ((base shr shift) and 0xFF).toFloat(), 0f..255f, 0) {
                            hexDraft = PaletteColor.hex(PaletteColor.withChannel(base, shift, it.roundToInt()))
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.s),
                    ) {
                        if (candidate != null) Swatch(candidate, 36.dp)
                        BasicTextField(
                            value = hexDraft,
                            onValueChange = { hexDraft = it },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                            textStyle = TextStyle(color = scheme.onSurface, fontSize = 14.sp),
                            cursorBrush = SolidColor(scheme.primary),
                            modifier = Modifier.weight(1f).fieldBox("Can colour hex"),
                            decorationBox = { inner ->
                                Box(Modifier.padding(horizontal = Space.m), contentAlignment = Alignment.CenterStart) {
                                    if (hexDraft.isEmpty()) Text("#RRGGBB", color = scheme.onSurfaceVariant)
                                    inner()
                                }
                            },
                        )
                        SecondaryAction(
                            onClick = { candidate?.let { state.saveCanColour(current, it) } },
                            enabled = candidate != null && candidate != current.rgb,
                            modifier = Modifier.touchTarget(),
                        ) { Text("Save") }
                    }
                    if (hexDraft.isNotEmpty() && candidate == null) {
                        Text("Use six RGB hex digits.", style = MaterialTheme.typography.bodySmall, color = scheme.error)
                    }
                    if (current.hexSource == HexSource.USER) {
                        SecondaryAction(onClick = { state.clearCanColour(current) }, modifier = Modifier.touchTarget()) { Text("Clear my colour") }
                    }
                    Text(
                        "Saved on this device only.",
                        style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                    )
                }
            }
            val isSelected = current in state.selected
            val selectable = current.rgb != null
            Box(
                Modifier.fillMaxWidth().height(48.dp).clip(MaterialTheme.shapes.small)
                    .background(if (isSelected && onAssign == null) scheme.primary else scheme.surfaceVariant)
                    .clickable(enabled = selectable, role = if (onAssign != null) Role.Button else Role.Checkbox) {
                        if (onAssign != null) onAssign(current) else state.toggleCan(current)
                    }
                    .semantics {
                        contentDescription = (if (onAssign != null) "$assignLabel: " else if (isSelected) "Remove " else "Select ") +
                            current.displayName
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    when {
                        onAssign != null -> assignLabel
                        isSelected -> "Selected"
                        else -> "Select"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected && onAssign == null) scheme.onPrimary
                        else if (selectable) scheme.onSurface else scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ArrowButton(glyph: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(scheme.surfaceVariant)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Text(glyph, style = MaterialTheme.typography.titleMedium, color = if (enabled) scheme.onSurface else scheme.outline) }
}

/**
 * One page of the carousel: the whole can, and what to know about it. [signed] is how far the page is
 * from the centre in pages (negative on the left). A page beside the centre keeps only its can, slid to
 * the edge that faces the centre, so what peeks out at either side is the edge of a can and not the tail
 * of a line of text.
 */
@Composable
private fun CanPage(can: Can, state: StencilState, signed: Float, pageWidth: Dp, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    // How near this can is to the colour it stands in for, where there is one (Pick for me); a can the user chose has no other colour to be near.
    val quality = state.paintLayers.firstOrNull { it.layer.primary == can && it.layer.target != it.layer.color }
        ?.let { it.layer.quality }
    val travel = pageWidth - 52.dp
    Box(modifier.fillMaxWidth().height(190.dp)) {
        val canImage = Modifier.align(Alignment.CenterStart).graphicsLayer {
            translationX = (-signed).coerceIn(0f, 1f) * travel.toPx()
        }
        if (can.brand == "MTN (Montana Colors)" && can.line == "94") {
            Mtn94Packshot(can.rgb, 44.dp, 120.dp, canImage)
        } else {
            CanSide(can.rgb, 44.dp, 120.dp, canImage)
        }
        Column(
            Modifier.align(Alignment.CenterStart).padding(start = 52.dp).graphicsLayer { alpha = (1f - 2f * abs(signed)).coerceIn(0f, 1f) },
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            Text(can.brand, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(can.line, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(can.name, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            can.code?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
            can.gtin?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant) }
            quality?.let {
                Text(
                    when (it) { MatchQuality.EXACT -> "Exact match"; MatchQuality.CLOSE -> "Close match"; MatchQuality.APPROXIMATE -> "Approximate match" },
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            when {
                can.hexSource == HexSource.USER -> Text("your colour · approximate", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                can.hexSource == HexSource.SAMPLED -> Text("colour sampled", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

/** A compact chip for filters inside the picker. */
@Composable
private fun SmallChoice(text: String, selected: Boolean, onClick: () -> Unit) = PaintChip(text, selected, onClick = onClick)

/** A selectable tag: one ConveyChip whose selection is a colour morph, on a 48dp touch target. */
@Composable
private fun PaintChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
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

/** The search box, in the same dark field as the number fields. */
@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column {
        Label("Search cans")
        BasicTextField(
            value = query,
            onValueChange = onChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            textStyle = TextStyle(color = scheme.onSurface, fontSize = 14.sp),
            cursorBrush = SolidColor(scheme.primary),
            modifier = Modifier.fieldBox("Search cans"),
            decorationBox = { inner ->
                Box(Modifier.padding(horizontal = Space.m), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text("Name, code or brand", color = scheme.onSurfaceVariant, fontSize = 14.sp)
                    inner()
                }
            },
        )
    }
}

/**
 * A colour square drawn from [rgb]. With no colour value it is empty and hatched, so it cannot be
 * mistaken for a colour.
 */
@Composable
private fun Swatch(rgb: Int?, size: Dp) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val base = Modifier.size(size).clip(shape)
    if (rgb != null) {
        Box(base.background(Color(rgb)).border(1.dp, scheme.outline, shape))
    } else {
        val line = scheme.outline
        Box(base.background(scheme.surfaceVariant).drawBehind {
            val step = 7.dp.toPx()
            var x = -this.size.height
            while (x < this.size.width) {
                drawLine(line, Offset(x, this.size.height), Offset(x + this.size.height, 0f), strokeWidth = 1.5.dp.toPx())
                x += step
            }
        }.border(1.dp, scheme.outline, shape))
    }
}

/**
 * "Paint list": every layer of the stencil as swatch, brand, name and code with how near its can is
 * to the colour it stands for, then a note for each layer the image does not need (with a way to
 * keep it).
 */
@Composable
internal fun PaintListSection(state: StencilState) {
    val layers = state.paintLayers
    if (layers.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val listed = PaintPlan.listed(layers, state.keptUnused)
    val items = ShoppingList.of(listed.map { it.layer })
    Section("Paint list") {
        Text(
            "${listed.size} layer${if (listed.size == 1) "" else "s"} used",
            style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
        )
        Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            for ((i, entry) in listed.withIndex()) {
                val item = items[i]
                ConveyListItem(
                    leading = { Swatch(entry.layer.color, 28.dp) },
                    title = {
                        Text("${entry.sheet + 1}  ${item.brand} · ${item.name}", style = MaterialTheme.typography.labelLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    subtitle = {
                        Text(
                            listOfNotNull(item.code, if (item.sampled) "sampled" else null,
                                if (item.userColour) "your colour" else null,
                                if (item.equivalents.isNotEmpty()) "+${item.equivalents.size} same colour" else null).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailing = {
                        Text(
                            when (item.quality) {
                                MatchQuality.EXACT -> "Exact"
                                MatchQuality.CLOSE -> "Close"
                                MatchQuality.APPROXIMATE -> "Approximate"
                            },
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                )
            }
        }
        for (entry in layers.filter { !it.used }) {
            val keptNow = (entry.layer.color and 0xFFFFFF) in state.keptUnused
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Text(
                    PaintPlan.unusedNote(entry) + if (keptNow) " (kept on the lists)." else ".",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f),
                )
                SmallChoice(if (keptNow) "Drop" else "Keep", selected = false) { state.keepUnused(entry.layer.color, !keptNow) }
            }
        }
    }
}

/**
 * The layer colours as a row of numbered swatches; tapping one opens it for editing (tap again to close).
 * Press and hold one: let go without moving to remove that layer, or drag sideways to move it in the paint
 * order. [size] is each swatch's side. The same two actions are offered to screen readers. Without
 * [reorderable] a swatch only opens. With [onHold], letting go without moving calls it instead of
 * removing the layer (the studio's top row opens [TryColourPanel], which offers removal).
 */
@Composable
internal fun LayerSwatches(
    state: StencilState,
    sheets: List<Sheet>,
    editing: Int?,
    onEdit: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 48.dp,
    reorderable: Boolean = true,
    onTap: ((Int) -> Unit)? = null,
    locked: Set<Int> = emptySet(),
    onHold: ((Int) -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val stride = with(androidx.compose.ui.platform.LocalDensity.current) { (size + Space.xs).toPx() }
    // The gesture below outlives recompositions, so it must read the count and size of now.
    val count by rememberUpdatedState(sheets.size)
    val step by rememberUpdatedState(stride)
    LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalAlignment = Alignment.CenterVertically) {
        items(sheets.size) { index ->
            val rgb = sheets[index].color
            val latestIndex by rememberUpdatedState(index)
            var dragX by remember { mutableStateOf(0f) }
            var lifted by remember { mutableStateOf(false) }
            fun remove() { onEdit(null); state.removeSheet(latestIndex) }
            val haptics by rememberUpdatedState(LocalHapticFeedback.current)
            Box(
                Modifier.size(size)
                    .graphicsLayer { translationX = dragX; if (lifted) { scaleX = 1.12f; scaleY = 1.12f } }
                    .zIndex(if (lifted) 1f else 0f)
                    .clip(MaterialTheme.shapes.small)
                    .border(if (editing == index) 3.dp else 1.dp,
                        if (editing == index) scheme.primary else scheme.outline, MaterialTheme.shapes.small)
                    .clickable(enabled = !state.busy, role = Role.Button) {
                        if (onTap != null) return@clickable onTap(index)
                        val next = if (editing == index) null else index
                        onEdit(next)
                        if (next != null) state.ensureCatalogue()
                    }
                    .pointerInput(reorderable, onHold != null) {
                        if (reorderable || onHold != null) awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            // A press that ends or moves before the hold is a tap or a scroll: not ours.
                            val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                            held.consume()
                            // Felt as well as seen: a long buzz for the hold, a short one as the layer moves.
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            lifted = true
                            var moved = false
                            var over = latestIndex
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) { change.consume(); break }
                                val delta = change.positionChange().x
                                if (delta != 0f && reorderable) {
                                    dragX += delta
                                    val slot = (latestIndex + (dragX / step).roundToInt()).coerceIn(0, count - 1)
                                    // As it sets off, and again at each new place it would drop into.
                                    if (!moved || slot != over) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    over = slot
                                    moved = true
                                    change.consume()
                                }
                            }
                            val target = (latestIndex + (dragX / step).roundToInt()).coerceIn(0, count - 1)
                            dragX = 0f
                            lifted = false
                            if (!moved) { if (onHold != null) onHold(latestIndex) else remove() }
                            else if (target != latestIndex) { onEdit(null); state.moveSheet(latestIndex, target) }
                        }
                    }
                    .semantics {
                        contentDescription = if (onTap == null) "${index + 1}, edit layer ${index + 1} colour ${PaletteColor.hex(rgb)}"
                            else "Sheet ${index + 1} of ${sheets.size}" + if (index in locked) ", locked" else ""
                        selected = editing == index
                        if (reorderable || onHold != null) customActions = buildList {
                            if (onHold != null) add(CustomAccessibilityAction("Try a colour on layer ${index + 1}") { onHold(index); true })
                            if (!reorderable) return@buildList
                            add(CustomAccessibilityAction("Remove layer ${index + 1}") { remove(); true })
                            if (index > 0) add(CustomAccessibilityAction("Move layer ${index + 1} earlier") { state.moveSheet(index, index - 1); true })
                            if (index < sheets.size - 1) add(CustomAccessibilityAction("Move layer ${index + 1} later") { state.moveSheet(index, index + 1); true })
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Swatch(rgb, size - 4.dp)
                Text("${index + 1}", style = MaterialTheme.typography.labelMedium,
                    color = if (Color(rgb).isLight()) Color.Black else Color.White)
                if (index in locked) Text("L", style = MaterialTheme.typography.labelSmall,
                    color = if (Color(rgb).isLight()) Color.Black else Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(end = 2.dp).clearAndSetSemantics {})
            }
        }
    }
}

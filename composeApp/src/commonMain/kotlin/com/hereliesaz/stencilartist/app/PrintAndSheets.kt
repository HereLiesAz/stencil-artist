package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import compose.conveyance.ConveyWeight
import compose.conveyance.LocalConveyGrammar
import compose.conveyance.foundation.ConveyChip
import compose.conveyance.foundation.ConveyOutcome
import compose.conveyance.foundation.ConveyYield
import compose.conveyance.foundation.conveyGateLocation
import compose.conveyance.foundation.conveyYield
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hereliesaz.stencilartist.core.Base
import com.hereliesaz.stencilartist.core.LightPointer
import com.hereliesaz.stencilartist.core.ViewTransform
import com.hereliesaz.stencilartist.core.LightingParams
import com.hereliesaz.stencilartist.core.DepthLighting
import com.hereliesaz.stencilartist.core.ImageAdjustments
import com.hereliesaz.stencilartist.core.RgbaImage
import com.hereliesaz.stencilartist.core.MaskCorrections
import com.hereliesaz.stencilartist.core.MaskPoint
import com.hereliesaz.stencilartist.core.MaskStroke
import com.hereliesaz.stencilartist.core.DepthBrush
import com.hereliesaz.stencilartist.core.DepthStroke
import com.hereliesaz.stencilartist.core.DepthEdits
import com.hereliesaz.stencilartist.core.ToneCurve
import com.hereliesaz.stencilartist.core.SceneLight
import com.hereliesaz.stencilartist.core.SceneLightKind
import com.hereliesaz.stencilartist.core.ColorOrder
import com.hereliesaz.stencilartist.core.export.Board
import com.hereliesaz.stencilartist.core.export.BoardGrid
import com.hereliesaz.stencilartist.core.export.GcodeOptions
import com.hereliesaz.stencilartist.core.export.MountOptions
import com.hereliesaz.stencilartist.core.export.Paper
import com.hereliesaz.stencilartist.core.export.PrintOptions
import com.hereliesaz.stencilartist.core.export.PrintPdf
import com.hereliesaz.stencilartist.core.export.PrintPlan
import com.hereliesaz.stencilartist.core.export.PrintSizing
import com.hereliesaz.stencilartist.core.export.TileSpec
import com.hereliesaz.stencilartist.core.export.Tiling
import com.hereliesaz.stencilartist.core.Sheet
import com.hereliesaz.stencilartist.core.Separation
import com.hereliesaz.stencilartist.core.CutInspection
import com.hereliesaz.stencilartist.core.StencilInspection
import com.hereliesaz.stencilartist.core.StrokeStyler
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel

/** The mats and papers a cutter file can be split across. */
internal val CUTTER_FITS = listOf(TileSpec.MAT_12X12, TileSpec.MAT_12X24, TileSpec.US_LETTER, TileSpec.A4, TileSpec.A3)

/** The one print PDF as a downloadable file: one sheet, or all of them. */
internal fun printPdfFile(stencil: Separation, options: PrintOptions, sheet: Int?): ExportFile {
    val bytes = PrintPdf.make(stencil, options, if (sheet == null) stencil.sheets.indices.toList() else listOf(sheet))
    val name = if (sheet == null) "stencil-print.pdf" else "stencil-print-sheet-${(sheet + 1).toString().padStart(2, '0')}.pdf"
    return ExportFile(name, "application/pdf", bytes)
}

/** What the Print PDF section has been set to: paper, orientation and, optionally, the boards to mount on. */
internal class PrintSettings {
    /** The paper preset, or null for Custom. */
    var paper by mutableStateOf<Paper?>(Paper.US_LETTER)
    var customWidthMm by mutableStateOf(200.0)
    var customHeightMm by mutableStateOf(300.0)
    var landscape by mutableStateOf(false)

    /** 0 is paper only, 1 is the poster board preset, 2 is a custom board. */
    var mountMode by mutableStateOf(0)
    var boardWidthIn by mutableStateOf(22.0)
    var boardHeightIn by mutableStateOf(28.0)
    var borderIn by mutableStateOf(MountOptions.DEFAULT_BORDER_MM / 25.4)

    val page: Paper get() = (paper ?: Paper.custom(customWidthMm, customHeightMm)).oriented(landscape)

    /** The mounting asked for, or the reason it cannot be (a board or border below the limits). */
    fun mount(): Result<MountOptions?> = runCatching {
        when (mountMode) {
            0 -> null
            1 -> MountOptions(Board.POSTER_22X28, borderIn * 25.4)
            else -> MountOptions(Board.custom(boardWidthIn * 25.4, boardHeightIn * 25.4), borderIn * 25.4)
        }
    }

    /** The print options at [widthMm], or the reason they cannot be. */
    fun options(widthMm: Double): Result<PrintOptions> = runCatching {
        PrintOptions(widthMm, paper ?: Paper.custom(customWidthMm, customHeightMm), landscape, mount().getOrThrow())
    }
}

/**
 * Everything about the print PDF in one section: paper, orientation, mounting on board, size by sheets or boards,
 * and the readout (from the same planning code the exporter uses). The export sheet's one Save button downloads it.
 */
@Composable
internal fun PrintSection(
    state: StencilState,
    settings: PrintSettings,
    widthMm: Double,
    onWidth: (Double) -> Unit,
    onDraft: (String, String) -> Unit,
    /** The one sheet being exported, or null for all of them: what the page count is for. */
    only: Int?,
) {
    val stencil = state.separation
    val options = settings.options(widthMm)
    val mountResult = settings.mount()
    val mount = mountResult.getOrNull()
    val page = settings.page
    val aspect = stencil?.let { it.height.toDouble() / it.width }
    val subdued = MaterialTheme.colorScheme.onSurfaceVariant
    Section("Paper") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            for (preset in Paper.PRESETS) Choice(preset.name, selected = settings.paper?.name == preset.name) { settings.paper = preset }
            Choice("Custom", selected = settings.paper == null) { settings.paper = null }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Choice("Portrait", selected = !settings.landscape, modifier = Modifier.weight(1f)) { settings.landscape = false }
            Choice("Landscape", selected = settings.landscape, modifier = Modifier.weight(1f)) { settings.landscape = true }
        }
        if (settings.paper == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                NumberField("Paper width (mm)", settings.customWidthMm, 1, { if (it > 0) settings.customWidthMm = it }, Modifier.weight(1f), onDraft = { onDraft("paperWidth", it) })
                NumberField("Paper height (mm)", settings.customHeightMm, 1, { if (it > 0) settings.customHeightMm = it }, Modifier.weight(1f), onDraft = { onDraft("paperHeight", it) })
            }
        }
        Hint(
            "Each page has a ${PrintPdf.MARGIN_MM.roundToInt()} mm margin. Lay each page over the one before, its edges on " +
                "the printed guide marks. Cut through the blank strip at each join.",
        )

        Label("Mount on")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Choice("Paper only", selected = settings.mountMode == 0) { settings.mountMode = 0 }
            Choice("Poster board 22 × 28 in", selected = settings.mountMode == 1) { settings.mountMode = 1 }
            Choice("Custom board", selected = settings.mountMode == 2) { settings.mountMode = 2 }
        }
        if (settings.mountMode == 2) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                NumberField("Board width (in)", settings.boardWidthIn, 2, { if (it > 0) settings.boardWidthIn = it }, Modifier.weight(1f), onDraft = { onDraft("boardWidth", it) })
                NumberField("Board height (in)", settings.boardHeightIn, 2, { if (it > 0) settings.boardHeightIn = it }, Modifier.weight(1f), onDraft = { onDraft("boardHeight", it) })
            }
        }
        if (settings.mountMode != 0) {
            NumberField("Border (in)", settings.borderIn, 2, { if (it > 0) settings.borderIn = it }, Modifier.fillMaxWidth(), onDraft = { onDraft("boardBorder", it) })
            mountResult.exceptionOrNull()?.let { Text(it.message ?: "These board settings do not work.", style = MaterialTheme.typography.bodySmall) }
            Hint(
                "Boards sit edge to edge. Start page A1 at the top left of board 1. Where a page crosses a board edge, " +
                    "cut it on the dotted line and start the next board with the offcut. Then cut paper and board together. " +
                    "Use heavy poster board or 4-ply board; thin board tears.",
            )
        }

        if (stencil != null && aspect != null && options.isSuccess) {
            if (mount == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    NumberField("Sheets wide", PrintSizing.sheetsWide(widthMm, page), 2, {
                        if (it > 0) onWidth(PrintSizing.widthMmForSheetsWide(it, page))
                    }, Modifier.weight(1f), onDraft = { onDraft("sheetsWide", it) })
                    NumberField("Sheets high", PrintSizing.sheetsHigh(widthMm, aspect, page), 2, {
                        if (it > 0) onWidth(PrintSizing.widthMmForSheetsHigh(it, aspect, page))
                    }, Modifier.weight(1f), onDraft = { onDraft("sheetsHigh", it) })
                }
            } else {
                val landscape = BoardGrid.of(widthMm, widthMm * aspect, mount).landscape
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    NumberField("Boards wide", PrintSizing.boardsWide(widthMm, mount, landscape), 2, {
                        if (it > 0) onWidth(PrintSizing.widthMmForBoardsWide(it, mount, landscape))
                    }, Modifier.weight(1f), onDraft = { onDraft("boardsWide", it) })
                    NumberField("Boards high", PrintSizing.boardsHigh(widthMm, aspect, mount, landscape), 2, {
                        if (it > 0) onWidth(PrintSizing.widthMmForBoardsHigh(it, aspect, mount, landscape))
                    }, Modifier.weight(1f), onDraft = { onDraft("boardsHigh", it) })
                }
            }
            if (PrintSizing.hasSliver(widthMm, aspect, page, mount)) SecondaryAction(
                onClick = { onWidth(PrintSizing.snapToWholePages(widthMm, aspect, page, mount)) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (mount == null) "Fit to whole pages" else "Fit to whole boards") }
        }
        val failure = options.exceptionOrNull()
        if (failure != null && mountResult.isSuccess) Text(failure.message ?: "These print settings do not work.", style = MaterialTheme.typography.bodySmall)
        val plan by produceState<Result<PrintPlan>?>(null, stencil, options.getOrNull()) {
            value = null
            val wanted = options.getOrNull()
            if (stencil != null && wanted != null) {
                value = withContext(Dispatchers.Default) { runCatching { PrintPdf.plan(stencil, wanted) } }
            }
        }
        plan?.let { result ->
            val ready = result.getOrNull()
            if (ready == null) {
                Text(result.exceptionOrNull()?.message ?: "This cannot be printed.", style = MaterialTheme.typography.bodySmall)
            } else {
                val shown = only?.let { sheet -> ready.sheets.firstOrNull { it.sheet == sheet } }
                val boards = ready.boards
                val line = if (boards != null) {
                    val where = "${boards.cols} across, ${boards.rows} down, ${if (boards.landscape) "landscape" else "portrait"}"
                    if (shown != null) {
                        val tabs = shown.boards.sumOf { it.tabs.size }
                        val lacking = shown.boards.count { it.missingTabs.isNotEmpty() }
                        "${boards.count} board${if (boards.count == 1) "" else "s"} on sheet ${shown.sheet + 1} ($where), ${shown.boards.count { it.blank }} blank; " +
                            "${shown.printed.size} pages, $tabs tab${if (tabs == 1) "" else "s"}" +
                            if (lacking > 0) ", $lacking board${if (lacking == 1) "" else "s"} with no usable tab on a shared side" else ""
                    } else {
                        "${boards.count} board${if (boards.count == 1) "" else "s"} per sheet ($where), ${boards.count * ready.sheets.size} boards in all, " +
                            "${ready.blankBoards} blank; ${ready.printedPages} pages, ${ready.tabCount} tabs" +
                            if (ready.boardsMissingTabs > 0) ", ${ready.boardsMissingTabs} board${if (ready.boardsMissingTabs == 1) "" else "s"} with no usable tab on a shared side" else ""
                    }
                } else if (shown != null) {
                    "${shown.printed.size} pages on sheet ${shown.sheet + 1} (${ready.grid.cols} across, ${ready.grid.rows} down), " +
                        "${shown.blank.size} wholly cut away, not printed"
                } else {
                    "${ready.printedPages} pages over ${ready.sheets.size} sheets (${ready.grid.cols} across, ${ready.grid.rows} down each), " +
                        "${ready.blankPages} wholly cut away, not printed"
                }
                Text(line, style = MaterialTheme.typography.bodySmall, color = subdued)
            }
        }
    }
}

/** "All", then one swatch per sheet in paint order. It scrolls, so the number of sheets is not its problem. */
@Composable
internal fun SheetStrip(
    sheets: List<Sheet>,
    shown: Int?,
    onShow: (Int?) -> Unit,
    alwaysScroll: Boolean = false,
    locked: Set<Int> = emptySet(),
) {
    @Composable
    fun swatch(i: Int) {
            val chosen = shown == i
            Box(
                Modifier
                    .size(TOUCH_MIN_DP.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(Color(sheets[i].color))
                    .border(
                        width = if (chosen) 3.dp else 1.dp,
                        color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        shape = MaterialTheme.shapes.small,
                    )
                    .clickable(role = Role.RadioButton) { onShow(i) }
                    .semantics {
                        selected = chosen
                        contentDescription = "Sheet ${i + 1} of ${sheets.size}" + if (i in locked) ", locked" else ""
                    },
                contentAlignment = Alignment.Center,
            ) {
                // The number is drawn in whichever of black and white reads better against the swatch.
                Text("${i + 1}", color = if (Color(sheets[i].color).isLight()) Color.Black else Color.White,
                    style = MaterialTheme.typography.labelMedium)
                if (i in locked) {
                    Text("L", color = if (Color(sheets[i].color).isLight()) Color.Black else Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.align(Alignment.TopEnd).semantics { contentDescription = "locked" })
                }
            }
    }
    // Up to this many sheets wrap, so a mouse can reach every swatch without dragging a row sideways
    // (30 chosen cans stay in view); beyond it the strip scrolls so a thousand sheets stay cheap.
    if (!alwaysScroll && sheets.size <= WRAPPED_SHEETS) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Choice("All", selected = shown == null) { onShow(null) }
            for (i in sheets.indices) swatch(i)
        }
    } else {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
            item { Choice("All", selected = shown == null) { onShow(null) } }
            items(sheets.size) { i -> swatch(i) }
        }
    }
}

/** The most sheets the strip wraps over several lines. */
internal const val WRAPPED_SHEETS = 48

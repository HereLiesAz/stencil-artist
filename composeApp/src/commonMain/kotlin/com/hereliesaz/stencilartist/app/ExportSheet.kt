package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import compose.conveyance.foundation.conveyGateLocation
import com.hereliesaz.stencilartist.core.Separation
import com.hereliesaz.stencilartist.core.export.GcodeOptions
import com.hereliesaz.stencilartist.core.export.TileSpec
import com.hereliesaz.stencilartist.core.export.Tiling
import compose.conveyance.ConveyWeight
import compose.conveyance.foundation.ConveyOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** What the export sheet can make. Each is one format; the Export button names it. */
internal enum class ExportFormat(val label: String) {
    FUX("Project"), PNG("PNG"), ZIP("ZIP"), PRINT("Print PDF"), CUTTER("Cutter"),
}

/**
 * Runs one export at a time. The Android picker completes asynchronously, so the controls stay locked
 * until the result callback, not merely until the bytes have been handed to the picker.
 */
internal class ExportController(
    private val state: StencilState,
    private val saver: FileSaver,
    private val sharer: ProjectSharer,
    private val scope: CoroutineScope,
    private val hasPendingDraft: () -> Boolean,
) {
    var exporting: String? by mutableStateOf(null)
        private set

    /** Whether the finished project goes back to GraffitiXR, which sent the picture. */
    val returnsToGraffitiXr: Boolean get() = sharer.returnsToGraffitiXr

    val ready: Boolean get() = state.separation != null && !state.busy && !hasPendingDraft() && exporting == null && !saver.pending

    /** Why exports are held back right now, or null when they can run. */
    val waiting: String?
        get() = when {
            state.separation == null -> "Available when the stencil is made."
            state.busy || hasPendingDraft() -> "Available when the update finishes."
            exporting != null -> "Finishing $exporting first."
            saver.pending -> "Finish the open save dialog first."
            else -> null
        }

    fun save(label: String, layoutCurrent: () -> Boolean, build: (Separation) -> ExportFile) {
        if (!ready || !layoutCurrent()) return
        val snapshot = state.separation ?: return
        val revision = state.evaluationRevision
        val current = { state.separation === snapshot && state.evaluationRevision == revision &&
            !state.busy && !hasPendingDraft() && layoutCurrent() }
        exporting = label
        scope.launch {
            try {
                val file = withContext(Dispatchers.Default) { build(snapshot) }
                if (!current()) {
                    state.fail("The stencil or export settings changed. Export it again.")
                    exporting = null
                    return@launch
                }
                saver.save(file, current) { saved ->
                    if (!saved) state.fail(if (!current()) "The stencil or export settings changed. Export it again." else "$label wasn't saved.")
                    exporting = null
                }
            } catch (cancelled: CancellationException) {
                exporting = null
                throw cancelled
            } catch (error: Throwable) {
                // Throwable: running out of memory is an Error, and must not leave exports disabled.
                state.fail("$label export failed: " + describeFailure(error))
                exporting = null
            }
        }
    }

    /** Builder injected only to drive the same asynchronous path in controlled tests. */
    fun shareProject(label: String = "Project", build: (Separation) -> ExportFile = RasterExports::fux) {
        if (!ready) return
        val snapshot = state.separation ?: return
        val revision = state.evaluationRevision
        val current = { state.separation === snapshot && state.evaluationRevision == revision && !state.busy && !hasPendingDraft() }
        exporting = "$label share"
        scope.launch {
            try {
                val file = withContext(Dispatchers.Default) { build(snapshot) }
                if (!current()) state.fail("The stencil changed before sharing. Share it again.")
                else sharer.share(file, current)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                state.fail("$label sharing failed: " + describeFailure(error))
            } finally {
                exporting = null
            }
        }
    }
}

@Composable
internal fun rememberExportController(state: StencilState, ui: StudioUi): ExportController {
    val saver = rememberFileSaver()
    val sharer = rememberProjectSharer()
    val scope = rememberCoroutineScope()
    return remember(state, ui, saver, sharer, scope) {
        ExportController(state, saver, sharer, scope) { ui.pendingArtDrafts(state) }
    }
}

/**
 * Only layout choices relevant to the chosen output. Unrelated tool/view changes do not cancel a save;
 * changing its sheet, dimensions, material layout, or cutter options does.
 */
internal data class ExportLayoutIdentity(val format: ExportFormat, val sheet: Int?, val values: List<Any?>)

/** Only invalid text in the active print layout blocks output. [PrintSettings.options] validates fabrication limits. */
internal fun PrintSettings.activePrintDrafts(invalid: Set<String>): Set<String> {
    val fields = buildSet {
        if (paper == null) { add("paperWidth"); add("paperHeight") }
        if (mountMode == 2) { add("boardWidth"); add("boardHeight") }
        if (mountMode != 0) { add("boardBorder"); add("boardsWide"); add("boardsHigh") }
        else { add("sheetsWide"); add("sheetsHigh") }
    }
    return invalid.intersect(fields)
}

internal fun StudioUi.exportLayoutIdentity(selectedSheet: Int?, shopping: List<com.hereliesaz.stencilartist.core.paint.ShoppingItem> = emptyList(),
    invalid: Set<String> = emptySet()): ExportLayoutIdentity {
    val scoped = exportFormat == ExportFormat.PNG || exportFormat == ExportFormat.PRINT || exportFormat == ExportFormat.CUTTER
    val sheet = selectedSheet.takeIf { scoped && exportOneSheet }
    val values = when (exportFormat) {
        ExportFormat.PNG, ExportFormat.ZIP, ExportFormat.FUX -> emptyList()
        ExportFormat.PRINT -> listOf(print.options(printWidthMm.toDouble()).getOrNull()?.copy(shopping = shopping),
            print.activePrintDrafts(invalid))
        ExportFormat.CUTTER -> buildList {
            add(printWidthMm); add(cutterFormat); add(cutterFitChoice)
            if (cutterFitChoice == CUTTER_FITS.size) { add(cutterCustomWidthMm); add(cutterCustomHeightMm) }
            if (cutterFitChoice == CUTTER_FITS.size + 1) add(cutterRollWidthMm)
            if (cutterFitChoice >= CUTTER_FITS.size) { add(cutterEdgeMm); add(cutterOverlapMm) }
            if (cutterFormat == CutterFormat.SVG) add(cutterCutLines)
            if (cutterFormat == CutterFormat.GCODE) {
                add(gcodeLaser); add(gcodeFeed); add(gcodeTravel); add(gcodePower); add(gcodePasses)
                if (!gcodeLaser) { add(gcodeSafeZ); add(gcodeCutZ) }
            }
            val active = buildSet {
                if (cutterFitChoice == CUTTER_FITS.size) { add("matWidth"); add("matHeight") }
                if (cutterFitChoice == CUTTER_FITS.size + 1) add("rollWidth")
                if (cutterFitChoice >= CUTTER_FITS.size) { add("edge"); add("overlap") }
                if (cutterFormat == CutterFormat.GCODE) {
                    add("feed"); add("travel"); add("power"); add("passes")
                    if (!gcodeLaser) { add("safeZ"); add("cutZ") }
                }
            }
            add(invalid.intersect(active))
        }
    }
    return ExportLayoutIdentity(exportFormat, sheet, values)
}

/** Says why an export is held back. A blocked Save shakes, then carries the person here. */
@Composable
internal fun ExportWaiting(reason: String?) {
    if (reason == null) return
    Text(reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.conveyGateLocation(conveyGateOf(EXPORT_GATE, false)))
}

/**
 * The one place exports happen: pick a format, then one Export. Sizes and layout are set under Checks.
 * It slides over the studio; the canvas stays where it was underneath.
 */
@Composable
internal fun ExportSheet(state: StencilState, ui: StudioUi, exports: ExportController, onClose: () -> Unit) = with(ui) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(scheme.background.copy(alpha = .6f))
        .clickable(role = Role.Button, onClickLabel = "Close export", onClick = onClose)
        .semantics { contentDescription = "Close export" })
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(max = 640.dp)
                .background(scheme.surface, MaterialTheme.shapes.extraLarge)
                // Taps inside the sheet stay inside it.
                .clickable(enabled = false) {}
                .padding(Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Export", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                SecondaryAction(onClick = onClose, modifier = Modifier.touchTarget()) { Text("Close") }
            }
            val combined = state.separation
            val combinedBitmap = remember(combined) {
                combined?.let { argbToImageBitmap(it.renderSprayed(), it.width, it.height) }
            }
            // Export settings must not hide the complete artwork, even when exporting only one sheet.
            val displayBitmap = combinedBitmap ?: state.provisionalComposite
            if (displayBitmap != null) {
                var enlarged by remember { mutableStateOf(false) }
                Image(displayBitmap, contentDescription = if (combinedBitmap == null) "Provisional stencil — not exportable" else "Combined stencil export preview",
                    modifier = Modifier.fillMaxWidth().height(if (enlarged) 180.dp else 72.dp)
                        .clickable(role = Role.Button, onClickLabel = "Resize combined preview") { enlarged = !enlarged },
                    contentScale = ContentScale.Fit)
                if (combinedBitmap == null) Hint("Provisional stencil — not exportable")
                else if (state.busy || ui.pendingArtDrafts(state)) Hint("Last combined stencil — updating")
            }
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Space.l),
            ) {
                // A picture from GraffitiXR has one destination: the other formats stay out of the way until asked for.
                var otherFormats by remember { mutableStateOf(false) }
                val sending = exports.returnsToGraffitiXr && !otherFormats
                LaunchedEffect(sending) { if (sending) exportFormat = ExportFormat.FUX }
                // A project is GraffitiXR's format: someone saving one without GraffitiXR is shown the offer.
                // The export itself goes ahead.
                val claim = rememberPromoClaim()
                val play = rememberPlayStore()
                var offering by remember { mutableStateOf(false) }
                fun offer() { if (claim != null && play?.codesGone() == false) offering = true }
                if (offering) LibrarySheet(rememberKeyValueStore(), hasProject = true, dismissed = false, onDismiss = { offering = false })
                if (!sending) ChipRow {
                    for (format in ExportFormat.entries) Choice(format.label, exportFormat == format) { exportFormat = format }
                }
                val stencil = state.separation
                val sheet = state.shownSheet?.takeIf { stencil != null && it in stencil.sheets.indices }
                val scoped = exportFormat == ExportFormat.PNG || exportFormat == ExportFormat.PRINT || exportFormat == ExportFormat.CUTTER
                if (scoped && sheet != null) ChipRow {
                    Choice("All sheets", !exportOneSheet) { exportOneSheet = false }
                    Choice("Sheet ${sheet + 1}", exportOneSheet) { exportOneSheet = true }
                }
                val only = if (scoped && exportOneSheet) sheet else null
                when (exportFormat) {
                    ExportFormat.PNG -> stencil?.let {
                        Hint("Transparent PNG, ${it.width} × ${it.height} px" + if (only == null) ", every sheet in one picture." else ".")
                    }
                    ExportFormat.ZIP -> Hint("Every sheet as its own PNG, plus the whole design, in one ZIP.")
                    ExportFormat.FUX -> Hint("Every layer in one file (.fux), for GraffitiXR and Graffux.")
                    ExportFormat.PRINT -> Hint("A PDF at true size. Set it up under Checks, in Size and Print.")
                    ExportFormat.CUTTER -> Hint("${cutterFormat.label} cutter file. Set it up under Checks, in Size and Cutter.")
                }

                // What Save does, and whether it can yet.
                val cutter = if (exportFormat == ExportFormat.CUTTER) cutterPlan(state, ui, exportInvalidDrafts) else null
                val printOptions = if (exportFormat == ExportFormat.PRINT) print.options(printWidthMm.toDouble()) else null
                val printDraftError = if (exportFormat == ExportFormat.PRINT && print.activePrintDrafts(exportInvalidDrafts).isNotEmpty())
                    "Enter a positive number in each print size field." else null
                val blocked = cutter?.error ?: printDraftError ?: printOptions?.exceptionOrNull()?.let { it.message ?: "These print settings do not work." }
                val ready = exports.ready && blocked == null
                val noun = when (exportFormat) {
                    ExportFormat.PNG -> "PNG"
                    ExportFormat.ZIP -> "ZIP"
                    ExportFormat.FUX -> "project"
                    ExportFormat.PRINT -> "print PDF"
                    ExportFormat.CUTTER -> cutterFormat.label
                }
                if (!ready) ExportWaiting(blocked ?: exports.waiting)
                if (sending) {
                    ConveyAction(
                        onClick = { exports.shareProject() },
                        gate = conveyGateOf(EXPORT_GATE, exports.ready), fillWidth = true,
                        weight = ConveyWeight.Primary,
                        purpose = "Send the stencil back to GraffitiXR",
                        produces = ConveyOutcome.ExternalAction("GraffitiXR opens the project"),
                    ) { Text(if (exports.exporting != null) "Sending…" else "Send to GraffitiXR") }
                    SecondaryAction(onClick = { otherFormats = true }, modifier = Modifier.touchTarget()) { Text("Other formats") }
                } else ConveyAction(
                    onClick = {
                        if (!ready) return@ConveyAction
                        val what = (only?.let { "Sheet ${it + 1} " } ?: "") + noun
                        // Capture the exact selected layout and its paint instructions. Read the live
                        // selection again at handoff and, where possible, after the system chooser.
                        fun layout(): ExportLayoutIdentity {
                            val selected = state.shownSheet?.takeIf { i -> state.separation?.sheets?.indices?.contains(i) == true }
                            val single = selected.takeIf { exportOneSheet }
                            val shopping = if (exportFormat == ExportFormat.PRINT) state.shoppingFor(single) else emptyList()
                            return exportLayoutIdentity(selected, shopping, exportInvalidDrafts)
                        }
                        val wantedLayout = layout()
                        val layoutCurrent = { layout() == wantedLayout }
                        when (exportFormat) {
                            ExportFormat.PNG -> exports.save(what, layoutCurrent) { RasterExports.png(it, only) }
                            ExportFormat.ZIP -> exports.save(what, layoutCurrent) { RasterExports.allPngsZip(it) }
                            ExportFormat.FUX -> { exports.save(what, layoutCurrent) { RasterExports.fux(it) }; offer() }
                            ExportFormat.PRINT -> {
                                // A stencil made from cans carries its shopping list (only the sheets exported); any other has none.
                                val wanted = printOptions?.getOrNull()?.copy(shopping = state.shoppingFor(only))
                                if (wanted != null) exports.save(what, layoutCurrent) { printPdfFile(it, wanted, only) }
                            }
                            ExportFormat.CUTTER -> {
                                val plan = cutter
                                if (plan?.options != null) {
                                    val format = cutterFormat; val width = printWidthMm.toDouble(); val lines = cutterCutLines
                                    exports.save(what, layoutCurrent) { CutterExports.make(it, format, width, only, plan.fit, lines, plan.options) }
                                }
                            }
                        }
                    },
                    gate = conveyGateOf(EXPORT_GATE, ready), fillWidth = true,
                    weight = ConveyWeight.Primary,
                    purpose = "Export the stencil in the chosen format",
                    produces = ConveyOutcome.ExternalAction("a $noun file is saved"),
                ) { Text(if (exports.exporting != null) "Exporting…" else "Export $noun") }
                if (exportFormat == ExportFormat.FUX && !sending) ConveyAction(
                    onClick = { exports.shareProject(); offer() },
                    gate = conveyGateOf(EXPORT_GATE, exports.ready), fillWidth = true,
                ) { Text("Share project") }
                Spacer(Modifier.padding(bottom = Space.s))
            }
        }
    }
}

/** Print and cutter size: one width for both, and what it means for bridges. */
@Composable
internal fun SizeSection(state: StencilState, ui: StudioUi) = with(ui) {
    Section("Size") {
        val unit = Units.current()
        Units.Picker()
        LengthSlider("Width", printWidthMm, 50f..1000f) { setPrintWidth(state, it) }
        state.separation?.let { stencil ->
            val aspect = stencil.height.toFloat() / stencil.width
            LengthSlider("Height", printWidthMm * aspect, 50f * aspect..1000f * aspect) { setPrintWidth(state, it / aspect) }
        }
        state.separation?.let { stencil ->
            val heightMm = printWidthMm * stencil.height / stencil.width
            Hint("${unit.text(printWidthMm)} × ${unit.text(heightMm)} ${unit.symbol}")
            val nominalBridgeMm = printWidthMm * NOMINAL_BRIDGE_PIXELS / stencil.width
            val thin = nominalBridgeMm < safeBridgeWidthMm
            Text(
                if (thin) "Bridges come out about ${oneDecimal(nominalBridgeMm)} mm wide at this size, under your " +
                    "${oneDecimal(safeBridgeWidthMm)} mm minimum. Widen them before cutting."
                else "Bridges come out about ${oneDecimal(nominalBridgeMm)} mm wide at this size.",
                style = MaterialTheme.typography.bodySmall,
                color = if (thin) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A cutter export's fit and machine settings, or why they do not work. */
internal class CutterPlan(val fit: TileSpec?, val options: GcodeOptions?, val error: String?)

private fun cutterPlan(state: StencilState, ui: StudioUi, invalid: Set<String>): CutterPlan = with(ui) {
    val customMat = cutterFitChoice == CUTTER_FITS.size
    val roll = cutterFitChoice == CUTTER_FITS.size + 1
    // All cutter formats share the same fit: a preset, a custom mat, or an unlimited roll. Validated through
    // TileSpec and Tiling so an invalid or enormous plan never reaches a save request.
    val fitResult = runCatching {
        when (cutterFitChoice) {
            -1 -> null
            in CUTTER_FITS.indices -> CUTTER_FITS[cutterFitChoice]
            CUTTER_FITS.size -> TileSpec.custom(cutterCustomWidthMm, cutterCustomHeightMm, cutterEdgeMm, cutterOverlapMm)
            else -> TileSpec.roll(cutterRollWidthMm, cutterEdgeMm, cutterOverlapMm)
        }
    }
    val fit = fitResult.getOrNull()
    val stencil = state.separation
    val tiling = if (fit != null && stencil != null) runCatching {
        Tiling.plan(printWidthMm.toDouble(), printWidthMm.toDouble() * stencil.height / stencil.width, fit)
    } else null
    val fitFields = when {
        customMat -> setOf("matWidth", "matHeight", "edge", "overlap")
        roll -> setOf("rollWidth", "edge", "overlap")
        else -> emptySet()
    }
    val fitError = if (invalid.any { it in fitFields }) "Enter a valid number in each size field."
        else (fitResult.exceptionOrNull()?.message ?: tiling?.exceptionOrNull()?.message)?.let { "Can't fit: $it" }
    val gcode = if (cutterFormat == CutterFormat.GCODE) runCatching {
        GcodeOptions(
            feedMmPerMin = gcodeFeed, travelMmPerMin = gcodeTravel, power = gcodePower, passes = gcodePasses,
            laserMode = gcodeLaser,
            // Z is unused for lasers: a previous router draft must not block laser exports.
            safeZMm = if (gcodeLaser) 5.0 else gcodeSafeZ, cutZMm = if (gcodeLaser) -1.0 else gcodeCutZ,
        )
    } else Result.success(GcodeOptions())
    val gcodeFields = if (gcodeLaser) setOf("feed", "travel", "power", "passes")
        else setOf("feed", "travel", "power", "passes", "safeZ", "cutZ")
    val gcodeError = if (cutterFormat == CutterFormat.GCODE && invalid.any { it in gcodeFields })
        "Enter a valid number in each G-code field."
        else gcode.exceptionOrNull()?.message?.let { "G-code settings: $it" }
    CutterPlan(fit, gcode.getOrNull(), fitError ?: gcodeError)
}

@Composable
internal fun CutterSettings(state: StencilState, ui: StudioUi) = with(ui) {
    val invalid = exportInvalidDrafts
    val record: (String, String, Boolean) -> Unit = ::recordDraft
    Section("Cutter file") {
        ChipRow { for (format in CutterFormat.entries) Choice(format.label, cutterFormat == format) { cutterFormat = format } }
        Label("Fit to")
        ChipRow {
            Choice("One piece", cutterFitChoice == -1) { cutterFitChoice = -1 }
            for ((index, preset) in CUTTER_FITS.withIndex()) Choice(preset.name, cutterFitChoice == index) { cutterFitChoice = index }
            Choice("Custom mat", cutterFitChoice == CUTTER_FITS.size) { cutterFitChoice = CUTTER_FITS.size }
            Choice("Roll", cutterFitChoice == CUTTER_FITS.size + 1) { cutterFitChoice = CUTTER_FITS.size + 1 }
        }
        val customMat = cutterFitChoice == CUTTER_FITS.size
        val roll = cutterFitChoice == CUTTER_FITS.size + 1
        if (customMat) Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            NumberField("Mat width (mm)", cutterCustomWidthMm, 50f..1200f, 1, { cutterCustomWidthMm = it }, Modifier.weight(1f),
                onDraft = { record("matWidth", it, false) })
            NumberField("Mat height (mm)", cutterCustomHeightMm, 50f..1200f, 1, { cutterCustomHeightMm = it }, Modifier.weight(1f),
                onDraft = { record("matHeight", it, false) })
        }
        if (roll) NumberField("Roll width (mm)", cutterRollWidthMm, 50f..1800f, 1, { cutterRollWidthMm = it },
            onDraft = { record("rollWidth", it, false) })
        if (customMat || roll) Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            NumberField("Edge margin (mm)", cutterEdgeMm, 0f..50f, 2, { cutterEdgeMm = it }, Modifier.weight(1f),
                onDraft = { record("edge", it, false) })
            NumberField("Tile overlap (mm)", cutterOverlapMm, 0f..100f, 2, { cutterOverlapMm = it }, Modifier.weight(1f),
                onDraft = { record("overlap", it, false) })
        }
        val plan = cutterPlan(state, ui, invalid)
        val stencil = state.separation
        if (plan.error == null && plan.fit != null && stencil != null) {
            runCatching { Tiling.plan(printWidthMm.toDouble(), printWidthMm.toDouble() * stencil.height / stencil.width, plan.fit) }
                .getOrNull()?.let { tiles ->
                    Hint("${tiles.tiles.size} ${plan.fit.name} piece${if (tiles.tiles.size == 1) "" else "s"} per sheet: " +
                        "${tiles.cols} across, ${tiles.rows} down")
                }
        }
        if (cutterFormat == CutterFormat.SVG) ChipRow {
            Choice("Cut lines", cutterCutLines) { cutterCutLines = true }
            Choice("Filled", !cutterCutLines) { cutterCutLines = false }
        }
        if (cutterFormat == CutterFormat.GCODE) {
            Label("Machine")
            ChipRow {
                Choice("Laser", gcodeLaser) { gcodeLaser = true }
                Choice("Router", !gcodeLaser) { gcodeLaser = false }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                NumberField("Cut feed (mm/min)", gcodeFeed, 50f..10000f, 0, { gcodeFeed = it }, Modifier.weight(1f), onDraft = { record("feed", it, false) })
                NumberField("Travel (mm/min)", gcodeTravel, 100f..20000f, 0, { gcodeTravel = it }, Modifier.weight(1f), onDraft = { record("travel", it, false) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                NumberField(if (gcodeLaser) "Laser power (S)" else "Spindle speed (S)", gcodePower, 0f..(if (gcodeLaser) 1000f else 30000f), 0, { gcodePower = it },
                    Modifier.weight(1f), onDraft = { record("power", it, false) })
                NumberField("Passes", gcodePasses.toDouble(), 1f..20f, 0, {
                    if (it.isFinite() && it in 1.0..1000.0 && it == it.toInt().toDouble()) gcodePasses = it.toInt()
                }, Modifier.weight(1f), onDraft = { record("passes", it, true) })
            }
            if (!gcodeLaser) Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                NumberField("Safe Z (mm)", gcodeSafeZ, 0f..50f, 2, { gcodeSafeZ = it }, Modifier.weight(1f), onDraft = { record("safeZ", it, false) })
                NumberField("Cut Z (mm)", gcodeCutZ, -25f..5f, 2, { gcodeCutZ = it }, Modifier.weight(1f), onDraft = { record("cutZ", it, false) })
            }
            Hint("S is in your controller's own power range. Do a dry run before cutting.")
        }
        plan.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
    }
}

/** The Print tool: the paper and mounting that decide how the stencil splits, shown on the canvas above. */
@Composable
internal fun PrintSetup(state: StencilState, ui: StudioUi) = with(ui) {
    Hint("Pinch the picture to size it. Drag it to place it on the pages.")
    PrintSection(state, print, printWidthMm.toDouble(), onWidth = { setPrintWidth(state, it.toFloat()) },
        onDraft = ::recordPrintDraft,
        only = state.shownSheet?.takeIf { exportOneSheet })
}

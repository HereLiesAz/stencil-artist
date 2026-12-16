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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** What the export sheet can make. Each is one format; the Save button names it. */
internal enum class ExportFormat(val label: String) {
    PNG("PNG"), ZIP("ZIP"), PACK("StencilPack"), PRINT("Print PDF"), CUTTER("Cutter"),
}

/**
 * Runs one export at a time. The Android picker completes asynchronously, so the controls stay locked
 * until the result callback, not merely until the bytes have been handed to the picker.
 */
internal class ExportController(
    private val state: StencilState,
    private val saver: FileSaver,
    private val sharer: StencilPackSharer,
    private val scope: CoroutineScope,
    private val hasPendingDraft: () -> Boolean,
) {
    var exporting: String? by mutableStateOf(null)
        private set

    val ready: Boolean get() = state.separation != null && !state.busy && !hasPendingDraft() && exporting == null

    /** Why exports are held back right now, or null when they can run. */
    val waiting: String?
        get() = when {
            state.separation == null -> "Available when the stencil is made."
            state.busy || hasPendingDraft() -> "Available when the update finishes."
            exporting != null -> "Finishing $exporting first."
            else -> null
        }

    fun save(label: String, build: (Separation) -> ExportFile) {
        if (!ready) return
        val snapshot = state.separation ?: return
        exporting = label
        scope.launch {
            try {
                val file = withContext(Dispatchers.Default) { build(snapshot) }
                if (state.separation !== snapshot || state.busy || hasPendingDraft()) {
                    state.fail("The stencil changed during export. Export it again.")
                    exporting = null
                    return@launch
                }
                saver.save(file) { saved ->
                    if (!saved) state.fail("$label wasn't saved.")
                    exporting = null
                }
            } catch (error: Exception) {
                state.fail("$label export failed: " + (error.message ?: "unknown error"))
                exporting = null
            }
        }
    }

    fun shareStencilPack() {
        if (!ready) return
        val snapshot = state.separation ?: return
        exporting = "StencilPack share"
        scope.launch {
            try {
                val file = withContext(Dispatchers.Default) { RasterExports.stencilPack(snapshot) }
                if (state.separation !== snapshot || state.busy || hasPendingDraft()) state.fail("The stencil changed before sharing. Share it again.")
                else sharer.share(file)
            } catch (error: Exception) {
                state.fail("StencilPack sharing failed: " + (error.message ?: "unknown error"))
            } finally {
                exporting = null
            }
        }
    }
}

@Composable
internal fun rememberExportController(state: StencilState, ui: StudioUi): ExportController {
    val saver = rememberFileSaver()
    val sharer = rememberStencilPackSharer()
    val scope = rememberCoroutineScope()
    return remember(state, ui, saver, sharer, scope) {
        ExportController(state, saver, sharer, scope) { ui.pendingArtDrafts(state) }
    }
}

/** Says why an export is held back. A blocked Save shakes, then carries the person here. */
@Composable
internal fun ExportWaiting(reason: String?) {
    if (reason == null) return
    Text(reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.conveyGateLocation(conveyGateOf(EXPORT_GATE, false)))
}

/**
 * The one place exports happen: pick a format, adjust only what that format needs, then one Save.
 * It slides over the studio; the canvas stays where it was underneath.
 */
@Composable
internal fun ExportSheet(state: StencilState, ui: StudioUi, exports: ExportController, onClose: () -> Unit) = with(ui) {
    val scheme = MaterialTheme.colorScheme
    // A temporarily blank or malformed number must not silently export its previous value.
    var invalidDrafts by remember { mutableStateOf(emptySet<String>()) }
    val recordDraft: (String, String, Boolean) -> Unit = { field, raw, whole ->
        val number = raw.replace(',', '.').toDoubleOrNull()
        val valid = number != null && number.isFinite() &&
            (!whole || (number in 1.0..1000.0 && number == number.toInt().toDouble()))
        invalidDrafts = if (valid) invalidDrafts - field else invalidDrafts + field
    }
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
                combined?.let { argbToImageBitmap(it.render(), it.width, it.height) }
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
                ChipRow {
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
                    ExportFormat.PACK -> Hint("A StencilPack holds every layer in paint order, for Graffux and GraffitiXR.")
                    ExportFormat.PRINT -> {
                        SizeSection(state, ui)
                        PrintSection(state, print, printWidthMm.toDouble(), onWidth = { setPrintWidth(state, it.toFloat()) })
                    }
                    ExportFormat.CUTTER -> {
                        SizeSection(state, ui)
                        CutterSettings(state, ui, invalidDrafts, recordDraft)
                    }
                }

                // What Save does, and whether it can yet.
                val cutter = if (exportFormat == ExportFormat.CUTTER) cutterPlan(state, ui, invalidDrafts) else null
                val printOptions = if (exportFormat == ExportFormat.PRINT) print.options(printWidthMm.toDouble()) else null
                val blocked = cutter?.error ?: printOptions?.exceptionOrNull()?.let { it.message ?: "These print settings do not work." }
                val ready = exports.ready && blocked == null
                val noun = when (exportFormat) {
                    ExportFormat.PNG -> "PNG"
                    ExportFormat.ZIP -> "ZIP"
                    ExportFormat.PACK -> "StencilPack"
                    ExportFormat.PRINT -> "print PDF"
                    ExportFormat.CUTTER -> cutterFormat.label
                }
                if (!ready) ExportWaiting(blocked ?: exports.waiting)
                ConveyAction(
                    onClick = {
                        if (!ready) return@ConveyAction
                        val what = (only?.let { "Sheet ${it + 1} " } ?: "") + noun
                        when (exportFormat) {
                            ExportFormat.PNG -> exports.save(what) { RasterExports.png(it, only) }
                            ExportFormat.ZIP -> exports.save(what) { RasterExports.allPngsZip(it) }
                            ExportFormat.PACK -> exports.save(what) { RasterExports.stencilPack(it) }
                            ExportFormat.PRINT -> {
                                // A stencil made from cans carries its shopping list (only the sheets exported); any other has none.
                                val wanted = printOptions?.getOrNull()?.copy(shopping = state.shoppingFor(only))
                                if (wanted != null) exports.save(what) { printPdfFile(it, wanted, only) }
                            }
                            ExportFormat.CUTTER -> {
                                val plan = cutter
                                if (plan?.options != null) {
                                    val format = cutterFormat; val width = printWidthMm.toDouble(); val lines = cutterCutLines
                                    exports.save(what) { CutterExports.make(it, format, width, only, plan.fit, lines, plan.options) }
                                }
                            }
                        }
                    },
                    gate = conveyGateOf(EXPORT_GATE, ready), fillWidth = true,
                    weight = ConveyWeight.Primary,
                    purpose = "Save the stencil in the chosen format",
                    produces = ConveyOutcome.ExternalAction("a $noun file is saved"),
                ) { Text(if (exports.exporting != null) "Exporting…" else "Save $noun") }
                if (exportFormat == ExportFormat.PACK) ConveyAction(
                    onClick = exports::shareStencilPack,
                    gate = conveyGateOf(EXPORT_GATE, exports.ready), fillWidth = true,
                ) { Text("Share StencilPack") }
                Spacer(Modifier.padding(bottom = Space.s))
            }
        }
    }
}

/** Print and cutter size: one width for both, and what it means for bridges. */
@Composable
private fun SizeSection(state: StencilState, ui: StudioUi) = with(ui) {
    Section("Size") {
        ScrubField("Width", printWidthMm.roundToInt().toString() + " mm", printWidthMm, 50f..1000f) { setPrintWidth(state, it) }
        state.separation?.let { stencil ->
            val heightMm = printWidthMm * stencil.height / stencil.width
            Hint("${printWidthMm.roundToInt()} × ${heightMm.roundToInt()} mm · " +
                "${oneDecimal(printWidthMm / 25.4f)} × ${oneDecimal(heightMm / 25.4f)} in")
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
private fun CutterSettings(state: StencilState, ui: StudioUi, invalid: Set<String>, record: (String, String, Boolean) -> Unit) = with(ui) {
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
            NumberField("Mat width (mm)", cutterCustomWidthMm, 1, { cutterCustomWidthMm = it }, Modifier.weight(1f),
                onDraft = { record("matWidth", it, false) })
            NumberField("Mat height (mm)", cutterCustomHeightMm, 1, { cutterCustomHeightMm = it }, Modifier.weight(1f),
                onDraft = { record("matHeight", it, false) })
        }
        if (roll) NumberField("Roll width (mm)", cutterRollWidthMm, 1, { cutterRollWidthMm = it },
            onDraft = { record("rollWidth", it, false) })
        if (customMat || roll) Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            NumberField("Edge margin (mm)", cutterEdgeMm, 2, { cutterEdgeMm = it }, Modifier.weight(1f),
                onDraft = { record("edge", it, false) })
            NumberField("Tile overlap (mm)", cutterOverlapMm, 2, { cutterOverlapMm = it }, Modifier.weight(1f),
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
                NumberField("Cut feed (mm/min)", gcodeFeed, 0, { gcodeFeed = it }, Modifier.weight(1f), onDraft = { record("feed", it, false) })
                NumberField("Travel (mm/min)", gcodeTravel, 0, { gcodeTravel = it }, Modifier.weight(1f), onDraft = { record("travel", it, false) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                NumberField(if (gcodeLaser) "Laser power (S)" else "Spindle speed (S)", gcodePower, 0, { gcodePower = it },
                    Modifier.weight(1f), onDraft = { record("power", it, false) })
                NumberField("Passes", gcodePasses.toDouble(), 0, {
                    if (it.isFinite() && it in 1.0..1000.0 && it == it.toInt().toDouble()) gcodePasses = it.toInt()
                }, Modifier.weight(1f), onDraft = { record("passes", it, true) })
            }
            if (!gcodeLaser) Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                NumberField("Safe Z (mm)", gcodeSafeZ, 2, { gcodeSafeZ = it }, Modifier.weight(1f), onDraft = { record("safeZ", it, false) })
                NumberField("Cut Z (mm)", gcodeCutZ, 2, { gcodeCutZ = it }, Modifier.weight(1f), onDraft = { record("cutZ", it, false) })
            }
            Hint("S is in your controller's own power range. Do a dry run before cutting.")
        }
        plan.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
    }
}

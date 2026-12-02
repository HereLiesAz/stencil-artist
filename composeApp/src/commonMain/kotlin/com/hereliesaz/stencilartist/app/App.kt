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
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
private val CUTTER_FITS = listOf(TileSpec.MAT_12X12, TileSpec.MAT_12X24, TileSpec.US_LETTER, TileSpec.A4, TileSpec.A3)

/** [value] with one decimal place; common Kotlin has no String.format. */
private fun oneDecimal(value: Float): String {
    val tenths = (value * 10).roundToInt()
    val magnitude = kotlin.math.abs(tenths)
    return (if (tenths < 0) "-" else "") + "${magnitude / 10}.${magnitude % 10}"
}

/** Below this width the controls go under the preview instead of beside it. */
private val WIDE_LAYOUT = 720.dp

/**
 * The stages, in order. Terms: a layer is one colour or tone of the design; a sheet is the physical
 * piece cut for it. Every stage uses the same processing and export state.
 */
private val STUDIO_STEPS = listOf(
    "Image", "Subject", "Palette", "Light", "Adjust", "Edges", "Check cuts", "Export", "Print", "Cutter",
)

/** Forwards failures nobody handled to whichever screen state exists by then. */
private class UncaughtReporter {
    var sink: (String) -> Unit = {}
    fun report(text: String) = sink("Something went wrong: $text")
}

/** The whole app: one screen, shared by Android and the web. */
@Composable
fun App() {
    StencilArtistTheme { StencilConveySystem {
        // Anything a launched job throws that its own handler missed lands here instead of ending the session:
        // the supervisor keeps the scope usable and the failure is shown.
        val uncaught = remember { UncaughtReporter() }
        val composition = rememberCoroutineScope()
        // rememberCoroutineScope rejects a Job in its context, so the supervisor is layered on afterwards.
        val scope = remember(composition) {
            CoroutineScope(composition.coroutineContext + SupervisorJob(composition.coroutineContext[Job]) +
                CoroutineExceptionHandler { _, error ->
                    if (error !is CancellationException) uncaught.report(describeFailure(error))
                })
        }
        val models = rememberModelLoader()
        val catalogueLoader = rememberCatalogueLoader()
        val store = rememberKeyValueStore()
        val state = remember { StencilState(scope, SubjectIsolator(models), DepthEstimator(models), catalogueLoader, store, models) }
        uncaught.sink = state::fail
        val ui = remember { StudioUi() }
        val workspace = rememberWorkspaceStore()
        val saver = remember(workspace) { WorkspaceSaver(workspace) }
        val flushRequests = remember { Channel<Unit>(Channel.CONFLATED) }
        OnAppBackground { flushRequests.trySend(Unit) }
        var ready by remember { mutableStateOf(false) }
        LaunchedEffect(state, workspace) {
            try {
                val loaded = loadWorkspace(workspace)
                if (loaded != null) {
                    loaded.sourceKey?.let { saver.adopt(loaded.snapshot.stencil.source, it) }
                    ui.restore(loaded.snapshot.ui)
                    state.restoreCheckpoint(loaded.snapshot.stencil)
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Throwable) {
                state.workspaceWarning = "Couldn't restore saved work (a copy was kept): ${describeFailure(error)}"
            } finally { ready = true }
            // Snapshot immutable authoring values on the UI thread; storage writes are debounced and serialized.
            autosave(
                changes = snapshotFlow { state.checkpoint()?.let { WorkspaceSnapshot(it, ui.checkpoint()) } },
                flush = flushRequests,
                saver = saver,
                onDirty = { state.workspaceSaved = false },
                onSaved = { saved ->
                    state.workspaceWarning = null
                    state.workspaceSaved = state.checkpoint()?.let { WorkspaceSnapshot(it, ui.checkpoint()) } == saved
                },
                onFailed = { error -> state.workspaceWarning = "Work not saved: ${describeFailure(error)}" },
            )
        }
        val pick = rememberImagePicker(onPicked = { image ->
            ui.newImage(image)
            if (!state.removeBackground) ui.view = WorkspaceView.PREPARED
            state.open(image)
            state.showProcessed(true)
        }, onError = state::fail)
        var stageMenuOpen by remember { mutableStateOf(false) }

        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                if (!ready) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Restoring workspace…") }
                } else BoxWithConstraints(Modifier.fillMaxSize()) {
                    val wide = maxWidth >= WIDE_LAYOUT
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxWidth().swipeBetweenStages(
                            onBack = { if (ui.step > 0) ui.openStep(state, ui.step - 1) },
                            onNext = { if (state.source != null && ui.step < STUDIO_STEPS.lastIndex) ui.openStep(state, ui.step + 1) },
                        )) { StageMenuButton(ui, stageMenuOpen) { stageMenuOpen = !stageMenuOpen } }
                        if (wide) {
                            Row(Modifier.weight(1f).fillMaxWidth()) {
                                Workspace(state, ui, pick, Modifier.weight(1f).fillMaxHeight())
                                Controls(state, ui, pick, Modifier.width(370.dp).fillMaxHeight())
                            }
                        } else {
                            Column(Modifier.weight(1f).fillMaxWidth()) {
                                Workspace(state, ui, pick, Modifier.weight(1f).fillMaxWidth())
                                Controls(state, ui, pick, Modifier.weight(1f).fillMaxWidth())
                            }
                        }
                    }
                }
                if (ready && stageMenuOpen) StageMenuList(state, ui) { stageMenuOpen = false }
                if (ready) LicencesEntry()
            }
        }
    } }
}

/** The stage dropdown's button: the current stage, its place in the sequence, and a chevron. */
@Composable
private fun StageMenuButton(ui: StudioUi, open: Boolean, onToggle: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.padding(horizontal = Space.s, vertical = Space.s)
            .touchTarget().clip(MaterialTheme.shapes.small).background(scheme.surfaceVariant)
            // The accessible name starts with the visible stage name, then says what the button opens.
            .semantics { contentDescription = "${STUDIO_STEPS[ui.step]}, stage ${ui.step + 1} of ${STUDIO_STEPS.size}, stage menu" }
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(horizontal = Space.l),
        horizontalArrangement = Arrangement.spacedBy(Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(STUDIO_STEPS[ui.step], color = scheme.onSurface, style = MaterialTheme.typography.labelLarge)
        Text("${ui.step + 1} / ${STUDIO_STEPS.size}", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        val ink = scheme.onSurface
        Canvas(Modifier.size(10.dp, 6.dp).graphicsLayer { rotationZ = if (open) 180f else 0f }) {
            val w = 1.5.dp.toPx()
            drawLine(ink, Offset(0f, 0f), Offset(size.width / 2f, size.height), strokeWidth = w, cap = StrokeCap.Round)
            drawLine(ink, Offset(size.width / 2f, size.height), Offset(size.width, 0f), strokeWidth = w, cap = StrokeCap.Round)
        }
    }
}

/**
 * The open dropdown. It is drawn in the app's own layer rather than a platform popup, which on the
 * web replaces the page's accessibility tree and leaves it stale after the menu closes.
 */
@Composable
private fun StageMenuList(state: StencilState, ui: StudioUi, onClose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().clickable(role = Role.Button, onClick = onClose)
        .semantics { contentDescription = "Close stage menu" })
    Surface(
        Modifier.padding(start = Space.s, top = 64.dp, bottom = Space.s).width(180.dp),
        shape = MaterialTheme.shapes.small, color = scheme.surfaceVariant, tonalElevation = 6.dp, shadowElevation = 8.dp,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = Space.xs), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            for ((index, stage) in STUDIO_STEPS.withIndex()) {
                val current = index == ui.step
                Row(
                    Modifier.fillMaxWidth().touchTarget()
                        .semantics { contentDescription = stage; selected = current }
                        .clickable(role = Role.Button) { onClose(); ui.openStep(state, index) }
                        .padding(horizontal = Space.l),
                    horizontalArrangement = Arrangement.spacedBy(Space.m),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(8.dp).background(if (current) scheme.onSurface else Color.Transparent, CircleShape))
                    Text(stage, color = scheme.onSurface, style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (current) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}

/** Views are contextual; only the shared upper workspace displays the image or stencil. */
internal enum class WorkspaceView(val label: String) {
    PREVIEW("Preview"), PREPARED("Prepared"), MASKING("Masking"), LAYERS("Sheets"),
    DEPTH("Depth"), FALSE_COLOUR("False colour"), SHADED("Shaded relief"),
    ORBIT("Orbit"), OCCLUSION("Occlusion"), CUT_RISKS("Cut risks"),
}
private val DEPTH_VIEWS = listOf(WorkspaceView.DEPTH, WorkspaceView.FALSE_COLOUR, WorkspaceView.SHADED)

/** One owner for drafts and workflow controls, independent of screen size or active tab. */
private class StudioUi {
    val print = PrintSettings()
    var step: Int by mutableStateOf(0)
    var view: WorkspaceView by mutableStateOf(WorkspaceView.PREVIEW)
    var maskDraft: List<MaskStroke> by mutableStateOf(emptyList())
    var depthDraft: DepthEdits by mutableStateOf(DepthEdits())
    var maskRestore: Boolean by mutableStateOf(false)
    var maskOverlay: Boolean by mutableStateOf(true)
    var maskRadius: Float by mutableStateOf(1f)
    var maskRegion: Boolean by mutableStateOf(true)
    var depthMode: DepthBrush by mutableStateOf(DepthBrush.RAISE)
    var depthRadius: Float by mutableStateOf(1f)
    var depthStrength: Float by mutableStateOf(.25f)
    var depthHardness: Float by mutableStateOf(.75f)
    var depthTarget: Float by mutableStateOf(.5f)
    var yaw: Float by mutableStateOf(35f)
    /** Bumped on every light-slider change; the live light guide shows while it is fresh. */
    var lightPoke: Int by mutableStateOf(0)
    var pitch: Float by mutableStateOf(20f)
    /** The person has zoomed or panned with two fingers this session, so the hint for it is no longer shown. */
    var gestureHintSeen: Boolean by mutableStateOf(false)
    var printWidthMm: Float by mutableStateOf(203.2f)
    var safeBridgeWidthMm: Float by mutableStateOf(1.5f)
    var cutterFormat: CutterFormat by mutableStateOf(CutterFormat.SVG)
    var cutterFitChoice: Int by mutableStateOf(-1)
    var cutterCustomWidthMm: Double by mutableStateOf(304.8)
    var cutterCustomHeightMm: Double by mutableStateOf(304.8)
    var cutterRollWidthMm: Double by mutableStateOf(304.8)
    var cutterEdgeMm: Double by mutableStateOf(6.35)
    var cutterOverlapMm: Double by mutableStateOf(10.0)
    var cutterCutLines: Boolean by mutableStateOf(true)
    var gcodeLaser: Boolean by mutableStateOf(true)
    var gcodeFeed: Double by mutableStateOf(1200.0)
    var gcodeTravel: Double by mutableStateOf(6000.0)
    var gcodePower: Double by mutableStateOf(1000.0)
    var gcodePasses: Int by mutableStateOf(1)
    var gcodeSafeZ: Double by mutableStateOf(5.0)
    var gcodeCutZ: Double by mutableStateOf(-1.0)
    fun newImage(image: RgbaImage) {
        step = 1; view = WorkspaceView.MASKING
        maskDraft = emptyList(); depthDraft = DepthEdits()
        maskRadius = (maxOf(image.width, image.height) / 80f).coerceAtLeast(1f)
        depthRadius = (maxOf(image.width, image.height) / 40f).coerceAtLeast(1f)
        maskRestore = false; maskOverlay = true; maskRegion = true; depthMode = DepthBrush.RAISE
        yaw = 35f; pitch = 20f
    }
    fun checkpoint(): StudioUiSnapshot = StudioUiSnapshot(
        step = step,
        view = view,
        maskDraft = maskDraft,
        depthDraft = depthDraft,
        maskRestore = maskRestore,
        maskOverlay = maskOverlay,
        maskRadius = maskRadius,
        maskRegion = maskRegion,
        depthMode = depthMode,
        depthRadius = depthRadius,
        depthStrength = depthStrength,
        depthHardness = depthHardness,
        depthTarget = depthTarget,
        yaw = yaw,
        pitch = pitch,
        printWidthMm = printWidthMm,
        safeBridgeWidthMm = safeBridgeWidthMm,
        cutterFormat = cutterFormat,
        cutterFitChoice = cutterFitChoice,
        cutterCustomWidthMm = cutterCustomWidthMm,
        cutterCustomHeightMm = cutterCustomHeightMm,
        cutterRollWidthMm = cutterRollWidthMm,
        cutterEdgeMm = cutterEdgeMm,
        cutterOverlapMm = cutterOverlapMm,
        cutterCutLines = cutterCutLines,
        gcodeLaser = gcodeLaser,
        gcodeFeed = gcodeFeed,
        gcodeTravel = gcodeTravel,
        gcodePower = gcodePower,
        gcodePasses = gcodePasses,
        gcodeSafeZ = gcodeSafeZ,
        gcodeCutZ = gcodeCutZ,
        paper = print.paper,
        customWidthMm = print.customWidthMm,
        customHeightMm = print.customHeightMm,
        landscape = print.landscape,
        mountMode = print.mountMode,
        boardWidthIn = print.boardWidthIn,
        boardHeightIn = print.boardHeightIn,
        borderIn = print.borderIn,
    )
    fun restore(saved: StudioUiSnapshot) {
        step = saved.step
        view = saved.view
        maskDraft = saved.maskDraft
        depthDraft = saved.depthDraft
        maskRestore = saved.maskRestore
        maskOverlay = saved.maskOverlay
        maskRadius = saved.maskRadius
        maskRegion = saved.maskRegion
        depthMode = saved.depthMode
        depthRadius = saved.depthRadius
        depthStrength = saved.depthStrength
        depthHardness = saved.depthHardness
        depthTarget = saved.depthTarget
        yaw = saved.yaw
        pitch = saved.pitch
        printWidthMm = saved.printWidthMm
        safeBridgeWidthMm = saved.safeBridgeWidthMm
        cutterFormat = saved.cutterFormat
        cutterFitChoice = saved.cutterFitChoice
        cutterCustomWidthMm = saved.cutterCustomWidthMm
        cutterCustomHeightMm = saved.cutterCustomHeightMm
        cutterRollWidthMm = saved.cutterRollWidthMm
        cutterEdgeMm = saved.cutterEdgeMm
        cutterOverlapMm = saved.cutterOverlapMm
        cutterCutLines = saved.cutterCutLines
        gcodeLaser = saved.gcodeLaser
        gcodeFeed = saved.gcodeFeed
        gcodeTravel = saved.gcodeTravel
        gcodePower = saved.gcodePower
        gcodePasses = saved.gcodePasses
        gcodeSafeZ = saved.gcodeSafeZ
        gcodeCutZ = saved.gcodeCutZ
        print.paper = saved.paper
        print.customWidthMm = saved.customWidthMm
        print.customHeightMm = saved.customHeightMm
        print.landscape = saved.landscape
        print.mountMode = saved.mountMode
        print.boardWidthIn = saved.boardWidthIn
        print.boardHeightIn = saved.boardHeightIn
        print.borderIn = saved.borderIn
    }
}

/** Context tabs are derived from stage and enabled tools; a temporary generation never erases the selected tab. */
@Composable
private fun Workspace(state: StencilState, ui: StudioUi, pick: () -> Unit, modifier: Modifier) {
    var originInRoot by remember { mutableStateOf(Offset.Zero) }
    var areaSize by remember { mutableStateOf(IntSize.Zero) }
    val source = state.source
    val active = ui.shownView(state)
    // Keep the persisted value coherent with what the stage actually shows.
    LaunchedEffect(active) { if (ui.view != active) ui.view = active }
    var adjusting by remember { mutableStateOf(false) }
    LaunchedEffect(ui.lightPoke) {
        if (ui.lightPoke > 0) { adjusting = true; delay(900); adjusting = false }
    }
    val flatLight = state.flatLighting
    val guideOn = ui.step == 3 && flatLight.enabled && lightGuideVisible(adjusting, state.updating)
    // Finger = light position on the guide: single-finger drags on the Light stage's picture place the light.
    val lightAt: ((Offset) -> Unit)? = if (ui.step == 3 && flatLight.enabled && areaSize.width > 0) { rootPoint ->
        val local = rootPoint - originInRoot
        val current = state.flatLighting
        val angles = LightPointer.fromPoint(local.x, local.y, areaSize.width.toFloat(), areaSize.height.toFloat(), current.azimuth)
        ui.lightPoke++
        state.updateFlatLighting(current.copy(azimuth = angles.azimuth, elevation = angles.elevation))
    } else null
    val grammar = LocalConveyGrammar.current
    val guideAlpha by animateFloatAsState(if (guideOn) 1f else 0f, grammar[if (guideOn) "reveal" else "dismiss"], label = "lightGuide")
    Box(modifier.onGloballyPositioned { originInRoot = it.positionInRoot(); areaSize = it.size }) {
    // The picture is the engaged element: while the stencil updates it gives way a little and fills in place.
    Column(Modifier.fillMaxSize().conveyYield(
        if (state.updating) ConveyYield.Determinate(state.processingProgress) else ConveyYield.Idle,
        fillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
    )) {
        if (source != null) StatusLine(state)
        when (active) {
            WorkspaceView.PREVIEW, WorkspaceView.PREPARED -> Preview(state, ui, pick, lightAt, Modifier.weight(1f).fillMaxWidth())
            WorkspaceView.MASKING -> {
                val automatic = state.automaticMask
                if (source == null || automatic == null) WorkspacePlaceholder("Finding the subject…", Modifier.weight(1f))
                else {
                    val strokes = ui.maskDraft; val overlay = ui.maskOverlay
                    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, source, automatic, strokes, overlay) {
                        value = null
                        // A failed preview render must leave the source visible, never end the session.
                        value = runCatching {
                            val rendered = withContext(Dispatchers.Default) {
                                val corrected = MaskCorrections.apply(source, automatic, strokes).image
                                if (overlay) MaskCorrections.overlay(source, corrected) else corrected
                            }
                            argbToImageBitmap(rendered.pixels, rendered.width, rendered.height)
                        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()
                    }
                    ImageBrushCanvas(source, bitmap, ui.maskRadius,
                        if (ui.maskRestore) Color(0xAA34C983) else Color(0xAAFF1830),
                        if (ui.maskRegion) "Subject mask: tap a region" else "Subject mask: paint with one finger",
                        Modifier.weight(1f).fillMaxWidth(), tapRegion = ui.maskRegion, onNavigate = { ui.gestureHintSeen = true }) {
                        ui.maskDraft = ui.maskDraft + MaskStroke(it, ui.maskRadius, ui.maskRestore, region = ui.maskRegion)
                    }
                    GestureHint(ui, if (ui.maskRegion) "Tap a region to select it" else "Paint with one finger")
                }
            }
            WorkspaceView.DEPTH, WorkspaceView.FALSE_COLOUR, WorkspaceView.SHADED -> {
                val subject = state.depthSubject; val inferred = state.inferredDepth
                if (subject == null || inferred == null) WorkspacePlaceholder("No depth yet. Load it in Light.", Modifier.weight(1f))
                else {
                    val draft = ui.depthDraft
                    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, subject, inferred, draft, active) {
                        delay(100)
                        value = runCatching {
                            val image = withContext(Dispatchers.Default) {
                                if (active == WorkspaceView.SHADED) DepthLighting.relight(subject, draft.apply(inferred, subject),
                                    LightingParams(enabled = true, flatMatteMix = 1f, elevation = 35f, ambient = .2f, intensity = 1f))
                                else draft.preview(inferred, subject, active == WorkspaceView.FALSE_COLOUR)
                            }
                            argbToImageBitmap(image.pixels, image.width, image.height)
                        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()
                    }
                    ImageBrushCanvas(subject, bitmap, ui.depthRadius, Color(0xAA14D6CF), "Depth map: paint with one finger",
                        Modifier.weight(1f).fillMaxWidth(), onNavigate = { ui.gestureHintSeen = true }) {
                        ui.depthDraft = ui.depthDraft.copy(strokes = ui.depthDraft.strokes +
                            DepthStroke(it, ui.depthRadius, ui.depthMode, ui.depthStrength, ui.depthHardness, ui.depthTarget))
                    }
                    GestureHint(ui, "Paint height with one finger")
                }
            }
            WorkspaceView.ORBIT, WorkspaceView.OCCLUSION -> {
                val scene = state.reliefScene; val light = state.lighting
                val yaw = ui.yaw; val pitch = ui.pitch; val shadowOnly = active == WorkspaceView.OCCLUSION
                if (scene == null) WorkspacePlaceholder("Building the 3D scene…", Modifier.weight(1f))
                else {
                    val effects = state.preparedAdjustments
                    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, scene, light, yaw, pitch, shadowOnly, effects) {
                        value = null
                        delay(80)
                        // A failed diagnostic render must leave the placeholder, never end the session.
                        value = runCatching {
                            val rendered = withContext(Dispatchers.Default) {
                                val image = scene.renderOrbit(light, yaw, pitch, shadowOnly)
                                if (shadowOnly) image else effects.apply(image)
                            }
                            argbToImageBitmap(rendered.pixels, rendered.width, rendered.height)
                        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()
                    }
                    bitmap?.let { DiagnosticImage(it, active.label, Modifier.weight(1f).fillMaxWidth()) }
                        ?: WorkspacePlaceholder("Rendering…", Modifier.weight(1f))
                }
            }
            WorkspaceView.LAYERS, WorkspaceView.CUT_RISKS -> {
                val stencil = state.separation
                val sheet = state.shownSheet
                if (stencil == null) WorkspacePlaceholder("Making the stencil…", Modifier.weight(1f))
                else {
                    SheetStrip(stencil.sheets, sheet, state::show, alwaysScroll = true)
                    if (active == WorkspaceView.CUT_RISKS) {
                        if (sheet == null || sheet !in stencil.sheets.indices) WorkspacePlaceholder("Choose a sheet above", Modifier.weight(1f))
                        else key(stencil, sheet, ui.printWidthMm, ui.safeBridgeWidthMm) {
                            CutInspectionView(stencil, sheet, ui.printWidthMm.toDouble(), ui.safeBridgeWidthMm.toDouble())
                        }
                    } else {
                        val bitmap = remember(stencil, sheet) { argbToImageBitmap(stencil.render(sheet), stencil.width, stencil.height) }
                        DiagnosticImage(bitmap, sheet?.let { "Sheet ${it + 1}" } ?: "All sheets", Modifier.weight(1f).fillMaxWidth())
                    }
                }
            }
        }
    }
    if (state.updating) {
        // No bar of its own: the picture above fills in place and the status line shows the percentage.
        // This node gives assistive technology the progress value under the same name.
        Spacer(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(3.dp).semantics {
            contentDescription = "Updating stencil"
            progressBarRangeInfo = ProgressBarRangeInfo(state.processingProgress.coerceIn(0f, 1f), 0f..1f)
        })
    }
    if (guideAlpha > 0.01f) {
        LightGuide(flatLight.azimuth, flatLight.elevation, flatLight.intensity, null, Modifier.matchParentSize(), guideAlpha)
    }
    }
}

@Composable
private fun WorkspacePlaceholder(message: String, modifier: Modifier) {
    Box(modifier.fillMaxWidth().checkerboard(), contentAlignment = Alignment.Center) { Text(message) }
}

/**
 * Whether the work is saved, and the stencil's progress while it is being made. Shown in place above
 * the picture; nothing blocks the screen. Each part's accessible name is its visible text.
 */
@Composable
private fun StatusLine(state: StencilState) {
    val scheme = MaterialTheme.colorScheme
    val warning = state.workspaceWarning
    val saved = warning ?: if (state.workspaceSaved) "Saved" else "Saving…"
    Row(Modifier.fillMaxWidth().padding(horizontal = Space.s), horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalAlignment = Alignment.CenterVertically) {
        if (warning == null) Box(Modifier.size(Space.s).background(if (state.workspaceSaved) scheme.primary else scheme.outline, CircleShape))
        Text(saved, modifier = Modifier.weight(1f).semantics { contentDescription = saved },
            style = MaterialTheme.typography.labelSmall, color = if (warning == null) scheme.onSurfaceVariant else scheme.error)
        if (state.updating) {
            val progress = "Updating stencil ${(state.processingProgress.coerceIn(0f, 1f) * 100).roundToInt()}%"
            Text(progress, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        }
    }
}

/** What a finger does on the picture, in one line under it. The two-finger part shows until it has been used once. */
@Composable
private fun GestureHint(ui: StudioUi, action: String?) {
    val parts = listOfNotNull(action, if (ui.gestureHintSeen) null else "Two fingers zoom and pan")
    if (parts.isEmpty()) return
    Text(parts.joinToString(". ") + ".", style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.s, vertical = Space.xs))
}

/** Zoomable non-painting diagnostic viewer using the same fitted pane as the comparison. */
@Composable
private fun DiagnosticImage(bitmap: androidx.compose.ui.graphics.ImageBitmap, label: String, modifier: Modifier) {
    var view by remember(bitmap.width, bitmap.height) { mutableStateOf(ViewTransform.Identity) }
    fun content(bounds: IntSize): Pair<Float, Float> {
        val f = minOf(bounds.width.toFloat() / bitmap.width, bounds.height.toFloat() / bitmap.height)
        return bitmap.width * f to bitmap.height * f
    }
    PreviewPane(label, bitmap, view.scale, Offset(view.panX, view.panY), { centroid, factor, delta, bounds ->
        val (cw, ch) = content(bounds)
        val focus = centroid - Offset(bounds.width / 2f, bounds.height / 2f)
        view = view.transformedBy(focus.x, focus.y, factor, delta.x, delta.y, cw, ch, bounds.width.toFloat(), bounds.height.toFloat())
    }, { at, bounds ->
        val (cw, ch) = content(bounds)
        val focus = at - Offset(bounds.width / 2f, bounds.height / 2f)
        view = view.doubleTapped(focus.x, focus.y, cw, ch, bounds.width.toFloat(), bounds.height.toFloat())
    }, null, {}, modifier)
}


/**
 * A permanent comparison workspace. Source and generated result share the same zoom and pan,
 * so a detail is never found on one side and lost on the other.
 */
@Composable
private fun Preview(state: StencilState, ui: StudioUi, pick: () -> Unit, lightAt: ((Offset) -> Unit)?, modifier: Modifier) {
    var split by remember { mutableStateOf(true) }
    var view by remember { mutableStateOf(ViewTransform.Identity) }
    var paneBounds by remember { mutableStateOf(IntSize.Zero) }
    val zoom = view.scale
    val pan = Offset(view.panX, view.panY)
    val sourceBitmap = remember(state.source) {
        state.source?.let { argbToImageBitmap(it.pixels, it.width, it.height) }
    }
    // Opening a new image always starts at 1x.
    LaunchedEffect(state.source) { view = ViewTransform.Identity }
    // ContentScale.Fit may letterbox images. The fitted content rather than the containing pane
    // determines how far an image can move without disappearing under the clipping rectangle.
    fun fitted(bounds: IntSize): Pair<Float, Float> {
        val source = state.source
        if (source == null || bounds.width <= 0 || bounds.height <= 0) return 0f to 0f
        val f = minOf(bounds.width.toFloat() / source.width, bounds.height.toFloat() / source.height)
        return source.width * f to source.height * f
    }
    val applyTransform: (Offset, Float, Offset, IntSize) -> Unit = { centroid, factor, delta, bounds ->
        if (factor != 1f) ui.gestureHintSeen = true
        val (cw, ch) = fitted(bounds)
        val focus = centroid - Offset(bounds.width / 2f, bounds.height / 2f)
        view = view.transformedBy(focus.x, focus.y, factor, delta.x, delta.y, cw, ch, bounds.width.toFloat(), bounds.height.toFloat())
    }
    val doubleTap: (Offset, IntSize) -> Unit = { at, bounds ->
        val (cw, ch) = fitted(bounds)
        val focus = at - Offset(bounds.width / 2f, bounds.height / 2f)
        view = view.doubleTapped(focus.x, focus.y, cw, ch, bounds.width.toFloat(), bounds.height.toFloat())
    }
    val zoomTo: (Float) -> Unit = { target ->
        val (cw, ch) = fitted(paneBounds)
        view = view.zoomedAbout(0f, 0f, target / view.scale, cw, ch, paneBounds.width.toFloat(), paneBounds.height.toFloat())
    }
    LaunchedEffect(split, paneBounds) {
        val (cw, ch) = fitted(paneBounds)
        view = view.clamped(cw, ch, paneBounds.width.toFloat(), paneBounds.height.toFloat())
    }

    Box(modifier.background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
                horizontalArrangement = Arrangement.spacedBy(Space.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.weight(1f))
                if (state.source != null) {
                    for (compare in listOf(true, false)) {
                        val chosen = split == compare
                        ConveyChip(
                            label = { Text(if (compare) "Side by side" else "Result only", style = MaterialTheme.typography.labelLarge) },
                            selected = chosen,
                            onClick = { split = compare },
                            selectedColor = MaterialTheme.colorScheme.primary,
                            selectedContentColor = MaterialTheme.colorScheme.onPrimary,
                            unselectedColor = MaterialTheme.colorScheme.surfaceVariant,
                            unselectedContentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.touchTarget().semantics(mergeDescendants = true) {
                                role = Role.RadioButton; selected = chosen
                                onClick(label = null) { split = compare; true }
                            },
                        )
                    }
                }
            }
            val stencil = state.separation
            val composite = remember(stencil) { stencil?.let { argbToImageBitmap(it.render(), it.width, it.height) } }
            val result = if (state.viewProcessedImage) state.preview else composite ?: state.preview
            if (result == null) {
                Box(Modifier.weight(1f).fillMaxWidth().checkerboard(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Space.l)) {
                        Text("Stencil Artist", style = MaterialTheme.typography.displaySmall)
                        Text("Make spray-paint stencils from an image.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ConveyAction(
                            onClick = pick, weight = ConveyWeight.Hero,
                            purpose = "Open the image to turn into a stencil",
                            produces = ConveyOutcome.StateChange("an image is loaded and the studio opens on it"),
                            modifier = Modifier.conveyGateLocation(conveyGateOf(IMAGE_GATE, false)),
                        ) { Text("Open image") }
                    }
                }
            } else {
                val resultLabel = if (state.viewProcessedImage) "Prepared image" else "Stencil"
                if (split && sourceBitmap != null) {
                    Row(Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        PreviewPane("Source", sourceBitmap, zoom, pan, applyTransform, doubleTap, lightAt,
                            { paneBounds = it }, Modifier.weight(1f).fillMaxHeight())
                        PreviewPane(resultLabel, result, zoom, pan, applyTransform, doubleTap, lightAt,
                            { paneBounds = it }, Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    PreviewPane(resultLabel, result, zoom, pan, applyTransform, doubleTap, lightAt,
                        { paneBounds = it }, Modifier.weight(1f).fillMaxWidth())
                }
            }
            if (result != null) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) { GestureHint(ui, if (lightAt != null) "Drag to move the light" else null) }
                    OutlinedButton(onClick = { zoomTo(zoom / 1.5f) },
                        enabled = zoom > 1f,
                        modifier = Modifier.touchTarget().semantics { contentDescription = "Zoom out" }) { Text("−") }
                    val percent = "${(zoom * 100).roundToInt()}%"
                    OutlinedButton(onClick = { zoomTo(1f) },
                        // The name starts with the visible percentage, then says what pressing it does.
                        modifier = Modifier.touchTarget().semantics { contentDescription = "$percent, reset zoom" }) {
                        Text(percent)
                    }
                    OutlinedButton(onClick = { zoomTo(zoom * 1.5f) },
                        enabled = zoom < 8f,
                        modifier = Modifier.touchTarget().semantics { contentDescription = "Zoom in" }) { Text("+") }
                }
            }
        }
    }
}

/** The viewer owns no image processing: transform gestures alter only its clipped presentation. */
@Composable
private fun PreviewPane(
    title: String,
    bitmap: androidx.compose.ui.graphics.ImageBitmap,
    zoom: Float,
    pan: Offset,
    onTransform: (Offset, Float, Offset, IntSize) -> Unit,
    onDoubleTap: (Offset, IntSize) -> Unit,
    lightAt: ((Offset) -> Unit)?,
    onBounds: (IntSize) -> Unit,
    modifier: Modifier = Modifier,
) {
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val transform by rememberUpdatedState(onTransform)
    val tapped by rememberUpdatedState(onDoubleTap)
    val light by rememberUpdatedState(lightAt)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text(title, modifier = Modifier.padding(horizontal = Space.s),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(
            Modifier.weight(1f).fillMaxWidth().clip(MaterialTheme.shapes.large)
                .checkerboard().onSizeChanged { bounds = it; onBounds(it) }
                .onGloballyPositioned { origin = it.positionInRoot() }
                // Two fingers always pinch and pan. One finger places the light when the Light stage
                // asks for it, otherwise pans a zoomed picture. A second finger owns the rest of the gesture.
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var multi = false
                        var moved = false
                        var last = down.position
                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            if (pressed >= 2) {
                                multi = true
                                if (event.changes.count { it.pressed && it.previousPressed } >= 2) {
                                    transform(event.calculateCentroid(useCurrent = false), event.calculateZoom(), event.calculatePan(), size)
                                    event.changes.forEach { it.consume() }
                                }
                            } else if (!multi && pressed == 1) {
                                val c = event.changes.first { it.pressed }
                                last = c.position
                                if (c.position != c.previousPosition) {
                                    // Finger jitter below the touch slop is still a tap, so double-tap zoom keeps working.
                                    if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                                    if (moved) {
                                        val place = light
                                        if (place != null) place(origin + c.position)
                                        else transform(c.position, 1f, c.position - c.previousPosition, size)
                                        c.consume()
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(Unit) {
                    // A single tap puts the light there; onTap waits out the double-tap window, so a double tap only zooms.
                    detectTapGestures(onDoubleTap = { tapped(it, size) }, onTap = { light?.invoke(origin + it) })
                },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                bitmap = bitmap,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = zoom
                    scaleY = zoom
                    translationX = pan.x
                    translationY = pan.y
                },
            )
        }
    }
}

/** The one picture each stage opens on. */
private fun stageDefaultView(state: StencilState, step: Int): WorkspaceView = when (step) {
    1 -> if (state.removeBackground) WorkspaceView.MASKING else WorkspaceView.PREPARED
    3, 4 -> WorkspaceView.PREPARED
    6 -> WorkspaceView.LAYERS
    else -> WorkspaceView.PREVIEW
}

/** Alternatives a stage offers in its own controls; the first is the default. */
private fun stageViews(state: StencilState, step: Int): List<WorkspaceView> = when {
    step == 3 && (state.lighting.enabled || state.flatLighting.enabled) -> buildList {
        add(WorkspaceView.PREPARED); addAll(DEPTH_VIEWS)
        if (state.lighting.enabled) { add(WorkspaceView.ORBIT); add(WorkspaceView.OCCLUSION) }
    }
    step == 6 -> listOf(WorkspaceView.LAYERS, WorkspaceView.PREVIEW, WorkspaceView.CUT_RISKS)
    else -> listOf(stageDefaultView(state, step))
}

/** The stored view if this stage offers it, else the stage's default. */
private fun StudioUi.shownView(state: StencilState): WorkspaceView =
    if (state.source == null) WorkspaceView.PREVIEW
    else view.takeIf { it in stageViews(state, step) } ?: stageDefaultView(state, step)

/** Compact labelled choice of the picture a stage shows; the workspace has no tab row of its own. */
@Composable
private fun ShowChoice(state: StencilState, ui: StudioUi) {
    val options = stageViews(state, ui.step)
    if (options.size < 2) return
    val current = ui.shownView(state)
    Label("Show")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
        for (option in options) {
            val label = when (option) {
                WorkspaceView.PREPARED -> "Image"
                WorkspaceView.PREVIEW -> "Source and stencil"
                WorkspaceView.DEPTH -> "Depth map"
                else -> option.label
            }
            val chosen = current == option
            val choose = {
                ui.view = option
                if (option == WorkspaceView.PREPARED) state.showProcessed(true)
                else if (option == WorkspaceView.PREVIEW) state.showProcessed(false)
            }
            ConveyChip(
                label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                selected = chosen,
                onClick = choose,
                selectedColor = MaterialTheme.colorScheme.primary,
                selectedContentColor = MaterialTheme.colorScheme.onPrimary,
                unselectedColor = MaterialTheme.colorScheme.surfaceVariant,
                unselectedContentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.touchTarget().semantics(mergeDescendants = true) {
                    role = Role.RadioButton; selected = chosen
                    onClick(label = null) { choose(); true }
                },
            )
        }
    }
}

/** Navigate through the studio without discarding unapplied mask or depth edits. */
private fun StudioUi.openStep(state: StencilState, next: Int) {
    if (step == 1 && state.removeBackground && maskDraft != state.maskStrokes && next != step) {
        state.fail("Apply or discard your mask edits before leaving Subject.")
    } else if (step == 3 && depthDraft != state.depthEdits && next != step) {
        state.fail("Apply or discard your depth edits before leaving Light.")
    } else if (next <= 0 || state.source != null) {
        step = next.coerceIn(STUDIO_STEPS.indices)
        view = stageDefaultView(state, step)
        if (step == 1 || step == 3 || step == 4) state.showProcessed(true) else state.show(state.shownSheet)
    }
}

@Composable
private fun Controls(state: StencilState, ui: StudioUi, pick: () -> Unit, modifier: Modifier) = with(ui) {
    val tone = state.toneParams
    val colour = state.colorParams
    val saver = rememberFileSaver()
    val stencilSharer = rememberStencilPackSharer()
    val exportScope = rememberCoroutineScope()
    var exporting by remember { mutableStateOf<String?>(null) }
    // A temporarily blank or malformed number must not silently export its previous value.
    var invalidCutterDrafts by remember { mutableStateOf(emptySet<String>()) }
    val recordCutterDraft: (String, String, Boolean) -> Unit = { field, raw, whole ->
        val number = raw.replace(',', '.').toDoubleOrNull()
        val valid = number != null && number.isFinite() &&
            (!whole || (number in 1.0..1000.0 && number == number.toInt().toDouble()))
        invalidCutterDrafts = if (valid) invalidCutterDrafts - field else invalidCutterDrafts + field
    }
    var advancedLight by remember { mutableStateOf(false) }
    var advancedEdges by remember { mutableStateOf(false) }
    val stepScroll = rememberScrollState()
    LaunchedEffect(step) { stepScroll.scrollTo(0) }
    // The Android picker completes asynchronously. Keep every export control locked until the
    // result callback, not merely until the file bytes have been passed to the picker.
    fun startExport(label: String, build: (Separation) -> ExportFile) {
        if (exporting != null || state.busy) return
        val snapshot = state.separation ?: return
        exporting = label
        exportScope.launch {
            try {
                val file = withContext(Dispatchers.Default) { build(snapshot) }
                if (state.separation !== snapshot) {
                    state.fail("Stencil changed during export. Export the updated stencil instead.")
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
        if (exporting != null || state.busy) return
        val snapshot = state.separation ?: return
        exporting = "StencilPack share"
        exportScope.launch {
            try {
                val file = withContext(Dispatchers.Default) { RasterExports.stencilPack(snapshot) }
                if (state.separation !== snapshot) {
                    state.fail("Stencil changed before sharing. Export the updated stencil instead.")
                } else {
                    stencilSharer.share(file)
                }
            } catch (error: Exception) {
                state.fail("StencilPack sharing failed: " + (error.message ?: "unknown error"))
            } finally {
                exporting = null
            }
        }
    }

    val canExport = state.separation != null && !state.busy && exporting == null
    val exportGate = conveyGateOf(EXPORT_GATE, canExport)
    val exportWaiting = when {
        state.separation == null -> "Available when the stencil is made."
        state.busy -> "Available when the update finishes."
        exporting != null -> "Finishing $exporting first."
        else -> null
    }
    Column(modifier.background(MaterialTheme.colorScheme.surface)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(stepScroll).padding(Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.l),
        ) {
        // With no image the picture area holds the one "Open image" action; here it only replaces the image.
        if (step == 0 && state.source != null) {
            OutlinedButton(onClick = pick, modifier = Modifier.fillMaxWidth()) { Text("Open another image") }
        }
        state.workspaceWarning?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        state.message?.let { Text(it, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium) }

        val shownView = shownView(state)
        if (step == 6 && state.source != null) ShowChoice(state, ui)
        if (step == 6 && shownView == WorkspaceView.CUT_RISKS) {
            LabelledSlider("Print width", printWidthMm.roundToInt().toString() + " mm", printWidthMm, 50f..1000f) { printWidthMm = it }
            LabelledSlider("Minimum bridge width", oneDecimal(safeBridgeWidthMm) + " mm", safeBridgeWidthMm, .5f..5f) { safeBridgeWidthMm = it }
        }

        if (step == 1) Section("Background") {
            ChipRow {
                Choice("Cut out subject", state.removeBackground) { view = WorkspaceView.MASKING; state.removeBackground(true) }
                Choice("Keep whole frame", !state.removeBackground) { view = WorkspaceView.PREVIEW; state.removeBackground(false) }
            }
        }
        if (step == 1 && state.removeBackground) Section("Edge detection") {
            ChipRow {
                Choice("Mask and depth", state.depthAssistedBackground) { state.depthAssistedBackground(true) }
                Choice("Mask only", !state.depthAssistedBackground) { state.depthAssistedBackground(false) }
            }
        }

        if (step == 1 && state.removeBackground) {
            val source = state.source
            val automatic = state.automaticMask
            if (source != null && automatic != null) Section("Correct the mask") {
                SubjectMaskControls(source, ui, state.maskStrokes) {
                    state.updateMaskEdits(source, maskDraft)
                }
            }
        }

        if (step == 4) Section("Before lighting") {
            ImageAdjustmentEditor(state.sourceAdjustments, state::updateSourceAdjustments)
        }

        if (step == 3) Section("Lighting") {
            val light = state.lighting
            val flat = state.flatLighting
            val unlit = !light.enabled && !flat.enabled
            ChipRow {
                Choice("Original", !light.enabled && !flat.enabled) {
                    if (flat.enabled) state.updateFlatLighting(flat.copy(enabled = false))
                    else state.updateLighting(light.copy(enabled = false))
                }
                Choice("Depth relight", flat.enabled) {
                    state.updateFlatLighting(flat.copy(enabled = true))
                }
                Choice("3D scene", light.enabled) {
                    state.updateLighting(light.copy(enabled = true))
                }
            }
            if (!unlit) ShowChoice(state, ui)
            if (flat.enabled) {
                LabelledSlider("Light azimuth", flat.azimuth.roundToInt().toString() + "°", flat.azimuth, -180f..180f) {
                    ui.lightPoke++; state.updateFlatLighting(flat.copy(azimuth = it))
                }
                LabelledSlider("Light elevation", flat.elevation.roundToInt().toString() + "°", flat.elevation, 0f..90f) {
                    ui.lightPoke++; state.updateFlatLighting(flat.copy(elevation = it))
                }
                LabelledSlider("Intensity", oneDecimal(flat.intensity), flat.intensity, 0f..2f) {
                    ui.lightPoke++; state.updateFlatLighting(flat.copy(intensity = it))
                }
                LabelledSlider("Ambient", oneDecimal(flat.ambient), flat.ambient, 0f..1f) {
                    state.updateFlatLighting(flat.copy(ambient = it))
                }
                LabelledSlider("Relief strength", oneDecimal(flat.depthStrength), flat.depthStrength, 0f..10f) {
                    state.updateFlatLighting(flat.copy(depthStrength = it))
                }
                LabelledSlider("Matte mix", (flat.flatMatteMix * 100).roundToInt().toString() + "%", flat.flatMatteMix, 0f..1f) {
                    state.updateFlatLighting(flat.copy(flatMatteMix = it))
                }
                Hint("Matte mix swaps image colour for white so the new light shows in dark areas. It shades; it casts no shadows.")
                ToggleRow("Reverse depth", flat.reverseDepth) { state.updateFlatLighting(flat.copy(reverseDepth = it)) }
            }
            if (light.enabled) {
                Label("Surface")
                ChipRow {
                    Choice("Image colours", light.useSourceTexture) {
                        state.updateLighting(light.copy(useSourceTexture = true))
                    }
                    Choice("Solid colour", !light.useSourceTexture) {
                        state.updateLighting(light.copy(useSourceTexture = false, surfaceColor = state.baseColour))
                    }
                }
                if (!light.useSourceTexture) {
                    SceneRgbEditor("Surface colour", light.surfaceColor) {
                        state.updateLighting(light.copy(surfaceColor = it))
                    }
                }
                ToggleRow("Receive shadows on backdrop", light.receiverEnabled) {
                    state.updateLighting(light.copy(receiverEnabled = it))
                }
                if (light.receiverEnabled) {
                    Hint("The backdrop fills the frame and is cut as part of the stencil.")
                    SceneRgbEditor("Backdrop colour", light.receiverColor) {
                        state.updateLighting(light.copy(receiverColor = it))
                    }
                    LabelledSlider("Backdrop gap", (light.receiverGap * 100).roundToInt().toString() + "% of image edge",
                        light.receiverGap, .01f.. .2f) { state.updateLighting(light.copy(receiverGap = it)) }
                }
                OutlinedButton(onClick = { advancedLight = !advancedLight },
                    modifier = Modifier.fillMaxWidth()) {
                    Text(if (advancedLight) "Hide light controls" else "Show light controls")
                }
            }
            if (light.enabled) {
                val scene = state.reliefScene
                if (scene != null && !state.busy && (shownView == WorkspaceView.ORBIT || shownView == WorkspaceView.OCCLUSION)) {
                    LabelledSlider("Orbit yaw", yaw.roundToInt().toString() + "°", yaw, -180f..180f) { yaw = it; if (view != WorkspaceView.OCCLUSION) view = WorkspaceView.ORBIT }
                    LabelledSlider("Orbit pitch", pitch.roundToInt().toString() + "°", pitch, -80f..80f) { pitch = it; if (view != WorkspaceView.OCCLUSION) view = WorkspaceView.ORBIT }
                    Hint("Orbit and occlusion are for checking only. The stencil uses the front view.")
                }
            }
            if (light.enabled && advancedLight) {
                SceneLightsEditor(light, state::updateLighting)
                LabelledSlider("Ambient light", formatLightValue(light.ambient),
                    light.ambient, 0f..2f) { state.updateLighting(light.copy(ambient = it)) }
                LabelledSlider("Depth strength", formatLightValue(light.depthStrength),
                    light.depthStrength, 0f..10f) { state.updateLighting(light.copy(depthStrength = it)) }
                LabelledSlider("Extrusion thickness", formatLightValue(light.extrusionThickness),
                    light.extrusionThickness, .01f..0.5f) { state.updateLighting(light.copy(extrusionThickness = it)) }
                ToggleRow("Reverse depth", light.reverseDepth) { state.updateLighting(light.copy(reverseDepth = it)) }
                ToggleRow("Cast shadows", light.castShadows) { state.updateLighting(light.copy(castShadows = it)) }
            }
        }

        if (step == 3 && (state.flatLighting.enabled || (state.lighting.enabled && state.lighting.useSourceTexture))) {
            Section("Original light") {
                val original = state.originalLightCompensation
                Hint("Reduces shading from the light in the photo. Cast shadows and blown highlights stay.")
                LabelledSlider("Reduce original light", (original.amount * 100).roundToInt().toString() + "%", original.amount, 0f..1f) {
                    state.updateOriginalLightCompensation(original.copy(amount = it))
                }
                if (original.amount > 0f) {
                    LabelledSlider("Original azimuth", original.azimuth.roundToInt().toString() + "°", original.azimuth, -180f..180f) {
                        state.updateOriginalLightCompensation(original.copy(azimuth = it))
                    }
                    LabelledSlider("Original elevation", original.elevation.roundToInt().toString() + "°", original.elevation, 0f..90f) {
                        state.updateOriginalLightCompensation(original.copy(elevation = it))
                    }
                    LabelledSlider("Original ambient", oneDecimal(original.ambient), original.ambient, .15f..1f) {
                        state.updateOriginalLightCompensation(original.copy(ambient = it))
                    }
                    LabelledSlider("Original depth strength", oneDecimal(original.depthStrength), original.depthStrength, 0f..10f) {
                        state.updateOriginalLightCompensation(original.copy(depthStrength = it))
                    }
                    ToggleRow("Reverse original depth", original.reverseDepth) {
                        state.updateOriginalLightCompensation(original.copy(reverseDepth = it))
                    }
                }
            }
        }

        if (step == 3 && (state.lighting.enabled || state.flatLighting.enabled)) Section("Depth") {
            val original = state.source
            val subject = state.depthSubject
            val inferred = state.inferredDepth
            if (original != null && subject != null && inferred != null) {
                DepthGeometryControls(subject, ui, state.depthEdits) {
                    state.updateDepthEdits(original, depthDraft)
                }
            } else if (original != null) {
                OutlinedButton(onClick = { view = WorkspaceView.DEPTH; state.requestDepth() }, enabled = !state.busy) { Text("Load depth") }
                if (state.busy) Hint("Available when the update finishes.")
            }
        }

        if (step == 4) Section("After lighting") {
            ImageAdjustmentEditor(state.preparedAdjustments, state::updatePreparedAdjustments)
        }

        if (step == 2) {
        Section("Separate by") {
            ChipRow {
                Choice("Colour", state.mode == SeparationMode.COLOUR) { state.selectMode(SeparationMode.COLOUR) }
                Choice("Tone", state.mode == SeparationMode.TONE) { state.selectMode(SeparationMode.TONE) }
            }
        }

        if (!state.snapped) Section("Layers") {
            Stepper(
                value = state.sheetCount,
                range = 1..state.maxSheets,
                label = "layers",
                onChange = state::setSheetCount,
            )
        }

        if (state.mode == SeparationMode.COLOUR) PaintSection(state)
        else Section("Paint") {
            ChipRow {
                Choice("Decide colours later", state.customPalette == null) { state.useCustomPalette(false) }
                Choice("Choose colours now", state.customPalette != null) { state.useCustomPalette(true) }
            }
            if (state.customPalette != null) FreePaletteEditor(state)
            else Hint("Assign paint colours in Check cuts.")
        }

        if (state.mode == SeparationMode.TONE) {
            Section("First coat") {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    for ((base, name) in listOf(Base.AUTO to "Auto", Base.DARK to "Dark", Base.LIGHT to "Light")) {
                        Choice(name, selected = tone.base == base, modifier = Modifier.weight(1f)) {
                            state.update(tone.copy(base = base))
                        }
                    }
                }
            }
        } else {
            Section("Paint order") {
                ChipRow {
                    for ((order, name) in listOf(
                        ColorOrder.AUTO to "Auto", ColorOrder.LIGHT_TO_DARK to "Light to dark",
                        ColorOrder.DARK_TO_LIGHT to "Dark to light", ColorOrder.LARGEST_FIRST to "Largest first",
                    )) {
                        Choice(name, selected = colour.order == order) { state.update(colour.copy(order = order)) }
                    }
                }
            }
        }

        }
        if (step == 5) {
        // Smoothing is a median filter and must be odd: the slider counts in steps of two.
        if (advancedEdges) LabelledSlider("Smoothing", "${state.smoothing} px", (state.smoothing - 1) / 2f, 0f..15f) {
            state.setSmoothing(it.roundToInt() * 2 + 1)
        }
        if (advancedEdges) LabelledSlider("Gap closing", "${state.closing} px", state.closing.toFloat(), 1f..25f) {
            state.setClosing(it.roundToInt())
        }
        Section("Openings") {
            ChipRow {
                Choice("Solid shapes", !state.strokeBased) { state.useStrokeBased(false) }
                Choice("Brush marks", state.strokeBased) { state.useStrokeBased(true) }
            }
            if (state.strokeBased && state.supportsNeuralStrokes) {
                val importModel = rememberNeuralModelImporter({ state.selectStrokeEngine(state.strokeEngine) }, state::fail)
                ChipRow {
                    for (engine in StrokeEngine.entries) {
                        Choice(engine.label, selected = state.strokeEngine == engine) { state.selectStrokeEngine(engine) }
                    }
                }
                val parts = when (state.strokeEngine) {
                    StrokeEngine.TRANSFORMER -> listOf(NeuralModelPart.PAINT_TRANSFORMER)
                    StrokeEngine.COMPOSITIONAL -> listOf(NeuralModelPart.COMPOSITIONAL_REGION, NeuralModelPart.COMPOSITIONAL_PAINTER)
                    StrokeEngine.PROCEDURAL -> emptyList()
                }
                if (parts.isNotEmpty()) Hint("This engine needs a model file. None is included: import it below first.")
                for (part in parts) OutlinedButton(onClick = { importModel(part) }) { Text("Import ${part.fileName}") }
            }
            if (state.strokeBased && state.strokeEngine == StrokeEngine.PROCEDURAL) {
                LabelledSlider(
                    "Brush size",
                    "${state.strokeWidthPixels} px",
                    state.strokeWidthPixels.toFloat(),
                    StrokeStyler.MIN_BRUSH_WIDTH_PIXELS.toFloat()..StrokeStyler.MAX_BRUSH_WIDTH_PIXELS.toFloat(),
                ) { state.chooseStrokeWidth(it.roundToInt()) }
                Hint("Areas narrower than the brush stay solid.")
            }
        }
        OutlinedButton(onClick = { advancedEdges = !advancedEdges }, modifier = Modifier.fillMaxWidth()) {
            Text(if (advancedEdges) "Hide edge cleanup" else "Show edge cleanup")
        }
        if (state.mode == SeparationMode.TONE && advancedEdges) {
            LabelledSlider("Tonal bias", tone.bias.let { if (it > 0) "+$it" else "$it" }, tone.bias.toFloat(), -100f..100f) {
                state.update(tone.copy(bias = it.roundToInt()))
            }
        }

        }
        if (step == 6 && state.snapped) PaintListSection(state)
        if (step == 6 && !state.snapped && state.separation != null) Section("Assign paint to layers") {
            FreePaletteEditor(state, existing = true)
        }

        if (step == 7) {
            state.separation?.let { stencil ->
                Text(
                    "Transparent PNG, ${stencil.width} × ${stencil.height} px",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ExportWaiting(exportWaiting)
            ConveyAction(
                onClick = { startExport("Composite PNG") { RasterExports.png(it) } },
                gate = exportGate, fillWidth = true,
                weight = ConveyWeight.Primary,
                purpose = "Save the finished stencil as one transparent PNG",
                produces = ConveyOutcome.ExternalAction("a composite PNG file is saved"),
            ) { Text("Export composite PNG") }
            state.shownSheet?.let { sheet ->
                ConveyAction(
                    onClick = { startExport("Sheet ${sheet + 1} PNG") { RasterExports.png(it, sheet) } },
                    gate = exportGate, fillWidth = true,
                ) { Text("Export sheet ${sheet + 1} PNG") }
            }
            ConveyAction(
                onClick = { startExport("StencilPack") { RasterExports.stencilPack(it) } },
                gate = exportGate, fillWidth = true,
                weight = ConveyWeight.Primary,
                purpose = "Save the layers as a StencilPack for Graffux / GraffitiXR",
                produces = ConveyOutcome.ExternalAction("a layered StencilPack file is saved"),
            ) { Text("Export StencilPack") }
            ConveyAction(
                onClick = ::shareStencilPack,
                gate = exportGate, fillWidth = true,
            ) { Text("Share StencilPack") }
            ConveyAction(
                onClick = { startExport("PNG archive") { RasterExports.allPngsZip(it) } },
                gate = exportGate, fillWidth = true,
            ) { Text("Export all as ZIP") }
            Hint("A StencilPack holds every layer in paint order, for Graffux and GraffitiXR.")
            if (exporting != null) Text(
                "Exporting ${exporting}…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (step == 8 || step == 9) Section("Size") {
            LabelledSlider("Width", printWidthMm.roundToInt().toString() + " mm",
                printWidthMm, 50f..1000f) { printWidthMm = it }
            state.separation?.let { stencil ->
                val heightMm = printWidthMm * stencil.height / stencil.width
                Text(
                    "${printWidthMm.roundToInt()} × ${heightMm.roundToInt()} mm · " +
                        "${oneDecimal(printWidthMm / 25.4f)} × ${oneDecimal(heightMm / 25.4f)} in",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LabelledSlider(
                    "Minimum bridge width",
                    "${oneDecimal(safeBridgeWidthMm)} mm",
                    safeBridgeWidthMm, 0.5f..5f,
                ) { safeBridgeWidthMm = it }
                val nominalBridgeMm = printWidthMm * NOMINAL_BRIDGE_PIXELS / stencil.width
                val belowMaterialMinimum = nominalBridgeMm < safeBridgeWidthMm
                Text(
                    if (belowMaterialMinimum) {
                        "Bridges come out about ${oneDecimal(nominalBridgeMm)} mm wide at this size, under your " +
                            "${oneDecimal(safeBridgeWidthMm)} mm minimum. Widen them before cutting."
                    } else {
                        "Bridges come out about ${oneDecimal(nominalBridgeMm)} mm wide at this size. " +
                            "This is an estimate, not a strength guarantee."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (belowMaterialMinimum) MaterialTheme.colorScheme.error else
                        MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (step == 9) Section("Format") {
            // These rows wrap rather than scroll: a mouse cannot drag a row sideways, and a choice
            // that is off the edge of the panel is a choice nobody finds.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                for (format in CutterFormat.entries) {
                    Choice(format.label, selected = cutterFormat == format) { cutterFormat = format }
                }
            }
            // All cutter formats share the same fit: a preset, user mat, or unlimited roll.
            // Validate through TileSpec and Tiling so an invalid or enormous plan cannot
            // reach a save request. A roll is always one row of full-length strips.
            Label("Fit to")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Choice("One piece", selected = cutterFitChoice == -1) { cutterFitChoice = -1 }
                for ((index, preset) in CUTTER_FITS.withIndex()) {
                    Choice(preset.name, selected = cutterFitChoice == index) { cutterFitChoice = index }
                }
                Choice("Custom mat", selected = cutterFitChoice == CUTTER_FITS.size) {
                    cutterFitChoice = CUTTER_FITS.size
                }
                Choice("Roll", selected = cutterFitChoice == CUTTER_FITS.size + 1) {
                    cutterFitChoice = CUTTER_FITS.size + 1
                }
            }
            val customMat = cutterFitChoice == CUTTER_FITS.size
            val roll = cutterFitChoice == CUTTER_FITS.size + 1
            if (customMat || roll) {
                if (customMat) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        NumberField("Mat width (mm)", cutterCustomWidthMm, 1,
                            { cutterCustomWidthMm = it }, Modifier.weight(1f),
                            onDraft = { recordCutterDraft("matWidth", it, false) })
                        NumberField("Mat height (mm)", cutterCustomHeightMm, 1,
                            { cutterCustomHeightMm = it }, Modifier.weight(1f),
                            onDraft = { recordCutterDraft("matHeight", it, false) })
                    }
                } else {
                    NumberField("Roll width (mm)", cutterRollWidthMm, 1, { cutterRollWidthMm = it },
                        onDraft = { recordCutterDraft("rollWidth", it, false) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    NumberField("Edge margin (mm)", cutterEdgeMm, 2,
                        { cutterEdgeMm = it }, Modifier.weight(1f),
                            onDraft = { recordCutterDraft("edge", it, false) })
                    NumberField("Tile overlap (mm)", cutterOverlapMm, 2,
                        { cutterOverlapMm = it }, Modifier.weight(1f),
                            onDraft = { recordCutterDraft("overlap", it, false) })
                }
            }
            val fitResult = runCatching {
                when (cutterFitChoice) {
                    -1 -> null
                    in CUTTER_FITS.indices -> CUTTER_FITS[cutterFitChoice]
                    CUTTER_FITS.size -> TileSpec.custom(
                        cutterCustomWidthMm, cutterCustomHeightMm, cutterEdgeMm, cutterOverlapMm,
                    )
                    else -> TileSpec.roll(cutterRollWidthMm, cutterEdgeMm, cutterOverlapMm)
                }
            }
            val fit = fitResult.getOrNull()
            val stencil = state.separation
            val tilePlan = if (fit != null && stencil != null) runCatching {
                Tiling.plan(
                    printWidthMm.toDouble(),
                    printWidthMm.toDouble() * stencil.height / stencil.width,
                    fit,
                )
            } else null
            val relevantFitDrafts = when {
                customMat -> setOf("matWidth", "matHeight", "edge", "overlap")
                roll -> setOf("rollWidth", "edge", "overlap")
                else -> emptySet()
            }
            val badFitDraft = invalidCutterDrafts.any { it in relevantFitDrafts }
            val fitError = if (badFitDraft) "Enter a valid number in each visible size field."
                else fitResult.exceptionOrNull()?.message ?: tilePlan?.exceptionOrNull()?.message
            if (fitError != null) {
                Text("Can't fit: $fitError", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error)
            } else {
                tilePlan?.getOrNull()?.let { plan ->
                    Text(
                        "${plan.tiles.size} ${fit?.name ?: "cutting"} piece" +
                            (if (plan.tiles.size == 1) "" else "s") +
                            " per sheet: ${plan.cols} across, ${plan.rows} down",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (cutterFormat == CutterFormat.SVG) {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    Choice("Cut lines", selected = cutterCutLines, modifier = Modifier.weight(1f)) { cutterCutLines = true }
                    Choice("Filled", selected = !cutterCutLines, modifier = Modifier.weight(1f)) { cutterCutLines = false }
                }
            }
            if (cutterFormat == CutterFormat.GCODE) {
                Label("Machine")
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    Choice("Laser", selected = gcodeLaser, modifier = Modifier.weight(1f)) { gcodeLaser = true }
                    Choice("Router", selected = !gcodeLaser, modifier = Modifier.weight(1f)) { gcodeLaser = false }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    NumberField("Cut feed (mm/min)", gcodeFeed, 0, { gcodeFeed = it }, Modifier.weight(1f),
                        onDraft = { recordCutterDraft("feed", it, false) })
                    NumberField("Travel (mm/min)", gcodeTravel, 0, { gcodeTravel = it }, Modifier.weight(1f),
                        onDraft = { recordCutterDraft("travel", it, false) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    NumberField(if (gcodeLaser) "Laser power (S)" else "Spindle speed (S)",
                        gcodePower, 0, { gcodePower = it }, Modifier.weight(1f),
                        onDraft = { recordCutterDraft("power", it, false) })
                    NumberField("Passes", gcodePasses.toDouble(), 0, {
                        if (it.isFinite() && it in 1.0..1000.0 && it == it.toInt().toDouble()) {
                            gcodePasses = it.toInt()
                        }
                    }, Modifier.weight(1f),
                        onDraft = { recordCutterDraft("passes", it, true) })
                }
                if (!gcodeLaser) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        NumberField("Safe Z (mm)", gcodeSafeZ, 2, { gcodeSafeZ = it }, Modifier.weight(1f),
                            onDraft = { recordCutterDraft("safeZ", it, false) })
                        NumberField("Cut Z (mm)", gcodeCutZ, 2, { gcodeCutZ = it }, Modifier.weight(1f),
                            onDraft = { recordCutterDraft("cutZ", it, false) })
                    }
                }
                Hint("S is in your controller's own power range. Do a dry run before cutting.")
            }
            val gcodeResult = if (cutterFormat == CutterFormat.GCODE) runCatching {
                GcodeOptions(
                    feedMmPerMin = gcodeFeed,
                    travelMmPerMin = gcodeTravel,
                    power = gcodePower,
                    passes = gcodePasses,
                    laserMode = gcodeLaser,
                    // Z is unused for lasers: a previous router draft must not block laser exports.
                    safeZMm = if (gcodeLaser) 5.0 else gcodeSafeZ,
                    cutZMm = if (gcodeLaser) -1.0 else gcodeCutZ,
                )
            } else Result.success(GcodeOptions())
            val relevantGcodeDrafts = if (gcodeLaser) setOf("feed", "travel", "power", "passes")
                else setOf("feed", "travel", "power", "passes", "safeZ", "cutZ")
            val badGcodeDraft = cutterFormat == CutterFormat.GCODE &&
                invalidCutterDrafts.any { it in relevantGcodeDrafts }
            val gcodeError = if (badGcodeDraft) "Enter a valid number in each visible G-code field."
                else gcodeResult.exceptionOrNull()?.message
            gcodeError?.let { error ->
                Text("G-code settings: $error", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error)
            }
            val format = cutterFormat
            val lines = cutterCutLines
            val width = printWidthMm.toDouble()
            val options = gcodeResult.getOrNull()
            val cutterReady = canExport && fitError == null && gcodeError == null && options != null
            val cutterGate = conveyGateOf(EXPORT_GATE, cutterReady)
            if (!cutterReady) ExportWaiting(fitError ?: gcodeError ?: exportWaiting
                ?: "Fix the settings above to export.")
            state.shownSheet?.let { sheet ->
                ConveyAction(
                    onClick = {
                        if (cutterReady && options != null) startExport("Sheet ${sheet + 1} ${format.label}") {
                            CutterExports.make(it, format, width, sheet, fit, lines, options)
                        }
                    },
                    gate = cutterGate, fillWidth = true,
                    weight = ConveyWeight.Primary,
                    purpose = "Save one sheet as a cutter file",
                    produces = ConveyOutcome.ExternalAction("a ${format.label} file for one sheet is saved"),
                ) { Text("Export sheet ${sheet + 1} ${format.label}") }
            }
            // The last stage has no "Next", so its forward act is the whole job's cutter file.
            ConveyAction(
                onClick = {
                    if (cutterReady && options != null) startExport("All sheets ${format.label}") {
                        CutterExports.make(it, format, width, null, fit, lines, options)
                    }
                },
                gate = cutterGate, fillWidth = true,
                weight = if (step == STUDIO_STEPS.lastIndex) ConveyWeight.Hero else ConveyWeight.Secondary,
                purpose = "Save every sheet as a cutter file",
                produces = ConveyOutcome.ExternalAction("a ${format.label} file for all sheets is saved"),
            ) { Text("Export all sheets ${format.label}") }
        }

        if (step == 8) PrintSection(
            state = state,
            settings = print,
            widthMm = printWidthMm.toDouble(),
            canExport = canExport,
            exporting = exporting,
            onWidth = { printWidthMm = it.toFloat() },
            onExport = { label, sheet ->
                // A stencil made from cans carries its shopping list (only the sheets exported); any other has none.
                val wanted = print.options(printWidthMm.toDouble()).getOrNull()?.copy(shopping = state.shoppingFor(sheet))
                if (wanted != null) startExport(label) { stencil -> printPdfFile(stencil, wanted, sheet) }
            },
        )
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.s)
                .swipeBetweenStages(
                    onBack = { if (step > 0) openStep(state, step - 1) },
                    onNext = { if (state.source != null && step < STUDIO_STEPS.lastIndex) openStep(state, step + 1) },
                ),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // An arrow alone has no words to match, so the accessible name is the word it stands for.
            OutlinedButton(
                onClick = { openStep(state, step - 1) },
                enabled = step > 0,
                contentPadding = PaddingValues(horizontal = Space.m),
                modifier = Modifier.touchTarget().semantics { contentDescription = "Back" },
            ) { Text("←") }
            Spacer(Modifier.weight(1f))
            // Export buttons live after the settings in the scrollable panel. Keep a way to reach
            // them in the fixed navigation footer, especially on a short phone screen.
            if (step in 7..9) {
                val atExports = stepScroll.maxValue > 0 && stepScroll.value >= stepScroll.maxValue
                OutlinedButton(
                    onClick = { exportScope.launch { stepScroll.scrollTo(if (atExports) 0 else stepScroll.maxValue) } },
                    contentPadding = PaddingValues(horizontal = Space.m),
                    modifier = Modifier.touchTarget(),
                ) { Text(if (atExports) "To settings" else "To export") }
            }
            if (step < STUDIO_STEPS.lastIndex) {
                val next = STUDIO_STEPS[step + 1]
                // With no image, "Open image" is the forward act and carries the Hero; Next only points back to it.
                val hasImage = state.source != null
                ConveyAction(
                    onClick = { openStep(state, step + 1) },
                    gate = conveyGateOf(IMAGE_GATE, hasImage),
                    weight = if (hasImage) ConveyWeight.Hero else ConveyWeight.Secondary,
                    purpose = "Go on to the $next stage",
                    produces = ConveyOutcome.Navigate(next),
                ) { Text("Next: $next") }
            }
        }
    }
}

/** The one print PDF as a downloadable file: one sheet, or all of them. */
private fun printPdfFile(stencil: Separation, options: PrintOptions, sheet: Int?): ExportFile {
    val bytes = PrintPdf.make(stencil, options, if (sheet == null) stencil.sheets.indices.toList() else listOf(sheet))
    val name = if (sheet == null) "stencil-print.pdf" else "stencil-print-sheet-${(sheet + 1).toString().padStart(2, '0')}.pdf"
    return ExportFile(name, "application/pdf", bytes)
}

/** What the Print PDF section has been set to: paper, orientation and, optionally, the boards to mount on. */
private class PrintSettings {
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
 * the readout (from the same planning code the exporter uses) and the download.
 */
@Composable
private fun PrintSection(
    state: StencilState,
    settings: PrintSettings,
    widthMm: Double,
    canExport: Boolean,
    exporting: String?,
    onWidth: (Double) -> Unit,
    onExport: (String, Int?) -> Unit,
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
                NumberField("Paper width (mm)", settings.customWidthMm, 1, { if (it > 0) settings.customWidthMm = it }, Modifier.weight(1f))
                NumberField("Paper height (mm)", settings.customHeightMm, 1, { if (it > 0) settings.customHeightMm = it }, Modifier.weight(1f))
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
                NumberField("Board width (in)", settings.boardWidthIn, 2, { if (it > 0) settings.boardWidthIn = it }, Modifier.weight(1f))
                NumberField("Board height (in)", settings.boardHeightIn, 2, { if (it > 0) settings.boardHeightIn = it }, Modifier.weight(1f))
            }
        }
        if (settings.mountMode != 0) {
            NumberField("Border (in)", settings.borderIn, 2, { if (it > 0) settings.borderIn = it }, Modifier.fillMaxWidth())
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
                    }, Modifier.weight(1f))
                    NumberField("Sheets high", PrintSizing.sheetsHigh(widthMm, aspect, page), 2, {
                        if (it > 0) onWidth(PrintSizing.widthMmForSheetsHigh(it, aspect, page))
                    }, Modifier.weight(1f))
                }
            } else {
                val landscape = BoardGrid.of(widthMm, widthMm * aspect, mount).landscape
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    NumberField("Boards wide", PrintSizing.boardsWide(widthMm, mount, landscape), 2, {
                        if (it > 0) onWidth(PrintSizing.widthMmForBoardsWide(it, mount, landscape))
                    }, Modifier.weight(1f))
                    NumberField("Boards high", PrintSizing.boardsHigh(widthMm, aspect, mount, landscape), 2, {
                        if (it > 0) onWidth(PrintSizing.widthMmForBoardsHigh(it, aspect, mount, landscape))
                    }, Modifier.weight(1f))
                }
            }
            if (PrintSizing.hasSliver(widthMm, aspect, page, mount)) OutlinedButton(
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
                val shown = state.shownSheet?.let { sheet -> ready.sheets.firstOrNull { it.sheet == sheet } }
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
                        "${shown.blank.size} skipped as blank"
                } else {
                    "${ready.printedPages} pages over ${ready.sheets.size} sheets (${ready.grid.cols} across, ${ready.grid.rows} down each), " +
                        "${ready.blankPages} skipped as blank"
                }
                Text(line, style = MaterialTheme.typography.bodySmall, color = subdued)
            }
        }
        val ok = canExport && options.isSuccess
        val printGate = conveyGateOf(EXPORT_GATE, ok)
        if (!ok) ExportWaiting(
            options.exceptionOrNull()?.message
                ?: if (exporting != null) "Finishing $exporting first."
                else if (stencil == null) "Available when the stencil is made."
                else "Available when the update finishes.",
        )
        state.shownSheet?.let { sheet ->
            ConveyAction(
                onClick = { onExport("Sheet ${sheet + 1} print PDF", sheet) },
                gate = printGate, fillWidth = true,
            ) { Text(if (exporting != null && exporting.endsWith("print PDF")) "Preparing PDF…" else "Export sheet ${sheet + 1} PDF") }
        }
        ConveyAction(
            onClick = { onExport("All sheets print PDF", null) },
            gate = printGate, fillWidth = true,
            weight = ConveyWeight.Primary,
            purpose = "Save the tiled print PDF for every sheet",
            produces = ConveyOutcome.ExternalAction("a print PDF of all sheets is saved"),
        ) { Text("Export print PDF") }
    }
}

/**
 * A small numeric text field in the app's monochrome: [value] shown to [decimals] places, [onValue] called
 * with each valid number as it is typed (a comma counts as a point). When [value] changes from outside, as
 * "Fit to whole pages" does, the text follows, but typing "2." is never rewritten under the cursor.
 * Optional [onDraft] also sees incomplete text so cutter downloads can be disabled while a
 * numeric field is invalid, rather than exporting a stale last-valid number.
 */
@Composable
private fun NumberField(
    title: String,
    value: Double,
    decimals: Int,
    onValue: (Double) -> Unit,
    modifier: Modifier = Modifier,
    onDraft: ((String) -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    var text by remember { mutableStateOf(fixedDecimals(value, decimals)) }
    LaunchedEffect(value) {
        val typed = text.replace(',', '.').toDoubleOrNull()
        if (typed == null || abs(typed - value) > 0.5 / 10.0.pow(decimals)) {
            text = fixedDecimals(value, decimals)
            onDraft?.invoke(text)
        }
    }
    // Hidden fields are disposed when switching formats. On return their text is recreated
    // from the last valid value, so invalidate no export based on a stale prior draft.
    LaunchedEffect(Unit) { onDraft?.invoke(text) }
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        BasicTextField(
            value = text,
            onValueChange = { next ->
                text = next
                onDraft?.invoke(next)
                // Kotlin parses NaN and Infinity; storing either would crash fixedDecimals
                // when this field is recreated and could leak invalid machine parameters.
                next.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }?.let(onValue)
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = TextStyle(color = scheme.onSurface, fontSize = 14.sp),
            cursorBrush = SolidColor(scheme.primary),
            modifier = Modifier.fieldBox(title),
            decorationBox = { inner -> Box(Modifier.padding(horizontal = Space.m), contentAlignment = Alignment.CenterStart) { inner() } },
        )
    }
}

/** The look of a text box: a dark rounded field with a thin outline, named [title] for screen readers. Shared by the number and search fields. */
@Composable
internal fun Modifier.fieldBox(title: String): Modifier {
    val scheme = MaterialTheme.colorScheme
    return fillMaxWidth().padding(top = Space.xs).touchTarget()
        .clip(MaterialTheme.shapes.small).background(scheme.surfaceVariant)
        .border(1.dp, scheme.outline, MaterialTheme.shapes.small)
        .semantics { contentDescription = title }
}

/** [value] to [decimals] places without locale or platform formatting. */
private fun fixedDecimals(value: Double, decimals: Int): String {
    val scale = 10.0.pow(decimals)
    val scaled = (abs(value) * scale).roundToInt()
    val whole = scaled / scale.roundToInt()
    val fraction = (scaled % scale.roundToInt()).toString().padStart(decimals, '0')
    return (if (value < 0 && scaled != 0) "-" else "") + whole + if (decimals > 0) ".$fraction" else ""
}

/** A wrapping row of [Choice] chips. */
@Composable
internal fun ChipRow(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) { content() }
}

/** A small sentence-case label over a group of controls. */
@Composable
internal fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** One line of help: plain, short and only where the control does not explain itself. */
@Composable
internal fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Says why an export is held back. A blocked export shakes, then carries the person here. */
@Composable
private fun ExportWaiting(reason: String?) {
    if (reason == null) return
    Text(reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.conveyGateLocation(conveyGateOf(EXPORT_GATE, false)))
}

@Composable
internal fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        content()
    }
}

/** A non-destructive mask editor with explicit batch apply, so a drag never launches inference.
 * Zoom and pan affect both bitmap and brush coordinates. Pending edits are retained by Controls. */
@Composable
private fun SubjectMaskControls(source: RgbaImage, ui: StudioUi, committed: List<MaskStroke>, onApply: () -> Unit) = with(ui) {
    if (maskOverlay) Hint("Red is removed.")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        Choice("Select area", maskRegion) { maskRegion = true; view = WorkspaceView.MASKING }
        Choice("Brush", !maskRegion) { maskRegion = false; view = WorkspaceView.MASKING }
        Choice("Remove", !maskRestore) { maskRestore = false; view = WorkspaceView.MASKING }
        Choice("Restore", maskRestore) { maskRestore = true; view = WorkspaceView.MASKING }
        Choice("Show removed in red", maskOverlay) { maskOverlay = true; view = WorkspaceView.MASKING }
        Choice("Show subject only", !maskOverlay) { maskOverlay = false; view = WorkspaceView.MASKING }
    }
    if (!maskRegion) LabelledSlider("Brush radius", maskRadius.roundToInt().toString() + " px", maskRadius,
        1f..maxOf(2f, maxOf(source.width, source.height) / 5f)) { maskRadius = it }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        OutlinedButton(onClick = { maskDraft = maskDraft.dropLast(1) }, enabled = maskDraft.isNotEmpty()) { Text("Undo edit") }
        OutlinedButton(onClick = { maskDraft = emptyList() }, enabled = maskDraft.isNotEmpty()) { Text("Reset to automatic") }
        OutlinedButton(onClick = { maskDraft = committed }, enabled = maskDraft != committed) { Text("Discard draft") }
        ConveyAction(
            onClick = { if (maskDraft != committed) onApply() },
            gate = conveyGateOf("mask-edited", maskDraft != committed),
            weight = ConveyWeight.Primary,
            purpose = "Apply the painted mask corrections to the stencil",
            produces = ConveyOutcome.StateChange("the subject mask is rebuilt with the corrections"),
        ) { Text("Apply mask") }
    }
    Hint(if (maskDraft == committed) "No changes to apply." else "Apply before leaving Subject.")
}

/** Shared image-space editor. A second finger cancels the pending brush stroke and owns the
 * entire remaining gesture, even after it lifts. Pinch/pan never commits paint or a region.
 * Region mode accepts only a tap within touch slop; brush mode retains swept strokes. */
@Composable
private fun ImageBrushCanvas(source: RgbaImage, bitmap: androidx.compose.ui.graphics.ImageBitmap?,
    radius: Float, indicator: Color, description: String, modifier: Modifier,
    tapRegion: Boolean = false, onNavigate: () -> Unit = {}, onStroke: (List<MaskPoint>) -> Unit) {
    var zoom by remember(source) { mutableFloatStateOf(1f) }
    var pan by remember(source) { mutableStateOf(Offset.Zero) }
    var active by remember(source) { mutableStateOf(emptyList<MaskPoint>()) }
    val commit by rememberUpdatedState(onStroke)
    val navigated by rememberUpdatedState(onNavigate)
    fun clamp(at: Offset, scale: Float, bounds: IntSize): Offset {
        val fitted = minOf(bounds.width.toFloat() / source.width, bounds.height.toFloat() / source.height) * scale
        val maxX = maxOf(0f, (source.width * fitted - bounds.width) / 2f)
        val maxY = maxOf(0f, (source.height * fitted - bounds.height) / 2f)
        return Offset(at.x.coerceIn(-maxX, maxX), at.y.coerceIn(-maxY, maxY))
    }
    fun imageRect(bounds: IntSize): Pair<IntOffset, IntSize> {
        val scale = minOf(bounds.width.toFloat() / source.width, bounds.height.toFloat() / source.height) * zoom
        val w = (source.width * scale).roundToInt().coerceAtLeast(1)
        val h = (source.height * scale).roundToInt().coerceAtLeast(1)
        val at = clamp(pan, zoom, bounds)
        return IntOffset(((bounds.width - w) / 2f + at.x).roundToInt(),
            ((bounds.height - h) / 2f + at.y).roundToInt()) to IntSize(w, h)
    }
    fun toImage(at: Offset, bounds: IntSize): MaskPoint {
        val (offset, extent) = imageRect(bounds)
        return MaskPoint((at.x - offset.x) * source.width / extent.width,
            (at.y - offset.y) * source.height / extent.height)
    }
    fun inside(p: MaskPoint) = p.x >= 0 && p.y >= 0 && p.x < source.width && p.y < source.height
    Canvas(modifier.clipToBounds().checkerboard()
        .onSizeChanged { pan = clamp(pan, zoom, it) }
        .semantics { contentDescription = description }
        .pointerInput(source, tapRegion) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (down.isConsumed) return@awaitEachGesture
                val start = toImage(down.position, size)
                active = if (inside(start)) listOf(start) else emptyList()
                down.consume()
                var navigating = false
                var cancelled = false
                var moved = false
                try {
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.any { it.isConsumed }) { cancelled = true; break }
                        val count = event.changes.count { it.pressed || it.previousPressed }
                        if (count >= 2) {
                            if (!navigating) navigated()
                            navigating = true
                            active = emptyList()
                            if (event.changes.count { it.pressed && it.previousPressed } >= 2) {
                                val factor = event.calculateZoom()
                                val delta = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = false)
                                val next = (zoom * factor).coerceIn(1f, 8f)
                                val ratio = next / zoom
                                val focus = centroid - Offset(size.width / 2f, size.height / 2f)
                                pan = clamp(pan * ratio + focus * (1f - ratio) + delta, next, size)
                                zoom = next
                            }
                        } else if (!navigating && active.isNotEmpty()) {
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change != null) {
                                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                                if (!tapRegion && change.position != change.previousPosition) {
                                    active = active + toImage(change.position, size)
                                }
                            }
                        }
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                    if (!cancelled && !navigating && active.isNotEmpty() && (!tapRegion || !moved)) commit(active)
                } finally { active = emptyList() }
            }
        }) {
        val (offset, extent) = imageRect(IntSize(size.width.roundToInt(), size.height.roundToInt()))
        bitmap?.let { drawImage(it, dstOffset = offset, dstSize = extent) }
        val brushWidth = 2 * radius * extent.width / source.width
        fun screen(p: MaskPoint) = Offset(offset.x + p.x * extent.width / source.width,
            offset.y + p.y * extent.height / source.height)
        if (active.isNotEmpty()) {
            drawCircle(indicator, if (tapRegion) 4.dp.toPx() else brushWidth / 2f, screen(active.first()))
            for (i in 1 until active.size) drawLine(indicator, screen(active[i - 1]), screen(active[i]),
                strokeWidth = brushWidth, cap = StrokeCap.Round)
        }
    }
}

/** Draft-only depth editor; preview computation never changes the current separation. */
@Composable
private fun DepthGeometryControls(subject: RgbaImage, ui: StudioUi,
    committed: DepthEdits, onApply: () -> Unit) = with(ui) {
    val draft = depthDraft
    val onEdit: (DepthEdits) -> Unit = { depthDraft = it; if (view !in DEPTH_VIEWS) view = WorkspaceView.DEPTH }
    Hint("Paint height, not colour.")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        for (brush in DepthBrush.entries) Choice(brush.name.lowercase().replaceFirstChar { it.uppercase() }, depthMode == brush) { depthMode = brush; if (view !in DEPTH_VIEWS) view = WorkspaceView.DEPTH }
    }
    LabelledSlider("Brush radius", depthRadius.roundToInt().toString() + " px", depthRadius,
        1f..maxOf(2f, maxOf(subject.width, subject.height) / 5f)) { depthRadius = it }
    LabelledSlider("Brush strength", (depthStrength * 100).roundToInt().toString() + "%", depthStrength, 0f..1f) { depthStrength = it }
    LabelledSlider("Brush hardness", (depthHardness * 100).roundToInt().toString() + "%", depthHardness, 0f..1f) { depthHardness = it }
    if (depthMode == DepthBrush.SET) LabelledSlider("Paint height", (depthTarget * 100).roundToInt().toString() + "%", depthTarget, 0f..1f) { depthTarget = it }
    if (depthMode == DepthBrush.FLATTEN) Hint("Flatten pulls the painted area towards its average height.")
    Label("Whole depth map")
    LabelledSlider("Smoothing passes", draft.smoothingPasses.toString(), draft.smoothingPasses.toFloat(), 0f..4f) {
        onEdit(draft.copy(smoothingPasses = it.roundToInt()))
    }
    if (draft.smoothingPasses > 0) LabelledSlider("Smoothing edge tolerance", (draft.edgeThreshold * 100).roundToInt().toString() + "%", draft.edgeThreshold, .01f..1f) {
        onEdit(draft.copy(edgeThreshold = it))
    }
    LabelledSlider("Flatten amount", (draft.flatten * 100).roundToInt().toString() + "%", draft.flatten, 0f..1f) {
        onEdit(draft.copy(flatten = it))
    }
    if (draft.flatten > 0f) LabelledSlider("Flatten height", (draft.flattenTarget * 100).roundToInt().toString() + "%", draft.flattenTarget, 0f..1f) {
        onEdit(draft.copy(flattenTarget = it))
    }
    LabelledSlider("Far clamp", (draft.low * 100).roundToInt().toString() + "%", draft.low, 0f.. .99f) {
        onEdit(draft.copy(low = it.coerceAtMost(draft.high - .01f)))
    }
    LabelledSlider("Near clamp", (draft.high * 100).roundToInt().toString() + "%", draft.high, .01f..1f) {
        onEdit(draft.copy(high = it.coerceAtLeast(draft.low + .01f)))
    }
    LabelledSlider("Depth gamma", oneDecimal(draft.gamma), draft.gamma, .25f..4f) { onEdit(draft.copy(gamma = it)) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        OutlinedButton(onClick = { onEdit(draft.copy(strokes = draft.strokes.dropLast(1))) }, enabled = draft.strokes.isNotEmpty()) { Text("Undo stroke") }
        OutlinedButton(onClick = { onEdit(DepthEdits()) }, enabled = draft != DepthEdits()) { Text("Reset inferred depth") }
        OutlinedButton(onClick = { onEdit(committed) }, enabled = draft != committed) { Text("Discard draft") }
        ConveyAction(
            onClick = { if (draft != committed) onApply() },
            gate = conveyGateOf("depth-edited", draft != committed),
            weight = ConveyWeight.Primary,
            purpose = "Apply the painted depth edits to the relief",
            produces = ConveyOutcome.StateChange("the depth map is rebuilt with the edits"),
        ) { Text("Apply depth edits") }
    }
    Hint(if (draft == committed) "No changes to apply." else "Apply before leaving Light.")
}


/** Diagnostic-only view. The result is scoped to the committed sheet and physical settings;
 * keyed composition discards the old bitmap when the stencil or selected sheet changes. */
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.CutInspectionView(stencil: Separation, sheet: Int, widthMm: Double, minimumStockMm: Double) {
    val report by produceState<Result<CutInspection>?>(null, stencil, sheet, widthMm, minimumStockMm) {
        delay(150)
        value = try {
            Result.success(withContext(Dispatchers.Default) {
                StencilInspection.inspect(stencil, sheet, widthMm, minimumStockMm)
            })
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }
    val result = report
    if (result == null) {
        Text("Checking sheet ${sheet + 1}…")
        return
    }
    val inspection = result.getOrNull()
    if (inspection == null) {
        Text("Couldn't check this sheet. ${result.exceptionOrNull()?.message.orEmpty()}",
            color = MaterialTheme.colorScheme.error)
        return
    }
    val image = inspection.image
    val bitmap = remember(inspection) { argbToImageBitmap(image.pixels, image.width, image.height) }
    DiagnosticImage(bitmap, "Sheet ${sheet + 1} cut risks", Modifier.weight(1f).fillMaxWidth())
    val legend = listOf(
        StencilInspection.STOCK to "Sheet",
        StencilInspection.CUT to "Opening",
        StencilInspection.EDGE to "Cut line",
        StencilInspection.ISLAND to "${inspection.islands} loose islands",
        StencilInspection.FINE to "${inspection.fineCuts} openings under 1.5 mm",
        StencilInspection.NARROW to "${inspection.narrowStockPixels} px of thin sheet",
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        items(legend.size) { i ->
            val (color, description) = legend[i]
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                Box(Modifier.size(12.dp).background(Color(color)).border(1.dp, MaterialTheme.colorScheme.outline))
                Text(description, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    Hint("Thin sheet is an estimate, not a strength guarantee. These markings are not printed or exported.")
}

/** "All", then one swatch per sheet in paint order. It scrolls, so the number of sheets is not its problem. */
@Composable
private fun SheetStrip(sheets: List<Sheet>, shown: Int?, onShow: (Int?) -> Unit, alwaysScroll: Boolean = false) {
    @Composable
    fun swatch(i: Int) {
            val selected = shown == i
            Box(
                Modifier
                    .size(TOUCH_MIN_DP.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(Color(sheets[i].color))
                    .border(
                        width = if (selected) 3.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        shape = MaterialTheme.shapes.small,
                    )
                    .clickable(role = Role.RadioButton) { onShow(i) }
                    .semantics { contentDescription = "Sheet ${i + 1} of ${sheets.size}" },
                contentAlignment = Alignment.Center,
            ) {
                // The number is drawn in whichever of black and white reads better against the swatch.
                Text("${i + 1}", color = if (Color(sheets[i].color).isLight()) Color.Black else Color.White,
                    style = MaterialTheme.typography.labelMedium)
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
private const val WRAPPED_SHEETS = 48

/**
 * Whether black text reads better on this colour than white. Relative luminance (which weighs
 * green far above blue and works in linear light) crosses over at 0.179, where black and white
 * give equal contrast; a flat 0.5 on gamma values would put white on a bright orange or green.
 */
internal fun Color.isLight(): Boolean = luminance() > 0.179f

@Composable
internal fun Choice(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    // One chip that recolours, never a swapped pair: the change of selection carries the "morph" meaning.
    // The fill is read in the draw phase so the animation repaints without recomposing the panel every frame.
    val progress by animateFloatAsState(if (selected) 1f else 0f, LocalConveyGrammar.current["morph"], label = "choice")
    val inkOnFill by remember { derivedStateOf { progress > 0.5f } }
    val rest = scheme.surfaceVariant
    val chosen = scheme.primary
    val ink = if (inkOnFill) scheme.onPrimary else scheme.onSurface
    Box(
        modifier
            .touchTarget()
            .clip(MaterialTheme.shapes.small)
            .drawBehind { drawRect(lerp(rest, chosen, progress.coerceIn(0f, 1f))) }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = Space.l),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = ink, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
internal fun Stepper(value: Int, range: IntRange, label: String, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        OutlinedButton(onClick = { onChange(value - 1) }, enabled = value > range.first,
            modifier = Modifier.touchTarget().semantics { contentDescription = "Fewer $label" }) { Text("−") }
        Text("$value", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.width(56.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        OutlinedButton(onClick = { onChange(value + 1) }, enabled = value < range.last,
            modifier = Modifier.touchTarget().semantics { contentDescription = "More $label" }) { Text("+") }
    }
}

/** Shared editor for source and post-lighting adjustments. Each stack owns its own reset.
 * Advanced controls are grouped rather than occupying the entire studio at once. */
@Composable
private fun ImageAdjustmentEditor(settings: ImageAdjustments, onChange: (ImageAdjustments) -> Unit) {
    var group by remember { mutableIntStateOf(0) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
        for ((index, name) in listOf("Tone", "Colour", "Detail", "Curve").withIndex()) {
            Choice(name, selected = group == index) { group = index }
        }
        OutlinedButton(onClick = { onChange(ImageAdjustments()) }, enabled = settings != ImageAdjustments()) {
            Text("Reset")
        }
    }
    when (group) {
        0 -> {
            ToggleRow("Auto levels", settings.autoLevels) { onChange(settings.copy(autoLevels = it)) }
            LabelledSlider("Exposure", oneDecimal(settings.exposure), settings.exposure, -2f..2f) { onChange(settings.copy(exposure = it)) }
            LabelledSlider("Brightness", oneDecimal(settings.brightness), settings.brightness, -1f..1f) { onChange(settings.copy(brightness = it)) }
            LabelledSlider("Contrast", oneDecimal(settings.contrast), settings.contrast, -1f..1f) { onChange(settings.copy(contrast = it)) }
            LabelledSlider("Gamma", oneDecimal(settings.gamma), settings.gamma, .25f..4f) { onChange(settings.copy(gamma = it)) }
            LabelledSlider("Black point", (settings.black * 100).roundToInt().toString() + "%", settings.black, 0f.. .49f) { onChange(settings.copy(black = it)) }
            LabelledSlider("White point", (settings.white * 100).roundToInt().toString() + "%", settings.white, .51f..1f) { onChange(settings.copy(white = it)) }
            LabelledSlider("Shadows", oneDecimal(settings.shadows), settings.shadows, -1f..1f) { onChange(settings.copy(shadows = it)) }
            LabelledSlider("Highlights", oneDecimal(settings.highlights), settings.highlights, -1f..1f) { onChange(settings.copy(highlights = it)) }
        }
        1 -> {
            ToggleRow("Greyscale", settings.grayscale) { onChange(settings.copy(grayscale = it)) }
            ToggleRow("Invert", settings.invert) { onChange(settings.copy(invert = it)) }
            if (!settings.grayscale) {
                LabelledSlider("Saturation", oneDecimal(settings.saturation), settings.saturation, 0f..2f) { onChange(settings.copy(saturation = it)) }
                LabelledSlider("Warmth", oneDecimal(settings.warmth), settings.warmth, -1f..1f) { onChange(settings.copy(warmth = it)) }
                LabelledSlider("Tint", oneDecimal(settings.tint), settings.tint, -1f..1f) { onChange(settings.copy(tint = it)) }
            }
        }
        3 -> ToneCurveEditor(settings.curve) { onChange(settings.copy(curve = it)) }
        else -> {
            ToggleRow("Despeckle", settings.despeckle) { onChange(settings.copy(despeckle = it)) }
            LabelledSlider("Edge-preserving smoothing", settings.edgeSmooth.toString(), settings.edgeSmooth.toFloat(), 0f..64f) {
                onChange(settings.copy(edgeSmooth = it.roundToInt()))
            }
            LabelledSlider("Blur radius", settings.blur.toString() + " px", settings.blur.toFloat(), 0f..8f) {
                onChange(settings.copy(blur = it.roundToInt()))
            }
            LabelledSlider("Sharpen", oneDecimal(settings.sharpen), settings.sharpen, 0f..2f) { onChange(settings.copy(sharpen = it)) }
            LabelledSlider("Local contrast", oneDecimal(settings.clarity), settings.clarity, -1f..2f) { onChange(settings.copy(clarity = it)) }
            ToggleRow("Posterise", settings.posterize > 0) {
                onChange(settings.copy(posterize = if (it) 4 else 0))
            }
            if (settings.posterize > 0) {
                LabelledSlider("Bands", settings.posterize.toString(), settings.posterize.toFloat(), 2f..16f) {
                    onChange(settings.copy(posterize = it.roundToInt()))
                }
            }
        }
    }
}

/** Fixed-input value curve. Dragging updates the graph locally; releasing commits one edit.
 * The selected point's slider is also usable without a pointer gesture. */
@Composable
private fun ToneCurveEditor(curve: ToneCurve, onChange: (ToneCurve) -> Unit) {
    var selected by remember { mutableIntStateOf(2) }
    var draft by remember(curve) { mutableStateOf(curve) }
    val commit by rememberUpdatedState(onChange)
    val scheme = MaterialTheme.colorScheme
    val names = listOf("Black", "Shadows", "Midtones", "Highlights", "White")
    val padding = 16.dp
    Hint("Drag a point up to lighten that range, down to darken it.")
    Canvas(Modifier.fillMaxWidth().height(220.dp)
        .background(scheme.surfaceVariant)
        .semantics { contentDescription = "Tone curve" }
        .pointerInput(curve) {
            detectTapGestures { position ->
                val inset = padding.toPx()
                val width = (size.width - 2 * inset).coerceAtLeast(1f)
                val input = ((position.x - inset) / width * 255f).coerceIn(0f, 255f)
                selected = ToneCurve.INPUTS.indices.minBy { abs(ToneCurve.INPUTS[it] - input) }
            }
        }
        .pointerInput(curve) {
            fun output(y: Float): Int {
                val inset = padding.toPx()
                val height = (size.height - 2 * inset).coerceAtLeast(1f)
                return ((1f - (y - inset) / height) * 255f).roundToInt().coerceIn(0, 255)
            }
            detectDragGestures(
                onDragStart = { position ->
                    val inset = padding.toPx()
                    val width = (size.width - 2 * inset).coerceAtLeast(1f)
                    val input = ((position.x - inset) / width * 255f).coerceIn(0f, 255f)
                    selected = ToneCurve.INPUTS.indices.minBy { abs(ToneCurve.INPUTS[it] - input) }
                    draft = curve.withOutput(selected, output(position.y))
                },
                onDragEnd = { commit(draft) },
                onDragCancel = { draft = curve },
            ) { change, _ ->
                change.consume()
                draft = curve.withOutput(selected, output(change.position.y))
            }
        }) {
        val inset = padding.toPx()
        val width = (size.width - 2 * inset).coerceAtLeast(1f)
        val height = (size.height - 2 * inset).coerceAtLeast(1f)
        fun point(x: Int, y: Int) = Offset(inset + width * x / 255f, inset + height * (1f - y / 255f))
        for (value in ToneCurve.INPUTS) {
            drawLine(scheme.outline.copy(alpha = .4f), point(value, 0), point(value, 255))
            drawLine(scheme.outline.copy(alpha = .4f), point(0, value), point(255, value))
        }
        drawLine(scheme.outline, point(0, 0), point(255, 255), strokeWidth = 1.dp.toPx())
        val transfer = draft.lookup()
        for (i in 1..255) {
            drawLine(scheme.primary, point(i - 1, transfer[i - 1]), point(i, transfer[i]), strokeWidth = 2.dp.toPx())
        }
        val outputs = draft.outputs()
        for (i in ToneCurve.INPUTS.indices) {
            val at = point(ToneCurve.INPUTS[i], outputs[i])
            drawCircle(scheme.onSurface, radius = if (selected == i) 8.dp.toPx() else 6.dp.toPx(), center = at)
            drawCircle(if (selected == i) scheme.primary else scheme.surface,
                radius = if (selected == i) 5.dp.toPx() else 4.dp.toPx(), center = at)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Dark", style = MaterialTheme.typography.labelSmall)
        Text("Light", style = MaterialTheme.typography.labelSmall)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
        for (i in names.indices) Choice(names[i], selected == i) { selected = i }
    }
    LabelledSlider("${names[selected]} output", draft.outputs()[selected].toString(),
        draft.outputs()[selected].toFloat(), 0f..255f) {
        onChange(curve.withOutput(selected, it.roundToInt()))
    }
    OutlinedButton(onClick = { onChange(ToneCurve()) }, enabled = curve != ToneCurve()) { Text("Reset curve") }
}

/** Edit the actual emitter list; the null legacy configuration becomes explicit on the first edit. */
@Composable
private fun SceneLightsEditor(lighting: LightingParams, onChange: (LightingParams) -> Unit) {
    val lights = lighting.sceneLights()
    var selected by remember { mutableIntStateOf(0) }
    val index = selected.coerceIn(0, maxOf(0, lights.lastIndex))
    fun change(next: List<SceneLight>) = onChange(lighting.copy(lights = next))
    fun edit(next: SceneLight) = change(lights.mapIndexed { i, old -> if (i == index) next else old })
    Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
        Label("Lights")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            OutlinedButton(onClick = { selected = 0; change(SceneLight.studio()) }) { Text("Three-point lighting") }
            OutlinedButton(onClick = {
                selected = lights.size
                change(lights + SceneLight(kind = SceneLightKind.POINT, intensity = 1f))
            }, enabled = lights.size < SceneLight.MAX_LIGHTS) { Text("Add light") }
            OutlinedButton(onClick = {
                selected = (index - 1).coerceAtLeast(0)
                change(lights.filterIndexed { i, _ -> i != index })
            }, enabled = lights.isNotEmpty()) { Text("Remove light") }
        }
        if (lights.isEmpty()) {
            Hint("No lights. Only ambient light reaches the subject.")
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                items(lights.size) { i ->
                    Choice("${i + 1} ${lights[i].kind.name.lowercase()}", i == index) { selected = i }
                }
            }
            val light = lights[index]
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                for (kind in SceneLightKind.entries) {
                    Choice(kind.name.lowercase().replaceFirstChar { it.uppercase() }, light.kind == kind) {
                        edit(light.copy(kind = kind))
                    }
                }
            }
            LightPlacement(light, ::edit)
            LabelledSlider("Azimuth", light.azimuth.roundToInt().toString() + "°", light.azimuth, -180f..180f) {
                edit(light.copy(azimuth = it))
            }
            LabelledSlider("Elevation (front / rear)", light.elevation.roundToInt().toString() + "°", light.elevation, -90f..90f) {
                edit(light.copy(elevation = it))
            }
            if (light.kind != SceneLightKind.DIRECTIONAL) {
                LabelledSlider("Distance", oneDecimal(light.distance), light.distance, 1.5f..4f) {
                    edit(light.copy(distance = it))
                }
            }
            LabelledSlider("Intensity", oneDecimal(light.intensity), light.intensity, 0f..4f) {
                edit(light.copy(intensity = it))
            }
            SceneRgbEditor("Light colour", light.color) { edit(light.copy(color = it)) }
            if (light.kind == SceneLightKind.SPOT) {
                LabelledSlider("Spot angle", light.cone.roundToInt().toString() + "°", light.cone, 5f..85f) {
                    edit(light.copy(cone = it))
                }
                LabelledSlider("Aim X", oneDecimal(light.targetX), light.targetX, -.5f.. .5f) { edit(light.copy(targetX = it)) }
                LabelledSlider("Aim Y", oneDecimal(light.targetY), light.targetY, -.5f.. .5f) { edit(light.copy(targetY = it)) }
                LabelledSlider("Aim Z", oneDecimal(light.targetZ), light.targetZ, -.5f..1f) { edit(light.copy(targetZ = it)) }
            }
            ToggleRow("This light casts shadows", light.castsShadows) { edit(light.copy(castsShadows = it)) }
            LabelledSlider("Shadow softness", light.softness.toString(), light.softness.toFloat(), 0f..4f) {
                edit(light.copy(softness = it.roundToInt()))
            }
        }
    }
}

/** Shared opaque RGB editor for emitter and surface materials; alpha belongs to the source mask. */
@Composable
private fun SceneRgbEditor(title: String, color: Int, onChange: (Int) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Box(Modifier.size(24.dp).background(Color(color or 0xFF000000.toInt())))
            Text(title, style = MaterialTheme.typography.labelMedium)
        }
        for ((label, shift) in listOf("Red" to 16, "Green" to 8, "Blue" to 0)) {
            val component = (color ushr shift) and 255
            LabelledSlider("$title $label", component.toString(), component.toFloat(), 0f..255f) {
                onChange((color and (255 shl shift).inv()) or (it.roundToInt() shl shift))
            }
        }
    }
}

/**
 * Front projection of the emitter's spherical placement around the scene origin. Drag locally
 * and commit on release (not on every pointer event). Elevation slider switches hemispheres;
 * positional distance and spot aim are independent accessible controls.
 */
@Composable
private fun LightPlacement(light: SceneLight, onCommit: (SceneLight) -> Unit) {
    var draft by remember(light) { mutableStateOf(light) }
    val commit by rememberUpdatedState(onCommit)
    val scheme = MaterialTheme.colorScheme
    fun placement(position: Offset, bounds: IntSize): SceneLight {
        val radius = minOf(bounds.width, bounds.height) * .42f
        if (radius <= 0f) return light
        val x = (position.x - bounds.width / 2f) / radius
        val y = (position.y - bounds.height / 2f) / radius
        val r = sqrt(x * x + y * y).coerceIn(0f, 1f)
        val az = if (r < .001f) light.azimuth else (atan2(y, x) * (180f / PI.toFloat())).coerceIn(-180f, 180f)
        val el = (acos(r) * (180f / PI.toFloat())).coerceIn(0f, 90f)
        return light.copy(azimuth = az, elevation = if (light.elevation < 0f) -el else el)
    }
    Label(if (draft.elevation < 0f) "Light position (behind)" else "Light position (in front)")
    Canvas(Modifier.fillMaxWidth().height(144.dp)
        .background(scheme.surfaceVariant)
        .semantics { contentDescription = "Light position" }
        .pointerInput(light) {
            detectTapGestures { position -> commit(placement(position, size)) }
        }
        .pointerInput(light) {
            detectDragGestures(
                onDragStart = { position -> draft = placement(position, size) },
                onDragEnd = { commit(draft) },
                onDragCancel = { draft = light },
            ) { change, _ ->
                change.consume()
                draft = placement(change.position, size)
            }
        }) {
        val radius = minOf(size.width, size.height) * .42f
        val origin = center
        val az = draft.azimuth * (PI / 180).toFloat()
        val radial = cos(draft.elevation * (PI / 180).toFloat()).coerceAtLeast(0f) * radius
        val handle = origin + Offset(cos(az) * radial, sin(az) * radial)
        drawCircle(scheme.outline, radius, origin, style = Stroke(1.dp.toPx()))
        drawCircle(scheme.outline, radius / 2f, origin, style = Stroke(1.dp.toPx()))
        drawLine(scheme.outline, origin - Offset(radius, 0f), origin + Offset(radius, 0f))
        drawLine(scheme.outline, origin - Offset(0f, radius), origin + Offset(0f, radius))
        drawLine(scheme.primary, origin, handle, strokeWidth = 2.dp.toPx())
        drawCircle(scheme.onSurface, 12.dp.toPx(), handle)
        drawCircle(Color(draft.color or 0xFF000000.toInt()), 9.dp.toPx(), handle)
    }
}

@Composable
private fun LabelledSlider(
    title: String,
    readout: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(readout, style = MaterialTheme.typography.labelMedium)
        }
        val scheme = MaterialTheme.colorScheme
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            // Material's default track is tinted; this app has no tint to give it.
            colors = SliderDefaults.colors(
                thumbColor = scheme.primary,
                activeTrackColor = scheme.primary,
                inactiveTrackColor = scheme.outline,
            ),
            modifier = Modifier.heightIn(min = TOUCH_MIN_DP.dp).semantics { contentDescription = title },
        )
    }
}

/** A dim checkerboard, drawn behind: what transparency looks like. */
private fun Modifier.checkerboard(): Modifier = drawBehind {
    val cell = 12.dp.toPx()
    val dark = Color(0xFF161616)
    val light = Color(0xFF202020)
    drawRect(dark)
    var y = 0f
    var row = 0
    while (y < size.height) {
        var x = if (row % 2 == 0) 0f else cell
        while (x < size.width) {
            drawRect(light, topLeft = Offset(x, y), size = Size(cell, cell))
            x += cell * 2
        }
        y += cell
        row++
    }
}

/** Fixed one decimal place without locale or platform formatting dependencies. */
private fun formatLightValue(value: Float): String = oneDecimal(value)

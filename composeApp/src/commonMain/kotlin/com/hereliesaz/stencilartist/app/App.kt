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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.foundation.focusable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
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
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import com.hereliesaz.stencilartist.core.AggregateRiskSummary
import com.hereliesaz.stencilartist.core.ConsolidationProvenance
import com.hereliesaz.stencilartist.core.DiagnosticOverlays
import com.hereliesaz.stencilartist.core.CropRect
import com.hereliesaz.stencilartist.core.Framing
import com.hereliesaz.stencilartist.core.LightPointer
import com.hereliesaz.stencilartist.core.ViewTransform
import com.hereliesaz.stencilartist.core.LightingParams
import com.hereliesaz.stencilartist.core.DepthLighting
import com.hereliesaz.stencilartist.core.ImageAdjustments
import com.hereliesaz.stencilartist.core.RgbaImage
import com.hereliesaz.stencilartist.core.QualityStats
import com.hereliesaz.stencilartist.core.MaskCorrections
import com.hereliesaz.stencilartist.core.MaskPoint
import com.hereliesaz.stencilartist.core.MaskStroke
import com.hereliesaz.stencilartist.core.ProtectedAreas
import com.hereliesaz.stencilartist.core.RegionPaintConstraint
import com.hereliesaz.stencilartist.core.regionPaintTargets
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.disabled
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

/** Below this width the tray goes under the canvas instead of beside it. */
private val WIDE_LAYOUT = 720.dp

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
        val history = remember { EditHistory<StencilSnapshot>() }
        val workspace = rememberWorkspaceStore()
        val saver = remember(workspace) { WorkspaceSaver(workspace) }
        val library = remember(workspace) { ProjectLibrary(workspace) }
        val exports = rememberExportController(state, ui)
        val flushRequests = remember { Channel<Unit>(Channel.CONFLATED) }
        OnAppBackground { flushRequests.trySend(Unit) }
        var ready by remember { mutableStateOf(false) }
        var gallery by remember { mutableStateOf(false) }
        var about by remember { mutableStateOf(false) }
        val tutorial = remember(store) { Tutorial(store) }
        val tutorialScreen = tutorialScreenFor(ready, gallery, state.source != null, ui.exportOpen, ui.tool)
        LaunchedEffect(tutorialScreen, tutorial.showing) { tutorialScreen?.let(tutorial::visit) }
        var libraryRevision by remember { mutableIntStateOf(0) }
        // The work as it was last kept in the gallery, so replacing it only keeps a copy when it changed.
        var kept by remember { mutableStateOf<StencilSnapshot?>(null) }
        LaunchedEffect(state, workspace) {
            var mayAutosave = true
            try {
                loadWorkspace(workspace)?.let { applyLoaded(it, saver, ui, state) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failed: RestoreFailed) {
                mayAutosave = failed.overwritable
                state.workspaceWarning = restoreMessage(failed)
            } catch (error: Throwable) {
                // Read and decoded, but not applied: the checkpoint is fine where it is, so leave it alone.
                mayAutosave = false
                state.workspaceWarning = "Couldn't restore saved work. Autosave is off so it isn't overwritten: ${describeFailure(error)}"
            } finally { ready = true }
            if (!mayAutosave) return@LaunchedEffect
            // Snapshot immutable authoring values on the UI thread; storage writes are debounced and serialized.
            autosave(
                changes = snapshotFlow { state.checkpoint()?.let { WorkspaceSnapshot(it, ui.checkpoint()) } },
                flush = flushRequests,
                saver = saver,
                onDirty = { state.workspaceSaved = false; UnsavedWork.changed() },
                onSaved = { saved ->
                    state.workspaceWarning = null
                    state.workspaceSaved = state.checkpoint()?.let { WorkspaceSnapshot(it, ui.checkpoint()) } == saved
                    if (state.workspaceSaved) UnsavedWork.settled()
                },
                onFailed = { error ->
                    state.workspaceWarning = "Work not saved: ${describeFailure(error)}"
                    UnsavedWork.settled()
                },
            )
        }
        // One history for every edit: each settled change (a slider drag records once, when it pauses) is a step.
        LaunchedEffect(state) {
            snapshotFlow { state.checkpoint()?.authored() }.collectLatest { snapshot ->
                if (snapshot == null) return@collectLatest
                delay(HISTORY_SETTLE_MS)
                history.record(snapshot)
            }
        }
        // Mask and depth corrections apply as they are made; there is no Apply button to forget.
        LaunchedEffect(ui.maskDraft, state.source, state.removeBackground) {
            val source = state.source ?: return@LaunchedEffect
            if (ui.maskDraft == state.maskStrokes || !state.removeBackground) return@LaunchedEffect
            delay(EDIT_SETTLE_MS)
            state.updateMaskEdits(source, ui.maskDraft)
        }
        LaunchedEffect(ui.protectDraft, state.source) {
            if (state.source == null || ui.protectDraft == state.protectStrokes) return@LaunchedEffect
            delay(EDIT_SETTLE_MS)
            state.updateProtect(ui.protectDraft)
        }
        LaunchedEffect(ui.depthDraft, state.source, state.inferredDepth) {
            val source = state.source ?: return@LaunchedEffect
            if (ui.depthDraft == state.depthEdits || state.inferredDepth == null) return@LaunchedEffect
            delay(EDIT_SETTLE_MS)
            state.updateDepthEdits(source, ui.depthDraft)
        }

        fun startOver(stencil: StencilSnapshot?) {
            history.reset(stencil?.authored())
            ui.wipe = 0f
            ui.canvasView = ViewTransform.Identity
            ui.editingLayer = null
        }
        // Replacing the work keeps a copy in the gallery first, unless it is already kept as it is.
        suspend fun keepCurrent() {
            val current = state.checkpoint() ?: return
            if (kept == current.authored()) return
            val thumbnail = thumbnailOf(state) ?: return
            library.save(WorkspaceSnapshot(current, ui.checkpoint()), library.freeName("Earlier work"), thumbnail)
            kept = current.authored()
            libraryRevision++
        }
        // A picked image and one another app shared here (GraffitiXR's picture) open the same way.
        val openImage: (RgbaImage) -> Unit = { image ->
            scope.launch {
                openNewImage(image, state, ui, ::keepCurrent) {
                    startOver(null)
                    kept = null
                    gallery = false
                }
            }
        }
        val pick = rememberImagePicker(onPicked = openImage, onError = state::fail)
        // A picture shared while the app starts waits until the saved work is back, so it cannot be overwritten by it.
        IncomingImages(ready, onPicked = openImage, onError = state::fail)
        fun saveVersion() {
            val current = state.checkpoint() ?: return
            val thumbnail = thumbnailOf(state) ?: return
            scope.launch {
                try {
                    val name = library.freeName("Untitled")
                    library.save(WorkspaceSnapshot(current, ui.checkpoint()), name, thumbnail)
                    kept = current.authored()
                    libraryRevision++
                    state.fail("Saved as $name.")
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (error: Throwable) { state.fail("Couldn't save this version: ${describeFailure(error)}") }
            }
        }
        fun openVersion(entry: ProjectEntry) {
            scope.launch {
                try {
                    keepCurrent()
                    val loaded = library.load(entry.id)
                    applyLoaded(loaded, saver, ui, state)
                    startOver(loaded.snapshot.stencil)
                    forgetIncomingImageOrigin()
                    kept = loaded.snapshot.stencil.authored()
                    gallery = false
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (error: Throwable) { state.fail("Couldn't open ${entry.name}: ${describeFailure(error)}") }
            }
        }

        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                when {
                    !ready -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Restoring your work…") }
                    gallery -> {
                        PlatformBackHandler { gallery = false }
                        ProjectsGallery(
                        library = library, hasWork = state.source != null, revision = libraryRevision,
                        onOpenImage = pick, onSaveVersion = ::saveVersion, onOpenVersion = ::openVersion,
                        onBack = { gallery = false }, onFailure = state::fail,
                        onHelp = { tutorialScreen?.let(tutorial::open) },
                        deletes = scope,
                        )
                    }
                    state.source == null -> EmptyStudio(pick, onProjects = { gallery = true }, onAbout = { about = true }, onHelp = { tutorialScreen?.let(tutorial::open) })
                    else -> Studio(state, ui, history, exports, onProjects = { gallery = true }, onAbout = { about = true }, onHelp = { tutorialScreen?.let(tutorial::open) }, onUndo = { stepHistory(state, ui, history, back = true) }, onRedo = { stepHistory(state, ui, history, back = false) })
                }
                if (about) {
                    PlatformBackHandler { about = false }
                    AboutScreen { about = false }
                }
                SideEffect { ui.aboutOpen = about }
                // Over the studio the notes sit on the canvas; anywhere else they are hosted here.
                if (!(ready && !gallery && state.source != null && !ui.exportOpen && !about)) Notices(
                    state, ui, Modifier.align(if (ui.exportOpen) Alignment.TopCenter else Alignment.BottomCenter).padding(Space.s),
                )
                TutorialDialog(tutorial)
            }
        }
    } }
}

/** Applies any mask, protect or depth strokes that are still waiting to be applied. */
internal fun commitDrafts(state: StencilState, ui: StudioUi) {
    val source = state.source ?: return
    if (ui.maskDraft != state.maskStrokes) state.updateMaskEdits(source, ui.maskDraft)
    if (ui.protectDraft != state.protectStrokes) state.updateProtect(ui.protectDraft)
    if (ui.depthDraft != state.depthEdits) state.updateDepthEdits(source, ui.depthDraft)
}

/** Undo ([back]) or redo. */
internal fun stepHistory(state: StencilState, ui: StudioUi, history: EditHistory<StencilSnapshot>, back: Boolean) {
    // A change made a moment ago is recorded first, so undo never skips it: a stroke still waiting to
    // settle is applied now.
    commitDrafts(state, ui)
    state.checkpoint()?.authored()?.let(history::record)
    val target = (if (back) history.undo() else history.redo()) ?: return
    state.applyEdit(target)
    ui.maskDraft = target.maskStrokes
    ui.protectDraft = target.protectStrokes
    ui.depthDraft = target.depthEdits
}

/** Puts a saved checkpoint, read by the autosave or from the gallery, into the studio. */
internal fun applyLoaded(loaded: LoadedWorkspace, saver: WorkspaceSaver, ui: StudioUi, state: StencilState) {
    loaded.sourceKey?.let { saver.adopt(loaded.snapshot.stencil.source, it) }
    ui.restore(loaded.snapshot.ui, loaded.snapshot.stencil.source)
    state.restoreCheckpoint(loaded.snapshot.stencil, ui.printWidthMm.toDouble())
    ui.protectDraft = loaded.snapshot.stencil.protectStrokes
}

/** Opens a picked or shared [image] in place of the current work, which [keep] saves first. */
internal suspend fun openNewImage(
    image: RgbaImage, state: StencilState, ui: StudioUi, keep: suspend () -> Unit, opened: () -> Unit,
) {
    // The platform already credits the new picture to whoever shared it, even if it is not opened.
    replaceWork(keep, { forgetIncomingImageOrigin(); state.fail(it) }) {
        ui.newImage(image)
        state.open(image)
        opened()
    }
}

/** Takes pictures other apps share here, but only once the saved work is back ([ready]). */
@Composable
internal fun IncomingImages(
    ready: Boolean,
    onPicked: (RgbaImage) -> Unit,
    onError: (String) -> Unit,
    listen: @Composable ((RgbaImage) -> Unit, (String) -> Unit) -> Unit = { picked, failed -> rememberIncomingImage(picked, failed) },
) {
    if (ready) listen(onPicked, onError)
}

/** Replaces the work with [replace] once [keep] has saved what is there: work that cannot be kept is not replaced. */
internal suspend fun replaceWork(keep: suspend () -> Unit, onFailed: (String) -> Unit, replace: () -> Unit) {
    try { keep() } catch (cancelled: CancellationException) { throw cancelled }
    catch (error: Throwable) {
        onFailed("Couldn't keep the current work, so the new image wasn't opened: ${describeFailure(error)}")
        return
    }
    replace()
}

/**
 * Keyboard alternatives to the history buttons: Ctrl/Cmd+Z undoes, Ctrl/Cmd+Shift+Z redoes, and
 * Ctrl+Y redoes on platforms without the shift convention. Pure so the mapping is unit testable
 * without launching a Compose hierarchy; [Studio] forwards the root key event to the same buttons.
 */
internal fun isUndoShortcut(key: Key, ctrl: Boolean, meta: Boolean, shift: Boolean): Boolean =
    !shift && (ctrl || meta) && key == Key.Z

internal fun isRedoShortcut(key: Key, ctrl: Boolean, meta: Boolean, shift: Boolean): Boolean =
    (ctrl || meta) && ((shift && key == Key.Z) || (!meta && !shift && key == Key.Y))

/** How long an edit must rest before it becomes an undo step. */
private const val HISTORY_SETTLE_MS = 400L

/** How long a mask or depth correction rests before the stencil is remade with it. */
private const val EDIT_SETTLE_MS = 250L

/** First run, or nothing open: one line and one action. */
@Composable
private fun EmptyStudio(pick: () -> Unit, onProjects: () -> Unit, onAbout: () -> Unit, onHelp: () -> Unit) {
    Box(Modifier.fillMaxSize().checkerboard(), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(Space.xl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.l)) {
            Text("Stencil Artist", style = MaterialTheme.typography.displaySmall)
            Text("Make spray-paint stencils from an image.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            ConveyAction(
                onClick = pick, weight = ConveyWeight.Hero,
                purpose = "Open the image to turn into a stencil",
                produces = ConveyOutcome.StateChange("an image is loaded and the studio opens on it"),
                modifier = Modifier.conveyGateLocation(conveyGateOf(IMAGE_GATE, false)),
            ) { Text("Open image") }
            TextAction(onClick = onProjects, modifier = Modifier.touchTarget()) {
                Text("Saved projects", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextAction(onClick = onHelp, modifier = Modifier.touchTarget()) {
                Text("Help", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextAction(onClick = onAbout, modifier = Modifier.touchTarget()) {
                Text("About", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    // After the Hero, so it is disposed first and the Hero is still registered when it audits on the way out.
    HeroAudit("Start")
}

/** The studio: top bar, the canvas, and the active tool's tray. */
@Composable
private fun Studio(
    state: StencilState,
    ui: StudioUi,
    history: EditHistory<StencilSnapshot>,
    exports: ExportController,
    onProjects: () -> Unit,
    onAbout: () -> Unit,
    onHelp: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    // Key events from the focused child bubble to this root; take focus once so shortcuts also work
    // before a control has been tapped. Neither the gesture mode nor a draft changes this routing.
    val keyFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { keyFocus.requestFocus() } }
    // No Hero here: the studio is editing, and Export lives in the menu. The Export sheet carries its own.
    BoxWithConstraints(
        Modifier.fillMaxSize().focusRequester(keyFocus).focusable().onKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) false
            else if (isUndoShortcut(event.key, event.isCtrlPressed, event.isMetaPressed, event.isShiftPressed)) {
                onUndo(); true
            } else if (isRedoShortcut(event.key, event.isCtrlPressed, event.isMetaPressed, event.isShiftPressed)) {
                onRedo(); true
            } else false
        },
    ) {
        val wide = maxWidth >= WIDE_LAYOUT
        val trayMax = maxHeight * .42f
        Column(Modifier.fillMaxSize()) {
            TopBar(state, ui, history, exports, wide, onMenu = { menuOpen = true }, onUndo, onRedo)
            GlobalViewBar(state, ui, this@BoxWithConstraints.maxHeight * .28f)
            if (wide) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    CanvasHost(state, ui, zoomControls = true, Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.width(360.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surface)) {
                        ToolBar(ui)
                        ToolTray(state, ui, Modifier.weight(1f).fillMaxWidth())
                    }
                }
            } else {
                CanvasHost(state, ui, zoomControls = false, Modifier.weight(1f).fillMaxWidth())
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                    ToolTray(state, ui, Modifier.fillMaxWidth().heightIn(max = trayMax))
                    ToolBar(ui)
                }
            }
        }
        if (menuOpen) {
            PlatformBackHandler { menuOpen = false }
            MenuSheet(
                onClose = { menuOpen = false }, onProjects = onProjects,
                onExport = { ui.exportOpen = true }, onHelp = onHelp, onAbout = onAbout,
            )
        }
        if (ui.exportOpen) {
            PlatformBackHandler { ui.exportOpen = false }
            ExportSheet(state, ui, exports) { ui.exportOpen = false }
        }
    }
}

@Composable
private fun TopBar(
    state: StencilState,
    ui: StudioUi,
    history: EditHistory<StencilSnapshot>,
    exports: ExportController,
    wide: Boolean,
    onMenu: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val warning = state.workspaceWarning
    val saved = when {
        warning != null -> "Not saved"
        state.workspaceSaved -> "Saved"
        else -> "Saving…"
    }
    // With spray cans the layers are the ones the cans made, not the palette slots of the free colours.
    val sheets = state.separation?.sheets?.takeIf { state.snapped } ?: state.editablePalette.map(::Sheet)
    val gap = Arrangement.spacedBy(Space.xs)
    @Composable fun RowScope.Menu() = MenuButton(onMenu)
    @Composable fun RowScope.Swatches() = LayerSwatches(
        state, sheets, ui.editingLayer, { ui.openLayer(state, it) },
        Modifier.weight(1f), size = TOUCH_MIN_DP.dp, reorderable = !state.snapped,
    )
    @Composable fun RowScope.Previews() {
        val artwork = ui.view == WorkspaceView.PREVIEW
        PreviewButton("1", "Original picture", artwork && !ui.compareCombined && ui.wipe >= 1f) { ui.selectView(WorkspaceView.PREVIEW, 1f) }
        PreviewButton("2", "Stencil", artwork && !ui.compareCombined && ui.wipe <= 0f) { ui.showCompleteArtwork() }
        PreviewButton("1/2", "Original and stencil side by side", artwork && !ui.compareCombined && !ui.wipeComparison && ui.wipe > 0f && ui.wipe < 1f) {
            ui.selectView(WorkspaceView.PREVIEW, .5f)
        }
    }
    @Composable fun RowScope.Status() = Text(saved, modifier = Modifier.semantics { contentDescription = saved },
        style = MaterialTheme.typography.labelSmall, maxLines = 1,
        color = if (warning == null) scheme.onSurfaceVariant else scheme.error)
    @Composable fun RowScope.Actions() {
        HistoryButton("Undo", history.canUndo, mirrored = false, onClick = onUndo)
        HistoryButton("Redo", history.canRedo, mirrored = true, onClick = onRedo)
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.s, vertical = Space.xs)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = gap, verticalAlignment = Alignment.CenterVertically) {
            // Undo and redo sit at the far right of the top row, beside the 1 / 2 / 1/2 buttons, at every width.
            Menu()
            // On a narrow screen the buttons leave the swatches no room here, so they get a row of their own.
            if (wide) { Swatches(); Status() } else Spacer(Modifier.weight(1f))
            Previews(); Actions()
        }
        if (!wide) Row(Modifier.fillMaxWidth(), horizontalArrangement = gap, verticalAlignment = Alignment.CenterVertically) {
            Swatches(); Status()
        }
    }
}

/** The menu button, as three bars. The menu itself is [MenuSheet], drawn over the studio. */
@Composable
private fun RowScope.MenuButton(onOpen: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Box(
        Modifier.size(TOUCH_MIN_DP.dp).clip(CircleShape)
            .clickable(role = Role.Button, onClick = onOpen)
            .semantics { contentDescription = "Menu" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(20.dp)) {
            val w = 2.dp.toPx()
            for (i in 0..2) {
                val y = size.height * (.2f + .3f * i)
                drawLine(ink, Offset(0f, y), Offset(size.width, y), strokeWidth = w, cap = StrokeCap.Round)
            }
        }
    }
}

/**
 * The menu: Projects, Export, and About with the licences. It is drawn in the studio, not in a popup, so
 * it is part of the same screen and the same accessibility tree. A tap outside closes it.
 */
@Composable
private fun MenuSheet(onClose: () -> Unit, onProjects: () -> Unit, onExport: () -> Unit, onHelp: () -> Unit, onAbout: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().clickable(role = Role.Button, onClickLabel = "Close menu", onClick = onClose)
        .semantics { contentDescription = "Close menu" })
    Column(
        Modifier.padding(start = Space.s, top = TOUCH_MIN_DP.dp + Space.m).width(200.dp)
            .clip(MaterialTheme.shapes.medium).background(scheme.surfaceVariant),
    ) {
        for ((name, act) in listOf("Projects" to onProjects, "Help" to onHelp, "About" to onAbout)) {
            // The whole row is the target, not just the label, so a tap beside the word still navigates.
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                TextAction(onClick = { onClose(); act() }, modifier = Modifier.fillMaxWidth()) {
                    Text(name, color = scheme.onSurface, modifier = Modifier.weight(1f))
                }
            }
        }
        // The studio's one Hero: Export. The menu is where it lives, so it is audited while the menu is open.
        Box(Modifier.fillMaxWidth().padding(Space.s), contentAlignment = Alignment.Center) {
            ConveyAction(
                onClick = { onClose(); onExport() },
                weight = ConveyWeight.Hero,
                purpose = "Choose a format and save the stencil",
                produces = ConveyOutcome.StateChange("the export sheet opens"),
            ) { Text("Export") }
        }
    }
    HeroAudit("Menu")
}

/**
 * Explicit global view selection. The numbered buttons never change the tool or selected sheet.
 */
@Composable
private fun RowScope.PreviewButton(number: String, name: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.size(TOUCH_MIN_DP.dp).clip(CircleShape)
            .border(if (selected) 2.dp else 1.dp, if (selected) scheme.primary else scheme.outline, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$number, $name"; this.selected = selected },
        contentAlignment = Alignment.Center,
    ) { Text(number, color = if (selected) scheme.primary else scheme.onSurface, maxLines = 1,
        style = if (number.length > 1) MaterialTheme.typography.labelSmall else LocalTextStyle.current) }
}

/** Undo or redo as a curved arrow; its accessible name is the word. */
@Composable
private fun HistoryButton(name: String, enabled: Boolean, mirrored: Boolean, onClick: () -> Unit) {
    val ink = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
    Box(
        Modifier.size(TOUCH_MIN_DP.dp).clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = name; if (!enabled) disabled() },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(20.dp).graphicsLayer { scaleX = if (mirrored) -1f else 1f }) {
            val w = 1.8.dp.toPx()
            val r = size.width * .38f
            val c = Offset(size.width * .55f, size.height * .58f)
            drawArc(ink, startAngle = 180f, sweepAngle = 220f, useCenter = false,
                topLeft = c - Offset(r, r), size = Size(r * 2, r * 2), style = Stroke(w, cap = StrokeCap.Round))
            val tip = Offset(c.x - r, c.y)
            drawLine(ink, tip, tip + Offset(-r * .45f, -r * .5f), strokeWidth = w, cap = StrokeCap.Round)
            drawLine(ink, tip, tip + Offset(r * .55f, -r * .45f), strokeWidth = w, cap = StrokeCap.Round)
        }
    }
}

/** The message and the saving warning, wherever the person is. */
@Composable
internal fun Notices(state: StencilState, ui: StudioUi, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        WarningNote(state, ui)
        MessageNote(state, ui)
    }
}

/** Why the work is not being saved, or could not be restored. It stays until tapped or the saving recovers. */
@Composable
private fun WarningNote(state: StencilState, ui: StudioUi) {
    val warning = state.workspaceWarning
    if (warning == null) {
        // Once saving recovers, the same warning is news again.
        SideEffect { ui.dismissedWarning = null }
        return
    }
    if (warning == ui.dismissedWarning) return
    Text(
        warning, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error,
        modifier = Modifier.widthIn(max = 480.dp).clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(role = Role.Button, onClickLabel = "Dismiss") { ui.dismissedWarning = warning }
            .padding(horizontal = Space.m, vertical = Space.xs),
    )
}

/**
 * The one place a message appears: a slim note out of the way of the picture. It dismisses itself after
 * [MESSAGE_SHOWN_MS]; a tap dismisses it sooner. An answer to something the person did is always shown; a note
 * the generation repeats each time it runs is not shown again for [MESSAGE_COOLDOWN_MS].
 */
@Composable
private fun MessageNote(state: StencilState, ui: StudioUi) {
    val text = state.message
    val repeatable = text != null && text == state.repeatableNote
    fun dismiss() { ui.noteShowing = null; state.dismissMessage() }
    // Decided once per appearance: showing it must not immediately make it "shown already". A note still on screen
    // when another host takes over (export opening over the studio, say) is the same appearance.
    val cooling = remember(text) {
        repeatable && ui.noteShowing != text &&
            ui.notesShown[text]?.let { it.elapsedNow().inWholeMilliseconds < MESSAGE_COOLDOWN_MS } == true
    }
    LaunchedEffect(text) {
        if (text == null) { ui.noteShowing = null; return@LaunchedEffect }
        if (cooling) { state.dismissMessage(); return@LaunchedEffect }
        if (repeatable) ui.notesShown[text] = kotlin.time.TimeSource.Monotonic.markNow()
        ui.noteShowing = text
        delay(MESSAGE_SHOWN_MS)
        if (state.message == text) dismiss()
    }
    if (text == null || cooling) return
    Text(
        text, style = MaterialTheme.typography.labelMedium, maxLines = 3,
        modifier = Modifier.widthIn(max = 480.dp).clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .85f))
            .clickable(role = Role.Button, onClickLabel = "Dismiss", onClick = ::dismiss)
            .padding(horizontal = Space.m, vertical = Space.xs),
    )
}

/** How long a message stays before it goes by itself. */
private const val MESSAGE_SHOWN_MS = 4_500L

/** How long the same generation note stays quiet after it has been shown. */
private const val MESSAGE_COOLDOWN_MS = 120_000L

/**
 * Global display controls: reachable with every tool, with actual-sheet selection independent
 * of the palette editor. A diagnostic may be compared against the combined paint at any time.
 */
@Composable
private fun GlobalViewBar(state: StencilState, ui: StudioUi, expandedMaxHeight: androidx.compose.ui.unit.Dp) {
    var expanded by remember { mutableStateOf(false) }
    var overlaysExpanded by remember { mutableStateOf(false) }
    val stencil = state.separation
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.s), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Choice("Views", expanded) { expanded = !expanded }
            Choice("Overlays", overlaysExpanded) { overlaysExpanded = !overlaysExpanded }
            Text(ui.view.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
            if (ui.view.frontal) {
                Choice("Compare views", ui.compareCombined) {
                    ui.compareCombined = !ui.compareCombined
                    ui.comparisonView = if (ui.view == WorkspaceView.PREVIEW) WorkspaceView.ORIGINAL else WorkspaceView.PREVIEW
                    ui.wipe = if (ui.compareCombined) .5f else 0f
                    ui.wipeComparison = false
                    if (ui.compareCombined) expanded = true
                }
            }
        }
        // More diagnostic choices must not consume the working canvas on small screens.
        if (expanded || overlaysExpanded) Column(
            Modifier.heightIn(max = expandedMaxHeight).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            if (expanded) {
                if (ui.view.frontal && (ui.compareCombined || ui.wipeComparison || ui.wipe in 0.001f..0.999f)) {
                    ChipRow {
                        Choice("Side by side", !ui.wipeComparison) { ui.wipeComparison = false; ui.wipe = .5f }
                        Choice("Wipe comparison", ui.wipeComparison) { ui.wipeComparison = true; ui.wipe = .5f }
                    }
                }
                if (ui.compareCombined) ChipRow {
                    for (option in WorkspaceView.entries.filter { it.frontal && it != ui.view && (!it.virtualEvidence || state.progressive) }) {
                        Choice("Compare against " + option.label.lowercase(), ui.comparisonView == option) {
                            ui.comparisonView = option
                            if (option.usesSheet && state.shownSheet == null && stencil != null && stencil.sheets.isNotEmpty()) state.show(0)
                        }
                    }
                }
                ChipRow {
                    for (option in WorkspaceView.entries.filter { !it.virtualEvidence || state.progressive }) {
                        Choice("View " + option.label.lowercase(), ui.view == option) {
                            ui.selectView(option)
                            if (option.usesSheet && state.shownSheet == null &&
                                stencil != null && stencil.sheets.isNotEmpty()) state.show(0)
                            expanded = false
                        }
                    }
                }
            }
            if (overlaysExpanded) {
                ChipRow {
                    Choice("Cut boundaries", ui.cutOverlay) { ui.cutOverlay = !ui.cutOverlay }
                    Choice("Protected areas", ui.protectOverlay) { ui.protectOverlay = !ui.protectOverlay }
                    Choice("Removed subject", ui.removedOverlay) { ui.removedOverlay = !ui.removedOverlay }
                    Choice("Cut risk overlay", ui.riskOverlay) { ui.riskOverlay = !ui.riskOverlay }
                    Choice("Crop", ui.cropOverlay) { ui.cropOverlay = !ui.cropOverlay }
                    Choice("Depth contours", ui.depthOverlay) { ui.depthOverlay = !ui.depthOverlay }
                    // With the original lighting there is no light whose direction could be shown.
                    if (guidedLight(state.flatLighting, state.lighting) != null) {
                        Choice("Light direction", ui.lightOverlay) { ui.lightOverlay = !ui.lightOverlay }
                    }
                    Choice("Bridges", ui.bridgeOverlay) { ui.bridgeOverlay = !ui.bridgeOverlay }
                    Choice("Gradient guidance", ui.gradientOverlay) { ui.gradientOverlay = !ui.gradientOverlay }
                    Choice("Candidate difference", ui.differenceOverlay) { ui.differenceOverlay = !ui.differenceOverlay }
                    Choice("Assess all sheets", ui.assessAllSheets) { ui.assessAllSheets = !ui.assessAllSheets }
                }
                if (ui.cutOverlay) ScrubField("Cut boundary opacity", "${(ui.overlayOpacity * 100).roundToInt()}%", ui.overlayOpacity, 0f..1f) { ui.overlayOpacity = it }
                if (ui.protectOverlay) ScrubField("Protection opacity", "${(ui.protectOpacity * 100).roundToInt()}%", ui.protectOpacity, 0f..1f) { ui.protectOpacity = it }
                if (ui.removedOverlay) ScrubField("Removed subject opacity", "${(ui.removedOpacity * 100).roundToInt()}%", ui.removedOpacity, 0f..1f) { ui.removedOpacity = it }
                if (ui.cropOverlay) ScrubField("Crop overlay opacity", "${(ui.cropOpacity * 100).roundToInt()}%", ui.cropOpacity, 0f..1f) { ui.cropOpacity = it }
                if (ui.depthOverlay) ScrubField("Depth contour opacity", "${(ui.depthOpacity * 100).roundToInt()}%", ui.depthOpacity, 0f..1f) { ui.depthOpacity = it }
                if (ui.lightOverlay && guidedLight(state.flatLighting, state.lighting) != null) ScrubField("Light guide opacity", "${(ui.lightOpacity * 100).roundToInt()}%", ui.lightOpacity, 0f..1f) { ui.lightOpacity = it }
                if (ui.bridgeOverlay) ScrubField("Bridge overlay opacity", "${(ui.bridgeOpacity * 100).roundToInt()}%", ui.bridgeOpacity, 0f..1f) { ui.bridgeOpacity = it }
                if (ui.gradientOverlay) ScrubField("Gradient overlay opacity", "${(ui.gradientOpacity * 100).roundToInt()}%", ui.gradientOpacity, 0f..1f) { ui.gradientOpacity = it }
                if (ui.differenceOverlay) ScrubField("Difference overlay opacity", "${(ui.differenceOpacity * 100).roundToInt()}%", ui.differenceOpacity, 0f..1f) { ui.differenceOpacity = it }
                if (ui.riskOverlay) {
                    ScrubField("Cut risk opacity", "${(ui.riskOpacity * 100).roundToInt()}%", ui.riskOpacity, 0f..1f) { ui.riskOpacity = it }
                    val assessment = ui.currentInspection(ui.inspectionRequest(state))
                    Text(when {
                        state.shownSheet == null -> "Choose a sheet for risk assessment."
                        assessment == null -> "Selected sheet risks not yet assessed."
                        assessment.isFailure -> "Selected sheet risk assessment failed."
                        else -> "Selected sheet: yellow caution, red danger."
                    }, style = MaterialTheme.typography.labelSmall)
                }
                if (ui.assessAllSheets) {
                    val all = ui.currentAggregateInspection(ui.aggregateInspectionRequest(state))
                    Text(when {
                        all == null -> "All-sheet risks not yet assessed."
                        all.isFailure -> "All-sheet risk assessment failed."
                        else -> {
                            val summary = all.getOrThrow()
                            "All sheets: ${summary.looseIslands} loose islands, ${summary.weakIslands} weakly held, " +
                                "${summary.fineCuts} fine openings, ${summary.narrowStockPixels} narrow-stock pixels. Estimates only."
                        }
                    }, style = MaterialTheme.typography.labelSmall)
                }
                if (ui.bridgeOverlay) Text("Bridges: blue concealed, orange exposed, red weak. Estimates, not material guarantees.",
                    style = MaterialTheme.typography.labelSmall)
                if (ui.gradientOverlay) Text("Gradient arrows point towards the unpainted tail; guidance only, never a cut.",
                    style = MaterialTheme.typography.labelSmall)
                if (ui.differenceOverlay) Text("Difference: transparent where candidate and reference agree; tint marks divergence.",
                    style = MaterialTheme.typography.labelSmall)
            }
        }
        if (stencil != null && (ui.view.usesSheet || (ui.compareCombined && ui.comparisonView.usesSheet) || ui.cutOverlay || ui.riskOverlay)) {
            SheetStrip(stencil.sheets, state.shownSheet, state::show, alwaysScroll = true, locked = state.lockedSheets)
        }
    }
}

/** The five tools as a row of tabs. */
@Composable
private fun ToolBar(ui: StudioUi) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = Space.xs, vertical = Space.xs), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        for (tool in StudioTool.entries) {
            val chosen = ui.tool == tool
            Box(
                Modifier.weight(1f).touchTarget().clip(MaterialTheme.shapes.small)
                    .background(if (chosen) scheme.primary else Color.Transparent)
                    .clickable(role = Role.Tab) { ui.openTool(tool) }
                    // The name starts with the visible word; "tool" keeps it apart from chips that share the word.
                    .semantics { contentDescription = "${tool.label} tool"; selected = chosen },
                contentAlignment = Alignment.Center,
            ) {
                Text(tool.label, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                    color = if (chosen) scheme.onPrimary else scheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * Renders the independently chosen view. Frontal views share source coordinates, and the active
 * tool determines the gesture, not the bitmap. A separate combined reference remains visible
 * in diagnostic views; exports continue to use the actual framed separation.
 */
@Composable
private fun CanvasHost(state: StencilState, ui: StudioUi, zoomControls: Boolean, modifier: Modifier) {
    val source = state.source ?: return
    val shown = ui.view
    val sourceBitmap = remember(source) { argbToImageBitmap(source.pixels, source.width, source.height) }
    val stencil = state.separation
    val sheet = state.shownSheet?.takeIf { stencil != null && it in stencil.sheets.indices }
    val frame = state.frame
    // A displayed sheet is not the composite. Both are derived from the actual committed masks,
    // then positioned in the source extent for editing (not for export).
    val activeDraft = ui.paletteDraft?.takeIf { (s, c) ->
        stencil != null && s in stencil.sheets.indices && (stencil.sheets[s].color and 0xFFFFFF) != (c and 0xFFFFFF)
    }
    val hidden = if (stencil == null) emptySet() else ui.hiddenSheets.filterTo(HashSet()) { it in stencil.sheets.indices }
    val composite = remember(source, stencil, frame) {
        stencil?.let {
            val aligned = Framing.inSource(RgbaImage(it.width, it.height, it.render()), frame, source.width, source.height)
            argbToImageBitmap(aligned.pixels, aligned.width, aligned.height)
        }
    }
    val editedPreview = remember(source, stencil, frame, activeDraft, hidden, composite) {
        if (activeDraft == null && hidden.isEmpty()) composite else
        stencil?.let {
            val previewStencil = activeDraft?.let { (s, c) -> it.withSheetColor(s, c) } ?: it
            val pixels = if (hidden.isEmpty()) previewStencil.render() else previewStencil.renderVisible(hidden)
            val aligned = Framing.inSource(RgbaImage(previewStencil.width, previewStencil.height, pixels), frame, source.width, source.height)
            argbToImageBitmap(aligned.pixels, aligned.width, aligned.height)
        }
    }
    val preparedImage = state.prepared
    val prepared = remember(source, preparedImage, frame) {
        preparedImage?.let {
            val aligned = Framing.inSource(it, frame, source.width, source.height)
            argbToImageBitmap(aligned.pixels, aligned.width, aligned.height)
        }
    }
    // While the stencil is remade the last picture stays up rather than flashing to the original.
    var lastResult by remember(source) { mutableStateOf<ImageBitmap?>(null) }
    // A generation that failed has no result to stand in for: the last one no longer matches the settings.
    if (state.failure != null) lastResult = null else composite?.let { lastResult = it }
    val provisional = state.provisionalComposite
    val reference = composite ?: lastResult ?: provisional
    val pending = ui.pendingArtDrafts(state)
    val referenceLabel = when {
        composite == null && lastResult == null && provisional != null -> "Provisional stencil"
        composite == null && lastResult != null -> "Last combined stencil"
        state.busy || pending -> "Last combined stencil"
        else -> "Combined stencil"
    }
    var lastPrepared by remember(source) { mutableStateOf<ImageBitmap?>(null) }
    prepared?.let { lastPrepared = it }
    var liveStroke by remember(source, ui.tool, ui.depthEditing, ui.protecting) { mutableStateOf(emptyList<MaskPoint>()) }
    // Inspection is a derived result keyed to the exact committed cuts and scale. A new
    // sheet/scale/draft invalidates both the picture and its legend in the same composition.
    val inspectionRequest = ui.inspectionRequest(state)
    LaunchedEffect(inspectionRequest) {
        ui.inspection = null
        val request = inspectionRequest ?: return@LaunchedEffect
        delay(150)
        val result = try {
            Result.success(withContext(Dispatchers.Default) {
                StencilInspection.inspect(request.stencil, request.sheet, request.widthMm.toDouble(), request.bridgeMm.toDouble())
            })
        } catch (cancelled: CancellationException) { throw cancelled } catch (error: Exception) { Result.failure(error) }
        if (ui.inspectionRequest(state) == request) ui.inspection = request to result
    }
    // Aggregate assessment is lazy and bounded: only counts are retained, never per-sheet heatmaps.
    val aggregateRequest = if (ui.assessAllSheets) ui.aggregateInspectionRequest(state) else null
    LaunchedEffect(aggregateRequest) {
        ui.aggregateInspection = null
        val request = aggregateRequest ?: return@LaunchedEffect
        delay(150)
        val result = try {
            Result.success(withContext(Dispatchers.Default) {
                StencilInspection.summariseAll(request.stencil, request.widthMm.toDouble(), request.bridgeMm.toDouble())
            })
        } catch (cancelled: CancellationException) { throw cancelled } catch (error: Exception) { Result.failure(error) }
        if (ui.aggregateInspectionRequest(state) == request) ui.aggregateInspection = request to result
    }

    val frontal = shown.frontal
    val maskBrush = MaskBrush.of(ui.maskRestore, ui.maskRegion)
    val maskEditing = ui.tool == StudioTool.SUBJECT && state.removeBackground && state.automaticMask != null && !ui.cropping
    val depthEditing = paintsDepth(ui.tool, ui.depthEditing, state.inferredDepth != null && state.depthSubject != null,
        lit = state.flatLighting.enabled || state.lighting.enabled)
    val protectEditing = ui.tool == StudioTool.LIGHT && ui.protecting
    var gesture: CanvasGesture = CanvasGesture.Pan
    // Both panes use the same rendering path; reference rendering cannot author edits.
    @Composable fun renderView(shown: WorkspaceView, referencePane: Boolean): Pair<ImageBitmap?, String> {
        var after: ImageBitmap?
        var label: String
        when (shown) {
            WorkspaceView.ORIGINAL -> {
                after = sourceBitmap
                label = "Original picture"
            }
            WorkspaceView.FINE_SOURCE, WorkspaceView.FINE_PREPARED -> {
                val raw = shown == WorkspaceView.FINE_SOURCE
                val evidence = if (raw) state.sourceVirtualEvidence else state.preparedVirtualEvidence
                val drawn = if (raw) null else frame
                val fine by key(evidence, drawn) {
                    produceState<Pair<ImageBitmap, QualityStats>?>(null) {
                        if (evidence == null) return@produceState
                        try {
                            val (aligned, quality) = withContext(Dispatchers.Default) {
                                val raster = evidence.render()
                                Framing.inSource(raster, drawn, source.width, source.height) to evidence.reconstructionError(raster)
                            }
                            value = argbToImageBitmap(aligned.pixels, aligned.width, aligned.height) to quality
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Throwable) { /* The read-only reference must never block normal editing. */ }
                    }
                }
                after = fine?.first
                val quality = fine?.second
                val title = if (raw) "Source fine reference" else if (state.busy || pending) "Last evaluated fine reference" else "Evaluated fine reference"
                label = if (quality == null || evidence == null) {
                    "$title — ${if (state.busy) "pending" else "unavailable"}"
                } else {
                    val mean = (quality.meanDeltaE * 1000).roundToInt() / 1000.0
                    "$title · ${evidence.virtualLayers} virtual paints · mean Oklab difference $mean · ${quality.alphaMismatch} alpha mismatches"
                }
            }
            WorkspaceView.MASKING -> {
                val automatic = state.automaticMask
                val strokes = if (!maskEditing || liveStroke.isEmpty()) ui.maskDraft else ui.maskDraft + maskBrush.stroke(liveStroke, ui.maskRadius)
                val overlay = ui.maskOverlay
                val masked by produceState<ImageBitmap?>(null, source, automatic, strokes, overlay) {
                    if (automatic == null) return@produceState
                    if (liveStroke.isNotEmpty()) delay(LIVE_PREVIEW_MS)
                    // A failed preview render must leave the last picture visible, never end the session.
                    runCatching {
                        val rendered = withContext(Dispatchers.Default) {
                            val corrected = MaskCorrections.apply(source, automatic, strokes).image
                            if (overlay) MaskCorrections.overlay(source, corrected) else corrected
                        }
                        argbToImageBitmap(rendered.pixels, rendered.width, rendered.height)
                    }.onFailure { if (it is CancellationException) throw it }.getOrNull()?.let { value = it }
                }
                after = masked ?: sourceBitmap
                label = "Subject mask"
            }
            WorkspaceView.DEPTH, WorkspaceView.FALSE_COLOUR, WorkspaceView.SHADED -> {
                val subject = state.depthSubject
                val inferred = state.inferredDepth
                val live = if (depthEditing) liveStroke else emptyList()
                val draft = if (live.isEmpty()) ui.depthDraft else ui.depthDraft.copy(strokes = ui.depthDraft.strokes +
                    DepthStroke(live, ui.depthRadius, ui.depthMode, ui.depthStrength, ui.depthHardness, ui.depthTarget))
                val depth by produceState<ImageBitmap?>(null, subject, inferred, draft, shown) {
                    if (subject == null || inferred == null) return@produceState
                    delay(if (live.isEmpty()) 100 else LIVE_PREVIEW_MS)
                    runCatching {
                        val image = withContext(Dispatchers.Default) {
                            if (shown == WorkspaceView.SHADED) DepthLighting.relight(subject, draft.apply(inferred, subject),
                                LightingParams(enabled = true, flatMatteMix = 1f, elevation = 35f, ambient = .2f, intensity = 1f))
                            else draft.preview(inferred, subject, shown == WorkspaceView.FALSE_COLOUR)
                        }
                        argbToImageBitmap(image.pixels, image.width, image.height)
                    }.onFailure { if (it is CancellationException) throw it }.getOrNull()?.let { value = it }
                }
                after = depth
                label = if (depth == null) "No depth yet" else "Depth map"
            }
            WorkspaceView.ORBIT, WorkspaceView.OCCLUSION -> {
                val scene = state.reliefScene
                val light = state.lighting
                val yaw = ui.yaw; val pitch = ui.pitch; val shadowOnly = shown == WorkspaceView.OCCLUSION
                val effects = state.preparedAdjustments
                val orbit by produceState<ImageBitmap?>(null, scene, light, yaw, pitch, shadowOnly, effects) {
                    if (scene == null) return@produceState
                    delay(80)
                    runCatching {
                        val rendered = withContext(Dispatchers.Default) {
                            val image = scene.renderOrbit(light, yaw, pitch, shadowOnly)
                            if (shadowOnly) image else effects.apply(image)
                        }
                        argbToImageBitmap(rendered.pixels, rendered.width, rendered.height)
                    }.onFailure { if (it is CancellationException) throw it }.getOrNull()?.let { value = it }
                }
                after = orbit
                label = shown.label
            }
            WorkspaceView.CUT_RISKS -> {
                val inspected = ui.currentInspection(inspectionRequest)?.getOrNull()?.image
                val bitmap = remember(source, inspected, frame) {
                    inspected?.takeIf { it.width == (frame?.width ?: source.width) && it.height == (frame?.height ?: source.height) }?.let {
                        val aligned = Framing.inSource(it, frame, source.width, source.height)
                        argbToImageBitmap(aligned.pixels, aligned.width, aligned.height)
                    }
                }
                after = bitmap ?: reference ?: sourceBitmap
                label = if (bitmap != null && sheet != null) "Sheet ${sheet + 1} cut risks" else "Cut risks pending — combined reference"
            }
            WorkspaceView.PREPARED -> {
                after = prepared ?: lastPrepared ?: sourceBitmap
                label = if (state.busy || pending || (prepared == null && lastPrepared != null)) "Last prepared image" else "Prepared image"
                if (protectEditing && !referencePane) {
                    // Marked on the whole source, whose pixels the strokes are measured in, washed where protected.
                    val protect = !ui.protectErase
                    fun stroke(points: List<MaskPoint>) = MaskStroke(points, ui.protectRadius, restore = protect)
                    val strokes = if (liveStroke.isEmpty()) ui.protectDraft else ui.protectDraft + stroke(liveStroke)
                    val marked by produceState<ImageBitmap?>(null, source, strokes) {
                        if (liveStroke.isNotEmpty()) delay(LIVE_PREVIEW_MS)
                        runCatching {
                            val image = withContext(Dispatchers.Default) { ProtectedAreas.overlay(source, strokes) }
                            argbToImageBitmap(image.pixels, image.width, image.height)
                        }.onFailure { if (it is CancellationException) throw it }.getOrNull()?.let { value = it }
                    }
                    after = marked ?: sourceBitmap
                    label = "Protected detail"
                }
            }
            WorkspaceView.LAYERS, WorkspaceView.PROGRESSION -> {
                val sheetBitmap = remember(source, stencil, frame, sheet, shown, activeDraft) {
                    if (stencil != null && sheet != null) {
                        val previewStencil = activeDraft?.let { (s, c) -> stencil.withSheetColor(s, c) } ?: stencil
                        val pixels = if (shown == WorkspaceView.PROGRESSION) previewStencil.renderThrough(sheet) else previewStencil.render(sheet)
                        val aligned = Framing.inSource(RgbaImage(previewStencil.width, previewStencil.height, pixels), frame, source.width, source.height)
                        argbToImageBitmap(aligned.pixels, aligned.width, aligned.height)
                    } else null
                }
                after = sheetBitmap ?: reference ?: sourceBitmap
                label = if (sheetBitmap != null && sheet != null) {
                    if (shown == WorkspaceView.PROGRESSION) "Painted through sheet ${sheet + 1}" else "Sheet ${sheet + 1}"
                } else if (reference != null) referenceLabel else "Original picture — stencil pending"
            }
            WorkspaceView.PREVIEW -> {
                after = if (referencePane) reference ?: sourceBitmap else editedPreview ?: reference ?: sourceBitmap
                label = when {
                    referencePane -> if (reference != null) referenceLabel else "Original picture — stencil pending"
                    ui.wipe >= 1f && !ui.compareCombined -> "Original picture"
                    activeDraft != null -> "Draft paint preview"
                    hidden.isNotEmpty() -> "Visible sheets preview"
                    reference != null -> referenceLabel
                    else -> "Original picture — stencil pending"
                }
            }
        }
        return after to label
    }
    val (after, label) = key(source, shown) { renderView(shown, referencePane = false) }
    val width = if (frontal) source.width else after?.width ?: source.width
    val height = if (frontal) source.height else after?.height ?: source.height
    // Tools own gestures. All frontal representations use source coordinates, even when the
    // selected view is an individual sheet or a diagnostic. Orbit/occlusion never author pixels.
    val gestureRoute = resolveCanvasGesture(shown, ui.tool, ui.cropping, maskEditing, protectEditing, depthEditing,
        !ui.depthEditing && (state.flatLighting.enabled || state.lighting.enabled),
        ui.editingLayer != null && !state.snapped,
        ui.cutBrushOpen != null && stencil != null && sheet != null && !state.busy)
    when (gestureRoute) {
        GestureRoute.CROP ->
            gesture = CanvasGesture.Crop(state.crop) { state.updateCrop(it) }
        GestureRoute.MASK -> gesture = CanvasGesture.Brush(
            radius = ui.maskRadius,
            ink = if (ui.maskRestore) Color(0xAAFFFFFF) else Color(0xAAFF1830),
            region = ui.maskRegion,
            onLive = { liveStroke = it },
            onStroke = { points -> liveStroke = emptyList(); ui.maskDraft = ui.maskDraft + maskBrush.stroke(points, ui.maskRadius) },
        )
        GestureRoute.PROTECT -> gesture = CanvasGesture.Brush(
            radius = ui.protectRadius,
            ink = if (ui.protectErase) Color(0xAAFF1830) else Color(0xAAFFD070),
            region = false,
            onLive = { liveStroke = it },
            onStroke = { points ->
                liveStroke = emptyList()
                ui.protectDraft = ui.protectDraft + MaskStroke(points, ui.protectRadius, restore = !ui.protectErase)
            },
        )
        GestureRoute.DEPTH -> gesture = CanvasGesture.Brush(
            radius = ui.depthRadius, ink = Color(0xAAFFFFFF), region = false,
            onLive = { liveStroke = it },
            onStroke = { points ->
                liveStroke = emptyList()
                ui.depthDraft = ui.depthDraft.copy(strokes = ui.depthDraft.strokes +
                    DepthStroke(points, ui.depthRadius, ui.depthMode, ui.depthStrength, ui.depthHardness, ui.depthTarget))
            },
        )
        GestureRoute.LIGHT ->
            gesture = CanvasGesture.PlaceLight { x, y, w, h ->
                ui.lightPoke++
                if (state.lighting.enabled) {
                    val current = state.lighting
                    val angles = LightPointer.fromPoint(x, y, w, h, current.lights?.firstOrNull()?.azimuth ?: current.azimuth)
                    val lights = current.lights
                    state.updateLighting(if (lights.isNullOrEmpty()) current.copy(azimuth = angles.azimuth, elevation = angles.elevation)
                        else current.copy(lights = listOf(lights.first().copy(azimuth = angles.azimuth, elevation = angles.elevation)) + lights.drop(1)))
                } else {
                    val current = state.flatLighting
                    val angles = LightPointer.fromPoint(x, y, w, h, current.azimuth)
                    state.updateFlatLighting(current.copy(azimuth = angles.azimuth, elevation = angles.elevation))
                }
            }
        GestureRoute.COLOUR ->
            gesture = CanvasGesture.Pick { x, y ->
                val layer = ui.editingLayer ?: return@Pick
                // colourAt samples the framed prepared image; map the source-space gesture back.
                val (fx, fy) = CanvasGeometry.sourceToFrame(x, y, state.frame, source.width, source.height) ?: return@Pick
                val colour = state.colourAt(fx, fy) ?: return@Pick
                state.setSheetColor(layer, colour)
            }
        GestureRoute.CUT ->
            gesture = CanvasGesture.Brush(
                radius = ui.cutRadius,
                ink = if (ui.cutBrushOpen == true) Color(0xAAFFFFFF) else Color(0xAAFF375F),
                region = false, onLive = { liveStroke = it },
                onStroke = { points ->
                    liveStroke = emptyList()
                    if (stencil != null && sheet != null) state.editCut(stencil, sheet, MaskStroke(points, ui.cutRadius, restore = ui.cutBrushOpen == true))
                },
            )
        GestureRoute.INSPECT ->
            gesture = CanvasGesture.Pick { x, y -> ui.inspectedPoint = x to y }
        GestureRoute.PAN -> Unit
    }
    // Frontal images use the whole source extent. Orbit is a separate projection.
    val cutOverlay = remember(source, stencil, frame, sheet, ui.cutOverlay) {
        if (ui.cutOverlay && stencil != null && sheet != null) {
            val aligned = Framing.inSource(RgbaImage(stencil.width, stencil.height, stencil.cutBoundaryPixels(sheet)), frame, source.width, source.height)
            argbToImageBitmap(aligned.pixels, aligned.width, aligned.height)
        } else null
    }
    val protectWash = showsProtectWash(ui.protectOverlay, protectEditing, shown)
    val protectOverlay = remember(source, ui.protectDraft, protectWash) {
        if (protectWash) ProtectedAreas.mask(source, ui.protectDraft)?.let { mask ->
            argbToImageBitmap(IntArray(mask.size) { if (mask[it]) 0xFFFFD070.toInt() else 0 }, source.width, source.height)
        } else null
    }
    val removedOverlay = remember(source, state.automaticMask, ui.maskDraft, state.removeBackground, ui.removedOverlay) {
        if (ui.removedOverlay && state.removeBackground) state.automaticMask?.let { automatic ->
            val corrected = MaskCorrections.apply(source, automatic, ui.maskDraft).image
            argbToImageBitmap(IntArray(source.pixels.size) { i ->
                if (source.pixels[i] ushr 24 > 0 && corrected.pixels[i] ushr 24 == 0) 0xFFFF1830.toInt() else 0
            }, source.width, source.height)
        } else null
    }
    // Restoration needs the discarded source as a reference even while the artist views actual cuts.
    // Keep this ghost in the display overlay list; it is not an authored restoration or an export.
    val restoreContext = frontal && maskEditing && ui.maskRestore && shown != WorkspaceView.ORIGINAL && shown != WorkspaceView.MASKING
    val restoreOverlay = remember(source, state.automaticMask, ui.maskDraft, frame, restoreContext) {
        if (!restoreContext) null else state.automaticMask?.let { automatic ->
            val corrected = MaskCorrections.apply(source, automatic, ui.maskDraft).image
            val ghost = IntArray(source.pixels.size) { i ->
                if (corrected.pixels[i] ushr 24 == 0 || frame?.contains(i % source.width, i / source.width) == false)
                    source.pixels[i] else 0
            }
            argbToImageBitmap(ghost, source.width, source.height)
        }
    }
    val riskImage = ui.currentInspection(inspectionRequest)?.getOrNull()?.image
    val riskOverlay = remember(source, riskImage, frame, ui.riskOverlay) {
        if (ui.riskOverlay && riskImage != null) {
            val transparent = RgbaImage(riskImage.width, riskImage.height, IntArray(riskImage.pixels.size) { i ->
                val color = riskImage.pixels[i]
                if (color == StencilInspection.OPENING || color == StencilInspection.SAFE) 0 else color
            })
            val aligned = Framing.inSource(transparent, frame, source.width, source.height)
            argbToImageBitmap(aligned.pixels, aligned.width, aligned.height)
        } else null
    }
    val cropOverlayImage = remember(source, state.crop, ui.cropOverlay) {
        if (!ui.cropOverlay) null else {
            val r = DiagnosticOverlays.crop(source.width, source.height, state.crop)
            argbToImageBitmap(r.pixels, r.width, r.height)
        }
    }
    val depthOverlayImage = remember(source, state.inferredDepth, ui.depthOverlay) {
        if (!ui.depthOverlay) null else DiagnosticOverlays.depthContours(source, state.inferredDepth)?.let {
            argbToImageBitmap(it.pixels, it.width, it.height)
        }
    }
    val bridgeOverlayImage = remember(source, stencil, frame, sheet, ui.bridgeOverlay, ui.printWidthMm) {
        if (!ui.bridgeOverlay || stencil == null || sheet == null) null else {
            val r = DiagnosticOverlays.bridges(stencil, sheet, ui.printWidthMm.toDouble())
            val aligned = Framing.inSource(r, frame, source.width, source.height)
            argbToImageBitmap(aligned.pixels, aligned.width, aligned.height)
        }
    }
    val gradientOverlayImage = remember(source, stencil, frame, sheet, ui.gradientOverlay) {
        if (!ui.gradientOverlay || stencil == null || sheet == null) null else {
            val aligned = Framing.inSource(DiagnosticOverlays.gradient(stencil, sheet), frame, source.width, source.height)
            argbToImageBitmap(aligned.pixels, aligned.width, aligned.height)
        }
    }
    val differenceOverlayImage = remember(source, stencil, frame, activeDraft, hidden, state.prepared, ui.differenceOverlay) {
        if (!ui.differenceOverlay || stencil == null) null else {
            val preview = activeDraft?.let { (s, c) -> stencil.withSheetColor(s, c) } ?: stencil
            val composed = if (hidden.isEmpty()) preview.render() else preview.renderVisible(hidden)
            val candidate = Framing.inSource(RgbaImage(preview.width, preview.height, composed), frame, source.width, source.height)
            val referenceRgba = state.prepared?.let { Framing.inSource(it, frame, source.width, source.height) } ?: source
            val diff = DiagnosticOverlays.difference(referenceRgba, candidate)
            argbToImageBitmap(diff.pixels, diff.width, diff.height)
        }
    }
    val overlays = if (frontal) listOfNotNull(
        restoreOverlay?.let { it to .35f },
        cutOverlay?.let { it to ui.overlayOpacity },
        protectOverlay?.let { it to if (ui.protectOverlay) ui.protectOpacity else PROTECT_WASH_ALPHA },
        removedOverlay?.let { it to ui.removedOpacity },
        riskOverlay?.let { it to ui.riskOpacity },
        cropOverlayImage?.let { it to ui.cropOpacity },
        depthOverlayImage?.let { it to ui.depthOpacity },
        bridgeOverlayImage?.let { it to ui.bridgeOpacity },
        gradientOverlayImage?.let { it to ui.gradientOpacity },
        differenceOverlayImage?.let { it to ui.differenceOpacity },
    ) else emptyList()
    val compare = frontal && ui.compareCombined && ui.comparisonView.frontal && ui.comparisonView != shown
    val (before, beforeLabel) = if (compare) {
        key(source, ui.comparisonView) { renderView(ui.comparisonView, referencePane = true) }
    } else (if (frontal && after != null && after !== sourceBitmap) sourceBitmap else null) to "Original"
    val fraction = if (compare && !ui.wipeComparison) .5f else ui.wipe

    // The light guide shows while the light is being moved.
    var adjusting by remember { mutableStateOf(false) }
    LaunchedEffect(ui.lightPoke) { if (ui.lightPoke > 0) { adjusting = true; delay(900); adjusting = false } }
    val guided = guidedLight(state.flatLighting, state.lighting)
    // The guide can also be a persistent, view-only overlay, independent of the light gesture.
    val guideOn = frontal && guided != null && (ui.lightOverlay ||
        (gesture is CanvasGesture.PlaceLight && lightGuideVisible(adjusting, state.updating)))
    val guideAlpha by animateFloatAsState(if (guideOn) ui.lightOpacity else 0f, LocalConveyGrammar.current[if (guideOn) "reveal" else "dismiss"], label = "lightGuide")
    // Each image opens where it was last left: its whole picture the first time.
    val viewStore = rememberKeyValueStore()
    var viewKey by remember(source) { mutableStateOf<String?>(null) }
    var resultBounds by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(source) {
        ui.canvasView = ViewTransform.Identity
        val key = withContext(Dispatchers.Default) { WorkspaceCodec.sourceKey(source) }
        val bounds = snapshotFlow { resultBounds }.first { it.width > 0 && it.height > 0 }
        ui.canvasView = ViewMemory.load(viewStore, key) {
            CanvasGeometry.sourceView(it, source.width, source.height, bounds.width.toFloat(), bounds.height.toFloat())
        }
        viewKey = key
    }
    LaunchedEffect(viewKey, ui.canvasView) {
        val key = viewKey ?: return@LaunchedEffect
        delay(300)
        ViewMemory.save(viewStore, key, ui.canvasView)
    }

    Box(modifier.conveyYield(
        if (state.updating) ConveyYield.Determinate(state.processingProgress) else ConveyYield.Idle,
        fillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
    )) {
        if (!ui.wipeComparison && CanvasGeometry.sideBySide(fraction, before != null)) {
            // 1/2: the original and the result as two whole, labelled pictures under one zoom and pan, so a detail
            // found on one side is the same detail on the other. Painting, light and colour tools act on the result.
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    StudioCanvas(
                        after = before, before = null, imageW = width, imageH = height, label = beforeLabel, gesture = CanvasGesture.Pan,
                        wipe = 0f, onWipe = {}, divider = false, view = ui.activeCanvasView, onView = { ui.activeCanvasView = it },
                        modifier = Modifier.fillMaxSize(),
                    )
                    PaneLabel(beforeLabel, Modifier.align(Alignment.TopStart))
                }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    StudioCanvas(
                        after = after, before = null, imageW = width, imageH = height, label = label, gesture = gesture,
                        overlays = overlays, onBounds = { resultBounds = it }, editIdentity = listOf(source, shown.frontal, ui.tool, gestureRoute, sheet.takeIf { gestureRoute == GestureRoute.CUT }, ui.editingLayer.takeIf { gestureRoute == GestureRoute.COLOUR }),
                        wipe = 0f, onWipe = {}, divider = false, view = ui.activeCanvasView, onView = { ui.activeCanvasView = it },
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (guideAlpha > 0.01f && guided != null) LightGuide(guided.azimuth, guided.elevation, guided.intensity, null, Modifier.matchParentSize(), guideAlpha, guided.beamWidth, guided.beamHeight, width, height, ui.activeCanvasView)
                    PaneLabel(label, Modifier.align(Alignment.TopStart))
                }
            }
        } else Box(Modifier.fillMaxSize()) {
            StudioCanvas(
                after = after, before = before, imageW = width, imageH = height, label = label, gesture = gesture,
                overlays = overlays, onBounds = { resultBounds = it }, editIdentity = listOf(source, shown.frontal, ui.tool, gestureRoute, sheet.takeIf { gestureRoute == GestureRoute.CUT }, ui.editingLayer.takeIf { gestureRoute == GestureRoute.COLOUR }),
                wipe = fraction, onWipe = { ui.wipe = it }, divider = ui.wipeComparison && before != null,
                view = ui.activeCanvasView, onView = { ui.activeCanvasView = it },
                modifier = Modifier.fillMaxSize(),
            )
            if (compare && ui.wipeComparison) {
                PaneLabel(beforeLabel, Modifier.align(Alignment.TopStart))
                PaneLabel(label, Modifier.align(Alignment.TopEnd))
            } else if (shown.virtualEvidence) PaneLabel(label, Modifier.align(Alignment.TopStart))
            if (guideAlpha > 0.01f && frontal && guided != null) LightGuide(guided.azimuth, guided.elevation, guided.intensity, null,
                Modifier.matchParentSize(), guideAlpha, guided.beamWidth, guided.beamHeight, width, height, ui.activeCanvasView,
                clipLeftFraction = if (before != null) fraction else 0f)
        }
        if ((!compare || before == null || ui.comparisonView != WorkspaceView.PREVIEW || ui.wipeComparison) && (shown != WorkspaceView.PREVIEW || compare || ui.wipe >= 1f || activeDraft != null || hidden.isNotEmpty() || overlays.isNotEmpty())) {
            // Keep the complete artwork present without replacing the selected diagnostic or tool.
            if (reference != null) Column(
                Modifier.align(Alignment.BottomStart).padding(Space.xs).width(112.dp)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = .95f), MaterialTheme.shapes.small)
                    .clickable(role = Role.Button) { ui.selectView(WorkspaceView.PREVIEW) }
                    .semantics { contentDescription = "Show combined stencil" }
                    .padding(Space.xs),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(reference, contentDescription = null, modifier = Modifier.fillMaxWidth().height(80.dp), contentScale = ContentScale.Fit)
                Text(referenceLabel, style = MaterialTheme.typography.labelSmall)
            }
        }

        if (restoreOverlay != null) PaneLabel("Faint source · restoration reference", Modifier.align(Alignment.BottomCenter))
        CanvasStatus(state, ui, Modifier.align(Alignment.TopCenter).padding(horizontal = Space.s, vertical = 2.dp))
        if (zoomControls) ZoomControls(ui, width, height, resultBounds, Modifier.align(Alignment.BottomEnd).padding(Space.s))
    }
}

/** Whether a drag on the picture paints depth: only with a depth map and a light that uses it. */
internal fun paintsDepth(tool: StudioTool, asked: Boolean, hasDepth: Boolean, lit: Boolean): Boolean =
    tool == StudioTool.LIGHT && asked && hasDepth && lit

/**
 * Whether protected areas are washed over the picture: asked for as an overlay, or being painted in a view that
 * does not already draw them (the prepared view does).
 */
internal fun showsProtectWash(overlayOn: Boolean, painting: Boolean, view: WorkspaceView): Boolean =
    overlayOn || (painting && view != WorkspaceView.PREPARED)

private const val PROTECT_WASH_ALPHA = .45f

/** The name of one picture in the side-by-side comparison. Decorative: the canvas already carries the same label. */
@Composable
private fun PaneLabel(text: String, modifier: Modifier) {
    Text(
        text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(Space.xs).clip(CircleShape).background(MaterialTheme.colorScheme.background.copy(alpha = .8f))
            .padding(horizontal = Space.s, vertical = 2.dp).clearAndSetSemantics {},
    )
}

/** A brief pause before a mid-stroke preview is rendered, so drawing stays smooth on a large image. */
private const val LIVE_PREVIEW_MS = 40L

/**
 * Progress, in place over the picture. It is also where a blocked Export escorts the person, saying
 * what the export is waiting for.
 */
@Composable
private fun CanvasStatus(state: StencilState, ui: StudioUi, modifier: Modifier) {
    val text = canvasStatusText(state.updating, state.busy, state.processingProgress, ui.pendingArtDrafts(state),
        state.separation != null, state.failure)
    Column(modifier.conveyGateLocation(conveyGateOf(EXPORT_GATE, false)),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        if (!ui.exportOpen && !ui.aboutOpen) Notices(state, ui, Modifier)
        if (state.separation == null && state.provisionalComposite != null)
            Text("Provisional stencil · before isolation, lighting and cut planning",
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.background(MaterialTheme.colorScheme.background.copy(alpha = .9f)).padding(Space.xs))
        if (text != null) Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.background.copy(alpha = .8f))
                .padding(horizontal = Space.m, vertical = Space.xs)
                .semantics {
                    contentDescription = if (state.updating) "Updating stencil" else text
                    if (state.updating) progressBarRangeInfo = ProgressBarRangeInfo(state.processingProgress.coerceIn(0f, 1f), 0f..1f)
                },
        )
    }
}

/** What the canvas says about the stencil, or null when it has nothing to say. */
internal fun canvasStatusText(
    updating: Boolean, busy: Boolean, progress: Float, pendingDrafts: Boolean, hasStencil: Boolean, failure: String?,
): String? = when {
    updating -> "Updating stencil ${(progress.coerceIn(0f, 1f) * 100).roundToInt()}%"
    busy -> "Working…"
    pendingDrafts -> "Updating stencil"
    hasStencil -> null
    failure != null -> failure
    else -> "Making the stencil…"
}

@Composable
private fun ZoomControls(ui: StudioUi, imageW: Int, imageH: Int, bounds: IntSize, modifier: Modifier) {
    val zoom = ui.activeCanvasView.scale
    fun zoomTo(target: Float) {
        if (bounds.width <= 0 || bounds.height <= 0 || imageW <= 0 || imageH <= 0) return
        val next = target.coerceIn(ViewTransform.MIN_SCALE, ViewTransform.MAX_SCALE)
        // Zoom buttons are about the remembered source focus, even when a narrow pane clips it.
        val view = ui.activeCanvasView
        ui.activeCanvasView = if (next == 1f) ViewTransform.Identity else
            ViewTransform(next, view.panX * next / zoom, view.panY * next / zoom)
    }
    Row(modifier.clip(CircleShape).background(MaterialTheme.colorScheme.background.copy(alpha = .8f)),
        verticalAlignment = Alignment.CenterVertically) {
        TextAction(onClick = { zoomTo(zoom / 1.5f) }, enabled = zoom > 1f,
            modifier = Modifier.touchTarget().semantics { contentDescription = "Zoom out" }) { Text("−", color = MaterialTheme.colorScheme.onSurface) }
        val percent = "${(zoom * 100).roundToInt()}%"
        // The name starts with the visible percentage, then says what pressing it does.
        TextAction(onClick = { zoomTo(1f) }, modifier = Modifier.touchTarget().semantics { contentDescription = "$percent, reset zoom" }) {
            Text(percent, color = MaterialTheme.colorScheme.onSurface)
        }
        TextAction(onClick = { zoomTo(zoom * 1.5f) }, enabled = zoom < 8f,
            modifier = Modifier.touchTarget().semantics { contentDescription = "Zoom in" }) { Text("+", color = MaterialTheme.colorScheme.onSurface) }
    }
}

/** Explicit views, independent of the active tool. Saved with the work. */
internal enum class WorkspaceView(val label: String) {
    PREVIEW("Preview"), ORIGINAL("Original"), PREPARED("Prepared"), MASKING("Masking"), LAYERS("Sheets"),
    DEPTH("Depth"), FALSE_COLOUR("False colour"), SHADED("Shaded relief"),
    ORBIT("Orbit"), OCCLUSION("Occlusion"), CUT_RISKS("Cut risks"), PROGRESSION("Paint progression"),
    FINE_SOURCE("Fine source"), FINE_PREPARED("Fine evaluated");

    /** Read-only virtual paint references, not physical stencil masks. */
    val virtualEvidence: Boolean get() = this == FINE_SOURCE || this == FINE_PREPARED

    /** Orbit and occlusion are separate projections and cannot share source-space gestures. */
    val frontal: Boolean get() = this != ORBIT && this != OCCLUSION

    /** Views that use the selected actual sheet rather than the palette editor's selection. */
    val usesSheet: Boolean get() = this == LAYERS || this == CUT_RISKS || this == PROGRESSION
}

/** Identity of a read-only risk calculation. Separation uses reference identity, not dimensions. */
internal data class InspectionRequest(val stencil: Separation, val sheet: Int, val widthMm: Float, val bridgeMm: Float)

/** All-sheet summary request: no sheet, but the same geometry/scale/threshold identity. */
internal data class AggregateInspectionRequest(val stencil: Separation, val widthMm: Float, val bridgeMm: Float)

/** One owner for drafts and studio choices, independent of screen size or active tool. */
internal class StudioUi {
    val print = PrintSettings()
    /** Saved as a stage number so older saves still open on the right tool. */
    var step: Int by mutableStateOf(1)
    val tool: StudioTool get() = StudioTool.ofStep(step)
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
    /** Bumped on every light change; the live light guide shows while it is fresh. */
    var lightPoke: Int by mutableStateOf(0)
    var pitch: Float by mutableStateOf(20f)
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

    // Not saved: how the canvas is being looked at, and what is open over it.
    /** How much of the original shows to the left of the wipe divider, 0 to 1. */
    var wipe: Float by mutableStateOf(0f)
    /** The Subject tool is drawing the crop box rather than painting the mask. */
    var cropping: Boolean by mutableStateOf(false)
    /** Painting protected areas in the Light tool; [protectErase] unprotects, [protectDraft] is what is painted so far. */
    var protecting: Boolean by mutableStateOf(false)
    /** Explicit gesture mode, independent of the selected diagnostic view. */
    var depthEditing: Boolean by mutableStateOf(false)
    var protectErase: Boolean by mutableStateOf(false)
    var protectRadius: Float by mutableStateOf(1f)
    var protectDraft: List<MaskStroke> by mutableStateOf(emptyList())
    var canvasView: ViewTransform by mutableStateOf(ViewTransform.Identity)
    /** Orbit magnification and pan must never move the frontal artwork or its saved focus. */
    var orbitView: ViewTransform by mutableStateOf(ViewTransform.Identity)
    var activeCanvasView: ViewTransform
        get() = if (view.frontal) canvasView else orbitView
        set(value) { if (view.frontal) canvasView = value else orbitView = value }
    /** Side-by-side full artwork with the selected frontal diagnostic, without changing tools. */
    var compareCombined: Boolean by mutableStateOf(false)
    /** Secondary frontal view; shares the source transform, not the tool gesture. */
    var comparisonView: WorkspaceView by mutableStateOf(WorkspaceView.PREVIEW)
    /** View-only draggable wipe, as an alternative to two complete panes. */
    var wipeComparison: Boolean by mutableStateOf(false)
    var exportOpen: Boolean by mutableStateOf(false)
    /** The About screen is over the studio. */
    var aboutOpen: Boolean by mutableStateOf(false)
    /** When each repeatable generation note was last shown, so it does not nag. */
    val notesShown = mutableMapOf<String, kotlin.time.TimeSource.Monotonic.ValueTimeMark>()
    /** The note on screen now, whichever host is drawing it. */
    var noteShowing: String? = null
    /** The saving warning the person has tapped away. */
    var dismissedWarning: String? by mutableStateOf(null)
    // The Graffux project (.fux) is how a stencil is saved: one layer per sheet, and the way into GraffitiXR too.
    var exportFormat: ExportFormat by mutableStateOf(ExportFormat.FUX)
    var exportOneSheet: Boolean by mutableStateOf(false)
    /** Invalid export text belongs to the studio rather than a transient sheet composition. */
    var exportInvalidDrafts: Set<String> by mutableStateOf(emptySet())
    private var _editingLayer by mutableStateOf<Int?>(null)
    /** The palette layer whose colour is open for editing; a tap on the canvas picks it. */
    var editingLayer: Int?
        get() = _editingLayer
        set(value) {
            if (_editingLayer != value) {
                _editingLayer = value
                paletteDraft = null
            }
        }
    /** Live uncommitted palette/can colour draft `(sheetIndex, argbColor)` previewed on the combined canvas. */
    var paletteDraft: Pair<Int, Int>? by mutableStateOf(null)
    /** View-only hidden sheets omitted from the combined studio preview without affecting exports. */
    var hiddenSheets: Set<Int> by mutableStateOf(emptySet())
    /** Display-only source-aligned diagnostic overlays. */
    var cutOverlay by mutableStateOf(false)
    /** Null inspects points; true opens cuts; false retains stock. */
    var cutBrushOpen: Boolean? by mutableStateOf(null)
    var cutRadius by mutableStateOf(3f)
    var removedOverlay by mutableStateOf(false)
    var riskOverlay by mutableStateOf(false)
    var protectOverlay by mutableStateOf(false)
    /** Additional aligned, read-only diagnostics. Each has its own visibility and opacity. */
    var cropOverlay by mutableStateOf(false)
    var depthOverlay by mutableStateOf(false)
    var lightOverlay by mutableStateOf(false)
    var bridgeOverlay by mutableStateOf(false)
    var gradientOverlay by mutableStateOf(false)
    var differenceOverlay by mutableStateOf(false)
    var overlayOpacity by mutableStateOf(.7f)
    var protectOpacity by mutableStateOf(.7f)
    var removedOpacity by mutableStateOf(.7f)
    var riskOpacity by mutableStateOf(.7f)
    var cropOpacity by mutableStateOf(.7f)
    var depthOpacity by mutableStateOf(.7f)
    var lightOpacity by mutableStateOf(.7f)
    var bridgeOpacity by mutableStateOf(.7f)
    var gradientOpacity by mutableStateOf(.7f)
    var differenceOpacity by mutableStateOf(.7f)
    /** Last tapped point in source coordinates for the region context inspector. */
    var inspectedPoint: Pair<Int, Int>? by mutableStateOf(null)
    var advanced: Set<StudioTool> by mutableStateOf(emptySet())
    /** Last risk check, retained only with the identity of the geometry it inspected. */
    var inspection: Pair<InspectionRequest, Result<CutInspection>>? by mutableStateOf(null)
    /** All-sheet work is opt-in so a high actual count does no work until the artist asks. */
    var assessAllSheets: Boolean by mutableStateOf(false)
    var aggregateInspection: Pair<AggregateInspectionRequest, Result<AggregateRiskSummary>>? by mutableStateOf(null)

    fun setPaletteDraft(sheet: Int, color: Int?) {
        if (color == null) {
            if (paletteDraft?.first == sheet) paletteDraft = null
        } else {
            paletteDraft = sheet to color
        }
    }

    /** Restore the complete committed artwork without changing the selected tool. */
    fun showCompleteArtwork() {
        hiddenSheets = emptySet()
        paletteDraft = null
        selectView(WorkspaceView.PREVIEW)
    }

    fun toggleSheetVisibility(sheet: Int) {
        hiddenSheets = if (sheet in hiddenSheets) hiddenSheets - sheet else hiddenSheets + sheet
    }

    /** View-only overlays never survive a new or restored picture; none of them is artwork. */
    fun resetDiagnosticOverlays() {
        cutOverlay = false; protectOverlay = false; cropOverlay = false; depthOverlay = false
        lightOverlay = false; bridgeOverlay = false; gradientOverlay = false; differenceOverlay = false
    }

    /** Nothing is assessed while an authored change is pending; a stale heatmap is not a safety result. */
    fun inspectionRequest(state: StencilState): InspectionRequest? {
        if ((view != WorkspaceView.CUT_RISKS && !(compareCombined && comparisonView == WorkspaceView.CUT_RISKS) && !riskOverlay) || state.busy || pendingArtDrafts(state)) return null
        val stencil = state.separation ?: return null
        val sheet = state.shownSheet?.takeIf { it in stencil.sheets.indices } ?: return null
        return InspectionRequest(stencil, sheet, printWidthMm, safeBridgeWidthMm)
    }

    /** Both canvas and legend reject results calculated for any other cut plan. */
    fun currentInspection(request: InspectionRequest?): Result<CutInspection>? =
        inspection?.takeIf { request != null && it.first == request }?.second

    /** The selected sheet is always prioritized; the all-sheet summary is computed only on request. */
    fun aggregateInspectionRequest(state: StencilState): AggregateInspectionRequest? {
        if (!assessAllSheets || state.busy || pendingArtDrafts(state)) return null
        val stencil = state.separation ?: return null
        return AggregateInspectionRequest(stencil, printWidthMm, safeBridgeWidthMm)
    }

    /** Both the summary text and its cache reject results from another cut plan or scale. */
    fun currentAggregateInspection(request: AggregateInspectionRequest?): Result<AggregateRiskSummary>? =
        aggregateInspection?.takeIf { request != null && it.first == request }?.second

    /** A lazy, revision-keyed phrase for the region inspector; unassessed is not the same as safe. */
    fun riskLabel(state: StencilState): String? {
        val request = inspectionRequest(state) ?: return null
        val result = currentInspection(request) ?: return "Not assessed for these cuts and dimensions"
        val c = result.getOrNull() ?: return "Assessment failed"
        return buildString {
            append("Loose islands ${c.islands}, fine openings ${c.fineCuts}, narrow stock ${c.narrowStockPixels} px")
            if (c.weakIslands > 0) append(", weakly held islands ${c.weakIslands}")
        }
    }

    /** True from the first draft change, before the debounce commits it to the evaluator. */
    fun pendingArtDrafts(state: StencilState): Boolean = state.source != null && (
        (state.removeBackground && maskDraft != state.maskStrokes) ||
            paletteDraft != null ||
            protectDraft != state.protectStrokes ||
            (state.inferredDepth != null && depthDraft != state.depthEdits)
        )

    /** Set both the persisted UI scale and the evaluator input in the same edit. */
    fun setPrintWidth(state: StencilState, width: Float) {
        if (!width.isFinite() || width <= 0f) return
        printWidthMm = width
        state.updatePrintWidth(width.toDouble())
    }

    /**
     * A top-bar swatch was tapped: its layer is opened where the result can be seen, which is the Colour tool.
     * A can's layer has no colour to edit, so it is shown instead.
     */
    fun openLayer(state: StencilState, layer: Int?) {
        editingLayer = layer
        if (layer == null) return
        openTool(StudioTool.COLOUR)
        if (state.snapped) state.show(layer)
    }

    /** Changing tools never changes the selected picture, layer, comparison or zoom. */
    fun openTool(next: StudioTool) {
        step = next.step
        paletteDraft = null
    }

    /** An explicit view choice, independent of the active tool and its drafts. */
    fun selectView(next: WorkspaceView, originalFraction: Float = 0f) {
        view = next
        wipe = originalFraction.coerceIn(0f, 1f)
        compareCombined = false
        comparisonView = WorkspaceView.PREVIEW
        wipeComparison = false
    }

    fun newImage(image: RgbaImage) {
        step = StudioTool.SUBJECT.step; selectView(WorkspaceView.PREVIEW)
        maskDraft = emptyList(); depthDraft = DepthEdits(); protectDraft = emptyList(); protecting = false; protectErase = false
        depthEditing = false; cropping = false; editingLayer = null; paletteDraft = null
        hiddenSheets = emptySet(); inspectedPoint = null
        cutBrushOpen = null; removedOverlay = false; riskOverlay = false
        resetDiagnosticOverlays()
        protectRadius = protectBrushFor(image)
        maskRadius = (maxOf(image.width, image.height) / 80f).coerceAtLeast(1f)
        depthRadius = (maxOf(image.width, image.height) / 40f).coerceAtLeast(1f)
        maskRestore = false; maskOverlay = true; maskRegion = true; depthMode = DepthBrush.RAISE
        yaw = 35f; pitch = 20f; orbitView = ViewTransform.Identity
        exportOpen = false; exportOneSheet = false; exportInvalidDrafts = emptySet()
        inspection = null; aggregateInspection = null; assessAllSheets = false
    }

    fun checkpoint(): StudioUiSnapshot = StudioUiSnapshot(
        step = step, view = view, maskDraft = maskDraft, depthDraft = depthDraft,
        maskRestore = maskRestore, maskOverlay = maskOverlay, maskRadius = maskRadius, maskRegion = maskRegion,
        depthMode = depthMode, depthRadius = depthRadius, depthStrength = depthStrength, depthHardness = depthHardness,
        depthTarget = depthTarget, yaw = yaw, pitch = pitch, printWidthMm = printWidthMm, safeBridgeWidthMm = safeBridgeWidthMm,
        cutterFormat = cutterFormat, cutterFitChoice = cutterFitChoice, cutterCustomWidthMm = cutterCustomWidthMm,
        cutterCustomHeightMm = cutterCustomHeightMm, cutterRollWidthMm = cutterRollWidthMm, cutterEdgeMm = cutterEdgeMm,
        cutterOverlapMm = cutterOverlapMm, cutterCutLines = cutterCutLines, gcodeLaser = gcodeLaser, gcodeFeed = gcodeFeed,
        gcodeTravel = gcodeTravel, gcodePower = gcodePower, gcodePasses = gcodePasses, gcodeSafeZ = gcodeSafeZ,
        gcodeCutZ = gcodeCutZ, paper = print.paper, customWidthMm = print.customWidthMm, customHeightMm = print.customHeightMm,
        landscape = print.landscape, mountMode = print.mountMode, boardWidthIn = print.boardWidthIn,
        boardHeightIn = print.boardHeightIn, borderIn = print.borderIn,
    )

    /** A brush that suits [image]. The protect brush's size is not saved, so it is set for a restored picture too. */
    private fun protectBrushFor(image: RgbaImage): Float = (maxOf(image.width, image.height) / 60f).coerceAtLeast(1f)

    fun restore(saved: StudioUiSnapshot, image: RgbaImage? = null) {
        if (image != null) protectRadius = protectBrushFor(image)
        // Older saves name one of ten stages; each maps onto the tool that now holds its controls.
        step = StudioTool.ofStep(saved.step).step
        selectView(saved.view)
        orbitView = ViewTransform.Identity
        depthEditing = tool == StudioTool.LIGHT && saved.view in DEPTH_VIEWS
        protecting = false; cropping = false; editingLayer = null; paletteDraft = null
        hiddenSheets = emptySet(); inspectedPoint = null
        cutBrushOpen = null; removedOverlay = false; riskOverlay = false
        resetDiagnosticOverlays()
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
        exportOpen = false
        inspection = null
        aggregateInspection = null
        assessAllSheets = false
    }
}

/**
 * Source-space readout of a point across source, prepared image, depth and covering stencil sheets.
 * [provenance] describes how the covering sheets were consolidated; [assignedSheet] is the exact
 * sheet named by a local paint anchor whose region covers this point; [riskLabel] is deliberately
 * nullable so an unassessed or failed check is never presented as "safe".
 */
internal data class PointInspection(
    val x: Int,
    val y: Int,
    val sourceColor: Int?,
    val preparedColor: Int?,
    val depthPercent: Int?,
    val insideCrop: Boolean,
    val coveringSheets: List<Int>,
    val visibleSheet: Int?,
    val provenance: ConsolidationProvenance? = null,
    val assignedSheet: Int? = null,
    val riskLabel: String? = null,
)

/** Maps source ([x], [y]) into the framed separation and reads covering sheets in paint order. */
internal fun inspectPoint(state: StencilState, x: Int, y: Int, riskLabel: String? = null): PointInspection? {
    val source = state.source ?: return null
    return inspectPoint(
        source = source,
        prepared = state.prepared,
        separation = state.separation,
        frame = state.frame,
        crop = state.crop,
        inferredDepth = state.inferredDepth,
        regionConstraints = state.regionPaintConstraints,
        x = x,
        y = y,
        riskLabel = riskLabel,
    )
}

internal fun inspectPoint(
    source: RgbaImage,
    prepared: RgbaImage?,
    separation: Separation?,
    frame: CropRect?,
    crop: CropRect?,
    inferredDepth: FloatArray?,
    x: Int,
    y: Int,
    regionConstraints: List<RegionPaintConstraint> = emptyList(),
    riskLabel: String? = null,
): PointInspection? {
    if (x !in 0 until source.width || y !in 0 until source.height) return null
    val sourceIndex = y * source.width + x
    val rawSource = source.pixels[sourceIndex]
    val sourceColor = if (rawSource ushr 24 == 0) null else rawSource
    val insideCrop = crop?.contains(x, y) ?: true
    val depthPercent = inferredDepth?.getOrNull(sourceIndex)?.let { (it.coerceIn(0f, 1f) * 100f).roundToInt() }
    val (fx, fy) = CanvasGeometry.sourceToFrame(x, y, frame, source.width, source.height) ?: (-1 to -1)
    val preparedColor = if (prepared != null && fx in 0 until prepared.width && fy in 0 until prepared.height) {
        prepared.pixels[fy * prepared.width + fx].takeIf { it ushr 24 != 0 }
    } else null
    val coveringSheets: List<Int>
    val visibleSheet: Int?
    val provenance: ConsolidationProvenance?
    val assignedSheet: Int?
    if (separation != null && fx in 0 until separation.width && fy in 0 until separation.height) {
        val framedIndex = fy * separation.width + fx
        coveringSheets = separation.sheets.indices.filter { s -> separation.covers(s, framedIndex) }
        visibleSheet = separation.index[framedIndex].takeIf { it in separation.sheets.indices }
        provenance = separation.provenance
        // A missing or ambiguous paint identity is a conflict, never a guess: leave it unassigned.
        assignedSheet = if (regionConstraints.isEmpty()) null else runCatching {
            separation.regionPaintTargets(source, frame, regionConstraints)[framedIndex]
        }.getOrNull()?.takeIf { it in separation.sheets.indices }
    } else {
        coveringSheets = emptyList()
        visibleSheet = null
        provenance = null
        assignedSheet = null
    }
    return PointInspection(
        x = x,
        y = y,
        sourceColor = sourceColor,
        preparedColor = preparedColor,
        depthPercent = depthPercent,
        insideCrop = insideCrop,
        coveringSheets = coveringSheets,
        visibleSheet = visibleSheet,
        provenance = provenance,
        assignedSheet = assignedSheet,
        riskLabel = riskLabel,
    )
}

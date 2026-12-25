package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.CropRect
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
import androidx.compose.ui.graphics.Brush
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
import com.hereliesaz.stencilartist.core.ConsolidationQuality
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
import com.hereliesaz.stencilartist.core.PaletteColor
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
import kotlinx.coroutines.ensureActive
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

/** Which pictures the Light tool can show; the first is its default. */
internal fun lightViews(state: StencilState): List<WorkspaceView> = lightViews(state.lighting, state.flatLighting)

internal fun lightViews(light: LightingParams, flat: LightingParams): List<WorkspaceView> = buildList {
    add(WorkspaceView.PREPARED)
    if (light.enabled || flat.enabled) {
        add(WorkspaceView.DEPTH); add(WorkspaceView.FALSE_COLOUR); add(WorkspaceView.SHADED)
    }
    if (light.enabled) { add(WorkspaceView.ORBIT); add(WorkspaceView.OCCLUSION) }
}

/** The three ways the picture is lit. Depth relight and 3D scene are each one tap from the Light tool. */
internal enum class LightMode(val label: String) {
    ORIGINAL("Original"), DEPTH_RELIGHT("Depth relight"), SCENE_3D("3D scene");

    companion object {
        fun of(light: LightingParams, flat: LightingParams): LightMode = when {
            light.enabled -> SCENE_3D
            flat.enabled -> DEPTH_RELIGHT
            else -> ORIGINAL
        }
    }
}

/** The active tool's controls, and nothing else. Rare controls fold under Advanced. */
@Composable
internal fun ToolTray(state: StencilState, ui: StudioUi, modifier: Modifier) {
    val scroll = rememberScrollState()
    LaunchedEffect(ui.tool) { scroll.scrollTo(0) }
    Column(
        modifier.verticalScroll(scroll).padding(Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.l),
    ) {
        if (state.source == null) return@Column
        when (ui.tool) {
            StudioTool.SUBJECT -> SubjectTray(state, ui)
            StudioTool.COLOUR -> ColourTray(state, ui)
            StudioTool.LIGHT -> LightTray(state, ui)
            StudioTool.EDGES -> EdgesTray(state, ui)
            StudioTool.CHECK -> CheckTray(state, ui)
        }
    }
}

@Composable
private fun SubjectTray(state: StencilState, ui: StudioUi) = with(ui) {
    ToggleRow("Cut out subject", state.removeBackground) { state.removeBackground(it) }
    ChipRow { Choice("Subject mask", view == WorkspaceView.MASKING) { selectView(WorkspaceView.MASKING) } }
    val source = state.source
    if (state.removeBackground && source != null && !cropping) {
        if (state.automaticMask == null) Hint("Finding the subject…")
        else {
            Label("Brush")
            ChipRow {
                val current = MaskBrush.of(maskRestore, maskRegion)
                for (brush in MaskBrush.entries) Choice(brush.label, current == brush) {
                    maskRestore = brush.restore; maskRegion = brush.region
                }
            }
            if (!maskRegion) ScrubField("Brush size", maskRadius.roundToInt().toString() + " px", maskRadius,
                1f..maxOf(2f, maxOf(source.width, source.height) / 5f)) { maskRadius = it }
            Hint(if (maskRegion) "Tap an area of the picture." else "Paint on the picture.")
            ToggleRow("Show removed in red", maskOverlay) { maskOverlay = it }
            SecondaryAction(onClick = { maskDraft = emptyList() }, enabled = maskDraft.isNotEmpty() && !state.busy,
                modifier = Modifier.touchTarget()) { Text("Reset mask") }
        }
    }
    Section("Crop") {
        ToggleRow("Draw crop box", cropping) { cropping = it }
        Hint(if (cropping) "Drag on the picture to draw the box. Everything outside it is removed."
            else "Empty space is never printed: the stencil is trimmed to the subject, inside any box.")
        // The box without a pointer: each edge as a number that can be typed or stepped.
        if (cropping && source != null) {
            val box = state.crop ?: CropRect(0, 0, source.width, source.height)
            for ((edge, name, value) in listOf(
                Triple(CropEdge.LEFT, "Left edge", box.x0), Triple(CropEdge.TOP, "Top edge", box.y0),
                Triple(CropEdge.RIGHT, "Right edge", box.x1), Triple(CropEdge.BOTTOM, "Bottom edge", box.y1),
            )) {
                val limit = if (edge == CropEdge.LEFT || edge == CropEdge.RIGHT) source.width else source.height
                ScrubField(name, "$value px", value.toFloat(), 0f..limit.toFloat()) {
                    state.updateCrop(cropWithEdge(state.crop, source.width, source.height, edge, it.roundToInt()))
                }
            }
        }
        SecondaryAction(onClick = { state.updateCrop(null) }, enabled = state.crop != null && !state.busy,
            modifier = Modifier.touchTarget()) { Text("Reset crop") }
    }
    Advanced(StudioTool.SUBJECT in advanced, { advanced = if (it) advanced + StudioTool.SUBJECT else advanced - StudioTool.SUBJECT }) {
        if (state.removeBackground) ToggleRow("Use depth to find edges", state.depthAssistedBackground) { state.depthAssistedBackground(it) }
        else Hint("Nothing more here while the whole frame is kept.")
    }
}

@Composable
private fun ColourTray(state: StencilState, ui: StudioUi) = with(ui) {
    val tone = state.toneParams
    val colour = state.colorParams
    Section("Looks") {
        val current = Look.matching(state.lookSettings)
        ChipRow { for (look in Look.entries) Choice(look.label, current == look) { editingLayer = null; state.applyLook(look) } }
    }
    Section("Layers") {
        ChipRow {
            Choice("By colour", state.mode == SeparationMode.COLOUR) { editingLayer = null; state.selectMode(SeparationMode.COLOUR) }
            Choice("By tone", state.mode == SeparationMode.TONE) { editingLayer = null; state.selectMode(SeparationMode.TONE) }
        }
        if (!state.snapped) Stepper(state.sheetCount, 1..state.maxSheets, "layers") { editingLayer = null; state.setSheetCount(it) }
    }
    PaintSection(state, editingLayer, { editingLayer = it }, ui::setPaletteDraft)
    Advanced(StudioTool.COLOUR in advanced, { advanced = if (it) advanced + StudioTool.COLOUR else advanced - StudioTool.COLOUR }) {
        if (state.mode == SeparationMode.TONE) Section("First coat") {
            ChipRow {
                for ((base, name) in listOf(Base.AUTO to "Auto", Base.DARK to "Dark", Base.LIGHT to "Light")) {
                    Choice(name, tone.base == base) { state.update(tone.copy(base = base)) }
                }
            }
        } else Section("Paint order") {
            ChipRow {
                for ((order, name) in listOf(
                    ColorOrder.AUTO to "Auto", ColorOrder.LIGHT_TO_DARK to "Light to dark",
                    ColorOrder.DARK_TO_LIGHT to "Dark to light", ColorOrder.LARGEST_FIRST to "Largest first",
                )) Choice(name, colour.order == order && !colour.keepColorOrder) {
                    state.update(colour.copy(order = order, keepColorOrder = false))
                }
            }
            if (colour.keepColorOrder) Hint("Sprayed in your own order. Choose one above to sort again.")
        }
    }
}

@Composable
private fun LightTray(state: StencilState, ui: StudioUi) = with(ui) {
    val light = state.lighting
    val flat = state.flatLighting
    val mode = LightMode.of(light, flat)
    ChipRow {
        // Depth is part of the picture's light, not a place to go: the 3D scene and the depth views live under Advanced.
        for (option in LightMode.entries.filter { it != LightMode.SCENE_3D || StudioTool.LIGHT in advanced || mode == it }) Choice(option.label, mode == option) {
            when (option) {
                LightMode.ORIGINAL -> {
                    depthEditing = false // There is no depth to paint without a light to use it.
                    if (flat.enabled) state.updateFlatLighting(flat.copy(enabled = false))
                    if (light.enabled) state.updateLighting(light.copy(enabled = false))
                }
                LightMode.DEPTH_RELIGHT -> {
                    if (light.enabled) state.updateLighting(light.copy(enabled = false))
                    state.updateFlatLighting(flat.copy(enabled = true))
                }
                LightMode.SCENE_3D -> {
                    if (flat.enabled) state.updateFlatLighting(flat.copy(enabled = false))
                    state.updateLighting(light.copy(enabled = true))
                }
            }
        }
    }
    if (flat.enabled || light.enabled) {
        ChipRow { Choice("Aim light", !depthEditing && !protecting) { depthEditing = false; protecting = false } }
    }
    if (flat.enabled) {
        // What the light does, in the order a person reaches for it: how strong, how deep, how fine, how wide a beam.
        Section("Light") {
            Hint("Drag on the picture to aim the light.")
            ScrubField("Intensity", oneDecimal(flat.intensity), flat.intensity, 0f..2f) {
                lightPoke++; state.updateFlatLighting(flat.copy(intensity = it))
            }
            ScrubField("Depth range", oneDecimal(flat.depthRange), flat.depthRange, 0f..3f) {
                lightPoke++; state.updateFlatLighting(flat.withDepthRange(it))
            }
            ScrubField("Detail", (flat.detail * 100).roundToInt().toString() + "%", flat.detail, 0f..1f) {
                state.updateFlatLighting(flat.copy(detail = it))
            }
        }
        Section("Beam") {
            BeamPad(flat.beamWidth, flat.beamHeight, { width, height ->
                lightPoke++; state.updateFlatLighting(flat.copy(beamWidth = width, beamHeight = height))
            })
            // The pad without a pointer.
            ScrubField("Beam width", (flat.beamWidth * 100).roundToInt().toString() + "%", flat.beamWidth,
                LightingParams.BEAM_MIN..LightingParams.BEAM_OPEN) {
                lightPoke++; state.updateFlatLighting(flat.copy(beamWidth = it))
            }
            ScrubField("Beam height", (flat.beamHeight * 100).roundToInt().toString() + "%", flat.beamHeight,
                LightingParams.BEAM_MIN..LightingParams.BEAM_OPEN) {
                lightPoke++; state.updateFlatLighting(flat.copy(beamHeight = it))
            }
            Hint(if (flat.beamed) "Drag the corner. Across and down are set apart." else "Drag inside the pad to narrow the beam. Across and down are set apart.")
        }
    }
    if (light.enabled) {
        Hint("3D relief is on. Drag on the picture to move its main light.")
        ScrubField("Detail", (light.detail * 100).roundToInt().toString() + "%", light.detail, 0f..1f) {
            state.updateLighting(light.copy(detail = it))
        }
    }
    val image = state.source
    if (image != null) Group("Protect detail", startOpen = protecting) {
        ToggleRow("Paint protected areas", protecting) {
            protecting = it
            if (it) depthEditing = false
        }
        if (protecting) {
            ChipRow {
                Choice("Protect", !protectErase) { protectErase = false }
                Choice("Unprotect", protectErase) { protectErase = true }
            }
            ScrubField("Brush size", protectRadius.roundToInt().toString() + " px", protectRadius,
                1f..maxOf(2f, maxOf(image.width, image.height) / 5f)) { protectRadius = it }
        }
        Hint(if (protecting) "Paint over a face or lettering. Marked areas are washed on the picture."
            else "Protected areas keep their detail: no smoothing in the lighting or the layers, and no bridges cut through them.")
        SecondaryAction(onClick = { protectDraft = emptyList() }, enabled = protectDraft.isNotEmpty() && !state.busy,
            modifier = Modifier.touchTarget()) { Text("Clear protected areas") }
    }
    Group("Adjust image") { ImageAdjustmentEditor(state.sourceAdjustments, state::updateSourceAdjustments) }
    if (flat.enabled) Group("Fine tuning") {
        ScrubField("Ambient", oneDecimal(flat.ambient), flat.ambient, 0f..1f) { state.updateFlatLighting(flat.copy(ambient = it)) }
        ScrubField("Light azimuth", flat.azimuth.roundToInt().toString() + "°", flat.azimuth, -180f..180f) {
            lightPoke++; state.updateFlatLighting(flat.copy(azimuth = it))
        }
        ScrubField("Light elevation", flat.elevation.roundToInt().toString() + "°", flat.elevation, 0f..90f) {
            lightPoke++; state.updateFlatLighting(flat.copy(elevation = it))
        }
        ScrubField("Matte mix", (flat.flatMatteMix * 100).roundToInt().toString() + "%", flat.flatMatteMix, 0f..1f) {
            state.updateFlatLighting(flat.copy(flatMatteMix = it))
        }
        Hint("Matte mix swaps image colour for white so the new light shows in dark areas.")
        ToggleRow("Reverse depth", flat.reverseDepth) { state.updateFlatLighting(flat.copy(reverseDepth = it)) }
    }
    if (light.enabled || flat.enabled) Group("Depth editor") { DepthControls(state, ui) }

    Advanced(StudioTool.LIGHT in advanced, { advanced = if (it) advanced + StudioTool.LIGHT else advanced - StudioTool.LIGHT }) {
        val views = lightViews(state)
        Section("Show") {
            ChipRow {
                for (option in views) {
                    val name = when (option) {
                        WorkspaceView.PREPARED -> "Image"
                        WorkspaceView.DEPTH -> "Depth map"
                        else -> option.label
                    }
                    Choice(name, view == option) { selectView(option) }
                }
            }
        }
        if (light.enabled) Section("3D scene") { ReliefControls(state, ui) }
        if (flat.enabled || (light.enabled && light.useSourceTexture)) OriginalLightControls(state)
        Section("After lighting") { ImageAdjustmentEditor(state.preparedAdjustments, state::updatePreparedAdjustments) }
    }
}

@Composable
private fun ReliefControls(state: StencilState, ui: StudioUi) = with(ui) {
    val light = state.lighting
    Label("Surface")
    ChipRow {
        Choice("Image colours", light.useSourceTexture) { state.updateLighting(light.copy(useSourceTexture = true)) }
        Choice("Solid colour", !light.useSourceTexture) {
            state.updateLighting(light.copy(useSourceTexture = false, surfaceColor = state.baseColour))
        }
    }
    if (!light.useSourceTexture) SceneRgbEditor("Surface colour", light.surfaceColor) { state.updateLighting(light.copy(surfaceColor = it)) }
    ToggleRow("Receive shadows on backdrop", light.receiverEnabled) { state.updateLighting(light.copy(receiverEnabled = it)) }
    if (light.receiverEnabled) {
        Hint("The backdrop fills the frame and is cut as part of the stencil.")
        SceneRgbEditor("Backdrop colour", light.receiverColor) { state.updateLighting(light.copy(receiverColor = it)) }
        ScrubField("Backdrop gap", (light.receiverGap * 100).roundToInt().toString() + "% of image edge",
            light.receiverGap, .01f.. .2f) { state.updateLighting(light.copy(receiverGap = it)) }
    }
    SceneLightsEditor(light, state::updateLighting)
    ScrubField("Ambient light", formatLightValue(light.ambient), light.ambient, 0f..2f) { state.updateLighting(light.copy(ambient = it)) }
    ScrubField("Depth strength", formatLightValue(light.depthStrength), light.depthStrength, 0f..10f) {
        state.updateLighting(light.copy(depthStrength = it))
    }
    ScrubField("Depth range", oneDecimal(light.depthRange), light.depthRange, 0f..3f) {
        state.updateLighting(light.withDepthRange(it))
    }
    ToggleRow("Reverse depth", light.reverseDepth) { state.updateLighting(light.copy(reverseDepth = it)) }
    ToggleRow("Cast shadows", light.castShadows) { state.updateLighting(light.copy(castShadows = it)) }
    val shown = view
    if (state.reliefScene != null && (shown == WorkspaceView.ORBIT || shown == WorkspaceView.OCCLUSION)) {
        ScrubField("Orbit yaw", yaw.roundToInt().toString() + "°", yaw, -180f..180f) { yaw = it }
        ScrubField("Orbit pitch", pitch.roundToInt().toString() + "°", pitch, -80f..80f) { pitch = it }
        Hint("Orbit and occlusion are for checking only. The stencil uses the front view.")
    }
}

@Composable
private fun OriginalLightControls(state: StencilState) = Section("Original light") {
    val original = state.originalLightCompensation
    Hint("Reduces shading from the light in the photo. Cast shadows and blown highlights stay.")
    ScrubField("Reduce original light", (original.amount * 100).roundToInt().toString() + "%", original.amount, 0f..1f) {
        state.updateOriginalLightCompensation(original.copy(amount = it))
    }
    if (original.amount > 0f) {
        ScrubField("Original azimuth", original.azimuth.roundToInt().toString() + "°", original.azimuth, -180f..180f) {
            state.updateOriginalLightCompensation(original.copy(azimuth = it))
        }
        ScrubField("Original elevation", original.elevation.roundToInt().toString() + "°", original.elevation, 0f..90f) {
            state.updateOriginalLightCompensation(original.copy(elevation = it))
        }
        ScrubField("Original ambient", oneDecimal(original.ambient), original.ambient, .15f..1f) {
            state.updateOriginalLightCompensation(original.copy(ambient = it))
        }
        ScrubField("Original depth strength", oneDecimal(original.depthStrength), original.depthStrength, 0f..10f) {
            state.updateOriginalLightCompensation(original.copy(depthStrength = it))
        }
        ToggleRow("Reverse original depth", original.reverseDepth) {
            state.updateOriginalLightCompensation(original.copy(reverseDepth = it))
        }
    }
}

/** Depth editing. Edits apply as they are made (and undo like any other edit); the depth views paint height. */
@Composable
private fun DepthControls(state: StencilState, ui: StudioUi) = with(ui) {
    val subject = state.depthSubject
    if (subject == null || state.inferredDepth == null) {
        SecondaryAction(onClick = { state.requestDepth() }, enabled = !state.busy,
            modifier = Modifier.touchTarget()) { Text("Load depth") }
        if (state.busy) Hint("Available when the update finishes.")
        return@with
    }
    val draft = depthDraft
    val onEdit: (DepthEdits) -> Unit = { depthDraft = it }
    ToggleRow("Paint depth", depthEditing) { depthEditing = it; if (it) protecting = false }
    Hint("Paint height on any frontal view. The combined stencil remains available.")
    ChipRow {
        for (brush in DepthBrush.entries) Choice(brush.name.lowercase().replaceFirstChar { it.uppercase() }, depthMode == brush) {
            depthMode = brush; depthEditing = true; protecting = false
        }
    }
    ScrubField("Brush size", depthRadius.roundToInt().toString() + " px", depthRadius,
        1f..maxOf(2f, maxOf(subject.width, subject.height) / 5f)) { depthRadius = it }
    ScrubField("Brush strength", (depthStrength * 100).roundToInt().toString() + "%", depthStrength, 0f..1f) { depthStrength = it }
    ScrubField("Brush hardness", (depthHardness * 100).roundToInt().toString() + "%", depthHardness, 0f..1f) { depthHardness = it }
    if (depthMode == DepthBrush.SET) ScrubField("Paint height", (depthTarget * 100).roundToInt().toString() + "%", depthTarget, 0f..1f) { depthTarget = it }
    if (depthMode == DepthBrush.FLATTEN) Hint("Flatten pulls the painted area towards its average height.")
    Label("Whole depth map")
    ScrubField("Smoothing passes", draft.smoothingPasses.toString(), draft.smoothingPasses.toFloat(), 0f..4f) {
        onEdit(draft.copy(smoothingPasses = it.roundToInt()))
    }
    if (draft.smoothingPasses > 0) ScrubField("Smoothing edge tolerance", (draft.edgeThreshold * 100).roundToInt().toString() + "%", draft.edgeThreshold, .01f..1f) {
        onEdit(draft.copy(edgeThreshold = it))
    }
    ScrubField("Flatten amount", (draft.flatten * 100).roundToInt().toString() + "%", draft.flatten, 0f..1f) { onEdit(draft.copy(flatten = it)) }
    if (draft.flatten > 0f) ScrubField("Flatten height", (draft.flattenTarget * 100).roundToInt().toString() + "%", draft.flattenTarget, 0f..1f) {
        onEdit(draft.copy(flattenTarget = it))
    }
    ScrubField("Far clamp", (draft.low * 100).roundToInt().toString() + "%", draft.low, 0f.. .99f) {
        onEdit(draft.copy(low = it.coerceAtMost(draft.high - .01f)))
    }
    ScrubField("Near clamp", (draft.high * 100).roundToInt().toString() + "%", draft.high, .01f..1f) {
        onEdit(draft.copy(high = it.coerceAtLeast(draft.low + .01f)))
    }
    ScrubField("Depth gamma", oneDecimal(draft.gamma), draft.gamma, .25f..4f) { onEdit(draft.copy(gamma = it)) }
    SecondaryAction(onClick = { onEdit(DepthEdits()) }, enabled = draft != DepthEdits(), modifier = Modifier.touchTarget()) {
        Text("Reset depth")
    }
}

@Composable
private fun EdgesTray(state: StencilState, ui: StudioUi) = with(ui) {
    val tone = state.toneParams
    Section("Openings") {
        ChipRow {
            Choice("Solid shapes", !state.strokeBased) { state.useStrokeBased(false) }
            Choice("Brush marks", state.strokeBased) { state.useStrokeBased(true) }
        }
        if (state.strokeBased && state.supportsNeuralStrokes) {
            val importModel = rememberNeuralModelImporter({ state.reloadStrokeModel() }, state::fail)
            ChipRow { for (engine in StrokeEngine.entries) Choice(engine.label, state.strokeEngine == engine) { state.selectStrokeEngine(engine) } }
            val parts = when (state.strokeEngine) {
                StrokeEngine.TRANSFORMER -> listOf(NeuralModelPart.PAINT_TRANSFORMER)
                StrokeEngine.COMPOSITIONAL -> listOf(NeuralModelPart.COMPOSITIONAL_REGION, NeuralModelPart.COMPOSITIONAL_PAINTER)
                StrokeEngine.PROCEDURAL -> emptyList()
            }
            if (parts.isNotEmpty()) Hint("This engine needs a model file. None is included: import it below first.")
            for (part in parts) SecondaryAction(onClick = { importModel(part) }) { Text("Import ${part.fileName}") }
        }
        if (state.strokeBased && state.strokeEngine == StrokeEngine.PROCEDURAL) {
            ScrubField("Brush size", "${state.strokeWidthPixels} px", state.strokeWidthPixels.toFloat(),
                StrokeStyler.MIN_BRUSH_WIDTH_PIXELS.toFloat()..StrokeStyler.MAX_BRUSH_WIDTH_PIXELS.toFloat(),
            ) { state.chooseStrokeWidth(it.roundToInt()) }
            Hint("Areas narrower than the brush stay solid.")
        }
    }
    Advanced(StudioTool.EDGES in advanced, { advanced = if (it) advanced + StudioTool.EDGES else advanced - StudioTool.EDGES }) {
        // Smoothing is a median filter and must be odd: the field shows and takes the real kernel size, in steps of two.
        ScrubField("Smoothing", "${state.smoothing} px", state.smoothing.toFloat(), 1f..31f, step = 2f) {
            state.setSmoothing(it.roundToInt().let { n -> if (n % 2 == 0) n + 1 else n })
        }
        ScrubField("Gap closing", "${state.closing} px", state.closing.toFloat(), 1f..25f) { state.setClosing(it.roundToInt()) }
        if (state.mode == SeparationMode.TONE) {
            ScrubField("Tonal bias", "${tone.bias}", tone.bias.toFloat(), -100f..100f) {
                state.update(tone.copy(bias = it.roundToInt()))
            }
        }
    }
}

@Composable
private fun CheckTray(state: StencilState, ui: StudioUi) = with(ui) {
    val stencil = state.separation
    val shown = view
    ChipRow {
        Choice("Sheets", shown == WorkspaceView.LAYERS) { selectView(WorkspaceView.LAYERS) }
        Choice("Cut risks", shown == WorkspaceView.CUT_RISKS) {
            selectView(WorkspaceView.CUT_RISKS)
            if (state.shownSheet == null && stencil != null) state.show(0)
        }
    }
    if (state.manualCuts.isNotEmpty()) {
        Hint("${state.manualCuts.size} manual cut strokes")
        SecondaryAction(onClick = state::removeLastManualCut) { Text("Remove last manual cut") }
        SecondaryAction(onClick = state::clearManualCuts) { Text("Clear manual cuts") }
    }
    if (stencil == null) {
        RegionInspectorSection(state, ui)
        Hint(state.failure ?: if (state.busy) "Making the stencil…" else "No completed stencil yet.")
        return@with
    }
    stencil.provenance?.let { p ->
        Hint(
            "Consolidated ${p.virtualLayers} fine paint group${if (p.virtualLayers == 1) "" else "s"} " +
                "(${p.spatialRegions} region${if (p.spatialRegions == 1) "" else "s"}) " +
                "into ${p.achievedSheets} of ${p.requestedSheets} requested sheet${if (p.requestedSheets == 1) "" else "s"}.",
        )
    }
    // Read-only appearance measurements are keyed to the exact committed target and cuts.
    val target = state.prepared
    val quality by key(target, stencil) {
        produceState<com.hereliesaz.stencilartist.core.QualityStats?>(null) {
            if (target == null || target.width != stencil.width || target.height != stencil.height) return@produceState
            try { value = withContext(Dispatchers.Default) { ConsolidationQuality.reconstructionError(target, stencil) } }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Throwable) { /* A failed diagnostic cannot invalidate the artwork. */ }
        }
    }
    quality?.let { q ->
        fun rounded(v: Double) = (v * 1000.0).toLong() / 1000.0
        val prefix = if (state.busy || ui.pendingArtDrafts(state)) "Last committed appearance vs target" else "Appearance vs target"
        Hint("$prefix: mean Oklab difference ${rounded(q.meanDeltaE)}, " +
            "max ${rounded(q.maxDeltaE)}, ${q.alphaMismatch} alpha mismatches. Estimate, not a safety result.")
    }
    // The global strip supplies sheet selection in all sheet-specific views.
    if (!shown.usesSheet) SheetStrip(stencil.sheets, state.shownSheet, state::show, locked = state.lockedSheets)
    val sheet = state.shownSheet?.takeIf { it in stencil.sheets.indices }
    if (sheet != null) {
        ToggleRow("Show sheet ${sheet + 1} in combined preview", sheet !in hiddenSheets) {
            toggleSheetVisibility(sheet)
        }
        ToggleRow("Lock sheet ${sheet + 1}", sheet in state.lockedSheets) {
            state.toggleSheetLock(sheet)
        }
        if (sheet in state.lockedSheets) Hint("A locked sheet can't be repainted, moved, removed or hand-cut. " +
            "Settings that remake the stencil still reshape it.")
    }
    if (sheet != null && stencil.sheets.size <= 16) Section("Manual cuts") {
        Hint("Draw openings or retained stock on the selected sheet. Retained stock can form a bridge. Inspect the resulting cuts before fabrication.")
        ChipRow {
            Choice("Inspect point", cutBrushOpen == null) { cutBrushOpen = null }
            Choice("Open cut", cutBrushOpen == true) { cutBrushOpen = true; cutOverlay = true }
            Choice("Retain stock", cutBrushOpen == false) { cutBrushOpen = false; cutOverlay = true }
        }
        if (cutBrushOpen != null) ScrubField("Cut brush radius", oneDecimal(cutRadius) + " px",
            cutRadius, .5f..maxOf(3f, (state.source?.width ?: 180) / 6f)) { cutRadius = it }
    }
    if (hiddenSheets.any { it in stencil.sheets.indices }) {
        Hint("Hidden sheets are view-only and remain in all exports.")
        SecondaryAction(onClick = { hiddenSheets = emptySet() }, modifier = Modifier.touchTarget()) {
            Text("Show all sheets")
        }
    }
    if (shown == WorkspaceView.CUT_RISKS) {
        if (state.shownSheet == null) Hint("Choose a sheet to check.")
        ScrubField("Print width", printWidthMm.roundToInt().toString() + " mm", printWidthMm, 50f..1000f) { setPrintWidth(state, it) }
        ScrubField("Inspection minimum bridge width", oneDecimal(safeBridgeWidthMm) + " mm", safeBridgeWidthMm, .5f..5f) { safeBridgeWidthMm = it }
        val checked = currentInspection(inspectionRequest(state))
        if (checked == null && state.shownSheet != null) Hint("Cut risks not yet assessed for these cuts and dimensions.")
        checked?.getOrNull()?.let { CutLegend(it) }
            ?: checked?.exceptionOrNull()?.let { Text("Couldn't check this sheet. ${it.message.orEmpty()}", color = MaterialTheme.colorScheme.error) }
    }
    RegionInspectorSection(state, ui)
    if (state.snapped) PaintListSection(state)
    else Section("Paint colours") { FreePaletteEditor(state, existing = true, onDraftColor = ui::setPaletteDraft) }
}

@Composable
private fun RegionInspectorSection(state: StencilState, ui: StudioUi) = Section("Region inspector") {
    if (state.regionPaintConstraints.isNotEmpty()) {
        Hint("${state.regionPaintConstraints.size} local paint assignments")
        SecondaryAction(onClick = state::removeLastRegionPaintConstraint) { Text("Remove last local paint assignment") }
        SecondaryAction(onClick = state::clearRegionPaintConstraints) { Text("Clear local paint assignments") }
    }
    val point = ui.inspectedPoint
    val info = point?.let { (x, y) -> inspectPoint(state, x, y, ui.riskLabel(state)) }
    if (info == null) {
        Hint("Tap the picture to inspect the sheets covering that point.")
        return@Section
    }
    val sourceHex = info.sourceColor?.let(PaletteColor::hex) ?: "transparent"
    val preparedHex = info.preparedColor?.let(PaletteColor::hex) ?: "transparent"
    val depthNote = info.depthPercent?.let { " · depth $it%" } ?: ""
    val cropNote = if (info.insideCrop) "" else " · outside crop"
    Text(
        "Point (${info.x}, ${info.y})$cropNote",
        style = MaterialTheme.typography.labelMedium,
    )
    Hint("Source $sourceHex · prepared $preparedHex$depthNote")
    info.provenance?.let { p ->
        Hint("Consolidation: ${p.virtualLayers} fine groups → ${p.requestedSheets} requested → ${p.achievedSheets} actual sheets · ${p.protectedPixels} protected pixels")
    }
    // Inspect the immutable source atom even when the selected source pixel has been excluded.
    // Current evaluated atoms have their own identity and can split or merge as features change.
    val raw = state.sourceVirtualEvidence
    val evaluated = state.preparedVirtualEvidence.takeUnless { state.busy || ui.pendingArtDrafts(state) }
    val frame = state.frame
    val rawRegion by key(raw, point) {
        produceState<com.hereliesaz.stencilartist.core.VirtualRegion?>(null) {
            if (raw != null) try {
                value = withContext(Dispatchers.Default) { raw.regionAt(info.x, info.y, checkCancelled = { ensureActive() }) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Throwable) { /* Leave the exact point/paint inspection available. */ }
        }
    }
    val evaluatedRegion by key(evaluated, point, frame) {
        produceState<com.hereliesaz.stencilartist.core.VirtualRegion?>(null) {
            val source = state.source ?: return@produceState
            val (x, y) = CanvasGeometry.sourceToFrame(info.x, info.y, frame, source.width, source.height) ?: return@produceState
            if (evaluated != null) try {
                value = withContext(Dispatchers.Default) { evaluated.regionAt(x, y, checkCancelled = { ensureActive() }) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Throwable) { /* Leave the exact point/paint inspection available. */ }
        }
    }
    rawRegion?.let { region ->
        val w = raw?.width ?: 1
        Hint("Fine source atom (diagnostic) (${region.anchor % w}, ${region.anchor / w}) · paint ${region.paintId} · ${region.pixels} pixels · ${region.neighbourCount} adjacent regions")
        if (region.neighbours.isNotEmpty()) Hint("Shared boundary edges: " + region.neighbours.take(3).joinToString(", ") {
            "(${it.anchor % w}, ${it.anchor / w}): ${it.sharedEdges}"
        } + if (region.neighbourCount > 3) " · more neighbours" else "")
    }
    evaluatedRegion?.let { region ->
        val w = evaluated?.width ?: 1
        val source = state.source
        val anchor = source?.let { CanvasGeometry.frameToSource(region.anchor % w, region.anchor / w, frame, it.width, it.height) }
        if (anchor != null) Hint("Evaluated atom (diagnostic) (${anchor.first}, ${anchor.second}) · paint ${region.paintId} · ${region.pixels} pixels · ${region.neighbourCount} adjacent regions")
    }
    info.assignedSheet?.let { sheet -> Hint("A local paint assignment names sheet ${sheet + 1} for this source region.") }
    info.riskLabel?.let { risk -> Hint("Cut risk: $risk") }
    if (info.sourceColor != null) ChipRow {
        Choice("Protect source region", false) {
            ui.protectDraft = ui.protectDraft + com.hereliesaz.stencilartist.core.MaskStroke(
                listOf(com.hereliesaz.stencilartist.core.MaskPoint(info.x + .5f, info.y + .5f)),
                .5f, restore = true, region = true)
        }
        Choice("Unprotect source region", false) {
            ui.protectDraft = ui.protectDraft + com.hereliesaz.stencilartist.core.MaskStroke(
                listOf(com.hereliesaz.stencilartist.core.MaskPoint(info.x + .5f, info.y + .5f)),
                .5f, restore = false, region = true)
        }
    }
    if (info.coveringSheets.isEmpty()) {
        Hint("Not covered by any sheet (outside cut subject).")
    } else {
        val visible = info.visibleSheet
        val summary = info.coveringSheets.joinToString(", ") { s ->
            if (s == visible) "Sheet ${s + 1} (visible)" else "Sheet ${s + 1} (underpaint)"
        }
        Hint("Covered by: $summary")
        if (state.progressive && !state.snapped && !state.busy) {
            val stencil = state.separation
            if (stencil != null) {
                Hint("Assign this source region to an existing paint. Matching assignments merge paint groups; choosing another paint separates this region. Undo restores the previous assignment.")
                ChipRow {
                    for ((i, paint) in stencil.sheets.withIndex()) {
                        Choice("Assign region to sheet ${i + 1}", false) {
                            state.assignRegionPaint(info.x, info.y, paint.color)
                        }
                    }
                }
            }
        }
        ChipRow {
            for (s in info.coveringSheets) {
                Choice("Inspect sheet ${s + 1}", state.shownSheet == s) { state.show(s) }
            }
        }
    }
}

/** The key to the cut-risk heatmap. These colours are never printed or exported. */
@Composable
private fun CutLegend(inspection: CutInspection) {
    val ramp = listOf(StencilInspection.SAFE, StencilInspection.WATCH, StencilInspection.DANGER).map(::Color)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        Text("Safe", style = MaterialTheme.typography.bodySmall)
        Box(Modifier.weight(1f).height(12.dp).background(Brush.horizontalGradient(ramp)).border(1.dp, MaterialTheme.colorScheme.outline))
        Text("Danger", style = MaterialTheme.typography.bodySmall)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.m), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        for ((color, description) in listOf(
            StencilInspection.OPENING to "Opening",
            StencilInspection.DANGER to "${inspection.islands} loose islands",
            StencilInspection.heat(.75f) to "${inspection.weakIslands} weakly held islands",
            StencilInspection.heat(StencilInspection.FINE_DANGER) to "${inspection.fineCuts} openings under 1.5 mm",
        )) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                Box(Modifier.size(12.dp).background(Color(color)).border(1.dp, MaterialTheme.colorScheme.outline))
                Text(description, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    Hint("${inspection.narrowStockPixels} px are narrower than your minimum bridge width. Colours come from a posterboard model, not a measurement.")
}

internal val DEPTH_VIEWS = listOf(WorkspaceView.DEPTH, WorkspaceView.FALSE_COLOUR, WorkspaceView.SHADED)

/** An edge of the crop box. */
internal enum class CropEdge { LEFT, TOP, RIGHT, BOTTOM }

/** [box] (the whole picture when null) with one edge at [value], kept on the picture and at least a pixel wide. */
internal fun cropWithEdge(box: CropRect?, width: Int, height: Int, edge: CropEdge, value: Int): CropRect {
    val from = box?.within(width, height) ?: CropRect(0, 0, width, height)
    return when (edge) {
        CropEdge.LEFT -> from.copy(x0 = value.coerceIn(0, from.x1 - 1))
        CropEdge.TOP -> from.copy(y0 = value.coerceIn(0, from.y1 - 1))
        CropEdge.RIGHT -> from.copy(x1 = value.coerceIn(from.x0 + 1, width))
        CropEdge.BOTTOM -> from.copy(y1 = value.coerceIn(from.y0 + 1, height))
    }
}

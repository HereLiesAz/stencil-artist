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

/** Shared editor for source and post-lighting adjustments. Each stack owns its own reset.
 * Advanced controls are grouped rather than occupying the entire studio at once. */
@Composable
internal fun ImageAdjustmentEditor(settings: ImageAdjustments, onChange: (ImageAdjustments) -> Unit) {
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
internal fun ToneCurveEditor(curve: ToneCurve, onChange: (ToneCurve) -> Unit) {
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
internal fun SceneLightsEditor(lighting: LightingParams, onChange: (LightingParams) -> Unit) {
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
internal fun SceneRgbEditor(title: String, color: Int, onChange: (Int) -> Unit) {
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
internal fun LightPlacement(light: SceneLight, onCommit: (SceneLight) -> Unit) {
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


internal fun formatLightValue(value: Float): String = oneDecimal(value)

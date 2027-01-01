package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hereliesaz.stencilartist.core.ColorParams
import com.hereliesaz.stencilartist.core.PaletteColor
import com.hereliesaz.stencilartist.core.RgbaImage
import com.hereliesaz.stencilartist.core.SubjectColours
import com.hereliesaz.stencilartist.core.Separation
import com.hereliesaz.stencilartist.core.Tones
import com.hereliesaz.stencilartist.core.export.Paper
import compose.conveyance.ConveyWeight
import compose.conveyance.conveyPress
import compose.conveyance.foundation.ConveyOutcome

/**
 * What the artist wants from a new picture. A null [sheets] lets the picture decide. [colours] are paint for the
 * layers above the black base: they never change what is cut. At most one of [widthMm] and [heightMm] is given.
 */
internal data class ProjectSetup(
    val sheets: Int? = null,
    val colours: List<Int>? = null,
    val widthMm: Float? = null,
    val heightMm: Float? = null,
    val paper: Paper? = Paper.US_LETTER,
    val posterBoard: Boolean = false,
    val cutOut: Boolean = true,
)

/** The one measurement a new project asks for, as (width, height): the other follows the picture. */
internal fun projectSize(widthMm: Float, aspect: Float, byHeight: Boolean): Pair<Float?, Float?> =
    if (byHeight) null to widthMm * aspect else widthMm to null

/** Asked once, before the first stencil is made. Every answer has a default, so Create works at once. */
@Composable
internal fun NewProjectScreen(
    image: RgbaImage, state: StencilState, isolate: suspend (RgbaImage) -> Isolation,
    onCancel: () -> Unit, onCreate: (ProjectSetup) -> Unit,
) {
    var sheets by remember(image) { mutableStateOf<Int?>(null) }
    var colours by remember(image) { mutableStateOf(listOf<Int>()) }
    var byHeight by remember(image) { mutableStateOf(false) }
    var widthMm by remember(image) { mutableStateOf(203.2f) }
    var paper by remember(image) { mutableStateOf<Paper?>(Paper.US_LETTER) }
    var board by remember(image) { mutableStateOf(false) }
    var cutOut by remember(image) { mutableStateOf(true) }
    var hex by remember(image) { mutableStateOf("") }
    val bitmap = remember(image) { argbToImageBitmap(image.pixels, image.width, image.height) }
    // The subject's colours, found as the layers find them: from the cut-out, when the background goes.
    val fromPicture by produceState(emptyList<Int>(), image, cutOut) {
        val subject = if (cutOut && image.pixels.all { it ushr 24 == 0xFF }) (isolate(image) as? Isolation.Cut)?.image ?: image else image
        value = withContext(Dispatchers.Default) { SubjectColours.of(subject) }
    }
    LaunchedEffect(Unit) { state.ensureCatalogue() }
    fun add(colour: Int) {
        val opaque = colour or 0xFF000000.toInt()
        if (opaque !in colours && colours.size < ColorParams.MAX_SHEETS) colours = colours + opaque
        hex = ""
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.l),
        ) {
            Text("New stencil", style = MaterialTheme.typography.titleLarge)
            Image(bitmap, contentDescription = "The picture", Modifier.fillMaxWidth().height(160.dp), contentScale = ContentScale.Fit)
            Section("Stencils") {
                ChipRow { Choice("Auto", sheets == null) { sheets = null } }
                Stepper(sheets ?: 4, 1..ColorParams.MAX_SHEETS, "stencils") { sheets = it }
            }
            Section("Colours") {
                if (colours.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s),
                    verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    for (colour in colours) Box(
                        Modifier.size(48.dp).conveyPress(role = Role.Button, onClick = { colours = colours - colour })
                            .background(Color(colour), CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            .semantics { contentDescription = "Drop colour ${PaletteColor.hex(colour)}" },
                    )
                }
                Hint(if (colours.isEmpty()) "None chosen: taken from the picture." else "Tap a colour to drop it.")
                val typed = PaletteColor.parseHex(hex)
                ColourChoices(
                    // Nothing is selected until a colour is typed: no can is this one.
                    state, fromPicture, typed ?: 0, hex, { hex = it },
                    taken = { rgb -> colours.any { it and 0xFFFFFF == rgb and 0xFFFFFF } },
                    onPreview = {},
                    onPick = { rgb -> add(rgb); true },
                )
                SecondaryAction(onClick = { if (typed != null) add(typed) }, enabled = typed != null,
                    modifier = Modifier.touchTarget()) { Text("Add colour") }
            }
            Section("Size") {
                // One stencil in the picture's proportions: either slider moves both, and the last one moved is the
                // size asked for.
                val aspect = image.height.toFloat() / image.width
                Units.Picker()
                LengthSlider("Width", widthMm, 50f..1000f) { widthMm = it; byHeight = false }
                LengthSlider("Height", widthMm * aspect, 50f * aspect..1000f * aspect) {
                    widthMm = it / aspect; byHeight = true
                }
            }
            Section("Paper") {
                ChipRow { for (preset in Paper.PRESETS) Choice(preset.name, paper?.name == preset.name) { paper = preset } }
                ToggleRow("Mount on poster board", board) { board = it }
            }
            ToggleRow("Cut out subject", cutOut) { cutOut = it }
            ConveyAction(
                onClick = {
                    val size = projectSize(widthMm, image.height.toFloat() / image.width, byHeight)
                    onCreate(ProjectSetup(
                        sheets = sheets, colours = colours.ifEmpty { null },
                        widthMm = size.first, heightMm = size.second,
                        paper = paper, posterBoard = board, cutOut = cutOut,
                    ))
                },
                weight = ConveyWeight.Primary, fillWidth = true,
                purpose = "Make the stencil with these choices",
                produces = ConveyOutcome.StateChange("the studio opens on the new stencil"),
            ) { Text("Create stencil") }
            SecondaryAction(onClick = onCancel, modifier = Modifier.fillMaxWidth().touchTarget()) { Text("Cancel") }
        }
    }
}

/**
 * [chosen] colours for [made]'s layers, matched by lightness. The base stays black unless nothing but black
 * would be left to paint it.
 */
internal fun paintByLightness(made: Separation, chosen: List<Int>): List<LateColour> {
    fun light(c: Int) = Tones.luma((c shr 16) and 255, (c shr 8) and 255, c and 255)
    val paints = chosen.filter { it and 0xFFFFFF != 0 }.sortedBy(::light)
    val layers = (1 until made.sheets.size).sortedBy { light(made.sheets[it].color) }
    return layers.take(paints.size).mapIndexed { rank, sheet ->
        LateColour(sheet, paints[rank] or 0xFF000000.toInt(), made.width, made.height, made.checkpointMask(sheet))
    }
}

package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import com.hereliesaz.stencilartist.core.paint.Can
import com.hereliesaz.stencilartist.core.paint.HexSource
import com.hereliesaz.stencilartist.core.paint.PaintCatalogue
import com.hereliesaz.stencilartist.core.paint.displayName
import com.hereliesaz.stencilartist.core.PaletteColor
import com.hereliesaz.stencilartist.core.RgbaImage
import com.hereliesaz.stencilartist.core.SubjectColours
import com.hereliesaz.stencilartist.core.Separation
import com.hereliesaz.stencilartist.core.Tones
import com.hereliesaz.stencilartist.core.export.Paper
import compose.conveyance.ConveyWeight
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

/** The width a new stencil starts at; it is changed with the other print settings. */
internal const val NEW_WIDTH_MM = 203.2f

/** The dropdown's first entry: every brand's cans are candidates. */
internal const val ALL_BRANDS = "All Paint Brands"

/** For each of [colours], the nearest can of [brand] (of any brand when null), or null where there is none. */
internal fun nearestCans(catalogue: PaintCatalogue, colours: List<Int>, brand: String?): List<Can?> {
    val allowed = if (brand == null) emptySet() else setOf(brand)
    return colours.map { catalogue.bestCans(listOf(it), allowed).firstOrNull()?.cans?.first() }
}

/** One line of the account: [label], and its [value] at the far end. A line with [onClick] changes when tapped. */
@Composable
private fun Detail(label: String, value: String, onClick: (() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick == null) Modifier else Modifier.touchTarget().clickable(role = Role.Button, onClick = onClick))
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
    }
}

/** Asked once, before the first stencil is made. Every answer has a default, so Begin works at once. */
@Composable
internal fun NewProjectScreen(
    image: RgbaImage, state: StencilState, isolate: suspend (RgbaImage) -> Isolation,
    onCancel: () -> Unit, onCreate: (ProjectSetup) -> Unit,
) {
    var brand by remember(image) { mutableStateOf<String?>(null) }
    var dropped by remember(image) { mutableStateOf(setOf<Int>()) }
    var cutOut by remember(image) { mutableStateOf(true) }
    var brands by remember(image) { mutableStateOf(false) }
    val bitmap = remember(image) { argbToImageBitmap(image.pixels, image.width, image.height) }
    // The subject's colours, found as the layers find them: from the cut-out, when the background goes.
    val fromPicture by produceState(emptyList<Int>(), image, cutOut) {
        val subject = if (cutOut && image.pixels.all { it ushr 24 == 0xFF }) (isolate(image) as? Isolation.Cut)?.image ?: image else image
        value = withContext(Dispatchers.Default) { SubjectColours.of(subject) }
    }
    LaunchedEffect(Unit) { state.ensureCatalogue() }
    val catalogue = state.catalogue
    // Every colour of the picture starts matched to a can, and every matched can starts chosen.
    val matched = remember(catalogue, fromPicture, brand) {
        if (catalogue == null) emptyList() else nearestCans(catalogue, fromPicture, brand)
    }
    val chosen = matched.mapNotNull { it?.rgb }.distinct().filterNot { it in dropped }
    // One layer to a can; with none matched yet, the picture decides.
    val count = chosen.size.takeIf { it > 0 }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        // A short account of what is about to be made, not a form: every line is already answered.
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            Text("New stencil", style = MaterialTheme.typography.titleLarge)
            Image(bitmap, contentDescription = "The picture", Modifier.fillMaxWidth().height(160.dp), contentScale = ContentScale.Fit)
            Detail("Layers", count?.toString() ?: "From the picture")
            Detail("Colours", if (catalogue != null) "" else if (state.catalogueLoading) "Loading cans…" else "No can catalogue")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs),
                verticalArrangement = Arrangement.spacedBy(Space.s)) {
                fromPicture.forEachIndexed { i, colour ->
                    val can = matched.getOrNull(i)
                    val rgb = can?.rgb
                    val on = rgb != null && rgb !in dropped
                    Column(
                        Modifier.clickable(enabled = rgb != null, role = Role.Checkbox, onClick = {
                            if (rgb != null) dropped = if (on) dropped + rgb else dropped - rgb
                        }).semantics(mergeDescendants = true) {
                            contentDescription = "Colour ${PaletteColor.hex(colour)}" + (can?.let { ", " + it.displayName } ?: "")
                            selected = on
                        }.widthIn(min = TOUCH_MIN_DP.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Space.xs),
                    ) {
                        Box(Modifier.size(32.dp).background(Color(colour), MaterialTheme.shapes.small)
                            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small))
                        CanTop(rgb, on, can?.hexSource == HexSource.SAMPLED, 40.dp, artIndex = i)
                    }
                }
            }
            if (catalogue == null && !state.catalogueLoading) Detail("Spray cans", "Try again") { state.ensureCatalogue() }
            if (catalogue != null) {
                Detail("Brand", brand ?: ALL_BRANDS) { brands = !brands }
                if (brands) Column(Modifier.fillMaxWidth().heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
                    val names = listOf(null) + catalogue.brands.filter { name -> catalogue.cans(name).any { it.rgb != null } }
                    for (name in names) Detail("", name ?: ALL_BRANDS) { brand = name; dropped = emptySet(); brands = false }
                }
            }
            Detail("Cut out subject", if (cutOut) "Yes" else "No") { cutOut = !cutOut }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
                SecondaryAction(onClick = onCancel, modifier = Modifier.weight(1f).touchTarget()) { Text("Cancel") }
                ConveyAction(
                    onClick = {
                        onCreate(ProjectSetup(
                            sheets = count, colours = chosen.ifEmpty { null },
                            widthMm = NEW_WIDTH_MM, cutOut = cutOut,
                        ))
                    },
                    modifier = Modifier.weight(1f),
                    weight = ConveyWeight.Primary, fillWidth = true,
                    purpose = "Make the stencil with these choices",
                    produces = ConveyOutcome.StateChange("the studio opens on the new stencil"),
                ) { Text("Begin") }
            }
        }
    }
}

/**
 * [chosen] colours for [made]'s layers, matched by lightness. The base stays black unless there is a colour for
 * every layer, and then it takes the darkest.
 */
internal fun paintByLightness(made: Separation, chosen: List<Int>): List<LateColour> {
    fun light(c: Int) = Tones.luma((c shr 16) and 255, (c shr 8) and 255, c and 255)
    val paints = chosen.filter { it and 0xFFFFFF != 0 }.sortedBy(::light)
    val first = if (paints.size >= made.sheets.size) 0 else 1
    val layers = (first until made.sheets.size).sortedBy { light(made.sheets[it].color) }
    return layers.take(paints.size).mapIndexed { rank, sheet ->
        LateColour(sheet, paints[rank] or 0xFF000000.toInt(), made.width, made.height, made.checkpointMask(sheet))
    }
}

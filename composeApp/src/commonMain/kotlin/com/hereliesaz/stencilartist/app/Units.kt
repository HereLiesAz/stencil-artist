package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import compose.conveyance.foundation.ConveySegmentedControl

/**
 * What the stencil's size is read and typed in. Lengths are always kept in millimetres; this only changes how they
 * are shown. [places] is the fineness each unit is set to.
 */
internal enum class LengthUnit(val symbol: String, val mm: Float, val places: Int) {
    CM("cm", 10f, 1), IN("in", 25.4f, 1), FT("ft", 304.8f, 2), M("m", 1000f, 3);

    fun of(millimetres: Float): Float = millimetres / mm
    fun toMm(value: Float): Float = value * mm
    fun text(millimetres: Float): String = fixedDecimals(of(millimetres).toDouble(), places)
}

private const val UNIT_KEY = "length-unit"

/** The one unit every size in the app is shown in, kept between visits. */
internal object Units {
    private var chosen by mutableStateOf<LengthUnit?>(null)

    @Composable
    fun current(): LengthUnit {
        val store = rememberKeyValueStore()
        val saved = remember(store) { LengthUnit.entries.firstOrNull { it.name == store.get(UNIT_KEY) } }
        return chosen ?: saved ?: LengthUnit.IN
    }

    /** The segmented pill that picks the unit. */
    @Composable
    fun Picker(modifier: Modifier = Modifier) {
        val store = rememberKeyValueStore()
        ConveySegmentedControl(
            options = LengthUnit.entries,
            selected = current(),
            onSelect = { chosen = it; store.put(UNIT_KEY, it.name) },
            modifier = modifier.fillMaxWidth(),
        ) { unit, selected ->
            // The picked unit is filled in: the control's own indicator is too faint to see on this dark ground.
            val scheme = MaterialTheme.colorScheme
            Text(
                unit.symbol, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                color = if (selected) scheme.onPrimary else scheme.onSurface,
                modifier = Modifier.fillMaxWidth().clip(CircleShape)
                    .background(if (selected) scheme.primary else Color.Transparent).padding(vertical = Space.xs),
            )
        }
    }
}

/** A stencil length on a slider, shown in the chosen unit and set in millimetres. */
@Composable
internal fun LengthSlider(title: String, millimetres: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val unit = Units.current()
    SliderField(title, unit.text(millimetres) + " " + unit.symbol, unit.of(millimetres),
        unit.of(range.start)..unit.of(range.endInclusive), decimals = unit.places) {
        onChange(unit.toMm(it).coerceIn(range.start, range.endInclusive))
    }
}

package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.hereliesaz.stencilartist.core.LightingParams
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The light's beam on one pad: drag a corner of the lit pool and it grows across and down on its own, so a slit of
 * light and a wide wash are one gesture each, not a pair of sliders. The pad is the picture; the pool is the ellipse.
 * [onChange] receives the beam's width and height as shares of the picture.
 */
@Composable
internal fun BeamPad(width: Float, height: Float, onChange: (Float, Float) -> Unit, modifier: Modifier = Modifier) {
    val latest by rememberUpdatedState(onChange)

    val describe = "Light beam, ${(width * 100).roundToInt()} percent wide, ${(height * 100).roundToInt()} percent tall"
    Canvas(
        modifier
            .fillMaxWidth().height(132.dp)
            .semantics { contentDescription = describe }
            .pointerInput(Unit) { detectTapGestures { latest.pick(it, size) } }
            .pointerInput(Unit) {
                detectDragGestures(onDragStart = { latest.pick(it, size) }) { change, _ -> latest.pick(change.position, size); change.consume() }
            },
    ) {
        val ink = Color.White
        drawRoundRect(ink.copy(alpha = .08f), size = size, cornerRadius = CornerRadius(8.dp.toPx()))
        drawRoundRect(ink.copy(alpha = .35f), size = size, cornerRadius = CornerRadius(8.dp.toPx()), style = Stroke(1.dp.toPx()))
        val c = Offset(size.width / 2f, size.height / 2f)
        val rx = size.width / 2f * (width / LightingParams.BEAM_OPEN)
        val ry = size.height / 2f * (height / LightingParams.BEAM_OPEN)
        drawOval(ink.copy(alpha = .22f), topLeft = Offset(c.x - rx, c.y - ry), size = Size(rx * 2f, ry * 2f))
        drawOval(ink, topLeft = Offset(c.x - rx, c.y - ry), size = Size(rx * 2f, ry * 2f), style = Stroke(2.dp.toPx()))
        drawCircle(ink, 6.dp.toPx(), Offset(c.x + rx, c.y + ry))
    }
}

/** The pointer sits on the pool's bounding corner: its distance from the pad's centre, across and down, is the beam. */
private fun ((Float, Float) -> Unit).pick(p: Offset, size: IntSize) {
    val rx = abs(p.x - size.width / 2f) / (size.width / 2f)
    val ry = abs(p.y - size.height / 2f) / (size.height / 2f)
    this((rx * LightingParams.BEAM_OPEN).coerceIn(LightingParams.BEAM_MIN, LightingParams.BEAM_OPEN),
        (ry * LightingParams.BEAM_OPEN).coerceIn(LightingParams.BEAM_MIN, LightingParams.BEAM_OPEN))
}

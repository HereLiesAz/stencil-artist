package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hereliesaz.stencilartist.core.GuidePoint
import com.hereliesaz.stencilartist.core.LightGuideGeometry as G
import com.hereliesaz.stencilartist.core.LightPointer
import com.hereliesaz.stencilartist.core.LightingParams
import com.hereliesaz.stencilartist.core.ViewTransform
import kotlin.math.min

/** True while the user is adjusting or the relit render lags behind, so the caller can fade the guide out. */
internal fun lightGuideVisible(adjusting: Boolean, updating: Boolean): Boolean =
    G.visible(adjusting, updating)

/** The light the guide draws. */
internal data class GuidedLight(
    val azimuth: Float, val elevation: Float, val intensity: Float, val beamWidth: Float, val beamHeight: Float,
)

/** The light whose direction the guide shows: the 3D scene's main light, the flat light, or none when neither is on. */
internal fun guidedLight(flat: LightingParams, relief: LightingParams): GuidedLight? {
    val on = when {
        relief.enabled -> relief
        flat.enabled -> flat
        else -> return null
    }
    val main = if (on === relief) relief.lights?.firstOrNull() else null
    return GuidedLight(main?.azimuth ?: on.azimuth, main?.elevation ?: on.elevation, main?.intensity ?: on.intensity,
        on.beamWidth, on.beamHeight)
}

private val Ink = Color.White
private val Halo = Color.Black.copy(alpha = 0.7f)

/**
 * Instant wireframe preview of the light: ground grid, ray lines, translucent cone and a sun glyph.
 * Pure Canvas, no pointer input. [spreadDeg] null means the flat directional light.
 */
@Composable
internal fun LightGuide(
    azimuthDeg: Float,
    elevationDeg: Float,
    intensity: Float,
    spreadDeg: Float?,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    /** The beam's width and height as shares of the picture ([com.hereliesaz.stencilartist.core.LightingParams.BEAM_OPEN] is none). */
    beamWidth: Float = 2f,
    beamHeight: Float = 2f,
    imageW: Int,
    imageH: Int,
    view: ViewTransform,
    /** Do not paint the light guide over the read-only reference half of a wipe. */
    clipLeftFraction: Float = 0f,
) {
    Canvas(
        modifier = modifier.graphicsLayer { this.alpha = alpha }.semantics { contentDescription = G.describe(azimuthDeg, elevationDeg) },
    ) {
        val rect = CanvasGeometry.sourceRect(imageW, imageH, size.width, size.height, view)
        val c = Offset(rect.left + rect.width / 2f, rect.top + rect.height / 2f)
        val r = min(rect.width, rect.height) * LightPointer.GUIDE_RADIUS_FRACTION
        fun px(p: GuidePoint) = Offset(c.x + p.x * r, c.y + p.y * r)
        val w = 1.5.dp.toPx()

        clipRect(left = CanvasGeometry.wipeX(rect, clipLeftFraction), top = rect.top, right = rect.right, bottom = rect.bottom) {
            // Ground hint: ellipse-ish rings plus cross hairs, flattened by elevation.
            val squash = 0.45f + 0.55f * (elevationDeg.coerceIn(0f, 90f) / 90f)
            for (k in 1..2) {
                val rr = r * k / 2f
                val ring = Path().apply {
                    val n = 32
                    for (i in 0..n) {
                        val a = (i.toFloat() / n) * 6.2831855f
                        val x = c.x + kotlin.math.cos(a) * rr
                        val y = c.y + kotlin.math.sin(a) * rr * squash
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                }
                halo(ring, w, 0.35f)
            }
            line(Offset(c.x - r, c.y), Offset(c.x + r, c.y), w, 0.3f)
            line(Offset(c.x, c.y - r * squash), Offset(c.x, c.y + r * squash), w, 0.3f)

            val light = G.lightPosition(azimuthDeg, elevationDeg)
            val lp = px(light)

            // The beam's footprint: its own width and its own height, never one size scaled. The light reaches its
            // four edges, so the cone is the shape those lines make.
            val rx = r * (beamWidth / 2f).coerceIn(.05f, 1f)
            val ry = r * (beamHeight / 2f).coerceIn(.05f, 1f)
            val footprint = Path().apply {
                val n = 48
                for (i in 0..n) {
                    val a = (i.toFloat() / n) * 6.2831855f
                    val x = c.x + kotlin.math.cos(a) * rx
                    val y = c.y + kotlin.math.sin(a) * ry
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            drawPath(footprint, Ink.copy(alpha = G.coneFillAlpha(intensity, elevationDeg)))
            halo(footprint, w, 0.9f)
            for (edge in listOf(Offset(c.x - rx, c.y), Offset(c.x + rx, c.y), Offset(c.x, c.y - ry), Offset(c.x, c.y + ry))) {
                line(lp, edge, w, 0.35f)
            }

            // Parallel rays for the directional light.
            if (spreadDeg == null) {
                G.parallelRays(azimuthDeg, elevationDeg).forEach { (a, b) -> line(px(a), px(b), w, 0.8f) }
            } else {
                line(lp, c, w, 0.9f)
            }

            // Light glyph: circle with short spokes.
            val gr = 7.dp.toPx()
            drawCircle(Halo, gr + w, lp, style = Stroke(w * 2.5f))
            drawCircle(Ink, gr, lp, style = Stroke(w))
            for (i in 0 until 8) {
                val a = i * 0.7853982f
                val d = Offset(kotlin.math.cos(a), kotlin.math.sin(a))
                line(lp + d * (gr + 3.dp.toPx()), lp + d * (gr + 7.dp.toPx() * (0.5f + 0.5f * intensity.coerceIn(0f, 1f))), w, 0.9f)
            }
        }
    }
}

private fun DrawScope.line(a: Offset, b: Offset, w: Float, alpha: Float) {
    drawLine(Halo, a, b, w * 2.5f, StrokeCap.Round)
    drawLine(Ink.copy(alpha = alpha), a, b, w, StrokeCap.Round)
}

private fun DrawScope.halo(path: Path, w: Float, alpha: Float) {
    drawPath(path, Halo, style = Stroke(w * 2.5f))
    drawPath(path, Ink.copy(alpha = alpha), style = Stroke(w))
}

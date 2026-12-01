package com.hereliesaz.stencilartist.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** A 2D point in unit guide space (x right, y down, subject centre at 0,0). */
data class GuidePoint(val x: Float, val y: Float)

/**
 * Pure geometry for the live light guide overlay. Convention matches
 * DepthLighting.relight: azimuth 0 is a light at screen right, +90 is below (screen y runs
 * down), +-180 is at screen left and -90 is above. Elevation 0 is grazing (light far out at the rim), 90 is overhead (centre).
 */
object LightGuideGeometry {
    private const val DEG = (PI / 180.0).toFloat()

    /** Unit direction on screen from the subject centre towards the light. */
    fun directionToLight(azimuthDeg: Float): GuidePoint {
        val a = azimuthDeg * DEG
        return GuidePoint(cos(a), sin(a))
    }

    /** Light position in unit space; distance from centre is cos(elevation), so overhead sits at the centre. */
    fun lightPosition(azimuthDeg: Float, elevationDeg: Float): GuidePoint {
        val d = directionToLight(azimuthDeg)
        val r = cos(elevationDeg.coerceIn(0f, 90f) * DEG)
        return GuidePoint(d.x * r, d.y * r)
    }

    /** Half-angle of the illumination cone in degrees: the supplied spread, or a default wide wash. */
    fun coneHalfAngleDeg(spreadDeg: Float?, intensity: Float): Float {
        val base = spreadDeg ?: (28f + 14f * intensity.coerceIn(0f, 1f))
        return (base / 2f).coerceIn(4f, 80f)
    }

    /** Alpha (0..0.2) of the cone fill; never heavier than 20%. */
    fun coneFillAlpha(intensity: Float, elevationDeg: Float): Float {
        val e = 0.55f + 0.45f * sin(elevationDeg.coerceIn(0f, 90f) * DEG)
        return (0.2f * intensity.coerceIn(0f, 1f) * e).coerceIn(0f, 0.2f)
    }

    /** Short on-ground shadow-cast length hint: long when grazing, short when overhead. */
    fun shadowLength(elevationDeg: Float): Float {
        val e = elevationDeg.coerceIn(0f, 90f)
        return if (e >= 89f) 0f else (cos(e * DEG) / maxOf(tan(maxOf(e, 5f) * DEG), 0.2f)).coerceIn(0f, 1f)
    }

    /**
     * Polygon of the cone: apex at [apex], opening towards [target] with [halfAngleDeg] either side,
     * closing along an arc at the apex-to-target distance. First point is the apex.
     */
    fun conePolygon(apex: GuidePoint, target: GuidePoint, halfAngleDeg: Float, arcSteps: Int = 8): List<GuidePoint> {
        val dx = target.x - apex.x
        val dy = target.y - apex.y
        val len = kotlin.math.sqrt(dx * dx + dy * dy)
        if (len < 1e-4f) return listOf(apex)
        val base = kotlin.math.atan2(dy, dx)
        val half = halfAngleDeg * DEG
        val steps = arcSteps.coerceAtLeast(1)
        // Far edge radius so the cone's centre line reaches the target.
        val out = ArrayList<GuidePoint>(steps + 2)
        out += apex
        for (i in 0..steps) {
            val a = base - half + (2f * half) * i / steps
            out += GuidePoint(apex.x + cos(a) * len, apex.y + sin(a) * len)
        }
        return out
    }

    /** [count] parallel ray segments (start,end) travelling from the light direction across the subject. */
    fun parallelRays(azimuthDeg: Float, elevationDeg: Float, count: Int = 5, halfWidth: Float = 0.6f): List<Pair<GuidePoint, GuidePoint>> {
        val d = directionToLight(azimuthDeg)
        val reach = 0.35f + 0.65f * cos(elevationDeg.coerceIn(0f, 90f) * DEG)
        val perp = GuidePoint(-d.y, d.x)
        val n = count.coerceAtLeast(1)
        return List(n) { i ->
            val t = if (n == 1) 0f else (i.toFloat() / (n - 1) * 2f - 1f) * halfWidth
            val start = GuidePoint(d.x * reach + perp.x * t, d.y * reach + perp.y * t)
            val end = GuidePoint(-d.x * 0.15f + perp.x * t, -d.y * 0.15f + perp.y * t)
            start to end
        }
    }

    /** Whole degrees for the semantics summary. */
    fun describe(azimuthDeg: Float, elevationDeg: Float): String {
        val a = kotlin.math.round(azimuthDeg).toInt()
        val e = kotlin.math.round(elevationDeg).toInt()
        return "Light from $a° at $e° elevation"
    }

    /** True while the user is adjusting or the render lags behind the controls. */
    fun visible(adjusting: Boolean, updating: Boolean): Boolean = adjusting || updating

    internal fun nearlyEqual(a: Float, b: Float, eps: Float = 1e-4f) = abs(a - b) <= eps
}

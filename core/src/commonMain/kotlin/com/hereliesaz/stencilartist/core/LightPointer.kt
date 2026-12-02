package com.hereliesaz.stencilartist.core

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

/** Light azimuth (degrees, -180..180) and elevation (degrees, 0..90). */
data class LightAngles(val azimuth: Float, val elevation: Float)

/**
 * Inverse of [LightGuideGeometry.lightPosition]: where the finger is on the guide is where the light is.
 * Azimuth 0 is right, +90 below (screen y runs down); distance from centre is cos(elevation).
 */
object LightPointer {
    /** Guide radius as a fraction of the shorter side; shared with the drawn guide. */
    const val GUIDE_RADIUS_FRACTION = 0.42f

    /**
     * Maps a point in a [width] x [height] guide area to angles. At (or extremely near) the exact
     * centre the azimuth is undefined, so [fallbackAzimuth] is kept. Points beyond the rim clamp to
     * elevation 0 (grazing).
     */
    fun fromPoint(x: Float, y: Float, width: Float, height: Float, fallbackAzimuth: Float = 0f): LightAngles {
        val r = min(width, height) * GUIDE_RADIUS_FRACTION
        if (!(r > 0f) || !x.isFinite() || !y.isFinite()) return LightAngles(fallbackAzimuth, 45f)
        val dx = x - width / 2f
        val dy = y - height / 2f
        val dist = (hypot(dx, dy) / r).coerceIn(0f, 1f)
        val az = if (dist < 1e-4f) fallbackAzimuth else (atan2(dy, dx) * 180.0 / PI).toFloat()
        val el = (acos(dist.toDouble()) * 180.0 / PI).toFloat()
        return LightAngles(az.coerceIn(-180f, 180f), el.coerceIn(0f, 90f))
    }
}

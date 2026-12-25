package com.hereliesaz.stencilartist.core.paint

import com.hereliesaz.stencilartist.core.Oklab
import kotlin.math.sqrt

/**
 * How near a can's colour is to the colour it stands in for, as one word for a shopping list.
 * Judged by the Oklab distance ([PaintColour.distance]), where about 0.02 is the smallest difference
 * a person sees side by side.
 */
enum class MatchQuality {
    /** Within [EXACT_MAX]: the same colour to the eye. */
    EXACT,

    /** Within [CLOSE_MAX]: a difference you can see if you look for it, the same colour at a glance. */
    CLOSE,

    /** Further than [CLOSE_MAX]: the nearest the chosen paints come, but noticeably different. */
    APPROXIMATE;

    companion object {
        /** The largest distance still [EXACT]. */
        const val EXACT_MAX = 0.01

        /** The largest distance still [CLOSE]. */
        const val CLOSE_MAX = 0.05

        /**
         * Light a screen or print adds to every colour, as a share of white. Without it Oklab's cube root magnifies
         * differences next to black that nobody can see: #000000 and #010101 are 0.07 apart.
         */
        private const val FLARE = 0.005

        /** The quality of [paint] standing in for [target] (ARGB, alpha ignored), as seen with [FLARE] on both. */
        fun of(target: Int, paint: Int): MatchQuality {
            val a = DoubleArray(3)
            val b = DoubleArray(3)
            Oklab.fromRgb((target shr 16) and 0xFF, (target shr 8) and 0xFF, target and 0xFF, a, FLARE)
            Oklab.fromRgb((paint shr 16) and 0xFF, (paint shr 8) and 0xFF, paint and 0xFF, b, FLARE)
            var sum = 0.0
            for (i in 0..2) sum += (a[i] - b[i]) * (a[i] - b[i])
            return of(sqrt(sum))
        }

        /** The quality of a match [distance] apart. Prefer [of] with the two colours, which judges near-blacks fairly. */
        fun of(distance: Double): MatchQuality = when {
            distance <= EXACT_MAX -> EXACT
            distance <= CLOSE_MAX -> CLOSE
            else -> APPROXIMATE
        }
    }
}

/**
 * One line of the shopping list: what to buy for one layer.
 *
 * @property layerNumber the layer's place in the paint order, counting from 1.
 * @property can the can to buy.
 * @property equivalents other cans of exactly the same colour value that would do as well.
 * @property distance Oklab distance from [can]'s colour to the colour it stands in for.
 * @property quality how near that looks, as a word ([MatchQuality.of] the two colours).
 * @property sampled true if the app sampled a swatch rather than the maker publishing RGB.
 * @property userColour true if this device's user supplied an approximate colour; never present
 *   that as an official or app-measured value.
 */
data class ShoppingItem(
    val layerNumber: Int,
    val can: Can,
    val equivalents: List<Can>,
    val distance: Double,
    val quality: MatchQuality,
    val sampled: Boolean,
    val userColour: Boolean = false,
) {
    val brand: String get() = can.brand
    val line: String get() = can.line
    val name: String get() = can.name
    val code: String? get() = can.code
    val gtin: String? get() = can.gtin
}

/** The shopping list for the PDF instructions page and the screen. */
object ShoppingList {
    /** One [ShoppingItem] per layer, in the order given, which is the paint order, numbered from 1. */
    fun of(layers: List<PaintLayer>): List<ShoppingItem> = layers.mapIndexed { i, layer ->
        val distance = layer.distance
        ShoppingItem(
            layerNumber = i + 1,
            can = layer.primary,
            equivalents = layer.equivalents,
            distance = distance,
            quality = layer.quality,
            sampled = layer.primary.hexSource == HexSource.SAMPLED,
            userColour = layer.primary.hexSource == HexSource.USER,
        )
    }
}

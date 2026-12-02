package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

/** The spacing scale. Every gap, inset and padding in the UI is one of these steps. */
internal object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
}

/** Corner radii: small for chips, fields and swatches; medium for grouped panels; large for image panes and the camera. */
private val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

/**
 * The single accent. It marks the one Hero act on a screen (Export, or Open image) and nothing else,
 * so the eye always knows where the way forward is. Spray-paint orange, readable with near-black ink.
 */
internal val Accent = Color(0xFFFF5A1F)

/**
 * Monochrome: near-black ground, white ink, greys for structure. The artwork is the only colour on
 * screen apart from the [Accent]. Stencil and paint previews keep their own exact colours.
 */
private val StudioPalette = darkColorScheme(
    primary = Color(0xFFF2F2F2),
    onPrimary = Color(0xFF0B0B0B),
    primaryContainer = Color(0xFF2A2A2A),
    onPrimaryContainer = Color(0xFFF2F2F2),
    secondary = Color(0xFFBDBDBD),
    onSecondary = Color(0xFF0B0B0B),
    secondaryContainer = Color(0xFF262626),
    onSecondaryContainer = Color(0xFFF2F2F2),
    tertiary = Accent,
    onTertiary = Color(0xFF0B0B0B),
    tertiaryContainer = Color(0xFF262626),
    onTertiaryContainer = Color(0xFFF2F2F2),
    background = Color(0xFF0B0B0B),
    onBackground = Color(0xFFF2F2F2),
    surface = Color(0xFF141414),
    onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF1F1F1F),
    onSurfaceVariant = Color(0xFFA6A6A6),
    surfaceTint = Color(0xFF141414),
    surfaceContainerLowest = Color(0xFF080808),
    surfaceContainerLow = Color(0xFF101010),
    surfaceContainer = Color(0xFF141414),
    surfaceContainerHigh = Color(0xFF1F1F1F),
    surfaceContainerHighest = Color(0xFF292929),
    inverseSurface = Color(0xFFF2F2F2),
    inverseOnSurface = Color(0xFF0B0B0B),
    inversePrimary = Color(0xFF3A3A3A),
    outline = Color(0xFF5C5C5C),
    outlineVariant = Color(0xFF333333),
    // Errors stay legible without a second hue: a pale warm grey-red, used for text only.
    error = Color(0xFFFFB4A7),
    onError = Color(0xFF0B0B0B),
    errorContainer = Color(0xFF3A1F1B),
    onErrorContainer = Color(0xFFFFDAD4),
)

/** Shared Android and web chrome. The private font option never changes artwork or export text. */
@Composable
fun StencilArtistTheme(content: @Composable () -> Unit) {
    val brand = brandTypography()
    val azrienoch = rememberAzrienochFamily()
    // Azrienoch fills in wherever the brand typography names no family of its own; before it has loaded,
    // or if it never loads, the styles stay as they were and the app renders in the default typeface.
    val typography = remember(brand, azrienoch) { if (azrienoch == null) brand else brand.withFamily(azrienoch) }
    MaterialTheme(colorScheme = StudioPalette, typography = typography, shapes = StudioShapes, content = content)
}

private fun Typography.withFamily(family: FontFamily): Typography {
    // Material's own styles already name a (default) family, so a non-null family is not evidence of a
    // custom one: replace the family when it is missing or is exactly the stock style's, and keep a brand override.
    val stock = Typography()
    fun TextStyle.filled(base: TextStyle) =
        if (fontFamily == null || fontFamily == base.fontFamily) copy(fontFamily = family) else this
    return copy(
        displayLarge = displayLarge.filled(stock.displayLarge), displayMedium = displayMedium.filled(stock.displayMedium),
        displaySmall = displaySmall.filled(stock.displaySmall),
        headlineLarge = headlineLarge.filled(stock.headlineLarge), headlineMedium = headlineMedium.filled(stock.headlineMedium),
        headlineSmall = headlineSmall.filled(stock.headlineSmall),
        titleLarge = titleLarge.filled(stock.titleLarge), titleMedium = titleMedium.filled(stock.titleMedium),
        titleSmall = titleSmall.filled(stock.titleSmall),
        bodyLarge = bodyLarge.filled(stock.bodyLarge), bodyMedium = bodyMedium.filled(stock.bodyMedium),
        bodySmall = bodySmall.filled(stock.bodySmall),
        labelLarge = labelLarge.filled(stock.labelLarge), labelMedium = labelMedium.filled(stock.labelMedium),
        labelSmall = labelSmall.filled(stock.labelSmall),
    )
}

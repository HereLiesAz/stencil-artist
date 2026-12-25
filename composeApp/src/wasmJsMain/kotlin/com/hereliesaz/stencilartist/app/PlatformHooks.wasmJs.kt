package com.hereliesaz.stencilartist.app

import androidx.compose.runtime.Composable

/** This platform has no system Back to handle. */
@Composable
internal actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit

/** No other app hands this platform a picture. */
internal actual fun forgetIncomingImageOrigin() = Unit

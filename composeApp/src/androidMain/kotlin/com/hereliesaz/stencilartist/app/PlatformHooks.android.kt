package com.hereliesaz.stencilartist.app

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

@Composable
internal actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = BackHandler(enabled, onBack)

internal actual fun forgetIncomingImageOrigin() = IncomingShare.forgetOrigin()

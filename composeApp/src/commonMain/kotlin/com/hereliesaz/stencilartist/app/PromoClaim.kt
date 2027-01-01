package com.hereliesaz.stencilartist.app

import androidx.compose.runtime.Composable

/**
 * The action that claims the free GraffitiXR a Play purchase includes, or null where it cannot be offered
 * (anywhere but a Play-installed Android copy without GraffitiXR).
 */
@Composable
internal expect fun rememberPromoClaim(): (() -> Unit)?

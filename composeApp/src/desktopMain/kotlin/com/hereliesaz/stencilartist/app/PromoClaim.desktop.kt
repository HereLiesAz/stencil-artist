package com.hereliesaz.stencilartist.app

import androidx.compose.runtime.Composable

/** Only a Google Play purchase earns a code. */
@Composable
internal actual fun rememberPromoClaim(): (() -> Unit)? = null

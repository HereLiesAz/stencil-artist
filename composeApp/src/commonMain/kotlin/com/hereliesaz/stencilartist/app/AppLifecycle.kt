package com.hereliesaz.stencilartist.app

import androidx.compose.runtime.Composable

/**
 * Calls [onBackground] whenever the app is about to lose the foreground (Android pause/stop, a browser tab
 * being hidden or closed), so pending debounced work can be flushed before the process may be killed.
 */
@Composable
internal expect fun OnAppBackground(onBackground: () -> Unit)

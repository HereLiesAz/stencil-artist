package com.hereliesaz.stencilartist.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier

/** Said in place of the camera; the panel shows it under the view, next to the field for typing the number. */
private const val NEEDS_CAMERA = "Scanning needs a camera; enter the barcode instead."

/**
 * There is no barcode reader on the desktop (no camera API on the JVM, and no ML Kit), so the view
 * reports at once that it cannot scan and [ScannerPanel]'s typed-barcode field is the way in.
 */
@Composable
actual fun ScannerView(active: Boolean, onGtin: (String) -> Unit, onError: (ScannerError) -> Unit, modifier: Modifier) {
    val failed = rememberUpdatedState(onError)
    LaunchedEffect(active) {
        if (active) failed.value(ScannerError.Unsupported(NEEDS_CAMERA))
    }
}

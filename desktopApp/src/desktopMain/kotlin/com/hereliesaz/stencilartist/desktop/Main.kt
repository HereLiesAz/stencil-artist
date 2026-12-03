package com.hereliesaz.stencilartist.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.hereliesaz.stencilartist.app.App
import com.hereliesaz.stencilartist.app.DesktopLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.awt.Dimension
import javax.imageio.ImageIO

/** How long the app is given to write pending work after the window's close button, before the process ends. */
private const val SAVE_GRACE_MS = 400L

/** The desktop entry point. Everything on screen is [App], shared with Android and the web. */
fun main() = application {
    val scope = rememberCoroutineScope()
    val icon = androidx.compose.runtime.remember {
        runCatching {
            Thread.currentThread().contextClassLoader.getResourceAsStream("icons/stencil-artist-256.png")?.use {
                BitmapPainter(ImageIO.read(it).toComposeImageBitmap())
            }
        }.getOrNull()
    }
    Window(
        onCloseRequest = {
            // Saving is debounced; ask for it now, give the write a moment, then leave.
            DesktopLifecycle.notifyBackground()
            scope.launch {
                delay(SAVE_GRACE_MS)
                exitApplication()
            }
        },
        title = "Stencil Artist",
        icon = icon,
        state = rememberWindowState(size = DpSize(1280.dp, 820.dp)),
    ) {
        LaunchedEffect(Unit) { window.minimumSize = Dimension(480, 560) }
        App()
    }
}

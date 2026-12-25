package com.hereliesaz.stencilartist.desktop

import com.hereliesaz.stencilartist.app.DesktopLifecycle
import java.awt.Desktop
import java.awt.desktop.QuitHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Every way out of the app: saving is debounced, so [save] runs first and the process ends once it returns.
 * A second request while saving does not save again; the latest request's way out is the one taken.
 */
internal class ExitRequests(
    private val scope: CoroutineScope,
    private val save: suspend () -> Unit = DesktopLifecycle::saveBeforeExit,
) {
    private var leave: (() -> Unit)? = null

    fun request(exit: () -> Unit) {
        val saving = leave != null
        leave = exit
        if (saving) return
        scope.launch {
            save()
            leave?.invoke()
        }
    }

    /**
     * The system's Quit (Cmd+Q, the Dock, logging out) ends the process without closing the window, so it is
     * held until the save is done and then allowed, which keeps a logout going.
     */
    fun quitHandler() = QuitHandler { _, response -> request(response::performQuit) }
}

/** Installs [handler] where the platform has a Quit of its own (macOS); elsewhere there is nothing to intercept. */
internal fun installQuitHandler(handler: QuitHandler) {
    if (!Desktop.isDesktopSupported()) return
    val desktop = Desktop.getDesktop()
    if (desktop.isSupported(Desktop.Action.APP_QUIT_HANDLER)) desktop.setQuitHandler(handler)
}

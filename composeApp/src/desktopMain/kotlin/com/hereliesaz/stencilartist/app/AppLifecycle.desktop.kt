package com.hereliesaz.stencilartist.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

/** Lets the window's close handler ask the app to save before the process ends. */
object DesktopLifecycle {
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()

    /** Tells every [OnAppBackground] caller that the app is about to go. */
    fun notifyBackground() = listeners.forEach { runCatching(it) }

    internal fun register(listener: () -> Unit): () -> Unit {
        listeners += listener
        return { listeners -= listener }
    }
}

/** Desktop has no pause or stop: the window losing focus, or about to close, is the moment to save. */
@Composable
internal actual fun OnAppBackground(onBackground: () -> Unit) {
    val current = rememberUpdatedState(onBackground)
    val window = LocalWindowInfo.current
    DisposableEffect(Unit) {
        val unregister = DesktopLifecycle.register { current.value() }
        onDispose(unregister)
    }
    LaunchedEffect(window) {
        snapshotFlow { window.isWindowFocused }.distinctUntilChanged().filter { !it }.collect { current.value() }
    }
}

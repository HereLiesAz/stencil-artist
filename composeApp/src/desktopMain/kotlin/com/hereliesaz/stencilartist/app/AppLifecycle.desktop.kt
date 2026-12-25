package com.hereliesaz.stencilartist.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalWindowInfo
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

/** Lets the window's close handler ask the app to save before the process ends. */
object DesktopLifecycle {
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()

    /** Tells every [OnAppBackground] caller that the app is about to go. */
    fun notifyBackground() = listeners.forEach { runCatching(it) }

    private val drain = SaveDrain()

    /** Marks a workspace write, so [saveBeforeExit] does not end the process in the middle of it. */
    internal suspend fun <T> writing(write: suspend () -> T): T = drain.writing(write)

    /** Asks for pending work to be saved and returns once it is (or after a limit, if a save hangs). */
    suspend fun saveBeforeExit() {
        notifyBackground()
        drain.await { UnsavedWork.pending }
    }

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

/**
 * Waits for the last save: at least [minimum] for it to start, then until nothing is [await]'s `dirty`, no write is
 * running and none ended within [settle] (the picture and the checkpoint are two writes), but never past [limit].
 */
internal class SaveDrain(
    private val minimum: Duration = 400.milliseconds,
    private val settle: Duration = 300.milliseconds,
    private val limit: Duration = 15.seconds,
) {
    private val running = AtomicInteger()
    @Volatile private var lastEnded: TimeMark? = null

    suspend fun <T> writing(write: suspend () -> T): T {
        running.incrementAndGet()
        try {
            return write()
        } finally {
            lastEnded = TimeSource.Monotonic.markNow()
            running.decrementAndGet()
        }
    }

    suspend fun await(dirty: () -> Boolean) {
        delay(minimum)
        withTimeoutOrNull(limit - minimum) {
            while (dirty() || running.get() > 0 || lastEnded?.let { it.elapsedNow() < settle } == true) delay(20)
        }
    }
}

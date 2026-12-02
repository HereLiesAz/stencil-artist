@file:OptIn(ExperimentalWasmJsInterop::class)

package com.hereliesaz.stencilartist.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny

/** Listens for the tab being hidden or closed. Returns a function that removes the listeners. */
private fun listenForBackground(callback: () -> Unit): JsAny = js(
    """(() => {
        const hidden = () => { if (document.visibilityState === 'hidden') callback(); };
        const gone = () => callback();
        document.addEventListener('visibilitychange', hidden);
        window.addEventListener('pagehide', gone);
        return () => {
            document.removeEventListener('visibilitychange', hidden);
            window.removeEventListener('pagehide', gone);
        };
    })()"""
)

private fun stopListening(handle: JsAny): Unit = js("handle()")

@Composable
internal actual fun OnAppBackground(onBackground: () -> Unit) {
    val current = rememberUpdatedState(onBackground)
    DisposableEffect(Unit) {
        val handle = listenForBackground { current.value() }
        onDispose { stopListening(handle) }
    }
}

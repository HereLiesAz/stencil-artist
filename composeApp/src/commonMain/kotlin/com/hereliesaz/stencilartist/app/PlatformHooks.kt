package com.hereliesaz.stencilartist.app

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.MutableStateFlow

/** Runs [onBack] for the system's Back (Android's button and gesture) while [enabled]. Desktop and web have none. */
@Composable
internal expect fun PlatformBackHandler(enabled: Boolean = true, onBack: () -> Unit)

/**
 * The work on screen is no longer the picture another app shared here (a saved project was opened, say), so
 * an export must not be sent back to that app unasked.
 */
internal expect fun forgetIncomingImageOrigin()

/**
 * Whether there are edits the autosave has not stored yet. The desktop window waits on this before the
 * process ends: call [changed] on every edit and [settled] once the latest one is saved (or has failed).
 */
object UnsavedWork {
    private val dirty = MutableStateFlow(false)
    val pending: Boolean get() = dirty.value
    fun changed() { dirty.value = true }
    fun settled() { dirty.value = false }
}

/** Why a chosen checkpoint was refused: only the one exact conversion of each model is accepted. */
internal fun wrongModelMessage(part: NeuralModelPart): String =
    "That file is not the ${part.fileName} this version accepts (its SHA-256 differs). " +
        "The app does not include a tool that makes it."

/** The hash matched but ONNX Runtime reports other port names than the app feeds. */
internal fun wrongPortsMessage(part: NeuralModelPart): String =
    "This ONNX file does not have the input and output names ${part.fileName} needs, so it cannot be used."

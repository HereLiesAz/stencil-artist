package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/**
 * Horizontal swipe on a bar (the stage title strip or the footer) goes to the previous or next stage.
 * Deliberately not attached to the picture, where horizontal drags belong to pan and light placement.
 * A swipe to the right goes back, to the left goes forward.
 */
internal fun Modifier.swipeBetweenStages(onBack: () -> Unit, onNext: () -> Unit): Modifier = composed {
    val back by rememberUpdatedState(onBack)
    val next by rememberUpdatedState(onNext)
    pointerInput(Unit) {
        var travel = 0f
        val threshold = 72.dp.toPx()
        detectHorizontalDragGestures(
            onDragStart = { travel = 0f },
            onDragCancel = { travel = 0f },
            onDragEnd = {
                if (travel > threshold) back() else if (travel < -threshold) next()
                travel = 0f
            },
        ) { change, amount -> travel += amount; change.consume() }
    }
}

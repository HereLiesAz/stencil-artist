package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import kotlin.test.Test
import kotlin.test.assertTrue

/** A number is set by sliding: a drag along the slider changes it. */
class SliderFieldTest {
    @Test fun draggingAlongTheSliderRaisesTheNumber() {
        var value = 0f
        val scene = ImageComposeScene(360, 120, Density(1f)) {
            MaterialTheme { Box(Modifier.fillMaxSize()) { SliderField("Detail", "0", value, 0f..100f) { value = it } } }
        }
        try {
            var time = 0L
            fun frame() { time += 16_000_000L; scene.render(time) }
            fun pointer(type: PointerEventType, x: Float) {
                scene.sendPointerEvent(type, Offset(x, 34f), timeMillis = time / 1_000_000L)
                frame()
            }
            frame()
            pointer(PointerEventType.Press, 30f)
            for (x in 60..300 step 30) pointer(PointerEventType.Move, x.toFloat())
            pointer(PointerEventType.Release, 300f)
            assertTrue(value > 50f, "value after dragging right: $value")
        } finally {
            scene.close()
        }
    }
}

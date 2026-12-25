package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * A scrub field is changed by dragging its number sideways, and a finger stops at the screen's edge. The number
 * must therefore never sit against the right edge, or an increase has less travel than a decrease.
 * The field is rendered off screen and the painted pixels are measured.
 */
class ScrubRoomTest {
    @Test fun aScrubFieldKeepsRoomToItsRightToDragAnIncrease() {
        val width = 360
        val height = 120
        val scene = ImageComposeScene(width, height, Density(1f)) {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color.Black, onPrimary = Color.White)) {
                Box(Modifier.fillMaxSize().background(Color.White)) { ScrubField("Detail", "5", 5f, 0f..10f) {} }
            }
        }
        try {
            val bitmap = Bitmap.makeFromImage(scene.render())
            val inked = (0 until width).filter { x -> (0 until height).any { y -> bitmap.getColor(x, y) != -1 } }
            assertTrue(inked.isNotEmpty(), "the field painted nothing")
            val room = width - 1 - inked.last()
            assertTrue(room >= 64, "room to drag right must be at least 64dp, is $room")
        } finally {
            scene.close()
        }
    }
}

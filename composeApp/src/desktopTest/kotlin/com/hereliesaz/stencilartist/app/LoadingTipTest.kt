package com.hereliesaz.stencilartist.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A tip appears once the app has been working a moment, and not before. */
class LoadingTipTest {
    @Test fun aTipStaysUpAsLongAsItTakesToRead() {
        assertEquals(2_300L, tipHoldMillis("Be  robot."))
        assertEquals(5_500L, tipHoldMillis("one two three four five six seven eight nine ten"))
    }

    @Test fun aTipShowsAfterAMomentOfWork() {
        val scene = ImageComposeScene(780, 700, Density(2f)) {
            MaterialTheme(darkColorScheme()) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    LoadingTip(true, Modifier.align(Alignment.Center))
                }
            }
        }
        try {
            var time = 0L
            fun frame(): java.awt.image.BufferedImage {
                time += 100_000_000L
                return scene.render(time).toComposeImageBitmap().toAwtImage()
            }
            fun lit(image: java.awt.image.BufferedImage) = (0 until image.width).any { x -> (image.getRGB(x, 350) and 255) > 150 } ||
                (300 until 400).any { y -> (0 until image.width).any { (image.getRGB(it, y) and 255) > 150 } }
            assertTrue(!lit(frame()), "nothing straight away")
            var shown = frame()
            repeat(30) { Thread.sleep(40); shown = frame() }
            assertTrue(lit(shown), "a tip after a moment")
            ImageIO.write(shown, "png", File("build/loading-tip.png"))
        } finally {
            scene.close()
        }
    }
}

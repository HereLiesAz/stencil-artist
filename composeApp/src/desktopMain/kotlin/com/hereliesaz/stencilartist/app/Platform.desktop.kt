package com.hereliesaz.stencilartist.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.hereliesaz.stencilartist.core.RgbaImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import java.io.FilenameFilter
import javax.imageio.ImageIO
import kotlin.math.max

/** Formats the JVM can read without extra libraries. WebP and HEIC are not among them. */
private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "gif", "bmp", "wbmp")
private val IMAGE_FILTER = FilenameFilter { _, name -> name.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS }

/** No other app hands this platform a picture. */
@Composable
actual fun rememberIncomingImage(onPicked: (RgbaImage) -> Unit, onError: (String) -> Unit) = Unit

@Composable
actual fun rememberImagePicker(onPicked: (RgbaImage) -> Unit, onError: (String) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val picked = rememberUpdatedState(onPicked)
    val failed = rememberUpdatedState(onError)
    return remember(scope) {
        {
            scope.launch {
                val file = chooseFileToOpen("Open image", IMAGE_FILTER) ?: return@launch
                val image = withContext(Dispatchers.IO) { runCatching { decode(file) }.getOrNull() }
                if (image != null) picked.value(image) else failed.value("Couldn't open that image. PNG, JPEG, GIF and BMP files work.")
            }
        }
    }
}

/** Reads [file] upright, no larger than [MAX_WORKING_EDGE], as straight-alpha ARGB. Null if it is not an image the JVM reads. */
private fun decode(file: File): RgbaImage? {
    val source = ImageIO.read(file) ?: return null
    var width = source.width
    var height = source.height
    val longest = max(width, height)
    val scale = if (longest > MAX_WORKING_EDGE) MAX_WORKING_EDGE.toDouble() / longest else 1.0
    val targetWidth = max(1, (width * scale).toInt())
    val targetHeight = max(1, (height * scale).toInt())
    // Drawing into ARGB also normalises indexed, grey and CMYK-ish sources.
    val argb = BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_ARGB)
    val graphics = argb.createGraphics()
    try {
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        if (scale < 1.0) {
            // Area averaging keeps a heavily reduced photograph from aliasing.
            val reduced = source.getScaledInstance(targetWidth, targetHeight, java.awt.Image.SCALE_AREA_AVERAGING)
            graphics.drawImage(reduced, 0, 0, null)
        } else {
            graphics.drawImage(source, 0, 0, null)
        }
    } finally {
        graphics.dispose()
    }
    width = targetWidth
    height = targetHeight
    // getRGB is straight (un-premultiplied) ARGB, which is what the pipeline takes.
    val pixels = argb.getRGB(0, 0, width, height, null, 0, width)
    val orientation = if (file.extension.lowercase() in setOf("jpg", "jpeg")) ExifOrientation.read(file) else 1
    return ExifOrientation.apply(pixels, width, height, orientation)
}

actual fun argbToImageBitmap(pixels: IntArray, width: Int, height: Int): ImageBitmap {
    require(pixels.size >= width * height) { "Fewer pixels than width x height" }
    // Little-endian ints hold B, G, R, A in memory order: Skia's BGRA_8888, straight (unpremultiplied) alpha.
    val bytes = ByteArray(width * height * 4)
    for (i in 0 until width * height) {
        val p = pixels[i]
        bytes[i * 4] = p.toByte()
        bytes[i * 4 + 1] = (p ushr 8).toByte()
        bytes[i * 4 + 2] = (p ushr 16).toByte()
        bytes[i * 4 + 3] = (p ushr 24).toByte()
    }
    val bitmap = Bitmap()
    bitmap.allocPixels(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL))
    check(bitmap.installPixels(bytes)) { "Could not build the image" }
    return org.jetbrains.skia.Image.makeFromBitmap(bitmap).toComposeImageBitmap()
}

/** Opt in with the STENCIL_PERF environment variable or `-Dstencilartist.perf=true`. */
internal actual fun stencilPerformanceEnabled(): Boolean =
    System.getenv("STENCIL_PERF") != null || System.getProperty("stencilartist.perf") == "true"

/** Numeric and categorical diagnostics only, on the process's standard error. */
internal actual fun reportStencilPerformance(record: String) {
    System.err.println("StencilPerf $record")
}

/** Development runs (`-Dstencilartist.strict=true`, set by the Gradle run task) fail fast on a Convey violation; installed builds log it. */
@Composable
internal actual fun conveyStrictMode(): Boolean = remember { System.getProperty("stencilartist.strict") == "true" }

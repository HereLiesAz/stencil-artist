package com.hereliesaz.stencilartist.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO

@Composable
actual fun rememberFileSaver(): FileSaver {
    val scope = rememberCoroutineScope()
    return remember(scope) { DialogSaver(scope) }
}

/** The system's own "save as" dialog; the user picks where the file goes. */
private class DialogSaver(private val scope: CoroutineScope) : FileSaver {
    override fun save(file: ExportFile, isCurrent: () -> Boolean, onResult: (Boolean) -> Unit) {
        scope.launch {
            if (!isCurrent()) { onResult(false); return@launch }
            val target = chooseFileToSave("Save ${file.name}", file.name)
            if (target == null || !isCurrent()) {
                onResult(false)
                return@launch
            }
            val failure = withContext(Dispatchers.IO) { runCatching { writeAtomically(target, file.bytes) }.exceptionOrNull() }
            if (failure is CancellationException) throw failure
            onResult(failure == null)
        }
    }
}

/** Whether [name] is one of the archives the share actions make. */
internal fun isShareableArchive(name: String): Boolean = name.endsWith(".stencilpack") || name.endsWith(".fux")

/**
 * A desktop has no share sheet, so "send" is the same save dialog: the user puts the file where Graffux can
 * open it (GraffitiXR takes only the Graffux project, .fux).
 */
@Composable
actual fun rememberStencilPackSharer(): StencilPackSharer = remember {
    object : StencilPackSharer {
        override suspend fun share(file: ExportFile, isCurrent: () -> Boolean) {
            require(isShareableArchive(file.name)) { "Only StencilPack and Graffux project archives can be shared here" }
            check(isCurrent()) { "The stencil changed before sharing. Share it again." }
            val target = chooseFileToSave("Save ${file.name}", file.name) ?: return
            check(isCurrent()) { "The stencil changed before sharing. Share it again." }
            withContext(Dispatchers.IO) { writeAtomically(target, file.bytes) }
        }
    }
}

actual fun encodePng(pixels: IntArray, width: Int, height: Int): ByteArray {
    val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
    // setRGB takes straight ARGB, and the PNG writer keeps it straight.
    image.setRGB(0, 0, width, height, pixels, 0, width)
    val output = ByteArrayOutputStream()
    check(ImageIO.write(image, "png", output)) { "PNG encoding failed" }
    return output.toByteArray()
}

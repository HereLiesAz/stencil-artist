package com.hereliesaz.stencilartist.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.FilenameFilter

/**
 * The operating system's own open dialog (AWT's [FileDialog] is native on Windows and macOS and GTK on Linux).
 * It blocks until the user answers, so it runs off the UI thread. Returns the chosen file, or null if the user backed out.
 */
internal suspend fun chooseFileToOpen(title: String, filter: FilenameFilter? = null): File? = withContext(Dispatchers.IO) {
    val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD)
    if (filter != null) dialog.filenameFilter = filter
    try {
        dialog.isVisible = true
        val name = dialog.file ?: return@withContext null
        File(dialog.directory.orEmpty(), name)
    } finally {
        dialog.dispose()
    }
}

/** The operating system's own save dialog, offering [suggestedName]. Returns where to write, or null if the user backed out. */
internal suspend fun chooseFileToSave(title: String, suggestedName: String): File? = withContext(Dispatchers.IO) {
    val dialog = FileDialog(null as Frame?, title, FileDialog.SAVE)
    dialog.file = suggestedName
    try {
        dialog.isVisible = true
        val name = dialog.file ?: return@withContext null
        File(dialog.directory.orEmpty(), name)
    } finally {
        dialog.dispose()
    }
}

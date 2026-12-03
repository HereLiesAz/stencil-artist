package com.hereliesaz.stencilartist.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.io.File

@Composable
actual fun rememberKeyValueStore(): KeyValueStore = remember { FileStore(DesktopPaths.folder(DesktopPaths.data, "settings")) }

/**
 * One small file per key in the user's data folder. (java.util.prefs caps a value at 8 kB and keeps
 * its data in the registry or a hidden file; the learned barcodes can outgrow that.) Never throws.
 */
private class FileStore(private val directory: File) : KeyValueStore {
    private fun fileFor(key: String) = File(directory, buildString {
        for (c in key) {
            if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '-' || c == '_' || c == '.') append(c)
            else append('%').append("%04x".format(c.code))
        }
    })

    override fun get(key: String): String? = try {
        fileFor(key).takeIf { it.isFile }?.readText()
    } catch (_: Exception) {
        null
    }

    override fun put(key: String, value: String) {
        try {
            writeAtomically(fileFor(key), value.encodeToByteArray())
        } catch (_: Exception) {
        }
    }
}

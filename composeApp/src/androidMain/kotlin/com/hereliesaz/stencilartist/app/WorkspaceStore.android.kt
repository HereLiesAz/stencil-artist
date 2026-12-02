package com.hereliesaz.stencilartist.app

import android.util.AtomicFile
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.io.FileNotFoundException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val workspaceFileLock = Mutex()
private const val PREFIX = "stencil-workspace-"

@Composable
internal actual fun rememberWorkspaceStore(): WorkspaceStore {
    val context = LocalContext.current.applicationContext
    return remember(context) { AndroidWorkspaceStore(context.noBackupFilesDir) }
}

/** No backup/cloud upload; AtomicFile retains the last complete write on interrupted writes. */
private class AndroidWorkspaceStore(private val directory: File) : WorkspaceStore {
    /** MAIN keeps the original file name so checkpoints written before named entries are still read. */
    private fun fileFor(name: String): File = File(directory, when (name) {
        WorkspaceNames.MAIN -> "stencil-workspace-v1"
        else -> PREFIX + name.filter { it.isLetterOrDigit() || it == '-' || it == '.' || it == '_' }
    })

    override suspend fun read(name: String): String? = withContext(Dispatchers.IO) {
        workspaceFileLock.withLock {
            val file = AtomicFile(fileFor(name))
            try { file.readFully().decodeToString() }
            catch (missing: FileNotFoundException) {
                if (file.baseFile.exists()) throw missing else null
            }
        }
    }

    override suspend fun write(name: String, value: String) = withContext(Dispatchers.IO) {
        workspaceFileLock.withLock {
            val file = AtomicFile(fileFor(name))
            val stream = file.startWrite()
            try { stream.write(value.encodeToByteArray()); file.finishWrite(stream) }
            catch (error: Throwable) { file.failWrite(stream); throw error }
        }
    }

    override suspend fun delete(name: String) = withContext(Dispatchers.IO) {
        workspaceFileLock.withLock { AtomicFile(fileFor(name)).delete() }
    }

    override suspend fun names(): List<String> = withContext(Dispatchers.IO) {
        workspaceFileLock.withLock {
            directory.list().orEmpty()
                .filter { it.startsWith(PREFIX + WorkspaceNames.SOURCE_PREFIX) && !it.endsWith(".new") && !it.endsWith(".bak") }
                .map { it.removePrefix(PREFIX) }
        }
    }
}

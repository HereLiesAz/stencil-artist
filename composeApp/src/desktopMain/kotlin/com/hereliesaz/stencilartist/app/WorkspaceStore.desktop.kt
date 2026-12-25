package com.hereliesaz.stencilartist.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

internal val workspaceFileLock = Mutex()
private const val PREFIX = "stencil-workspace-"

@Composable
internal actual fun rememberWorkspaceStore(): WorkspaceStore =
    remember { DesktopWorkspaceStore(DesktopPaths.folder(DesktopPaths.data, "workspace")) }

/** Local files in the user's data folder, each replaced atomically; nothing is uploaded or synced. */
internal class DesktopWorkspaceStore(private val directory: File) : WorkspaceStore {
    private fun fileFor(name: String) =
        File(directory, PREFIX + name.filter { it.isLetterOrDigit() || it == '-' || it == '.' || it == '_' })

    override suspend fun read(name: String): String? = withContext(Dispatchers.IO) {
        workspaceFileLock.withLock { fileFor(name).takeIf { it.isFile }?.readBytes()?.decodeToString() }
    }

    override suspend fun write(name: String, value: String) = DesktopLifecycle.writing {
        withContext(Dispatchers.IO) {
            workspaceFileLock.withLock { writeAtomically(fileFor(name), value.encodeToByteArray()) }
        }
    }

    override suspend fun delete(name: String) = withContext(Dispatchers.IO) {
        workspaceFileLock.withLock { fileFor(name).delete(); Unit }
    }

    override suspend fun names(): List<String> = withContext(Dispatchers.IO) {
        workspaceFileLock.withLock {
            directory.list().orEmpty()
                .filter { it.startsWith(PREFIX + WorkspaceNames.SOURCE_PREFIX) && !it.endsWith(".tmp") }
                .map { it.removePrefix(PREFIX) }
        }
    }
}

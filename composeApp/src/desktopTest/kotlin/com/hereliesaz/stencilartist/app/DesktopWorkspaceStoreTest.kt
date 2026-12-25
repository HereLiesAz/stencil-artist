package com.hereliesaz.stencilartist.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class DesktopWorkspaceStoreTest {
    @Test fun exitWaitsForAWorkspaceWriteThatIsStillRunning() = runBlocking {
        val folder = createTempDirectory("stencil-workspace").toFile()
        try {
            val store = DesktopWorkspaceStore(folder)
            workspaceFileLock.lock() // The write below cannot finish until this is released.
            val write = launch(Dispatchers.Default) { store.write("main", "work") }
            delay(100)
            val exit = async(Dispatchers.Default) { DesktopLifecycle.saveBeforeExit() }
            delay(1500) // Well past the drain's minimum wait.
            val left = exit.isCompleted
            workspaceFileLock.unlock()
            exit.await()
            write.join()
            assertFalse(left, "exit did not wait for the write")
            assertEquals("work", store.read("main"))
        } finally {
            folder.deleteRecursively()
        }
    }
}

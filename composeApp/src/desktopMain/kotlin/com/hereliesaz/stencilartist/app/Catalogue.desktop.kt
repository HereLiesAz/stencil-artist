package com.hereliesaz.stencilartist.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
actual fun rememberCatalogueLoader(): CatalogueLoader = remember { ResourceCatalogueLoader }

/** Reads from the app's classpath, where `models/` is packaged (see composeApp/build.gradle.kts). */
private object ResourceCatalogueLoader : CatalogueLoader {
    override suspend fun readBytes(fileName: String): ByteArray = withContext(Dispatchers.IO) {
        val loader = Thread.currentThread().contextClassLoader ?: ResourceCatalogueLoader::class.java.classLoader
        val stream = loader.getResourceAsStream("models/$fileName") ?: throw CatalogueUnavailableException()
        stream.use { it.readBytes() }
    }
}

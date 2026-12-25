package com.hereliesaz.stencilartist.app

import androidx.compose.runtime.Composable

/** Names of the entries a [WorkspaceStore] holds. Source images are `source-<key>` (see [WorkspaceCodec.sourceKey]). */
internal object WorkspaceNames {
    /** The editing checkpoint. Kept at the original storage location so existing saves are still found. */
    const val MAIN = "main"
    /** The last checkpoint that could not be read, kept so it is never silently overwritten. */
    const val UNREADABLE = "main-unreadable"
    const val SOURCE_PREFIX = "source-"
    fun source(key: String) = SOURCE_PREFIX + key
    /** The projects gallery's index, and per saved version its checkpoint and thumbnail (see [ProjectLibrary]). */
    const val LIBRARY = "library-index"
    /** Where an index that could not be read is kept before a new one is started over it. */
    const val LIBRARY_UNREADABLE = "library-index-unreadable"
    /** The largest version number ever handed out, so versions can be looked for when no index can name them. */
    const val LIBRARY_HIGHEST = "library-highest"
    fun version(id: String) = "version-$id"
    fun thumb(id: String) = "thumb-$id"
    /** A gallery version whose checkpoint could not be decoded, retained verbatim before the error is reported. */
    fun unreadableVersion(id: String) = "version-$id-unreadable"
}

/**
 * Local-only named entries, each written atomically; failures are reported rather than silently dropped.
 * The small, frequently-changing checkpoint and the large, rarely-changing source image are separate entries.
 */
internal interface WorkspaceStore {
    suspend fun read(name: String = WorkspaceNames.MAIN): String?
    suspend fun write(name: String, value: String)
    suspend fun delete(name: String)
    /** The source-image entries only; every other entry has to be read by its name. */
    suspend fun names(): List<String>
}

@Composable
internal expect fun rememberWorkspaceStore(): WorkspaceStore

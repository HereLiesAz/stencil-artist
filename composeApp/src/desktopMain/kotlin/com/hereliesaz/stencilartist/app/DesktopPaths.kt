package com.hereliesaz.stencilartist.app

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Where the desktop app keeps its files: the user's own data and cache folders, never the install folder. */
internal object DesktopPaths {
    private const val FOLDER = "StencilArtist"

    private val os = System.getProperty("os.name").orEmpty().lowercase()
    private val home = File(System.getProperty("user.home") ?: ".")

    private fun env(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }

    private val titleCaseFolder get() = "win" in os || "mac" in os

    /** Saved work, settings and imported models. */
    val data: File by lazy {
        val base = when {
            "win" in os -> env("LOCALAPPDATA")?.let(::File) ?: File(home, "AppData/Local")
            "mac" in os -> File(home, "Library/Application Support")
            else -> env("XDG_DATA_HOME")?.let(::File) ?: File(home, ".local/share")
        }
        File(base, if (titleCaseFolder) FOLDER else "stencil-artist").apply { mkdirs() }
    }

    /** Downloaded models: it can be deleted and fetched again. */
    val cache: File by lazy {
        val base = when {
            "win" in os -> env("LOCALAPPDATA")?.let(::File) ?: File(home, "AppData/Local")
            "mac" in os -> File(home, "Library/Caches")
            else -> env("XDG_CACHE_HOME")?.let(::File) ?: File(home, ".cache")
        }
        File(base, if (titleCaseFolder) FOLDER else "stencil-artist").apply { mkdirs() }
    }

    fun folder(parent: File, name: String): File = File(parent, name).apply { mkdirs() }
}

/** Writes [bytes] to [target] so a reader sees the old file or the new one, never half of either. */
internal fun writeAtomically(target: File, bytes: ByteArray) {
    target.parentFile?.mkdirs()
    val temporary = File.createTempFile(target.name + ".", ".tmp", target.parentFile)
    try {
        temporary.writeBytes(bytes)
        moveAtomically(temporary, target)
    } finally {
        temporary.delete()
    }
}

/** Renames [from] over [to] in one step where the file system allows it. */
internal fun moveAtomically(from: File, to: File) {
    try {
        Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
        Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

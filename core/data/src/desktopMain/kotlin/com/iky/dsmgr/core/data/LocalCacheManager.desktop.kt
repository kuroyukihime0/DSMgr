package com.iky.dsmgr.core.data

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path

private fun desktopPhotosCacheDir(): File =
    File(System.getProperty("user.home"), ".dsmgr/cache/photos")

private fun isCoilJournalMetaFile(name: String): Boolean =
    name == "journal" || name == "journal.tmp" || name == "journal.bkp"

private fun directorySizeBytes(dir: File, skipJournalMeta: Boolean): Long {
    val path = dir.toPath()
    if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(path)) return 0L
    if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
        return if (skipJournalMeta && isCoilJournalMetaFile(dir.name)) 0L else dir.length()
    }
    var total = 0L
    val children = dir.listFiles() ?: return 0L
    for (child in children) {
        total += directorySizeBytes(child, skipJournalMeta)
    }
    return total
}

internal fun deletePathSafelyNoFollow(path: Path) {
    if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return
    if (Files.isSymbolicLink(path) || !Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
        runCatching { Files.deleteIfExists(path) }
        return
    }
    runCatching {
        Files.list(path).use { stream ->
            stream.forEach { child -> deletePathSafelyNoFollow(child) }
        }
    }
    runCatching { Files.deleteIfExists(path) }
}

internal fun clearDirectoryContentsSafelyNoFollow(
    dir: File,
    protectedPaths: Set<String> = emptySet(),
) {
    val dirPath = dir.toPath()
    if (
        !Files.exists(dirPath, LinkOption.NOFOLLOW_LINKS) ||
        Files.isSymbolicLink(dirPath) ||
        !Files.isDirectory(dirPath, LinkOption.NOFOLLOW_LINKS)
    ) {
        return
    }
    val children = dir.listFiles() ?: return
    for (child in children) {
        val childPath = child.toPath()
        val normalized = childPath.toAbsolutePath().normalize().toString()
        val canonical = if (Files.isSymbolicLink(childPath)) null else runCatching { child.canonicalPath }.getOrNull()
        if (normalized in protectedPaths || (canonical != null && canonical in protectedPaths)) {
            continue
        }
        deletePathSafelyNoFollow(childPath)
    }
}

internal actual fun platformCalculateCacheBytes(): Long =
    directorySizeBytes(desktopPhotosCacheDir(), skipJournalMeta = true) +
        directorySizeBytes(desktopMediaPreviewCacheDir(), skipJournalMeta = false) +
        directorySizeBytes(desktopUpdatesCacheDir(), skipJournalMeta = false)

internal actual fun platformClearCacheDirectories(clearPhotosDirDirectly: Boolean) {
    clearDirectoryContentsSafelyNoFollow(desktopMediaPreviewCacheDir())
    clearDirectoryContentsSafelyNoFollow(
        dir = desktopUpdatesCacheDir(),
        protectedPaths = protectedDesktopUpdatePaths(),
    )
    if (!clearPhotosDirDirectly) return
    clearDirectoryContentsSafelyNoFollow(desktopPhotosCacheDir())
}

package com.iky.dsmgr.core.data

import java.io.File
import java.nio.file.Files

private fun desktopPhotosCacheDir(): File =
    File(System.getProperty("user.home"), ".dsmgr/cache/photos")

private fun isCoilJournalMetaFile(name: String): Boolean =
    name == "journal" || name == "journal.tmp" || name == "journal.bkp"

private fun directorySizeBytes(dir: File, skipJournalMeta: Boolean): Long {
    if (!dir.exists() || runCatching { Files.isSymbolicLink(dir.toPath()) }.getOrDefault(false)) return 0L
    if (dir.isFile) {
        return if (skipJournalMeta && isCoilJournalMetaFile(dir.name)) 0L else dir.length()
    }
    var total = 0L
    val children = dir.listFiles() ?: return 0L
    for (child in children) {
        total += directorySizeBytes(child, skipJournalMeta)
    }
    return total
}

internal actual fun platformCalculateCacheBytes(): Long =
    directorySizeBytes(desktopPhotosCacheDir(), skipJournalMeta = true)

internal actual fun platformClearCacheDirectories(clearPhotosDirDirectly: Boolean) {
    if (!clearPhotosDirDirectly) return
    val dir = desktopPhotosCacheDir()
    if (!dir.exists() || !dir.isDirectory) return
    val children = dir.listFiles() ?: return
    for (child in children) {
        runCatching { child.deleteRecursively() }
    }
}

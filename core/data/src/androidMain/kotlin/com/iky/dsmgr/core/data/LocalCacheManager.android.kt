package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.security.AndroidSecurityContext
import java.io.File

private const val PHOTOS_CACHE_DIR_NAME = "dsmgr_photos_cache"
private const val UPDATES_CACHE_DIR_NAME = "updates"
private const val MEDIA_PREVIEW_CACHE_DIR_NAME = "media_preview"

private fun isCoilJournalMetaFile(name: String): Boolean =
    name == "journal" || name == "journal.tmp" || name == "journal.bkp"

private fun directorySizeBytes(dir: File, skipJournalMeta: Boolean): Long {
    if (!dir.exists()) return 0L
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

private fun deleteDirectoryContents(
    dir: File,
    protectedPaths: Set<String> = emptySet(),
) {
    if (!dir.exists() || !dir.isDirectory) return
    val children = dir.listFiles() ?: return
    for (child in children) {
        val canonical = runCatching { child.canonicalPath }.getOrDefault(child.absolutePath)
        if (canonical !in protectedPaths) {
            runCatching { child.deleteRecursively() }
        }
    }
}

internal actual fun platformCalculateCacheBytes(): Long {
    val context = runCatching { AndroidSecurityContext.requireContext() }.getOrNull() ?: return 0L
    val photosDir = File(context.cacheDir, PHOTOS_CACHE_DIR_NAME)
    val updatesDir = File(context.cacheDir, UPDATES_CACHE_DIR_NAME)
    val mediaPreviewDir = File(context.cacheDir, MEDIA_PREVIEW_CACHE_DIR_NAME)
    return directorySizeBytes(photosDir, skipJournalMeta = true) +
        directorySizeBytes(updatesDir, skipJournalMeta = false) +
        directorySizeBytes(mediaPreviewDir, skipJournalMeta = false)
}

internal actual fun platformClearCacheDirectories(clearPhotosDirDirectly: Boolean) {
    val context = runCatching { AndroidSecurityContext.requireContext() }.getOrNull() ?: return
    if (clearPhotosDirDirectly) {
        deleteDirectoryContents(File(context.cacheDir, PHOTOS_CACHE_DIR_NAME))
    }
    deleteDirectoryContents(File(context.cacheDir, MEDIA_PREVIEW_CACHE_DIR_NAME))
    deleteDirectoryContents(
        dir = File(context.cacheDir, UPDATES_CACHE_DIR_NAME),
        protectedPaths = protectedAndroidUpdatePaths(),
    )
}

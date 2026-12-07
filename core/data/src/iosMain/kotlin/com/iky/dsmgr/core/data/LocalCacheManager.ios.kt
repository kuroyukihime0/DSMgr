package com.iky.dsmgr.core.data

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.autoreleasepool
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSFileType
import platform.Foundation.NSFileTypeRegular
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUserDomainMask

private fun iosPrimaryPhotosCacheDirectory(): String {
    val cachesDir = NSSearchPathForDirectoriesInDomains(
        directory = NSCachesDirectory,
        domainMask = NSUserDomainMask,
        expandTilde = true,
    ).firstOrNull()?.toString()?.trimEnd('/')
    return if (!cachesDir.isNullOrBlank()) {
        "$cachesDir/dsmgr_photos_cache"
    } else {
        "${NSTemporaryDirectory().trimEnd('/')}/dsmgr_photos_cache"
    }
}

private fun iosFallbackPhotosCacheDirectory(): String? {
    val primary = iosPrimaryPhotosCacheDirectory()
    val tmpDir = NSTemporaryDirectory().trimEnd('/')
    if (tmpDir.isBlank()) return null
    val fallback = "$tmpDir/dsmgr_photos_cache"
    return fallback.takeIf { it != primary }
}

private fun iosUpdatesCacheDirectory(): String =
    "${NSTemporaryDirectory().trimEnd('/')}/dsmgr_updates"

private fun isCoilJournalMetaFile(path: String): Boolean {
    val name = path.substringAfterLast('/')
    return name == "journal" || name == "journal.tmp" || name == "journal.bkp"
}

@OptIn(ExperimentalForeignApi::class)
private fun iosDirectorySizeBytes(dirPath: String, skipJournalMeta: Boolean): Long {
    val fm = NSFileManager.defaultManager
    if (!fm.fileExistsAtPath(dirPath)) return 0L
    val subpaths = fm.subpathsOfDirectoryAtPath(dirPath, error = null) ?: return 0L
    var total = 0L
    for (entry in subpaths) {
        autoreleasepool {
            val rel = entry?.toString() ?: return@autoreleasepool
            if (skipJournalMeta && isCoilJournalMetaFile(rel)) return@autoreleasepool
            val fullPath = "$dirPath/$rel"
            val attrs = fm.attributesOfItemAtPath(fullPath, error = null) ?: return@autoreleasepool
            if (attrs[NSFileType] != NSFileTypeRegular) return@autoreleasepool
            val sizeNum = attrs[NSFileSize] as? NSNumber ?: return@autoreleasepool
            total += sizeNum.longLongValue
        }
    }
    return total
}

@OptIn(ExperimentalForeignApi::class)
private fun iosDeleteDirectoryContents(
    dirPath: String,
    protectedPaths: Set<String> = emptySet(),
) {
    val fm = NSFileManager.defaultManager
    if (!fm.fileExistsAtPath(dirPath)) return
    val children = fm.contentsOfDirectoryAtPath(dirPath, error = null) ?: return
    for (entry in children) {
        val name = entry?.toString() ?: continue
        val fullPath = "$dirPath/$name"
        if (fullPath !in protectedPaths) {
            runCatching { fm.removeItemAtPath(fullPath, error = null) }
        }
    }
}

internal actual fun platformCalculateCacheBytes(): Long {
    var total = iosDirectorySizeBytes(iosPrimaryPhotosCacheDirectory(), skipJournalMeta = true)
    iosFallbackPhotosCacheDirectory()?.let { fallback ->
        total += iosDirectorySizeBytes(fallback, skipJournalMeta = true)
    }
    total += iosDirectorySizeBytes(iosUpdatesCacheDirectory(), skipJournalMeta = false)
    total += iosDirectorySizeBytes(iosMediaPreviewCacheDirectory(), skipJournalMeta = false)
    return total
}

internal actual fun platformClearCacheDirectories(clearPhotosDirDirectly: Boolean) {
    if (clearPhotosDirDirectly) {
        iosDeleteDirectoryContents(iosPrimaryPhotosCacheDirectory())
    }
    // Always clean any stale fallback photos cache directory not owned by active Coil DiskCache
    iosFallbackPhotosCacheDirectory()?.let { fallback ->
        iosDeleteDirectoryContents(fallback)
    }
    iosDeleteDirectoryContents(iosMediaPreviewCacheDirectory())
    iosDeleteDirectoryContents(
        dirPath = iosUpdatesCacheDirectory(),
        protectedPaths = protectedIosExportDirPaths(),
    )
}

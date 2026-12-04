package com.iky.dsmgr.feature.photos

import coil3.PlatformContext
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask

internal actual fun photosDiskCacheDirectory(context: PlatformContext): Path {
    val cachesDir = NSSearchPathForDirectoriesInDomains(
        directory = NSCachesDirectory,
        domainMask = NSUserDomainMask,
        expandTilde = true,
    ).firstOrNull()?.toString()
    return if (!cachesDir.isNullOrBlank()) {
        "$cachesDir/dsmgr_photos_cache".toPath()
    } else {
        FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "dsmgr_photos_cache"
    }
}

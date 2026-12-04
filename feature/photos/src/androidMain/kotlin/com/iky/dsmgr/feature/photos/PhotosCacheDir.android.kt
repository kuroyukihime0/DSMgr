package com.iky.dsmgr.feature.photos

import coil3.PlatformContext
import okio.Path
import okio.Path.Companion.toPath

internal actual fun photosDiskCacheDirectory(context: PlatformContext): Path {
    val dir = context.cacheDir.resolve("dsmgr_photos_cache").apply { mkdirs() }
    return dir.absolutePath.toPath()
}

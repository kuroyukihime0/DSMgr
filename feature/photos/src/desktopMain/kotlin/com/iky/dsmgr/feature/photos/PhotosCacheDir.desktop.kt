package com.iky.dsmgr.feature.photos

import coil3.PlatformContext
import okio.Path
import okio.Path.Companion.toPath
import java.io.File

internal actual fun photosDiskCacheDirectory(context: PlatformContext): Path {
    val dir = File(System.getProperty("user.home"), ".dsmgr/cache/photos").apply { mkdirs() }
    return dir.absolutePath.toPath()
}

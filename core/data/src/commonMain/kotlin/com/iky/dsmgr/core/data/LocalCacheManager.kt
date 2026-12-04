package com.iky.dsmgr.core.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile

object AppCacheManager {
    private val clearMutex = Mutex()

    @Volatile
    private var photosCacheClearHook: (() -> Unit)? = null

    fun registerPhotosCacheClearHook(hook: () -> Unit) {
        photosCacheClearHook = hook
    }

    suspend fun calculateCacheSizeBytes(): Long = withContext(ioDispatcher) {
        runCatching { platformCalculateCacheBytes() }.getOrDefault(0L).coerceAtLeast(0L)
    }

    suspend fun clearAllCaches(
        photosRepository: PhotosRepository? = null,
    ): Long = clearMutex.withLock {
        withContext(ioDispatcher) {
            val hook = photosCacheClearHook
            val clearedViaHook = if (hook != null) {
                runCatching { hook() }.isSuccess
            } else {
                false
            }
            runCatching { photosRepository?.clearSessionCache() }
            runCatching {
                platformClearCacheDirectories(clearPhotosDirDirectly = !clearedViaHook)
            }
            runCatching { platformCalculateCacheBytes() }.getOrDefault(0L).coerceAtLeast(0L)
        }
    }
}

internal expect fun platformCalculateCacheBytes(): Long

internal expect fun platformClearCacheDirectories(clearPhotosDirDirectly: Boolean)

package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.model.AppPlatform
import io.ktor.client.HttpClient

expect fun currentPlatform(): AppPlatform

expect fun currentAppVersion(): String

expect fun currentEpochMillis(): Long

expect val supportsInAppUpdateInstall: Boolean

expect fun openExternalUrl(url: String): Boolean

expect suspend fun downloadAndInstallUpdate(
    httpClient: HttpClient,
    downloadUrl: String,
    fileName: String,
    onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
): Result<Unit>

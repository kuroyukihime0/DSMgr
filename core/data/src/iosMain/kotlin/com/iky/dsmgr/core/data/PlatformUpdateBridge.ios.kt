package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.model.AppPlatform
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.timeout
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSFileHandle
import platform.Foundation.NSFileManager
import platform.Foundation.NSLock
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.fileHandleForWritingAtPath
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.coroutines.resume

actual fun currentPlatform(): AppPlatform = AppPlatform.IOS

actual fun currentAppVersion(): String =
    (NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String)
        ?.takeIf { it.isNotBlank() }
        ?: DsmgrBuildInfo.VERSION_NAME

actual fun currentEpochMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()

actual val supportsInAppUpdateInstall: Boolean = true

actual fun openExternalUrl(url: String): Boolean {
    val nsUrl = NSURL.URLWithString(url) ?: return false
    dispatch_async(dispatch_get_main_queue()) {
        UIApplication.sharedApplication.openURL(
            url = nsUrl,
            options = emptyMap<Any?, Any>(),
            completionHandler = null,
        )
    }
    return true
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual suspend fun downloadAndInstallUpdate(
    httpClient: HttpClient,
    downloadUrl: String,
    fileName: String,
    onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
): Result<Unit> = withContext(ioDispatcher) {
    val safeName = sanitizeDownloadFileName(fileName.ifBlank { "DSMgr-update.ipa" })
    val updatesDir = "${NSTemporaryDirectory().trimEnd('/')}/dsmgr_updates"
    val runDir = "$updatesDir/${currentEpochMillis()}"
    val partPath = "$runDir/$safeName.part"
    val ipaPath = "$runDir/$safeName"
    val fileManager = NSFileManager.defaultManager
    var handedToPicker = false
    withExportLock { activeDownloadDirPaths.add(runDir) }

    try {
        val dirOk = fileManager.createDirectoryAtPath(
            path = runDir,
            withIntermediateDirectories = true,
            attributes = null,
            error = null,
        )
        if (!dirOk && !fileManager.fileExistsAtPath(runDir)) {
            error("Failed to create updates directory: $runDir")
        }
        // Clean up stale cached .ipa/.part files and directories from previous update runs, skipping active exports/downloads
        val protectedPaths = protectedIosExportDirPaths() + runDir
        runCatching {
            val existing = fileManager.contentsOfDirectoryAtPath(updatesDir, error = null)
            existing?.forEach { entry ->
                val name = entry?.toString() ?: return@forEach
                val fullPath = "$updatesDir/$name"
                if (fullPath !in protectedPaths) {
                    fileManager.removeItemAtPath(fullPath, error = null)
                }
            }
        }
        if (fileManager.fileExistsAtPath(partPath)) {
            fileManager.removeItemAtPath(partPath, error = null)
        }
        if (!fileManager.createFileAtPath(partPath, contents = null, attributes = null)) {
            error("Failed to create temp update file: $partPath")
        }
        val handle = NSFileHandle.fileHandleForWritingAtPath(partPath)
            ?: error("Failed to open update file handle: $partPath")

        try {
            httpClient.prepareGet(downloadUrl) {
                timeout {
                    requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
                }
            }.execute { response ->
                if (!response.status.isSuccess()) {
                    error("HTTP ${response.status.value} ${response.status.description}")
                }
                val totalBytes = response.contentLength() ?: -1L
                val channel = response.bodyAsChannel()
                val buffer = ByteArray(16 * 1024)
                var downloaded = 0L
                var lastReportedBytes = 0L
                var lastReportedMs = currentEpochMillis()
                onProgress(0L, totalBytes)

                while (true) {
                    val read = channel.readAvailable(buffer, 0, buffer.size)
                    if (read < 0) break
                    if (read > 0) {
                        autoreleasepool {
                            val data = buffer.usePinned { pinned ->
                                NSData.create(bytes = pinned.addressOf(0), length = read.toULong())
                            }
                            if (!handle.writeData(data, error = null)) {
                                error("Failed to write IPA chunk")
                            }
                        }
                        downloaded += read
                        val now = currentEpochMillis()
                        if (now - lastReportedMs >= 100L || downloaded - lastReportedBytes >= 131_072L) {
                            onProgress(downloaded, totalBytes)
                            lastReportedMs = now
                            lastReportedBytes = downloaded
                        }
                    }
                }
                if (downloaded != lastReportedBytes) {
                    onProgress(downloaded, totalBytes)
                }
            }
        } finally {
            runCatching { handle.closeAndReturnError(null) }
        }

        if (fileManager.fileExistsAtPath(ipaPath)) {
            fileManager.removeItemAtPath(ipaPath, error = null)
        }
        if (!fileManager.moveItemAtPath(partPath, toPath = ipaPath, error = null)) {
            error("Failed to finalize downloaded IPA file")
        }

        val presented = presentIosDocumentExporter(ipaPath, runDir)
        if (!presented) {
            error("Unable to present iOS Files exporter")
        }
        handedToPicker = true
        Result.success(Unit)
    } catch (t: Throwable) {
        runCatching { fileManager.removeItemAtPath(partPath, error = null) }
        if (!handedToPicker && !hasActiveExportDelegateForDir(runDir)) {
            runCatching { fileManager.removeItemAtPath(runDir, error = null) }
        }
        if (t is CancellationException) throw t
        Result.failure(t)
    } finally {
        withExportLock { activeDownloadDirPaths.remove(runDir) }
    }
}

private val exportStateLock = NSLock()
private val activeExportDelegates = mutableSetOf<IosExportPickerDelegate>()
private val activeDownloadDirPaths = mutableSetOf<String>()

private inline fun <T> withExportLock(block: () -> T): T {
    exportStateLock.lock()
    return try {
        block()
    } finally {
        exportStateLock.unlock()
    }
}

internal fun protectedIosExportDirPaths(): Set<String> = withExportLock {
    buildSet {
        activeExportDelegates.forEach { add(it.tempDirPath) }
        addAll(activeDownloadDirPaths)
    }
}

private fun hasActiveExportDelegateForDir(dirPath: String): Boolean = withExportLock {
    activeExportDelegates.any { it.tempDirPath == dirPath }
}

@OptIn(ExperimentalForeignApi::class)
private class IosExportPickerDelegate(
    val tempDirPath: String,
) : NSObject(), UIDocumentPickerDelegateProtocol {

    private var cleanedUp = false

    fun cleanup() {
        val shouldRemove = withExportLock {
            if (cleanedUp) {
                false
            } else {
                cleanedUp = true
                activeExportDelegates.remove(this)
                true
            }
        }
        if (shouldRemove) {
            runCatching {
                NSFileManager.defaultManager.removeItemAtPath(tempDirPath, error = null)
            }
        }
    }

    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentsAtURLs: List<*>,
    ) {
        cleanup()
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        cleanup()
    }
}

private suspend fun presentIosDocumentExporter(filePath: String, tempDirPath: String): Boolean =
    suspendCancellableCoroutine { cont ->
        var cancelled = false
        var presentedPicker: UIDocumentPickerViewController? = null
        var activeDelegate: IosExportPickerDelegate? = null

        cont.invokeOnCancellation {
            val pickerToDismiss: UIDocumentPickerViewController?
            val delegateToClean: IosExportPickerDelegate?
            withExportLock {
                cancelled = true
                pickerToDismiss = presentedPicker
                delegateToClean = activeDelegate
                presentedPicker = null
                activeDelegate = null
            }
            if (pickerToDismiss != null) {
                dispatch_async(dispatch_get_main_queue()) {
                    pickerToDismiss.dismissViewControllerAnimated(false) {
                        delegateToClean?.cleanup()
                    }
                    if (pickerToDismiss.presentingViewController == null) {
                        delegateToClean?.cleanup()
                    }
                }
            } else {
                delegateToClean?.cleanup()
            }
        }

        dispatch_async(dispatch_get_main_queue()) {
            val isCancelledNow = withExportLock { cancelled }
            if (isCancelledNow || !cont.isActive) return@dispatch_async
            val topController = findTopViewController()
            if (topController == null || topController.presentedViewController != null || topController.isBeingDismissed()) {
                if (cont.isActive) cont.resume(false)
                return@dispatch_async
            }
            val fileUrl = NSURL.fileURLWithPath(filePath)
            val picker = UIDocumentPickerViewController(
                forExportingURLs = listOf(fileUrl),
                asCopy = true,
            )
            val delegate = IosExportPickerDelegate(tempDirPath)
            val abortedAfterCreate = withExportLock {
                if (cancelled) {
                    true
                } else {
                    presentedPicker = picker
                    activeDelegate = delegate
                    activeExportDelegates.add(delegate)
                    false
                }
            }
            if (abortedAfterCreate) return@dispatch_async
            picker.delegate = delegate
            picker.shouldShowFileExtensions = true
            topController.presentViewController(picker, animated = true) {
                val cancelledDuringPresent = withExportLock { cancelled }
                if (cancelledDuringPresent) {
                    picker.dismissViewControllerAnimated(false) {
                        delegate.cleanup()
                    }
                    if (picker.presentingViewController == null) {
                        delegate.cleanup()
                    }
                    return@presentViewController
                }
                if (picker.presentingViewController == null) {
                    delegate.cleanup()
                    if (cont.isActive) cont.resume(false)
                } else {
                    if (cont.isActive) cont.resume(true)
                }
            }
        }
    }

private fun findTopViewController(): UIViewController? {
    val windowScenes = UIApplication.sharedApplication.connectedScenes
        .filterIsInstance<UIWindowScene>()
    val activeScenes = windowScenes.filter { it.activationState == UISceneActivationStateForegroundActive }
    val candidates = (activeScenes.ifEmpty { windowScenes })
        .flatMap { it.windows.filterIsInstance<UIWindow>() }
    val window = candidates.firstOrNull { it.isKeyWindow() } ?: candidates.firstOrNull()
    var current = window?.rootViewController
    while (current?.presentedViewController != null) {
        current = current.presentedViewController
    }
    return current
}

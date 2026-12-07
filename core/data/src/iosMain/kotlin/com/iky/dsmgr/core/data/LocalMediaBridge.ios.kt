package com.iky.dsmgr.core.data

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGRectMake
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.play
import platform.AVKit.AVPlayerViewController
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileHandle
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSLock
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.fileHandleForWritingAtPath
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.darwin.DISPATCH_QUEUE_PRIORITY_DEFAULT
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_global_queue
import platform.darwin.dispatch_get_main_queue
import platform.posix.memcpy
import kotlin.coroutines.resume

private val mediaPickerLock = NSLock()
private val activeImportDelegates = mutableSetOf<IosImportPickerDelegate>()

internal fun iosMediaPreviewCacheDirectory(): String {
    val caches = NSSearchPathForDirectoriesInDomains(
        NSCachesDirectory,
        NSUserDomainMask,
        true,
    ).firstOrNull()?.toString()?.trimEnd('/')
    return if (!caches.isNullOrBlank()) {
        "$caches/media_preview"
    } else {
        "${NSTemporaryDirectory().trimEnd('/')}/media_preview"
    }
}

@OptIn(ExperimentalForeignApi::class)
private class IosImportPickerDelegate(
    private val onResult: (List<PickedLocalFile>) -> Unit,
) : NSObject(), UIDocumentPickerDelegateProtocol {
    private var completed = false
    private var didReceiveCallback = false

    fun hasReceivedCallback(): Boolean {
        mediaPickerLock.lock()
        return try {
            didReceiveCallback
        } finally {
            mediaPickerLock.unlock()
        }
    }

    fun isCompleted(): Boolean {
        mediaPickerLock.lock()
        return try {
            completed
        } finally {
            mediaPickerLock.unlock()
        }
    }

    fun finish(files: List<PickedLocalFile>) {
        mediaPickerLock.lock()
        val alreadyDone = completed
        if (!alreadyDone) {
            completed = true
            activeImportDelegates.remove(this)
        }
        mediaPickerLock.unlock()
        if (!alreadyDone) {
            onResult(files)
        }
    }

    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentsAtURLs: List<*>,
    ) {
        mediaPickerLock.lock()
        didReceiveCallback = true
        mediaPickerLock.unlock()
        val urls = didPickDocumentsAtURLs.filterIsInstance<NSURL>()
        if (urls.isEmpty()) {
            finish(emptyList())
            return
        }
        // Perform size check and file read off the main thread inside autoreleasepool to avoid UI freeze / OOM
        dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u)) {
            val results = mutableListOf<PickedLocalFile>()
            var cumulativeBytes = 0L
            for (url in urls) {
                if (isCompleted()) {
                    url.path?.let { p -> runCatching { NSFileManager.defaultManager.removeItemAtPath(p, error = null) } }
                    continue
                }
                autoreleasepool {
                    val accessed = url.startAccessingSecurityScopedResource()
                    val path = url.path
                    try {
                        val fm = NSFileManager.defaultManager
                        if (path != null) {
                            val attrs = fm.attributesOfItemAtPath(path, error = null)
                            val fileSize = (attrs?.get(NSFileSize) as? NSNumber)?.longLongValue
                            if (fileSize != null && (fileSize > MAX_PICKED_UPLOAD_BYTES || cumulativeBytes + fileSize > MAX_BATCH_PICKED_UPLOAD_BYTES)) {
                                return@autoreleasepool
                            }
                        }
                        val data = NSData.dataWithContentsOfURL(url)
                        val dataLen = data?.length?.toLong() ?: 0L
                        if (data != null && dataLen <= MAX_PICKED_UPLOAD_BYTES && cumulativeBytes + dataLen <= MAX_BATCH_PICKED_UPLOAD_BYTES) {
                            val len = data.length.toInt()
                            val bytes = ByteArray(len)
                            if (len > 0) {
                                bytes.usePinned { pinned ->
                                    memcpy(pinned.addressOf(0), data.bytes, data.length)
                                }
                            }
                            cumulativeBytes += len.toLong()
                            val fileName = sanitizeDownloadFileName(url.lastPathComponent ?: "upload.bin")
                            results.add(PickedLocalFile(name = fileName, bytes = bytes))
                        }
                    } finally {
                        if (accessed) url.stopAccessingSecurityScopedResource()
                        if (path != null) {
                            runCatching { NSFileManager.defaultManager.removeItemAtPath(path, error = null) }
                        }
                    }
                }
            }
            finish(results)
        }
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        mediaPickerLock.lock()
        didReceiveCallback = true
        mediaPickerLock.unlock()
        finish(emptyList())
    }
}

actual suspend fun pickLocalFileForUpload(): PickedLocalFile? =
    pickIosLocalFiles(allowMultiple = false).firstOrNull()

actual suspend fun pickLocalFilesForUpload(): List<PickedLocalFile> =
    pickIosLocalFiles(allowMultiple = true)

private suspend fun pickIosLocalFiles(allowMultiple: Boolean): List<PickedLocalFile> = suspendCancellableCoroutine { cont ->
    var cancelled = false
    var presentedPicker: UIDocumentPickerViewController? = null
    var activeDelegate: IosImportPickerDelegate? = null

    cont.invokeOnCancellation {
        val delegateToFinish: IosImportPickerDelegate?
        val pickerToDismiss: UIDocumentPickerViewController?
        mediaPickerLock.lock()
        try {
            cancelled = true
            delegateToFinish = activeDelegate
            pickerToDismiss = presentedPicker
        } finally {
            mediaPickerLock.unlock()
        }
        delegateToFinish?.finish(emptyList())
        if (pickerToDismiss != null) {
            dispatch_async(dispatch_get_main_queue()) {
                pickerToDismiss.dismissViewControllerAnimated(false, completion = null)
            }
        }
    }

    dispatch_async(dispatch_get_main_queue()) {
        val isCancelledNow = run {
            mediaPickerLock.lock()
            try { cancelled } finally { mediaPickerLock.unlock() }
        }
        if (isCancelledNow || !cont.isActive) return@dispatch_async
        val topController = findMediaTopViewController()
        if (topController == null || topController.presentedViewController != null || topController.isBeingDismissed()) {
            if (cont.isActive) cont.resume(emptyList())
            return@dispatch_async
        }
        val picker = UIDocumentPickerViewController(
            forOpeningContentTypes = listOf(UTTypeItem),
            asCopy = true,
        )
        val delegate = IosImportPickerDelegate { picked ->
            if (cont.isActive) cont.resume(picked)
        }
        val abortedAfterCreate = run {
            mediaPickerLock.lock()
            try {
                if (cancelled) {
                    true
                } else {
                    presentedPicker = picker
                    activeDelegate = delegate
                    activeImportDelegates.add(delegate)
                    false
                }
            } finally {
                mediaPickerLock.unlock()
            }
        }
        if (abortedAfterCreate) return@dispatch_async
        picker.delegate = delegate
        picker.allowsMultipleSelection = allowMultiple
        topController.presentViewController(picker, animated = true) {
            if (picker.presentingViewController == null && !delegate.hasReceivedCallback()) {
                delegate.finish(emptyList())
            }
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
actual suspend fun openLocalMediaWithSystemPlayer(filePath: String, mimeType: String): Boolean =
    suspendCancellableCoroutine { cont ->
        if (!NSFileManager.defaultManager.fileExistsAtPath(filePath)) {
            if (cont.isActive) cont.resume(false)
            return@suspendCancellableCoroutine
        }
        dispatch_async(dispatch_get_main_queue()) {
            if (!cont.isActive) return@dispatch_async
            val topController = findMediaTopViewController()
            if (topController == null || topController.presentedViewController != null || topController.isBeingDismissed()) {
                if (cont.isActive) cont.resume(false)
                return@dispatch_async
            }
            val url = NSURL.fileURLWithPath(filePath)
            val player = AVPlayer.playerWithURL(url)
            val playerController = AVPlayerViewController().apply {
                this.player = player
            }
            topController.presentViewController(playerController, animated = true) {
                player.play()
                if (cont.isActive) cont.resume(true)
            }
        }
    }

@OptIn(ExperimentalForeignApi::class)
actual suspend fun shareOrOpenLocalFile(filePath: String): Boolean =
    suspendCancellableCoroutine { cont ->
        if (!NSFileManager.defaultManager.fileExistsAtPath(filePath)) {
            if (cont.isActive) cont.resume(false)
            return@suspendCancellableCoroutine
        }
        dispatch_async(dispatch_get_main_queue()) {
            if (!cont.isActive) return@dispatch_async
            val topController = findMediaTopViewController()
            if (topController == null || topController.presentedViewController != null || topController.isBeingDismissed()) {
                if (cont.isActive) cont.resume(false)
                return@dispatch_async
            }
            val url = NSURL.fileURLWithPath(filePath)
            val activityVc = UIActivityViewController(
                activityItems = listOf(url),
                applicationActivities = null,
            )
            activityVc.popoverPresentationController?.apply {
                sourceView = topController.view
                topController.view.bounds.useContents {
                    sourceRect = CGRectMake(size.width / 2.0, size.height / 2.0, 1.0, 1.0)
                }
                permittedArrowDirections = 0u
            }
            topController.presentViewController(activityVc, animated = true) {
                if (cont.isActive) cont.resume(true)
            }
        }
    }

@OptIn(ExperimentalForeignApi::class)
actual fun openMediaPreviewCacheSink(fileName: String): DownloadedFileSink {
    val dir = iosMediaPreviewCacheDirectory()
    val fileManager = NSFileManager.defaultManager
    fileManager.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null)
    val safeName = sanitizeDownloadFileName(fileName)
    val targetPath = "$dir/$safeName"
    val partPath = "$dir/$safeName.${currentEpochMillis()}.part"
    if (fileManager.fileExistsAtPath(partPath)) {
        fileManager.removeItemAtPath(partPath, error = null)
    }
    if (!fileManager.createFileAtPath(partPath, contents = null, attributes = null)) {
        error("Failed to create cache file: $partPath")
    }
    val handle = NSFileHandle.fileHandleForWritingAtPath(partPath)
        ?: error("Failed to open cache file for writing: $partPath")

    return object : DownloadedFileSink {
        override fun write(bytes: ByteArray, length: Int) {
            if (length <= 0) return
            autoreleasepool {
                val data = bytes.usePinned { pinned ->
                    NSData.create(bytes = pinned.addressOf(0), length = length.toULong())
                }
                if (!handle.writeData(data, error = null)) {
                    error("Failed to write cached media chunk")
                }
            }
        }

        override fun commit(): String {
            handle.closeAndReturnError(null)
            if (fileManager.fileExistsAtPath(targetPath)) {
                fileManager.removeItemAtPath(targetPath, error = null)
            }
            if (!fileManager.moveItemAtPath(partPath, toPath = targetPath, error = null)) {
                error("Failed to finalize cached media file: $targetPath")
            }
            return targetPath
        }

        override fun abort() {
            handle.closeAndReturnError(null)
            runCatching { fileManager.removeItemAtPath(partPath, error = null) }
        }
    }
}

private fun findMediaTopViewController(): UIViewController? {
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

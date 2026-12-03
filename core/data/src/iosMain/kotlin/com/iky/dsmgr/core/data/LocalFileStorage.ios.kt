package com.iky.dsmgr.core.data

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import platform.Foundation.NSData
import platform.Foundation.NSFileHandle
import platform.Foundation.NSFileManager
import platform.Foundation.NSHomeDirectory
import platform.Foundation.create
import platform.Foundation.fileHandleForWritingAtPath

actual val ioDispatcher: CoroutineDispatcher = Dispatchers.Default

@OptIn(ExperimentalForeignApi::class)
actual fun openDownloadedFileSink(fileName: String): DownloadedFileSink {
    val safeName = sanitizeDownloadFileName(fileName)
    val dirPath = "${NSHomeDirectory()}/Documents/DSMgr"
    val fileManager = NSFileManager.defaultManager
    val created = fileManager.createDirectoryAtPath(
        path = dirPath,
        withIntermediateDirectories = true,
        attributes = null,
        error = null,
    )
    if (!created && !fileManager.fileExistsAtPath(dirPath)) {
        error("Failed to create download directory: $dirPath")
    }
    val filePath = "$dirPath/$safeName"
    if (!fileManager.createFileAtPath(filePath, contents = null, attributes = null)) {
        error("Failed to create file: $filePath")
    }
    val handle = NSFileHandle.fileHandleForWritingAtPath(filePath)
        ?: error("Failed to open file handle: $filePath")
    return object : DownloadedFileSink {
        override fun write(buffer: ByteArray, length: Int) {
            if (length <= 0) return
            val data = buffer.usePinned { pinned ->
                NSData.create(bytes = pinned.addressOf(0), length = length.toULong())
            }
            if (!handle.writeData(data, error = null)) {
                error("Failed to write chunk to file: $filePath")
            }
        }

        override fun commit(): String {
            handle.closeAndReturnError(null)
            return filePath
        }

        override fun abort() {
            runCatching { handle.closeAndReturnError(null) }
            runCatching { fileManager.removeItemAtPath(filePath, error = null) }
        }
    }
}

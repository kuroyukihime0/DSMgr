package com.iky.dsmgr.core.data

import kotlinx.cinterop.BooleanVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import platform.Foundation.NSData
import platform.Foundation.NSFileHandle
import platform.Foundation.NSFileManager
import platform.Foundation.NSHomeDirectory
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.fileHandleForWritingAtPath
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile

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
            kotlinx.cinterop.autoreleasepool {
                val data = buffer.usePinned { pinned ->
                    NSData.create(bytes = pinned.addressOf(0), length = length.toULong())
                }
                if (!handle.writeData(data, error = null)) {
                    error("Failed to write chunk to file: $filePath")
                }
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

private fun resolveIosPrivatePath(relativePath: String): Pair<String, String> {
    require(!relativePath.contains('\\') && !relativePath.contains('\u0000')) {
        "Invalid private data path: $relativePath"
    }
    val rawSegments = relativePath.trimStart('/').split('/')
    require(rawSegments.isNotEmpty() && rawSegments.all { it.isNotBlank() && it != "." && it != ".." }) {
        "Invalid private data path: $relativePath"
    }
    val baseDir = "${NSHomeDirectory()}/Library/Application Support/DSMgr"
    val fullPath = "$baseDir/${rawSegments.joinToString("/")}"
    val parentDir = fullPath.substringBeforeLast('/')
    return parentDir to fullPath
}

@OptIn(ExperimentalForeignApi::class)
actual fun readPrivateDataFile(relativePath: String): String? = runCatching {
    val (_, fullPath) = resolveIosPrivatePath(relativePath)
    val fm = NSFileManager.defaultManager
    val isRegularFile = memScoped {
        val isDir = alloc<BooleanVar>()
        val exists = fm.fileExistsAtPath(fullPath, isDirectory = isDir.ptr)
        exists && !isDir.value
    }
    if (!isRegularFile) return null
    NSString.stringWithContentsOfFile(fullPath, encoding = NSUTF8StringEncoding, error = null) as? String
}.getOrNull()

@OptIn(ExperimentalForeignApi::class)
actual fun writePrivateDataFile(relativePath: String, content: String) {
    val (parentDir, fullPath) = resolveIosPrivatePath(relativePath)
    val fm = NSFileManager.defaultManager
    if (!fm.fileExistsAtPath(parentDir)) {
        val created = fm.createDirectoryAtPath(
            path = parentDir,
            withIntermediateDirectories = true,
            attributes = null,
            error = null,
        )
        if (!created && !fm.fileExistsAtPath(parentDir)) {
            error("Failed to create private data directory: $parentDir")
        }
    }
    val bytes = content.encodeToByteArray()
    val data = if (bytes.isEmpty()) {
        NSData()
    } else {
        bytes.usePinned { pinned ->
            NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
        }
    }
    val ok = data.writeToFile(fullPath, atomically = true)
    if (!ok) {
        error("Failed to write private data file: $fullPath")
    }
}

@OptIn(ExperimentalForeignApi::class)
actual fun deletePrivateDataFile(relativePath: String) {
    runCatching {
        val (_, fullPath) = resolveIosPrivatePath(relativePath)
        val fm = NSFileManager.defaultManager
        val isRegularFile = memScoped {
            val isDir = alloc<BooleanVar>()
            val exists = fm.fileExistsAtPath(fullPath, isDirectory = isDir.ptr)
            exists && !isDir.value
        }
        if (isRegularFile) {
            fm.removeItemAtPath(fullPath, error = null)
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
actual fun resolvePrivateDataFilePath(relativePath: String): String {
    val (parentDir, fullPath) = resolveIosPrivatePath(relativePath)
    val fm = NSFileManager.defaultManager
    if (!fm.fileExistsAtPath(parentDir)) {
        val created = fm.createDirectoryAtPath(
            path = parentDir,
            withIntermediateDirectories = true,
            attributes = null,
            error = null,
        )
        if (!created && !fm.fileExistsAtPath(parentDir)) {
            error("Failed to create private data directory: $parentDir")
        }
    }
    return fullPath
}

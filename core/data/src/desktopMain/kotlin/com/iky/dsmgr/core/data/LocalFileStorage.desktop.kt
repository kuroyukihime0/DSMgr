package com.iky.dsmgr.core.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.io.File
import java.io.FileOutputStream

actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

actual fun openDownloadedFileSink(fileName: String): DownloadedFileSink {
    val safeName = sanitizeDownloadFileName(fileName)
    val dir = File(File(System.getProperty("user.home"), "Downloads"), "DSMgr")
    if (!dir.exists() && !dir.mkdirs()) {
        error("Failed to create download directory: ${dir.absolutePath}")
    }
    val target = File(dir, safeName)
    val out = FileOutputStream(target)
    return object : DownloadedFileSink {
        override fun write(buffer: ByteArray, length: Int) {
            out.write(buffer, 0, length)
        }

        override fun commit(): String {
            out.flush()
            out.close()
            return target.absolutePath
        }

        override fun abort() {
            runCatching { out.close() }
            runCatching { target.delete() }
        }
    }
}

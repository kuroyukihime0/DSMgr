package com.iky.dsmgr.core.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.FileOutputStream
import javax.swing.SwingUtilities
import kotlin.coroutines.resume

internal fun desktopMediaPreviewCacheDir(): File =
    File(System.getProperty("user.home"), ".dsmgr/cache/media_preview")

actual suspend fun pickLocalFileForUpload(): PickedLocalFile? {
    val file = suspendCancellableCoroutine<File?> { cont ->
        var dialogRef: FileDialog? = null
        cont.invokeOnCancellation {
            SwingUtilities.invokeLater { runCatching { dialogRef?.dispose() } }
        }
        SwingUtilities.invokeLater {
            if (!cont.isActive) return@invokeLater
            val selected = runCatching {
                val dialog = FileDialog(null as Frame?, "Select File", FileDialog.LOAD)
                dialogRef = dialog
                dialog.isVisible = true
                val dir = dialog.directory
                val name = dialog.file
                dialog.dispose()
                if (dir != null && name != null) File(dir, name) else null
            }.getOrNull()
            if (cont.isActive) cont.resume(selected)
        }
    } ?: return null

    return withContext(Dispatchers.IO) {
        if (!file.isFile || file.length() > MAX_PICKED_UPLOAD_BYTES) return@withContext null
        runCatching {
            PickedLocalFile(
                name = sanitizeDownloadFileName(file.name),
                bytes = file.readBytes(),
            )
        }.getOrNull()
    }
}

actual suspend fun openLocalMediaWithSystemPlayer(filePath: String, mimeType: String): Boolean =
    withContext(Dispatchers.IO) {
        runCatching {
            val file = File(filePath)
            if (!file.exists() || !Desktop.isDesktopSupported()) return@runCatching false
            Desktop.getDesktop().open(file)
            true
        }.getOrDefault(false)
    }

actual suspend fun shareOrOpenLocalFile(filePath: String): Boolean =
    openLocalMediaWithSystemPlayer(filePath, "*/*")

actual fun openMediaPreviewCacheSink(fileName: String): DownloadedFileSink {
    val dir = desktopMediaPreviewCacheDir().apply { mkdirs() }
    val safeName = sanitizeDownloadFileName(fileName)
    val target = File(dir, safeName)
    val part = File(dir, "$safeName.${System.nanoTime()}.part")
    val stream = FileOutputStream(part)
    return object : DownloadedFileSink {
        override fun write(bytes: ByteArray, length: Int) {
            stream.write(bytes, 0, length)
        }

        override fun commit(): String {
            stream.flush()
            stream.close()
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            return target.absolutePath
        }

        override fun abort() {
            runCatching { stream.close() }
            runCatching { part.delete() }
        }
    }
}

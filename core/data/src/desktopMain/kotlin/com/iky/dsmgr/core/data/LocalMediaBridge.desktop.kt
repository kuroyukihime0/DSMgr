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

actual suspend fun pickLocalFileForUpload(): PickedLocalFile? =
    pickLocalFilesInternal(allowMultiple = false).firstOrNull()

actual suspend fun pickLocalFilesForUpload(): List<PickedLocalFile> =
    pickLocalFilesInternal(allowMultiple = true)

private suspend fun pickLocalFilesInternal(allowMultiple: Boolean): List<PickedLocalFile> {
    val files = suspendCancellableCoroutine<List<File>> { cont ->
        var dialogRef: FileDialog? = null
        cont.invokeOnCancellation {
            SwingUtilities.invokeLater { runCatching { dialogRef?.dispose() } }
        }
        SwingUtilities.invokeLater {
            if (!cont.isActive) return@invokeLater
            val selected = runCatching {
                val dialog = FileDialog(null as Frame?, "Select File", FileDialog.LOAD)
                dialog.isMultipleMode = allowMultiple
                dialogRef = dialog
                dialog.isVisible = true
                val chosen = dialog.files?.toList().orEmpty().ifEmpty {
                    val dir = dialog.directory
                    val name = dialog.file
                    if (dir != null && name != null) listOf(File(dir, name)) else emptyList()
                }
                dialog.dispose()
                chosen
            }.getOrDefault(emptyList())
            if (cont.isActive) cont.resume(selected)
        }
    }
    if (files.isEmpty()) return emptyList()

    return withContext(Dispatchers.IO) {
        val results = mutableListOf<PickedLocalFile>()
        var cumulativeBytes = 0L
        for (file in files) {
            if (!file.isFile) continue
            val len = file.length()
            if (len > MAX_PICKED_UPLOAD_BYTES || cumulativeBytes + len > MAX_BATCH_PICKED_UPLOAD_BYTES) continue
            val picked = runCatching {
                PickedLocalFile(
                    name = sanitizeDownloadFileName(file.name),
                    bytes = file.readBytes(),
                )
            }.getOrNull() ?: continue
            cumulativeBytes += picked.bytes.size.toLong()
            results.add(picked)
        }
        results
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

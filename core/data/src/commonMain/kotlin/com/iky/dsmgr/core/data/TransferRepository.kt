package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.FileStationApi
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.TransferDirection
import com.iky.dsmgr.core.model.TransferStatus
import com.iky.dsmgr.core.model.TransferTask
import com.iky.dsmgr.core.model.toLocalizedMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

interface TransferRepository {
    val tasks: StateFlow<List<TransferTask>>
    suspend fun downloadFile(remotePath: String, fileName: String): TransferTask
    suspend fun uploadTextFile(destFolderPath: String, fileName: String, content: String): TransferTask
    fun clearCompleted()
}

class DefaultTransferRepository(
    private val authRepository: AuthRepository,
) : TransferRepository {
    private val _tasks = MutableStateFlow<List<TransferTask>>(emptyList())
    override val tasks: StateFlow<List<TransferTask>> = _tasks.asStateFlow()
    private val seqMutex = Mutex()
    private var seq = 0

    override suspend fun downloadFile(remotePath: String, fileName: String): TransferTask {
        val taskId = nextTaskId("dl")
        val initial = TransferTask(
            id = taskId,
            fileName = fileName,
            remotePath = remotePath,
            direction = TransferDirection.DOWNLOAD,
            status = TransferStatus.RUNNING,
        )
        _tasks.update { listOf(initial) + it }

        val client = authRepository.activeClient
        if (client == null) {
            return finishTask(initial.copy(status = TransferStatus.FAILED, errorMessage = "未登录"))
        }

        return withContext(ioDispatcher) {
            var sink: DownloadedFileSink? = null
            try {
                val res = FileStationApi(client).downloadToStream(remotePath) { buffer, length ->
                    val target = sink ?: openDownloadedFileSink(fileName).also { sink = it }
                    target.write(buffer, length)
                }
                when (res) {
                    is DsmResult.Success -> {
                        val target = sink ?: openDownloadedFileSink(fileName).also { sink = it }
                        val savedPath = target.commit()
                        sink = null
                        finishTask(
                            initial.copy(
                                status = TransferStatus.COMPLETED,
                                sizeBytes = res.data,
                                localPath = savedPath,
                            ),
                        )
                    }

                    is DsmResult.Failure -> {
                        sink?.abort()
                        sink = null
                        if (
                            res.error is com.iky.dsmgr.core.model.DsmError.SessionExpired &&
                            authRepository.activeClient === client
                        ) {
                            authRepository.handleSessionExpired()
                        }
                        finishTask(
                            initial.copy(
                                status = TransferStatus.FAILED,
                                errorMessage = res.error.toLocalizedMessage(),
                            ),
                        )
                    }
                }
            } catch (t: Throwable) {
                sink?.abort()
                if (t is CancellationException) {
                    finishTask(initial.copy(status = TransferStatus.FAILED, errorMessage = "已取消"))
                    throw t
                }
                finishTask(
                    initial.copy(
                        status = TransferStatus.FAILED,
                        errorMessage = t.message ?: "保存文件失败",
                    ),
                )
            }
        }
    }

    override suspend fun uploadTextFile(
        destFolderPath: String,
        fileName: String,
        content: String,
    ): TransferTask {
        val taskId = nextTaskId("ul")
        val bytes = content.encodeToByteArray()
        val initial = TransferTask(
            id = taskId,
            fileName = fileName,
            remotePath = "$destFolderPath/$fileName",
            direction = TransferDirection.UPLOAD,
            status = TransferStatus.RUNNING,
            sizeBytes = bytes.size.toLong(),
        )
        _tasks.update { listOf(initial) + it }

        val client = authRepository.activeClient
        if (client == null) {
            return finishTask(initial.copy(status = TransferStatus.FAILED, errorMessage = "未登录"))
        }

        return withContext(ioDispatcher) {
            try {
                when (val res = FileStationApi(client).uploadBytes(destFolderPath, fileName, bytes)) {
                    is DsmResult.Success -> finishTask(initial.copy(status = TransferStatus.COMPLETED))
                    is DsmResult.Failure -> {
                        if (
                            res.error is com.iky.dsmgr.core.model.DsmError.SessionExpired &&
                            authRepository.activeClient === client
                        ) {
                            authRepository.handleSessionExpired()
                        }
                        finishTask(
                            initial.copy(
                                status = TransferStatus.FAILED,
                                errorMessage = res.error.toLocalizedMessage(),
                            ),
                        )
                    }
                }
            } catch (t: Throwable) {
                if (t is kotlin.coroutines.cancellation.CancellationException) {
                    finishTask(initial.copy(status = TransferStatus.FAILED, errorMessage = "Cancelled"))
                    throw t
                }
                finishTask(
                    initial.copy(
                        status = TransferStatus.FAILED,
                        errorMessage = t.message ?: "Upload failed",
                    ),
                )
            }
        }
    }

    override fun clearCompleted() {
        _tasks.update { list -> list.filter { it.status == TransferStatus.RUNNING } }
    }

    private suspend fun nextTaskId(prefix: String): String = seqMutex.withLock {
        "${prefix}_${++seq}"
    }

    private fun finishTask(updated: TransferTask): TransferTask {
        _tasks.update { list -> list.map { if (it.id == updated.id) updated else it } }
        return updated
    }
}

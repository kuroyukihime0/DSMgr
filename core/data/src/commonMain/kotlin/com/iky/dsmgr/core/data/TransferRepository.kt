package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.FileStationApi
import com.iky.dsmgr.core.api.normalizeDsmFolderPath
import com.iky.dsmgr.core.model.DsmError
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
    suspend fun uploadFile(destFolderPath: String, fileName: String, bytes: ByteArray): TransferTask =
        uploadTextFile(destFolderPath, fileName, bytes.decodeToString())
    fun clearCompleted()
}

class DefaultTransferRepository(
    private val authRepository: AuthRepository,
) : TransferRepository {
    private val _tasks = MutableStateFlow<List<TransferTask>>(emptyList())
    override val tasks: StateFlow<List<TransferTask>> = _tasks.asStateFlow()
    private val seqMutex = Mutex()
    private var seq = 0
    private val sessionEpoch = MutableStateFlow(0L)

    init {
        authRepository.addSessionChangeListener {
            sessionEpoch.update { it + 1L }
            _tasks.value = emptyList()
        }
    }

    override suspend fun downloadFile(remotePath: String, fileName: String): TransferTask {
        val startEpoch = sessionEpoch.value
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
            return finishTask(initial.copy(status = TransferStatus.FAILED, errorMessage = "Not signed in"), startEpoch)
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
                            startEpoch,
                        )
                    }

                    is DsmResult.Failure -> {
                        sink?.abort()
                        sink = null
                        if (
                            res.error is DsmError.SessionExpired &&
                            authRepository.activeClient === client
                        ) {
                            authRepository.handleSessionExpired()
                        }
                        finishTask(
                            initial.copy(
                                status = TransferStatus.FAILED,
                                errorMessage = res.error.toLocalizedMessage(),
                                error = res.error,
                            ),
                            startEpoch,
                        )
                    }
                }
            } catch (t: Throwable) {
                sink?.abort()
                if (t is CancellationException) {
                    finishTask(initial.copy(status = TransferStatus.FAILED, errorMessage = "Cancelled"), startEpoch)
                    throw t
                }
                finishTask(
                    initial.copy(
                        status = TransferStatus.FAILED,
                        errorMessage = t.message ?: "Failed to save file",
                    ),
                    startEpoch,
                )
            }
        }
    }

    override suspend fun uploadTextFile(
        destFolderPath: String,
        fileName: String,
        content: String,
    ): TransferTask = uploadFile(
        destFolderPath = destFolderPath,
        fileName = fileName,
        bytes = content.encodeToByteArray(),
    )

    override suspend fun uploadFile(
        destFolderPath: String,
        fileName: String,
        bytes: ByteArray,
    ): TransferTask {
        val startEpoch = sessionEpoch.value
        val taskId = nextTaskId("ul")
        val normalizedDir = normalizeDsmFolderPath(destFolderPath)
        val displayDir = normalizedDir.orEmpty()
        val initial = TransferTask(
            id = taskId,
            fileName = fileName,
            remotePath = "$displayDir/$fileName",
            direction = TransferDirection.UPLOAD,
            status = TransferStatus.RUNNING,
            sizeBytes = bytes.size.toLong(),
        )
        _tasks.update { listOf(initial) + it }

        val client = authRepository.activeClient
        if (client == null) {
            return finishTask(initial.copy(status = TransferStatus.FAILED, errorMessage = "Not signed in"), startEpoch)
        }

        return withContext(ioDispatcher) {
            try {
                when (val res = FileStationApi(client).uploadBytes(normalizedDir ?: destFolderPath, fileName, bytes)) {
                    is DsmResult.Success -> finishTask(initial.copy(status = TransferStatus.COMPLETED), startEpoch)
                    is DsmResult.Failure -> {
                        if (
                            res.error is DsmError.SessionExpired &&
                            authRepository.activeClient === client
                        ) {
                            authRepository.handleSessionExpired()
                        }
                        finishTask(
                            initial.copy(
                                status = TransferStatus.FAILED,
                                errorMessage = res.error.toLocalizedMessage(),
                                error = res.error,
                            ),
                            startEpoch,
                        )
                    }
                }
            } catch (t: Throwable) {
                if (t is CancellationException) {
                    finishTask(initial.copy(status = TransferStatus.FAILED, errorMessage = "Cancelled"), startEpoch)
                    throw t
                }
                finishTask(
                    initial.copy(
                        status = TransferStatus.FAILED,
                        errorMessage = t.message ?: "Upload failed",
                    ),
                    startEpoch,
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

    private fun finishTask(updated: TransferTask, startEpoch: Long = sessionEpoch.value): TransferTask {
        if (sessionEpoch.value == startEpoch) {
            _tasks.update { list -> list.map { if (it.id == updated.id) updated else it } }
        }
        return updated
    }
}

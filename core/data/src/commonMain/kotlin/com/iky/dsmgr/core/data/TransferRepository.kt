package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.FileStationApi
import com.iky.dsmgr.core.model.DsmResult
import com.iky.dsmgr.core.model.TransferDirection
import com.iky.dsmgr.core.model.TransferStatus
import com.iky.dsmgr.core.model.TransferTask
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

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
    private var seq = 0

    override suspend fun downloadFile(remotePath: String, fileName: String): TransferTask {
        val taskId = "dl_${++seq}"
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

        return when (val res = FileStationApi(client).downloadBytes(remotePath)) {
            is DsmResult.Success -> {
                val savedResult = runCatching { saveDownloadedFile(fileName, res.data) }
                savedResult.fold(
                    onSuccess = { path ->
                        finishTask(
                            initial.copy(
                                status = TransferStatus.COMPLETED,
                                sizeBytes = res.data.size.toLong(),
                                localPath = path,
                            ),
                        )
                    },
                    onFailure = { err ->
                        finishTask(
                            initial.copy(
                                status = TransferStatus.FAILED,
                                errorMessage = err.message ?: "保存文件失败",
                            ),
                        )
                    },
                )
            }

            is DsmResult.Failure -> {
                finishTask(initial.copy(status = TransferStatus.FAILED, errorMessage = res.error.toString()))
            }
        }
    }

    override suspend fun uploadTextFile(
        destFolderPath: String,
        fileName: String,
        content: String,
    ): TransferTask {
        val taskId = "ul_${++seq}"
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

        return when (val res = FileStationApi(client).uploadBytes(destFolderPath, fileName, bytes)) {
            is DsmResult.Success -> finishTask(initial.copy(status = TransferStatus.COMPLETED))
            is DsmResult.Failure -> finishTask(
                initial.copy(status = TransferStatus.FAILED, errorMessage = res.error.toString()),
            )
        }
    }

    override fun clearCompleted() {
        _tasks.update { list -> list.filter { it.status == TransferStatus.RUNNING } }
    }

    private fun finishTask(updated: TransferTask): TransferTask {
        _tasks.update { list -> list.map { if (it.id == updated.id) updated else it } }
        return updated
    }
}

package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.ContainerTerminalSession
import com.iky.dsmgr.core.api.TerminalConnectionState
import com.iky.dsmgr.core.model.DockerContainer
import com.iky.dsmgr.core.model.DockerImage
import com.iky.dsmgr.core.model.DockerLogEntry
import com.iky.dsmgr.core.model.DockerProject
import com.iky.dsmgr.core.model.DsmResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TerminalCommandExecutorTest {

    private class FakeTerminalSession(
        initialState: TerminalConnectionState = TerminalConnectionState.Connected,
        private val onInput: suspend (FakeTerminalSession, String) -> Unit = { _, _ -> },
    ) : ContainerTerminalSession {
        override val containerName: String = "dsmgr-host-shell"
        override val entryCommand: String? = "/bin/sh"
        override val state: StateFlow<TerminalConnectionState> = MutableStateFlow(initialState)
        private val chunks = MutableSharedFlow<String>(extraBufferCapacity = 64)
        override val outputChunks: Flow<String> = chunks
        val sentInputs = mutableListOf<String>()
        var closed: Boolean = false

        suspend fun emit(chunk: String) {
            chunks.emit(chunk)
        }

        override suspend fun sendInput(text: String) {
            sentInputs += text
            onInput(this, text)
        }

        override suspend fun resize(rows: Int, cols: Int) {}
        override suspend fun forceAttach() {}
        override suspend fun close() {
            closed = true
        }
    }

    private fun fakeRepoWithSession(session: ContainerTerminalSession): ContainerRepository = object : ContainerRepository {
        override suspend fun listContainers() = DsmResult.Success(emptyList<DockerContainer>())
        override suspend fun start(name: String) = DsmResult.Success(Unit)
        override suspend fun stop(name: String) = DsmResult.Success(Unit)
        override suspend fun restart(name: String) = DsmResult.Success(Unit)
        override suspend fun forceStop(name: String) = DsmResult.Success(Unit)
        override suspend fun deleteContainer(name: String) = DsmResult.Success(Unit)
        override suspend fun fetchContainerDetail(name: String) = DsmResult.Success("")
        override suspend fun fetchLogs(name: String, limit: Int) = DsmResult.Success(emptyList<DockerLogEntry>())
        override fun openTerminal(containerName: String, command: String?, scope: CoroutineScope) = session
        override suspend fun listProjects() = DsmResult.Success(emptyList<DockerProject>())
        override suspend fun getProject(id: String) = DsmResult.Success(DockerProject(id, id, "", ""))
        override suspend fun createProject(name: String, sharePath: String, content: String) = DsmResult.Success(Unit)
        override suspend fun updateProject(id: String, content: String) = DsmResult.Success(Unit)
        override suspend fun startProject(id: String) = DsmResult.Success(Unit)
        override suspend fun stopProject(id: String) = DsmResult.Success(Unit)
        override suspend fun restartProject(id: String) = DsmResult.Success(Unit)
        override suspend fun buildProject(id: String) = DsmResult.Success(Unit)
        override suspend fun cleanProject(id: String) = DsmResult.Success(Unit)
        override suspend fun deleteProject(id: String) = DsmResult.Success(Unit)
        override suspend fun listImages() = DsmResult.Success(emptyList<DockerImage>())
        override suspend fun deleteImage(repository: String, tag: String) = DsmResult.Success(Unit)
        override suspend fun pullImage(repository: String, tag: String) = DsmResult.Success(Unit)
    }

    @Test
    fun normalizesCrlfWithoutDoublingBlankLinesAndEmitsStandaloneCrProgress() = runTest {
        val progress = mutableListOf<String>()
        val session = FakeTerminalSession { s, input ->
            val readyMatch = Regex("""'(__DSMGR_READY_)' '([^']+)'""").find(input)
            if (readyMatch != null) {
                s.emit("\r\n${readyMatch.groupValues[1]}${readyMatch.groupValues[2]}\r\n")
                return@FakeTerminalSession
            }
            val doneMatch = Regex("""'(__DSMGR_DONE_)' '([^']+)'""").find(input)
            if (doneMatch != null) {
                val sentinel = "${doneMatch.groupValues[1]}${doneMatch.groupValues[2]}"
                // Emit CRLF split across chunks + standalone CR progress redraws + ANSI escapes + split sentinel
                s.emit("\u001B[32mline1\u001B[0m\r")
                s.emit("\nline2\r\n")
                s.emit("Downloading 10MB\rDownloading 20MB\rStatus: Downloaded\r\n")
                s.emit("\n${sentinel.substring(0, 10)}")
                s.emit("${sentinel.substring(10)}:0\r\n")
            }
        }

        val outcome = runNonInteractiveTerminalCommand(
            containerRepository = fakeRepoWithSession(session),
            containerName = "dsmgr-host-shell",
            shell = "/bin/sh",
            command = "docker pull 'ghcr.io/iky002/ambra:latest'",
            bootstrapCommand = "exec nsenter -t 1 sh",
            timeoutMillis = 5_000L,
            onProgressLine = { progress += it },
        )

        assertEquals(0, outcome.exitCode)
        assertFalse(outcome.timedOut)
        assertEquals("line1\nline2\nDownloading 10MB\nDownloading 20MB\nStatus: Downloaded", outcome.stdout)
        assertTrue(progress.any { it.contains("Status: Downloaded") })
        assertTrue(session.closed)
    }

    @Test
    fun failsImmediatelyWhenOccupiedByOtherClient() = runTest {
        val session = FakeTerminalSession(initialState = TerminalConnectionState.OccupiedByOtherClient)
        val outcome = runNonInteractiveTerminalCommand(
            containerRepository = fakeRepoWithSession(session),
            containerName = "dsmgr-host-shell",
            shell = "/bin/sh",
            command = "echo hi",
            timeoutMillis = 5_000L,
        )
        assertNotNull(outcome.errorMessage)
        assertTrue(outcome.errorMessage!!.contains("occupied", ignoreCase = true))
        assertTrue(session.closed)
    }

    @Test
    fun cancellationSendsCtrlCAndClosesSession() = runTest {
        val commandSent = kotlinx.coroutines.CompletableDeferred<Unit>()
        val session = FakeTerminalSession { _, input ->
            if (input.contains("sleep 60")) {
                commandSent.complete(Unit)
            }
        }
        val job = async {
            runNonInteractiveTerminalCommand(
                containerRepository = fakeRepoWithSession(session),
                containerName = "dsmgr-host-shell",
                shell = "/bin/sh",
                command = "sleep 60",
                timeoutMillis = 30_000L,
            )
        }
        commandSent.await()
        delay(20L)
        job.cancel()
        runCatching { job.await() }
        assertTrue(session.sentInputs.any { it == "\u0003" }, "Expected Ctrl-C on cancellation")
        assertTrue(session.closed, "Expected session.close() on cancellation")
    }
}

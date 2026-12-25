package com.iky.dsmgr.core.data

import com.iky.dsmgr.core.api.TerminalConnectionState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal data class NonInteractiveShellOutcome(
    val exitCode: Int? = null,
    val stdout: String = "",
    val timedOut: Boolean = false,
    val errorMessage: String? = null,
)

private val TerminalAnsiEscapeRegex = Regex("""\u001B\[[0-?]*[ -/]*[@-~]|\u001B\][^\u0007\u001B]*(?:\u0007|\u001B\\)""")

/**
 * Executes a non-interactive shell command inside a Docker container (or the managed Host Shell
 * container via [bootstrapCommand]) over Synology `/docker/ws`, returning captured output and exit code.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal suspend fun runNonInteractiveTerminalCommand(
    containerRepository: ContainerRepository,
    containerName: String,
    shell: String,
    command: String,
    bootstrapCommand: String? = null,
    timeoutMillis: Long = 15_000L,
    onProgressLine: ((String) -> Unit)? = null,
): NonInteractiveShellOutcome {
    val nowMs = currentEpochMillis()
    val prefix = "__DSMGR_DONE_"
    val suffix = "${nowMs}__"
    val sentinel = "$prefix$suffix"
    val sentinelRegex = Regex("(^|\\n)${Regex.escape(sentinel)}:(-?\\d+)\\n")

    val readyPrefix = "__DSMGR_READY_"
    val readySuffix = "${nowMs}__"
    val readySentinel = "$readyPrefix$readySuffix"
    val readyRegex = Regex("(^|\\n)${Regex.escape(readySentinel)}\\n")

    val firstCmdLine = command.lineSequence().firstOrNull()?.trim().orEmpty()

    return coroutineScope {
        val session = containerRepository.openTerminal(
            containerName = containerName,
            command = shell,
            scope = this,
        ) ?: return@coroutineScope NonInteractiveShellOutcome(errorMessage = "Not connected to Synology NAS.")

        val outputMutex = Mutex()
        val maxCaptureChars = 256 * 1024
        val outputBuilder = StringBuilder()
        val lineBuffer = StringBuilder()
        val readyDeferred = CompletableDeferred<Boolean>()
        val completionDeferred = CompletableDeferred<Int?>()
        var commandStarted = false
        var completedNormally = false
        var pendingTrailingCr = false
        var lastReportedLine = ""

        fun isNoiseLine(trimmed: String): Boolean {
            if (trimmed.isEmpty()) return true
            if (trimmed.contains(prefix) || trimmed.contains(readyPrefix)) return true
            if (trimmed.contains("printf '\\n%s%s:%d\\n'") || trimmed.contains("stty -echo")) return true
            if (trimmed.startsWith("DOCKER_BIN=") || trimmed.startsWith("\"\$DOCKER_BIN\"")) return true
            if (firstCmdLine.isNotEmpty() &&
                (trimmed == firstCmdLine || trimmed.endsWith("# $firstCmdLine") || trimmed.endsWith("$ $firstCmdLine"))
            ) {
                return true
            }
            if (trimmed == "#" || trimmed == "$" || trimmed.endsWith(":/#") || trimmed.endsWith("~#")) {
                return true
            }
            return false
        }

        val collector = launch {
            try {
                session.outputChunks.collect { chunk ->
                    val stripped = TerminalAnsiEscapeRegex.replace(chunk, "")
                    var sawReady = false
                    val progressLines = mutableListOf<String>()

                    val matchCode = outputMutex.withLock {
                        // Normalize CRLF -> LF (including across chunk boundaries) while converting
                        // standalone CR (e.g. docker pull progress redraws) into LF without doubling blank lines.
                        val adjusted = if (pendingTrailingCr && stripped.startsWith('\n')) {
                            stripped.substring(1)
                        } else {
                            stripped
                        }
                        pendingTrailingCr = stripped.endsWith('\r')
                        val cleaned = adjusted.replace("\r\n", "\n").replace("\r", "\n")

                        val tailChunk = if (cleaned.length > maxCaptureChars) {
                            cleaned.takeLast(maxCaptureChars)
                        } else {
                            cleaned
                        }
                        val overflow = (outputBuilder.length + tailChunk.length) - maxCaptureChars
                        if (overflow > 0) {
                            outputBuilder.deleteRange(0, overflow.coerceAtMost(outputBuilder.length))
                        }
                        outputBuilder.append(tailChunk)
                        val scanStart = (outputBuilder.length - cleaned.length - 128).coerceAtLeast(0)
                        if (!readyDeferred.isCompleted && readyRegex.containsMatchIn(outputBuilder.substring(scanStart))) {
                            sawReady = true
                        }
                        if (commandStarted && onProgressLine != null && cleaned.isNotEmpty()) {
                            for (ch in cleaned) {
                                if (ch == '\n') {
                                    val candidate = lineBuffer.toString().trim()
                                    lineBuffer.clear()
                                    if (!isNoiseLine(candidate) && candidate != lastReportedLine) {
                                        lastReportedLine = candidate
                                        progressLines += candidate
                                    }
                                } else if (lineBuffer.length < 512) {
                                    lineBuffer.append(ch)
                                }
                            }
                        }
                        val match = sentinelRegex.find(outputBuilder, startIndex = scanStart)
                        match?.groupValues?.getOrNull(2)?.toIntOrNull()
                    }
                    if (sawReady && !readyDeferred.isCompleted) {
                        readyDeferred.complete(true)
                    }
                    if (progressLines.isNotEmpty()) {
                        onProgressLine?.invoke(progressLines.last())
                    }
                    if (matchCode != null && !completionDeferred.isCompleted) {
                        completionDeferred.complete(matchCode)
                    }
                }
            } finally {
                if (!readyDeferred.isCompleted) {
                    readyDeferred.complete(false)
                }
                if (!completionDeferred.isCompleted) {
                    completionDeferred.complete(null)
                }
            }
        }

        try {
            val finalState = withTimeoutOrNull(12_000L) {
                session.state.first {
                    it == TerminalConnectionState.Connected ||
                        it is TerminalConnectionState.Error ||
                        it is TerminalConnectionState.Closed ||
                        it is TerminalConnectionState.OccupiedByOtherClient
                }
            }
            if (finalState != TerminalConnectionState.Connected) {
                val reason = when (finalState) {
                    is TerminalConnectionState.Error -> finalState.message
                    is TerminalConnectionState.Closed -> "Terminal closed (${finalState.code ?: finalState.reason})"
                    is TerminalConnectionState.OccupiedByOtherClient ->
                        "Container terminal is currently occupied by another client."
                    else -> "Timed out connecting to container terminal"
                }
                return@coroutineScope NonInteractiveShellOutcome(errorMessage = reason)
            }

            // Allow initial shell prompt to settle.
            delay(250L)
            if (!bootstrapCommand.isNullOrBlank()) {
                session.sendInput("$bootstrapCommand\r")
                delay(200L)
                session.sendInput("stty -echo 2>/dev/null || true; printf '\\n%s%s\\n' '$readyPrefix' '$readySuffix'\r")
                val readyOk = withTimeoutOrNull(8_000L) { readyDeferred.await() }
                if (readyOk != true) {
                    val bootstrapOutput = outputMutex.withLock { outputBuilder.toString().trim().takeLast(2000) }
                    val detail = if (bootstrapOutput.isNotEmpty()) "\n$bootstrapOutput" else ""
                    val reason = if (readyOk == false) {
                        "Host shell bootstrap exited unexpectedly$detail"
                    } else {
                        "Timed out waiting for host shell bootstrap$detail"
                    }
                    return@coroutineScope NonInteractiveShellOutcome(errorMessage = reason)
                }
            } else {
                session.sendInput("stty -echo 2>/dev/null || true\r")
                delay(80L)
            }
            outputMutex.withLock {
                outputBuilder.clear()
                lineBuffer.clear()
                pendingTrailingCr = false
                commandStarted = true
            }

            // Separate command by newline (safe against trailing comments/semicolons) and split
            // the sentinel via printf format args so PTY echo never matches the sentinel regex.
            val wrapped = "$command\nprintf '\\n%s%s:%d\\n' '$prefix' '$suffix' \"\$?\"\r"
            session.sendInput(wrapped)

            val awaitedCode = withTimeoutOrNull(timeoutMillis) { completionDeferred.await() }
            val exitCode = awaitedCode ?: if (completionDeferred.isCompleted) completionDeferred.getCompleted() else null
            if (exitCode != null) completedNormally = true
            val timedOut = exitCode == null && !completionDeferred.isCompleted

            val rawOutput = outputMutex.withLock { outputBuilder.toString() }
            val sentinelMatch = sentinelRegex.find(rawOutput)
            val beforeSentinel = if (sentinelMatch != null) {
                rawOutput.substring(0, sentinelMatch.range.first)
            } else {
                rawOutput
            }
            // Strip echoed command/printf lines if PTY still echoed them back.
            val cleanLines = beforeSentinel.lines().filterNot { line ->
                val t = line.trim()
                t.contains("printf '\\n%s%s:%d\\n'") ||
                    t.contains(prefix) ||
                    t.contains("stty -echo") ||
                    (firstCmdLine.isNotEmpty() && (t == firstCmdLine || t.endsWith("# $firstCmdLine") || t.endsWith("$ $firstCmdLine")))
            }
            val cleanStdout = cleanLines.joinToString("\n").trim()
            when {
                exitCode != null -> NonInteractiveShellOutcome(exitCode = exitCode, stdout = cleanStdout)
                timedOut -> NonInteractiveShellOutcome(stdout = cleanStdout, timedOut = true)
                else -> NonInteractiveShellOutcome(
                    stdout = cleanStdout,
                    errorMessage = "Terminal session closed before command completed" +
                        if (cleanStdout.isNotEmpty()) "\n${cleanStdout.takeLast(1200)}" else "",
                )
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            NonInteractiveShellOutcome(errorMessage = "Shell execution failed: ${t.message}")
        } finally {
            withContext(NonCancellable) {
                if (commandStarted && !completedNormally) {
                    runCatching { session.sendInput("\u0003") }
                }
                collector.cancel()
                runCatching { session.close() }
            }
        }
    }
}

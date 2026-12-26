package com.iky.dsmgr.core.data.agent

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.execSQL
import com.iky.dsmgr.core.data.ioDispatcher
import com.iky.dsmgr.core.data.resolvePrivateDataFilePath
import com.iky.dsmgr.core.model.AgentApprovalMode
import com.iky.dsmgr.core.model.AgentMessage
import com.iky.dsmgr.core.model.AgentRole
import com.iky.dsmgr.core.model.AgentSessionStats
import com.iky.dsmgr.core.model.AgentToolCallRecord
import com.iky.dsmgr.core.model.AgentToolCallStatus
import com.iky.dsmgr.core.network.DsmJson
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull

@Serializable
internal data class PersistedAgentSession(
    val id: String,
    val title: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val compactionCount: Int = 0,
    val uiMessages: List<AgentMessage> = emptyList(),
    val llmHistory: List<JsonObject> = emptyList(),
    val stats: AgentSessionStats = AgentSessionStats(),
    val approvalMode: AgentApprovalMode = AgentApprovalMode.MANUAL,
)

internal data class PersistedAgentSessionIndexEntry(
    val id: String,
    val title: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val compactionCount: Int = 0,
    val messageCount: Int = 0,
    val estimatedTokens: Int = 0,
    val matchedSnippet: String? = null,
    val approvalMode: AgentApprovalMode = AgentApprovalMode.MANUAL,
)

internal data class PersistedAgentIndex(
    val activeSessionId: String? = null,
    val sessions: List<PersistedAgentSessionIndexEntry> = emptyList(),
)

/**
 * SQLite-backed multi-session store (unlimited history per NAS + cross-session search).
 * Uses system SQLite on Android/iOS and BundledSQLiteDriver on Desktop JVM, with WAL + FK cascade.
 */
internal class AgentSessionStore(
    private val dbPathProvider: () -> String = {
        resolvePrivateDataFilePath("agent_sessions/agent_sessions.db")
    },
    private val driver: SQLiteDriver = createPlatformSqliteDriver(),
) {
    private val dbMutex = Mutex()
    private var connection: SQLiteConnection? = null

    private fun requireConnectionLocked(): SQLiteConnection {
        connection?.let { return it }
        val dbPath = dbPathProvider()
        val conn = driver.open(dbPath)
        try {
            initSchema(conn)
        } catch (t: Throwable) {
            runCatching { conn.close() }
            throw t
        }
        connection = conn
        return conn
    }

    private fun initSchema(conn: SQLiteConnection) {
        runCatching { conn.execSQL("PRAGMA journal_mode = WAL;") }
        conn.execSQL("PRAGMA foreign_keys = ON;")
        conn.execSQL("PRAGMA synchronous = NORMAL;")
        conn.execSQL("PRAGMA busy_timeout = 5000;")

        conn.execSQL(
            """
            CREATE TABLE IF NOT EXISTS agent_namespace_state (
                namespace_key TEXT PRIMARY KEY NOT NULL,
                active_session_id TEXT
            );
            """.trimIndent(),
        )

        conn.execSQL(
            """
            CREATE TABLE IF NOT EXISTS agent_sessions (
                id TEXT PRIMARY KEY NOT NULL,
                namespace_key TEXT NOT NULL,
                title TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                compaction_count INTEGER NOT NULL DEFAULT 0,
                message_count INTEGER NOT NULL DEFAULT 0,
                estimated_tokens INTEGER NOT NULL DEFAULT 0,
                llm_history_json TEXT NOT NULL DEFAULT '[]',
                stats_json TEXT NOT NULL DEFAULT '{}',
                approval_mode TEXT NOT NULL DEFAULT 'MANUAL'
            );
            """.trimIndent(),
        )

        // Seamless migration for existing v1.3.0 / v1.3.1 databases lacking stats_json
        if (!hasColumn(conn, "agent_sessions", "stats_json")) {
            conn.execSQL("ALTER TABLE agent_sessions ADD COLUMN stats_json TEXT NOT NULL DEFAULT '{}';")
        }
        if (!hasColumn(conn, "agent_sessions", "approval_mode")) {
            conn.execSQL("ALTER TABLE agent_sessions ADD COLUMN approval_mode TEXT NOT NULL DEFAULT 'MANUAL';")
        }

        conn.execSQL(
            """
            CREATE INDEX IF NOT EXISTS idx_agent_sessions_ns_updated
            ON agent_sessions(namespace_key, updated_at DESC);
            """.trimIndent(),
        )

        conn.execSQL(
            """
            CREATE TABLE IF NOT EXISTS agent_messages (
                id TEXT PRIMARY KEY NOT NULL,
                session_id TEXT NOT NULL,
                namespace_key TEXT NOT NULL,
                seq INTEGER NOT NULL,
                role TEXT NOT NULL,
                text TEXT NOT NULL,
                tool_calls_json TEXT NOT NULL DEFAULT '[]',
                searchable_text TEXT NOT NULL DEFAULT '',
                error_text TEXT,
                created_at INTEGER NOT NULL,
                is_interrupted INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY(session_id) REFERENCES agent_sessions(id) ON DELETE CASCADE
            );
            """.trimIndent(),
        )

        if (!hasColumn(conn, "agent_messages", "is_interrupted")) {
            conn.execSQL("ALTER TABLE agent_messages ADD COLUMN is_interrupted INTEGER NOT NULL DEFAULT 0;")
        }

        conn.execSQL(
            """
            CREATE INDEX IF NOT EXISTS idx_agent_messages_session_seq
            ON agent_messages(session_id, seq ASC);
            """.trimIndent(),
        )

        conn.execSQL(
            """
            CREATE INDEX IF NOT EXISTS idx_agent_messages_ns
            ON agent_messages(namespace_key);
            """.trimIndent(),
        )
    }

    suspend fun loadIndex(namespaceKey: String): PersistedAgentIndex = withContext(ioDispatcher) {
        dbMutex.withLock {
            runCatching {
                val conn = requireConnectionLocked()
                val activeId = queryActiveSessionId(conn, namespaceKey)
                val entries = mutableListOf<PersistedAgentSessionIndexEntry>()
                conn.prepare(
                    """
                    SELECT id, title, created_at, updated_at, compaction_count, message_count, estimated_tokens, approval_mode
                    FROM agent_sessions
                    WHERE namespace_key = ?
                    ORDER BY updated_at DESC
                    """.trimIndent(),
                ).useStmt { stmt ->
                    stmt.bindText(1, namespaceKey)
                    while (stmt.step()) {
                        val modeRaw = if (stmt.isNull(7)) null else stmt.getText(7)
                        entries.add(
                            PersistedAgentSessionIndexEntry(
                                id = stmt.getText(0),
                                title = stmt.getText(1),
                                createdAtEpochMs = stmt.getLong(2),
                                updatedAtEpochMs = stmt.getLong(3),
                                compactionCount = stmt.getLong(4).toInt(),
                                messageCount = stmt.getLong(5).toInt(),
                                estimatedTokens = stmt.getLong(6).toInt(),
                                approvalMode = parseApprovalMode(modeRaw),
                            ),
                        )
                    }
                }
                PersistedAgentIndex(activeSessionId = activeId, sessions = entries)
            }.getOrElse { PersistedAgentIndex() }
        }
    }

    suspend fun setActiveSessionId(namespaceKey: String, sessionId: String?) = withContext(ioDispatcher) {
        dbMutex.withLock {
            runCatching {
                val conn = requireConnectionLocked()
                conn.prepare(
                    """
                    INSERT OR REPLACE INTO agent_namespace_state(namespace_key, active_session_id)
                    VALUES (?, ?)
                    """.trimIndent(),
                ).useStmt { stmt ->
                    stmt.bindText(1, namespaceKey)
                    if (sessionId == null) stmt.bindNull(2) else stmt.bindText(2, sessionId)
                    stmt.step()
                }
            }
        }
    }

    suspend fun loadSession(namespaceKey: String, sessionId: String): PersistedAgentSession? = withContext(ioDispatcher) {
        dbMutex.withLock {
            runCatching {
                val conn = requireConnectionLocked()
                var header: PersistedAgentSession? = null
                conn.prepare(
                    """
                    SELECT id, title, created_at, updated_at, compaction_count, llm_history_json, stats_json, approval_mode
                    FROM agent_sessions
                    WHERE namespace_key = ? AND id = ?
                    LIMIT 1
                    """.trimIndent(),
                ).useStmt { stmt ->
                    stmt.bindText(1, namespaceKey)
                    stmt.bindText(2, sessionId)
                    if (stmt.step()) {
                        val historyRaw = stmt.getText(5)
                        val history = runCatching {
                            DsmJson.decodeFromString(ListSerializer(JsonObject.serializer()), historyRaw)
                        }.getOrElse { emptyList() }
                        val statsRaw = if (stmt.isNull(6)) "{}" else stmt.getText(6)
                        val stats = runCatching {
                            DsmJson.decodeFromString(AgentSessionStats.serializer(), statsRaw)
                        }.getOrElse { AgentSessionStats() }
                        val modeRaw = if (stmt.isNull(7)) null else stmt.getText(7)
                        header = PersistedAgentSession(
                            id = stmt.getText(0),
                            title = stmt.getText(1),
                            createdAtEpochMs = stmt.getLong(2),
                            updatedAtEpochMs = stmt.getLong(3),
                            compactionCount = stmt.getLong(4).toInt(),
                            llmHistory = history,
                            stats = stats,
                            approvalMode = parseApprovalMode(modeRaw),
                        )
                    }
                }
                val base = header ?: return@withLock null
                val msgs = mutableListOf<AgentMessage>()
                conn.prepare(
                    """
                    SELECT id, role, text, tool_calls_json, error_text, created_at, is_interrupted
                    FROM agent_messages
                    WHERE session_id = ?
                    ORDER BY seq ASC
                    """.trimIndent(),
                ).useStmt { stmt ->
                    stmt.bindText(1, sessionId)
                    while (stmt.step()) {
                        val roleStr = stmt.getText(1)
                        val role = runCatching { AgentRole.valueOf(roleStr) }.getOrDefault(AgentRole.ASSISTANT)
                        val tcRaw = stmt.getText(3)
                        val toolCalls = runCatching {
                            DsmJson.decodeFromString(ListSerializer(AgentToolCallRecord.serializer()), tcRaw)
                        }.getOrElse { emptyList() }
                        val err = if (stmt.isNull(4)) null else stmt.getText(4)
                        msgs.add(
                            AgentMessage(
                                id = stmt.getText(0),
                                role = role,
                                text = stmt.getText(2),
                                toolCalls = toolCalls,
                                isRunning = false,
                                isInterrupted = stmt.getLong(6) != 0L,
                                errorText = err,
                                createdAtEpochMs = stmt.getLong(5),
                            ),
                        )
                    }
                }
                sanitizeSessionForStorage(base.copy(uiMessages = msgs))
            }.getOrNull()
        }
    }

    suspend fun saveSession(
        namespaceKey: String,
        session: PersistedAgentSession,
        estimatedTokens: Int,
        markAsActive: Boolean = false,
    ) = withContext(ioDispatcher) {
        dbMutex.withLock {
            runCatching {
                val conn = requireConnectionLocked()
                val clean = sanitizeSessionForStorage(session)
                val msgCount = clean.uiMessages.count { it.role != AgentRole.SYSTEM }
                val historyJson = DsmJson.encodeToString(
                    ListSerializer(JsonObject.serializer()),
                    clean.llmHistory,
                )
                val statsJson = DsmJson.encodeToString(
                    AgentSessionStats.serializer(),
                    clean.stats,
                )

                conn.execSQL("BEGIN IMMEDIATE;")
                try {
                    val effectiveTokens = if (msgCount == 0) 0L else estimatedTokens.toLong()
                    conn.prepare(
                        """
                        INSERT OR IGNORE INTO agent_sessions(
                            id, namespace_key, title, created_at, updated_at,
                            compaction_count, message_count, estimated_tokens, llm_history_json, stats_json, approval_mode
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """.trimIndent(),
                    ).useStmt { stmt ->
                        stmt.bindText(1, clean.id)
                        stmt.bindText(2, namespaceKey)
                        stmt.bindText(3, clean.title)
                        stmt.bindLong(4, clean.createdAtEpochMs)
                        stmt.bindLong(5, clean.updatedAtEpochMs)
                        stmt.bindLong(6, clean.compactionCount.toLong())
                        stmt.bindLong(7, msgCount.toLong())
                        stmt.bindLong(8, effectiveTokens)
                        stmt.bindText(9, historyJson)
                        stmt.bindText(10, statsJson)
                        stmt.bindText(11, clean.approvalMode.name)
                        stmt.step()
                    }
                    conn.prepare(
                        """
                        UPDATE agent_sessions
                        SET title = ?, updated_at = ?, compaction_count = ?,
                            message_count = ?, estimated_tokens = ?, llm_history_json = ?, stats_json = ?, approval_mode = ?
                        WHERE id = ?
                        """.trimIndent(),
                    ).useStmt { stmt ->
                        stmt.bindText(1, clean.title)
                        stmt.bindLong(2, clean.updatedAtEpochMs)
                        stmt.bindLong(3, clean.compactionCount.toLong())
                        stmt.bindLong(4, msgCount.toLong())
                        stmt.bindLong(5, effectiveTokens)
                        stmt.bindText(6, historyJson)
                        stmt.bindText(7, statsJson)
                        stmt.bindText(8, clean.approvalMode.name)
                        stmt.bindText(9, clean.id)
                        stmt.step()
                    }

                    conn.prepare("DELETE FROM agent_messages WHERE session_id = ?").useStmt { stmt ->
                        stmt.bindText(1, clean.id)
                        stmt.step()
                    }

                    conn.prepare(
                        """
                        INSERT INTO agent_messages(
                            id, session_id, namespace_key, seq, role, text,
                            tool_calls_json, searchable_text, error_text, created_at, is_interrupted
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """.trimIndent(),
                    ).useStmt { stmt ->
                        clean.uiMessages.forEachIndexed { idx, msg ->
                            val tcJson = if (msg.toolCalls.isEmpty()) {
                                "[]"
                            } else {
                                DsmJson.encodeToString(
                                    ListSerializer(AgentToolCallRecord.serializer()),
                                    msg.toolCalls,
                                )
                            }
                            val searchable = buildSearchableText(msg)
                            stmt.bindText(1, msg.id)
                            stmt.bindText(2, clean.id)
                            stmt.bindText(3, namespaceKey)
                            stmt.bindLong(4, idx.toLong())
                            stmt.bindText(5, msg.role.name)
                            stmt.bindText(6, msg.text)
                            stmt.bindText(7, tcJson)
                            stmt.bindText(8, searchable)
                            val err = msg.errorText
                            if (err == null) stmt.bindNull(9) else stmt.bindText(9, err)
                            stmt.bindLong(10, msg.createdAtEpochMs)
                            stmt.bindLong(11, if (msg.isInterrupted) 1L else 0L)
                            stmt.step()
                            stmt.reset()
                            stmt.clearBindings()
                        }
                    }

                    if (markAsActive) {
                        conn.prepare(
                            """
                            INSERT OR REPLACE INTO agent_namespace_state(namespace_key, active_session_id)
                            VALUES (?, ?)
                            """.trimIndent(),
                        ).useStmt { stmt ->
                            stmt.bindText(1, namespaceKey)
                            stmt.bindText(2, clean.id)
                            stmt.step()
                        }
                    }

                    conn.execSQL("COMMIT;")
                } catch (t: Throwable) {
                    val rollbackOk = runCatching { conn.execSQL("ROLLBACK;") }.isSuccess
                    if (!rollbackOk) {
                        runCatching { conn.close() }
                        connection = null
                    }
                    throw t
                }
            }
        }
    }

    suspend fun deleteSession(namespaceKey: String, sessionId: String) = withContext(ioDispatcher) {
        dbMutex.withLock {
            runCatching {
                val conn = requireConnectionLocked()
                conn.prepare(
                    "DELETE FROM agent_sessions WHERE namespace_key = ? AND id = ?",
                ).useStmt { stmt ->
                    stmt.bindText(1, namespaceKey)
                    stmt.bindText(2, sessionId)
                    stmt.step()
                }
            }
        }
    }

    /**
     * Cross-session keyword search across session titles, message bodies, and tool summaries.
     * Supports multi-keyword space-separated AND matching (works cleanly for CJK and ASCII).
     */
    suspend fun searchSessions(
        namespaceKey: String,
        rawQuery: String,
        limit: Int = 100,
    ): List<PersistedAgentSessionIndexEntry> = withContext(ioDispatcher) {
        val tokens = rawQuery.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(5)
        if (tokens.isEmpty()) return@withContext loadIndex(namespaceKey).sessions

        dbMutex.withLock {
            runCatching {
                val conn = requireConnectionLocked()
                val whereClauses = tokens.joinToString(" AND ") {
                    """
                    (
                        s.title LIKE ? ESCAPE '\'
                        OR EXISTS (
                            SELECT 1 FROM agent_messages m
                            WHERE m.session_id = s.id AND m.searchable_text LIKE ? ESCAPE '\'
                        )
                    )
                    """.trimIndent()
                }
                val snippetOrClauses = tokens.joinToString(" OR ") { "m2.searchable_text LIKE ? ESCAPE '\\'" }
                val sql = """
                    SELECT
                        s.id,
                        s.title,
                        s.created_at,
                        s.updated_at,
                        s.compaction_count,
                        s.message_count,
                        s.estimated_tokens,
                        s.approval_mode,
                        (
                            SELECT m2.searchable_text
                            FROM agent_messages m2
                            WHERE m2.session_id = s.id AND ($snippetOrClauses)
                            ORDER BY m2.seq DESC
                            LIMIT 1
                        ) AS matched_text
                    FROM agent_sessions s
                    WHERE s.namespace_key = ? AND $whereClauses
                    ORDER BY s.updated_at DESC
                    LIMIT ?
                """.trimIndent()

                val results = mutableListOf<PersistedAgentSessionIndexEntry>()
                conn.prepare(sql).useStmt { stmt ->
                    var paramIdx = 1
                    for (token in tokens) {
                        stmt.bindText(paramIdx++, toLikePattern(token))
                    }
                    stmt.bindText(paramIdx++, namespaceKey)
                    for (token in tokens) {
                        val pat = toLikePattern(token)
                        stmt.bindText(paramIdx++, pat)
                        stmt.bindText(paramIdx++, pat)
                    }
                    stmt.bindLong(paramIdx, limit.toLong())

                    while (stmt.step()) {
                        val modeRaw = if (stmt.isNull(7)) null else stmt.getText(7)
                        val matchedText = if (stmt.isNull(8)) null else stmt.getText(8)
                        val snippet = matchedText?.let { extractMatchSnippet(it, tokens) }
                        results.add(
                            PersistedAgentSessionIndexEntry(
                                id = stmt.getText(0),
                                title = stmt.getText(1),
                                createdAtEpochMs = stmt.getLong(2),
                                updatedAtEpochMs = stmt.getLong(3),
                                compactionCount = stmt.getLong(4).toInt(),
                                messageCount = stmt.getLong(5).toInt(),
                                estimatedTokens = stmt.getLong(6).toInt(),
                                matchedSnippet = snippet,
                                approvalMode = parseApprovalMode(modeRaw),
                            ),
                        )
                    }
                }
                results
            }.getOrElse { emptyList() }
        }
    }

    suspend fun close() = withContext(ioDispatcher) {
        dbMutex.withLock {
            runCatching { connection?.close() }
            connection = null
        }
    }

    private fun hasColumn(conn: SQLiteConnection, tableName: String, columnName: String): Boolean {
        conn.prepare("PRAGMA table_info($tableName)").useStmt { stmt ->
            while (stmt.step()) {
                if (stmt.getText(1).equals(columnName, ignoreCase = true)) {
                    return true
                }
            }
        }
        return false
    }

    private fun queryActiveSessionId(conn: SQLiteConnection, namespaceKey: String): String? {
        conn.prepare(
            "SELECT active_session_id FROM agent_namespace_state WHERE namespace_key = ? LIMIT 1",
        ).useStmt { stmt ->
            stmt.bindText(1, namespaceKey)
            if (stmt.step() && !stmt.isNull(0)) {
                return stmt.getText(0)
            }
        }
        return null
    }

    private fun buildSearchableText(msg: AgentMessage): String = buildString {
        if (msg.text.isNotBlank()) append(msg.text)
        msg.toolCalls.forEach { tc ->
            if (isNotEmpty()) append('\n')
            append(tc.toolName).append(' ').append(tc.displayTitle)
            if (tc.argumentsSummary.isNotBlank()) append(' ').append(tc.argumentsSummary)
            tc.commandDescription?.takeIf { it.isNotBlank() }?.let { append(' ').append(it) }
            tc.commandText?.takeIf { it.isNotBlank() }?.let { append(' ').append(it) }
        }
        msg.errorText?.takeIf { it.isNotBlank() }?.let {
            if (isNotEmpty()) append('\n')
            append(it)
        }
    }.take(12_000)

    private fun toLikePattern(token: String): String {
        val escaped = token
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        return "%$escaped%"
    }

    private fun extractMatchSnippet(text: String, keywords: List<String>): String {
        val clean = text.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
        var bestIdx = -1
        var matchedLen = 0
        for (kw in keywords) {
            val idx = clean.indexOf(kw, ignoreCase = true)
            if (idx >= 0) {
                bestIdx = idx
                matchedLen = kw.length
                break
            }
        }
        if (bestIdx < 0) return clean.take(80)
        val start = (bestIdx - 24).coerceAtLeast(0)
        val end = (bestIdx + matchedLen + 48).coerceAtMost(clean.length)
        val prefix = if (start > 0) "…" else ""
        val suffix = if (end < clean.length) "…" else ""
        return prefix + clean.substring(start, end) + suffix
    }

    private inline fun <R> SQLiteStatement.useStmt(block: (SQLiteStatement) -> R): R {
        return try {
            block(this)
        } finally {
            close()
        }
    }

    companion object {
        private const val MAX_PERSISTED_TOOL_PREVIEW_CHARS = 8_000
        private const val MAX_PERSISTED_LLM_HISTORY_MESSAGES = 200

        fun sanitizeMessagesForStorage(messages: List<AgentMessage>): List<AgentMessage> =
            messages.map { msg ->
                msg.copy(
                    isRunning = false,
                    isInterrupted = msg.isInterrupted || (msg.role == AgentRole.ASSISTANT && msg.isRunning),
                    toolCalls = msg.toolCalls.map { tc ->
                        val safeStatus = when (tc.status) {
                            AgentToolCallStatus.REVIEWING,
                            AgentToolCallStatus.RUNNING,
                            AgentToolCallStatus.PENDING_APPROVAL,
                            -> AgentToolCallStatus.CANCELLED
                            else -> tc.status
                        }
                        tc.copy(
                            status = safeStatus,
                            resultText = tc.resultText?.let { out ->
                                if (out.length > MAX_PERSISTED_TOOL_PREVIEW_CHARS) {
                                    out.take(MAX_PERSISTED_TOOL_PREVIEW_CHARS) +
                                        "\n... [truncated, ${out.length} chars total]"
                                } else {
                                    out
                                }
                            },
                        )
                    },
                )
            }

        fun sanitizeSessionForStorage(session: PersistedAgentSession): PersistedAgentSession {
            val cleanUi = sanitizeMessagesForStorage(session.uiMessages)
            val repairedHistory = repairLlmHistory(session.llmHistory)
            val cleanHistory = if (repairedHistory.size > MAX_PERSISTED_LLM_HISTORY_MESSAGES) {
                val hasSystem = (repairedHistory.firstOrNull()?.get("role") as? JsonPrimitive)?.contentOrNull == "system"
                val sys = if (hasSystem) repairedHistory.first() else null
                val tail = repairedHistory.takeLast(MAX_PERSISTED_LLM_HISTORY_MESSAGES - (if (sys != null) 1 else 0)).toMutableList()
                // Align head of trimmed tail to a clean role="user" turn boundary so no orphaned tool messages remain.
                while (tail.isNotEmpty() && (tail.first()["role"] as? JsonPrimitive)?.contentOrNull != "user") {
                    tail.removeAt(0)
                }
                if (sys != null) listOf(sys) + tail else tail
            } else {
                repairedHistory
            }
            val reconciledHistory = cleanHistory.toMutableList()
            val lastRole = (reconciledHistory.lastOrNull()?.get("role") as? JsonPrimitive)?.contentOrNull
            if (lastRole == "tool") {
                reconciledHistory.add(
                    buildJsonObject {
                        put("role", JsonPrimitive("assistant"))
                        put(
                            "content",
                            JsonPrimitive(
                                "[Response interrupted after tool execution before final reply]",
                            ),
                        )
                    },
                )
            } else if (lastRole == "user") {
                val lastNonSystem = cleanUi.lastOrNull { it.role != AgentRole.SYSTEM }
                if (lastNonSystem != null &&
                    lastNonSystem.role == AgentRole.ASSISTANT &&
                    (lastNonSystem.isInterrupted || lastNonSystem.errorText != null)
                ) {
                    if (!lastNonSystem.hasPartialProgress) {
                        reconciledHistory.removeAt(reconciledHistory.lastIndex)
                    } else {
                        val partial = lastNonSystem.text.trim()
                        val closingText = if (partial.isNotEmpty()) {
                            "$partial\n\n[Response interrupted before completion]"
                        } else {
                            "[Response interrupted before completion]"
                        }
                        reconciledHistory.add(
                            buildJsonObject {
                                put("role", JsonPrimitive("assistant"))
                                put("content", JsonPrimitive(closingText))
                            },
                        )
                    }
                }
            }
            return session.copy(
                uiMessages = cleanUi,
                llmHistory = reconciledHistory,
            )
        }

        /**
         * Ensures persisted/restored OpenAI-format llmHistory is structurally valid:
         * - Drops any orphaned leading role="tool" messages
         * - Drops any assistant(tool_calls) whose tool_call_ids are not all matched by immediately
         *   following role="tool" responses (e.g. when a session was switched mid-tool-execution).
         */
        fun repairLlmHistory(history: List<JsonObject>): List<JsonObject> {
            if (history.isEmpty()) return emptyList()
            val result = mutableListOf<JsonObject>()
            var i = 0
            while (i < history.size) {
                val msg = history[i]
                val role = (msg["role"] as? JsonPrimitive)?.contentOrNull
                when (role) {
                    "tool" -> {
                        // Orphaned tool message without preceding assistant(tool_calls); skip it.
                        i++
                    }
                    "assistant" -> {
                        val toolCalls = msg["tool_calls"] as? JsonArray
                        if (toolCalls != null && toolCalls.isNotEmpty()) {
                            val expectedIds = toolCalls.mapNotNull { elem ->
                                ((elem as? JsonObject)?.get("id") as? JsonPrimitive)?.contentOrNull
                            }.toSet()
                            val matchedTools = mutableListOf<JsonObject>()
                            var j = i + 1
                            while (j < history.size && (history[j]["role"] as? JsonPrimitive)?.contentOrNull == "tool") {
                                matchedTools.add(history[j])
                                j++
                            }
                            val actualIds = matchedTools.mapNotNull { t ->
                                (t["tool_call_id"] as? JsonPrimitive)?.contentOrNull
                            }.toSet()
                            if (expectedIds.isNotEmpty() && actualIds.containsAll(expectedIds)) {
                                result.add(msg)
                                result.addAll(matchedTools)
                            }
                            // If incomplete (e.g. cancelled mid-round), drop assistant(tool_calls) + partial tool results.
                            i = j
                        } else {
                            result.add(msg)
                            i++
                        }
                    }
                    else -> {
                        result.add(msg)
                        i++
                    }
                }
            }
            return result
        }

        fun toIndexEntry(
            session: PersistedAgentSession,
            estimatedTokens: Int,
        ): PersistedAgentSessionIndexEntry {
            val msgCount = session.uiMessages.count { it.role != AgentRole.SYSTEM }
            return PersistedAgentSessionIndexEntry(
                id = session.id,
                title = session.title,
                createdAtEpochMs = session.createdAtEpochMs,
                updatedAtEpochMs = session.updatedAtEpochMs,
                compactionCount = session.compactionCount,
                messageCount = msgCount,
                estimatedTokens = if (msgCount == 0) 0 else estimatedTokens,
                approvalMode = session.approvalMode,
            )
        }

        private fun parseApprovalMode(raw: String?): AgentApprovalMode =
            raw?.let { name ->
                runCatching { AgentApprovalMode.valueOf(name) }.getOrNull()
            } ?: AgentApprovalMode.MANUAL
    }
}

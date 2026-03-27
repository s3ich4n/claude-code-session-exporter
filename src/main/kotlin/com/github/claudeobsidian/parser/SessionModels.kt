package com.github.claudeobsidian.parser

import java.time.Instant

data class SessionMetadata(
    val sessionId: String,
    val cwd: String,
    val startedAt: Instant,
    val projectPath: String
)

data class SessionMessage(
    val type: MessageType,
    val role: String,
    val textContent: String,
    val toolName: String?,
    val toolInput: String?,
    val timestamp: Instant,
    val uuid: String?
)

enum class MessageType {
    USER,
    ASSISTANT_TEXT,
    ASSISTANT_TOOL_USE,
    FILE_HISTORY_SNAPSHOT,
    LAST_PROMPT,
    UNKNOWN
}

data class ParsedSession(
    val metadata: SessionMetadata,
    val messages: List<SessionMessage>
)

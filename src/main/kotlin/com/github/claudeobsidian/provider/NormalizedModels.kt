package com.github.claudeobsidian.provider

import java.nio.file.Path
import java.time.Instant

data class NormalizedSession(
    val provider: SessionProvider,
    val sessionId: String,
    val sourcePath: Path,
    val projectKey: String,
    val startedAt: Instant,
    val updatedAt: Instant?,
    val cwd: String,
    val messages: List<NormalizedMessage>,
    val rawMetadata: Map<String, String> = emptyMap()
)

data class NormalizedMessage(
    val type: NormalizedMessageType,
    val textContent: String,
    val toolName: String?,
    val toolInput: String?,
    val timestamp: Instant
)

enum class NormalizedMessageType {
    USER,
    ASSISTANT_TEXT,
    ASSISTANT_TOOL_USE,
    SYSTEM,
    OTHER
}

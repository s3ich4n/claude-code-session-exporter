package com.github.claudeobsidian.provider

import com.github.claudeobsidian.parser.MessageType
import com.github.claudeobsidian.parser.SessionParser
import java.nio.file.Path

class ClaudeSessionSource : SessionSource {

    override val provider = SessionProvider.CLAUDE

    private val parser = SessionParser()

    override fun discover(baseDir: Path): List<Path> {
        return parser.discoverSessions(baseDir)
    }

    override fun parse(sessionFile: Path): NormalizedSession {
        val parsed = parser.parseSessionFile(sessionFile)
        return NormalizedSession(
            provider = SessionProvider.CLAUDE,
            sessionId = parsed.metadata.sessionId,
            sourcePath = sessionFile,
            projectKey = parsed.metadata.projectPath,
            startedAt = parsed.metadata.startedAt,
            updatedAt = null,
            cwd = parsed.metadata.cwd,
            messages = parsed.messages.map { msg ->
                NormalizedMessage(
                    type = when (msg.type) {
                        MessageType.USER -> NormalizedMessageType.USER
                        MessageType.ASSISTANT_TEXT -> NormalizedMessageType.ASSISTANT_TEXT
                        MessageType.ASSISTANT_TOOL_USE -> NormalizedMessageType.ASSISTANT_TOOL_USE
                        else -> NormalizedMessageType.OTHER
                    },
                    textContent = msg.textContent,
                    toolName = msg.toolName,
                    toolInput = msg.toolInput,
                    timestamp = msg.timestamp
                )
            },
            rawMetadata = buildMap {
                parsed.messages.firstOrNull()?.uuid?.let { put("firstMessageUuid", it) }
            }
        )
    }
}

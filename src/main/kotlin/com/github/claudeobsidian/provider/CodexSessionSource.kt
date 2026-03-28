package com.github.claudeobsidian.provider

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant

class CodexSessionSource : SessionSource {

    override val provider = SessionProvider.CODEX

    override fun discover(baseDir: Path): List<Path> {
        val sessionsDir = baseDir.resolve("sessions")
        if (!Files.isDirectory(sessionsDir)) return emptyList()

        return Files.walk(sessionsDir, 4)
            .filter { it.fileName.toString().startsWith("rollout-") && it.toString().endsWith(".jsonl") }
            .toList()
    }

    companion object {
        const val MAX_FILE_SIZE_BYTES = 50L * 1024 * 1024 // 50 MB
    }

    override fun parse(sessionFile: Path): NormalizedSession {
        val fileSize = Files.size(sessionFile)
        if (fileSize > MAX_FILE_SIZE_BYTES) {
            val sessionId = sessionFile.fileName.toString().removeSuffix(".jsonl")
            return NormalizedSession(
                provider = SessionProvider.CODEX, sessionId = sessionId, sourcePath = sessionFile,
                projectKey = "", startedAt = Instant.EPOCH, updatedAt = null, cwd = "",
                messages = emptyList()
            )
        }

        val messages = mutableListOf<NormalizedMessage>()
        var sessionId = sessionFile.fileName.toString().removeSuffix(".jsonl")
        var cwd = ""
        var startedAt = Instant.EPOCH
        val rawMetadata = mutableMapOf<String, String>()

        Files.newBufferedReader(sessionFile).use { reader ->
            reader.lineSequence().forEach { line ->
                if (line.isBlank()) return@forEach
                val json = try {
                    JsonParser.parseString(line).asJsonObject
                } catch (_: Exception) {
                    return@forEach
                }

            val type = json.getString("type") ?: return@forEach
            val timestamp = parseTimestamp(json.getString("timestamp"))
            val payload = json.getAsJsonObject("payload")

            when (type) {
                "session_meta" -> {
                    if (payload != null) {
                        sessionId = payload.getString("id") ?: sessionId
                        cwd = payload.getString("cwd") ?: ""
                        startedAt = timestamp
                        payload.getString("cli_version")?.let { rawMetadata["cli_version"] = it }
                        payload.getString("source")?.let { rawMetadata["source"] = it }
                        payload.getAsJsonObject("git")?.let { git ->
                            git.getString("branch")?.let { rawMetadata["git_branch"] = it }
                            git.getString("commit_hash")?.let { rawMetadata["git_commit"] = it }
                            git.getString("repository_url")?.let { rawMetadata["git_url"] = it }
                        }
                    }
                }
                "response_item" -> {
                    if (payload != null) {
                        parseResponseItem(payload, timestamp)?.let { messages.add(it) }
                    }
                }
                "compacted" -> {
                    if (payload != null) {
                        val msg = payload.getString("message") ?: ""
                        if (msg.isNotBlank()) {
                            messages.add(
                                NormalizedMessage(
                                    type = NormalizedMessageType.SYSTEM,
                                    textContent = "Context compacted: $msg",
                                    toolName = null,
                                    toolInput = null,
                                    timestamp = timestamp
                                )
                            )
                        }
                    }
                }
                "turn_context", "event_msg" -> {} // skip
            }
            }
        }

        return NormalizedSession(
            provider = SessionProvider.CODEX,
            sessionId = sessionId,
            sourcePath = sessionFile,
            projectKey = sessionFile.parent?.fileName?.toString() ?: "",
            startedAt = startedAt,
            updatedAt = null,
            cwd = cwd,
            messages = messages,
            rawMetadata = rawMetadata
        )
    }

    private fun parseResponseItem(payload: JsonObject, timestamp: Instant): NormalizedMessage? {
        val itemType = payload.getString("type") ?: return null

        return when (itemType) {
            "message" -> parseMessageItem(payload, timestamp)
            "function_call" -> parseFunctionCall(payload, timestamp)
            else -> null
        }
    }

    private fun parseMessageItem(payload: JsonObject, timestamp: Instant): NormalizedMessage? {
        val role = payload.getString("role") ?: return null
        val content = payload.getAsJsonArray("content") ?: return null

        val textParts = mutableListOf<String>()
        for (element in content) {
            if (!element.isJsonObject) continue
            val part = element.asJsonObject
            val partType = part.getString("type") ?: continue
            when (partType) {
                "output_text", "input_text", "text" -> {
                    part.getString("text")?.let { textParts.add(it) }
                }
            }
        }

        val text = textParts.joinToString("\n")
        if (text.isBlank()) return null

        val msgType = when (role) {
            "user" -> NormalizedMessageType.USER
            "assistant" -> NormalizedMessageType.ASSISTANT_TEXT
            "system" -> NormalizedMessageType.SYSTEM
            else -> NormalizedMessageType.OTHER
        }

        return NormalizedMessage(
            type = msgType,
            textContent = text,
            toolName = null,
            toolInput = null,
            timestamp = timestamp
        )
    }

    private fun parseFunctionCall(payload: JsonObject, timestamp: Instant): NormalizedMessage {
        val name = payload.getString("name") ?: "unknown"
        val arguments = payload.getString("arguments") ?: ""

        return NormalizedMessage(
            type = NormalizedMessageType.ASSISTANT_TOOL_USE,
            textContent = "",
            toolName = name,
            toolInput = arguments,
            timestamp = timestamp
        )
    }

    private fun parseTimestamp(value: String?): Instant {
        if (value == null) return Instant.EPOCH
        return try {
            Instant.parse(value)
        } catch (_: Exception) {
            Instant.EPOCH
        }
    }
}

private fun JsonObject.getString(key: String): String? {
    val el = get(key) ?: return null
    return if (el.isJsonPrimitive) el.asString else null
}

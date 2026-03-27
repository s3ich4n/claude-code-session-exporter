package com.github.claudeobsidian.parser

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant

class SessionParser {

    fun parseSessionFile(jsonlPath: Path): ParsedSession {
        val lines = Files.readAllLines(jsonlPath)
        val messages = mutableListOf<SessionMessage>()
        var metadata: SessionMetadata? = null

        for (line in lines) {
            if (line.isBlank()) continue
            val json = JsonParser.parseString(line).asJsonObject
            val type = json.getString("type") ?: continue

            if (metadata == null && (type == "user" || type == "assistant")) {
                metadata = extractMetadata(json, jsonlPath)
            }

            when (type) {
                "user" -> parseUserMessage(json)?.let { messages.add(it) }
                "assistant" -> parseAssistantMessages(json).let { messages.addAll(it) }
                "file-history-snapshot" -> {} // skip
                "last-prompt" -> {} // skip
            }
        }

        val sessionId = jsonlPath.fileName.toString().removeSuffix(".jsonl")
        val finalMetadata = metadata ?: SessionMetadata(
            sessionId = sessionId,
            cwd = "",
            startedAt = Instant.EPOCH,
            projectPath = jsonlPath.parent.fileName.toString()
        )

        return ParsedSession(finalMetadata, messages)
    }

    fun discoverSessions(claudeBaseDir: Path): List<Path> {
        val projectsDir = claudeBaseDir.resolve("projects")
        if (!Files.isDirectory(projectsDir)) return emptyList()

        return Files.walk(projectsDir, 2)
            .filter { it.toString().endsWith(".jsonl") }
            .toList()
    }

    private fun extractMetadata(json: JsonObject, jsonlPath: Path): SessionMetadata {
        val sessionId = json.getString("sessionId")
            ?: jsonlPath.fileName.toString().removeSuffix(".jsonl")
        val cwd = json.getString("cwd") ?: ""
        val timestampStr = json.getString("timestamp")
        val startedAt = if (timestampStr != null) {
            Instant.parse(timestampStr)
        } else {
            Instant.EPOCH
        }
        val projectPath = jsonlPath.parent.fileName.toString()

        return SessionMetadata(sessionId, cwd, startedAt, projectPath)
    }

    private fun parseUserMessage(json: JsonObject): SessionMessage? {
        val message = json.getAsJsonObject("message") ?: return null
        val content = extractTextContent(message.get("content"))
        if (content.isBlank()) return null

        val timestamp = parseTimestamp(json)

        return SessionMessage(
            type = MessageType.USER,
            role = "user",
            textContent = content,
            toolName = null,
            toolInput = null,
            timestamp = timestamp,
            uuid = json.getString("uuid")
        )
    }

    private fun parseAssistantMessages(json: JsonObject): List<SessionMessage> {
        val message = json.getAsJsonObject("message") ?: return emptyList()
        val content = message.get("content") ?: return emptyList()
        val timestamp = parseTimestamp(json)
        val uuid = json.getString("uuid")
        val results = mutableListOf<SessionMessage>()

        when {
            content.isJsonArray -> {
                for (block in content.asJsonArray) {
                    if (!block.isJsonObject) continue
                    val obj = block.asJsonObject
                    when (obj.getString("type")) {
                        "text" -> {
                            val text = obj.getString("text") ?: ""
                            if (text.isNotBlank()) {
                                results.add(
                                    SessionMessage(
                                        type = MessageType.ASSISTANT_TEXT,
                                        role = "assistant",
                                        textContent = text,
                                        toolName = null,
                                        toolInput = null,
                                        timestamp = timestamp,
                                        uuid = uuid
                                    )
                                )
                            }
                        }
                        "tool_use" -> {
                            val toolName = obj.getString("name") ?: "unknown"
                            val input = obj.get("input")?.toString() ?: ""
                            results.add(
                                SessionMessage(
                                    type = MessageType.ASSISTANT_TOOL_USE,
                                    role = "assistant",
                                    textContent = "",
                                    toolName = toolName,
                                    toolInput = input,
                                    timestamp = timestamp,
                                    uuid = uuid
                                )
                            )
                        }
                    }
                }
            }
            content.isJsonPrimitive -> {
                val text = content.asString
                if (text.isNotBlank()) {
                    results.add(
                        SessionMessage(
                            type = MessageType.ASSISTANT_TEXT,
                            role = "assistant",
                            textContent = text,
                            toolName = null,
                            toolInput = null,
                            timestamp = timestamp,
                            uuid = uuid
                        )
                    )
                }
            }
        }

        return results
    }

    private fun extractTextContent(content: JsonElement?): String {
        if (content == null) return ""
        return when {
            content.isJsonPrimitive -> content.asString
            content.isJsonArray -> {
                content.asJsonArray
                    .filter { it.isJsonObject && it.asJsonObject.getString("type") == "text" }
                    .mapNotNull { it.asJsonObject.getString("text") }
                    .joinToString("\n")
            }
            else -> ""
        }
    }

    private fun parseTimestamp(json: JsonObject): Instant {
        val timestampStr = json.getString("timestamp")
        if (timestampStr != null) {
            return try {
                Instant.parse(timestampStr)
            } catch (_: Exception) {
                Instant.EPOCH
            }
        }
        return Instant.EPOCH
    }
}

private fun JsonObject.getString(key: String): String? {
    val el = get(key) ?: return null
    return if (el.isJsonPrimitive) el.asString else null
}

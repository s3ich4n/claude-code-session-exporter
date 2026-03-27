package com.github.claudeobsidian.exporter

import com.github.claudeobsidian.parser.MessageType
import com.github.claudeobsidian.parser.ParsedSession
import com.github.claudeobsidian.parser.SessionMessage
import com.github.claudeobsidian.settings.PluginSettings
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class ObsidianExporter(
    private val vaultDir: Path,
    private val subDir: String = "claude-sessions",
    private val exportMode: PluginSettings.ExportMode = PluginSettings.ExportMode.PER_SESSION
) {

    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

    fun export(session: ParsedSession): Path {
        return when (exportMode) {
            PluginSettings.ExportMode.PER_SESSION -> exportPerSession(session)
            PluginSettings.ExportMode.DAILY -> exportDaily(session)
        }
    }

    fun isAlreadyExported(sessionId: String, date: LocalDate): Boolean {
        return when (exportMode) {
            PluginSettings.ExportMode.PER_SESSION -> {
                Files.exists(resolveSessionFile(sessionId, date))
            }
            PluginSettings.ExportMode.DAILY -> {
                val dailyFile = resolveDailyFile(date)
                Files.exists(dailyFile) && Files.readString(dailyFile).contains(sessionAnchorId(sessionId))
            }
        }
    }

    private fun exportPerSession(session: ParsedSession): Path {
        val sessionDate = session.metadata.startedAt
            .atZone(ZoneId.systemDefault())
            .toLocalDate()

        val sessionFile = resolveSessionFile(session.metadata.sessionId, sessionDate)
        if (Files.exists(sessionFile)) return sessionFile

        Files.createDirectories(sessionFile.parent)
        val content = buildSessionFileContent(session, sessionDate)
        Files.writeString(sessionFile, content, StandardOpenOption.CREATE_NEW)
        return sessionFile
    }

    private fun exportDaily(session: ParsedSession): Path {
        val sessionDate = session.metadata.startedAt
            .atZone(ZoneId.systemDefault())
            .toLocalDate()

        val dailyFile = resolveDailyFile(sessionDate)
        Files.createDirectories(dailyFile.parent)

        val markdown = renderSessionSection(session)

        if (Files.exists(dailyFile)) {
            val existing = Files.readString(dailyFile)
            if (existing.contains(sessionAnchorId(session.metadata.sessionId))) {
                return dailyFile
            }
            Files.writeString(dailyFile, "\n\n$markdown", StandardOpenOption.APPEND)
        } else {
            val header = buildDailyHeader(sessionDate)
            Files.writeString(dailyFile, "$header\n\n$markdown", StandardOpenOption.CREATE_NEW)
        }

        return dailyFile
    }

    internal fun resolveSessionFile(sessionId: String, date: LocalDate): Path {
        val dateStr = dateFormatter.format(date)
        val shortId = sessionId.take(8)
        return vaultDir.resolve(subDir).resolve(dateStr).resolve("$shortId.md")
    }

    internal fun resolveDailyFile(date: LocalDate): Path {
        return vaultDir.resolve(subDir).resolve("${dateFormatter.format(date)}.md")
    }

    internal fun buildSessionFileContent(session: ParsedSession, date: LocalDate): String {
        val sb = StringBuilder()
        val projectName = extractProjectName(session.metadata.projectPath)
        val startTime = session.metadata.startedAt
            .atZone(ZoneId.systemDefault())
            .format(timeFormatter)
        val dateStr = dateFormatter.format(date)

        sb.appendLine("---")
        sb.appendLine("tags:")
        sb.appendLine("  - claude-session")
        sb.appendLine("date: $dateStr")
        sb.appendLine("session_id: ${session.metadata.sessionId}")
        sb.appendLine("project: $projectName")
        sb.appendLine("cwd: ${session.metadata.cwd}")
        sb.appendLine("---")
        sb.appendLine()
        sb.appendLine("# $projectName — $startTime")
        sb.appendLine()

        for (msg in session.messages) {
            sb.appendLine(renderMessage(msg))
        }

        return sb.toString()
    }

    internal fun renderSessionSection(session: ParsedSession): String {
        val sb = StringBuilder()
        val anchor = sessionAnchorId(session.metadata.sessionId)

        val projectName = extractProjectName(session.metadata.projectPath)
        val startTime = session.metadata.startedAt
            .atZone(ZoneId.systemDefault())
            .format(timeFormatter)

        sb.appendLine("---")
        sb.appendLine("<!-- $anchor -->")
        sb.appendLine()
        sb.appendLine("## $projectName — $startTime")
        sb.appendLine()
        sb.appendLine("> **Session ID:** `${session.metadata.sessionId}`")
        sb.appendLine("> **Working directory:** `${session.metadata.cwd}`")
        sb.appendLine()

        for (msg in session.messages) {
            sb.appendLine(renderMessage(msg))
        }

        return sb.toString()
    }

    internal fun renderMessage(msg: SessionMessage): String {
        return when (msg.type) {
            MessageType.USER -> {
                val cleaned = stripInternalTags(msg.textContent)
                if (cleaned.isBlank()) ""
                else "### User\n\n$cleaned\n"
            }
            MessageType.ASSISTANT_TEXT -> {
                "### Assistant\n\n${msg.textContent}\n"
            }
            MessageType.ASSISTANT_TOOL_USE -> {
                val input = msg.toolInput?.let { summarizeToolInput(it) } ?: ""
                "#### Tool: `${msg.toolName}`\n\n$input\n"
            }
            else -> ""
        }
    }

    private fun buildDailyHeader(date: LocalDate): String {
        val formatted = dateFormatter.format(date)
        return """---
tags:
  - claude-session
date: $formatted
---

# Claude Code Sessions — $formatted"""
    }

    private fun sessionAnchorId(sessionId: String): String =
        "session:$sessionId"

    internal fun extractProjectName(projectPath: String): String {
        return projectPath
            .removePrefix("-")
            .replace("-", "/")
            .let { path ->
                val parts = path.split("/")
                if (parts.size >= 2) parts.takeLast(2).joinToString("/")
                else path
            }
    }

    companion object {
        fun stripInternalTags(text: String): String {
            return text
                .replace(Regex("<local-command-caveat>.*?</local-command-caveat>", RegexOption.DOT_MATCHES_ALL), "")
                .replace(Regex("<local-command-stdout>.*?</local-command-stdout>", RegexOption.DOT_MATCHES_ALL), "")
                .replace(Regex("<command-name>.*?</command-name>", RegexOption.DOT_MATCHES_ALL), "")
                .replace(Regex("<command-message>.*?</command-message>", RegexOption.DOT_MATCHES_ALL), "")
                .replace(Regex("<system-reminder>.*?</system-reminder>", RegexOption.DOT_MATCHES_ALL), "")
                .trim()
        }

        fun summarizeToolInput(input: String): String {
            if (input.length <= 500) return "```json\n$input\n```"
            return "```json\n${input.take(500)}...\n```"
        }
    }
}

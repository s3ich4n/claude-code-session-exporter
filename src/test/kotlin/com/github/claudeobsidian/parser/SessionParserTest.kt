package com.github.claudeobsidian.parser

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class SessionParserTest {

    private val parser = SessionParser()

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `parses user message from JSONL`() {
        val jsonl = """
            {"type":"file-history-snapshot","messageId":"abc","snapshot":{"messageId":"abc","trackedFileBackups":{},"timestamp":"2026-03-15T05:43:55.787Z"},"isSnapshotUpdate":false}
            {"parentUuid":null,"isSidechain":false,"type":"user","message":{"role":"user","content":"hello world"},"uuid":"msg-1","timestamp":"2026-03-15T05:44:00.000Z","sessionId":"sess-1","cwd":"/home/user/project"}
        """.trimIndent()

        val file = writeSessionFile("sess-1.jsonl", jsonl)
        val session = parser.parseSessionFile(file)

        assertThat(session.messages).hasSize(1)
        assertThat(session.messages[0].type).isEqualTo(MessageType.USER)
        assertThat(session.messages[0].textContent).isEqualTo("hello world")
        assertThat(session.metadata.sessionId).isEqualTo("sess-1")
        assertThat(session.metadata.cwd).isEqualTo("/home/user/project")
    }

    @Test
    fun `parses assistant text message`() {
        val jsonl = """
            {"type":"assistant","message":{"role":"assistant","content":[{"type":"text","text":"Here is my response"}]},"uuid":"msg-2","timestamp":"2026-03-15T05:45:00.000Z","sessionId":"sess-1","cwd":"/home/user/project"}
        """.trimIndent()

        val file = writeSessionFile("sess-2.jsonl", jsonl)
        val session = parser.parseSessionFile(file)

        assertThat(session.messages).hasSize(1)
        assertThat(session.messages[0].type).isEqualTo(MessageType.ASSISTANT_TEXT)
        assertThat(session.messages[0].textContent).isEqualTo("Here is my response")
    }

    @Test
    fun `parses assistant tool use message`() {
        val jsonl = """
            {"type":"assistant","message":{"role":"assistant","content":[{"type":"tool_use","name":"Bash","input":{"command":"ls -la"}}]},"uuid":"msg-3","timestamp":"2026-03-15T05:46:00.000Z","sessionId":"sess-1","cwd":"/home/user/project"}
        """.trimIndent()

        val file = writeSessionFile("sess-3.jsonl", jsonl)
        val session = parser.parseSessionFile(file)

        assertThat(session.messages).hasSize(1)
        assertThat(session.messages[0].type).isEqualTo(MessageType.ASSISTANT_TOOL_USE)
        assertThat(session.messages[0].toolName).isEqualTo("Bash")
    }

    @Test
    fun `parses mixed content in single assistant message`() {
        val jsonl = """
            {"type":"assistant","message":{"role":"assistant","content":[{"type":"text","text":"Let me run that"},{"type":"tool_use","name":"Bash","input":{"command":"git status"}}]},"uuid":"msg-4","timestamp":"2026-03-15T05:47:00.000Z","sessionId":"sess-1","cwd":"/project"}
        """.trimIndent()

        val file = writeSessionFile("sess-4.jsonl", jsonl)
        val session = parser.parseSessionFile(file)

        assertThat(session.messages).hasSize(2)
        assertThat(session.messages[0].type).isEqualTo(MessageType.ASSISTANT_TEXT)
        assertThat(session.messages[0].textContent).isEqualTo("Let me run that")
        assertThat(session.messages[1].type).isEqualTo(MessageType.ASSISTANT_TOOL_USE)
        assertThat(session.messages[1].toolName).isEqualTo("Bash")
    }

    @Test
    fun `skips file-history-snapshot and last-prompt`() {
        val jsonl = """
            {"type":"file-history-snapshot","messageId":"abc","snapshot":{"messageId":"abc","trackedFileBackups":{},"timestamp":"2026-03-15T05:43:55.787Z"},"isSnapshotUpdate":false}
            {"type":"user","message":{"role":"user","content":"test"},"uuid":"msg-1","timestamp":"2026-03-15T05:44:00.000Z","sessionId":"sess-1","cwd":"/project"}
            {"type":"last-prompt"}
        """.trimIndent()

        val file = writeSessionFile("sess-5.jsonl", jsonl)
        val session = parser.parseSessionFile(file)

        assertThat(session.messages).hasSize(1)
        assertThat(session.messages[0].textContent).isEqualTo("test")
    }

    @Test
    fun `parses full conversation flow`() {
        val jsonl = """
            {"type":"file-history-snapshot","messageId":"abc","snapshot":{"messageId":"abc","trackedFileBackups":{},"timestamp":"2026-03-15T05:43:55.787Z"},"isSnapshotUpdate":false}
            {"type":"user","message":{"role":"user","content":"gh 로 이슈를 생성해줘"},"uuid":"msg-1","timestamp":"2026-03-15T05:44:00.000Z","sessionId":"sess-full","cwd":"/home/user/blog"}
            {"type":"assistant","message":{"role":"assistant","content":[{"type":"tool_use","name":"Bash","input":{"command":"gh issue create --title test"}}]},"uuid":"msg-2","timestamp":"2026-03-15T05:44:10.000Z","sessionId":"sess-full","cwd":"/home/user/blog"}
            {"type":"user","message":{"role":"user","content":""},"uuid":"msg-3","timestamp":"2026-03-15T05:44:15.000Z","sessionId":"sess-full","cwd":"/home/user/blog"}
            {"type":"assistant","message":{"role":"assistant","content":[{"type":"text","text":"이슈를 생성했습니다."}]},"uuid":"msg-4","timestamp":"2026-03-15T05:44:20.000Z","sessionId":"sess-full","cwd":"/home/user/blog"}
            {"type":"last-prompt"}
        """.trimIndent()

        val file = writeSessionFile("sess-full.jsonl", jsonl)
        val session = parser.parseSessionFile(file)

        assertThat(session.messages).hasSize(3) // user + tool_use + assistant_text (blank user skipped)
        assertThat(session.messages[0].type).isEqualTo(MessageType.USER)
        assertThat(session.messages[1].type).isEqualTo(MessageType.ASSISTANT_TOOL_USE)
        assertThat(session.messages[2].type).isEqualTo(MessageType.ASSISTANT_TEXT)
    }

    @Test
    fun `discoverSessions finds JSONL files under projects dir`() {
        val projectsDir = tempDir.resolve("projects/my-project")
        Files.createDirectories(projectsDir)
        Files.writeString(projectsDir.resolve("session-a.jsonl"), "{}")
        Files.writeString(projectsDir.resolve("session-b.jsonl"), "{}")
        Files.createDirectories(projectsDir.resolve("session-a")) // subagent folder

        val sessions = parser.discoverSessions(tempDir)

        assertThat(sessions).hasSize(2)
        assertThat(sessions.map { it.fileName.toString() })
            .containsExactlyInAnyOrder("session-a.jsonl", "session-b.jsonl")
    }

    @Test
    fun `discoverSessions returns empty for nonexistent dir`() {
        val sessions = parser.discoverSessions(tempDir.resolve("nonexistent"))
        assertThat(sessions).isEmpty()
    }

    private fun writeSessionFile(name: String, content: String): Path {
        val file = tempDir.resolve(name)
        Files.writeString(file, content)
        return file
    }
}

package com.github.claudeobsidian.provider

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class ClaudeSessionSourceTest {

    private val source = ClaudeSessionSource()

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `provider is CLAUDE`() {
        assertThat(source.provider).isEqualTo(SessionProvider.CLAUDE)
    }

    @Test
    fun `discover finds JSONL files under projects dir`() {
        val projectsDir = tempDir.resolve("projects/my-project")
        Files.createDirectories(projectsDir)
        Files.writeString(projectsDir.resolve("session-a.jsonl"), "{}")
        Files.writeString(projectsDir.resolve("session-b.jsonl"), "{}")

        val sessions = source.discover(tempDir)

        assertThat(sessions).hasSize(2)
    }

    @Test
    fun `discover returns empty for nonexistent dir`() {
        assertThat(source.discover(tempDir.resolve("nonexistent"))).isEmpty()
    }

    @Test
    fun `parse returns NormalizedSession with correct provider`() {
        val jsonl = """
            {"type":"user","message":{"role":"user","content":"hello"},"uuid":"msg-1","timestamp":"2026-03-15T05:44:00.000Z","sessionId":"sess-1","cwd":"/home/user/project"}
            {"type":"assistant","message":{"role":"assistant","content":[{"type":"text","text":"Hi there!"}]},"uuid":"msg-2","timestamp":"2026-03-15T05:44:05.000Z","sessionId":"sess-1","cwd":"/home/user/project"}
        """.trimIndent()

        val file = tempDir.resolve("sess-1.jsonl")
        Files.writeString(file, jsonl)

        val session = source.parse(file)

        assertThat(session.provider).isEqualTo(SessionProvider.CLAUDE)
        assertThat(session.sessionId).isEqualTo("sess-1")
        assertThat(session.cwd).isEqualTo("/home/user/project")
        assertThat(session.messages).hasSize(2)
        assertThat(session.messages[0].type).isEqualTo(NormalizedMessageType.USER)
        assertThat(session.messages[0].textContent).isEqualTo("hello")
        assertThat(session.messages[1].type).isEqualTo(NormalizedMessageType.ASSISTANT_TEXT)
        assertThat(session.messages[1].textContent).isEqualTo("Hi there!")
    }

    @Test
    fun `parse maps tool_use to ASSISTANT_TOOL_USE`() {
        val jsonl = """
            {"type":"assistant","message":{"role":"assistant","content":[{"type":"tool_use","name":"Bash","input":{"command":"ls"}}]},"uuid":"msg-1","timestamp":"2026-03-15T05:44:00.000Z","sessionId":"sess-1","cwd":"/project"}
        """.trimIndent()

        val file = tempDir.resolve("sess-2.jsonl")
        Files.writeString(file, jsonl)

        val session = source.parse(file)

        assertThat(session.messages).hasSize(1)
        assertThat(session.messages[0].type).isEqualTo(NormalizedMessageType.ASSISTANT_TOOL_USE)
        assertThat(session.messages[0].toolName).isEqualTo("Bash")
    }

    @Test
    fun `parse skips file-history-snapshot and last-prompt`() {
        val jsonl = """
            {"type":"file-history-snapshot","messageId":"abc","snapshot":{"messageId":"abc","trackedFileBackups":{},"timestamp":"2026-03-15T05:43:55.787Z"},"isSnapshotUpdate":false}
            {"type":"user","message":{"role":"user","content":"test"},"uuid":"msg-1","timestamp":"2026-03-15T05:44:00.000Z","sessionId":"sess-1","cwd":"/project"}
            {"type":"last-prompt"}
        """.trimIndent()

        val file = tempDir.resolve("sess-3.jsonl")
        Files.writeString(file, jsonl)

        val session = source.parse(file)

        assertThat(session.messages).hasSize(1)
        assertThat(session.messages[0].textContent).isEqualTo("test")
    }

    @Test
    fun `parse includes sourcePath`() {
        val jsonl = """
            {"type":"user","message":{"role":"user","content":"hello"},"uuid":"msg-1","timestamp":"2026-03-15T05:44:00.000Z","sessionId":"sess-1","cwd":"/project"}
        """.trimIndent()

        val file = tempDir.resolve("sess-4.jsonl")
        Files.writeString(file, jsonl)

        val session = source.parse(file)

        assertThat(session.sourcePath).isEqualTo(file)
    }
}

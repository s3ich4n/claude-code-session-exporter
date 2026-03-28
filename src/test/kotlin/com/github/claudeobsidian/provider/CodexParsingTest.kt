package com.github.claudeobsidian.provider

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class CodexParsingTest {

    private val source = CodexSessionSource()

    @TempDir
    lateinit var tempDir: Path

    private fun writeFixture(name: String, content: String): Path {
        val file = tempDir.resolve(name)
        Files.writeString(file, content)
        return file
    }

    @Test
    fun `parses session_meta for metadata`() {
        val jsonl = """
            {"timestamp":"2026-03-27T10:00:00.000Z","type":"session_meta","payload":{"id":"a1b2c3d4-e5f6-7890-abcd-ef1234567890","cwd":"/home/user/project","cli_version":"1.2.3","source":"cli","originator":"user","git":{"branch":"main","commit_hash":"abc123","repository_url":"https://github.com/user/repo"}}}
        """.trimIndent()

        val session = source.parse(writeFixture("rollout-test.jsonl", jsonl))

        assertThat(session.provider).isEqualTo(SessionProvider.CODEX)
        assertThat(session.sessionId).isEqualTo("a1b2c3d4-e5f6-7890-abcd-ef1234567890")
        assertThat(session.cwd).isEqualTo("/home/user/project")
        assertThat(session.rawMetadata["cli_version"]).isEqualTo("1.2.3")
        assertThat(session.rawMetadata["source"]).isEqualTo("cli")
        assertThat(session.rawMetadata["git_branch"]).isEqualTo("main")
    }

    @Test
    fun `parses response_item with text output`() {
        val jsonl = """
            {"timestamp":"2026-03-27T10:00:00.000Z","type":"session_meta","payload":{"id":"sess-1","cwd":"/project","cli_version":"1.0","source":"cli","originator":"user"}}
            {"timestamp":"2026-03-27T10:00:05.000Z","type":"response_item","payload":{"type":"message","role":"assistant","content":[{"type":"output_text","text":"Here is the result"}]}}
        """.trimIndent()

        val session = source.parse(writeFixture("rollout-text.jsonl", jsonl))

        assertThat(session.messages).hasSize(1)
        assertThat(session.messages[0].type).isEqualTo(NormalizedMessageType.ASSISTANT_TEXT)
        assertThat(session.messages[0].textContent).isEqualTo("Here is the result")
    }

    @Test
    fun `parses response_item with function call`() {
        val jsonl = """
            {"timestamp":"2026-03-27T10:00:00.000Z","type":"session_meta","payload":{"id":"sess-1","cwd":"/project","cli_version":"1.0","source":"cli","originator":"user"}}
            {"timestamp":"2026-03-27T10:00:05.000Z","type":"response_item","payload":{"type":"function_call","name":"shell","arguments":"{\"command\":\"ls -la\"}"}}
        """.trimIndent()

        val session = source.parse(writeFixture("rollout-func.jsonl", jsonl))

        assertThat(session.messages).hasSize(1)
        assertThat(session.messages[0].type).isEqualTo(NormalizedMessageType.ASSISTANT_TOOL_USE)
        assertThat(session.messages[0].toolName).isEqualTo("shell")
        assertThat(session.messages[0].toolInput).contains("ls -la")
    }

    @Test
    fun `parses response_item with user input message`() {
        val jsonl = """
            {"timestamp":"2026-03-27T10:00:00.000Z","type":"session_meta","payload":{"id":"sess-1","cwd":"/project","cli_version":"1.0","source":"cli","originator":"user"}}
            {"timestamp":"2026-03-27T10:00:01.000Z","type":"response_item","payload":{"type":"message","role":"user","content":[{"type":"input_text","text":"fix this bug"}]}}
        """.trimIndent()

        val session = source.parse(writeFixture("rollout-user.jsonl", jsonl))

        assertThat(session.messages).hasSize(1)
        assertThat(session.messages[0].type).isEqualTo(NormalizedMessageType.USER)
        assertThat(session.messages[0].textContent).isEqualTo("fix this bug")
    }

    @Test
    fun `parses compacted as SYSTEM message`() {
        val jsonl = """
            {"timestamp":"2026-03-27T10:00:00.000Z","type":"session_meta","payload":{"id":"sess-1","cwd":"/project","cli_version":"1.0","source":"cli","originator":"user"}}
            {"timestamp":"2026-03-27T10:05:00.000Z","type":"compacted","payload":{"message":"Context compacted: implemented auth module"}}
        """.trimIndent()

        val session = source.parse(writeFixture("rollout-compacted.jsonl", jsonl))

        assertThat(session.messages).hasSize(1)
        assertThat(session.messages[0].type).isEqualTo(NormalizedMessageType.SYSTEM)
        assertThat(session.messages[0].textContent).contains("Context compacted")
    }

    @Test
    fun `skips turn_context and event_msg`() {
        val jsonl = """
            {"timestamp":"2026-03-27T10:00:00.000Z","type":"session_meta","payload":{"id":"sess-1","cwd":"/project","cli_version":"1.0","source":"cli","originator":"user"}}
            {"timestamp":"2026-03-27T10:00:01.000Z","type":"turn_context","payload":{"model":"o3","cwd":"/project","approval_policy":"suggest"}}
            {"timestamp":"2026-03-27T10:00:02.000Z","type":"event_msg","payload":{"message":"some event"}}
            {"timestamp":"2026-03-27T10:00:03.000Z","type":"response_item","payload":{"type":"message","role":"assistant","content":[{"type":"output_text","text":"done"}]}}
        """.trimIndent()

        val session = source.parse(writeFixture("rollout-skip.jsonl", jsonl))

        assertThat(session.messages).hasSize(1)
        assertThat(session.messages[0].textContent).isEqualTo("done")
    }

    @Test
    fun `parses full conversation flow`() {
        val jsonl = """
            {"timestamp":"2026-03-27T10:00:00.000Z","type":"session_meta","payload":{"id":"full-sess","cwd":"/home/user/app","cli_version":"1.5.0","source":"cli","originator":"user","git":{"branch":"feature/auth","commit_hash":"def456"}}}
            {"timestamp":"2026-03-27T10:00:01.000Z","type":"turn_context","payload":{"model":"o3","cwd":"/home/user/app"}}
            {"timestamp":"2026-03-27T10:00:02.000Z","type":"response_item","payload":{"type":"message","role":"user","content":[{"type":"input_text","text":"add login endpoint"}]}}
            {"timestamp":"2026-03-27T10:00:05.000Z","type":"response_item","payload":{"type":"message","role":"assistant","content":[{"type":"output_text","text":"I'll create a login endpoint."}]}}
            {"timestamp":"2026-03-27T10:00:10.000Z","type":"response_item","payload":{"type":"function_call","name":"write_file","arguments":"{\"path\":\"src/auth.ts\",\"content\":\"..\"}"}}
            {"timestamp":"2026-03-27T10:00:15.000Z","type":"response_item","payload":{"type":"message","role":"assistant","content":[{"type":"output_text","text":"Done. The login endpoint is ready."}]}}
            {"timestamp":"2026-03-27T10:05:00.000Z","type":"compacted","payload":{"message":"Context compacted: added login endpoint"}}
        """.trimIndent()

        val session = source.parse(writeFixture("rollout-full.jsonl", jsonl))

        assertThat(session.sessionId).isEqualTo("full-sess")
        assertThat(session.cwd).isEqualTo("/home/user/app")
        assertThat(session.rawMetadata["git_branch"]).isEqualTo("feature/auth")
        assertThat(session.messages).hasSize(5)
        assertThat(session.messages[0].type).isEqualTo(NormalizedMessageType.USER)
        assertThat(session.messages[1].type).isEqualTo(NormalizedMessageType.ASSISTANT_TEXT)
        assertThat(session.messages[2].type).isEqualTo(NormalizedMessageType.ASSISTANT_TOOL_USE)
        assertThat(session.messages[2].toolName).isEqualTo("write_file")
        assertThat(session.messages[3].type).isEqualTo(NormalizedMessageType.ASSISTANT_TEXT)
        assertThat(session.messages[4].type).isEqualTo(NormalizedMessageType.SYSTEM)
    }

    @Test
    fun `handles empty file gracefully`() {
        val session = source.parse(writeFixture("rollout-empty.jsonl", ""))

        assertThat(session.sessionId).isNotBlank()
        assertThat(session.messages).isEmpty()
    }

    @Test
    fun `handles file with only session_meta`() {
        val jsonl = """
            {"timestamp":"2026-03-27T10:00:00.000Z","type":"session_meta","payload":{"id":"meta-only","cwd":"/project","cli_version":"1.0","source":"cli","originator":"user"}}
        """.trimIndent()

        val session = source.parse(writeFixture("rollout-meta-only.jsonl", jsonl))

        assertThat(session.sessionId).isEqualTo("meta-only")
        assertThat(session.messages).isEmpty()
    }

    @Test
    fun `includes sourcePath in parsed session`() {
        val jsonl = """
            {"timestamp":"2026-03-27T10:00:00.000Z","type":"session_meta","payload":{"id":"sess-1","cwd":"/project","cli_version":"1.0","source":"cli","originator":"user"}}
        """.trimIndent()

        val file = writeFixture("rollout-path.jsonl", jsonl)
        val session = source.parse(file)

        assertThat(session.sourcePath).isEqualTo(file)
    }
}

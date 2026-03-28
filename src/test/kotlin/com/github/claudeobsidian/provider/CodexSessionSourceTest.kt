package com.github.claudeobsidian.provider

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class CodexSessionSourceTest {

    private val source = CodexSessionSource()

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `provider is CODEX`() {
        assertThat(source.provider).isEqualTo(SessionProvider.CODEX)
    }

    @Test
    fun `discover finds rollout JSONL files in date-partitioned directories`() {
        val sessionsDir = tempDir.resolve("sessions/2026/03/27")
        Files.createDirectories(sessionsDir)
        Files.writeString(sessionsDir.resolve("rollout-2026-03-27T10-00-00-abc12345.jsonl"), "{}")
        Files.writeString(sessionsDir.resolve("rollout-2026-03-27T14-30-00-def67890.jsonl"), "{}")

        val sessions = source.discover(tempDir)

        assertThat(sessions).hasSize(2)
        assertThat(sessions.map { it.fileName.toString() })
            .allMatch { it.startsWith("rollout-") && it.endsWith(".jsonl") }
    }

    @Test
    fun `discover finds files across multiple date directories`() {
        val day1 = tempDir.resolve("sessions/2026/03/26")
        val day2 = tempDir.resolve("sessions/2026/03/27")
        Files.createDirectories(day1)
        Files.createDirectories(day2)
        Files.writeString(day1.resolve("rollout-2026-03-26T10-00-00-aaa11111.jsonl"), "{}")
        Files.writeString(day2.resolve("rollout-2026-03-27T10-00-00-bbb22222.jsonl"), "{}")

        val sessions = source.discover(tempDir)

        assertThat(sessions).hasSize(2)
    }

    @Test
    fun `discover ignores non-rollout files`() {
        val sessionsDir = tempDir.resolve("sessions/2026/03/27")
        Files.createDirectories(sessionsDir)
        Files.writeString(sessionsDir.resolve("rollout-2026-03-27T10-00-00-abc12345.jsonl"), "{}")
        Files.writeString(sessionsDir.resolve("other-file.jsonl"), "{}")
        Files.writeString(sessionsDir.resolve("rollout-readme.txt"), "not a session")

        val sessions = source.discover(tempDir)

        assertThat(sessions).hasSize(1)
        assertThat(sessions[0].fileName.toString()).startsWith("rollout-")
    }

    @Test
    fun `discover returns empty when sessions directory does not exist`() {
        val sessions = source.discover(tempDir)
        assertThat(sessions).isEmpty()
    }

    @Test
    fun `discover returns empty when sessions directory is empty`() {
        Files.createDirectories(tempDir.resolve("sessions"))
        val sessions = source.discover(tempDir)
        assertThat(sessions).isEmpty()
    }

    @Test
    fun `parse throws UnsupportedOperationException`() {
        val file = tempDir.resolve("rollout-test.jsonl")
        Files.writeString(file, "{}")

        assertThatThrownBy { source.parse(file) }
            .isInstanceOf(UnsupportedOperationException::class.java)
    }
}

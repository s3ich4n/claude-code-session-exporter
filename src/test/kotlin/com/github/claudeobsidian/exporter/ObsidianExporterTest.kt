package com.github.claudeobsidian.exporter

import com.github.claudeobsidian.provider.NormalizedMessage
import com.github.claudeobsidian.provider.NormalizedMessageType
import com.github.claudeobsidian.provider.NormalizedSession
import com.github.claudeobsidian.provider.SessionProvider
import com.github.claudeobsidian.settings.PluginSettings
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.time.LocalDate

class ObsidianExporterTest {

    @TempDir
    lateinit var vaultDir: Path

    private fun createExporter(
        subDir: String = "claude-sessions",
        mode: PluginSettings.ExportMode = PluginSettings.ExportMode.PER_SESSION
    ) = ObsidianExporter(vaultDir, subDir, mode)

    private fun sampleSession(
        sessionId: String = "test-session-123",
        provider: SessionProvider = SessionProvider.CLAUDE,
        projectKey: String = "-home-user-myproject",
        cwd: String = "/home/user/myproject",
        startedAt: Instant = Instant.parse("2026-03-15T10:00:00Z"),
        messages: List<NormalizedMessage> = listOf(
            NormalizedMessage(
                type = NormalizedMessageType.USER,
                textContent = "hello",
                toolName = null,
                toolInput = null,
                timestamp = Instant.parse("2026-03-15T10:00:00Z")
            ),
            NormalizedMessage(
                type = NormalizedMessageType.ASSISTANT_TEXT,
                textContent = "Hi there!",
                toolName = null,
                toolInput = null,
                timestamp = Instant.parse("2026-03-15T10:00:05Z")
            )
        )
    ) = NormalizedSession(
        provider = provider,
        sessionId = sessionId,
        sourcePath = Path.of("/tmp/fake.jsonl"),
        projectKey = projectKey,
        startedAt = startedAt,
        updatedAt = null,
        cwd = cwd,
        messages = messages
    )

    @Nested
    inner class PerSessionMode {

        @Test
        fun `exports session to individual file`() {
            val exporter = createExporter()
            val session = sampleSession()

            val outputFile = exporter.export(session)

            assertThat(outputFile).exists()
            assertThat(outputFile.fileName.toString()).isEqualTo("test-ses.md")
            val content = Files.readString(outputFile)
            assertThat(content).contains("session_id: \"test-session-123\"")
            assertThat(content).contains("### User")
            assertThat(content).contains("hello")
            assertThat(content).contains("### Assistant")
            assertThat(content).contains("Hi there!")
        }

        @Test
        fun `creates file under date subdirectory`() {
            val exporter = createExporter()
            val session = sampleSession()

            val outputFile = exporter.export(session)

            assertThat(outputFile.parent.fileName.toString()).isEqualTo("2026-03-15")
            assertThat(outputFile.parent.parent.fileName.toString()).isEqualTo("claude-sessions")
        }

        @Test
        fun `includes YAML frontmatter with session metadata`() {
            val exporter = createExporter()
            val session = sampleSession()

            val outputFile = exporter.export(session)
            val content = Files.readString(outputFile)

            assertThat(content).startsWith("---\ntags:")
            assertThat(content).contains("claude-session")
            assertThat(content).contains("date: 2026-03-15")
            assertThat(content).contains("session_id: \"test-session-123\"")
            assertThat(content).contains("project: \"user/myproject\"")
            assertThat(content).contains("cwd: \"/home/user/myproject\"")
        }

        @Test
        fun `includes provider tag in frontmatter`() {
            val exporter = createExporter()
            val session = sampleSession()

            val outputFile = exporter.export(session)
            val content = Files.readString(outputFile)

            assertThat(content).contains("provider: claude")
            assertThat(content).contains("provider/claude")
        }

        @Test
        fun `skips already exported session`() {
            val exporter = createExporter()
            val session = sampleSession()

            val first = exporter.export(session)
            val firstContent = Files.readString(first)

            val second = exporter.export(session)
            val secondContent = Files.readString(second)

            assertThat(secondContent).isEqualTo(firstContent)
        }

        @Test
        fun `two sessions on same day create separate files`() {
            val exporter = createExporter()
            val session1 = sampleSession(sessionId = "sess-aaa-111")
            val session2 = sampleSession(sessionId = "sess-bbb-222")

            val file1 = exporter.export(session1)
            val file2 = exporter.export(session2)

            assertThat(file1).isNotEqualTo(file2)
            assertThat(file1.fileName.toString()).isEqualTo("sess-aaa.md")
            assertThat(file2.fileName.toString()).isEqualTo("sess-bbb.md")
        }

        @Test
        fun `isAlreadyExported returns false for new session`() {
            val exporter = createExporter()
            assertThat(exporter.isAlreadyExported("new-session", LocalDate.of(2026, 3, 15))).isFalse()
        }

        @Test
        fun `isAlreadyExported returns true after export`() {
            val exporter = createExporter()
            exporter.export(sampleSession())
            assertThat(exporter.isAlreadyExported("test-session-123", LocalDate.of(2026, 3, 15))).isTrue()
        }
    }

    @Nested
    inner class DailyMode {

        @Test
        fun `exports session to daily markdown file`() {
            val exporter = createExporter(mode = PluginSettings.ExportMode.DAILY)
            val session = sampleSession()

            val outputFile = exporter.export(session)

            assertThat(outputFile).exists()
            assertThat(outputFile.fileName.toString()).isEqualTo("2026-03-15.md")
            val content = Files.readString(outputFile)
            assertThat(content).contains("# Sessions — 2026-03-15")
            assertThat(content).contains("session:test-session-123")
        }

        @Test
        fun `appends second session to same day`() {
            val exporter = createExporter(mode = PluginSettings.ExportMode.DAILY)
            val session1 = sampleSession(sessionId = "sess-1")
            val session2 = sampleSession(
                sessionId = "sess-2",
                startedAt = Instant.parse("2026-03-15T14:00:00Z"),
                messages = listOf(
                    NormalizedMessage(
                        type = NormalizedMessageType.USER,
                        textContent = "second session",
                        toolName = null,
                        toolInput = null,
                        timestamp = Instant.parse("2026-03-15T14:00:00Z")
                    )
                )
            )

            exporter.export(session1)
            exporter.export(session2)

            val content = Files.readString(exporter.resolveDailyFile(LocalDate.of(2026, 3, 15)))
            assertThat(content).contains("session:sess-1")
            assertThat(content).contains("session:sess-2")
            assertThat(content).contains("second session")
        }

        @Test
        fun `skips already exported session in daily mode`() {
            val exporter = createExporter(mode = PluginSettings.ExportMode.DAILY)
            val session = sampleSession()

            exporter.export(session)
            val first = Files.readString(exporter.resolveDailyFile(LocalDate.of(2026, 3, 15)))

            exporter.export(session)
            val second = Files.readString(exporter.resolveDailyFile(LocalDate.of(2026, 3, 15)))

            assertThat(second).isEqualTo(first)
        }

        @Test
        fun `creates file in correct subdirectory`() {
            val exporter = createExporter("my-notes", PluginSettings.ExportMode.DAILY)
            val session = sampleSession()

            val outputFile = exporter.export(session)

            assertThat(outputFile.parent.fileName.toString()).isEqualTo("my-notes")
        }

        @Test
        fun `includes provider in daily section header`() {
            val exporter = createExporter(mode = PluginSettings.ExportMode.DAILY)
            val session = sampleSession()

            exporter.export(session)

            val content = Files.readString(exporter.resolveDailyFile(LocalDate.of(2026, 3, 15)))
            assertThat(content).contains("[claude]")
        }
    }

    @Nested
    inner class Rendering {

        @Test
        fun `renders tool use with tool name`() {
            val exporter = createExporter()
            val session = sampleSession(
                messages = listOf(
                    NormalizedMessage(
                        type = NormalizedMessageType.ASSISTANT_TOOL_USE,
                        textContent = "",
                        toolName = "Bash",
                        toolInput = """{"command":"git status"}""",
                        timestamp = Instant.parse("2026-03-15T10:00:05Z")
                    )
                )
            )

            val outputFile = exporter.export(session)
            val content = Files.readString(outputFile)

            assertThat(content).contains("#### Tool: `Bash`")
            assertThat(content).contains("""{"command":"git status"}""")
        }

        @Test
        fun `strips internal tags from user messages`() {
            val cleaned = ObsidianExporter.stripInternalTags(
                "<system-reminder>some reminder</system-reminder>actual message"
            )
            assertThat(cleaned).isEqualTo("actual message")
        }

        @Test
        fun `strips command tags from user messages`() {
            val cleaned = ObsidianExporter.stripInternalTags(
                "<command-name>/login</command-name><command-message>login</command-message>"
            )
            assertThat(cleaned).isBlank()
        }

        @Test
        fun `summarizeToolInput truncates long input`() {
            val longInput = "a".repeat(600)
            val result = ObsidianExporter.summarizeToolInput(longInput)
            assertThat(result).contains("...")
            assertThat(result.length).isLessThan(longInput.length + 20)
        }

        @Test
        fun `summarizeToolInput preserves short input`() {
            val shortInput = """{"command":"ls"}"""
            val result = ObsidianExporter.summarizeToolInput(shortInput)
            assertThat(result).contains(shortInput)
            assertThat(result).doesNotContain("...")
        }

        @Test
        fun `extracts readable project name from path`() {
            val exporter = createExporter()
            val session = sampleSession(projectKey = "-home-user-workspace-myproject")
            val rendered = exporter.renderSessionSection(session)
            assertThat(rendered).contains("workspace/myproject")
        }
    }

    @Nested
    inner class MultiProvider {

        @Test
        fun `codex session includes codex provider tag`() {
            val exporter = createExporter()
            val session = sampleSession(provider = SessionProvider.CODEX)

            val outputFile = exporter.export(session)
            val content = Files.readString(outputFile)

            assertThat(content).contains("provider: codex")
            assertThat(content).contains("provider/codex")
        }
    }
}

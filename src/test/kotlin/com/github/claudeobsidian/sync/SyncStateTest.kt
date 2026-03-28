package com.github.claudeobsidian.sync

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class SyncStateTest {

    @TempDir
    lateinit var tempDir: Path

    private fun createSyncState(): SyncState {
        return SyncState(tempDir.resolve(".sync-state.json"))
    }

    private fun createSourceFile(name: String, content: String = "test content"): Path {
        val file = tempDir.resolve(name)
        Files.writeString(file, content)
        return file
    }

    @Test
    fun `isUpToDate returns false for unknown session`() {
        val state = createSyncState()
        val file = createSourceFile("session.jsonl")

        assertThat(state.isUpToDate("claude:session.jsonl", file)).isFalse()
    }

    @Test
    fun `isUpToDate returns true after markExported`() {
        val state = createSyncState()
        val file = createSourceFile("session.jsonl")

        state.markExported("claude:session.jsonl", file, "/vault/output.md")

        assertThat(state.isUpToDate("claude:session.jsonl", file)).isTrue()
    }

    @Test
    fun `isUpToDate returns false after source file changes`() {
        val state = createSyncState()
        val file = createSourceFile("session.jsonl", "original")

        state.markExported("claude:session.jsonl", file, "/vault/output.md")

        // Modify the file
        Thread.sleep(10) // ensure mtime differs
        Files.writeString(file, "modified content that is longer")

        assertThat(state.isUpToDate("claude:session.jsonl", file)).isFalse()
    }

    @Test
    fun `persists state across instances`() {
        val stateFile = tempDir.resolve(".sync-state.json")
        val file = createSourceFile("session.jsonl")

        val state1 = SyncState(stateFile)
        state1.markExported("claude:session.jsonl", file, "/vault/output.md")

        val state2 = SyncState(stateFile)
        assertThat(state2.isUpToDate("claude:session.jsonl", file)).isTrue()
    }

    @Test
    fun `handles multiple sessions`() {
        val state = createSyncState()
        val file1 = createSourceFile("session-a.jsonl")
        val file2 = createSourceFile("session-b.jsonl")

        state.markExported("claude:session-a.jsonl", file1, "/vault/a.md")
        state.markExported("codex:session-b.jsonl", file2, "/vault/b.md")

        assertThat(state.isUpToDate("claude:session-a.jsonl", file1)).isTrue()
        assertThat(state.isUpToDate("codex:session-b.jsonl", file2)).isTrue()
        assertThat(state.isUpToDate("claude:session-c.jsonl", file1)).isFalse()
    }

    @Test
    fun `load returns empty map when state file does not exist`() {
        val state = createSyncState()
        assertThat(state.load()).isEmpty()
    }

    @Test
    fun `handles corrupted state file gracefully`() {
        val stateFile = tempDir.resolve(".sync-state.json")
        Files.writeString(stateFile, "not valid json{{{")

        val state = SyncState(stateFile)
        assertThat(state.isUpToDate("any", tempDir.resolve("nothing"))).isFalse()
    }

    @Test
    fun `state file is valid JSON after write`() {
        val stateFile = tempDir.resolve(".sync-state.json")
        val state = SyncState(stateFile)
        val file = createSourceFile("test.jsonl")

        state.markExported("key", file, "/out.md")

        val content = Files.readString(stateFile)
        assertThat(content).contains("\"version\": 1")
        assertThat(content).contains("\"sessions\"")
        assertThat(content).contains("\"key\"")
    }

    @Test
    fun `isUpToDate returns false when source file is deleted`() {
        val state = createSyncState()
        val file = createSourceFile("session.jsonl")

        state.markExported("key", file, "/out.md")
        Files.delete(file)

        assertThat(state.isUpToDate("key", file)).isFalse()
    }
}

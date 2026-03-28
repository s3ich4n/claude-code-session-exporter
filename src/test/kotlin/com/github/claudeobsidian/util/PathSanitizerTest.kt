package com.github.claudeobsidian.util

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class PathSanitizerTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `sanitizeComponent removes path separators`() {
        assertThat(PathSanitizer.sanitizeComponent("a/b\\c")).isEqualTo("abc")
    }

    @Test
    fun `sanitizeComponent removes dot-dot`() {
        assertThat(PathSanitizer.sanitizeComponent("../../../etc/passwd")).isEqualTo("etcpasswd")
    }

    @Test
    fun `sanitizeComponent replaces unsafe chars with underscore`() {
        assertThat(PathSanitizer.sanitizeComponent("hello world!@#")).isEqualTo("hello_world___")
    }

    @Test
    fun `sanitizeComponent preserves safe chars`() {
        assertThat(PathSanitizer.sanitizeComponent("2026-03-27")).isEqualTo("2026-03-27")
        assertThat(PathSanitizer.sanitizeComponent("test-ses")).isEqualTo("test-ses")
        assertThat(PathSanitizer.sanitizeComponent("a1b2c3d4")).isEqualTo("a1b2c3d4")
    }

    @Test
    fun `sanitizeComponent enforces max length`() {
        val long = "a".repeat(300)
        assertThat(PathSanitizer.sanitizeComponent(long, 100)).hasSize(100)
    }

    @Test
    fun `sanitizeComponent returns unnamed for blank input`() {
        assertThat(PathSanitizer.sanitizeComponent("")).isEqualTo("unnamed")
        assertThat(PathSanitizer.sanitizeComponent("///")).isEqualTo("unnamed")
    }

    @Test
    fun `assertInsideRoot passes for valid path`() {
        val root = tempDir
        val child = root.resolve("sub/file.md")
        PathSanitizer.assertInsideRoot(child, root)
    }

    @Test
    fun `assertInsideRoot throws for escaped path`() {
        val root = tempDir.resolve("vault")
        val escaped = tempDir.resolve("vault/../outside/file.md")

        assertThatThrownBy { PathSanitizer.assertInsideRoot(escaped, root) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("escapes vault root")
    }

    @Test
    fun `assertInsideRoot throws for completely different path`() {
        val root = tempDir.resolve("vault")
        val other = Path.of("/tmp/evil/file.md")

        assertThatThrownBy { PathSanitizer.assertInsideRoot(other, root) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }
}

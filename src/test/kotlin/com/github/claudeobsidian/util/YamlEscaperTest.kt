package com.github.claudeobsidian.util

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class YamlEscaperTest {

    @Test
    fun `quotes simple string`() {
        assertThat(YamlEscaper.quote("hello")).isEqualTo("\"hello\"")
    }

    @Test
    fun `escapes double quotes`() {
        assertThat(YamlEscaper.quote("""say "hi"""")).isEqualTo(""""say \"hi\""""")
    }

    @Test
    fun `escapes backslashes`() {
        assertThat(YamlEscaper.quote("path\\to\\file")).isEqualTo("\"path\\\\to\\\\file\"")
    }

    @Test
    fun `escapes newlines`() {
        assertThat(YamlEscaper.quote("line1\nline2")).isEqualTo("\"line1\\nline2\"")
    }

    @Test
    fun `escapes carriage returns`() {
        assertThat(YamlEscaper.quote("a\rb")).isEqualTo("\"a\\rb\"")
    }

    @Test
    fun `truncates long values`() {
        val long = "x".repeat(600)
        val result = YamlEscaper.quote(long, 100)
        // 100 chars + 2 quotes
        assertThat(result).hasSize(102)
    }

    @Test
    fun `handles colons safely`() {
        val result = YamlEscaper.quote("key: value")
        assertThat(result).isEqualTo("\"key: value\"")
    }

    @Test
    fun `handles empty string`() {
        assertThat(YamlEscaper.quote("")).isEqualTo("\"\"")
    }
}

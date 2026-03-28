package com.github.claudeobsidian.util

object YamlEscaper {

    fun quote(value: String, maxLength: Int = 500): String {
        val truncated = value.take(maxLength)
        val escaped = truncated
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
        return "\"$escaped\""
    }
}

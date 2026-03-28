package com.github.claudeobsidian.util

import java.nio.file.Path

object PathSanitizer {

    private val UNSAFE_CHARS = Regex("[^a-zA-Z0-9._-]")

    fun sanitizeComponent(name: String, maxLength: Int = 255): String {
        return name
            .replace("/", "")
            .replace("\\", "")
            .replace("..", "")
            .replace(UNSAFE_CHARS, "_")
            .take(maxLength)
            .ifBlank { "unnamed" }
    }

    fun assertInsideRoot(path: Path, root: Path) {
        val normalizedPath = path.normalize().toAbsolutePath()
        val normalizedRoot = root.normalize().toAbsolutePath()
        require(normalizedPath.startsWith(normalizedRoot)) {
            "Resolved path $normalizedPath escapes vault root $normalizedRoot"
        }
    }
}

package com.github.claudeobsidian.provider

import java.nio.file.Files
import java.nio.file.Path

class CodexSessionSource : SessionSource {

    override val provider = SessionProvider.CODEX

    override fun discover(baseDir: Path): List<Path> {
        val sessionsDir = baseDir.resolve("sessions")
        if (!Files.isDirectory(sessionsDir)) return emptyList()

        return Files.walk(sessionsDir, 4)
            .filter { it.fileName.toString().startsWith("rollout-") && it.toString().endsWith(".jsonl") }
            .toList()
    }

    override fun parse(sessionFile: Path): NormalizedSession {
        // Phase 3: parsing will be implemented in #4
        throw UnsupportedOperationException("Codex parsing not yet implemented")
    }
}

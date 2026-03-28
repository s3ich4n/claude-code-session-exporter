package com.github.claudeobsidian.provider

import java.nio.file.Path

interface SessionSource {
    val provider: SessionProvider
    fun discover(baseDir: Path): List<Path>
    fun parse(sessionFile: Path): NormalizedSession
}

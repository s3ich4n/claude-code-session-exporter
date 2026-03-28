package com.github.claudeobsidian.services

import com.github.claudeobsidian.exporter.ObsidianExporter
import com.github.claudeobsidian.provider.ClaudeSessionSource
import com.github.claudeobsidian.provider.SessionSource
import com.github.claudeobsidian.settings.PluginSettings
import com.intellij.openapi.diagnostic.Logger
import java.nio.file.Paths
import java.time.ZoneId

class SyncService {

    private val logger = Logger.getInstance(SyncService::class.java)

    private val sources: List<SessionSource> = listOf(
        ClaudeSessionSource()
    )

    fun sync(): SyncResult {
        val settings = PluginSettings.getInstance().state

        if (settings.obsidianVaultDir.isBlank()) {
            return SyncResult(0, 0, "Obsidian vault directory not configured")
        }

        val vaultDir = Paths.get(settings.obsidianVaultDir)
        val exportMode = try {
            PluginSettings.ExportMode.valueOf(settings.exportMode)
        } catch (_: Exception) {
            PluginSettings.ExportMode.PER_SESSION
        }
        val exporter = ObsidianExporter(vaultDir, settings.obsidianSubDir, exportMode)

        var exported = 0
        var skipped = 0

        for (source in sources) {
            try {
                val baseDir = resolveBaseDir(source, settings)
                val sessionFiles = source.discover(baseDir)

                for (sessionFile in sessionFiles) {
                    try {
                        val session = source.parse(sessionFile)
                        val sessionDate = session.startedAt
                            .atZone(ZoneId.systemDefault())
                            .toLocalDate()

                        if (exporter.isAlreadyExported(session.sessionId, sessionDate)) {
                            skipped++
                            continue
                        }

                        exporter.export(session)
                        exported++
                    } catch (e: Exception) {
                        logger.warn("Failed to process session file: $sessionFile", e)
                    }
                }
            } catch (e: Exception) {
                logger.warn("Failed to discover sessions for provider ${source.provider}", e)
            }
        }

        return SyncResult(exported, skipped)
    }

    private fun resolveBaseDir(source: SessionSource, settings: PluginSettings.State): java.nio.file.Path {
        return when (source.provider) {
            com.github.claudeobsidian.provider.SessionProvider.CLAUDE -> Paths.get(settings.claudeBaseDir)
            com.github.claudeobsidian.provider.SessionProvider.CODEX -> Paths.get(settings.claudeBaseDir) // placeholder
        }
    }

    data class SyncResult(
        val exported: Int,
        val skipped: Int,
        val error: String? = null
    )
}

package com.github.claudeobsidian.services

import com.github.claudeobsidian.exporter.ObsidianExporter
import com.github.claudeobsidian.parser.SessionParser
import com.github.claudeobsidian.settings.PluginSettings
import com.intellij.openapi.diagnostic.Logger
import java.nio.file.Path
import java.nio.file.Paths
import java.time.ZoneId

class SyncService {

    private val logger = Logger.getInstance(SyncService::class.java)
    private val parser = SessionParser()

    fun sync(): SyncResult {
        val settings = PluginSettings.getInstance().state

        if (settings.obsidianVaultDir.isBlank()) {
            return SyncResult(0, 0, "Obsidian vault directory not configured")
        }

        val claudeBaseDir = Paths.get(settings.claudeBaseDir)
        val vaultDir = Paths.get(settings.obsidianVaultDir)
        val exportMode = try {
            PluginSettings.ExportMode.valueOf(settings.exportMode)
        } catch (_: Exception) {
            PluginSettings.ExportMode.PER_SESSION
        }
        val exporter = ObsidianExporter(vaultDir, settings.obsidianSubDir, exportMode)

        val sessionFiles = parser.discoverSessions(claudeBaseDir)
        var exported = 0
        var skipped = 0

        for (sessionFile in sessionFiles) {
            try {
                val session = parser.parseSessionFile(sessionFile)
                val sessionDate = session.metadata.startedAt
                    .atZone(ZoneId.systemDefault())
                    .toLocalDate()

                if (exporter.isAlreadyExported(session.metadata.sessionId, sessionDate)) {
                    skipped++
                    continue
                }

                exporter.export(session)
                exported++
            } catch (e: Exception) {
                logger.warn("Failed to process session file: $sessionFile", e)
            }
        }

        return SyncResult(exported, skipped)
    }

    data class SyncResult(
        val exported: Int,
        val skipped: Int,
        val error: String? = null
    )
}

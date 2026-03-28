package com.github.claudeobsidian.services

import com.github.claudeobsidian.exporter.ObsidianExporter
import com.github.claudeobsidian.provider.ClaudeSessionSource
import com.github.claudeobsidian.provider.CodexSessionSource
import com.github.claudeobsidian.provider.SessionProvider
import com.github.claudeobsidian.provider.SessionSource
import com.github.claudeobsidian.settings.PluginSettings
import com.github.claudeobsidian.sync.SyncState
import com.intellij.openapi.diagnostic.Logger
import java.nio.file.Paths
import java.time.ZoneId

class SyncService {

    private val logger = Logger.getInstance(SyncService::class.java)

    private val allSources: Map<SessionProvider, SessionSource> = mapOf(
        SessionProvider.CLAUDE to ClaudeSessionSource(),
        SessionProvider.CODEX to CodexSessionSource()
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
        val syncState = SyncState(vaultDir.resolve(settings.obsidianSubDir).resolve(".sync-state.json"))

        val enabledSources = resolveEnabledSources(settings)
        var exported = 0
        var skipped = 0

        for ((source, baseDir) in enabledSources) {
            try {
                val sessionFiles = source.discover(baseDir)

                for (sessionFile in sessionFiles) {
                    val stateKey = "${source.provider.name.lowercase()}:${sessionFile.fileName}"

                    if (syncState.isUpToDate(stateKey, sessionFile)) {
                        skipped++
                        continue
                    }

                    try {
                        val session = source.parse(sessionFile)
                        val sessionDate = session.startedAt
                            .atZone(ZoneId.systemDefault())
                            .toLocalDate()

                        val outputPath = exporter.export(session)
                        syncState.markExported(stateKey, sessionFile, outputPath.toString())
                        exported++
                    } catch (e: UnsupportedOperationException) {
                        logger.info("Parsing not yet implemented for ${source.provider}: $sessionFile")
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

    private fun resolveEnabledSources(settings: PluginSettings.State): List<Pair<SessionSource, java.nio.file.Path>> {
        val result = mutableListOf<Pair<SessionSource, java.nio.file.Path>>()

        if (settings.claudeEnabled) {
            allSources[SessionProvider.CLAUDE]?.let {
                result.add(it to Paths.get(settings.claudeBaseDir))
            }
        }

        if (settings.codexEnabled) {
            allSources[SessionProvider.CODEX]?.let {
                result.add(it to Paths.get(settings.codexBaseDir))
            }
        }

        return result
    }

    data class SyncResult(
        val exported: Int,
        val skipped: Int,
        val error: String? = null
    )
}

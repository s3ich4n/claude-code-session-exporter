package com.github.claudeobsidian.services

import com.github.claudeobsidian.settings.PluginSettings
import com.github.claudeobsidian.util.NotificationUtil
import com.intellij.openapi.Disposable
import com.intellij.openapi.components.Service
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

@Service(Service.Level.PROJECT)
class SessionWatcherService(private val project: Project) : Disposable {

    private val logger = Logger.getInstance(SessionWatcherService::class.java)
    private var scheduler: ScheduledExecutorService? = null
    private var scheduledTask: ScheduledFuture<*>? = null
    private val syncService = SyncService()

    fun start() {
        val settings = PluginSettings.getInstance().state
        if (!settings.enabled) {
            logger.info("Claude Code Obsidian Exporter is disabled")
            return
        }

        if (settings.obsidianVaultDir.isBlank()) {
            logger.info("Obsidian vault directory not configured, skipping")
            return
        }

        stop()

        scheduler = Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "claude-obsidian-watcher").apply { isDaemon = true }
        }

        scheduledTask = scheduler?.scheduleWithFixedDelay(
            ::pollAndSync,
            5L,
            settings.pollIntervalSeconds,
            TimeUnit.SECONDS
        )

        logger.info("Started session watcher, polling every ${settings.pollIntervalSeconds}s")
    }

    private fun pollAndSync() {
        try {
            val result = syncService.sync()
            if (result.error != null) {
                logger.warn("Sync error: ${result.error}")
                return
            }
            if (result.exported > 0) {
                NotificationUtil.info(
                    project,
                    "Exported ${result.exported} Claude session(s) to Obsidian"
                )
            }
        } catch (e: Exception) {
            logger.error("Error during sync", e)
        }
    }

    fun syncNow(): SyncService.SyncResult {
        return syncService.sync()
    }

    fun stop() {
        scheduledTask?.cancel(false)
        scheduler?.shutdown()
        scheduler = null
    }

    override fun dispose() {
        stop()
    }

    companion object {
        fun getInstance(project: Project): SessionWatcherService =
            project.getService(SessionWatcherService::class.java)
    }
}

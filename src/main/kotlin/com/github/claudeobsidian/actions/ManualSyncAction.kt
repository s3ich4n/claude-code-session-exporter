package com.github.claudeobsidian.actions

import com.github.claudeobsidian.services.SessionWatcherService
import com.github.claudeobsidian.util.NotificationUtil
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent

class ManualSyncAction : AnAction() {
    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val result = SessionWatcherService.getInstance(project).syncNow()

        if (result.error != null) {
            NotificationUtil.error(project, "Sync failed: ${result.error}")
        } else {
            NotificationUtil.info(
                project,
                "Sync complete: ${result.exported} exported, ${result.skipped} skipped"
            )
        }
    }
}

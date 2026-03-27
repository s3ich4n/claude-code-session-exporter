package com.github.claudeobsidian.services

import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity

class SessionWatcherStartupActivity : ProjectActivity {
    override suspend fun execute(project: Project) {
        SessionWatcherService.getInstance(project).start()
    }
}

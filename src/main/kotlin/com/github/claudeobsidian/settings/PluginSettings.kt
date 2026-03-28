package com.github.claudeobsidian.settings

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage

@Service(Service.Level.APP)
@State(
    name = "com.github.claudeobsidian.PluginSettings",
    storages = [Storage("ClaudeCodeObsidianExporter.xml")]
)
class PluginSettings : PersistentStateComponent<PluginSettings.State> {

    data class State(
        var claudeEnabled: Boolean = true,
        var claudeBaseDir: String = defaultClaudeBaseDir(),
        var codexEnabled: Boolean = false,
        var codexBaseDir: String = defaultCodexBaseDir(),
        var obsidianVaultDir: String = "",
        var obsidianSubDir: String = "claude-sessions",
        var exportMode: String = ExportMode.PER_SESSION.name,
        var pollIntervalSeconds: Long = 60,
        var enabled: Boolean = true
    )

    enum class ExportMode {
        DAILY,
        PER_SESSION
    }

    private var myState = State()

    override fun getState(): State = myState

    override fun loadState(state: State) {
        myState = state
    }

    companion object {
        fun getInstance(): PluginSettings =
            ApplicationManager.getApplication().getService(PluginSettings::class.java)

        fun defaultClaudeBaseDir(): String {
            val home = System.getProperty("user.home")
            return "$home/.claude"
        }

        fun defaultCodexBaseDir(): String {
            val envHome = System.getenv("CODEX_HOME")
            if (!envHome.isNullOrBlank()) return envHome
            val home = System.getProperty("user.home")
            return "$home/.codex"
        }
    }
}

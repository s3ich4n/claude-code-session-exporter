package com.github.claudeobsidian.settings

import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.options.Configurable
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBTextField
import com.intellij.ui.dsl.builder.panel
import javax.swing.DefaultComboBoxModel
import javax.swing.JComponent
import javax.swing.JPanel

class PluginSettingsConfigurable : Configurable {

    private var mainPanel: JPanel? = null
    private val claudeEnabledCheckbox = JBCheckBox("Enable Claude Code")
    private val claudeBaseDirField = TextFieldWithBrowseButton()
    private val codexEnabledCheckbox = JBCheckBox("Enable Codex CLI")
    private val codexBaseDirField = TextFieldWithBrowseButton()
    private val obsidianVaultField = TextFieldWithBrowseButton()
    private val obsidianSubDirField = JBTextField()
    private val exportModeCombo = ComboBox(DefaultComboBoxModel(arrayOf("Per Session", "Daily")))
    private val pollIntervalField = JBTextField()
    private val enabledCheckbox = JBCheckBox("Enable automatic syncing")

    override fun getDisplayName(): String = "Claude Code Obsidian Exporter"

    override fun createComponent(): JComponent {
        val folderDescriptor = FileChooserDescriptorFactory.createSingleFolderDescriptor()

        claudeBaseDirField.addBrowseFolderListener(
            "Select Claude Base Directory",
            "Directory where Claude Code stores data (usually ~/.claude)",
            null,
            folderDescriptor
        )
        codexBaseDirField.addBrowseFolderListener(
            "Select Codex Base Directory",
            "Directory where Codex CLI stores data (usually ~/.codex, or CODEX_HOME)",
            null,
            folderDescriptor
        )
        obsidianVaultField.addBrowseFolderListener(
            "Select Obsidian Vault Directory",
            "Root directory of your Obsidian vault",
            null,
            folderDescriptor
        )

        mainPanel = panel {
            group("Providers") {
                row {
                    cell(claudeEnabledCheckbox)
                }
                row("Claude base directory:") {
                    cell(claudeBaseDirField).resizableColumn()
                }
                separator()
                row {
                    cell(codexEnabledCheckbox)
                }
                row("Codex base directory:") {
                    cell(codexBaseDirField).resizableColumn()
                        .comment("Defaults to ~/.codex or \$CODEX_HOME")
                }
            }
            group("Output") {
                row("Obsidian vault directory:") {
                    cell(obsidianVaultField).resizableColumn()
                }
                row("Obsidian sub-directory:") {
                    cell(obsidianSubDirField).resizableColumn()
                        .comment("Folder inside vault for session notes (e.g. claude-sessions)")
                }
                row("Export mode:") {
                    cell(exportModeCombo)
                        .comment("Per Session: one file per session ID / Daily: all sessions grouped by date")
                }
            }
            group("Behavior") {
                row("Poll interval (seconds):") {
                    cell(pollIntervalField)
                }
                row {
                    cell(enabledCheckbox)
                }
            }
        }

        reset()
        return mainPanel!!
    }

    override fun isModified(): Boolean {
        val s = PluginSettings.getInstance().state
        return claudeEnabledCheckbox.isSelected != s.claudeEnabled ||
                claudeBaseDirField.text != s.claudeBaseDir ||
                codexEnabledCheckbox.isSelected != s.codexEnabled ||
                codexBaseDirField.text != s.codexBaseDir ||
                obsidianVaultField.text != s.obsidianVaultDir ||
                obsidianSubDirField.text != s.obsidianSubDir ||
                selectedExportMode() != s.exportMode ||
                pollIntervalField.text != s.pollIntervalSeconds.toString() ||
                enabledCheckbox.isSelected != s.enabled
    }

    override fun apply() {
        PluginSettings.getInstance().loadState(
            PluginSettings.State(
                claudeEnabled = claudeEnabledCheckbox.isSelected,
                claudeBaseDir = claudeBaseDirField.text,
                codexEnabled = codexEnabledCheckbox.isSelected,
                codexBaseDir = codexBaseDirField.text,
                obsidianVaultDir = obsidianVaultField.text,
                obsidianSubDir = obsidianSubDirField.text,
                exportMode = selectedExportMode(),
                pollIntervalSeconds = pollIntervalField.text.toLongOrNull() ?: 60,
                enabled = enabledCheckbox.isSelected
            )
        )
    }

    override fun reset() {
        val s = PluginSettings.getInstance().state
        claudeEnabledCheckbox.isSelected = s.claudeEnabled
        claudeBaseDirField.text = s.claudeBaseDir
        codexEnabledCheckbox.isSelected = s.codexEnabled
        codexBaseDirField.text = s.codexBaseDir
        obsidianVaultField.text = s.obsidianVaultDir
        obsidianSubDirField.text = s.obsidianSubDir
        exportModeCombo.selectedIndex = if (s.exportMode == PluginSettings.ExportMode.DAILY.name) 1 else 0
        pollIntervalField.text = s.pollIntervalSeconds.toString()
        enabledCheckbox.isSelected = s.enabled
    }

    override fun disposeUIResources() {
        mainPanel = null
    }

    private fun selectedExportMode(): String {
        return if (exportModeCombo.selectedIndex == 1) {
            PluginSettings.ExportMode.DAILY.name
        } else {
            PluginSettings.ExportMode.PER_SESSION.name
        }
    }
}

# Contributing

Thank you for your interest in contributing! This document provides a guide for getting started with the project.

## Tech Stack

| Tool | Version | Purpose |
|---|---|---|
| Kotlin | 2.3 | Plugin source code |
| Java | 21 (LTS) | JVM runtime |
| Gradle | 9.4 | Build system |
| IntelliJ Platform Gradle Plugin | 2.13.1 | JetBrains plugin build |
| JUnit 5 | 5.11.4 | Test framework |
| AssertJ | 3.27.3 | Test assertions |
| Gson | 2.11.0 | JSONL parsing |

## Development Setup

### Prerequisites

- [mise](https://mise.jdx.dev/) — Development tool version manager

### Installation

```bash
git clone <repository-url>
cd jetbrains-claude-code-extractor
mise install
```

`mise install` automatically installs Java, Kotlin, and Gradle as defined in `.mise.toml`.

### Build & Test

```bash
# Run tests
./gradlew test

# Build plugin
./gradlew buildPlugin

# Run in sandbox IDE (build + install + launch IDE)
./gradlew runIde
```

## Project Structure

```
src/main/kotlin/com/github/claudeobsidian/
├── parser/
│   ├── SessionModels.kt      # Session data models
│   └── SessionParser.kt      # JSONL parsing
├── exporter/
│   └── ObsidianExporter.kt   # Markdown conversion and file output
├── services/
│   ├── SyncService.kt        # Parse → export orchestration
│   ├── SessionWatcherService.kt       # Background polling
│   └── SessionWatcherStartupActivity.kt # Service startup on IDE launch
├── settings/
│   ├── PluginSettings.kt     # Persistent settings state
│   └── PluginSettingsConfigurable.kt  # Settings UI
├── actions/
│   └── ManualSyncAction.kt   # Manual sync via Tools menu
└── util/
    └── NotificationUtil.kt   # IDE notifications
```

### Claude Code Session Data Structure

The plugin reads data from `~/.claude/`:

- `sessions/{PID}.json` — Session metadata (sessionId, cwd, startedAt)
- `projects/{project-path}/{sessionId}.jsonl` — Full conversation content

JSONL record types:

| type | Description |
|---|---|
| `file-history-snapshot` | File state snapshot (ignored) |
| `user` | User message |
| `assistant` | Claude response (text / tool_use) |
| `last-prompt` | Conversation end marker (ignored) |

## How to Contribute

### Issues

- Please file bug reports and feature requests on GitHub Issues.
- Keep issue titles concise and include reproduction steps or expected behavior in the body.

### Pull Requests

1. Create a branch from `main`.
2. Write tests for your changes.
3. Make sure `./gradlew test` passes.
4. Open a PR.

### Commit Message Convention

Follow [Conventional Commits](https://www.conventionalcommits.org/):

```
feat: Add new feature
fix: Fix a bug
docs: Documentation changes
refactor: Code refactoring
test: Add or update tests
chore: Build, config, and other changes
```

### Code Style

- Follow the official [Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html).
- Use backtick syntax for test method names: `` `parses user message from JSONL`() ``

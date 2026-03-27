# Claude Code Obsidian Exporter

A JetBrains plugin that automatically exports Claude Code session history to an Obsidian vault.

Parses JSONL session files from `~/.claude/projects/`, converts them to markdown, and writes them to your Obsidian vault as daily or per-session notes.

## Features

- **Auto sync**: Background polling detects new sessions and exports them automatically when a project is opened
- **Manual sync**: Tools > Sync Claude Sessions to Obsidian
- **Export modes**:
  - **Per Session** (default): One file per session ID (`2026-03-27/7e1a8ac3.md`)
  - **Daily**: All sessions grouped into a single file per day (`2026-03-27.md`)
- **Deduplication**: Already exported sessions are skipped
- **YAML frontmatter**: Includes Obsidian tags, date, and session metadata
- **Internal tag stripping**: Automatically removes Claude internal tags like `<system-reminder>`, `<command-name>`, etc.

## Requirements

- JetBrains IDE 2024.3+ (IntelliJ IDEA, PyCharm, WebStorm, and all other JetBrains IDEs)
- [mise](https://mise.jdx.dev/) (for development)

## Local Development

### Install tools

```bash
mise install
```

Installs Java 21, Kotlin 2.3, and Gradle 9.4 as defined in `.mise.toml`.

### Build

```bash
./gradlew buildPlugin
```

Produces `build/distributions/claude-code-obsidian-exporter-0.1.0.zip`.

### Test

```bash
./gradlew test
```

### Run in sandbox IDE

```bash
./gradlew runIde
```

Automatically downloads IntelliJ IDEA Community and launches it with the plugin installed.

### Install in your IDE

1. Run `./gradlew buildPlugin`
2. In your IDE: **Settings > Plugins > ⚙️ > Install Plugin from Disk**
3. Select `build/distributions/claude-code-obsidian-exporter-0.1.0.zip`
4. Restart the IDE

## Configuration

**Settings > Tools > Claude Code Obsidian Exporter**

| Setting | Description | Default |
|---|---|---|
| Claude base directory | Claude Code data directory | `~/.claude` |
| Obsidian vault directory | Root path of your Obsidian vault | (required) |
| Obsidian sub-directory | Folder name inside the vault | `claude-sessions` |
| Export mode | Per Session / Daily | Per Session |
| Poll interval | Auto sync interval in seconds | 60 |
| Enable automatic syncing | Toggle auto sync on/off | on |

## Output Structure

### Per Session mode

```
obsidian-vault/claude-sessions/
├── 2026-03-26/
│   ├── ce796ddb.md
│   └── d9fb9252.md
└── 2026-03-27/
    └── 7e1a8ac3.md
```

### Daily mode

```
obsidian-vault/claude-sessions/
├── 2026-03-26.md
└── 2026-03-27.md
```

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md).

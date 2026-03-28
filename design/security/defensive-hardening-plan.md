# Defensive Hardening Plan

Date: 2026-03-27
Status: Draft
Scope: Minimum defensive measures for the current codebase, independent of multi-provider work

## 1. Threat Model

This plugin runs on a single personal machine. Session files are produced by the user's own CLI tools. The threat model is **not** hostile remote input — it is:

- Malformed or partially written files (CLI crash mid-write, disk full)
- Unexpected metadata values that break output structure
- Accidental path escape from the configured vault directory
- Future provider formats that don't match current assumptions

The goal is not enterprise-grade security. It is **fail-safe defaults**: the plugin should never corrupt the vault, write outside the vault, or crash the IDE.

## 2. Issues and Mitigations

### 2.1 Path Traversal via Session-Derived File Names

**Where it happens:**

`ObsidianExporter.resolveSessionFile()` and `resolveDailyFile()` construct output paths using:
- `sessionId` (first 8 chars as filename)
- `date` (from session timestamp)
- `subDir` (user-configured)

Currently none of these are sanitized.

**Attack surface:**

A sessionId containing `../` or absolute path components could write outside the vault. In practice this would require a corrupted or hand-edited session file on the local machine.

**Mitigation:**

```
1. Sanitize all path components before resolving:
   - Strip path separators (/, \)
   - Strip . and .. components
   - Replace non-alphanumeric/non-dash/non-underscore chars
   - Enforce maximum length (255 chars)

2. After resolving the final path, verify it is a descendant of the vault root:
   - outputPath.normalize().startsWith(vaultRoot.normalize())
   - Reject and log if not

3. Apply to both export modes (per-session and daily)
```

**Suggested implementation — PathSanitizer utility:**

```kotlin
object PathSanitizer {
    private val UNSAFE_CHARS = Regex("[^a-zA-Z0-9._-]")

    fun sanitizeComponent(name: String, maxLength: Int = 255): String {
        return name
            .replace("/", "")
            .replace("\\", "")
            .replace("..", "")
            .replace(UNSAFE_CHARS, "_")
            .take(maxLength)
            .ifBlank { "unnamed" }
    }

    fun assertInsideRoot(path: Path, root: Path) {
        val normalizedPath = path.normalize().toAbsolutePath()
        val normalizedRoot = root.normalize().toAbsolutePath()
        require(normalizedPath.startsWith(normalizedRoot)) {
            "Resolved path $normalizedPath escapes vault root $normalizedRoot"
        }
    }
}
```

**Where to apply:**

- `ObsidianExporter.resolveSessionFile()` — sanitize sessionId and date string
- `ObsidianExporter.resolveDailyFile()` — sanitize date string
- Both methods — call `assertInsideRoot()` before returning

### 2.2 YAML Frontmatter Injection

**Where it happens:**

`ObsidianExporter.buildSessionFileContent()` writes metadata directly into YAML:

```yaml
session_id: ${session.metadata.sessionId}
project: $projectName
cwd: ${session.metadata.cwd}
```

A sessionId or cwd containing newlines, colons, or YAML special characters could break frontmatter parsing or inject additional fields.

**Mitigation:**

```
1. Quote all string values in YAML frontmatter:
   session_id: "escaped-value"

2. Escape special characters within quoted strings:
   - Replace \ with \\
   - Replace " with \"
   - Replace newlines with \n

3. Truncate excessively long values (e.g., cwd > 500 chars)
```

**Suggested implementation — YamlEscaper utility:**

```kotlin
object YamlEscaper {
    fun quote(value: String, maxLength: Int = 500): String {
        val truncated = value.take(maxLength)
        val escaped = truncated
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
        return "\"$escaped\""
    }
}
```

**Where to apply:**

- `buildSessionFileContent()` — all metadata values in frontmatter
- `renderSessionSection()` — session ID and cwd in blockquote

### 2.3 Malformed JSONL / JSON Handling

**Where it happens:**

`SessionParser.parseSessionFile()` calls `JsonParser.parseString(line)` for each line. If a line is truncated JSON (CLI crash mid-write), this throws `JsonSyntaxException` and the entire session fails to parse.

**Current behavior:** Unhandled exception propagates to `SyncService`, which catches it and logs a warning. The session is skipped entirely.

**Problem:** A single corrupted line at the end of a long session discards the entire conversation.

**Mitigation:**

```
1. Wrap individual line parsing in try-catch:
   - Log warning for the corrupted line
   - Continue parsing remaining lines
   - Mark the session as partially parsed in metadata

2. Add a size guard before reading:
   - Skip files larger than a configurable max (default 50MB)
   - Log warning when skipping

3. For Gemini (JSON, not JSONL):
   - Wrap entire JSON parse in try-catch
   - If parse fails, skip the session and log
```

**Suggested change to SessionParser:**

```kotlin
for (line in lines) {
    if (line.isBlank()) continue
    val json = try {
        JsonParser.parseString(line).asJsonObject
    } catch (e: Exception) {
        logger.warn("Skipping malformed JSONL line in $jsonlPath: ${e.message}")
        continue
    }
    // ... rest of parsing
}
```

### 2.4 Large File Protection

**Where it happens:**

- `SessionParser.parseSessionFile()` calls `Files.readAllLines()` — loads entire file into memory
- `ObsidianExporter.isAlreadyExported()` in daily mode calls `Files.readString()` on the output note

Long-running agent sessions can produce JSONL files of tens or hundreds of MB.

**Mitigation:**

```
1. Check file size before reading:
   - Files.size(path) > MAX_SESSION_FILE_SIZE → skip with warning

2. Replace Files.readAllLines() with BufferedReader line iteration:
   - Process lines lazily without loading all into memory
   - Allows early termination (e.g., stop after N messages)

3. For daily mode duplicate detection:
   - Replace with sync state (see multi-provider plan §5.3)
   - Until then, read only the first N bytes to check for anchor string
```

**Suggested constants:**

```kotlin
const val MAX_SESSION_FILE_BYTES = 50L * 1024 * 1024  // 50 MB
const val MAX_MESSAGES_PER_SESSION = 10_000
```

## 3. Implementation Priority

| # | Issue | Effort | Risk if Unaddressed |
|---|---|---|---|
| 1 | Path traversal + vault confinement | Small | Files written outside vault |
| 2 | Malformed JSONL handling | Small | Entire sessions silently dropped |
| 3 | YAML frontmatter escaping | Small | Broken Obsidian notes |
| 4 | Large file protection | Medium | IDE memory pressure / hang |

All four are small to medium effort. Items 1-3 can be done in a single PR before any multi-provider work. Item 4 overlaps with the performance work in the multi-provider plan Phase 4 but a basic size guard can be added now.

## 4. Test Plan

Each mitigation should have corresponding tests:

### Path traversal
- sessionId containing `../` resolves inside vault
- sessionId containing `/etc/passwd` resolves inside vault
- `assertInsideRoot()` throws on escape attempt

### YAML escaping
- sessionId with newlines produces valid YAML
- cwd with colons and quotes produces valid YAML
- Truncation works for very long values

### Malformed JSONL
- File with one corrupted line still parses other messages
- Completely invalid file returns empty session, not exception
- Empty file returns empty session

### Large file
- File exceeding size limit is skipped
- Warning is logged

package com.github.claudeobsidian.sync

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import com.intellij.openapi.diagnostic.Logger
import java.io.RandomAccessFile
import java.nio.channels.FileLock
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

class SyncState(private val stateFile: Path) {

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
    private val logger = Logger.getInstance(SyncState::class.java)

    fun isUpToDate(key: String, sourceFile: Path): Boolean {
        val entries = load()
        val entry = entries[key] ?: return false
        return try {
            val currentSize = Files.size(sourceFile)
            val currentMtime = Files.getLastModifiedTime(sourceFile).toMillis()
            entry.sourceSize == currentSize && entry.sourceMtime == currentMtime
        } catch (_: Exception) {
            false
        }
    }

    fun markExported(key: String, sourceFile: Path, exportedPath: String) {
        withLock { entries ->
            try {
                entries[key] = SyncEntry(
                    sourceSize = Files.size(sourceFile),
                    sourceMtime = Files.getLastModifiedTime(sourceFile).toMillis(),
                    exportedPath = exportedPath
                )
            } catch (e: Exception) {
                logger.warn("Failed to record sync state for $key", e)
            }
        }
    }

    internal fun load(): Map<String, SyncEntry> {
        if (!Files.exists(stateFile)) return emptyMap()
        return try {
            val json = Files.readString(stateFile)
            val type = object : TypeToken<SyncStateFile>() {}.type
            val state: SyncStateFile = gson.fromJson(json, type) ?: return emptyMap()
            state.sessions
        } catch (e: Exception) {
            logger.warn("Failed to read sync state: ${stateFile}", e)
            emptyMap()
        }
    }

    private fun withLock(action: (MutableMap<String, SyncEntry>) -> Unit) {
        Files.createDirectories(stateFile.parent)
        val lockFile = stateFile.resolveSibling("${stateFile.fileName}.lock")

        var raf: RandomAccessFile? = null
        var lock: FileLock? = null
        try {
            raf = RandomAccessFile(lockFile.toFile(), "rw")
            lock = raf.channel.tryLock()
            if (lock == null) {
                logger.info("Could not acquire sync state lock, skipping this pass")
                return
            }

            val entries = load().toMutableMap()
            action(entries)
            atomicWrite(SyncStateFile(version = 1, sessions = entries))
        } catch (e: Exception) {
            logger.warn("Failed to update sync state", e)
        } finally {
            lock?.release()
            raf?.close()
        }
    }

    private fun atomicWrite(state: SyncStateFile) {
        val tmp = stateFile.resolveSibling("${stateFile.fileName}.tmp")
        Files.writeString(tmp, gson.toJson(state))
        Files.move(tmp, stateFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    data class SyncStateFile(
        val version: Int = 1,
        val sessions: Map<String, SyncEntry> = emptyMap()
    )

    data class SyncEntry(
        val sourceSize: Long,
        val sourceMtime: Long,
        val exportedPath: String
    )
}

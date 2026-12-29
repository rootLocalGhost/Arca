package com.arca.expressive.storage

import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class TrashEntry(
    val id: String,
    val originalPath: String,
    val trashName: String,
    val displayName: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val deletedAtMillis: Long
)

@Singleton
class TrashManager @Inject constructor() {

    private val trashDir: File
        get() = File(Environment.getExternalStorageDirectory(), ".arca_trash").apply {
            if (!exists()) mkdirs()
        }

    private val indexFile: File
        get() = File(trashDir, "trash_index.json")

    private fun readIndex(): MutableList<TrashEntry> {
        val file = indexFile
        if (!file.exists()) return mutableListOf()
        return runCatching {
            val arr = JSONArray(file.readText())
            val list = mutableListOf<TrashEntry>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    TrashEntry(
                        id = obj.getString("id"),
                        originalPath = obj.getString("originalPath"),
                        trashName = obj.getString("trashName"),
                        displayName = obj.getString("displayName"),
                        isDirectory = obj.optBoolean("isDirectory", false),
                        sizeBytes = obj.optLong("sizeBytes", 0L),
                        deletedAtMillis = obj.optLong("deletedAtMillis", 0L)
                    )
                )
            }
            list
        }.getOrDefault(mutableListOf())
    }

    private fun writeIndex(entries: List<TrashEntry>) {
        val arr = JSONArray()
        for (e in entries) {
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("originalPath", e.originalPath)
                    put("trashName", e.trashName)
                    put("displayName", e.displayName)
                    put("isDirectory", e.isDirectory)
                    put("sizeBytes", e.sizeBytes)
                    put("deletedAtMillis", e.deletedAtMillis)
                }
            )
        }
        runCatching { indexFile.writeText(arr.toString()) }
    }

    suspend fun listItems(): List<TrashEntry> = withContext(Dispatchers.IO) {
        val dir = trashDir
        val valid = readIndex().filter { File(dir, it.trashName).exists() }
            .sortedByDescending { it.deletedAtMillis }
        writeIndex(valid)
        valid
    }

    suspend fun moveToTrash(nodes: List<StorageNode>): Int = withContext(Dispatchers.IO) {
        val dir = trashDir
        val index = readIndex()
        var movedCount = 0

        for (node in nodes) {
            if (node.backend != BackendKind.POSIX) continue
            val src = File(node.path)
            if (!src.exists()) continue
            val id = UUID.randomUUID().toString()
            val trashName = "${id}_${src.name}"
            val dst = File(dir, trashName)
            val size = computeSizeSafe(src)

            val moved = src.renameTo(dst) || runCatching {
                src.copyRecursively(dst, overwrite = true)
                src.deleteRecursively()
            }.getOrDefault(false)

            if (moved) {
                index.add(
                    TrashEntry(
                        id = id,
                        originalPath = src.absolutePath,
                        trashName = trashName,
                        displayName = src.name,
                        isDirectory = src.isDirectory || node.isDirectory,
                        sizeBytes = size,
                        deletedAtMillis = System.currentTimeMillis()
                    )
                )
                movedCount++
            }
        }
        writeIndex(index)
        movedCount
    }

    suspend fun restore(entry: TrashEntry): Boolean = withContext(Dispatchers.IO) {
        val src = File(trashDir, entry.trashName)
        if (!src.exists()) return@withContext false

        var target = File(entry.originalPath)
        target.parentFile?.mkdirs()
        if (target.exists()) {
            target = uniqueFile(target.parentFile ?: Environment.getExternalStorageDirectory(), entry.displayName, entry.isDirectory)
        }

        val ok = src.renameTo(target) || runCatching {
            src.copyRecursively(target, overwrite = false)
            src.deleteRecursively()
        }.getOrDefault(false)

        if (ok) {
            writeIndex(readIndex().filterNot { it.id == entry.id })
        }
        ok
    }

    suspend fun deletePermanently(entry: TrashEntry): Boolean = withContext(Dispatchers.IO) {
        val file = File(trashDir, entry.trashName)
        val ok = !file.exists() || file.deleteRecursively()
        if (ok) {
            writeIndex(readIndex().filterNot { it.id == entry.id })
        }
        ok
    }

    suspend fun emptyTrash(): Int = withContext(Dispatchers.IO) {
        val entries = readIndex()
        var deleted = 0
        for (e in entries) {
            val f = File(trashDir, e.trashName)
            if (!f.exists() || f.deleteRecursively()) deleted++
        }
        writeIndex(emptyList())
        deleted
    }

    private fun uniqueFile(dir: File, name: String, isDir: Boolean): File {
        val stem = if (isDir || '.' !in name) name else name.substringBeforeLast('.')
        val ext = if (isDir || '.' !in name) "" else ".${name.substringAfterLast('.')}"
        var i = 1
        while (true) {
            val candidate = File(dir, "$stem ($i)$ext")
            if (!candidate.exists()) return candidate
            i++
        }
    }

    private fun computeSizeSafe(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length().coerceAtLeast(0L)
        var total = 0L
        val stack = ArrayDeque<File>()
        stack.addLast(file)
        while (stack.isNotEmpty()) {
            val d = stack.removeFirst()
            val children = d.listFiles() ?: continue
            for (c in children) {
                if (c.isDirectory) {
                    val isSymlink = runCatching {
                        java.nio.file.Files.isSymbolicLink(c.toPath())
                    }.getOrDefault(false)
                    if (!isSymlink) stack.addLast(c)
                } else {
                    total += c.length().coerceAtLeast(0L)
                }
            }
        }
        return total
    }
}

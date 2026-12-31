package com.arca.expressive.storage

import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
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

data class TrashMoveReport(
    val movedCount: Int,
    val movedPaths: List<String>,
    val failedPaths: List<String>
)

@Singleton
class TrashManager(
    private val trashRootProvider: () -> File
) {

    @Inject
    constructor() : this({ File(Environment.getExternalStorageDirectory(), ".arca_trash") })

    private val indexLock = Any()

    private val trashDir: File
        get() = trashRootProvider().apply {
            if (!exists()) mkdirs()
        }

    private val indexFile: File
        get() = File(trashDir, "trash_index.json")

    private fun readIndexLocked(): MutableList<TrashEntry> {
        val file = indexFile
        if (!file.exists()) return mutableListOf()
        return runCatching {
            parseIndexJson(file.readText())
        }.getOrDefault(mutableListOf())
    }

    private fun writeIndexLocked(entries: List<TrashEntry>) {
        runCatching {
            indexFile.parentFile?.let { if (!it.exists()) it.mkdirs() }
            indexFile.writeText(serializeIndexJson(entries))
        }
    }

    suspend fun listItems(): List<TrashEntry> = withContext(Dispatchers.IO) {
        val dir = trashDir
        synchronized(indexLock) {
            val valid = readIndexLocked()
                .filter {
                    val f = File(dir, it.trashName)
                    f.exists() || isSymlink(f)
                }
                .sortedByDescending { it.deletedAtMillis }
            writeIndexLocked(valid)
            valid
        }
    }

    suspend fun moveToTrash(nodes: List<StorageNode>): Int = withContext(Dispatchers.IO) {
        val posixPaths = nodes
            .filter { it.backend == BackendKind.POSIX }
            .map { it.path }
        movePathsToTrashInternal(posixPaths).movedCount
    }

    suspend fun movePathsToTrash(paths: List<String>): TrashMoveReport = withContext(Dispatchers.IO) {
        movePathsToTrashInternal(paths)
    }

    private fun movePathsToTrashInternal(paths: List<String>): TrashMoveReport {
        val dir = trashDir
        val movedPaths = ArrayList<String>()
        val failedPaths = ArrayList<String>()
        val newEntries = ArrayList<TrashEntry>()
        val now = System.currentTimeMillis()

        for (rawPath in paths) {
            val src = File(rawPath)
            if (!src.exists() && !isSymlink(src)) {
                failedPaths.add(rawPath)
                continue
            }
            if (isInsideOrSelfTrash(src, dir)) {
                failedPaths.add(rawPath)
                continue
            }

            val id = UUID.randomUUID().toString()
            val trashName = "${id}_${src.name}"
            val dst = File(dir, trashName)
            val isDir = src.isDirectory
            val size = computeSizeSafe(src)

            val moved = moveFileSafely(src, dst)
            if (moved) {
                newEntries.add(
                    TrashEntry(
                        id = id,
                        originalPath = src.absolutePath,
                        trashName = trashName,
                        displayName = src.name,
                        isDirectory = isDir,
                        sizeBytes = size,
                        deletedAtMillis = now
                    )
                )
                movedPaths.add(rawPath)
            } else {
                failedPaths.add(rawPath)
            }
        }

        if (newEntries.isNotEmpty()) {
            synchronized(indexLock) {
                val index = readIndexLocked()
                index.addAll(newEntries)
                writeIndexLocked(index)
            }
        }

        return TrashMoveReport(
            movedCount = movedPaths.size,
            movedPaths = movedPaths,
            failedPaths = failedPaths
        )
    }

    suspend fun restore(entry: TrashEntry): Boolean = withContext(Dispatchers.IO) {
        val dir = trashDir
        val src = File(dir, entry.trashName)
        if (!src.exists() && !isSymlink(src)) return@withContext false

        var target = File(entry.originalPath)
        target.parentFile?.mkdirs()
        if (target.exists()) {
            val fallbackParent = target.parentFile ?: trashRootProvider().parentFile ?: dir
            target = uniqueFile(fallbackParent, entry.displayName, entry.isDirectory)
        }

        val ok = moveFileSafely(src, target, overwriteCopy = false)
        if (ok) {
            synchronized(indexLock) {
                writeIndexLocked(readIndexLocked().filterNot { it.id == entry.id })
            }
        }
        ok
    }

    suspend fun deletePermanently(entry: TrashEntry): Boolean = withContext(Dispatchers.IO) {
        val file = File(trashDir, entry.trashName)
        val ok = (!file.exists() && !isSymlink(file)) || deleteRecursivelySafe(file)
        if (ok) {
            synchronized(indexLock) {
                writeIndexLocked(readIndexLocked().filterNot { it.id == entry.id })
            }
        }
        ok
    }

    suspend fun emptyTrash(): Int = withContext(Dispatchers.IO) {
        val dir = trashDir
        val entries = synchronized(indexLock) { readIndexLocked() }
        var deleted = 0
        val remaining = ArrayList<TrashEntry>()
        for (e in entries) {
            val f = File(dir, e.trashName)
            if ((!f.exists() && !isSymlink(f)) || deleteRecursivelySafe(f)) {
                deleted++
            } else {
                remaining.add(e)
            }
        }
        synchronized(indexLock) {
            writeIndexLocked(remaining)
        }
        deleted
    }

    private fun moveFileSafely(src: File, dst: File, overwriteCopy: Boolean = true): Boolean {
        if (src.renameTo(dst)) {
            return true
        }
        if (isSymlink(src)) {
            return false
        }
        val copied = copyRecursivelySafe(src, dst, overwriteCopy)
        if (!copied) {
            deleteRecursivelySafe(dst)
            return false
        }
        val deleted = deleteRecursivelySafe(src)
        if (!deleted) {
            deleteRecursivelySafe(dst)
            return false
        }
        return true
    }

    private fun copyRecursivelySafe(src: File, dst: File, overwrite: Boolean): Boolean {
        if (isSymlink(src)) return true
        return if (src.isDirectory) {
            if (!dst.exists() && !dst.mkdirs()) return false
            if (!dst.isDirectory) return false
            val children = src.listFiles() ?: return false
            for (child in children) {
                if (isSymlink(child)) continue
                if (!copyRecursivelySafe(child, File(dst, child.name), overwrite)) {
                    return false
                }
            }
            true
        } else {
            runCatching {
                dst.parentFile?.let { if (!it.exists()) it.mkdirs() }
                if (dst.exists() && !overwrite) return false
                val buf = ByteArray(64 * 1024)
                src.inputStream().use { input ->
                    dst.outputStream().use { output ->
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            output.write(buf, 0, n)
                        }
                    }
                }
                true
            }.getOrDefault(false)
        }
    }

    private fun deleteRecursivelySafe(file: File): Boolean {
        if (isSymlink(file)) {
            return runCatching { Files.deleteIfExists(file.toPath()) }.getOrDefault(file.delete())
        }
        if (!file.exists()) return true
        if (file.isDirectory) {
            val children = file.listFiles() ?: return false
            for (child in children) {
                if (!deleteRecursivelySafe(child)) return false
            }
        }
        return file.delete()
    }

    private fun isInsideOrSelfTrash(candidate: File, trashDirectory: File): Boolean {
        val normCandidate = normalizePath(runCatching { candidate.canonicalPath }.getOrDefault(candidate.absolutePath))
        val normTrash = normalizePath(runCatching { trashDirectory.canonicalPath }.getOrDefault(trashDirectory.absolutePath))
        if (normCandidate.isEmpty() || normTrash.isEmpty()) return false
        return normCandidate == normTrash ||
            normCandidate.startsWith("$normTrash/") ||
            normTrash.startsWith("$normCandidate/") ||
            normCandidate == "/"
    }

    private fun normalizePath(path: String): String {
        val norm = path.replace('\\', '/').replace(Regex("/+"), "/")
        return if (norm.length > 1) norm.trimEnd('/') else norm
    }

    private fun isSymlink(file: File): Boolean =
        runCatching { Files.isSymbolicLink(file.toPath()) }.getOrDefault(false)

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
        if (isSymlink(file) || !file.exists()) return 0L
        if (file.isFile) return file.length().coerceAtLeast(0L)
        var total = 0L
        val stack = ArrayDeque<File>()
        stack.addLast(file)
        while (stack.isNotEmpty()) {
            val d = stack.removeFirst()
            val children = d.listFiles() ?: continue
            for (c in children) {
                if (isSymlink(c)) continue
                if (c.isDirectory) {
                    stack.addLast(c)
                } else {
                    total += c.length().coerceAtLeast(0L)
                }
            }
        }
        return total
    }

    private fun serializeIndexJson(entries: List<TrashEntry>): String {
        val sb = StringBuilder(entries.size * 160 + 8)
        sb.append('[')
        for ((idx, e) in entries.withIndex()) {
            if (idx > 0) sb.append(',')
            sb.append('{')
            sb.append("\"id\":"); appendJsonString(sb, e.id); sb.append(',')
            sb.append("\"originalPath\":"); appendJsonString(sb, e.originalPath); sb.append(',')
            sb.append("\"trashName\":"); appendJsonString(sb, e.trashName); sb.append(',')
            sb.append("\"displayName\":"); appendJsonString(sb, e.displayName); sb.append(',')
            sb.append("\"isDirectory\":").append(e.isDirectory).append(',')
            sb.append("\"sizeBytes\":").append(e.sizeBytes).append(',')
            sb.append("\"deletedAtMillis\":").append(e.deletedAtMillis)
            sb.append('}')
        }
        sb.append(']')
        return sb.toString()
    }

    private fun appendJsonString(sb: StringBuilder, value: String) {
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append("\\u")
                        sb.append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
    }

    private fun parseIndexJson(raw: String): MutableList<TrashEntry> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return mutableListOf()
        val parser = JsonReader(trimmed)
        val root = parser.parseValue() as? List<*> ?: return mutableListOf()
        val result = ArrayList<TrashEntry>(root.size)
        for (item in root) {
            val map = item as? Map<*, *> ?: continue
            val id = map["id"] as? String ?: continue
            val originalPath = map["originalPath"] as? String ?: continue
            val trashName = map["trashName"] as? String ?: continue
            val displayName = map["displayName"] as? String ?: continue
            val isDirectory = (map["isDirectory"] as? Boolean) ?: false
            val sizeBytes = (map["sizeBytes"] as? Number)?.toLong() ?: 0L
            val deletedAtMillis = (map["deletedAtMillis"] as? Number)?.toLong() ?: 0L
            result.add(
                TrashEntry(
                    id = id,
                    originalPath = originalPath,
                    trashName = trashName,
                    displayName = displayName,
                    isDirectory = isDirectory,
                    sizeBytes = sizeBytes,
                    deletedAtMillis = deletedAtMillis
                )
            )
        }
        return result
    }

    private class JsonReader(private val input: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= input.length) throw IllegalArgumentException("Unexpected end of JSON")
            return when (val ch = input[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected char '$ch' at $pos")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            expect('{')
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (peek() == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                expect(':')
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            expect('[')
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (peek() == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
            }
        }

        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < input.length) {
                val ch = input[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= input.length) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = input[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > input.length) throw IllegalArgumentException("Invalid unicode escape")
                                val hex = input.substring(pos, pos + 4)
                                pos += 4
                                sb.append(hex.toInt(16).toChar())
                            }
                            else -> throw IllegalArgumentException("Unknown escape '\\$esc'")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun parseBoolean(): Boolean {
            return if (input.startsWith("true", pos)) {
                pos += 4
                true
            } else if (input.startsWith("false", pos)) {
                pos += 5
                false
            } else {
                throw IllegalArgumentException("Invalid boolean at $pos")
            }
        }

        private fun parseNull(): Any? {
            if (input.startsWith("null", pos)) {
                pos += 4
                return null
            }
            throw IllegalArgumentException("Invalid null at $pos")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (peek() == '-') pos++
            while (pos < input.length && input[pos].isDigit()) pos++
            var isFloat = false
            if (pos < input.length && input[pos] == '.') {
                isFloat = true
                pos++
                while (pos < input.length && input[pos].isDigit()) pos++
            }
            if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) pos++
                while (pos < input.length && input[pos].isDigit()) pos++
            }
            val numStr = input.substring(start, pos)
            return if (isFloat) numStr.toDouble() else numStr.toLong()
        }

        private fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) {
                pos++
            }
        }

        private fun peek(): Char = if (pos < input.length) input[pos] else '\u0000'

        private fun expect(ch: Char) {
            if (pos >= input.length || input[pos] != ch) {
                throw IllegalArgumentException("Expected '$ch' at $pos")
            }
            pos++
        }
    }
}

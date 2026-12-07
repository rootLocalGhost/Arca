package com.arca.expressive.core

import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

data class ProgressSnapshot(
    val id: Long,
    val bytesProcessed: Long,
    val totalBytes: Long,
    val entriesProcessed: Int,
    val totalEntries: Int,
    val bytesPerSec: Long,
    val state: Int, // 0=Running, 1=Paused, 2=Completed, 3=Failed, 4=Cancelled
    val currentEntry: String,
    val error: String
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (bytesProcessed.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        else if (totalEntries > 0) (entriesProcessed.toFloat() / totalEntries.toFloat()).coerceIn(0f, 1f)
        else 0f

    val isTerminal: Boolean get() = state >= 2
    val isPaused: Boolean get() = state == 1
}

data class ArchiveEntryNative(
    val path: String,
    val name: String,
    val isDir: Boolean,
    val size: Long,
    val compressedSize: Long,
    val crc32: Long,
    val modifiedSeconds: Long,
    val isEncrypted: Boolean,
    val method: String
)

data class ArchiveListingResult(
    val format: String,
    val entries: List<ArchiveEntryNative>
)

data class HashResultNative(
    val md5: String,
    val sha1: String,
    val sha256: String,
    val sha512: String,
    val blake3: String,
    val crc32: String,
    val bytesHashed: Long
)

data class StorageItemSizeNative(
    val path: String,
    val name: String,
    val size: Long,
    val isDir: Boolean,
    val childCount: Long
)

data class StorageAnalysisNative(
    val totalBytes: Long,
    val fileCount: Long,
    val dirCount: Long,
    val archivesBytes: Long,
    val mediaBytes: Long,
    val apksBytes: Long,
    val documentsBytes: Long,
    val codeBytes: Long,
    val otherBytes: Long,
    val topItems: List<StorageItemSizeNative>
)

data class DuplicateGroupNative(
    val blake3: String,
    val fileSize: Long,
    val paths: List<String>
)

@Singleton
class NativeArchiveEngine @Inject constructor() {

    companion object {
        init {
            System.loadLibrary("archive_core")
        }

        @JvmStatic
        private external fun nativeCreateOperation(totalBytes: Long, totalEntries: Int): Long

        @JvmStatic
        private external fun nativePollOperationJson(opId: Long): String

        @JvmStatic
        private external fun nativeCancelOperation(opId: Long)

        @JvmStatic
        private external fun nativeSetPaused(opId: Long, paused: Boolean)

        @JvmStatic
        private external fun nativeReleaseOperation(opId: Long)

        @JvmStatic
        private external fun nativeListArchiveFd(
            fd: Int,
            hintName: String,
            password: String?,
            encoding: String
        ): String

        @JvmStatic
        private external fun nativeExtractArchiveFd(
            opId: Long,
            fd: Int,
            hintName: String,
            destDir: String,
            selectedEntries: Array<String>?,
            password: String?,
            encoding: String,
            overwrite: Boolean
        )

        @JvmStatic
        private external fun nativeTestArchiveFd(
            opId: Long,
            fd: Int,
            hintName: String,
            password: String?,
            encoding: String
        ): Long

        @JvmStatic
        private external fun nativeReadEntryBytesFd(
            fd: Int,
            hintName: String,
            entryPath: String,
            password: String?,
            maxBytes: Int
        ): ByteArray

        @JvmStatic
        private external fun nativeCreateArchive(
            opId: Long,
            outputFd: Int,
            outputPath: String,
            sourcePaths: Array<String>,
            formatStr: String,
            level: Int,
            method: String,
            solid: Boolean,
            threads: Int,
            password: String?,
            encryptHeaders: Boolean,
            splitSizeBytes: Long,
            bufferSize: Int
        )

        @JvmStatic
        private external fun nativeModifyArchive(
            opId: Long,
            archivePath: String,
            deleteEntries: Array<String>?,
            addSourcePaths: Array<String>?,
            addEntryNames: Array<String>?,
            password: String?
        )

        @JvmStatic
        private external fun nativeComputeHashesFd(opId: Long, fd: Int): String

        @JvmStatic
        private external fun nativeAnalyzeDirectory(opId: Long, rootPath: String): String

        @JvmStatic
        private external fun nativeFindDuplicates(opId: Long, rootPath: String, minSize: Long): String
    }

    fun createOperation(totalBytes: Long = 0L, totalEntries: Int = 0): Long =
        nativeCreateOperation(totalBytes, totalEntries)

    fun pollOperation(opId: Long): ProgressSnapshot? {
        val raw = nativePollOperationJson(opId)
        if (raw.isEmpty()) return null
        val obj = JSONObject(raw)
        return ProgressSnapshot(
            id = obj.optLong("id"),
            bytesProcessed = obj.optLong("bytesProcessed"),
            totalBytes = obj.optLong("totalBytes"),
            entriesProcessed = obj.optInt("entriesProcessed"),
            totalEntries = obj.optInt("totalEntries"),
            bytesPerSec = obj.optLong("bytesPerSec"),
            state = obj.optInt("state"),
            currentEntry = obj.optString("currentEntry"),
            error = obj.optString("error")
        )
    }

    fun cancelOperation(opId: Long) = nativeCancelOperation(opId)

    fun setPaused(opId: Long, paused: Boolean) = nativeSetPaused(opId, paused)

    fun releaseOperation(opId: Long) = nativeReleaseOperation(opId)

    fun listArchiveFd(
        detachedFd: Int,
        hintName: String,
        password: String? = null,
        encoding: String = "UTF-8"
    ): ArchiveListingResult {
        val raw = nativeListArchiveFd(detachedFd, hintName, password, encoding)
        val obj = JSONObject(raw)
        val fmt = obj.optString("format", "UNKNOWN")
        val arr = obj.optJSONArray("entries") ?: JSONArray()
        val list = ArrayList<ArchiveEntryNative>(arr.length())
        for (i in 0 until arr.length()) {
            val e = arr.getJSONObject(i)
            list.add(
                ArchiveEntryNative(
                    path = e.optString("path"),
                    name = e.optString("name"),
                    isDir = e.optBoolean("isDir"),
                    size = e.optLong("size"),
                    compressedSize = e.optLong("compressedSize"),
                    crc32 = e.optLong("crc32"),
                    modifiedSeconds = e.optLong("modified"),
                    isEncrypted = e.optBoolean("encrypted"),
                    method = e.optString("method")
                )
            )
        }
        return ArchiveListingResult(fmt, list)
    }

    fun extractArchiveFd(
        opId: Long,
        detachedFd: Int,
        hintName: String,
        destDir: String,
        selectedEntries: List<String>? = null,
        password: String? = null,
        encoding: String = "UTF-8",
        overwrite: Boolean = true
    ) {
        nativeExtractArchiveFd(
            opId = opId,
            fd = detachedFd,
            hintName = hintName,
            destDir = destDir,
            selectedEntries = selectedEntries?.toTypedArray(),
            password = password,
            encoding = encoding,
            overwrite = overwrite
        )
    }

    fun testArchiveFd(
        opId: Long,
        detachedFd: Int,
        hintName: String,
        password: String? = null,
        encoding: String = "UTF-8"
    ): Long = nativeTestArchiveFd(opId, detachedFd, hintName, password, encoding)

    fun readEntryBytesFd(
        detachedFd: Int,
        hintName: String,
        entryPath: String,
        password: String? = null,
        maxBytes: Int = 4 * 1024 * 1024
    ): ByteArray = nativeReadEntryBytesFd(detachedFd, hintName, entryPath, password, maxBytes)

    fun createArchive(
        opId: Long,
        detachedOutputFd: Int,
        outputPath: String,
        sourcePaths: List<String>,
        format: String,
        level: Int,
        method: String,
        solid: Boolean,
        threads: Int,
        password: String? = null,
        encryptHeaders: Boolean = false,
        splitSizeBytes: Long = 0L,
        bufferSize: Int = 128 * 1024
    ) {
        nativeCreateArchive(
            opId = opId,
            outputFd = detachedOutputFd,
            outputPath = outputPath,
            sourcePaths = sourcePaths.toTypedArray(),
            formatStr = format,
            level = level,
            method = method,
            solid = solid,
            threads = threads,
            password = password,
            encryptHeaders = encryptHeaders,
            splitSizeBytes = splitSizeBytes,
            bufferSize = bufferSize
        )
    }

    fun modifyArchive(
        opId: Long,
        archivePath: String,
        deleteEntries: List<String> = emptyList(),
        addPairs: List<Pair<String, String>> = emptyList(),
        password: String? = null
    ) {
        nativeModifyArchive(
            opId = opId,
            archivePath = archivePath,
            deleteEntries = deleteEntries.toTypedArray(),
            addSourcePaths = addPairs.map { it.first }.toTypedArray(),
            addEntryNames = addPairs.map { it.second }.toTypedArray(),
            password = password
        )
    }

    fun computeHashesFd(opId: Long, detachedFd: Int): HashResultNative {
        val raw = nativeComputeHashesFd(opId, detachedFd)
        val obj = JSONObject(raw)
        return HashResultNative(
            md5 = obj.optString("md5"),
            sha1 = obj.optString("sha1"),
            sha256 = obj.optString("sha256"),
            sha512 = obj.optString("sha512"),
            blake3 = obj.optString("blake3"),
            crc32 = obj.optString("crc32"),
            bytesHashed = obj.optLong("bytesHashed")
        )
    }

    fun analyzeDirectory(opId: Long, rootPath: String): StorageAnalysisNative {
        val raw = nativeAnalyzeDirectory(opId, rootPath)
        val obj = JSONObject(raw)
        val arr = obj.optJSONArray("topItems") ?: JSONArray()
        val items = ArrayList<StorageItemSizeNative>(arr.length())
        for (i in 0 until arr.length()) {
            val it = arr.getJSONObject(i)
            items.add(
                StorageItemSizeNative(
                    path = it.optString("path"),
                    name = it.optString("name"),
                    size = it.optLong("size"),
                    isDir = it.optBoolean("isDir"),
                    childCount = it.optLong("childCount")
                )
            )
        }
        return StorageAnalysisNative(
            totalBytes = obj.optLong("totalBytes"),
            fileCount = obj.optLong("fileCount"),
            dirCount = obj.optLong("dirCount"),
            archivesBytes = obj.optLong("archivesBytes"),
            mediaBytes = obj.optLong("mediaBytes"),
            apksBytes = obj.optLong("apksBytes"),
            documentsBytes = obj.optLong("documentsBytes"),
            codeBytes = obj.optLong("codeBytes"),
            otherBytes = obj.optLong("otherBytes"),
            topItems = items
        )
    }

    fun findDuplicates(opId: Long, rootPath: String, minSize: Long = 1024L): List<DuplicateGroupNative> {
        val raw = nativeFindDuplicates(opId, rootPath, minSize)
        val arr = JSONArray(raw)
        val groups = ArrayList<DuplicateGroupNative>(arr.length())
        for (i in 0 until arr.length()) {
            val g = arr.getJSONObject(i)
            val pArr = g.optJSONArray("paths") ?: JSONArray()
            val paths = ArrayList<String>(pArr.length())
            for (j in 0 until pArr.length()) {
                paths.add(pArr.getString(j))
            }
            groups.add(
                DuplicateGroupNative(
                    blake3 = g.optString("blake3"),
                    fileSize = g.optLong("fileSize"),
                    paths = paths
                )
            )
        }
        return groups
    }
}

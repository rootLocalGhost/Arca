package com.arca.expressive.search

import com.arca.expressive.core.NativeArchiveEngine
import com.arca.expressive.storage.FdBridge
import com.arca.expressive.storage.ShizukuBackend
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NativeArchiveEntryProvider @Inject constructor(
    private val fdBridge: FdBridge,
    private val shizukuBackend: ShizukuBackend,
    private val nativeEngine: NativeArchiveEngine
) : ArchiveEntryProvider {

    private val zipFallback = ZipArchiveEntryProvider()

    override fun listEntries(archiveFile: File): List<SearchArchiveEntry> {
        if (!archiveFile.exists() || !archiveFile.isFile || !archiveFile.canRead()) {
            return emptyList()
        }

        val nativeEntries = runCatching {
            val detachedFd = fdBridge.openDetachedReadFdForPath(
                path = archiveFile.absolutePath,
                safUri = null,
                shizukuBackend = shizukuBackend
            )
            val listing = nativeEngine.listArchiveFd(
                detachedFd = detachedFd,
                hintName = archiveFile.name.ifEmpty { archiveFile.absolutePath },
                password = null,
                encoding = "UTF-8"
            )
            listing.entries.mapNotNull { ent ->
                val cleanPath = ent.path.replace('\\', '/').trim('/')
                if (cleanPath.isEmpty()) return@mapNotNull null
                val entryName = ent.name.ifEmpty { cleanPath.substringAfterLast('/') }
                if (entryName.isEmpty()) return@mapNotNull null
                SearchArchiveEntry(
                    path = cleanPath,
                    name = entryName,
                    isDir = ent.isDir,
                    size = ent.size.coerceAtLeast(0L),
                    compressedSize = ent.compressedSize.coerceAtLeast(0L),
                    crc32 = ent.crc32,
                    modifiedSeconds = ent.modifiedSeconds,
                    isEncrypted = ent.isEncrypted,
                    method = ent.method
                )
            }
        }.getOrNull()

        if (nativeEntries != null) {
            return nativeEntries
        }

        return runCatching { zipFallback.listEntries(archiveFile) }.getOrDefault(emptyList())
    }
}

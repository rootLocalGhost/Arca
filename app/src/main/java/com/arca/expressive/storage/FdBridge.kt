package com.arca.expressive.storage

import android.content.ContentResolver
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Zero-copy ParcelFileDescriptor bridge.
 * Opens files across POSIX, Shizuku Binder IPC, or SAF ContentResolver and detaches the raw
 * POSIX integer FD (`detachFd()`) so Rust takes sole ownership via `File::from_raw_fd(fd)`
 * without copying any ByteArray across JNI.
 */
@Singleton
class FdBridge @Inject constructor(
    private val contentResolver: ContentResolver
) {
    fun openDetachedReadFd(
        node: StorageNode,
        shizukuBackend: ShizukuBackend
    ): Int {
        val pfd = when (node.backend) {
            BackendKind.POSIX, BackendKind.ROOT -> {
                val file = File(node.path)
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            }
            BackendKind.SHIZUKU -> {
                shizukuBackend.openFileSync(node.path, "r")
                    ?: error("Shizuku failed to open ${node.path}")
            }
            BackendKind.SAF -> {
                val uri = node.safUri ?: error("Missing SAF URI for ${node.name}")
                contentResolver.openFileDescriptor(uri, "r")
                    ?: error("ContentResolver returned null PFD for $uri")
            }
            BackendKind.ARCHIVE_VIRTUAL -> {
                val containerPath = node.archiveContainerPath
                    ?: error("Missing container path for virtual node ${node.name}")
                val file = File(containerPath)
                if (file.canRead()) {
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                } else {
                    shizukuBackend.openFileSync(containerPath, "r")
                        ?: error("Cannot open archive container $containerPath")
                }
            }
        }
        return pfd.detachFd()
    }

    fun openDetachedReadFdForPath(
        path: String,
        safUri: Uri? = null,
        shizukuBackend: ShizukuBackend
    ): Int {
        if (safUri != null) {
            val pfd = contentResolver.openFileDescriptor(safUri, "r")
                ?: error("Cannot open SAF URI $safUri")
            return pfd.detachFd()
        }
        val file = File(path)
        if (file.exists() && file.canRead()) {
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).detachFd()
        }
        val pfd = shizukuBackend.openFileSync(path, "r")
            ?: error("Cannot open $path via POSIX or Shizuku")
        return pfd.detachFd()
    }

    fun openDetachedWriteFd(
        outputPath: String,
        safUri: Uri? = null,
        shizukuBackend: ShizukuBackend
    ): Int {
        if (safUri != null) {
            return try {
                contentResolver.openFileDescriptor(safUri, "rw")?.detachFd() ?: -1
            } catch (_: Exception) {
                -1
            }
        }
        return try {
            val file = File(outputPath)
            val parent = file.parentFile
            if (parent != null && !parent.exists()) {
                parent.mkdirs()
            }
            if (!file.exists()) {
                file.createNewFile()
            }
            ParcelFileDescriptor.open(
                file,
                ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE
            ).detachFd()
        } catch (_: Exception) {
            try {
                shizukuBackend.openFileSync(outputPath, "rw")?.detachFd() ?: -1
            } catch (_: Exception) {
                -1
            }
        }
    }
}

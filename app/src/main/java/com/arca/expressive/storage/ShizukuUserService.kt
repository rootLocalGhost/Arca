package com.arca.expressive.storage

import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import androidx.annotation.Keep
import com.arca.expressive.IShizukuFileService
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.system.exitProcess

@Keep
class ShizukuUserService : IShizukuFileService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun listDirectoryJson(path: String): String {
        val dir = File(path)
        val files = dir.listFiles() ?: return "[]"
        val arr = JSONArray()
        for (file in files) {
            val isDir = file.isDirectory
            val isSymlink = runCatching {
                OsConstants.S_ISLNK(Os.lstat(file.absolutePath).st_mode)
            }.getOrDefault(false)
            val obj = JSONObject()
            obj.put("name", file.name)
            obj.put("path", file.absolutePath)
            obj.put("isDir", isDir)
            obj.put("size", if (isDir) 0L else file.length())
            obj.put("modified", file.lastModified())
            obj.put("isSymlink", isSymlink)
            obj.put("childCount", if (isDir) (file.list()?.size ?: -1) else -1)
            arr.put(obj)
        }
        return arr.toString()
    }

    override fun statJson(path: String): String {
        val file = File(path)
        if (!file.exists()) return ""
        val obj = JSONObject()
        obj.put("name", file.name.ifEmpty { "/" })
        obj.put("path", file.absolutePath)
        obj.put("isDir", file.isDirectory)
        obj.put("size", if (file.isDirectory) 0L else file.length())
        obj.put("modified", file.lastModified())
        return obj.toString()
    }

    override fun openFile(path: String, mode: String): ParcelFileDescriptor? {
        val file = File(path)
        val flags = when {
            mode.contains("w") -> {
                file.parentFile?.mkdirs()
                if (!file.exists()) file.createNewFile()
                ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE
            }
            else -> ParcelFileDescriptor.MODE_READ_ONLY
        }
        return ParcelFileDescriptor.open(file, flags)
    }

    override fun mkdirs(path: String): Boolean = File(path).mkdirs()

    override fun deleteRecursive(path: String): Boolean = File(path).deleteRecursively()

    override fun rename(fromPath: String, toPath: String): Boolean =
        File(fromPath).renameTo(File(toPath))

    override fun copyFile(fromPath: String, toPath: String): Boolean {
        return runCatching {
            val src = File(fromPath)
            val dst = File(toPath)
            dst.parentFile?.mkdirs()
            src.copyTo(dst, overwrite = true)
            true
        }.getOrDefault(false)
    }

    override fun exists(path: String): Boolean = File(path).exists()

    override fun runShellCommand(command: String): Int {
        // Restrict shell bridge strictly to PackageInstaller pm commands
        val trimmed = command.trimStart()
        val isSingleInstall = trimmed.startsWith("pm install ") &&
            !trimmed.contains(';') && !trimmed.contains('|') &&
            !trimmed.contains('`') && !trimmed.contains('\n') && !trimmed.contains("$(")
        val isSplitInstall = trimmed.startsWith("SID=$(pm install-create ") &&
            !trimmed.contains('\n') && !trimmed.contains('`') &&
            trimmed.endsWith("pm install-commit \$SID")
        if ((!isSingleInstall && !isSplitInstall) || '\u0000' in command) return -1
        return runCatching {
            val proc = ProcessBuilder("sh", "-c", trimmed).start()
            proc.waitFor()
        }.getOrDefault(-1)
    }
}

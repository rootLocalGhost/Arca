package com.arca.expressive.storage

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.IBinder
import android.os.ParcelFileDescriptor
import com.arca.expressive.BuildConfig
import com.arca.expressive.IShizukuFileService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import rikka.shizuku.Shizuku
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class ShizukuStatus(
    val binderAlive: Boolean = false,
    val permissionGranted: Boolean = false,
    val serviceBound: Boolean = false,
    val uid: Int = -1
) {
    val isReady: Boolean get() = binderAlive && permissionGranted && serviceBound
}

@Singleton
class ShizukuBackend @Inject constructor(
    @param:ApplicationContext private val context: Context
) : StorageBackend {

    override val kind: BackendKind = BackendKind.SHIZUKU

    private val _status = MutableStateFlow(ShizukuStatus())
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    @Volatile
    private var fileService: IShizukuFileService? = null

    private var pendingBind: CompletableDeferred<IShizukuFileService?>? = null

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(ComponentName(context, ShizukuUserService::class.java))
            .daemon(false)
            .processNameSuffix("shizuku_fs")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val stub = IShizukuFileService.Stub.asInterface(service)
            fileService = stub
            pendingBind?.complete(stub)
            refreshStatus()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            fileService = null
            refreshStatus()
        }
    }

    private val binderListener = Shizuku.OnBinderReceivedListener { refreshStatus() }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        fileService = null
        refreshStatus()
    }
    private val permissionListener = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
        if (grantResult == PackageManager.PERMISSION_GRANTED) {
            bindService()
        }
        refreshStatus()
    }

    init {
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionListener)
            refreshStatus()
        }.getOrNull()
    }

    fun refreshStatus() {
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val granted = if (alive) {
            runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }
                .getOrDefault(false)
        } else false
        val uid = if (alive) runCatching { Shizuku.getUid() }.getOrDefault(-1) else -1
        _status.value = ShizukuStatus(
            binderAlive = alive,
            permissionGranted = granted,
            serviceBound = fileService != null,
            uid = uid
        )
        if (alive && granted && fileService == null) {
            bindService()
        }
    }

    fun requestPermission(requestCode: Int = 9001) {
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) return
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            Shizuku.requestPermission(requestCode)
        } else {
            bindService()
        }
    }

    fun bindService() {
        runCatching {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        }.getOrNull()
    }

    private suspend fun ensureService(): IShizukuFileService? {
        fileService?.let { return it }
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) return null
        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        if (!granted) return null

        val deferred = CompletableDeferred<IShizukuFileService?>()
        pendingBind = deferred
        bindService()
        return withTimeoutOrNull(3000L) { deferred.await() }
    }

    fun openFileSync(path: String, mode: String): ParcelFileDescriptor? {
        return runCatching { fileService?.openFile(path, mode) }.getOrNull()
    }

    override suspend fun list(dirPath: String, uri: Uri?): List<StorageNode> =
        withContext(Dispatchers.IO) {
            val svc = ensureService() ?: return@withContext emptyList()
            val raw = runCatching { svc.listDirectoryJson(dirPath) }.getOrNull() ?: return@withContext emptyList()
            val arr = JSONArray(raw)
            val list = ArrayList<StorageNode>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val name = obj.optString("name")
                val path = obj.optString("path")
                val isDir = obj.optBoolean("isDir")
                val childCount = obj.optInt("childCount", -1)
                list.add(
                    StorageNode(
                        id = "shizuku:$path",
                        name = name,
                        path = path,
                        isDirectory = isDir,
                        size = obj.optLong("size"),
                        lastModifiedMillis = obj.optLong("modified"),
                        permissions = if (isDir) "drwxrwx---" else "-rw-rw----",
                        isSymlink = obj.optBoolean("isSymlink"),
                        isHidden = name.startsWith("."),
                        childCount = if (childCount >= 0) childCount else null,
                        backend = BackendKind.SHIZUKU
                    )
                )
            }
            list
        }

    override suspend fun stat(path: String, uri: Uri?): StorageNode? =
        withContext(Dispatchers.IO) {
            val svc = ensureService() ?: return@withContext null
            val raw = runCatching { svc.statJson(path) }.getOrNull().orEmpty()
            if (raw.isEmpty()) return@withContext null
            val obj = JSONObject(raw)
            val name = obj.optString("name")
            StorageNode(
                id = "shizuku:$path",
                name = name,
                path = obj.optString("path"),
                isDirectory = obj.optBoolean("isDir"),
                size = obj.optLong("size"),
                lastModifiedMillis = obj.optLong("modified"),
                backend = BackendKind.SHIZUKU
            )
        }

    override suspend fun openPfd(path: String, mode: String, uri: Uri?): ParcelFileDescriptor? =
        withContext(Dispatchers.IO) {
            ensureService()?.openFile(path, mode)
        }

    override suspend fun mkdirs(path: String, parentUri: Uri?, name: String?): Boolean =
        withContext(Dispatchers.IO) {
            ensureService()?.mkdirs(path) ?: false
        }

    override suspend fun createFile(path: String, parentUri: Uri?, name: String?): Boolean =
        withContext(Dispatchers.IO) {
            val svc = ensureService() ?: return@withContext false
            svc.openFile(path, "rw")?.close()
            true
        }

    override suspend fun delete(node: StorageNode): Boolean = withContext(Dispatchers.IO) {
        ensureService()?.deleteRecursive(node.path) ?: false
    }

    override suspend fun rename(node: StorageNode, newName: String): Boolean =
        withContext(Dispatchers.IO) {
            val parent = File(node.path).parent ?: return@withContext false
            ensureService()?.rename(node.path, "$parent/$newName") ?: false
        }

    override suspend fun exists(path: String, uri: Uri?): Boolean = withContext(Dispatchers.IO) {
        ensureService()?.exists(path) ?: false
    }

    private fun shQuote(arg: String): String = "'${arg.replace("'", "'\\''")}'"

    suspend fun installApkSession(apkPaths: List<String>): Boolean = withContext(Dispatchers.IO) {
        if (apkPaths.isEmpty() || apkPaths.any { '\u0000' in it }) return@withContext false
        val svc = ensureService() ?: return@withContext false
        if (apkPaths.size == 1) {
            svc.runShellCommand("pm install -r ${shQuote(apkPaths.first())}") == 0
        } else {
            val totalSize = apkPaths.sumOf { File(it).length() }
            val joined = apkPaths.joinToString(" ") { shQuote(it) }
            svc.runShellCommand(
                "SID=\$(pm install-create -S $totalSize | sed -n 's/.*\\[\\([0-9]*\\)\\].*/\\1/p') && " +
                    "for f in $joined; do pm install-write -S \$(stat -c%s \"\$f\") \$SID \"\$(basename \"\$f\")\" \"\$f\"; done && " +
                    "pm install-commit \$SID"
            ) == 0
        }
    }
}

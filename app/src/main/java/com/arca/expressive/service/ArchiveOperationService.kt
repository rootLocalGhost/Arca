package com.arca.expressive.service

import android.content.Intent
import android.net.Uri
import android.os.Binder
import android.os.IBinder
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.arca.expressive.core.NativeArchiveEngine
import com.arca.expressive.data.OverwritePolicy
import com.arca.expressive.storage.StorageNode
import com.arca.expressive.storage.StorageRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import javax.inject.Inject

sealed interface ArchiveJobSpec {
    val jobId: String
    val title: String

    data class Extract(
        override val jobId: String = UUID.randomUUID().toString(),
        override val title: String,
        val archivePath: String,
        val safUri: Uri? = null,
        val destDir: String,
        val selectedEntries: List<String>? = null,
        val password: String? = null,
        val encoding: String = "UTF-8",
        val overwrite: Boolean = true
    ) : ArchiveJobSpec

    data class Compress(
        override val jobId: String = UUID.randomUUID().toString(),
        override val title: String,
        val outputPath: String,
        val sourcePaths: List<String>,
        val format: String,
        val level: Int,
        val method: String,
        val solid: Boolean,
        val threads: Int,
        val password: String? = null,
        val encryptHeaders: Boolean = false,
        val splitSizeBytes: Long = 0L,
        val bufferSizeBytes: Int = 128 * 1024,
        val deleteSourcesAfter: Boolean = false,
        val separateArchives: Boolean = false
    ) : ArchiveJobSpec

    data class TestArchive(
        override val jobId: String = UUID.randomUUID().toString(),
        override val title: String,
        val archivePath: String,
        val safUri: Uri? = null,
        val password: String? = null,
        val encoding: String = "UTF-8"
    ) : ArchiveJobSpec

    data class CopyOrMove(
        override val jobId: String = UUID.randomUUID().toString(),
        override val title: String,
        val sources: List<StorageNode>,
        val destDir: String,
        val move: Boolean,
        val bufferSizeBytes: Int = 128 * 1024,
        val overwritePolicy: OverwritePolicy = OverwritePolicy.OVERWRITE
    ) : ArchiveJobSpec

    data class ModifyArchive(
        override val jobId: String = UUID.randomUUID().toString(),
        override val title: String,
        val archivePath: String,
        val deleteEntries: List<String> = emptyList(),
        val addPairs: List<Pair<String, String>> = emptyList(),
        val password: String? = null
    ) : ArchiveJobSpec
}

data class ActiveOperationState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val jobId: String = "",
    val nativeOpId: Long = -1L,
    val title: String = "",
    val currentEntry: String = "",
    val progressFraction: Float = 0f,
    val bytesProcessed: Long = 0L,
    val totalBytes: Long = 0L,
    val bytesPerSec: Long = 0L,
    val etaSeconds: Long = -1L,
    val queuedCount: Int = 0,
    val lastCompletionMessage: String? = null,
    val lastError: String? = null
)

@AndroidEntryPoint
class ArchiveOperationService : LifecycleService() {

    @Inject lateinit var nativeEngine: NativeArchiveEngine
    @Inject lateinit var storageRepository: StorageRepository

    private val binder = LocalBinder()
    private val jobQueue = Channel<ArchiveJobSpec>(Channel.UNLIMITED)
    private val pendingJobs = MutableStateFlow<List<ArchiveJobSpec>>(emptyList())

    private var activeNativeOpId: Long = -1L
    @Volatile
    private var copyMoveCancelled: Boolean = false
    private var workerJob: Job? = null

    inner class LocalBinder : Binder() {
        fun getService(): ArchiveOperationService = this@ArchiveOperationService
    }

    override fun onCreate() {
        super.onCreate()
        startQueueWorker()
    }

    override fun onBind(intent: Intent): IBinder {
        super.onBind(intent)
        return binder
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_PAUSE_RESUME -> togglePause()
            ACTION_CANCEL -> cancelCurrent()
        }
        return START_NOT_STICKY
    }

    fun enqueue(spec: ArchiveJobSpec) {
        pendingJobs.value = pendingJobs.value + spec
        jobQueue.trySend(spec)
    }

    fun togglePause() {
        val opId = activeNativeOpId
        if (opId > 0) {
            val nextPaused = !_operationState.value.isPaused
            nativeEngine.setPaused(opId, nextPaused)
            _operationState.value = _operationState.value.copy(isPaused = nextPaused)
        }
    }

    fun cancelCurrent() {
        val opId = activeNativeOpId
        if (opId > 0) {
            nativeEngine.cancelOperation(opId)
        } else {
            copyMoveCancelled = true
        }
    }

    override fun onDestroy() {
        copyMoveCancelled = true
        workerJob?.cancel()
        jobQueue.close()
        super.onDestroy()
    }

    fun clearBanner() {
        _operationState.value = _operationState.value.copy(
            lastCompletionMessage = null,
            lastError = null
        )
    }

    private fun startQueueWorker() {
        workerJob = lifecycleScope.launch(Dispatchers.IO) {
            for (job in jobQueue) {
                pendingJobs.value = pendingJobs.value.filterNot { it.jobId == job.jobId }
                runSingleJob(job)
            }
        }
    }

    private suspend fun runSingleJob(spec: ArchiveJobSpec) {
        val opId = if (spec is ArchiveJobSpec.CopyOrMove) -1L else nativeEngine.createOperation()
        activeNativeOpId = opId
        _operationState.value = ActiveOperationState(
            isRunning = true,
            jobId = spec.jobId,
            nativeOpId = opId,
            title = spec.title,
            queuedCount = pendingJobs.value.size
        )

        // Poll Rust lock-free atomics at ~30fps without JNI callback overhead
        val pollJob = if (opId > 0) {
            lifecycleScope.launch(Dispatchers.IO) {
                while (isActive) {
                    val snap = nativeEngine.pollOperation(opId)
                    if (snap != null) {
                        val remaining = (snap.totalBytes - snap.bytesProcessed).coerceAtLeast(0L)
                        val eta = if (snap.bytesPerSec > 0L) remaining / snap.bytesPerSec else -1L
                        _operationState.value = _operationState.value.copy(
                            isRunning = !snap.isTerminal,
                            isPaused = snap.isPaused,
                            currentEntry = snap.currentEntry,
                            progressFraction = snap.fraction,
                            bytesProcessed = snap.bytesProcessed,
                            totalBytes = snap.totalBytes,
                            bytesPerSec = snap.bytesPerSec,
                            etaSeconds = eta,
                            queuedCount = pendingJobs.value.size
                        )
                    }
                    delay(33L)
                }
            }
        } else null

        var completionMsg: String? = null
        var errorMsg: String? = null

        try {
            when (spec) {
                is ArchiveJobSpec.Extract -> {
                    val fd = storageRepository.fdBridge.openDetachedReadFdForPath(
                        spec.archivePath,
                        spec.safUri,
                        storageRepository.shizukuBackend
                    )
                    nativeEngine.extractArchiveFd(
                        opId = opId,
                        detachedFd = fd,
                        hintName = File(spec.archivePath).name,
                        destDir = spec.destDir,
                        selectedEntries = spec.selectedEntries,
                        password = spec.password,
                        encoding = spec.encoding,
                        overwrite = spec.overwrite
                    )
                    completionMsg = "Extracted to ${File(spec.destDir).name}"
                }

                is ArchiveJobSpec.Compress -> {
                    if (spec.separateArchives && spec.sourcePaths.size > 1) {
                        val outDir = File(spec.outputPath).parentFile ?: File(spec.outputPath)
                        val ext = File(spec.outputPath).extension.ifEmpty { "zip" }
                        for (src in spec.sourcePaths) {
                            val srcFile = File(src)
                            val targetOut = File(outDir, "${srcFile.nameWithoutExtension}.$ext")
                            val writeFd = if (spec.splitSizeBytes > 0L) -1 else {
                                try {
                                    storageRepository.fdBridge.openDetachedWriteFd(
                                        targetOut.absolutePath,
                                        null,
                                        storageRepository.shizukuBackend
                                    )
                                } catch (_: Exception) {
                                    -1
                                }
                            }
                            nativeEngine.createArchive(
                                opId = opId,
                                detachedOutputFd = writeFd,
                                outputPath = targetOut.absolutePath,
                                sourcePaths = listOf(src),
                                format = spec.format,
                                level = spec.level,
                                method = spec.method,
                                solid = spec.solid,
                                threads = spec.threads,
                                password = spec.password,
                                encryptHeaders = spec.encryptHeaders,
                                splitSizeBytes = spec.splitSizeBytes,
                                bufferSize = spec.bufferSizeBytes
                            )
                        }
                    } else {
                        val writeFd = if (spec.splitSizeBytes > 0L) -1 else {
                            try {
                                storageRepository.fdBridge.openDetachedWriteFd(
                                    spec.outputPath,
                                    null,
                                    storageRepository.shizukuBackend
                                )
                            } catch (_: Exception) {
                                -1
                            }
                        }
                        nativeEngine.createArchive(
                            opId = opId,
                            detachedOutputFd = writeFd,
                            outputPath = spec.outputPath,
                            sourcePaths = spec.sourcePaths,
                            format = spec.format,
                            level = spec.level,
                            method = spec.method,
                            solid = spec.solid,
                            threads = spec.threads,
                            password = spec.password,
                            encryptHeaders = spec.encryptHeaders,
                            splitSizeBytes = spec.splitSizeBytes,
                            bufferSize = spec.bufferSizeBytes
                        )
                    }
                    if (spec.deleteSourcesAfter) {
                        spec.sourcePaths.forEach { File(it).deleteRecursively() }
                    }
                    completionMsg = "Created ${File(spec.outputPath).name}"
                }

                is ArchiveJobSpec.TestArchive -> {
                    val fd = storageRepository.fdBridge.openDetachedReadFdForPath(
                        spec.archivePath,
                        spec.safUri,
                        storageRepository.shizukuBackend
                    )
                    val verified = nativeEngine.testArchiveFd(
                        opId = opId,
                        detachedFd = fd,
                        hintName = File(spec.archivePath).name,
                        password = spec.password,
                        encoding = spec.encoding
                    )
                    completionMsg = "Integrity OK ($verified entries verified)"
                }

                is ArchiveJobSpec.ModifyArchive -> {
                    nativeEngine.modifyArchive(
                        opId = opId,
                        archivePath = spec.archivePath,
                        deleteEntries = spec.deleteEntries,
                        addPairs = spec.addPairs,
                        password = spec.password
                    )
                    completionMsg = "Updated ${File(spec.archivePath).name}"
                }

                is ArchiveJobSpec.CopyOrMove -> {
                    copyMoveCancelled = false
                    var lastTime = System.currentTimeMillis()
                    var lastBytes = 0L
                    val completed = storageRepository.fileBackend.copyOrMove(
                        sources = spec.sources,
                        destDir = spec.destDir,
                        move = spec.move,
                        bufferSize = spec.bufferSizeBytes,
                        overwritePolicy = spec.overwritePolicy,
                        isCancelled = { copyMoveCancelled }
                    ) { processed, total, current ->
                        val now = System.currentTimeMillis()
                        val elapsedMs = (now - lastTime).coerceAtLeast(1L)
                        val speed = if (elapsedMs >= 200L) {
                            val s = ((processed - lastBytes) * 1000L) / elapsedMs
                            lastTime = now
                            lastBytes = processed
                            s
                        } else _operationState.value.bytesPerSec
                        val frac = if (total > 0L) (processed.toFloat() / total).coerceIn(0f, 1f) else 0f
                        _operationState.value = _operationState.value.copy(
                            isRunning = true,
                            currentEntry = current,
                            progressFraction = frac,
                            bytesProcessed = processed,
                            totalBytes = total,
                            bytesPerSec = speed
                        )
                    }
                    completionMsg = when {
                        !completed -> "Cancelled"
                        spec.move -> "Moved ${spec.sources.size} item(s)"
                        else -> "Copied ${spec.sources.size} item(s)"
                    }
                }
            }
        } catch (t: Throwable) {
            errorMsg = t.message ?: "Operation failed"
        } finally {
            pollJob?.cancel()
            if (opId > 0) {
                nativeEngine.releaseOperation(opId)
            }
            activeNativeOpId = -1L
            _operationState.value = ActiveOperationState(
                isRunning = false,
                queuedCount = pendingJobs.value.size,
                lastCompletionMessage = completionMsg,
                lastError = errorMsg
            )
            _completionEvents.tryEmit(spec.jobId)
        }
    }

    companion object {
        const val ACTION_PAUSE_RESUME = "com.arca.expressive.ACTION_PAUSE_RESUME"
        const val ACTION_CANCEL = "com.arca.expressive.ACTION_CANCEL"

        private val _operationState = MutableStateFlow(ActiveOperationState())
        val operationState: StateFlow<ActiveOperationState> = _operationState.asStateFlow()

        private val _completionEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
        val completionEvents: SharedFlow<String> = _completionEvents
    }
}

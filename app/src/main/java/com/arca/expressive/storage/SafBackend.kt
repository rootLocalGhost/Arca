package com.arca.expressive.storage

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.documentfile.provider.DocumentFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SafBackend @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val contentResolver: ContentResolver
) : StorageBackend {

    override val kind: BackendKind = BackendKind.SAF

    override suspend fun list(dirPath: String, uri: Uri?): List<StorageNode> =
        withContext(Dispatchers.IO) {
            val rootUri = uri ?: return@withContext emptyList()
            val tree = DocumentFile.fromTreeUri(context, rootUri)
                ?: DocumentFile.fromSingleUri(context, rootUri)
                ?: return@withContext emptyList()

            tree.listFiles().mapNotNull { doc ->
                val name = doc.name ?: return@mapNotNull null
                val docUri = doc.uri
                StorageNode(
                    id = docUri.toString(),
                    name = name,
                    path = "$dirPath/$name",
                    isDirectory = doc.isDirectory,
                    size = if (doc.isDirectory) 0L else doc.length(),
                    lastModifiedMillis = doc.lastModified(),
                    permissions = if (doc.canWrite()) "rw" else "r",
                    isHidden = name.startsWith("."),
                    backend = BackendKind.SAF,
                    safUri = docUri
                )
            }
        }

    override suspend fun stat(path: String, uri: Uri?): StorageNode? =
        withContext(Dispatchers.IO) {
            val targetUri = uri ?: return@withContext null
            val doc = DocumentFile.fromSingleUri(context, targetUri) ?: return@withContext null
            val name = doc.name ?: return@withContext null
            StorageNode(
                id = targetUri.toString(),
                name = name,
                path = path,
                isDirectory = doc.isDirectory,
                size = if (doc.isDirectory) 0L else doc.length(),
                lastModifiedMillis = doc.lastModified(),
                backend = BackendKind.SAF,
                safUri = targetUri
            )
        }

    override suspend fun openPfd(path: String, mode: String, uri: Uri?): ParcelFileDescriptor? =
        withContext(Dispatchers.IO) {
            val targetUri = uri ?: return@withContext null
            contentResolver.openFileDescriptor(targetUri, mode)
        }

    override suspend fun mkdirs(path: String, parentUri: Uri?, name: String?): Boolean =
        withContext(Dispatchers.IO) {
            val pUri = parentUri ?: return@withContext false
            val dirName = name ?: return@withContext false
            val parent = DocumentFile.fromTreeUri(context, pUri) ?: return@withContext false
            parent.createDirectory(dirName) != null
        }

    override suspend fun createFile(path: String, parentUri: Uri?, name: String?): Boolean =
        withContext(Dispatchers.IO) {
            val pUri = parentUri ?: return@withContext false
            val fileName = name ?: return@withContext false
            val parent = DocumentFile.fromTreeUri(context, pUri) ?: return@withContext false
            parent.createFile("application/octet-stream", fileName) != null
        }

    override suspend fun delete(node: StorageNode): Boolean = withContext(Dispatchers.IO) {
        val targetUri = node.safUri ?: return@withContext false
        DocumentFile.fromSingleUri(context, targetUri)?.delete() ?: false
    }

    override suspend fun rename(node: StorageNode, newName: String): Boolean =
        withContext(Dispatchers.IO) {
            val targetUri = node.safUri ?: return@withContext false
            DocumentFile.fromSingleUri(context, targetUri)?.renameTo(newName) ?: false
        }

    override suspend fun exists(path: String, uri: Uri?): Boolean = withContext(Dispatchers.IO) {
        val targetUri = uri ?: return@withContext false
        DocumentFile.fromSingleUri(context, targetUri)?.exists() ?: false
    }
}

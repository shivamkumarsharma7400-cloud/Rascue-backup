package com.rescuebackup.app.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * Fast, lightweight SAF folder writer using [DocumentsContract] directly with
 * directory URI caching so creating thousands of organized files stays snappy.
 */
class SafFolderWriter(
    private val context: Context,
    private val treeUri: Uri,
    rootFolderName: String
) {
    private val resolver = context.contentResolver
    private val rootTreeDocId = DocumentsContract.getTreeDocumentId(treeUri)
    private val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootTreeDocId)
    private val folderCache = HashMap<String, Uri>()
    private val backupRootUri: Uri

    init {
        val created = createDirectory(rootDocUri, rootFolderName)
            ?: throw IllegalStateException("Cannot create backup folder in selected location")
        backupRootUri = created
        folderCache[""] = backupRootUri
    }

    fun getBackupRootFolderName(name: String): String = name

    fun ensureFolder(relativeDir: String): Uri {
        val clean = relativeDir.trim('/').replace('\\', '/')
        if (clean.isEmpty()) return backupRootUri
        folderCache[clean]?.let { return it }

        val segments = clean.split('/').filter { it.isNotBlank() }
        var currentUri = backupRootUri
        val pathBuilder = StringBuilder()

        for (seg in segments) {
            if (pathBuilder.isNotEmpty()) pathBuilder.append('/')
            pathBuilder.append(seg)
            val key = pathBuilder.toString()
            val cached = folderCache[key]
            if (cached != null) {
                currentUri = cached
            } else {
                val nextUri = findChildDirectory(currentUri, seg)
                    ?: createDirectory(currentUri, seg)
                    ?: throw IllegalStateException("Cannot create folder: $key")
                folderCache[key] = nextUri
                currentUri = nextUri
            }
        }
        return currentUri
    }

    fun writeBytes(relativePath: String, mimeType: String, bytes: ByteArray): Long {
        val normalized = relativePath.trim('/').replace('\\', '/')
        val dirPath = normalized.substringBeforeLast('/', "")
        val fileName = normalized.substringAfterLast('/')
        val parentUri = ensureFolder(dirPath)
        val fileUri = DocumentsContract.createDocument(resolver, parentUri, mimeType, fileName)
            ?: throw IllegalStateException("Cannot create file: $normalized")

        val pfd = try {
            resolver.openFileDescriptor(fileUri, "w")
        } catch (_: Exception) {
            null
        }
        if (pfd != null) {
            pfd.use { descriptor ->
                FileOutputStream(descriptor.fileDescriptor).use { out ->
                    out.write(bytes)
                    out.flush()
                    try {
                        descriptor.fileDescriptor.sync()
                    } catch (_: Exception) {
                        // Best effort
                    }
                }
            }
        } else {
            val out: OutputStream = resolver.openOutputStream(fileUri)
                ?: throw IllegalStateException("Cannot open file for writing: $normalized")
            out.use {
                it.write(bytes)
                it.flush()
            }
        }
        return bytes.size.toLong()
    }

    fun writeStream(
        relativePath: String,
        mimeType: String,
        input: InputStream,
        buffer: ByteArray,
        isCancelled: () -> Boolean,
        onBytesWritten: (Long) -> Unit
    ): Long {
        val normalized = relativePath.trim('/').replace('\\', '/')
        val dirPath = normalized.substringBeforeLast('/', "")
        val fileName = normalized.substringAfterLast('/')
        val parentUri = ensureFolder(dirPath)
        val fileUri = DocumentsContract.createDocument(resolver, parentUri, mimeType, fileName)
            ?: throw IllegalStateException("Cannot create file: $normalized")

        var total = 0L
        val pfd = try {
            resolver.openFileDescriptor(fileUri, "w")
        } catch (_: Exception) {
            null
        }

        if (pfd != null) {
            pfd.use { descriptor ->
                FileOutputStream(descriptor.fileDescriptor).use { out ->
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        if (isCancelled()) throw BackupCancelledException()
                        out.write(buffer, 0, read)
                        total += read
                        onBytesWritten(read.toLong())
                    }
                    out.flush()
                    try {
                        descriptor.fileDescriptor.sync()
                    } catch (_: Exception) {
                        // Best effort
                    }
                }
            }
        } else {
            val out: OutputStream = resolver.openOutputStream(fileUri)
                ?: throw IllegalStateException("Cannot open file for writing: $normalized")
            out.use { output ->
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    if (isCancelled()) throw BackupCancelledException()
                    output.write(buffer, 0, read)
                    total += read
                    onBytesWritten(read.toLong())
                }
                output.flush()
            }
        }
        return total
    }

    fun createStreamingFile(relativePath: String, mimeType: String): Uri {
        val normalized = relativePath.trim('/').replace('\\', '/')
        val dirPath = normalized.substringBeforeLast('/', "")
        val fileName = normalized.substringAfterLast('/')
        val parentUri = ensureFolder(dirPath)
        return DocumentsContract.createDocument(resolver, parentUri, mimeType, fileName)
            ?: throw IllegalStateException("Cannot create file: $normalized")
    }

    private fun createDirectory(parentDocUri: Uri, displayName: String): Uri? {
        return try {
            DocumentsContract.createDocument(
                resolver,
                parentDocUri,
                DocumentsContract.Document.MIME_TYPE_DIR,
                displayName
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun findChildDirectory(parentDocUri: Uri, name: String): Uri? {
        val parentId = DocumentsContract.getDocumentId(parentDocUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        return try {
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                    val disp = if (nameCol >= 0) cursor.getString(nameCol) else null
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR &&
                        disp != null &&
                        disp.equals(name, ignoreCase = true)
                    ) {
                        val childId = cursor.getString(idCol)
                        return DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                    }
                }
                null
            }
        } catch (_: Exception) {
            null
        }
    }
}

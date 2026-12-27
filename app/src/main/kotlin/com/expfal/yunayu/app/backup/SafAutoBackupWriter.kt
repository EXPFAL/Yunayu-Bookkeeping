package com.expfal.yunayu.app.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import com.expfal.yunayu.domain.backup.AutoBackupEntry
import com.expfal.yunayu.domain.backup.selectAutoBackupEntriesToDelete
import com.expfal.yunayu.domain.model.AutoBackupConfig
import com.expfal.yunayu.domain.usecase.ExportBackupUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/** 使用 Android 原生 [DocumentsContract] 向已授权 SAF 目录写入备份并滚动清理旧文件。 */
@Singleton
class SafAutoBackupWriter @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val exportBackupUseCase: ExportBackupUseCase,
) {

    suspend fun writeAndPrune(treeUriString: String, maxKeepCount: Int): String {
        val resolver = context.contentResolver
        val treeUri = Uri.parse(treeUriString)
        val hasPermission = resolver.persistedUriPermissions.any { perm ->
            perm.uri == treeUri && perm.isReadPermission && perm.isWritePermission
        }
        check(hasPermission) { "自动备份目录权限已失效，请重新选择文件夹" }

        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val stamp = LocalDateTime.now().format(TIMESTAMP_FORMAT)
        val fileName = "${AutoBackupConfig.AUTO_BACKUP_PREFIX}$stamp${AutoBackupConfig.AUTO_BACKUP_SUFFIX}"

        val createdUri = DocumentsContract.createDocument(
            resolver,
            parentDocUri,
            "application/json",
            fileName,
        ) ?: error("无法在所选文件夹创建备份文件")

        try {
            exportBackupUseCase {
                resolver.openOutputStream(createdUri, "wt") ?: error("无法写入备份文件")
            }
        } catch (t: Throwable) {
            runCatching { DocumentsContract.deleteDocument(resolver, createdUri) }
            throw t
        }

        pruneOldEntries(treeUri, treeDocId, maxKeepCount)
        return fileName
    }

    private fun pruneOldEntries(treeUri: Uri, treeDocId: String, maxKeepCount: Int) {
        runCatching {
            val resolver = context.contentResolver
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )
            val entries = mutableListOf<AutoBackupEntry>()
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val modIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                while (cursor.moveToNext()) {
                    val docId = cursor.getString(idIdx) ?: continue
                    val displayName = cursor.getString(nameIdx) ?: continue
                    val lastModified = if (cursor.isNull(modIdx)) 0L else cursor.getLong(modIdx)
                    entries += AutoBackupEntry(docId, displayName, lastModified)
                }
            }
            val toDelete = selectAutoBackupEntriesToDelete(entries, maxKeepCount)
            toDelete.forEach { entry ->
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, entry.id)
                DocumentsContract.deleteDocument(resolver, docUri)
            }
        }.onFailure { throwable ->
            Log.w(TAG, "Failed to prune old auto backup files", throwable)
        }
    }

    private companion object {
        const val TAG = "SafAutoBackupWriter"
        val TIMESTAMP_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
    }
}

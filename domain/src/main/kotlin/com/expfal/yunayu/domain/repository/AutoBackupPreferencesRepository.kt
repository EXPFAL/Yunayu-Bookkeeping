package com.expfal.yunayu.domain.repository

import com.expfal.yunayu.domain.model.AutoBackupConfig
import kotlinx.coroutines.flow.Flow

/** 本地定时自动备份配置仓储（DataStore 持久化）。 */
interface AutoBackupPreferencesRepository {

    fun observeConfig(): Flow<AutoBackupConfig>

    suspend fun saveDirectory(treeUri: String, folderLabel: String)

    suspend fun setEnabled(enabled: Boolean)

    suspend fun recordSuccess(atEpochMillis: Long = System.currentTimeMillis())

    suspend fun recordFailure(errorMessage: String)

    suspend fun clearDirectory()
}

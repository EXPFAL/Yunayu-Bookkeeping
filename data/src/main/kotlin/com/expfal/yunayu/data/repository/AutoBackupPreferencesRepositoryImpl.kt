package com.expfal.yunayu.data.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.expfal.yunayu.domain.model.AutoBackupConfig
import com.expfal.yunayu.domain.repository.AutoBackupPreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.autoBackupDataStore by preferencesDataStore(name = "auto_backup_prefs")

@Singleton
class AutoBackupPreferencesRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : AutoBackupPreferencesRepository {

    override fun observeConfig(): Flow<AutoBackupConfig> =
        context.autoBackupDataStore.data.map { prefs ->
            AutoBackupConfig(
                enabled = prefs[KEY_ENABLED] ?: false,
                treeUri = prefs[KEY_TREE_URI],
                folderLabel = prefs[KEY_FOLDER_LABEL],
                maxKeepCount = (prefs[KEY_MAX_KEEP] ?: AutoBackupConfig.DEFAULT_MAX_KEEP_COUNT).coerceAtLeast(1),
                lastRunAt = prefs[KEY_LAST_RUN_AT],
                lastError = prefs[KEY_LAST_ERROR],
            )
        }

    override suspend fun saveDirectory(treeUri: String, folderLabel: String) {
        context.autoBackupDataStore.edit { prefs ->
            prefs[KEY_TREE_URI] = treeUri
            prefs[KEY_FOLDER_LABEL] = folderLabel
            prefs[KEY_ENABLED] = true
            prefs.remove(KEY_LAST_ERROR)
        }
    }

    override suspend fun setEnabled(enabled: Boolean) {
        context.autoBackupDataStore.edit { prefs ->
            prefs[KEY_ENABLED] = enabled
            if (!enabled) prefs.remove(KEY_LAST_ERROR)
        }
    }

    override suspend fun recordSuccess(atEpochMillis: Long) {
        context.autoBackupDataStore.edit { prefs ->
            prefs[KEY_LAST_RUN_AT] = atEpochMillis
            prefs.remove(KEY_LAST_ERROR)
        }
    }

    override suspend fun recordFailure(errorMessage: String) {
        context.autoBackupDataStore.edit { prefs ->
            prefs[KEY_LAST_ERROR] = errorMessage
        }
    }

    override suspend fun clearDirectory() {
        context.autoBackupDataStore.edit { prefs ->
            prefs[KEY_ENABLED] = false
            prefs.remove(KEY_TREE_URI)
            prefs.remove(KEY_FOLDER_LABEL)
            prefs.remove(KEY_LAST_ERROR)
        }
    }

    private companion object {
        val KEY_ENABLED = booleanPreferencesKey("enabled")
        val KEY_TREE_URI = stringPreferencesKey("tree_uri")
        val KEY_FOLDER_LABEL = stringPreferencesKey("folder_label")
        val KEY_MAX_KEEP = intPreferencesKey("max_keep_count")
        val KEY_LAST_RUN_AT = longPreferencesKey("last_run_at")
        val KEY_LAST_ERROR = stringPreferencesKey("last_error")
    }
}

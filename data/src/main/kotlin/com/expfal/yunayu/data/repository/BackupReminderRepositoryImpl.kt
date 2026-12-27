package com.expfal.yunayu.data.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.expfal.yunayu.domain.repository.BackupReminderRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.backupReminderDataStore by preferencesDataStore(name = "backup_reminder_prefs")

@Singleton
class BackupReminderRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : BackupReminderRepository {

    override fun observeLastSuccessfulBackupAt(): Flow<Long?> =
        context.backupReminderDataStore.data.map { it[KEY_LAST_BACKUP_AT] }

    override suspend fun markSuccessfulBackup(atEpochMillis: Long) {
        context.backupReminderDataStore.edit { prefs ->
            prefs[KEY_LAST_BACKUP_AT] = atEpochMillis
            prefs[KEY_HOME_HINT_DISMISSED] = false
        }
    }

    override fun observeHomeHintDismissed(): Flow<Boolean> =
        context.backupReminderDataStore.data.map { it[KEY_HOME_HINT_DISMISSED] ?: false }

    override suspend fun dismissHomeHint() {
        context.backupReminderDataStore.edit { it[KEY_HOME_HINT_DISMISSED] = true }
    }

    private companion object {
        val KEY_LAST_BACKUP_AT = longPreferencesKey("last_successful_backup_at")
        val KEY_HOME_HINT_DISMISSED = booleanPreferencesKey("home_hint_dismissed")
    }
}

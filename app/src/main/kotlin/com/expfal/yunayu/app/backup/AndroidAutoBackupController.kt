package com.expfal.yunayu.app.backup

import android.content.Context
import com.expfal.yunayu.domain.repository.AutoBackupController
import com.expfal.yunayu.domain.repository.AutoBackupPreferencesRepository
import com.expfal.yunayu.domain.repository.BackupReminderRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** [AutoBackupController] 的 Android 实现（SAF + WorkManager）。 */
@Singleton
class AndroidAutoBackupController @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val preferencesRepository: AutoBackupPreferencesRepository,
    private val backupReminderRepository: BackupReminderRepository,
    private val writer: SafAutoBackupWriter,
) : AutoBackupController {

    private val mutex = Mutex()

    override fun syncSchedule(enabled: Boolean) {
        if (enabled) {
            AutoBackupWorker.schedule(context)
        } else {
            AutoBackupWorker.cancel(context)
        }
    }

    override suspend fun runBackupNow(): Result<String> = mutex.withLock {
        val config = preferencesRepository.observeConfig().first()
        val treeUri = config.treeUri
        if (treeUri.isNullOrBlank()) {
            val msg = "尚未选择自动备份文件夹"
            preferencesRepository.recordFailure(msg)
            return@withLock Result.failure(IllegalStateException(msg))
        }
        return@withLock try {
            val fileName = writer.writeAndPrune(treeUri, config.maxKeepCount)
            val now = System.currentTimeMillis()
            preferencesRepository.recordSuccess(now)
            backupReminderRepository.markSuccessfulBackup(now)
            Result.success(fileName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = e.message ?: "自动备份失败"
            preferencesRepository.recordFailure(message)
            Result.failure(e)
        }
    }
}
